package io.github.rosale137.happysilentroommate.schedule

import io.github.rosale137.happysilentroommate.settings.AutoMode
import java.util.Calendar
import java.util.TimeZone

/**
 * One quiet time: from [startMin] to [endMin] (minutes after midnight) on the weekdays in [days].
 * A time running past midnight belongs to the day it starts: "Fri 22:00–07:00" ends on Saturday.
 *
 * @param days bit 0 = Monday … bit 6 = Sunday.
 * @param mode how it starts; null = as set for all.
 * @param profileId the profile to listen with; null = keep the active one.
 */
data class QuietTime(
    val id: Int,
    val startMin: Int,
    val endMin: Int,
    val days: Int = ALL_DAYS,
    val enabled: Boolean = true,
    val mode: AutoMode? = null,
    val profileId: Int? = null,
) {
    init {
        require(startMin in 0 until MINUTES_PER_DAY && endMin in 0 until MINUTES_PER_DAY)
    }

    /** Same start and end: no quiet time. */
    val isEmpty: Boolean get() = startMin == endMin

    /** Takes part in the schedule: switched on, with a length and at least one weekday. */
    val isActive: Boolean get() = enabled && !isEmpty && days and ALL_DAYS != 0

    fun hasDay(day: Int): Boolean = days and (1 shl day) != 0

    fun withDay(day: Int, on: Boolean): QuietTime =
        copy(days = if (on) days or (1 shl day) else days and (1 shl day).inv())

    companion object {
        const val ALL_DAYS = 0b1111111
        const val MAX_COUNT = 5

        /** Monday = 0 … Sunday = 6. */
        val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")
        val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

        /** Monday = 0 … Sunday = 6, from a [Calendar]. */
        fun dayIndex(cal: Calendar): Int = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }
}

/** One quiet time on one day, as clock times. */
data class Occurrence(val time: QuietTime, val startMs: Long, val endMs: Long, val mode: AutoMode)

/** Quiet times that overlap or touch, merged: the app listens through without a break. */
data class Block(val startMs: Long, val endMs: Long, val occurrences: List<Occurrence>) {

    /** A quiet time in Standby has started by [nowMs]: listen without a tap. */
    fun startsByItself(nowMs: Long): Boolean =
        occurrences.any { it.mode == AutoMode.Standby && it.startMs <= nowMs }

    /**
     * The profile of the running quiet time that started last and has one; null = keep the active
     * profile. When a short one inside a longer one ends, the longer one's profile is back.
     */
    fun profileAt(nowMs: Long): Int? =
        occurrences.filter { it.startMs <= nowMs && nowMs < it.endMs && it.time.profileId != null }
            .maxByOrNull { it.startMs }?.time?.profileId
}

/**
 * The week of quiet times, computed from the clock. Pure logic, no Android, so it can be
 * unit-tested. Clock times are built from calendar fields, so daylight-saving changes are right.
 *
 * @param stoppedAtMs set by Stop: quiet times that started up to then are over, one that starts
 *   later still runs, even if it overlaps them.
 */
class QuietSchedule(
    private val times: List<QuietTime>,
    private val modeForAll: AutoMode,
    private val stoppedAtMs: Long = 0L,
) {

    private fun effectiveMode(t: QuietTime) = t.mode ?: modeForAll

    /** Some active quiet time starts by itself: the service waits in the background. */
    val usesStandby: Boolean get() = times.any { it.isActive && effectiveMode(it) == AutoMode.Standby }

    val isEmpty: Boolean get() = times.none { it.isActive }

    /** All occurrences from yesterday to a week ahead, by start time. */
    fun occurrences(nowMs: Long, zone: TimeZone): List<Occurrence> {
        val active = times.filter { it.isActive }
        if (active.isEmpty()) return emptyList()
        val result = mutableListOf<Occurrence>()
        for (offset in -1..8) {
            val day = Calendar.getInstance(zone).apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_MONTH, offset)
            }
            val index = QuietTime.dayIndex(day)
            for (t in active) {
                if (!t.hasDay(index)) continue
                val start = at(day, 0, t.startMin)
                val end = at(day, if (t.endMin > t.startMin) 0 else 1, t.endMin)
                result += Occurrence(t, start, end, effectiveMode(t))
            }
        }
        return result.sortedBy { it.startMs }
    }

    fun blocks(nowMs: Long, zone: TimeZone): List<Block> {
        val result = mutableListOf<Block>()
        for (o in occurrences(nowMs, zone)) {
            if (o.startMs <= stoppedAtMs) continue
            val last = result.lastOrNull()
            if (last != null && o.startMs <= last.endMs) {
                result[result.size - 1] = last.copy(endMs = maxOf(last.endMs, o.endMs), occurrences = last.occurrences + o)
            } else {
                result += Block(o.startMs, o.endMs, listOf(o))
            }
        }
        return result
    }

    /** The merged quiet time running at [nowMs], if any. */
    fun blockAt(nowMs: Long, zone: TimeZone): Block? =
        blocks(nowMs, zone).firstOrNull { nowMs >= it.startMs && nowMs < it.endMs }

    /** The next start of a merged quiet time after [nowMs]. */
    fun nextStart(nowMs: Long, zone: TimeZone): Block? =
        blocks(nowMs, zone).firstOrNull { it.startMs > nowMs }

    /** The next moment anything starts or ends, for the alarm. */
    fun nextBoundaryMs(nowMs: Long, zone: TimeZone): Long? =
        occurrences(nowMs, zone).flatMap { listOf(it.startMs, it.endMs) }.filter { it > nowMs }.minOrNull()

    companion object {
        /** "23:30". */
        fun clock(ms: Long, zone: TimeZone): String {
            val cal = Calendar.getInstance(zone).apply { timeInMillis = ms }
            return QuietWindow.format(cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE))
        }

        /** "23:30" today, otherwise with the weekday: "Fri 23:30". */
        fun dayClock(ms: Long, nowMs: Long, zone: TimeZone): String {
            val cal = Calendar.getInstance(zone).apply { timeInMillis = ms }
            val now = Calendar.getInstance(zone).apply { timeInMillis = nowMs }
            val sameDay = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
            return if (sameDay) clock(ms, zone) else "${QuietTime.DAY_NAMES[QuietTime.dayIndex(cal)]} ${clock(ms, zone)}"
        }
    }

    private fun at(day: Calendar, plusDays: Int, minuteOfDay: Int): Long =
        (day.clone() as Calendar).apply {
            add(Calendar.DAY_OF_MONTH, plusDays)
            set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
            set(Calendar.MINUTE, minuteOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
