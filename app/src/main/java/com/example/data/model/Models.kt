package com.example.data.model

import java.text.DecimalFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

object DefaultCategories {
  val expense = listOf(
    "Food",
    "Groceries",
    "Rent",
    "Utilities",
    "Transport",
    "Mobile & Internet",
    "Health",
    "Education",
    "Family",
    "Shopping",
    "Charity",
    "Entertainment",
    "Loan & debt",
    "Other expense",
  )

  val income = listOf(
    "Salary",
    "Freelance",
    "Business",
    "Gift",
    "Refund",
    "Other income",
  )
}

data class UserSettings(
  val openingBalance: Double = 0.0,
  val currencySymbol: String = "৳",
  val expenseCategories: List<String> = DefaultCategories.expense,
  val incomeCategories: List<String> = DefaultCategories.income,
  val themeId: String = "auto",
  val customBgHex: String = "#F5F4EF",
  val customAccHex: String = "#1F5F4A",
  val cycleStartDay: Int = 25,
)

data class TransactionEntry(
  val id: String = "",
  val type: String = "exp", // "exp" or "inc"
  val date: String = "", // "YYYY-MM-DD"
  val category: String = "",
  val amount: Double = 0.0,
  val note: String = "",
  val clientTs: Long = 0L,
)

data class ChecklistItem(
  val text: String = "",
  val done: Boolean = false,
)

data class KeepNote(
  val id: String = "",
  val noteType: String = "text", // "text" or "list"
  val title: String = "",
  val body: String = "",
  val items: List<ChecklistItem> = emptyList(),
  val photos: List<String> = emptyList(),
  val sortOrderTs: Long = 0L,
)

data class ExtraField(
  val key: String = "",
  val value: String = "",
)

data class ContactProfile(
  val photoBase64: String = "",
  val firstName: String = "",
  val lastName: String = "",
  val dob: String = "",
  val phones: List<String> = listOf("", ""),
  val addressLines: List<String> = listOf("", "", "", "", ""),
  val workLines: List<String> = listOf("", "", "", "", ""),
  val socials: List<String> = listOf(""),
  val extras: List<ExtraField> = emptyList(),
)

object CycleMath {
  private val monthShortFmt = SimpleDateFormat("MMM", Locale.ENGLISH)
  private val fullDateFmt = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH)
  private val dayHeaderFmt = SimpleDateFormat("EEE, d MMM", Locale.ENGLISH)

  fun todayIso(): String {
    val cal = Calendar.getInstance()
    return formatIso(
      cal.get(Calendar.YEAR),
      cal.get(Calendar.MONTH) + 1,
      cal.get(Calendar.DAY_OF_MONTH),
    )
  }

  fun formatIso(year: Int, month1to12: Int, day: Int): String =
    String.format(Locale.US, "%04d-%02d-%02d", year, month1to12, day)

  fun parseIso(iso: String): Triple<Int, Int, Int>? {
    val parts = iso.split("-")
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31) return null
    return Triple(y, m, d)
  }

  private fun daysInMonth(year: Int, month1to12: Int): Int {
    val cal = Calendar.getInstance().apply {
      set(year, month1to12 - 1, 1, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
  }

  private fun effectiveDay(year: Int, month1to12: Int, startDay: Int): Int =
    startDay.coerceIn(1, 31).coerceAtMost(daysInMonth(year, month1to12))

  fun ordinal(day: Int): String {
    val d = day.coerceIn(1, 31)
    if (d in 11..13) return "${d}th"
    return when (d % 10) {
      1 -> "${d}st"
      2 -> "${d}nd"
      3 -> "${d}rd"
      else -> "${d}th"
    }
  }

  fun cycleShortRangeLabel(startDay: Int): String {
    val d = startDay.coerceIn(1, 31)
    return if (d == 1) "1st – End" else "${ordinal(d)} – ${ordinal(d - 1)}"
  }

  fun cycleHeaderTitle(startDay: Int): String =
    "MONTH (${cycleShortRangeLabel(startDay).uppercase()})"

  /**
   * Pay-cycle month starts on [startDay] (1..31, clamped to month length) of month M
   * and ends the day before the next cycle starts.
   * Returns key "YYYY-MM" for the month it starts in.
   */
  fun cycleKeyForDate(iso: String, startDay: Int = 25): String {
    val parsed = parseIso(iso) ?: return currentCycleKey(startDay)
    var y = parsed.first
    var m = parsed.second
    val d = parsed.third
    val effStart = effectiveDay(y, m, startDay)
    if (d < effStart) {
      m -= 1
      if (m < 1) {
        m = 12
        y -= 1
      }
    }
    return String.format(Locale.US, "%04d-%02d", y, m)
  }

  fun currentCycleKey(startDay: Int = 25): String = cycleKeyForDate(todayIso(), startDay)

  fun shiftCycleKey(cycleKey: String, deltaMonths: Int): String {
    val parts = cycleKey.split("-")
    var y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    var m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    m += deltaMonths
    while (m < 1) {
      m += 12
      y -= 1
    }
    while (m > 12) {
      m -= 12
      y += 1
    }
    return String.format(Locale.US, "%04d-%02d", y, m)
  }

  private fun cycleBounds(cycleKey: String, startDay: Int): Pair<Calendar, Calendar> {
    val parts = cycleKey.split("-")
    val y = parts.getOrNull(0)?.toIntOrNull() ?: 2026
    val m = parts.getOrNull(1)?.toIntOrNull() ?: 1
    val startEff = effectiveDay(y, m, startDay)
    val start = Calendar.getInstance().apply {
      set(y, m - 1, startEff, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    val nextKey = shiftCycleKey(cycleKey, 1)
    val nextParts = nextKey.split("-")
    val ny = nextParts[0].toInt()
    val nm = nextParts[1].toInt()
    val nextStartEff = effectiveDay(ny, nm, startDay)
    val end = Calendar.getInstance().apply {
      set(ny, nm - 1, nextStartEff, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
      add(Calendar.DAY_OF_MONTH, -1)
    }
    return start to end
  }

  fun cycleRangeLabel(cycleKey: String, startDay: Int = 25): String {
    val (start, end) = cycleBounds(cycleKey, startDay)
    return "${fullDateFmt.format(start.time)} – ${fullDateFmt.format(end.time)}"
  }

  fun formatDayHeader(iso: String): String {
    val p = parseIso(iso) ?: return iso
    val cal = Calendar.getInstance().apply {
      set(p.first, p.second - 1, p.third, 0, 0, 0)
      set(Calendar.MILLISECOND, 0)
    }
    return dayHeaderFmt.format(cal.time)
  }

  data class CalendarCell(
    val isoDate: String?,
    val dayNumber: Int,
    val monthTag: String?,
    val isToday: Boolean,
  )

  fun buildCycleCalendarCells(cycleKey: String, startDay: Int = 25): List<CalendarCell> {
    val (start, end) = cycleBounds(cycleKey, startDay)
    val startDayNum = start.get(Calendar.DAY_OF_MONTH)
    val today = todayIso()
    val cells = mutableListOf<CalendarCell>()
    val dow = start.get(Calendar.DAY_OF_WEEK)
    val leadingPads = (dow + 5) % 7
    repeat(leadingPads) {
      cells.add(CalendarCell(isoDate = null, dayNumber = 0, monthTag = null, isToday = false))
    }
    val cursor = start.clone() as Calendar
    var isFirstCell = true
    while (!cursor.after(end)) {
      val cy = cursor.get(Calendar.YEAR)
      val cm = cursor.get(Calendar.MONTH) + 1
      val cd = cursor.get(Calendar.DAY_OF_MONTH)
      val iso = formatIso(cy, cm, cd)
      val mTag = if (isFirstCell || cd == 1 || (cd == startDayNum && isFirstCell)) {
        monthShortFmt.format(cursor.time)
      } else {
        null
      }
      isFirstCell = false
      cells.add(
        CalendarCell(
          isoDate = iso,
          dayNumber = cd,
          monthTag = mTag,
          isToday = iso == today,
        )
      )
      cursor.add(Calendar.DAY_OF_MONTH, 1)
    }
    return cells
  }

  fun formatMoney(amount: Double, currencySymbol: String): String {
    val nf = NumberFormat.getNumberInstance(Locale.getDefault()).apply {
      maximumFractionDigits = 2
      minimumFractionDigits = 0
    }
    val absStr = nf.format(abs(amount))
    val curPrefix = if (currencySymbol.isNotBlank()) "${currencySymbol.trim()} " else ""
    return "$curPrefix$absStr"
  }

  fun formatSignedMoney(amount: Double, currencySymbol: String): String {
    val sign = if (amount < -0.0001) "−" else ""
    return "$sign${formatMoney(amount, currencySymbol)}"
  }

  fun formatCompactValue(amount: Double): String {
    val v = abs(amount)
    val df = DecimalFormat("0.#")
    return when {
      v >= 1_000_000 -> "${df.format(v / 1_000_000)}M"
      v >= 1_000 -> "${df.format(v / 1_000)}K"
      else -> df.format(v)
    }
  }
}
