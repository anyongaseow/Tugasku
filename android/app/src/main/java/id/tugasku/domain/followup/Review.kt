package id.tugasku.domain.followup

import id.tugasku.data.db.FollowUpEntity
import id.tugasku.data.db.MemberEntity
import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.TaskRow
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class ReviewItem(
    val project: ProjectEntity,
    val member: MemberEntity?,
    val state: CheckState,
    val lastCheck: FollowUpEntity?,
    val openTasks: Int,
    val overdueTasks: Int,
) {
    val needsCheck: Boolean get() = state == CheckState.DUE || state == CheckState.OVERDUE
    val isTopPriority: Boolean get() = project.priority == 1
}

data class ReviewGroup(val member: MemberEntity?, val items: List<ReviewItem>) {
    val dueCount: Int get() = items.count { it.needsCheck }
}

object Review {
    fun build(
        projects: List<ProjectEntity>,
        members: List<MemberEntity>,
        followUps: List<FollowUpEntity>,
        rows: List<TaskRow>,
        now: LocalDateTime,
        times: SessionTimes,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<ReviewItem> {
        val byId = members.associateBy { it.id }
        val latest = followUps.groupBy { it.projectId }.mapValues { (_, list) -> list.maxBy { it.checkedAt } }
        val today = now.toLocalDate().toString()
        val openByProject = rows.filter { it.task.completedAt == null }.groupBy { it.task.projectId }
        fun local(ms: Long) = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone)
        return projects.map { p ->
            val last = latest[p.id]
            val open = openByProject[p.id].orEmpty()
            ReviewItem(
                project = p,
                member = p.picId?.let(byId::get),
                state = FollowUpSchedule.state(p, last?.let { local(it.checkedAt) }, local(p.meta.createdAt), now, times),
                lastCheck = last,
                openTasks = open.size,
                overdueTasks = open.count { r -> listOfNotNull(r.task.startDate, r.task.deadline).any { it < today } },
            )
        }
    }

    /** Members in their saved order, then projects without a PIC; inside a group, overdue and P1 come first. */
    fun group(items: List<ReviewItem>, members: List<MemberEntity>): List<ReviewGroup> {
        val order = compareBy<ReviewItem>({ !it.needsCheck }, { it.state != CheckState.OVERDUE }, { it.project.priority }, { it.project.name.lowercase() })
        val byMember = items.groupBy { it.member?.id }
        val groups = members.map { m -> ReviewGroup(m, byMember[m.id].orEmpty().sortedWith(order)) }
        val unassigned = byMember[null].orEmpty().sortedWith(order)
        return if (unassigned.isEmpty()) groups else groups + ReviewGroup(null, unassigned)
    }
}
