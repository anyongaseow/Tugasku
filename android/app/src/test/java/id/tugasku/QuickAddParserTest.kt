package id.tugasku

import id.tugasku.domain.parser.QuickAddParser
import id.tugasku.domain.parser.TokenType
import id.tugasku.domain.recurrence.Freq
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class QuickAddParserTest {
    // A Wednesday, so "next Monday" and weekday names have unambiguous answers.
    private val today = LocalDate.of(2026, 11, 18)
    private val morning = LocalTime.of(8, 0)

    private fun parse(text: String) = QuickAddParser.parse(text, today, morning)

    @Test
    fun indonesianSentenceWithAllTokens() {
        val p = parse("rapat vendor besok jam 3 sore #kantor p1 @penting")
        assertEquals("rapat vendor", p.title)
        assertEquals(today.plusDays(1), p.startDate)
        assertEquals(LocalTime.of(15, 0), p.startTime)
        assertEquals("kantor", p.project)
        assertEquals(1, p.priority)
        assertEquals(listOf("penting"), p.labels)
    }

    @Test
    fun englishSentence() {
        val p = parse("call mom tomorrow at 7pm #family")
        assertEquals("call mom", p.title)
        assertEquals(today.plusDays(1), p.startDate)
        assertEquals(LocalTime.of(19, 0), p.startTime)
        assertEquals("family", p.project)
    }

    @Test
    fun relativeDays() {
        assertEquals(today, parse("bayar tagihan hari ini").startDate)
        assertEquals(today.plusDays(2), parse("servis motor lusa").startDate)
        assertEquals(LocalDate.of(2026, 11, 23), parse("laporan minggu depan").startDate)
        assertEquals(LocalDate.of(2026, 12, 1), parse("evaluasi bulan depan").startDate)
        assertEquals(today.plusDays(3), parse("kirim paket dalam 3 hari").startDate)
    }

    @Test
    fun namedWeekdays() {
        assertEquals(LocalDate.of(2026, 11, 23), parse("rapat senin").startDate)
        assertEquals(LocalDate.of(2026, 11, 20), parse("jumat depan presentasi").startDate)
        assertEquals(LocalDate.of(2026, 11, 24), parse("gym next tuesday").startDate)
    }

    @Test
    fun absoluteDates() {
        assertEquals(LocalDate.of(2026, 12, 20), parse("ulang tahun 20 des").startDate)
        assertEquals(LocalDate.of(2026, 12, 20), parse("ulang tahun 20 Desember").startDate)
        assertEquals(LocalDate.of(2027, 1, 5), parse("pajak 5 januari").startDate)
        assertEquals(LocalDate.of(2026, 12, 25), parse("libur 25/12").startDate)
        assertEquals(LocalDate.of(2027, 3, 1), parse("kontrak 1/3/2027").startDate)
        assertEquals(LocalDate.of(2026, 12, 3), parse("dentist dec 3").startDate)
    }

    @Test
    fun pastDateWithoutYearRollsToNextYear() {
        assertEquals(LocalDate.of(2027, 1, 10), parse("acara 10 jan").startDate)
        assertEquals(LocalDate.of(2027, 11, 1), parse("acara 1 november").startDate)
    }

    @Test
    fun indonesianDayParts() {
        assertEquals(LocalTime.of(7, 0), parse("olahraga jam 7 pagi").startTime)
        assertEquals(LocalTime.of(13, 0), parse("makan jam 1 siang").startTime)
        assertEquals(LocalTime.of(16, 30), parse("jemput anak jam 4.30 sore").startTime)
        assertEquals(LocalTime.of(20, 0), parse("belajar jam 8 malam").startTime)
        assertEquals(LocalTime.of(0, 0), parse("deploy jam 12 malam").startTime)
        assertEquals(LocalTime.of(9, 15), parse("standup pukul 09:15").startTime)
        assertEquals(LocalTime.of(14, 0), parse("review 14.00").startTime)
    }

    @Test
    fun timeAloneSchedulesTodayIfStillAhead() {
        val p = parse("telepon klien jam 10")
        assertEquals(today, p.startDate)
        assertEquals(LocalTime.of(10, 0), p.startTime)
        val late = QuickAddParser.parse("telepon klien jam 7", today, LocalTime.of(9, 0))
        assertEquals(today.plusDays(1), late.startDate)
    }

    @Test
    fun durationRange() {
        val p = parse("rapat 9-10 besok")
        assertEquals(LocalTime.of(9, 0), p.startTime)
        assertEquals(60, p.durationMinutes)
        val q = parse("workshop jam 13.30-15")
        assertEquals(LocalTime.of(13, 30), q.startTime)
        assertEquals(90, q.durationMinutes)
    }

    @Test
    fun recurrencePatterns() {
        assertEquals(Freq.DAILY, parse("minum vitamin setiap hari").rrule!!.freq)
        assertEquals(Freq.WEEKLY, parse("laporan tiap minggu").rrule!!.freq)
        assertTrue(parse("laporan tiap minggu").rrule!!.byDay.isEmpty())
        assertEquals(Freq.MONTHLY, parse("bayar kos setiap bulan").rrule!!.freq)
        assertEquals(Freq.YEARLY, parse("perpanjang SIM every year").rrule!!.freq)
        val electric = parse("bayar listrik tiap tanggal 20")
        assertEquals("bayar listrik", electric.title)
        assertEquals(Freq.MONTHLY, electric.rrule!!.freq)
        assertEquals(listOf(20), electric.rrule!!.byMonthDay)
        assertEquals(LocalDate.of(2026, 11, 20), electric.startDate)
    }

    @Test
    fun weekdayRecurrence() {
        val p = parse("piket setiap senin dan kamis")
        assertEquals("piket", p.title)
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), p.rrule!!.byDay.map { it.day })
        assertEquals(LocalDate.of(2026, 11, 19), p.startDate)
        val sunday = parse("ibadah setiap hari minggu")
        assertEquals(listOf(DayOfWeek.SUNDAY), sunday.rrule!!.byDay.map { it.day })
        val workdays = parse("absen setiap hari kerja jam 8 pagi")
        assertEquals(5, workdays.rrule!!.byDay.size)
        assertEquals(LocalTime.of(8, 0), workdays.startTime)
    }

    @Test
    fun intervalAndAfterCompletion() {
        val p = parse("ganti oli setiap 3 bulan")
        assertEquals(Freq.MONTHLY, p.rrule!!.freq)
        assertEquals(3, p.rrule!!.interval)
        assertFalse(p.repeatFromCompletion)
        val q = parse("siram tanaman setiap 2 hari setelah selesai")
        assertEquals(Freq.DAILY, q.rrule!!.freq)
        assertEquals(2, q.rrule!!.interval)
        assertTrue(q.repeatFromCompletion)
        assertEquals("siram tanaman", q.title)
    }

    @Test
    fun someday() {
        val p = parse("belajar gitar suatu saat")
        assertTrue(p.someday)
        assertNull(p.startDate)
        assertEquals("belajar gitar", p.title)
    }

    @Test
    fun ignoredTokensStayInTitle() {
        val p = QuickAddParser.parse("baca buku besok", today, morning, ignored = setOf("besok"))
        assertEquals("baca buku besok", p.title)
        assertNull(p.startDate)
    }

    @Test
    fun wordsInsideOtherWordsAreNotTokens() {
        val p = parse("kirim email ke marketing")
        assertEquals("kirim email ke marketing", p.title)
        assertNull(p.startDate)
        assertTrue(p.tokens.isEmpty())
        assertEquals("Rp 15.000 untuk parkir", parse("Rp 15.000 untuk parkir").title)
    }

    @Test
    fun tokenRangesPointAtTheirText() {
        val text = "rapat besok #kantor"
        val p = parse(text)
        for (t in p.tokens) assertEquals(t.text, text.substring(t.start, t.end))
        assertEquals(setOf(TokenType.DATE, TokenType.PROJECT), p.tokens.map { it.type }.toSet())
    }

    @Test
    fun corpusAccuracy() {
        val cases = listOf(
            "besok" to today.plusDays(1), "Besok" to today.plusDays(1), "tomorrow" to today.plusDays(1),
            "hari ini" to today, "today" to today, "lusa" to today.plusDays(2),
            "senin" to LocalDate.of(2026, 11, 23), "selasa" to LocalDate.of(2026, 11, 24),
            "rabu" to LocalDate.of(2026, 11, 25), "kamis" to LocalDate.of(2026, 11, 19),
            "jumat" to LocalDate.of(2026, 11, 20), "sabtu" to LocalDate.of(2026, 11, 21),
            "monday" to LocalDate.of(2026, 11, 23), "friday" to LocalDate.of(2026, 11, 20),
            "1 des" to LocalDate.of(2026, 12, 1), "31 desember" to LocalDate.of(2026, 12, 31),
            "17 agustus" to LocalDate.of(2027, 8, 17), "14 feb" to LocalDate.of(2027, 2, 14),
            "dalam 2 minggu" to today.plusWeeks(2), "in 5 days" to today.plusDays(5),
            "next week" to LocalDate.of(2026, 11, 23), "minggu depan" to LocalDate.of(2026, 11, 23),
        )
        val hits = cases.count { (phrase, expected) -> parse("tugas $phrase").startDate == expected }
        assertEquals(cases.size, hits)
    }
}
