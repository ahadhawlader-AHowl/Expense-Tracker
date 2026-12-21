package com.example

import com.example.data.model.ChecklistItem
import com.example.data.model.ContactProfile
import com.example.data.model.CycleMath
import com.example.data.model.ExtraField
import com.example.data.model.KeepNote
import com.example.util.ExportUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

  @Test
  fun cycleKeyForDate_handlesStandardAndCustomStartDays() {
    // 1st of month = calendar month
    assertEquals("2026-02", CycleMath.cycleKeyForDate("2026-02-01", 1))
    assertEquals("2026-02", CycleMath.cycleKeyForDate("2026-02-28", 1))

    // 25th pay cycle (default)
    assertEquals("2026-01", CycleMath.cycleKeyForDate("2026-02-24", 25))
    assertEquals("2026-02", CycleMath.cycleKeyForDate("2026-02-25", 25))
    assertEquals("2025-12", CycleMath.cycleKeyForDate("2026-01-10", 25))

    // 31st clamped in shorter months (Feb 28 in non-leap year 2026, Feb 29 in leap year 2024)
    assertEquals("2026-02", CycleMath.cycleKeyForDate("2026-02-28", 31))
    assertEquals("2026-01", CycleMath.cycleKeyForDate("2026-02-27", 31))
    assertEquals("2024-02", CycleMath.cycleKeyForDate("2024-02-29", 31))
    assertEquals("2024-01", CycleMath.cycleKeyForDate("2024-02-28", 31))
  }

  @Test
  fun shiftCycleKey_wrapsAcrossYears() {
    assertEquals("2026-01", CycleMath.shiftCycleKey("2025-12", 1))
    assertEquals("2025-12", CycleMath.shiftCycleKey("2026-01", -1))
    assertEquals("2024-11", CycleMath.shiftCycleKey("2026-01", -14))
    assertEquals("2027-02", CycleMath.shiftCycleKey("2025-12", 14))
  }

  @Test
  fun cycleRangeLabel_formatsBoundsCorrectly() {
    assertEquals("25 Jan 2026 – 24 Feb 2026", CycleMath.cycleRangeLabel("2026-01", 25))
    assertEquals("1 Feb 2024 – 29 Feb 2024", CycleMath.cycleRangeLabel("2024-02", 1))
    assertEquals("15 Dec 2025 – 14 Jan 2026", CycleMath.cycleRangeLabel("2025-12", 15))
    assertEquals("29 Feb 2024 – 30 Mar 2024", CycleMath.cycleRangeLabel("2024-02", 31))
  }

  @Test
  fun cycleLabelsAndOrdinals_handleEdgeCases() {
    assertEquals("1st – End", CycleMath.cycleShortRangeLabel(1))
    assertEquals("11th – 10th", CycleMath.cycleShortRangeLabel(11))
    assertEquals("12th – 11th", CycleMath.cycleShortRangeLabel(12))
    assertEquals("13th – 12th", CycleMath.cycleShortRangeLabel(13))
    assertEquals("21st – 20th", CycleMath.cycleShortRangeLabel(21))
    assertEquals("22nd – 21st", CycleMath.cycleShortRangeLabel(22))
    assertEquals("23rd – 22nd", CycleMath.cycleShortRangeLabel(23))
    assertEquals("MONTH (25TH – 24TH)", CycleMath.cycleHeaderTitle(25))
  }

  @Test
  fun parseIso_validatesAndRejectsMalformedDates() {
    assertEquals(Triple(2026, 3, 15), CycleMath.parseIso("2026-03-15"))
    assertNull(CycleMath.parseIso("2026-13-01"))
    assertNull(CycleMath.parseIso("2026-00-10"))
    assertNull(CycleMath.parseIso("2026-05-32"))
    assertNull(CycleMath.parseIso("not-a-date"))
  }

  @Test
  fun buildCycleCalendarCells_spansExactCycleDays() {
    val cells = CycleMath.buildCycleCalendarCells("2026-01", 25)
    val dayCells = cells.filter { it.isoDate != null }
    assertEquals(31, dayCells.size)
    assertEquals("2026-01-25", dayCells.first().isoDate)
    assertEquals("Jan", dayCells.first().monthTag)
    assertEquals("2026-02-24", dayCells.last().isoDate)
    assertEquals("Feb", dayCells.first { it.isoDate == "2026-02-01" }.monthTag)

    // Calendar starts on Monday column -> leading blanks are Mon..DayOfWeek-1
    // 2026-01-25 is Sunday, so 6 blank leading pads (Mon..Sat)
    val leadingBlanks = cells.takeWhile { it.isoDate == null }.size
    assertEquals(6, leadingBlanks)
  }

  @Test
  fun moneyFormatting_formatsPositiveNegativeAndCompactValues() {
    assertEquals("৳ 1,250", CycleMath.formatMoney(1250.0, "৳"))
    assertEquals("−৳ 500.5", CycleMath.formatSignedMoney(-500.5, "৳"))
    assertEquals("1,250", CycleMath.formatMoney(1250.0, ""))
    assertEquals("1.5K", CycleMath.formatCompactValue(1500.0))
    assertEquals("2M", CycleMath.formatCompactValue(2_000_000.0))
    assertEquals("420", CycleMath.formatCompactValue(420.0))
  }

  @Test
  fun buildVCard_escapesFieldsAndPreservesDetails() {
    val profile = ContactProfile(
      firstName = "Ahad",
      lastName = "Hawlader, Jr.",
      dob = "1998-05-20",
      phones = listOf("01884554812", ""),
      addressLines = listOf("House 1; Road 2", "Khilgaon", "Dhaka", "Dhaka", "1219"),
      workLines = listOf("BRAC", "Engineer", "Tech", "ext;42", "HQ"),
      socials = listOf("https://example.com"),
      extras = listOf(ExtraField("Note", "Line1\nLine2")),
    )
    val vcard = ExportUtils.buildVCard(profile)
    assertTrue(vcard.contains("BEGIN:VCARD"))
    assertTrue(vcard.contains("N:Hawlader\\, Jr.;Ahad;;;"))
    assertTrue(vcard.contains("FN:Ahad Hawlader\\, Jr."))
    assertTrue(vcard.contains("BDAY:19980520"))
    assertTrue(vcard.contains("TEL;TYPE=CELL:01884554812"))
    assertTrue(vcard.contains("ADR;TYPE=HOME:;;House 1\\; Road 2\\, Khilgaon;Dhaka;Dhaka;;1219"))
    assertTrue(vcard.contains("ORG:BRAC"))
    assertTrue(vcard.contains("TITLE:Engineer"))
    assertTrue(vcard.contains("URL:https://example.com"))
    assertTrue(vcard.contains("X-NOTE:Note: Line1\\nLine2"))
    assertTrue(vcard.contains("END:VCARD"))
  }

  @Test
  fun noteAsPlainText_formatsTextAndChecklistNotes() {
    val textNote = KeepNote(id = "1", noteType = "text", title = "Plan", body = "Buy milk")
    assertEquals("Plan\n\nBuy milk", ExportUtils.noteAsPlainText(textNote))

    val listNote = KeepNote(
      id = "2",
      noteType = "list",
      title = "Checklist",
      items = listOf(
        ChecklistItem("Pay rent", done = true),
        ChecklistItem("Groceries", done = false),
      ),
    )
    assertEquals("Checklist\n\n[x] Pay rent\n[ ] Groceries", ExportUtils.noteAsPlainText(listNote))
  }
}
