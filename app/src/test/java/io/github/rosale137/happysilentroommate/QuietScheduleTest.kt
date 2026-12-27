package io.github.rosale137.happysilentroommate

import io.github.rosale137.happysilentroommate.schedule.QuietSchedule
import io.github.rosale137.happysilentroommate.schedule.QuietTime
import io.github.rosale137.happysilentroommate.settings.AutoMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class QuietScheduleTest {

    private val zone = TimeZone.getTimeZone("Europe/Berlin")

    /** Monday = 0 … Sunday = 6, as bits. */
    private fun days(vararg d: Int) = d.fold(0) { acc, i -> acc or (1 shl i) }

    /** 2026-12-28 is a Monday. */
    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = Calendar.DECEMBER, year: Int = 2026): Long =
        Calendar.getInstance(zone).apply {
            clear()
            set(year, month, day, hour, minute)
        }.timeInMillis

    private val weeknights = QuietTime(1, 22 * 60, 7 * 60, days(0, 1, 2, 3, 6))
    private val weekend = QuietTime(2, 23 * 60 + 30, 9 * 60, days(4, 5), mode = AutoMode.Reminder, profileId = 7)

    @Test
    fun aTimePastMidnightBelongsToTheDayItStarts() {
        val s = QuietSchedule(listOf(weeknights), AutoMode.Standby)
        assertNotNull(s.blockAt(at(28, 23), zone)) // Monday night
        assertNotNull(s.blockAt(at(29, 6, 59), zone)) // Tuesday early: still Monday's
        assertNull(s.blockAt(at(29, 7), zone)) // end is not included
        // Friday is not chosen: Friday night is free, Saturday morning too.
        assertNull(s.blockAt(at(1, 23, month = Calendar.JANUARY, year = 2027), zone))
        // Thursday night runs into Friday morning.
        assertNotNull(s.blockAt(at(1, 6, month = Calendar.JANUARY, year = 2027), zone))
    }

    @Test
    fun theNextStartSkipsDaysWithoutAQuietTime() {
        val s = QuietSchedule(listOf(weekend), AutoMode.Standby)
        val next = s.nextStart(at(28, 12), zone)!!
        assertEquals(at(1, 23, 30, month = Calendar.JANUARY, year = 2027), next.startMs) // Friday
        assertEquals("Fri 23:30", QuietSchedule.dayClock(next.startMs, at(28, 12), zone))
        assertEquals("23:30", QuietSchedule.dayClock(at(28, 23, 30), at(28, 12), zone))
    }

    @Test
    fun overlappingQuietTimesMergeIntoOne() {
        val evening = QuietTime(1, 20 * 60, 23 * 60)
        val night = QuietTime(2, 22 * 60, 6 * 60)
        val s = QuietSchedule(listOf(evening, night), AutoMode.Standby)
        val block = s.blockAt(at(28, 21), zone)!!
        assertEquals(at(28, 20), block.startMs)
        assertEquals(at(29, 6), block.endMs)
    }

    @Test
    fun theRunningQuietTimeThatStartedLastSetsTheProfile() {
        val long = QuietTime(1, 20 * 60, 6 * 60, profileId = 3)
        val inside = QuietTime(2, 22 * 60, 23 * 60, profileId = 4)
        val s = QuietSchedule(listOf(long, inside), AutoMode.Standby)
        fun profile(ms: Long) = s.blockAt(ms, zone)!!.profileAt(ms)
        assertEquals(3, profile(at(28, 21)))
        assertEquals(4, profile(at(28, 22)))
        assertEquals(3, profile(at(28, 23))) // back to the longer one
        // An inner one without a profile keeps the longer one's.
        val keep = QuietSchedule(listOf(long, inside.copy(profileId = null)), AutoMode.Standby)
        assertEquals(3, keep.blockAt(at(28, 22), zone)!!.profileAt(at(28, 22)))
    }

    @Test
    fun stopEndsOnlyTheQuietTimesAlreadyRunning() {
        val evening = QuietTime(1, 20 * 60, 23 * 60, profileId = 3)
        val night = QuietTime(2, 22 * 60, 6 * 60, mode = AutoMode.Reminder)
        val s = QuietSchedule(listOf(evening, night), AutoMode.Standby, stoppedAtMs = at(28, 21))
        assertNull(s.blockAt(at(28, 21), zone))
        assertNull(s.blockAt(at(28, 21, 59), zone))
        assertEquals(at(28, 22), s.nextStart(at(28, 21), zone)!!.startMs)
        // The second one starts on time, in its own mode, without the stopped one's profile.
        val block = s.blockAt(at(28, 22), zone)!!
        assertEquals(at(29, 6), block.endMs)
        assertFalse(block.startsByItself(at(28, 22)))
        assertNull(block.profileAt(at(28, 22)))
        // The next day the first one is back.
        assertNotNull(s.blockAt(at(29, 20), zone))
    }

    @Test
    fun stopWhileBothRunEndsBoth() {
        val evening = QuietTime(1, 20 * 60, 23 * 60)
        val night = QuietTime(2, 22 * 60, 6 * 60)
        val s = QuietSchedule(listOf(evening, night), AutoMode.Standby, stoppedAtMs = at(28, 22, 30))
        assertNull(s.blockAt(at(28, 22, 30), zone))
        assertNull(s.blockAt(at(29, 5), zone))
        assertEquals(at(29, 20), s.nextStart(at(28, 22, 30), zone)!!.startMs)
    }

    @Test
    fun standbyListensByItselfReminderWaitsForTheTap() {
        val s = QuietSchedule(listOf(weekend), AutoMode.Standby)
        val friday = at(1, 23, 45, month = Calendar.JANUARY, year = 2027)
        val block = s.blockAt(friday, zone)!!
        assertFalse(block.startsByItself(friday))
        assertEquals(7, block.profileAt(friday))
        assertFalse(s.usesStandby)
        assertTrue(QuietSchedule(listOf(weeknights), AutoMode.Standby).usesStandby)
        assertFalse(QuietSchedule(listOf(weeknights), AutoMode.Reminder).usesStandby)
    }

    @Test
    fun switchedOffEmptyOrDaylessQuietTimesDoNotCount() {
        val off = weeknights.copy(enabled = false)
        val empty = QuietTime(3, 600, 600)
        val noDays = weeknights.copy(id = 4, days = 0)
        val s = QuietSchedule(listOf(off, empty, noDays), AutoMode.Standby)
        assertTrue(s.isEmpty)
        assertNull(s.nextStart(at(28, 12), zone))
        assertNull(s.nextBoundaryMs(at(28, 12), zone))
    }

    @Test
    fun theAlarmComesAtTheNextStartOrEnd() {
        val s = QuietSchedule(listOf(weeknights), AutoMode.Standby)
        assertEquals(at(28, 22), s.nextBoundaryMs(at(28, 12), zone))
        assertEquals(at(29, 7), s.nextBoundaryMs(at(28, 22), zone))
    }

    @Test
    fun clockTimesStayRightOverTheDaylightSavingChange() {
        // Night of 28 to 29 March 2027: clocks go forward at 2:00 in Berlin.
        val s = QuietSchedule(listOf(QuietTime(1, 22 * 60, 7 * 60)), AutoMode.Standby)
        val block = s.blockAt(at(28, 23, month = Calendar.MARCH, year = 2027), zone)!!
        assertEquals(at(29, 7, month = Calendar.MARCH, year = 2027), block.endMs)
    }

    @Test
    fun weekdaysCanBeSwitchedOneByOne() {
        val t = QuietTime(1, 0, 60, days = 0).withDay(4, true).withDay(5, true).withDay(4, false)
        assertEquals(days(5), t.days)
    }
}
