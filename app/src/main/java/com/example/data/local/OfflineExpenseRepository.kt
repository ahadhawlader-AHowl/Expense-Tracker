package com.example.data.local

import com.example.data.model.ChecklistItem
import com.example.data.model.ContactProfile
import com.example.data.model.DefaultCategories
import com.example.data.model.ExtraField
import com.example.data.model.KeepNote
import com.example.data.model.TransactionEntry
import com.example.data.model.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class OfflineExpenseRepository(private val dao: ExpenseDao) {

  fun observeSettings(): Flow<UserSettings> =
    dao.observeSettings().map { entity ->
      if (entity == null) {
        UserSettings()
      } else {
        UserSettings(
          openingBalance = entity.openingBalance,
          currencySymbol = entity.currencySymbol,
          expenseCategories = decodeStringList(entity.expenseCategoriesJson).ifEmpty { DefaultCategories.expense },
          incomeCategories = decodeStringList(entity.incomeCategoriesJson).ifEmpty { DefaultCategories.income },
          themeId = entity.themeId,
          customBgHex = entity.customBgHex,
          customAccHex = entity.customAccHex,
          cycleStartDay = entity.cycleStartDay.coerceIn(1, 31),
        )
      }
    }

  fun observeTransactions(): Flow<List<TransactionEntry>> =
    dao.observeTransactions().map { list ->
      list.map { e ->
        TransactionEntry(
          id = e.id,
          type = e.type,
          date = e.date,
          category = e.category,
          amount = e.amount,
          note = e.note,
          clientTs = e.clientTs,
        )
      }
    }

  fun observeNotes(): Flow<List<KeepNote>> =
    dao.observeNotes().map { list ->
      list.map { e ->
        KeepNote(
          id = e.id,
          noteType = e.noteType,
          title = e.title,
          body = e.body,
          items = decodeChecklistItems(e.itemsJson),
          photos = decodeStringList(e.photosJson),
          sortOrderTs = e.sortOrderTs,
        )
      }
    }

  fun observeProfile(): Flow<ContactProfile> =
    dao.observeProfile().map { entity ->
      if (entity == null) {
        ContactProfile()
      } else {
        val addr = decodeStringList(entity.addressLinesJson)
        val work = decodeStringList(entity.workLinesJson)
        ContactProfile(
          photoBase64 = entity.photoBase64,
          firstName = entity.firstName,
          lastName = entity.lastName,
          dob = entity.dob,
          phones = decodeStringList(entity.phonesJson).ifEmpty { listOf("", "") },
          addressLines = List(5) { idx -> addr.getOrElse(idx) { "" } },
          workLines = List(5) { idx -> work.getOrElse(idx) { "" } },
          socials = decodeStringList(entity.socialsJson).ifEmpty { listOf("") },
          extras = decodeExtraFields(entity.extrasJson),
        )
      }
    }

  suspend fun saveSettings(settings: UserSettings): Result<Unit> = runCatchingSafe {
    val expCats = settings.expenseCategories.map { it.trim().take(30) }.filter { it.isNotEmpty() }.take(50)
      .ifEmpty { DefaultCategories.expense }
    val incCats = settings.incomeCategories.map { it.trim().take(30) }.filter { it.isNotEmpty() }.take(50)
      .ifEmpty { DefaultCategories.income }
    dao.upsertSettings(
      SettingsEntity(
        id = 1,
        openingBalance = settings.openingBalance.coerceIn(-1_000_000_000.0, 1_000_000_000.0),
        currencySymbol = settings.currencySymbol.trim().take(8),
        expenseCategoriesJson = encodeStringList(expCats),
        incomeCategoriesJson = encodeStringList(incCats),
        themeId = settings.themeId,
        customBgHex = settings.customBgHex,
        customAccHex = settings.customAccHex,
        cycleStartDay = settings.cycleStartDay.coerceIn(1, 31),
      )
    )
  }

  suspend fun addTransaction(
    type: String,
    date: String,
    category: String,
    amount: Double,
    note: String,
  ): Result<Unit> = runCatchingSafe {
    require(type in setOf("exp", "inc"))
    require(date.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")))
    val cleanCat = category.trim().take(30)
    require(cleanCat.isNotEmpty())
    require(amount > 0.0)
    dao.insertTransaction(
      TransactionEntity(
        id = UUID.randomUUID().toString(),
        type = type,
        date = date,
        category = cleanCat,
        amount = amount,
        note = note.trim().take(120),
        clientTs = System.currentTimeMillis(),
      )
    )
  }

  suspend fun deleteTransaction(id: String): Result<Unit> = runCatchingSafe {
    dao.deleteTransaction(id)
  }

  suspend fun renameCategoryAndTransactions(
    type: String,
    oldName: String,
    newName: String,
    updatedSettings: UserSettings,
  ): Result<Unit> = runCatchingSafe {
    val cleanNew = newName.trim().take(30)
    require(cleanNew.isNotEmpty() && cleanNew != oldName)
    saveSettings(updatedSettings).getOrThrow()
    dao.renameTransactionCategory(type = type, oldName = oldName, newName = cleanNew)
  }

  suspend fun createNote(noteType: String): Result<String> = runCatchingSafe {
    require(noteType in setOf("text", "list"))
    val id = UUID.randomUUID().toString()
    dao.upsertNote(
      NoteEntity(
        id = id,
        noteType = noteType,
        title = "",
        body = "",
        itemsJson = "[]",
        photosJson = "[]",
        sortOrderTs = System.currentTimeMillis(),
      )
    )
    id
  }

  suspend fun updateNote(note: KeepNote): Result<Unit> = runCatchingSafe {
    dao.upsertNote(
      NoteEntity(
        id = note.id,
        noteType = note.noteType,
        title = note.title.take(80),
        body = note.body.take(10000),
        itemsJson = encodeChecklistItems(note.items.take(100)),
        photosJson = encodeStringList(note.photos.take(4)),
        sortOrderTs = note.sortOrderTs.coerceAtLeast(1L),
      )
    )
  }

  suspend fun deleteNote(noteId: String): Result<Unit> = runCatchingSafe {
    dao.deleteNote(noteId)
  }

  suspend fun saveProfile(profile: ContactProfile): Result<Unit> = runCatchingSafe {
    dao.upsertProfile(
      ProfileEntity(
        id = 1,
        photoBase64 = profile.photoBase64,
        firstName = profile.firstName.take(60),
        lastName = profile.lastName.take(60),
        dob = profile.dob.take(10),
        phonesJson = encodeStringList(profile.phones.take(10).map { it.take(40) }),
        addressLinesJson = encodeStringList(List(5) { idx -> profile.addressLines.getOrElse(idx) { "" }.take(140) }),
        workLinesJson = encodeStringList(List(5) { idx -> profile.workLines.getOrElse(idx) { "" }.take(140) }),
        socialsJson = encodeStringList(profile.socials.take(15).map { it.take(180) }),
        extrasJson = encodeExtraFields(profile.extras.take(20)),
      )
    )
  }

  suspend fun resetAllData(): Result<Unit> = runCatchingSafe {
    dao.resetAllData()
  }

  private inline fun <T> runCatchingSafe(block: () -> T): Result<T> = try {
    Result.success(block())
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Result.failure(e)
  }

  private fun encodeStringList(list: List<String>): String {
    val arr = JSONArray()
    list.forEach { arr.put(it) }
    return arr.toString()
  }

  private fun decodeStringList(json: String): List<String> {
    if (json.isBlank()) return emptyList()
    return try {
      val arr = JSONArray(json)
      List(arr.length()) { idx -> arr.optString(idx, "") }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun encodeChecklistItems(items: List<ChecklistItem>): String {
    val arr = JSONArray()
    items.forEach { item ->
      arr.put(
        JSONObject().apply {
          put("text", item.text.take(120))
          put("done", item.done)
        }
      )
    }
    return arr.toString()
  }

  private fun decodeChecklistItems(json: String): List<ChecklistItem> {
    if (json.isBlank()) return emptyList()
    return try {
      val arr = JSONArray(json)
      List(arr.length()) { idx ->
        val obj = arr.optJSONObject(idx) ?: JSONObject()
        ChecklistItem(
          text = obj.optString("text", ""),
          done = obj.optBoolean("done", false),
        )
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  private fun encodeExtraFields(fields: List<ExtraField>): String {
    val arr = JSONArray()
    fields.forEach { ef ->
      arr.put(
        JSONObject().apply {
          put("key", ef.key.take(40))
          put("value", ef.value.take(140))
        }
      )
    }
    return arr.toString()
  }

  private fun decodeExtraFields(json: String): List<ExtraField> {
    if (json.isBlank()) return emptyList()
    return try {
      val arr = JSONArray(json)
      List(arr.length()) { idx ->
        val obj = arr.optJSONObject(idx) ?: JSONObject()
        ExtraField(
          key = obj.optString("key", ""),
          value = obj.optString("value", ""),
        )
      }
    } catch (_: Exception) {
      emptyList()
    }
  }
}
