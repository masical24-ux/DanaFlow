package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object Formatters {
    private val indonesiaLocale = Locale.forLanguageTag("id-ID")

    private val numberFormatLocal = ThreadLocal.withInitial {
        NumberFormat.getNumberInstance(indonesiaLocale).apply {
            maximumFractionDigits = 0
        }
    }

    private val dateFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("dd/MM/yyyy", indonesiaLocale)
    }

    private val dateTimeFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("dd/MM/yyyy HH:mm", indonesiaLocale)
    }

    private val monthYearFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("MMMM yyyy", indonesiaLocale)
    }

    private val shortMonthFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("MMM", indonesiaLocale)
    }

    private val spreadsheetIdRegex = Regex("""/spreadsheets/d/([a-zA-Z0-9-_]+)""")

    fun formatRupiah(amount: Long): String {
        val absValue = kotlin.math.abs(amount)
        val formatted = numberFormatLocal.get()!!.format(absValue)
        return if (amount < 0) "-Rp $formatted" else "Rp $formatted"
    }

    fun formatRupiahSigned(amount: Long, isIncome: Boolean): String {
        val formatted = numberFormatLocal.get()!!.format(kotlin.math.abs(amount))
        return if (isIncome) "+Rp $formatted" else "-Rp $formatted"
    }

    fun formatThousandsInput(digitsOnly: String): String {
        val value = digitsOnly.toLongOrNull() ?: return ""
        return numberFormatLocal.get()!!.format(value)
    }

    fun formatDateId(epochMillis: Long): String {
        return dateFormatLocal.get()!!.format(Date(epochMillis))
    }

    fun formatDateTimeId(epochMillis: Long): String {
        return dateTimeFormatLocal.get()!!.format(Date(epochMillis))
    }

    fun formatMonthYearId(monthZeroBased: Int, year: Int): String {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
        }
        return monthYearFormatLocal.get()!!.format(cal.time)
            .replaceFirstChar { it.uppercase(indonesiaLocale) }
    }

    fun formatShortMonth(monthZeroBased: Int): String {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, 2024)
            set(Calendar.MONTH, monthZeroBased)
        }
        return shortMonthFormatLocal.get()!!.format(cal.time)
    }

    fun parseDateIdToEpoch(dateStr: String): Long? {
        val trimmed = dateStr.trim()
        val formats = listOf("dd/MM/yyyy", "yyyy-MM-dd", "d/M/yyyy", "dd-MM-yyyy")
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, indonesiaLocale).apply { isLenient = false }
                val parsed = sdf.parse(trimmed)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next
            }
        }
        return null
    }

    fun extractSpreadsheetId(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val match = spreadsheetIdRegex.find(trimmed)
        return match?.groupValues?.getOrNull(1) ?: trimmed
    }

    fun startOfDayMillis(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    /**
     * Material 3 DatePicker returns UTC midnight millis for the selected calendar date.
     * Convert to local noon on the exact same calendar Y/M/D to prevent day shifts in negative/positive UTC offsets.
     */
    fun utcDatePickerMillisToLocalNoon(utcMillis: Long): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val localCal = Calendar.getInstance().apply {
            clear()
            set(
                utcCal.get(Calendar.YEAR),
                utcCal.get(Calendar.MONTH),
                utcCal.get(Calendar.DAY_OF_MONTH),
                12,
                0,
                0
            )
        }
        return localCal.timeInMillis
    }

    /**
     * Converts a local epoch timestamp to UTC midnight millis matching Material 3 DatePicker initialSelectedDateMillis.
     */
    fun localMillisToUtcDatePickerMillis(localMillis: Long): Long {
        val localCal = Calendar.getInstance().apply {
            timeInMillis = localMillis
        }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0
            )
        }
        return utcCal.timeInMillis
    }

    fun advanceRecurringDueMillis(
        currentDueMillis: Long,
        frequency: com.example.data.model.RecurringFrequency
    ): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = currentDueMillis }
        when (frequency) {
            com.example.data.model.RecurringFrequency.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
            com.example.data.model.RecurringFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            com.example.data.model.RecurringFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            com.example.data.model.RecurringFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }

    fun daysUntil(targetEpochMillis: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val targetStart = startOfDayMillis(targetEpochMillis)
        val todayStart = startOfDayMillis(nowMillis)
        val diff = targetStart - todayStart
        return kotlin.math.round(diff.toDouble() / 86_400_000.0).toInt()
    }

    fun monthKey(epochMillis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        return monthKey(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }

    fun monthKey(year: Int, monthZeroBased: Int): String {
        val m = (monthZeroBased + 1).coerceIn(1, 12)
        return String.format(Locale.US, "%04d-%02d", year, m)
    }

    fun monthRangeMillis(year: Int, monthZeroBased: Int): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            clear()
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
        }
        val start = startOfDayMillis(cal.timeInMillis)
        cal.set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
        val end = endOfDayMillis(cal.timeInMillis)
        return start to end
    }

    fun weekRangeMillis(anchorMillis: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val cal = Calendar.getInstance().apply {
            timeInMillis = anchorMillis
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        val start = startOfDayMillis(cal.timeInMillis)
        cal.add(Calendar.DAY_OF_YEAR, 6)
        val end = endOfDayMillis(cal.timeInMillis)
        return start to end
    }
}
