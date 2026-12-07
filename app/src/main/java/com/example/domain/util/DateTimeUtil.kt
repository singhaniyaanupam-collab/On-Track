package com.example.domain.util

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object DateTimeUtil {

    private val MONTH_NAMES = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    private val DAY_SHORT_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun todayIso(): String {
        val cal = Calendar.getInstance()
        return formatCalendarIso(cal)
    }

    fun formatCalendarIso(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun parseIsoToEpochDay(iso: String): Long? {
        val parts = iso.trim().split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, m - 1, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 86_400_000L
    }

    fun epochDayToIso(epochDay: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDay * 86_400_000L
        }
        return formatCalendarIso(cal)
    }

    fun millisToIsoUtc(utcMillis: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        return formatCalendarIso(cal)
    }

    fun isoToUtcMillis(iso: String): Long? {
        val epochDay = parseIsoToEpochDay(iso) ?: return null
        return epochDay * 86_400_000L
    }

    fun addDays(iso: String, deltaDays: Int): String {
        val day = parseIsoToEpochDay(iso) ?: return iso
        return epochDayToIso(day + deltaDays)
    }

    fun daysBetween(startIso: String, endIso: String): Int {
        val s = parseIsoToEpochDay(startIso) ?: return 0
        val e = parseIsoToEpochDay(endIso) ?: return 0
        return (e - s).toInt()
    }

    /**
     * Returns ISO day of week: 1 = Monday .. 7 = Sunday
     */
    fun dayOfWeekIso(iso: String): Int {
        val epochDay = parseIsoToEpochDay(iso) ?: return 1
        // 1970-01-01 was Thursday (4)
        val raw = ((epochDay + 3) % 7 + 7) % 7
        return (raw + 1).toInt()
    }

    fun dayShortName(dayIso: Int): String =
        DAY_SHORT_NAMES.getOrElse(dayIso - 1) { "Mon" }

    fun formatDateReadable(iso: String): String {
        val parts = iso.split("-")
        if (parts.size != 3) return iso
        val y = parts[0].toIntOrNull() ?: return iso
        val m = parts[1].toIntOrNull() ?: return iso
        val d = parts[2].toIntOrNull() ?: return iso
        val dow = dayShortName(dayOfWeekIso(iso))
        val monthName = MONTH_NAMES.getOrElse(m - 1) { "Jan" }
        return "$dow, $monthName $d, $y"
    }

    fun formatDateShort(iso: String): String {
        val parts = iso.split("-")
        if (parts.size != 3) return iso
        val m = parts[1].toIntOrNull() ?: return iso
        val d = parts[2].toIntOrNull() ?: return iso
        val monthName = MONTH_NAMES.getOrElse(m - 1) { "Jan" }
        return "$monthName $d"
    }

    fun formatTime12h(minutesSinceMidnight: Int): String {
        val clamped = ((minutesSinceMidnight % 1440) + 1440) % 1440
        val h24 = clamped / 60
        val min = clamped % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, min, amPm)
    }

    fun formatDuration(minutes: Int): String {
        val m = abs(minutes)
        val hrs = m / 60
        val rem = m % 60
        return when {
            hrs > 0 && rem > 0 -> "${hrs}h ${rem}m"
            hrs > 0 -> "${hrs}h"
            else -> "${rem}m"
        }
    }

    fun formatHoursDecimal(hours: Double): String {
        return String.format(Locale.US, "%.1f hrs", hours)
    }

    fun weekDaysAround(anchorIso: String): List<String> {
        val dow = dayOfWeekIso(anchorIso)
        val monday = addDays(anchorIso, -(dow - 1))
        return (0..6).map { addDays(monday, it) }
    }

    fun yearMonthOf(iso: String): Pair<Int, Int> {
        val parts = iso.split("-")
        if (parts.size != 3) return 2026 to 12
        val y = parts[0].toIntOrNull() ?: 2026
        val m = parts[1].toIntOrNull() ?: 12
        return y to m
    }

    fun monthTitle(year: Int, month: Int): String {
        val monthName = MONTH_NAMES.getOrElse(month - 1) { "Jan" }
        return "$monthName $year"
    }

    fun shiftMonth(year: Int, month: Int, delta: Int): Pair<Int, Int> {
        val total = year * 12 + (month - 1) + delta
        val newY = Math.floorDiv(total, 12)
        val newM = Math.floorMod(total, 12) + 1
        return newY to newM
    }

    fun daysInMonth(year: Int, month: Int): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, month - 1, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun monthFirstDayIso(year: Int, month: Int): String =
        String.format(Locale.US, "%04d-%02d-01", year, month)

    fun monthGridIsos(year: Int, month: Int): List<String?> {
        val firstIso = monthFirstDayIso(year, month)
        val leadingEmpty = dayOfWeekIso(firstIso) - 1 // 0 for Monday .. 6 for Sunday
        val count = daysInMonth(year, month)
        val cells = mutableListOf<String?>()
        repeat(leadingEmpty) { cells.add(null) }
        for (d in 1..count) {
            cells.add(String.format(Locale.US, "%04d-%02d-%02d", year, month, d))
        }
        while (cells.size % 7 != 0) cells.add(null)
        return cells
    }
}
