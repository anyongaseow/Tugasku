package id.tugasku.domain.parser

import id.tugasku.domain.recurrence.Freq
import id.tugasku.domain.recurrence.RRule
import id.tugasku.domain.recurrence.WeekdayNum
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

enum class TokenType { DATE, TIME, RECURRENCE, PROJECT, LABEL, PRIORITY, SOMEDAY }

data class Token(val type: TokenType, val start: Int, val end: Int, val text: String)

data class ParsedTask(
    val title: String,
    val startDate: LocalDate? = null,
    val startTime: LocalTime? = null,
    val durationMinutes: Int? = null,
    val rrule: RRule? = null,
    val repeatFromCompletion: Boolean = false,
    val project: String? = null,
    val labels: List<String> = emptyList(),
    val priority: Int? = null,
    val someday: Boolean = false,
    val tokens: List<Token> = emptyList(),
)

/**
 * Rule-based Indonesian/English quick-add parser. Runs on every device, no model needed.
 * Each rule claims the first span it matches; claimed spans are removed from the title.
 * [ignored] holds token texts the user dismissed, which are then kept as plain title words.
 */
object QuickAddParser {
    private const val B = "(?<![\\p{L}\\p{N}#@])"
    private const val E = "(?![\\p{L}\\p{N}])"

    private val DAY_WORDS: Map<String, DayOfWeek> = mapOf(
        "senin" to DayOfWeek.MONDAY, "selasa" to DayOfWeek.TUESDAY, "rabu" to DayOfWeek.WEDNESDAY,
        "kamis" to DayOfWeek.THURSDAY, "jumat" to DayOfWeek.FRIDAY, "jum'at" to DayOfWeek.FRIDAY,
        "sabtu" to DayOfWeek.SATURDAY, "minggu" to DayOfWeek.SUNDAY, "ahad" to DayOfWeek.SUNDAY,
        "monday" to DayOfWeek.MONDAY, "tuesday" to DayOfWeek.TUESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "friday" to DayOfWeek.FRIDAY, "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY, "mon" to DayOfWeek.MONDAY, "tue" to DayOfWeek.TUESDAY,
        "wed" to DayOfWeek.WEDNESDAY, "thu" to DayOfWeek.THURSDAY, "fri" to DayOfWeek.FRIDAY,
        "sat" to DayOfWeek.SATURDAY, "sun" to DayOfWeek.SUNDAY,
    )

    private val MONTH_WORDS: Map<String, Int> = mapOf(
        "januari" to 1, "jan" to 1, "january" to 1, "februari" to 2, "feb" to 2, "february" to 2,
        "maret" to 3, "mar" to 3, "march" to 3, "april" to 4, "apr" to 4, "mei" to 5, "may" to 5,
        "juni" to 6, "jun" to 6, "june" to 6, "juli" to 7, "jul" to 7, "july" to 7,
        "agustus" to 8, "agu" to 8, "agt" to 8, "aug" to 8, "august" to 8,
        "september" to 9, "sep" to 9, "sept" to 9, "oktober" to 10, "okt" to 10, "oct" to 10, "october" to 10,
        "november" to 11, "nov" to 11, "desember" to 12, "des" to 12, "dec" to 12, "december" to 12,
    )

    private val dayAlt = DAY_WORDS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private val monthAlt = MONTH_WORDS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
    private const val EVERY = "(?:setiap|tiap|every)"

    private fun rx(pattern: String) = Regex(pattern, setOf(RegexOption.IGNORE_CASE))

    private val reAfterDone = rx("$B$EVERY\\s+(\\d+)\\s+(hari|minggu|bulan|days?|weeks?|months?)\\s+(?:setelah selesai|after (?:completion|done))$E")
    private val reEveryN = rx("$B$EVERY\\s+(\\d+)\\s+(hari|minggu|bulan|tahun|days?|weeks?|months?|years?)$E")
    private val reWeekday = rx("$B(?:$EVERY\\s+hari\\s+kerja|every\\s+weekday|setiap\\s+weekday)$E")
    private val reEveryDays = rx("$B$EVERY\\s+((?:hari\\s+)?(?:$dayAlt)(?:\\s*(?:,|dan|and|&)\\s*(?:hari\\s+)?(?:$dayAlt))*)$E")
    private val reDayWord = rx("$B($dayAlt)$E")
    private val reEveryMonthDay = rx("$B(?:$EVERY\\s+tanggal\\s+(\\d{1,2})|every\\s+(\\d{1,2})(?:st|nd|rd|th))$E")
    private val reEveryUnit = rx("$B(?:$EVERY\\s+(hari|minggu|bulan|tahun|day|week|month|year)|(daily|weekly|monthly|yearly|harian|mingguan|bulanan|tahunan))$E")

    private val reSomeday = rx("$B(suatu saat|kapan-kapan|kapan kapan|someday)$E")
    private val reRelative = rx("$B(hari ini|today|besok|tomorrow|lusa|minggu depan|next week|bulan depan|next month|tonight|nanti malam)$E")
    private val reInDays = rx("$B(?:dalam|in)\\s+(\\d+)\\s+(hari|minggu|days?|weeks?)$E")
    private val reNamedDay = rx("$B(?:(?:hari\\s+)?($dayAlt)(\\s+depan)?|(next\\s+)($dayAlt))$E")
    private val reDayMonth = rx("$B(\\d{1,2})\\s+($monthAlt)(?:\\s+(\\d{4}))?$E")
    private val reMonthDay = rx("$B($monthAlt)\\s+(\\d{1,2})(?:,?\\s+(\\d{4}))?$E")
    private val reNumericDate = rx("$B(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?$E")

    private val reRange = rx("$B(?:(?:jam|pukul|at)\\s+)?(\\d{1,2})(?:[.:](\\d{2}))?\\s*-\\s*(\\d{1,2})(?:[.:](\\d{2}))?$E")
    private val reJam = rx("$B(?:jam|pukul)\\s+(\\d{1,2})(?:[.:](\\d{2}))?(?:\\s+(pagi|siang|sore|malam))?$E")
    private val reAmPm = rx("$B(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s?(am|pm)$E")
    private val reAt = rx("$B(?:at\\s+)(\\d{1,2})(?::(\\d{2}))?$E")
    private val reClock = rx("$B(\\d{1,2})[:.](\\d{2})$E")

    private val reProject = Regex("(?<![\\p{L}\\p{N}])#([\\p{L}\\p{N}_\\-]+)")
    private val reLabel = Regex("(?<![\\p{L}\\p{N}])@([\\p{L}\\p{N}_\\-]+)")
    private val rePriority = rx("$B(p[1-4])$E")

    fun parse(
        input: String,
        today: LocalDate,
        now: LocalTime = LocalTime.now(),
        ignored: Set<String> = emptySet(),
    ): ParsedTask {
        val claimed = BooleanArray(input.length)
        val tokens = mutableListOf<Token>()

        fun claim(regex: Regex, type: TokenType, accept: (MatchResult) -> Boolean = { true }): MatchResult? {
            val match = regex.findAll(input).firstOrNull { m ->
                m.value.isNotBlank() && m.value.trim() !in ignored && m.range.none { claimed[it] } && accept(m)
            } ?: return null
            match.range.forEach { claimed[it] = true }
            tokens += Token(type, match.range.first, match.range.last + 1, match.value)
            return match
        }

        var rrule: RRule? = null
        var fromCompletion = false
        claim(reAfterDone, TokenType.RECURRENCE)?.let {
            rrule = RRule(unitFreq(it.groupValues[2]), it.groupValues[1].toInt().coerceAtLeast(1))
            fromCompletion = true
        }
        if (rrule == null) claim(reEveryN, TokenType.RECURRENCE)?.let {
            rrule = RRule(unitFreq(it.groupValues[2]), it.groupValues[1].toInt().coerceAtLeast(1))
        }
        if (rrule == null) claim(reWeekday, TokenType.RECURRENCE)?.let {
            rrule = RRule(Freq.WEEKLY, byDay = listOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY).map { d -> WeekdayNum(null, d) })
        }
        // Bare "setiap minggu" means every week; only "setiap hari minggu" means Sundays.
        val everyDays = if (rrule != null) null else claim(reEveryDays, TokenType.RECURRENCE) { !it.groupValues[1].trim().equals("minggu", ignoreCase = true) }
        if (rrule == null) everyDays?.let { m ->
            val days = reDayWord.findAll(m.groupValues[1])
                .mapNotNull { DAY_WORDS[it.value.lowercase()] }.distinct().toList()
            rrule = RRule(Freq.WEEKLY, byDay = days.map { WeekdayNum(null, it) })
        }
        if (rrule == null) claim(reEveryMonthDay, TokenType.RECURRENCE)?.let {
            val day = (it.groupValues[1].ifEmpty { it.groupValues[2] }).toInt().coerceIn(1, 31)
            rrule = RRule(Freq.MONTHLY, byMonthDay = listOf(day))
        }
        if (rrule == null) claim(reEveryUnit, TokenType.RECURRENCE)?.let {
            rrule = RRule(unitFreq(it.groupValues[1].ifEmpty { it.groupValues[2] }))
        }

        var someday = false
        var date: LocalDate? = null
        var time: LocalTime? = null
        var duration: Int? = null

        if (claim(reSomeday, TokenType.SOMEDAY) != null) someday = true

        claim(reRelative, TokenType.DATE)?.let { m ->
            when (m.groupValues[1].lowercase()) {
                "hari ini", "today" -> date = today
                "besok", "tomorrow" -> date = today.plusDays(1)
                "lusa" -> date = today.plusDays(2)
                "minggu depan", "next week" -> date = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                "bulan depan", "next month" -> date = today.plusMonths(1).withDayOfMonth(1)
                "tonight", "nanti malam" -> {
                    date = today
                    time = LocalTime.of(19, 0)
                }
            }
        }
        if (date == null) claim(reInDays, TokenType.DATE)?.let {
            val n = it.groupValues[1].toLong()
            val unit = it.groupValues[2].lowercase()
            date = if (unit.startsWith("m") || unit.startsWith("w")) today.plusWeeks(n) else today.plusDays(n)
        }
        if (date == null) claim(reDayMonth, TokenType.DATE)?.let {
            date = buildDate(today, it.groupValues[1].toInt(), MONTH_WORDS.getValue(it.groupValues[2].lowercase()), it.groupValues[3])
        }
        if (date == null) claim(reMonthDay, TokenType.DATE)?.let {
            date = buildDate(today, it.groupValues[2].toInt(), MONTH_WORDS.getValue(it.groupValues[1].lowercase()), it.groupValues[3])
        }
        if (date == null) claim(reNumericDate, TokenType.DATE)?.let {
            date = buildDate(today, it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3])
        }
        if (date == null && rrule == null) claim(reNamedDay, TokenType.DATE)?.let {
            val word = (it.groupValues[1].ifEmpty { it.groupValues[4] }).lowercase()
            date = DAY_WORDS[word]?.let { d -> today.with(TemporalAdjusters.next(d)) }
        }

        if (time == null) claim(reRange, TokenType.TIME)?.let {
            val h1 = it.groupValues[1].toInt()
            val m1 = it.groupValues[2].ifEmpty { "0" }.toInt()
            val h2 = it.groupValues[3].toInt()
            val m2 = it.groupValues[4].ifEmpty { "0" }.toInt()
            if (h1 in 0..23 && h2 in 0..23 && m1 in 0..59 && m2 in 0..59) {
                time = LocalTime.of(h1, m1)
                val minutes = (h2 * 60 + m2) - (h1 * 60 + m1)
                duration = if (minutes > 0) minutes else minutes + 24 * 60
            } else {
                unclaimLast(tokens, claimed)
            }
        }
        if (time == null) claim(reJam, TokenType.TIME)?.let {
            time = indonesianTime(it.groupValues[1].toInt(), it.groupValues[2].ifEmpty { "0" }.toInt(), it.groupValues[3].lowercase())
            if (time == null) unclaimLast(tokens, claimed)
        }
        if (time == null) claim(reAmPm, TokenType.TIME)?.let {
            var h = it.groupValues[1].toInt()
            val m = it.groupValues[2].ifEmpty { "0" }.toInt()
            val pm = it.groupValues[3].equals("pm", ignoreCase = true)
            if (h in 1..12 && m in 0..59) {
                if (h == 12) h = 0
                time = LocalTime.of(if (pm) h + 12 else h, m)
            } else {
                unclaimLast(tokens, claimed)
            }
        }
        if (time == null) claim(reAt, TokenType.TIME)?.let {
            val h = it.groupValues[1].toInt()
            val m = it.groupValues[2].ifEmpty { "0" }.toInt()
            if (h in 0..23 && m in 0..59) time = LocalTime.of(h, m) else unclaimLast(tokens, claimed)
        }
        if (time == null) claim(reClock, TokenType.TIME)?.let {
            val h = it.groupValues[1].toInt()
            val m = it.groupValues[2].toInt()
            if (h in 0..23 && m in 0..59) time = LocalTime.of(h, m) else unclaimLast(tokens, claimed)
        }

        val project = claim(reProject, TokenType.PROJECT)?.groupValues?.get(1)?.replace('_', ' ')
        val labels = mutableListOf<String>()
        while (true) {
            val m = claim(reLabel, TokenType.LABEL) ?: break
            labels += m.groupValues[1]
        }
        val priority = claim(rePriority, TokenType.PRIORITY)?.groupValues?.get(1)?.drop(1)?.toInt()

        if (date == null && time != null) {
            date = if (time!! > now || rrule != null) today else today.plusDays(1)
        }
        val schedule = rrule
        if (date == null && schedule != null) {
            date = schedule.nextAfter(today, today.minusDays(1))
        }
        if (date != null) someday = false

        val title = buildString {
            input.forEachIndexed { i, c -> append(if (claimed[i]) ' ' else c) }
        }.replace(Regex("\\s+"), " ").trim()

        return ParsedTask(
            title = title,
            startDate = date,
            startTime = time,
            durationMinutes = duration,
            rrule = rrule,
            repeatFromCompletion = fromCompletion,
            project = project,
            labels = labels,
            priority = priority,
            someday = someday,
            tokens = tokens.sortedBy { it.start },
        )
    }

    private fun unclaimLast(tokens: MutableList<Token>, claimed: BooleanArray) {
        val last = tokens.removeAt(tokens.lastIndex)
        for (i in last.start until last.end) claimed[i] = false
    }

    private fun unitFreq(word: String): Freq {
        val w = word.lowercase()
        return when {
            w.startsWith("hari") || w.startsWith("day") || w == "daily" || w == "harian" -> Freq.DAILY
            w.startsWith("minggu") || w.startsWith("week") || w == "mingguan" -> Freq.WEEKLY
            w.startsWith("bulan") || w.startsWith("month") || w == "bulanan" -> Freq.MONTHLY
            else -> Freq.YEARLY
        }
    }

    /** "jam 3 sore" = 15:00, "jam 12 malam" = 00:00, "jam 1 siang" = 13:00; no qualifier keeps the hour as typed. */
    private fun indonesianTime(hour: Int, minute: Int, part: String): LocalTime? {
        if (minute !in 0..59) return null
        val h = when (part) {
            "pagi" -> if (hour == 12) 0 else hour
            "siang" -> if (hour in 1..10) hour + 12 else hour
            "sore" -> if (hour in 1..11) hour + 12 else hour
            "malam" -> when {
                hour == 12 -> 0
                hour in 5..11 -> hour + 12
                else -> hour
            }
            else -> hour
        }
        return if (h in 0..23) LocalTime.of(h, minute) else null
    }

    private fun buildDate(today: LocalDate, day: Int, month: Int, yearText: String): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val explicitYear = yearText.toIntOrNull()?.let { if (it < 100) 2000 + it else it }
        val year = explicitYear ?: today.year
        val candidate = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        return if (explicitYear == null && candidate < today) candidate.plusYears(1) else candidate
    }
}
