package id.tugasku.domain.followup

import id.tugasku.data.db.ProjectEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

enum class FollowUpSession(val bit: Int) {
    MORNING(1), NOON(2), EVENING(4);

    companion object {
        fun fromBit(bit: Int): FollowUpSession? = entries.firstOrNull { it.bit == bit }
        fun inMask(mask: Int): List<FollowUpSession> = entries.filter { mask and it.bit != 0 }
    }
}

data class SessionTimes(
    val morning: LocalTime = LocalTime.of(8, 0),
    val noon: LocalTime = LocalTime.of(12, 0),
    val evening: LocalTime = LocalTime.of(16, 30),
) {
    fun of(session: FollowUpSession): LocalTime = when (session) {
        FollowUpSession.MORNING -> morning
        FollowUpSession.NOON -> noon
        FollowUpSession.EVENING -> evening
    }

    /** The latest session that has started by [time], or null before the morning session. */
    fun current(time: LocalTime): FollowUpSession? = FollowUpSession.entries.lastOrNull { !of(it).isAfter(time) }

    fun next(now: LocalDateTime): LocalDateTime = FollowUpSession.entries
        .map { now.toLocalDate().atTime(of(it)) }
        .firstOrNull { it.isAfter(now) }
        ?: now.toLocalDate().plusDays(1).atTime(of(FollowUpSession.MORNING))
}

enum class CheckState { NONE, OK, DUE, OVERDUE }

/**
 * A project is DUE when its latest check slot has passed without a check after it, and OVERDUE
 * when the slot before that was missed too. The baseline is the project's creation, so a new
 * project is not flagged for slots that passed before it existed.
 */
object FollowUpSchedule {
    fun state(project: ProjectEntity, lastCheckAt: LocalDateTime?, created: LocalDateTime, now: LocalDateTime, times: SessionTimes): CheckState {
        val slots = slotsBefore(project, now, times, count = 2)
        val latest = slots.firstOrNull() ?: return if (project.checkFreq == null) CheckState.NONE else CheckState.OK
        val baseline = listOfNotNull(lastCheckAt, created).max()
        if (!baseline.isBefore(latest)) return CheckState.OK
        val previous = slots.getOrNull(1)
        return if (previous != null && baseline.isBefore(previous)) CheckState.OVERDUE else CheckState.DUE
    }

    /** The most recent check slots at or before [now], newest first. */
    fun slotsBefore(project: ProjectEntity, now: LocalDateTime, times: SessionTimes, count: Int): List<LocalDateTime> {
        val today = now.toLocalDate()
        val out = mutableListOf<LocalDateTime>()
        when (project.checkFreq) {
            ProjectEntity.CHECK_DAILY -> {
                val sessions = FollowUpSession.inMask(project.checkSessions).ifEmpty { listOf(FollowUpSession.MORNING) }
                var day = today
                while (out.size < count && day >= today.minusDays(7)) {
                    sessions.map { day.atTime(times.of(it)) }.sortedDescending().filter { !it.isAfter(now) }.forEach { out += it }
                    day = day.minusDays(1)
                }
            }
            ProjectEntity.CHECK_WEEKLY -> {
                val weekday = DayOfWeek.of((project.checkDay ?: 1).coerceIn(1, 7))
                var day = today.with(TemporalAdjusters.previousOrSame(weekday))
                while (out.size < count) {
                    val slot = day.atTime(times.morning)
                    if (!slot.isAfter(now)) out += slot
                    day = day.minusWeeks(1)
                }
            }
            ProjectEntity.CHECK_MONTHLY -> {
                var month = today.withDayOfMonth(1)
                while (out.size < count) {
                    val slot = monthlyDate(month, project.checkDay ?: 1).atTime(times.morning)
                    if (!slot.isAfter(now)) out += slot
                    month = month.minusMonths(1)
                }
            }
        }
        return out.take(count)
    }

    private fun monthlyDate(firstOfMonth: LocalDate, day: Int): LocalDate =
        firstOfMonth.withDayOfMonth(day.coerceIn(1, firstOfMonth.lengthOfMonth()))
}
