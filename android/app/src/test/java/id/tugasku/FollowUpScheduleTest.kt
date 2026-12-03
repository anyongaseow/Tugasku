package id.tugasku

import id.tugasku.data.db.ProjectEntity
import id.tugasku.data.db.SyncMeta
import id.tugasku.domain.followup.CheckState
import id.tugasku.domain.followup.FollowUpSchedule
import id.tugasku.domain.followup.FollowUpSession
import id.tugasku.domain.followup.SessionTimes
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

class FollowUpScheduleTest {
    private val times = SessionTimes()
    private val created = LocalDateTime.of(2026, 11, 1, 7, 0)

    private fun project(freq: String?, sessions: Int = 0, day: Int? = null) = ProjectEntity(
        id = "p", name = "P", color = 0, sortKey = "a",
        meta = SyncMeta(0, 0, version = 1, deviceId = "d"),
        checkFreq = freq, checkSessions = sessions, checkDay = day,
    )

    private fun state(p: ProjectEntity, last: LocalDateTime?, now: LocalDateTime) = FollowUpSchedule.state(p, last, created, now, times)

    @Test
    fun noScheduleIsNeverDue() {
        assertEquals(CheckState.NONE, state(project(null), null, LocalDateTime.of(2026, 11, 26, 9, 0)))
    }

    @Test
    fun dailyMorningIsDueAfterSessionStartsUntilChecked() {
        val p = project(ProjectEntity.CHECK_DAILY, FollowUpSession.MORNING.bit)
        val yesterdayCheck = LocalDateTime.of(2026, 11, 25, 9, 0)
        assertEquals(CheckState.OK, state(p, yesterdayCheck, LocalDateTime.of(2026, 11, 26, 7, 59)))
        assertEquals(CheckState.DUE, state(p, yesterdayCheck, LocalDateTime.of(2026, 11, 26, 8, 0)))
        assertEquals(CheckState.OK, state(p, LocalDateTime.of(2026, 11, 26, 8, 30), LocalDateTime.of(2026, 11, 26, 15, 0)))
    }

    @Test
    fun missingTheEarlierSessionMakesItOverdue() {
        val p = project(ProjectEntity.CHECK_DAILY, FollowUpSession.MORNING.bit or FollowUpSession.NOON.bit or FollowUpSession.EVENING.bit)
        val morningCheck = LocalDateTime.of(2026, 11, 26, 8, 10)
        assertEquals(CheckState.DUE, state(p, morningCheck, LocalDateTime.of(2026, 11, 26, 12, 5)))
        assertEquals(CheckState.OVERDUE, state(p, morningCheck, LocalDateTime.of(2026, 11, 26, 16, 45)))
    }

    @Test
    fun weeklyIsDueFromItsWeekdayAndOverdueAWeekLater() {
        val p = project(ProjectEntity.CHECK_WEEKLY, day = 1)
        val lastMonday = LocalDateTime.of(2026, 11, 16, 10, 0)
        assertEquals(CheckState.DUE, state(p, lastMonday, LocalDateTime.of(2026, 11, 26, 10, 0)))
        assertEquals(CheckState.OK, state(p, LocalDateTime.of(2026, 11, 23, 9, 0), LocalDateTime.of(2026, 11, 26, 10, 0)))
        assertEquals(CheckState.OVERDUE, state(p, LocalDateTime.of(2026, 11, 9, 9, 0), LocalDateTime.of(2026, 11, 26, 10, 0)))
    }

    @Test
    fun monthlyDayClampsToShortMonths() {
        val p = project(ProjectEntity.CHECK_MONTHLY, day = 31)
        val slots = FollowUpSchedule.slotsBefore(p, LocalDateTime.of(2026, 12, 1, 9, 0), times, 1)
        assertEquals(LocalDateTime.of(2026, 11, 30, 8, 0), slots.single())
    }

    @Test
    fun newProjectIsNotFlaggedForSlotsBeforeItExisted() {
        val p = project(ProjectEntity.CHECK_DAILY, FollowUpSession.MORNING.bit)
        val createdToday = LocalDateTime.of(2026, 11, 26, 10, 0)
        assertEquals(CheckState.OK, FollowUpSchedule.state(p, null, createdToday, LocalDateTime.of(2026, 11, 26, 11, 0), times))
    }

    @Test
    fun currentAndNextSession() {
        assertEquals(null, times.current(LocalTime.of(7, 0)))
        assertEquals(FollowUpSession.NOON, times.current(LocalTime.of(13, 0)))
        assertEquals(LocalDateTime.of(2026, 11, 27, 8, 0), times.next(LocalDateTime.of(2026, 11, 26, 17, 0)))
    }
}
