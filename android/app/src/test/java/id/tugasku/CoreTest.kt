package id.tugasku

import id.tugasku.core.FractionalIndex
import id.tugasku.core.Ids
import id.tugasku.data.backup.BackupManager
import id.tugasku.domain.recurrence.Freq
import id.tugasku.domain.recurrence.RRule
import id.tugasku.domain.recurrence.WeekdayNum
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RRuleTest {
    private val d = { y: Int, m: Int, day: Int -> LocalDate.of(y, m, day) }

    @Test
    fun formatAndParseRoundTrip() {
        val rules = listOf(
            RRule(Freq.DAILY),
            RRule(Freq.WEEKLY, 2, listOf(WeekdayNum(null, DayOfWeek.MONDAY), WeekdayNum(null, DayOfWeek.FRIDAY))),
            RRule(Freq.MONTHLY, byMonthDay = listOf(20)),
            RRule(Freq.MONTHLY, byDay = listOf(WeekdayNum(2, DayOfWeek.MONDAY))),
            RRule(Freq.MONTHLY, byDay = listOf(WeekdayNum(-1, DayOfWeek.FRIDAY))),
            RRule(Freq.YEARLY, 1),
        )
        for (r in rules) assertEquals(r, RRule.parse(r.format()))
        assertEquals(RRule(Freq.WEEKLY, 1, listOf(WeekdayNum(null, DayOfWeek.TUESDAY))), RRule.parse("RRULE:FREQ=WEEKLY;BYDAY=TU"))
    }

    @Test
    fun daily() {
        val r = RRule(Freq.DAILY, 3)
        assertEquals(d(2026, 1, 4), r.nextAfter(d(2026, 1, 1), d(2026, 1, 1)))
        assertEquals(d(2026, 1, 7), r.nextAfter(d(2026, 1, 1), d(2026, 1, 5)))
    }

    @Test
    fun weeklyByDayWithInterval() {
        val r = RRule(Freq.WEEKLY, 2, listOf(WeekdayNum(null, DayOfWeek.MONDAY), WeekdayNum(null, DayOfWeek.THURSDAY)))
        val start = d(2026, 11, 16)
        assertEquals(d(2026, 11, 19), r.nextAfter(start, start))
        assertEquals(d(2026, 11, 30), r.nextAfter(start, d(2026, 11, 19)))
    }

    @Test
    fun monthlyDayPastMonthEndFallsOnLastDay() {
        val r = RRule(Freq.MONTHLY, byMonthDay = listOf(31))
        val start = d(2026, 1, 31)
        assertEquals(d(2026, 2, 28), r.nextAfter(start, start))
        assertEquals(d(2026, 3, 31), r.nextAfter(start, d(2026, 2, 28)))
        assertEquals(d(2026, 4, 30), r.nextAfter(start, d(2026, 3, 31)))
    }

    @Test
    fun monthlyNthWeekday() {
        val second = RRule(Freq.MONTHLY, byDay = listOf(WeekdayNum(2, DayOfWeek.MONDAY)))
        assertEquals(d(2026, 12, 14), second.nextAfter(d(2026, 11, 9), d(2026, 11, 9)))
        val last = RRule(Freq.MONTHLY, byDay = listOf(WeekdayNum(-1, DayOfWeek.FRIDAY)))
        assertEquals(d(2026, 11, 27), last.nextAfter(d(2026, 11, 1), d(2026, 11, 1)))
    }

    @Test
    fun yearlyOnLeapDay() {
        val r = RRule(Freq.YEARLY)
        assertEquals(d(2025, 2, 28), r.nextAfter(d(2024, 2, 29), d(2024, 2, 29)))
        assertEquals(d(2028, 2, 29), r.nextAfter(d(2024, 2, 29), d(2027, 3, 1)))
    }

    @Test
    fun afterCompletionCountsFromCompletionDay() {
        assertEquals(d(2026, 11, 21), RRule(Freq.DAILY, 3).afterCompletion(d(2026, 11, 18)))
        assertEquals(d(2027, 2, 18), RRule(Freq.MONTHLY, 3).afterCompletion(d(2026, 11, 18)))
    }
}

class FractionalIndexTest {
    @Test
    fun keysStayOrderedUnderRepeatedInsertion() {
        val keys = mutableListOf(FractionalIndex.after(null))
        repeat(200) { keys += FractionalIndex.after(keys.last()) }
        repeat(200) { keys.add(0, FractionalIndex.before(keys.first())) }
        var a = keys[100]
        val b = keys[101]
        repeat(100) {
            val mid = FractionalIndex.between(a, b)
            assertTrue("$a < $mid < $b", a < mid && mid < b)
            a = mid
        }
        assertEquals(keys.sorted(), keys)
        assertTrue(keys.none { it.endsWith("0") })
    }
}

class IdsTest {
    @Test
    fun uuid7IsVersion7AndTimeOrdered() {
        val a = Ids.uuid7(1_700_000_000_000)
        val b = Ids.uuid7(1_700_000_000_001)
        assertEquals('7', a[14])
        assertTrue(a < b)
        assertEquals(36, a.length)
    }
}

class CsvTest {
    @Test
    fun quotedFieldsWithCommasNewlinesAndQuotes() {
        val text = "title,notes\r\n\"Beli, susu\",\"baris 1\nbaris 2\"\r\n\"Kata \"\"kutip\"\"\",x\n"
        val rows = BackupManager.parseCsv(text)
        assertEquals(listOf("title", "notes"), rows[0])
        assertEquals(listOf("Beli, susu", "baris 1\nbaris 2"), rows[1])
        assertEquals(listOf("Kata \"kutip\"", "x"), rows[2])
        assertEquals("\"a,b\"", BackupManager.csvEscape("a,b"))
    }
}
