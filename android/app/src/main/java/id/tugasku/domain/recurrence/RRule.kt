package id.tugasku.domain.recurrence

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

enum class Freq { DAILY, WEEKLY, MONTHLY, YEARLY }

/** A weekday with an optional ordinal inside the month: 2MO = second Monday, -1FR = last Friday. */
data class WeekdayNum(val ordinal: Int?, val day: DayOfWeek)

/**
 * The RFC 5545 subset the app writes: FREQ, INTERVAL, BYDAY and BYMONTHDAY.
 * Day numbers past the end of a month fall on its last day, so "every 31st" still fires in February.
 */
data class RRule(
    val freq: Freq,
    val interval: Int = 1,
    val byDay: List<WeekdayNum> = emptyList(),
    val byMonthDay: List<Int> = emptyList(),
) {
    fun format(): String = buildString {
        append("FREQ=").append(freq.name)
        if (interval > 1) append(";INTERVAL=").append(interval)
        if (byDay.isNotEmpty()) {
            append(";BYDAY=")
            append(byDay.joinToString(",") { (it.ordinal?.toString() ?: "") + CODES.getValue(it.day) })
        }
        if (byMonthDay.isNotEmpty()) append(";BYMONTHDAY=").append(byMonthDay.joinToString(","))
    }

    fun matches(date: LocalDate, start: LocalDate): Boolean {
        if (date < start) return false
        return when (freq) {
            Freq.DAILY -> ChronoUnit.DAYS.between(start, date) % interval == 0L
            Freq.WEEKLY -> {
                val weeks = ChronoUnit.WEEKS.between(weekStart(start), weekStart(date))
                val days = byDay.map { it.day }.ifEmpty { listOf(start.dayOfWeek) }
                weeks % interval == 0L && date.dayOfWeek in days
            }
            Freq.MONTHLY -> {
                val months = ChronoUnit.MONTHS.between(start.withDayOfMonth(1), date.withDayOfMonth(1))
                months % interval == 0L && matchesInMonth(date, start)
            }
            Freq.YEARLY -> {
                val years = date.year - start.year
                years % interval == 0 && date.month == start.month && date.dayOfMonth == clamp(date, start.dayOfMonth)
            }
        }
    }

    /** First occurrence strictly after [after]; null if none within ten years. */
    fun nextAfter(start: LocalDate, after: LocalDate): LocalDate? {
        var date = maxOf(after.plusDays(1), start)
        val limit = after.plusYears(10)
        while (date <= limit) {
            if (matches(date, start)) return date
            date = date.plusDays(1)
        }
        return null
    }

    /** Next date counted from a completion day, for "N days after done" style repeats. */
    fun afterCompletion(completed: LocalDate): LocalDate = when (freq) {
        Freq.DAILY -> completed.plusDays(interval.toLong())
        Freq.WEEKLY -> completed.plusWeeks(interval.toLong())
        Freq.MONTHLY -> completed.plusMonths(interval.toLong())
        Freq.YEARLY -> completed.plusYears(interval.toLong())
    }

    private fun matchesInMonth(date: LocalDate, start: LocalDate): Boolean {
        if (byMonthDay.isNotEmpty()) return byMonthDay.any { date.dayOfMonth == clamp(date, it) }
        if (byDay.isNotEmpty()) {
            return byDay.any { wd ->
                when (val n = wd.ordinal) {
                    null -> date.dayOfWeek == wd.day
                    -1 -> date == date.with(TemporalAdjusters.lastInMonth(wd.day))
                    else -> date == date.with(TemporalAdjusters.dayOfWeekInMonth(n, wd.day))
                }
            }
        }
        return date.dayOfMonth == clamp(date, start.dayOfMonth)
    }

    private fun clamp(date: LocalDate, day: Int): Int = minOf(day, date.lengthOfMonth())

    private fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    companion object {
        private val CODES = mapOf(
            DayOfWeek.MONDAY to "MO", DayOfWeek.TUESDAY to "TU", DayOfWeek.WEDNESDAY to "WE",
            DayOfWeek.THURSDAY to "TH", DayOfWeek.FRIDAY to "FR", DayOfWeek.SATURDAY to "SA", DayOfWeek.SUNDAY to "SU",
        )
        private val DAYS = CODES.entries.associate { (k, v) -> v to k }

        fun parse(value: String?): RRule? {
            if (value.isNullOrBlank()) return null
            val parts = value.removePrefix("RRULE:").split(';').mapNotNull {
                val kv = it.split('=', limit = 2)
                if (kv.size == 2) kv[0].uppercase() to kv[1] else null
            }.toMap()
            val freq = parts["FREQ"]?.let { f -> Freq.entries.firstOrNull { it.name == f.uppercase() } } ?: return null
            val interval = parts["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            val byDay = parts["BYDAY"]?.split(',')?.mapNotNull { token ->
                val code = token.takeLast(2).uppercase()
                val day = DAYS[code] ?: return@mapNotNull null
                WeekdayNum(token.dropLast(2).takeIf { it.isNotEmpty() }?.toIntOrNull(), day)
            }.orEmpty()
            val byMonthDay = parts["BYMONTHDAY"]?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty()
            return RRule(freq, interval, byDay, byMonthDay)
        }
    }
}
