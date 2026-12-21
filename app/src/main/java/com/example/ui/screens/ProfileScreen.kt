package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactProfile
import com.example.data.model.CycleMath
import com.example.data.model.ExtraField
import com.example.ui.theme.LocalLedgerColors
import com.example.util.ExportUtils
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
  profile: ContactProfile,
  profileLoaded: Boolean = true,
  onSaveProfile: (ContactProfile, Boolean) -> Unit,
  onShowToast: (String) -> Unit,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)

  val colors = LocalLedgerColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var draft by remember { mutableStateOf(profile) }
  var userEdited by remember { mutableStateOf(false) }
  LaunchedEffect(profileLoaded, profile) {
    if (profileLoaded && !userEdited) {
      draft = profile
    }
  }

  fun updateDraft(immediate: Boolean = false, transform: (ContactProfile) -> ContactProfile) {
    userEdited = true
    val next = transform(draft)
    draft = next
    onSaveProfile(next, immediate)
  }

  val avatarPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        val b64 = ExportUtils.compressUriToBase64(context, uri, maxDim = 420, quality = 72)
        if (b64 != null) {
          updateDraft(immediate = true) { it.copy(photoBase64 = b64) }
          onShowToast("Profile picture updated.")
        } else {
          onShowToast("Could not load that image.")
        }
      }
    }
  }

  var showDobPicker by remember { mutableStateOf(false) }

  Surface(
    color = colors.bg,
    modifier = Modifier
      .fillMaxSize()
      .safeDrawingPadding(),
  ) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier = Modifier
          .widthIn(max = 600.dp)
          .fillMaxSize(),
      ) {
        // Fixed Header
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.line),
            modifier = Modifier
              .size(48.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onBack)
              .testTag("profile_back_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Back", tint = colors.ink)
            }
          }
          Text(
            text = "Contact & Profile",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.ink,
          )
        }

        LazyColumn(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 0.dp, bottom = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {

        // Avatar Card
        item(key = "profile_avatar") {
          val launchPhotoPicker = {
            avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
          }
          val fullName = listOf(draft.firstName.trim(), draft.lastName.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")

          ProfileSectionCard(title = "PROFILE PICTURE") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Box(modifier = Modifier.size(88.dp)) {
                val bmp = remember(draft.photoBase64) { ExportUtils.decodeBase64Bitmap(draft.photoBase64) }
                if (bmp != null) {
                  Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Profile picture",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                      .align(Alignment.TopStart)
                      .size(76.dp)
                      .clip(CircleShape)
                      .border(2.dp, colors.line, CircleShape)
                      .clickable(onClick = launchPhotoPicker),
                  )
                } else {
                  Box(
                    modifier = Modifier
                      .align(Alignment.TopStart)
                      .size(76.dp)
                      .clip(CircleShape)
                      .background(colors.field)
                      .border(1.5.dp, colors.line, CircleShape)
                      .clickable(onClick = launchPhotoPicker),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(Icons.Rounded.Person, contentDescription = "Profile picture", tint = colors.mute, modifier = Modifier.size(34.dp))
                  }
                }

                Box(
                  modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = launchPhotoPicker)
                    .testTag("change_picture_button"),
                  contentAlignment = Alignment.Center,
                ) {
                  Surface(
                    shape = CircleShape,
                    color = colors.acc,
                    border = BorderStroke(2.dp, colors.card),
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(30.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = Icons.Rounded.PhotoCamera,
                        contentDescription = "Change picture",
                        tint = colors.accInk,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }

              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = fullName.ifEmpty { "Your name" },
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = if (fullName.isNotEmpty()) colors.ink else colors.mute,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("profile_full_name"),
                )
                if (draft.photoBase64.isNotEmpty()) {
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.field,
                    border = BorderStroke(1.dp, colors.line),
                    modifier = Modifier
                      .size(48.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .clickable {
                        updateDraft(immediate = true) { it.copy(photoBase64 = "") }
                        onShowToast("Profile picture removed.")
                      }
                      .testTag("remove_picture_button"),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text("✕", color = colors.mute)
                    }
                  }
                }
              }
            }
          }
        }

        // Name Card
        item(key = "profile_name") {
          ProfileSectionCard(title = "NAME") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedTextField(
                value = draft.firstName,
                onValueChange = { v -> if (v.length <= 60) updateDraft { it.copy(firstName = v) } },
                placeholder = { Text("First Name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = ledgerFieldColors(),
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = draft.lastName,
                onValueChange = { v -> if (v.length <= 60) updateDraft { it.copy(lastName = v) } },
                placeholder = { Text("Last Name", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = ledgerFieldColors(),
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        // Date of Birth Card
        item(key = "profile_dob") {
          ProfileSectionCard(title = "DATE OF BIRTH") {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.field,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier
                  .weight(1f)
                  .height(52.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .clickable { showDobPicker = true },
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = draft.dob.ifBlank { "Select date of birth" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (draft.dob.isBlank()) colors.mute else colors.ink,
                  )
                  Icon(Icons.Rounded.CalendarToday, contentDescription = "Pick DOB", tint = colors.mute, modifier = Modifier.size(18.dp))
                }
              }
              if (draft.dob.isNotBlank()) {
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = colors.field,
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { updateDraft(immediate = true) { it.copy(dob = "") } }
                    .testTag("profile_clear_dob_button"),
                ) {
                  Box(contentAlignment = Alignment.Center) { Text("✕", color = colors.mute) }
                }
              }
            }
          }
        }

        // Phones Card
        item(key = "profile_phones") {
          ProfileSectionCard(title = "PHONE") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              draft.phones.forEachIndexed { idx, ph ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedTextField(
                    value = ph,
                    onValueChange = { v ->
                      if (v.length <= 40) {
                        val updated = draft.phones.toMutableList().apply { set(idx, v) }
                        updateDraft { it.copy(phones = updated) }
                      }
                    },
                    placeholder = { Text("Phone #${idx + 1}") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    shape = RoundedCornerShape(12.dp),
                    colors = ledgerFieldColors(),
                    modifier = Modifier.weight(1f),
                  )
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.field,
                    border = BorderStroke(1.dp, colors.line),
                    modifier = Modifier
                      .size(48.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable {
                        val updated = if (draft.phones.size <= 1) listOf("") else draft.phones.toMutableList().apply { removeAt(idx) }
                        updateDraft(immediate = true) { it.copy(phones = updated) }
                      },
                  ) {
                    Box(contentAlignment = Alignment.Center) { Text("✕", color = colors.mute) }
                  }
                }
              }
              if (draft.phones.size < 10) {
                OutlinedButton(
                  onClick = { updateDraft(immediate = true) { it.copy(phones = it.phones + "") } },
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Add more number", color = colors.ink)
                }
              }
            }
          }
        }

        // Address Card (5 lines)
        item(key = "profile_address") {
          ProfileSectionCard(title = "ADDRESS") {
            val addr = List(5) { idx -> draft.addressLines.getOrElse(idx) { "" } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = addr[0],
                onValueChange = { v -> updateAddr(addr, 0, v) { next -> updateDraft { it.copy(addressLines = next) } } },
                placeholder = { Text("Address line 1", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = ledgerFieldColors(),
                modifier = Modifier.fillMaxWidth(),
              )
              OutlinedTextField(
                value = addr[1],
                onValueChange = { v -> updateAddr(addr, 1, v) { next -> updateDraft { it.copy(addressLines = next) } } },
                placeholder = { Text("Address line 2", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = ledgerFieldColors(),
                modifier = Modifier.fillMaxWidth(),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = addr[2],
                  onValueChange = { v -> updateAddr(addr, 2, v) { next -> updateDraft { it.copy(addressLines = next) } } },
                  placeholder = { Text("City / District", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors = ledgerFieldColors(),
                  modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                  value = addr[3],
                  onValueChange = { v -> updateAddr(addr, 3, v) { next -> updateDraft { it.copy(addressLines = next) } } },
                  placeholder = { Text("State / Division", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors = ledgerFieldColors(),
                  modifier = Modifier.weight(1f),
                )
              }
              OutlinedTextField(
                value = addr[4],
                onValueChange = { v -> updateAddr(addr, 4, v) { next -> updateDraft { it.copy(addressLines = next) } } },
                placeholder = { Text("Postal code & Country", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = ledgerFieldColors(),
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        // Work Card (5 fields)
        item(key = "profile_work") {
          ProfileSectionCard(title = "WORK") {
            val w = List(5) { idx -> draft.workLines.getOrElse(idx) { "" } }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = w[0],
                  onValueChange = { v -> updateAddr(w, 0, v) { next -> updateDraft { it.copy(workLines = next) } } },
                  placeholder = { Text("Company / Org", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors = ledgerFieldColors(),
                  modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                  value = w[1],
                  onValueChange = { v -> updateAddr(w, 1, v) { next -> updateDraft { it.copy(workLines = next) } } },
                  placeholder = { Text("Job Title / Role", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors = ledgerFieldColors(),
                  modifier = Modifier.weight(1f),
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                  value = w[2],
                  onValueChange = { v -> updateAddr(w, 2, v) { next -> updateDraft { it.copy(workLines = next) } } },
                  placeholder = { Text("Department", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors = ledgerFieldColors(),
                  modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                  value = w[3],
                  onValueChange = { v -> updateAddr(w, 3, v) { next -> updateDraft { it.copy(workLines = next) } } },
                  placeholder = { Text("Work Contact", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  singleLine = true,
                  shape = RoundedCornerShape(12.dp),
                  colors = ledgerFieldColors(),
                  modifier = Modifier.weight(1f),
                )
              }
              OutlinedTextField(
                value = w[4],
                onValueChange = { v -> updateAddr(w, 4, v) { next -> updateDraft { it.copy(workLines = next) } } },
                placeholder = { Text("Work Address / Notes", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = ledgerFieldColors(),
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        // Social Links Card
        item(key = "profile_socials") {
          ProfileSectionCard(title = "SOCIAL LINK") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              draft.socials.forEachIndexed { idx, link ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  OutlinedTextField(
                    value = link,
                    onValueChange = { v ->
                      if (v.length <= 180) {
                        val updated = draft.socials.toMutableList().apply { set(idx, v) }
                        updateDraft { it.copy(socials = updated) }
                      }
                    },
                    placeholder = { Text("https://... or social handle") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = ledgerFieldColors(),
                    modifier = Modifier.weight(1f),
                  )
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.field,
                    border = BorderStroke(1.dp, colors.line),
                    modifier = Modifier
                      .size(48.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable {
                        val updated = if (draft.socials.size <= 1) listOf("") else draft.socials.toMutableList().apply { removeAt(idx) }
                        updateDraft(immediate = true) { it.copy(socials = updated) }
                      },
                  ) {
                    Box(contentAlignment = Alignment.Center) { Text("✕", color = colors.mute) }
                  }
                }
              }
              if (draft.socials.size < 15) {
                OutlinedButton(
                  onClick = { updateDraft(immediate = true) { it.copy(socials = it.socials + "") } },
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Add social link", color = colors.ink)
                }
              }
            }
          }
        }

        // Custom Extras Card
        item(key = "profile_extras") {
          ProfileSectionCard(title = "ADD MORE DETAIL") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              draft.extras.forEachIndexed { idx, ef ->
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  val detailText = when {
                    ef.key.isNotBlank() && ef.value.isNotBlank() -> "${ef.key}: ${ef.value}"
                    ef.key.isNotBlank() -> ef.key
                    else -> ef.value
                  }
                  OutlinedTextField(
                    value = detailText,
                    onValueChange = { v ->
                      if (v.length <= 180) {
                        val updated = draft.extras.toMutableList().apply { set(idx, ExtraField(key = "", value = v)) }
                        updateDraft { it.copy(extras = updated) }
                      }
                    },
                    placeholder = { Text("Details", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = ledgerFieldColors(),
                    modifier = Modifier.weight(1f),
                  )
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.field,
                    border = BorderStroke(1.dp, colors.line),
                    modifier = Modifier
                      .size(48.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable {
                        val updated = draft.extras.toMutableList().apply { removeAt(idx) }
                        updateDraft(immediate = true) { it.copy(extras = updated) }
                      },
                  ) {
                    Box(contentAlignment = Alignment.Center) { Text("✕", color = colors.mute) }
                  }
                }
              }
              if (draft.extras.size < 20) {
                OutlinedButton(
                  onClick = { updateDraft(immediate = true) { it.copy(extras = it.extras + ExtraField()) } },
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Add detail field", color = colors.ink)
                }
              }
            }
          }
        }

        // Share VCard & Export Card (vcf, pdf, jpeg, html)
        item(key = "profile_share") {
          ProfileSectionCard(title = "SHARE VCARD") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text(
                text = "Share your contact details as a standard vCard (.vcf), PDF, JPEG card, or HTML page.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.mute,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = {
                    scope.launch {
                      if (!ExportUtils.shareVCard(context, draft)) onShowToast("Couldn't share contact.")
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = colors.acc, contentColor = colors.accInk),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("share_vcard_button"),
                ) {
                  Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("vCard (.vcf)")
                }
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      if (!ExportUtils.shareProfilePdf(context, draft)) onShowToast("Couldn't share contact.")
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("share_profile_pdf_button"),
                ) {
                  Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = colors.acc, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("PDF (.pdf)", color = colors.ink)
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      if (!ExportUtils.shareProfileJpeg(context, draft)) onShowToast("Couldn't share contact.")
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("share_jpeg_button"),
                ) {
                  Icon(Icons.Rounded.Image, contentDescription = null, tint = colors.acc, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("JPEG (.jpg)", color = colors.ink)
                }
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      if (!ExportUtils.shareProfileHtml(context, draft)) onShowToast("Couldn't share contact.")
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  border = BorderStroke(1.dp, colors.line),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("share_profile_html_button"),
                ) {
                  Icon(Icons.Rounded.Code, contentDescription = null, tint = colors.acc, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("HTML (.html)", color = colors.ink)
                }
              }
            }
          }
        }

        item { Spacer(Modifier.height(24.dp)) }
        }
      }
    }
  }

  if (showDobPicker) {
    val initialMillis = remember(draft.dob) {
      val p = CycleMath.parseIso(draft.dob)
      if (p != null) {
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
          set(p.first, p.second - 1, p.third, 0, 0, 0)
          set(Calendar.MILLISECOND, 0)
        }.timeInMillis
      } else {
        System.currentTimeMillis()
      }
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
      onDismissRequest = { showDobPicker = false },
      confirmButton = {
        TextButton(onClick = {
          state.selectedDateMillis?.let { millis ->
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = millis }
            val iso = CycleMath.formatIso(
              cal.get(Calendar.YEAR),
              cal.get(Calendar.MONTH) + 1,
              cal.get(Calendar.DAY_OF_MONTH),
            )
            updateDraft(immediate = true) { it.copy(dob = iso) }
          }
          showDobPicker = false
        }) { Text("OK") }
      },
      dismissButton = {
        TextButton(onClick = { showDobPicker = false }) { Text("Cancel") }
      },
    ) {
      DatePicker(state = state)
    }
  }
}

private inline fun updateAddr(
  base: List<String>,
  idx: Int,
  value: String,
  apply: (List<String>) -> Unit,
) {
  if (value.length <= 140) {
    val next = base.toMutableList().apply { set(idx, value) }
    apply(next)
  }
}

@Composable
private fun ProfileSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
  val colors = LocalLedgerColors.current
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = colors.card,
    border = BorderStroke(1.dp, colors.line),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = colors.mute,
      )
      content()
    }
  }
}
