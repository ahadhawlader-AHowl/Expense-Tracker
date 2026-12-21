package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.ContactProfile
import com.example.data.model.CycleMath
import com.example.data.model.KeepNote
import com.example.data.model.TransactionEntry
import com.example.data.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NoteFileFormat(val extension: String, val mimeType: String, val label: String) {
  PDF("pdf", "application/pdf", "PDF"),
  IMAGE("jpg", "image/jpeg", "Image"),
  HTML("html", "text/html", "HTML"),
}

object ExportUtils {
  suspend fun compressUriToBase64(context: Context, uri: Uri, maxDim: Int, quality: Int = 70): String? =
    withContext(Dispatchers.IO) {
      try {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
        var sample = 1
        while (longest / sample > maxDim * 2) {
          sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return@withContext null
        val scale = minOf(1f, maxDim.toFloat() / maxOf(decoded.width, decoded.height).toFloat())
        val outW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val outH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (outW != decoded.width || outH != decoded.height) {
          Bitmap.createScaledBitmap(decoded, outW, outH, true).also {
            if (it != decoded) decoded.recycle()
          }
        } else {
          decoded
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        scaled.recycle()
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
      } catch (_: Exception) {
        null
      }
    }

  fun decodeBase64Bitmap(base64: String): Bitmap? {
    if (base64.isBlank()) return null
    return try {
      val clean = if (base64.contains(",")) base64.substringAfter(",") else base64
      val bytes = Base64.decode(clean, Base64.DEFAULT)
      BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
      null
    }
  }

  private fun vcfEsc(s: String): String =
    s.replace("\\", "\\\\")
      .replace("\n", "\\n")
      .replace(";", "\\;")
      .replace(",", "\\,")

  fun buildVCard(profile: ContactProfile): String {
    val fn = profile.firstName.trim()
    val ln = profile.lastName.trim()
    val full = listOf(fn, ln).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { "Contact" }
    val lines = mutableListOf(
      "BEGIN:VCARD",
      "VERSION:3.0",
      "N:${vcfEsc(ln)};${vcfEsc(fn)};;;",
      "FN:${vcfEsc(full)}",
    )
    if (profile.dob.isNotBlank()) {
      lines.add("BDAY:${profile.dob.replace("-", "")}")
    }
    profile.phones.map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { idx, ph ->
      lines.add("TEL;TYPE=${if (idx == 0) "CELL" else "VOICE"}:${vcfEsc(ph)}")
    }
    val addr = profile.addressLines.map { it.trim() }
    if (addr.any { it.isNotEmpty() }) {
      val street = listOfNotNull(addr.getOrNull(0)?.takeIf { it.isNotEmpty() }, addr.getOrNull(1)?.takeIf { it.isNotEmpty() }).joinToString(", ")
      lines.add("ADR;TYPE=HOME:;;${vcfEsc(street)};${vcfEsc(addr.getOrElse(2) { "" })};${vcfEsc(addr.getOrElse(3) { "" })};;${vcfEsc(addr.getOrElse(4) { "" })}")
    }
    val w = profile.workLines.map { it.trim() }
    if (w.getOrElse(0) { "" }.isNotEmpty()) lines.add("ORG:${vcfEsc(w[0])}")
    if (w.getOrElse(1) { "" }.isNotEmpty()) lines.add("TITLE:${vcfEsc(w[1])}")
    val wNotes = listOfNotNull(
      w.getOrNull(2)?.takeIf { it.isNotEmpty() }?.let { "Dept: $it" },
      w.getOrNull(3)?.takeIf { it.isNotEmpty() }?.let { "Contact: $it" },
      w.getOrNull(4)?.takeIf { it.isNotEmpty() }?.let { "Office: $it" },
    )
    if (wNotes.isNotEmpty()) lines.add("NOTE:${vcfEsc(wNotes.joinToString(" | "))}")
    profile.socials.map { it.trim() }.filter { it.isNotEmpty() }.forEach { url ->
      lines.add("URL:${vcfEsc(url)}")
    }
    profile.extras.filter { it.key.isNotBlank() || it.value.isNotBlank() }.forEach { ex ->
      val line = (if (ex.key.isNotBlank()) "${ex.key.trim()}: " else "") + ex.value.trim()
      lines.add("X-NOTE:${vcfEsc(line)}")
    }
    if (profile.photoBase64.isNotBlank()) {
      val b64 = if (profile.photoBase64.contains(",")) profile.photoBase64.substringAfter(",") else profile.photoBase64
      lines.add("PHOTO;ENCODING=b;TYPE=JPEG:$b64")
    }
    lines.add("END:VCARD")
    return lines.joinToString("\r\n")
  }

  private fun writeSharedFile(context: Context, fileName: String, write: (FileOutputStream) -> Unit): Uri {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    val file = File(dir, fileName)
    FileOutputStream(file).use(write)
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  private fun launchShareChooser(
    context: Context,
    intent: Intent,
    title: String,
    clipLabel: String? = null,
    uri: Uri? = null,
  ): Boolean {
    return try {
      if (uri != null) {
        intent.clipData = ClipData.newRawUri(clipLabel ?: title, uri)
      }
      context.startActivity(Intent.createChooser(intent, title))
      true
    } catch (_: Exception) {
      false
    }
  }

  suspend fun shareVCard(context: Context, profile: ContactProfile): Boolean {
    return try {
      val vcf = buildVCard(profile)
      val base = profileSafeBaseName(profile)
      val uri = withContext(Dispatchers.IO) {
        writeSharedFile(context, "$base.vcf") { out ->
          out.write(vcf.toByteArray(Charsets.UTF_8))
        }
      }
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/x-vcard"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "$base.vcf")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Share vCard", "$base.vcf", uri)
    } catch (_: Exception) {
      false
    }
  }

  suspend fun shareProfileJpeg(context: Context, profile: ContactProfile): Boolean {
    return try {
      val lines = profileDetailLines(profile)
      val fullName = listOf(profile.firstName.trim(), profile.lastName.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .ifEmpty { "Profile Card" }

      val width = 800
      val padX = 56f
      val contentW = (width - padX * 2).toInt()
      val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#6A746E")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 14f
      }
      val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1C2420")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 21f
      }
      val layouts = lines.map { (k, v) ->
        val txt = v.ifBlank { " " }
        val sl = StaticLayout.Builder.obtain(txt, 0, txt.length, valPaint, contentW)
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(4f, 1.0f)
          .build()
        Triple(k, sl, 38f + sl.height + 16f)
      }
      val totalLinesH = layouts.sumOf { it.third.toDouble() }.toInt()
      val height = maxOf(420, 224 + totalLinesH)

      val base = profileSafeBaseName(profile)
      val uri = withContext(Dispatchers.IO) {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Outer paper bg
        paint.color = android.graphics.Color.parseColor("#F5F4EF")
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        // Card surface + border
        paint.color = android.graphics.Color.WHITE
        val cardRect = RectF(28f, 28f, width - 28f, height - 28f)
        canvas.drawRoundRect(cardRect, 24f, 24f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = android.graphics.Color.parseColor("#BEBAAE")
        canvas.drawRoundRect(cardRect, 24f, 24f, paint)
        paint.style = Paint.Style.FILL

        var textX = padX
        val avatar = decodeBase64Bitmap(profile.photoBase64)
        if (avatar != null) {
          canvas.save()
          val path = Path().apply { addCircle(padX + 46f, 102f, 46f, Path.Direction.CW) }
          canvas.clipPath(path)
          canvas.drawBitmap(avatar, null, Rect(padX.toInt(), 56, (padX + 92).toInt(), 148), paint)
          canvas.restore()
          avatar.recycle()
          textX = padX + 114f
        }

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.parseColor("#1C2420")
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          textSize = 34f
        }
        val nameAvail = (width - padX - textX).coerceAtLeast(120f)
        val nameStr = TextUtils.ellipsize(fullName, namePaint, nameAvail, TextUtils.TruncateAt.END).toString()
        canvas.drawText(nameStr, textX, 98f, namePaint)

        paint.color = android.graphics.Color.parseColor("#1F5F4A")
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = 16f
        canvas.drawText("CONTACT SUMMARY", textX, 128f, paint)

        var y = 186f
        layouts.forEach { (k, sl, rowH) ->
          canvas.drawText(k.uppercase(), padX, y + 14f, labelPaint)
          canvas.save()
          canvas.translate(padX, y + 22f)
          sl.draw(canvas)
          canvas.restore()
          y += rowH
        }

        val fileUri = writeSharedFile(context, "$base.jpg") { out ->
          bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        bmp.recycle()
        fileUri
      }

      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/jpeg"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "Contact Card")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Share Contact JPEG", "$base.jpg", uri)
    } catch (_: Exception) {
      false
    }
  }

  private fun profileDetailLines(profile: ContactProfile): List<Pair<String, String>> {
    val lines = mutableListOf<Pair<String, String>>()
    if (profile.dob.isNotBlank()) lines.add("Date of Birth" to profile.dob)
    profile.phones.map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { idx, p ->
      lines.add("Phone ${idx + 1}" to p)
    }
    val addrJoined = profile.addressLines.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
    if (addrJoined.isNotEmpty()) lines.add("Address" to addrJoined)
    val workJoined = profile.workLines.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" · ")
    if (workJoined.isNotEmpty()) lines.add("Work" to workJoined)
    profile.socials.map { it.trim() }.filter { it.isNotEmpty() }.forEachIndexed { idx, u ->
      lines.add("Social ${idx + 1}" to u)
    }
    profile.extras.filter { it.key.isNotBlank() || it.value.isNotBlank() }.forEach { ex ->
      lines.add((ex.key.trim().ifEmpty { "Detail" }) to ex.value.trim())
    }
    return lines
  }

  private fun profileSafeBaseName(profile: ContactProfile): String =
    listOf(profile.firstName, profile.lastName)
      .filter { it.isNotBlank() }
      .joinToString("_")
      .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
      .trim('_')
      .ifBlank { "contact" }
      .lowercase()

  fun profileAsHtml(profile: ContactProfile): String {
    val fullName = listOf(profile.firstName.trim(), profile.lastName.trim())
      .filter { it.isNotEmpty() }
      .joinToString(" ")
      .ifEmpty { "Profile Card" }
    val avatarImg = if (profile.photoBase64.isNotBlank()) {
      val cleanB64 = profile.photoBase64.replace(Regex("[^A-Za-z0-9+/=,:;/-]"), "")
      val src = if (cleanB64.startsWith("data:")) cleanB64 else "data:image/jpeg;base64,$cleanB64"
      "<img src=\"${escHtml(src)}\" alt=\"Avatar\" style=\"width:72px;height:72px;border-radius:50%;object-fit:cover;border:2px solid #BEBAAE;flex-shrink:0\">"
    } else ""
    val rowsHtml = profileDetailLines(profile).joinToString("") { (k, v) ->
      "<div style=\"padding:10px 0;border-bottom:1px solid #ECEAE3\">" +
        "<div style=\"font-size:11px;font-weight:700;letter-spacing:.06em;color:#6A746E;text-transform:uppercase\">${escHtml(k)}</div>" +
        "<div style=\"font-size:15px;color:#1C2420;margin-top:3px;word-break:break-word\">${escHtml(v)}</div>" +
        "</div>"
    }.ifEmpty {
      "<p style=\"color:#6A746E\">No contact details entered yet.</p>"
    }
    return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
      "<title>${escHtml(fullName)}</title></head>" +
      "<body style=\"margin:0;padding:24px;background:#ECEAE2;font:15px/1.5 system-ui,-apple-system,sans-serif;color:#1C2420\">" +
      "<div style=\"max-width:560px;margin:0 auto;background:#FFFFFF;border:1px solid #BEBAAE;border-radius:18px;padding:24px\">" +
      "<div style=\"display:flex;align-items:center;gap:16px;padding-bottom:16px;border-bottom:1px solid #BEBAAE\">" +
      avatarImg +
      "<div><h1 style=\"margin:0;font-size:22px;color:#1C2420\">${escHtml(fullName)}</h1>" +
      "<div style=\"font-size:12px;font-weight:700;letter-spacing:.08em;color:#1F5F4A;margin-top:4px\">CONTACT CARD</div></div>" +
      "</div>" + rowsHtml + "</div></body></html>"
  }

  suspend fun shareProfileHtml(context: Context, profile: ContactProfile): Boolean {
    return try {
      val base = profileSafeBaseName(profile)
      val fileName = "$base.html"
      val html = profileAsHtml(profile)
      val uri = withContext(Dispatchers.IO) {
        writeSharedFile(context, fileName) { out ->
          out.write(html.toByteArray(Charsets.UTF_8))
        }
      }
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/html"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Share Contact as HTML", fileName, uri)
    } catch (_: Exception) {
      false
    }
  }

  suspend fun shareProfilePdf(context: Context, profile: ContactProfile): Boolean {
    return try {
      val base = profileSafeBaseName(profile)
      val fileName = "$base.pdf"
      val fullName = listOf(profile.firstName.trim(), profile.lastName.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .ifEmpty { "Profile Card" }
      val lines = profileDetailLines(profile)

      val uri = withContext(Dispatchers.IO) {
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val contentWidth = (pageWidth - margin * 2).toInt()
        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.parseColor("#1C2420")
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          textSize = 20f
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.parseColor("#1F5F4A")
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          textSize = 10f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.parseColor("#6A746E")
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
          textSize = 9.5f
        }
        val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
          color = android.graphics.Color.parseColor("#1C2420")
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
          textSize = 12.5f
        }

        fun nextPage() {
          pdf.finishPage(page)
          pageNum += 1
          page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
          canvas = page.canvas
        }

        var y = margin
        var textX = margin
        val avatar = decodeBase64Bitmap(profile.photoBase64)
        if (avatar != null) {
          canvas.save()
          val path = Path().apply { addCircle(margin + 28f, y + 28f, 28f, Path.Direction.CW) }
          canvas.clipPath(path)
          canvas.drawBitmap(avatar, null, Rect(margin.toInt(), y.toInt(), (margin + 56).toInt(), (y + 56).toInt()), paint)
          canvas.restore()
          avatar.recycle()
          textX = margin + 70f
        }

        val nameAvail = (pageWidth - margin - textX).coerceAtLeast(100f)
        val nameStr = TextUtils.ellipsize(fullName, namePaint, nameAvail, TextUtils.TruncateAt.END).toString()
        canvas.drawText(nameStr, textX, y + 24f, namePaint)
        canvas.drawText("CONTACT SUMMARY", textX, y + 42f, subPaint)
        y += 72f

        paint.color = android.graphics.Color.parseColor("#BEBAAE")
        paint.strokeWidth = 1f
        canvas.drawLine(margin, y, pageWidth - margin, y, paint)
        y += 18f

        if (lines.isEmpty()) {
          canvas.drawText("No contact details entered yet.", margin, y + 14f, valPaint)
        } else {
          lines.forEach { (k, v) ->
            val sl = StaticLayout.Builder.obtain(v, 0, v.length, valPaint, contentWidth)
              .setAlignment(Layout.Alignment.ALIGN_NORMAL)
              .setLineSpacing(2f, 1.0f)
              .build()
            val rowH = 16f + sl.height + 14f
            if (y + rowH > pageHeight - margin) {
              nextPage()
              y = margin
            }
            canvas.drawText(k.uppercase(), margin, y + 10f, labelPaint)
            canvas.save()
            canvas.translate(margin, y + 15f)
            sl.draw(canvas)
            canvas.restore()
            y += rowH
            paint.color = android.graphics.Color.parseColor("#ECEAE3")
            canvas.drawLine(margin, y - 6f, pageWidth - margin, y - 6f, paint)
          }
        }

        pdf.finishPage(page)
        val outUri = writeSharedFile(context, fileName) { out ->
          pdf.writeTo(out)
        }
        pdf.close()
        outUri
      }

      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Share Contact as PDF", fileName, uri)
    } catch (_: Exception) {
      false
    }
  }

  fun noteAsPlainText(note: KeepNote): String {
    val header = if (note.title.isNotBlank()) "${note.title.trim()}\n\n" else ""
    val body = if (note.noteType == "list") {
      note.items.joinToString("\n") { (if (it.done) "[x] " else "[ ] ") + it.text }
    } else {
      note.body
    }
    return header + body
  }

  private fun escHtml(s: String): String = TextUtils.htmlEncode(s)

  fun noteAsHtml(note: KeepNote): String {
    val bodyHtml = if (note.noteType == "list") {
      "<ul style=\"list-style:none;padding:0\">" +
        note.items.joinToString("") { item ->
          val strike = if (item.done) ";opacity:.5;text-decoration:line-through" else ""
          val mark = if (item.done) "☑ " else "☐ "
          "<li style=\"margin:6px 0$strike\">$mark${escHtml(item.text)}</li>"
        } +
        "</ul>"
    } else {
      "<div style=\"white-space:pre-wrap;line-height:1.6\">${escHtml(note.body)}</div>"
    }
    val photosHtml = note.photos.joinToString("") { b64 ->
      val cleanB64 = b64.replace(Regex("[^A-Za-z0-9+/=,:;/-]"), "")
      val src = if (cleanB64.startsWith("data:")) cleanB64 else "data:image/jpeg;base64,$cleanB64"
      "<img src=\"${escHtml(src)}\" alt=\"Photo\" style=\"display:block;width:100%;margin:14px 0;border-radius:10px\">"
    }
    return "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>${escHtml(note.title.ifBlank { "Note" })}</title></head><body style=\"font:16px/1.5 system-ui,sans-serif;max-width:640px;margin:0 auto;padding:16px\">" +
      (if (note.title.isNotBlank()) "<h1 style=\"font-size:22px\">${escHtml(note.title)}</h1>" else "") +
      bodyHtml + photosHtml + "</body></html>"
  }

  private fun safeNoteBaseName(note: KeepNote): String =
    note.title.ifBlank { "note" }
      .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
      .trim('_')
      .take(40)
      .ifBlank { "note" }

  fun suggestedNoteFileName(note: KeepNote, format: NoteFileFormat): String =
    "${safeNoteBaseName(note)}.${format.extension}"

  private fun writeNoteHtml(note: KeepNote, out: OutputStream) {
    val html = noteAsHtml(note)
    out.write(html.toByteArray(Charsets.UTF_8))
    out.flush()
  }

  private fun writeNoteImage(note: KeepNote, out: OutputStream) {
    val width = 960
    val cardMargin = 32f
    val cardPadX = 48f
    val innerLeft = cardMargin + cardPadX
    val contentWidth = (width - innerLeft * 2).toInt()
    val isTextNote = note.noteType != "list"

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.parseColor("#1C2420")
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textSize = 38f
    }
    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.parseColor("#1C2420")
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      textSize = 27f
    }
    val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.parseColor("#6A746E")
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      textSize = 26f
    }

    val titleText = note.title.trim()
    val titleLayout = if (titleText.isNotEmpty()) {
      StaticLayout.Builder.obtain(titleText, 0, titleText.length, titlePaint, contentWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(6f, 1.0f)
        .build()
    } else null

    val itemCheckOffset = 46f
    val listLayouts = if (!isTextNote) {
      note.items.map { item ->
        val itemPaint = TextPaint(bodyPaint).apply {
          if (item.done) {
            color = android.graphics.Color.parseColor("#6A746E")
            flags = flags or Paint.STRIKE_THRU_TEXT_FLAG
          }
        }
        val txt = item.text.ifBlank { " " }
        val sl = StaticLayout.Builder.obtain(
          txt,
          0,
          txt.length,
          itemPaint,
          (contentWidth - itemCheckOffset).toInt().coerceAtLeast(100),
        )
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(4f, 1.0f)
          .build()
        item.done to sl
      }
    } else emptyList()

    val textPadStart = 28f
    val lineStepPx = 46f
    val bodyLayout = if (isTextNote) {
      val txt = note.body.ifBlank { " " }
      StaticLayout.Builder.obtain(
        txt,
        0,
        txt.length,
        bodyPaint,
        (contentWidth - textPadStart - 16f).toInt().coerceAtLeast(100),
      )
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(14f, 1.0f)
        .build()
    } else null

    val decodedPhotos = note.photos.mapNotNull { b64 ->
      val bmp = decodeBase64Bitmap(b64) ?: return@mapNotNull null
      val targetW = contentWidth.toFloat()
      val rawH = (bmp.height.toFloat() / bmp.width.coerceAtLeast(1)) * targetW
      val targetH = rawH.coerceIn(120f, 760f)
      bmp to targetH
    }

    var measureY = cardMargin + 44f
    if (titleLayout != null) {
      measureY += titleLayout.height + 24f
    }
    if (isTextNote) {
      val textBlockH = maxOf((bodyLayout?.height?.toFloat() ?: 0f) + 32f, lineStepPx * 5)
      measureY += textBlockH + 20f
    } else {
      if (listLayouts.isEmpty()) {
        measureY += 44f
      } else {
        listLayouts.forEach { (_, sl) ->
          measureY += maxOf(34f, sl.height.toFloat()) + 16f
        }
        measureY += 8f
      }
    }
    if (decodedPhotos.isNotEmpty()) {
      measureY += 8f
      decodedPhotos.forEach { (_, h) ->
        measureY += h + 18f
      }
    }
    measureY += 36f + cardMargin

    val totalHeight = measureY.toInt().coerceIn(380, 8000)
    val bmp = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
    try {
      val canvas = Canvas(bmp)
      val paint = Paint(Paint.ANTI_ALIAS_FLAG)

      // Outer paper bg
      paint.color = android.graphics.Color.parseColor("#F5F4EF")
      canvas.drawRect(0f, 0f, width.toFloat(), totalHeight.toFloat(), paint)

      // Card surface + hairline border
      paint.color = android.graphics.Color.WHITE
      val cardRect = RectF(cardMargin, cardMargin, width - cardMargin, totalHeight - cardMargin)
      canvas.drawRoundRect(cardRect, 28f, 28f, paint)
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = 2f
      paint.color = android.graphics.Color.parseColor("#BEBAAE")
      canvas.drawRoundRect(cardRect, 28f, 28f, paint)
      paint.style = Paint.Style.FILL

      var y = cardMargin + 44f

      if (titleLayout != null) {
        canvas.save()
        canvas.translate(innerLeft, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 12f
        paint.color = android.graphics.Color.parseColor("#BEBAAE")
        paint.strokeWidth = 2f
        canvas.drawLine(innerLeft, y, width - innerLeft, y, paint)
        y += 16f
      }

      if (isTextNote) {
        val blockH = maxOf((bodyLayout?.height?.toFloat() ?: 0f) + 32f, lineStepPx * 5)
        val noteRect = RectF(innerLeft, y, width - innerLeft, y + blockH)
        paint.color = android.graphics.Color.parseColor("#FAF9F5")
        canvas.drawRoundRect(noteRect, 18f, 18f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = android.graphics.Color.parseColor("#BEBAAE")
        canvas.drawRoundRect(noteRect, 18f, 18f, paint)
        paint.style = Paint.Style.FILL

        // Red margin line & blue horizontal rules inside clipped rect
        canvas.save()
        val clipPath = Path().apply { addRoundRect(noteRect, 18f, 18f, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        paint.color = android.graphics.Color.parseColor("#59D25050")
        paint.strokeWidth = 2.5f
        val marginX = innerLeft + 18f
        canvas.drawLine(marginX, noteRect.top, marginX, noteRect.bottom, paint)

        paint.color = android.graphics.Color.parseColor("#615A8CD2")
        paint.strokeWidth = 1.5f
        var ruleY = noteRect.top + lineStepPx
        while (ruleY < noteRect.bottom) {
          canvas.drawLine(noteRect.left, ruleY, noteRect.right, ruleY, paint)
          ruleY += lineStepPx
        }
        if (note.body.isNotBlank() && bodyLayout != null) {
          canvas.translate(innerLeft + textPadStart, y + 14f)
          bodyLayout.draw(canvas)
        }
        canvas.restore()
        y += blockH + 20f
      } else {
        if (listLayouts.isEmpty()) {
          canvas.drawText("Empty checklist", innerLeft, y + 26f, mutedPaint)
          y += 44f
        } else {
          listLayouts.forEach { (done, sl) ->
            val boxTop = y + 4f
            val boxRect = RectF(innerLeft, boxTop, innerLeft + 28f, boxTop + 28f)
            if (done) {
              paint.color = android.graphics.Color.parseColor("#1F5F4A")
              canvas.drawRoundRect(boxRect, 7f, 7f, paint)
              paint.style = Paint.Style.STROKE
              paint.color = android.graphics.Color.WHITE
              paint.strokeWidth = 3f
              paint.strokeCap = Paint.Cap.ROUND
              canvas.drawLine(boxRect.left + 7f, boxRect.top + 14f, boxRect.left + 12f, boxRect.top + 20f, paint)
              canvas.drawLine(boxRect.left + 12f, boxRect.top + 20f, boxRect.left + 21f, boxRect.top + 9f, paint)
              paint.style = Paint.Style.FILL
            } else {
              paint.style = Paint.Style.STROKE
              paint.color = android.graphics.Color.parseColor("#6A746E")
              paint.strokeWidth = 2.5f
              canvas.drawRoundRect(boxRect, 7f, 7f, paint)
              paint.style = Paint.Style.FILL
            }
            canvas.save()
            canvas.translate(innerLeft + itemCheckOffset, y)
            sl.draw(canvas)
            canvas.restore()
            y += maxOf(34f, sl.height.toFloat()) + 16f
          }
          y += 8f
        }
      }

      if (decodedPhotos.isNotEmpty()) {
        y += 8f
        decodedPhotos.forEach { (photoBmp, targetH) ->
          val destRect = RectF(innerLeft, y, innerLeft + contentWidth, y + targetH)
          canvas.save()
          val path = Path().apply { addRoundRect(destRect, 18f, 18f, Path.Direction.CW) }
          canvas.clipPath(path)
          canvas.drawBitmap(photoBmp, null, destRect, paint)
          canvas.restore()
          y += targetH + 18f
        }
      }

      bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
      out.flush()
    } finally {
      decodedPhotos.forEach { (photoBmp, _) ->
        if (!photoBmp.isRecycled) photoBmp.recycle()
      }
      if (!bmp.isRecycled) bmp.recycle()
    }
  }

  private fun writeNotePdf(note: KeepNote, out: OutputStream) {
    val pageWidth = 595
    val pageHeight = 842
    val margin = 40f
    val bottomLimit = pageHeight - margin
    val contentWidth = (pageWidth - margin * 2).toInt()
    val isTextNote = note.noteType != "list"

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.parseColor("#1C2420")
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      textSize = 20f
    }
    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.parseColor("#1C2420")
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      textSize = 13f
    }
    val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = android.graphics.Color.parseColor("#6A746E")
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
      textSize = 12f
    }

    val pdf = PdfDocument()
    try {
      var pageNum = 1
      var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
      var canvas = page.canvas
      val paint = Paint(Paint.ANTI_ALIAS_FLAG)
      var y = margin

      fun nextPage() {
        pdf.finishPage(page)
        pageNum += 1
        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        canvas = page.canvas
        y = margin
      }

      val titleText = note.title.trim()
      if (titleText.isNotEmpty()) {
        val titleLayout = StaticLayout.Builder.obtain(titleText, 0, titleText.length, titlePaint, contentWidth)
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(3f, 1.0f)
          .build()
        canvas.save()
        canvas.translate(margin, y)
        titleLayout.draw(canvas)
        canvas.restore()
        y += titleLayout.height + 10f
        paint.color = android.graphics.Color.parseColor("#BEBAAE")
        paint.strokeWidth = 1f
        canvas.drawLine(margin, y, pageWidth - margin, y, paint)
        y += 14f
      }

      if (isTextNote) {
        if (note.body.isBlank()) {
          canvas.drawText("(Empty note)", margin, y + 14f, mutedPaint)
          y += 28f
        } else {
          val paragraphs = note.body.split("\n")
          paragraphs.forEach { para ->
            val lineText = para.ifEmpty { " " }
            val sl = StaticLayout.Builder.obtain(lineText, 0, lineText.length, bodyPaint, contentWidth)
              .setAlignment(Layout.Alignment.ALIGN_NORMAL)
              .setLineSpacing(5f, 1.0f)
              .build()
            if (y + sl.height <= bottomLimit) {
              canvas.save()
              canvas.translate(margin, y)
              sl.draw(canvas)
              canvas.restore()
              y += sl.height + 4f
            } else {
              for (lineIdx in 0 until sl.lineCount) {
                val lineH = (sl.getLineBottom(lineIdx) - sl.getLineTop(lineIdx)).toFloat()
                if (y + lineH > bottomLimit) {
                  nextPage()
                }
                val subText = lineText.substring(sl.getLineStart(lineIdx), sl.getLineEnd(lineIdx))
                canvas.drawText(subText, margin, y - sl.getLineAscent(lineIdx).toFloat(), bodyPaint)
                y += lineH
              }
              y += 4f
            }
          }
          y += 12f
        }
      } else {
        if (note.items.isEmpty()) {
          canvas.drawText("Empty checklist", margin, y + 14f, mutedPaint)
          y += 28f
        } else {
          val checkOffset = 24f
          note.items.forEach { item ->
            val itemPaint = TextPaint(bodyPaint).apply {
              if (item.done) {
                color = android.graphics.Color.parseColor("#6A746E")
                flags = flags or Paint.STRIKE_THRU_TEXT_FLAG
              }
            }
            val txt = item.text.ifBlank { " " }
            val sl = StaticLayout.Builder.obtain(
              txt,
              0,
              txt.length,
              itemPaint,
              (contentWidth - checkOffset).toInt().coerceAtLeast(100),
            )
              .setAlignment(Layout.Alignment.ALIGN_NORMAL)
              .setLineSpacing(3f, 1.0f)
              .build()
            val rowH = maxOf(18f, sl.height.toFloat()) + 8f
            if (y + rowH > bottomLimit) {
              nextPage()
            }
            val boxRect = RectF(margin, y + 2f, margin + 14f, y + 16f)
            if (item.done) {
              paint.color = android.graphics.Color.parseColor("#1F5F4A")
              canvas.drawRoundRect(boxRect, 3f, 3f, paint)
              paint.style = Paint.Style.STROKE
              paint.color = android.graphics.Color.WHITE
              paint.strokeWidth = 1.6f
              canvas.drawLine(boxRect.left + 3f, boxRect.top + 7f, boxRect.left + 6f, boxRect.top + 10f, paint)
              canvas.drawLine(boxRect.left + 6f, boxRect.top + 10f, boxRect.left + 11f, boxRect.top + 4f, paint)
              paint.style = Paint.Style.FILL
            } else {
              paint.style = Paint.Style.STROKE
              paint.color = android.graphics.Color.parseColor("#6A746E")
              paint.strokeWidth = 1.3f
              canvas.drawRoundRect(boxRect, 3f, 3f, paint)
              paint.style = Paint.Style.FILL
            }
            canvas.save()
            canvas.translate(margin + checkOffset, y)
            sl.draw(canvas)
            canvas.restore()
            y += rowH
          }
          y += 10f
        }
      }

      note.photos.forEach { b64 ->
        val photoBmp = decodeBase64Bitmap(b64) ?: return@forEach
        try {
          val targetW = contentWidth.toFloat()
          val rawH = (photoBmp.height.toFloat() / photoBmp.width.coerceAtLeast(1)) * targetW
          val targetH = rawH.coerceIn(80f, 440f)
          if (y + targetH > bottomLimit) {
            nextPage()
          }
          val destRect = RectF(margin, y, margin + targetW, y + targetH)
          canvas.save()
          val clipPath = Path().apply { addRoundRect(destRect, 8f, 8f, Path.Direction.CW) }
          canvas.clipPath(clipPath)
          canvas.drawBitmap(photoBmp, null, destRect, paint)
          canvas.restore()
          y += targetH + 14f
        } finally {
          if (!photoBmp.isRecycled) photoBmp.recycle()
        }
      }

      pdf.finishPage(page)
      pdf.writeTo(out)
      out.flush()
    } finally {
      pdf.close()
    }
  }

  suspend fun saveNoteToUri(
    context: Context,
    note: KeepNote,
    format: NoteFileFormat,
    uri: Uri,
  ): Boolean = withContext(Dispatchers.IO) {
    try {
      val stream = context.contentResolver.openOutputStream(uri) ?: return@withContext false
      stream.use { out ->
        when (format) {
          NoteFileFormat.PDF -> writeNotePdf(note, out)
          NoteFileFormat.IMAGE -> writeNoteImage(note, out)
          NoteFileFormat.HTML -> writeNoteHtml(note, out)
        }
      }
      true
    } catch (_: Exception) {
      false
    }
  }

  suspend fun shareNoteAsHtml(context: Context, note: KeepNote): Boolean {
    return try {
      val fileName = suggestedNoteFileName(note, NoteFileFormat.HTML)
      val uri = withContext(Dispatchers.IO) {
        writeSharedFile(context, fileName) { out -> writeNoteHtml(note, out) }
      }
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = NoteFileFormat.HTML.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { fileName })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Share Note as HTML", fileName, uri)
    } catch (_: Exception) {
      false
    }
  }

  suspend fun shareNoteAsImage(context: Context, note: KeepNote): Boolean {
    return try {
      val fileName = suggestedNoteFileName(note, NoteFileFormat.IMAGE)
      val uri = withContext(Dispatchers.IO) {
        writeSharedFile(context, fileName) { out -> writeNoteImage(note, out) }
      }
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = NoteFileFormat.IMAGE.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { "Note" })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Share Note as Image", fileName, uri)
    } catch (_: Exception) {
      false
    }
  }

  suspend fun shareNoteAsPdf(context: Context, note: KeepNote): Boolean {
    return try {
      val fileName = suggestedNoteFileName(note, NoteFileFormat.PDF)
      val uri = withContext(Dispatchers.IO) {
        writeSharedFile(context, fileName) { out -> writeNotePdf(note, out) }
      }
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = NoteFileFormat.PDF.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { fileName })
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Share Note as PDF", fileName, uri)
    } catch (_: Exception) {
      false
    }
  }

  private fun csvEsc(raw: String): String {
    val clean = raw.replace("\r\n", "\n").replace("\r", "\n")
    return if (clean.contains(',') || clean.contains('"') || clean.contains('\n')) {
      "\"" + clean.replace("\"", "\"\"") + "\""
    } else {
      clean
    }
  }

  private fun csvRow(vararg cells: String): String =
    cells.joinToString(",") { csvEsc(it) }

  suspend fun exportAllDataCsv(
    context: Context,
    settings: UserSettings,
    transactions: List<TransactionEntry>,
    notes: List<KeepNote>,
    profile: ContactProfile,
  ): Boolean {
    return try {
      val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
      val readableDate = SimpleDateFormat("d MMM yyyy HH:mm", Locale.ENGLISH).format(Date())
      val fileName = "expense_tracker_data_$stamp.csv"
      val cycleStart = settings.cycleStartDay.coerceIn(1, 31)
      val cur = settings.currencySymbol
      val opening = settings.openingBalance
      val totalIncome = transactions.filter { it.type == "inc" }.sumOf { it.amount }
      val totalExpense = transactions.filter { it.type == "exp" }.sumOf { it.amount }
      val mainBalance = opening + totalIncome - totalExpense

      val sb = StringBuilder()
      sb.append("\uFEFF") // UTF-8 BOM so Excel displays currency symbols cleanly

      // 1. Account Summary
      sb.appendLine(csvRow("ACCOUNT SUMMARY"))
      sb.appendLine(
        csvRow(
          "Exported On",
          "Currency",
          "Month Cycle",
          "Opening Balance",
          "Total Income",
          "Total Expenses",
          "Main Balance",
        )
      )
      sb.appendLine(
        csvRow(
          readableDate,
          cur,
          CycleMath.cycleShortRangeLabel(cycleStart),
          String.format(Locale.US, "%.2f", opening),
          String.format(Locale.US, "%.2f", totalIncome),
          String.format(Locale.US, "%.2f", totalExpense),
          String.format(Locale.US, "%.2f", mainBalance),
        )
      )
      sb.appendLine()

      // 2. Monthly Summary
      val byCycle = transactions.groupBy { CycleMath.cycleKeyForDate(it.date, cycleStart) }
        .entries
        .sortedByDescending { it.key }
      sb.appendLine(csvRow("MONTHLY BREAKDOWN"))
      sb.appendLine(csvRow("Month Cycle", "Income", "Expenses", "Net", "Entries"))
      if (byCycle.isEmpty()) {
        sb.appendLine(csvRow("No transactions yet", "0.00", "0.00", "0.00", "0"))
      } else {
        byCycle.forEach { (cycleKey, list) ->
          val inc = list.filter { it.type == "inc" }.sumOf { it.amount }
          val exp = list.filter { it.type == "exp" }.sumOf { it.amount }
          sb.appendLine(
            csvRow(
              CycleMath.cycleRangeLabel(cycleKey, cycleStart),
              String.format(Locale.US, "%.2f", inc),
              String.format(Locale.US, "%.2f", exp),
              String.format(Locale.US, "%.2f", inc - exp),
              list.size.toString(),
            )
          )
        }
      }
      sb.appendLine()

      // 3. Transactions (chronological with running balance)
      sb.appendLine(csvRow("TRANSACTIONS"))
      sb.appendLine(csvRow("Date", "Month Cycle", "Type", "Category", "Amount", "Note", "Running Balance"))
      val chronological = transactions.sortedWith(compareBy<TransactionEntry> { it.date }.thenBy { it.clientTs })
      if (chronological.isEmpty()) {
        sb.appendLine(csvRow("No transactions recorded"))
      } else {
        var running = opening
        chronological.forEach { tx ->
          running += if (tx.type == "inc") tx.amount else -tx.amount
          sb.appendLine(
            csvRow(
              tx.date,
              CycleMath.cycleRangeLabel(CycleMath.cycleKeyForDate(tx.date, cycleStart), cycleStart),
              if (tx.type == "inc") "Income" else "Expense",
              tx.category,
              String.format(Locale.US, "%.2f", tx.amount),
              tx.note,
              String.format(Locale.US, "%.2f", running),
            )
          )
        }
      }
      sb.appendLine()

      // 4. Categories
      sb.appendLine(csvRow("CATEGORIES"))
      sb.appendLine(csvRow("Type", "Category Name"))
      settings.expenseCategories.forEach { sb.appendLine(csvRow("Expense", it)) }
      settings.incomeCategories.forEach { sb.appendLine(csvRow("Income", it)) }
      sb.appendLine()

      // 5. Notes
      sb.appendLine(csvRow("NOTES"))
      sb.appendLine(csvRow("#", "Type", "Title", "Content", "Photos Attached"))
      val sortedNotes = notes.sortedByDescending { it.sortOrderTs }
      if (sortedNotes.isEmpty()) {
        sb.appendLine(csvRow("No notes saved"))
      } else {
        sortedNotes.forEachIndexed { idx, note ->
          val content = if (note.noteType == "list") {
            note.items.joinToString(" | ") { (if (it.done) "[x] " else "[ ] ") + it.text }
          } else {
            note.body
          }
          sb.appendLine(
            csvRow(
              (idx + 1).toString(),
              if (note.noteType == "list") "Checklist" else "Text",
              note.title,
              content,
              note.photos.size.toString(),
            )
          )
        }
      }
      sb.appendLine()

      // 6. Contact & Profile
      sb.appendLine(csvRow("CONTACT & PROFILE"))
      sb.appendLine(csvRow("Field", "Value"))
      val fullName = listOf(profile.firstName.trim(), profile.lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
      if (fullName.isNotEmpty()) sb.appendLine(csvRow("Name", fullName))
      profileDetailLines(profile).forEach { (k, v) ->
        sb.appendLine(csvRow(k, v))
      }

      val uri = withContext(Dispatchers.IO) {
        writeSharedFile(context, fileName) { out ->
          out.write(sb.toString().toByteArray(Charsets.UTF_8))
        }
      }
      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Export All Data (CSV)", fileName, uri)
    } catch (_: Exception) {
      false
    }
  }

  suspend fun exportAllDataPdf(
    context: Context,
    settings: UserSettings,
    transactions: List<TransactionEntry>,
    notes: List<KeepNote>,
    profile: ContactProfile,
  ): Boolean {
    return try {
    val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
    val readableDate = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.ENGLISH).format(Date())
    val fileName = "expense_tracker_report_$stamp.pdf"
    val cycleStart = settings.cycleStartDay.coerceIn(1, 31)
    val cur = settings.currencySymbol
    val opening = settings.openingBalance
    val totalIncome = transactions.filter { it.type == "inc" }.sumOf { it.amount }
    val totalExpense = transactions.filter { it.type == "exp" }.sumOf { it.amount }
    val mainBalance = opening + totalIncome - totalExpense

    val uri = withContext(Dispatchers.IO) {
      val pageWidth = 595
      val pageHeight = 842
      val margin = 36f
      val bottomLimit = pageHeight - 44f
      val contentWidth = pageWidth - margin * 2

      val h1Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1C2420")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 20f
      }
      val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1F5F4A")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 11.5f
      }
      val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#6A746E")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 9f
      }
      val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1C2420")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 10f
      }
      val boldCellPaint = TextPaint(cellPaint).apply {
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#6A746E")
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textSize = 9.5f
      }
      val incPaint = TextPaint(boldCellPaint).apply {
        color = android.graphics.Color.parseColor("#1F7A52")
      }
      val expPaint = TextPaint(boldCellPaint).apply {
        color = android.graphics.Color.parseColor("#B53D3D")
      }

      val pdf = PdfDocument()
      var pageNum = 1
      var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
      var canvas = page.canvas
      val paint = Paint(Paint.ANTI_ALIAS_FLAG)
      var y = margin

      fun drawFooter() {
        canvas.drawText("Expense Tracker · $readableDate", margin, pageHeight - 20f, mutedPaint)
        val pTxt = "Page $pageNum"
        val tw = mutedPaint.measureText(pTxt)
        canvas.drawText(pTxt, pageWidth - margin - tw, pageHeight - 20f, mutedPaint)
      }

      fun nextPage() {
        drawFooter()
        pdf.finishPage(page)
        pageNum += 1
        page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        canvas = page.canvas
        y = margin
      }

      fun ensureSpace(needed: Float) {
        if (y + needed > bottomLimit) nextPage()
      }

      fun drawSectionHeader(title: String) {
        ensureSpace(28f)
        canvas.drawText(title.uppercase(), margin, y + 12f, sectionPaint)
        paint.color = android.graphics.Color.parseColor("#1F5F4A")
        paint.strokeWidth = 1.2f
        canvas.drawLine(margin, y + 17f, pageWidth - margin, y + 17f, paint)
        y += 26f
      }

      // Report Title
      canvas.drawText("Expense Tracker Report", margin, y + 18f, h1Paint)
      y += 26f
      canvas.drawText(
        "Exported $readableDate · Month Cycle: ${CycleMath.cycleShortRangeLabel(cycleStart)}",
        margin,
        y + 10f,
        mutedPaint,
      )
      y += 24f

      // 1. Account Summary Card
      val summaryBox = RectF(margin, y, pageWidth - margin, y + 66f)
      paint.color = android.graphics.Color.parseColor("#F5F4EF")
      canvas.drawRoundRect(summaryBox, 10f, 10f, paint)
      paint.style = Paint.Style.STROKE
      paint.strokeWidth = 1f
      paint.color = android.graphics.Color.parseColor("#E5E3DC")
      canvas.drawRoundRect(summaryBox, 10f, 10f, paint)
      paint.style = Paint.Style.FILL

      val colW = contentWidth / 4f
      val summaryCols = listOf(
        Triple("MAIN BALANCE", CycleMath.formatSignedMoney(mainBalance, cur), if (mainBalance < 0) expPaint else incPaint),
        Triple("OPENING", CycleMath.formatSignedMoney(opening, cur), boldCellPaint),
        Triple("TOTAL INCOME", CycleMath.formatMoney(totalIncome, cur), incPaint),
        Triple("TOTAL EXPENSES", CycleMath.formatMoney(totalExpense, cur), expPaint),
      )
      summaryCols.forEachIndexed { idx, (lbl, v, vPaint) ->
        val cx = margin + 12f + idx * colW
        canvas.drawText(lbl, cx, y + 22f, thPaint)
        val trimmedVal = TextUtils.ellipsize(v, vPaint, colW - 14f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(trimmedVal, cx, y + 44f, vPaint)
      }
      y += 84f

      // 2. Monthly Breakdown
      val byCycle = transactions.groupBy { CycleMath.cycleKeyForDate(it.date, cycleStart) }
        .entries
        .sortedByDescending { it.key }
      drawSectionHeader("Monthly Summary (${byCycle.size})")
      if (byCycle.isEmpty()) {
        canvas.drawText("No transactions recorded yet.", margin, y + 12f, mutedPaint)
        y += 24f
      } else {
        fun drawCycleTableHeader() {
          ensureSpace(22f)
          paint.color = android.graphics.Color.parseColor("#F5F4EF")
          canvas.drawRect(margin, y, pageWidth - margin, y + 20f, paint)
          canvas.drawText("CYCLE RANGE", margin + 6f, y + 13f, thPaint)
          canvas.drawText("INCOME", margin + 235f, y + 13f, thPaint)
          canvas.drawText("EXPENSES", margin + 335f, y + 13f, thPaint)
          canvas.drawText("NET", margin + 435f, y + 13f, thPaint)
          y += 22f
        }
        drawCycleTableHeader()
        byCycle.forEachIndexed { idx, (cycleKey, list) ->
          if (y + 20f > bottomLimit) {
            nextPage()
            drawCycleTableHeader()
          }
          if (idx % 2 == 1) {
            paint.color = android.graphics.Color.parseColor("#FAF9F5")
            canvas.drawRect(margin, y, pageWidth - margin, y + 19f, paint)
          }
          val inc = list.filter { it.type == "inc" }.sumOf { it.amount }
          val exp = list.filter { it.type == "exp" }.sumOf { it.amount }
          val net = inc - exp
          val label = TextUtils.ellipsize(CycleMath.cycleRangeLabel(cycleKey, cycleStart), cellPaint, 220f, TextUtils.TruncateAt.END).toString()
          val incTxt = TextUtils.ellipsize(CycleMath.formatMoney(inc, cur), incPaint, 94f, TextUtils.TruncateAt.END).toString()
          val expTxt = TextUtils.ellipsize(CycleMath.formatMoney(exp, cur), expPaint, 94f, TextUtils.TruncateAt.END).toString()
          val netTxt = TextUtils.ellipsize(CycleMath.formatSignedMoney(net, cur), if (net < 0) expPaint else incPaint, 84f, TextUtils.TruncateAt.END).toString()
          canvas.drawText(label, margin + 6f, y + 13f, cellPaint)
          canvas.drawText(incTxt, margin + 235f, y + 13f, incPaint)
          canvas.drawText(expTxt, margin + 335f, y + 13f, expPaint)
          canvas.drawText(netTxt, margin + 435f, y + 13f, if (net < 0) expPaint else incPaint)
          y += 20f
        }
        y += 14f
      }

      // 3. Transactions Table
      val orderedTx = transactions.sortedWith(compareByDescending<TransactionEntry> { it.date }.thenByDescending { it.clientTs })
      drawSectionHeader("Transactions (${orderedTx.size})")
      if (orderedTx.isEmpty()) {
        canvas.drawText("No transactions recorded yet.", margin, y + 12f, mutedPaint)
        y += 24f
      } else {
        fun drawTxTableHeader() {
          ensureSpace(22f)
          paint.color = android.graphics.Color.parseColor("#F5F4EF")
          canvas.drawRect(margin, y, pageWidth - margin, y + 20f, paint)
          canvas.drawText("DATE", margin + 6f, y + 13f, thPaint)
          canvas.drawText("TYPE", margin + 78f, y + 13f, thPaint)
          canvas.drawText("CATEGORY", margin + 130f, y + 13f, thPaint)
          canvas.drawText("NOTE", margin + 245f, y + 13f, thPaint)
          canvas.drawText("AMOUNT", margin + 430f, y + 13f, thPaint)
          y += 22f
        }
        drawTxTableHeader()
        orderedTx.forEachIndexed { idx, tx ->
          val noteTxt = tx.note.ifBlank { "—" }
          val noteLayout = StaticLayout.Builder.obtain(noteTxt, 0, noteTxt.length, cellPaint, 175)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.0f)
            .build()
          val rowH = maxOf(20f, noteLayout.height + 8f)
          if (y + rowH > bottomLimit) {
            nextPage()
            drawTxTableHeader()
          }
          if (idx % 2 == 1) {
            paint.color = android.graphics.Color.parseColor("#FAF9F5")
            canvas.drawRect(margin, y, pageWidth - margin, y + rowH, paint)
          }
          canvas.drawText(tx.date, margin + 6f, y + 13f, cellPaint)
          val isInc = tx.type == "inc"
          canvas.drawText(if (isInc) "Income" else "Expense", margin + 78f, y + 13f, if (isInc) incPaint else expPaint)
          val catTxt = TextUtils.ellipsize(tx.category, cellPaint, 108f, TextUtils.TruncateAt.END).toString()
          canvas.drawText(catTxt, margin + 130f, y + 13f, cellPaint)
          canvas.save()
          canvas.translate(margin + 245f, y + 4f)
          noteLayout.draw(canvas)
          canvas.restore()
          val amtStr = (if (isInc) "+" else "−") + CycleMath.formatMoney(tx.amount, cur)
          val amtTrimmed = TextUtils.ellipsize(amtStr, boldCellPaint, 86f, TextUtils.TruncateAt.END).toString()
          canvas.drawText(amtTrimmed, margin + 430f, y + 13f, if (isInc) incPaint else expPaint)
          y += rowH
        }
        y += 14f
      }

      // 4. Notes & Checklists
      val sortedNotes = notes.sortedByDescending { it.sortOrderTs }
      drawSectionHeader("Notes & Checklists (${sortedNotes.size})")
      if (sortedNotes.isEmpty()) {
        canvas.drawText("No notes saved.", margin, y + 12f, mutedPaint)
        y += 24f
      } else {
        sortedNotes.forEachIndexed { idx, note ->
          val headerStr = "${idx + 1}. ${note.title.ifBlank { if (note.noteType == "list") "Checklist" else "Note" }}"
          val bodyStr = buildString {
            if (note.noteType == "list") {
              append(
                note.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.text }
                  .ifBlank { "(Empty checklist)" }
              )
            } else {
              append(note.body.ifBlank { "(Empty note)" })
            }
            if (note.photos.isNotEmpty()) {
              append("\n[Attached photos: ${note.photos.size}]")
            }
          }
          ensureSpace(44f)
          val headerTrim = TextUtils.ellipsize(headerStr, boldCellPaint, contentWidth, TextUtils.TruncateAt.END).toString()
          canvas.drawText(headerTrim, margin, y + 13f, boldCellPaint)
          y += 18f

          bodyStr.split("\n").forEach { para ->
            val pTxt = para.ifEmpty { " " }
            val sl = StaticLayout.Builder.obtain(pTxt, 0, pTxt.length, cellPaint, contentWidth.toInt() - 16)
              .setAlignment(Layout.Alignment.ALIGN_NORMAL)
              .setLineSpacing(2.5f, 1.0f)
              .build()
            if (y + sl.height <= bottomLimit) {
              canvas.save()
              canvas.translate(margin + 10f, y)
              sl.draw(canvas)
              canvas.restore()
              y += sl.height + 2f
            } else {
              for (lineIdx in 0 until sl.lineCount) {
                val lineH = (sl.getLineBottom(lineIdx) - sl.getLineTop(lineIdx)).toFloat()
                if (y + lineH > bottomLimit) {
                  nextPage()
                }
                val sub = pTxt.substring(sl.getLineStart(lineIdx), sl.getLineEnd(lineIdx))
                canvas.drawText(sub, margin + 10f, y - sl.getLineAscent(lineIdx).toFloat(), cellPaint)
                y += lineH
              }
            }
          }
          y += 10f
          paint.color = android.graphics.Color.parseColor("#ECEAE3")
          canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, paint)
        }
        y += 10f
      }

      // 5. Contact & Profile Summary
      val profileLines = profileDetailLines(profile)
      val fullName = listOf(profile.firstName.trim(), profile.lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")
      if (fullName.isNotEmpty() || profileLines.isNotEmpty()) {
        drawSectionHeader("Contact & Profile")
        if (fullName.isNotEmpty()) {
          val nameStr = TextUtils.ellipsize("Name: $fullName", boldCellPaint, contentWidth, TextUtils.TruncateAt.END).toString()
          ensureSpace(20f)
          canvas.drawText(nameStr, margin, y + 12f, boldCellPaint)
          y += 18f
        }
        profileLines.forEach { (k, v) ->
          val fullLine = "$k: $v"
          val sl = StaticLayout.Builder.obtain(fullLine, 0, fullLine.length, cellPaint, contentWidth.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.0f)
            .build()
          ensureSpace(sl.height + 6f)
          canvas.save()
          canvas.translate(margin, y)
          sl.draw(canvas)
          canvas.restore()
          y += sl.height + 5f
        }
      }

      drawFooter()
      pdf.finishPage(page)
      val outUri = writeSharedFile(context, fileName) { out ->
        pdf.writeTo(out)
      }
      pdf.close()
      outUri
    }

      val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, fileName)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      launchShareChooser(context, intent, "Export All Data (PDF)", fileName, uri)
    } catch (_: Exception) {
      false
    }
  }
}
