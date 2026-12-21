package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChecklistItem
import com.example.data.model.KeepNote
import com.example.ui.theme.LocalLedgerColors
import com.example.util.ExportUtils
import com.example.util.NoteFileFormat
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun NotesScreen(
  notes: List<KeepNote>,
  fabOnRight: Boolean,
  onSetFabOnRight: (Boolean) -> Unit,
  onCreateNote: (String) -> Unit,
  onUpdateNote: (KeepNote, Boolean) -> Unit,
  onDeleteNote: (String) -> Unit,
  onShowToast: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalLedgerColors.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val sortedNotes = remember(notes) {
    notes.sortedByDescending { it.sortOrderTs }
  }

  var menuOpen by remember { mutableStateOf(false) }
  var shareTargetNote by remember { mutableStateOf<KeepNote?>(null) }
  var saveTargetNote by remember { mutableStateOf<KeepNote?>(null) }

  var pendingSaveNoteId by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingSaveFormatName by rememberSaveable { mutableStateOf<String?>(null) }
  var pendingSaveSnapshot by remember { mutableStateOf<KeepNote?>(null) }

  val handleSaveUri: (Uri?) -> Unit = { uri ->
    val target = pendingSaveSnapshot ?: notes.firstOrNull { it.id == pendingSaveNoteId }
    val format = NoteFileFormat.entries.firstOrNull { it.name == pendingSaveFormatName }
    pendingSaveNoteId = null
    pendingSaveFormatName = null
    pendingSaveSnapshot = null
    if (uri != null && target != null && format != null) {
      scope.launch {
        if (ExportUtils.saveNoteToUri(context, target, format, uri)) {
          onShowToast("Saved as ${format.label}.")
        } else {
          onShowToast("Couldn't save note as ${format.label}.")
        }
      }
    }
  }

  val savePdfLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(NoteFileFormat.PDF.mimeType),
    onResult = handleSaveUri,
  )
  val saveImageLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(NoteFileFormat.IMAGE.mimeType),
    onResult = handleSaveUri,
  )
  val saveHtmlLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(NoteFileFormat.HTML.mimeType),
    onResult = handleSaveUri,
  )

  var photoTargetNoteId by rememberSaveable { mutableStateOf<String?>(null) }
  var photoTargetSnapshot by remember { mutableStateOf<KeepNote?>(null) }
  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
  ) { uris ->
    val target = photoTargetSnapshot ?: notes.firstOrNull { it.id == photoTargetNoteId }
    photoTargetNoteId = null
    photoTargetSnapshot = null
    if (target != null && uris.isNotEmpty()) {
      scope.launch {
        val remainingSlots = (4 - target.photos.size).coerceAtLeast(0)
        if (remainingSlots == 0) {
          onShowToast("Maximum 4 photos per note.")
          return@launch
        }
        val added = uris.take(remainingSlots).mapNotNull { uri ->
          ExportUtils.compressUriToBase64(context, uri, maxDim = 640, quality = 60)
        }
        if (added.isNotEmpty()) {
          onUpdateNote(target.copy(photos = target.photos + added), true)
        } else {
          onShowToast("Couldn't read that photo.")
        }
      }
    }
  }

  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val density = LocalDensity.current
    val maxWidthPx = with(density) { maxWidth.toPx() }
    val fabSizePx = with(density) { 56.dp.toPx() }
    val edgeMarginPx = with(density) { 16.dp.toPx() }
    val leftRestX = edgeMarginPx
    val rightRestX = (maxWidthPx - fabSizePx - edgeMarginPx).coerceAtLeast(edgeMarginPx)

    var targetOnRight by remember { mutableStateOf(fabOnRight) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(fabOnRight) {
      if (!isDragging) {
        targetOnRight = fabOnRight
      }
    }

    val fabXAnimatable = remember {
      Animatable(if (fabOnRight) rightRestX else leftRestX)
    }
    var hasInitializedPosition by remember { mutableStateOf(false) }

    LaunchedEffect(targetOnRight, maxWidthPx, isDragging) {
      if (!isDragging && maxWidthPx > 0f) {
        val dest = if (targetOnRight) rightRestX else leftRestX
        if (!hasInitializedPosition) {
          hasInitializedPosition = true
          fabXAnimatable.snapTo(dest)
        } else {
          fabXAnimatable.animateTo(
            targetValue = dest,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
          )
        }
      }
    }

    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .widthIn(max = 600.dp)
          .fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (sortedNotes.isEmpty()) {
          item(key = "notes_empty") {
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = colors.card,
              border = BorderStroke(1.dp, colors.line),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 36.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.AutoMirrored.Rounded.PlaylistAddCheck,
                  contentDescription = null,
                  tint = colors.acc,
                  modifier = Modifier.size(36.dp),
                )
                Text(
                  text = "No notes yet",
                  style = MaterialTheme.typography.titleMedium,
                  color = colors.ink,
                )
                Text(
                  text = "Tap + to add a ruled text note or a checklist.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = colors.mute,
                )
              }
            }
          }
        } else {
          itemsIndexed(sortedNotes, key = { _, n -> n.id }) { idx, note ->
            NoteCardItem(
              index = idx + 1,
              note = note,
              onUpdate = onUpdateNote,
              onPickPhoto = { current ->
                photoTargetNoteId = current.id
                photoTargetSnapshot = current
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              onShare = { current ->
                shareTargetNote = current
              },
              onSaveFile = { current ->
                saveTargetNote = current
              },
              onDelete = { onDeleteNote(note.id) },
            )
          }
        }
      }
    }

    // Dismiss scrim for FAB menu
    if (menuOpen) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clickable(
            indication = null,
            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
          ) { menuOpen = false },
      )
    }

    // Draggable FAB + Edge-aligned Quick Menu
    val currentLeftRestX by rememberUpdatedState(leftRestX)
    val currentRightRestX by rememberUpdatedState(rightRestX)
    val currentMaxWidthPx by rememberUpdatedState(maxWidthPx)
    val currentFabSizePx by rememberUpdatedState(fabSizePx)
    var fabCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
      modifier = Modifier
        .align(if (targetOnRight) Alignment.BottomEnd else Alignment.BottomStart)
        .padding(start = 16.dp, end = 16.dp, bottom = 80.dp),
    ) {
      AnimatedVisibility(
        visible = menuOpen && !isDragging,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
      ) {
        Column(
          horizontalAlignment = if (targetOnRight) Alignment.End else Alignment.Start,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.line),
            shadowElevation = 4.dp,
            modifier = Modifier
              .clip(RoundedCornerShape(14.dp))
              .clickable {
                menuOpen = false
                onCreateNote("text")
              }
              .testTag("new_text_note_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.EditNote, contentDescription = null, tint = colors.acc)
              Text("Text", style = MaterialTheme.typography.labelLarge, color = colors.ink)
            }
          }

          Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.card,
            border = BorderStroke(1.dp, colors.line),
            shadowElevation = 4.dp,
            modifier = Modifier
              .clip(RoundedCornerShape(14.dp))
              .clickable {
                menuOpen = false
                onCreateNote("list")
              }
              .testTag("new_list_note_button"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.Checklist, contentDescription = null, tint = colors.acc)
              Text("Lists", style = MaterialTheme.typography.labelLarge, color = colors.ink)
            }
          }
        }
      }
    }

    FloatingActionButton(
      onClick = { menuOpen = !menuOpen },
      shape = CircleShape,
      containerColor = colors.acc,
      contentColor = colors.accInk,
      modifier = Modifier
        .align(Alignment.BottomStart)
        .padding(bottom = 16.dp)
        .offset { IntOffset(fabXAnimatable.value.roundToInt(), 0) }
        .size(56.dp)
        .onGloballyPositioned { fabCoords = it }
        .pointerInput(Unit) {
          var dragStartRootX = 0f
          var dragStartFabX = 0f
          detectDragGestures(
            onDragStart = { startLocal ->
              isDragging = true
              menuOpen = false
              dragStartFabX = fabXAnimatable.value
              dragStartRootX = fabCoords?.localToRoot(startLocal)?.x ?: dragStartFabX
            },
            onDrag = { change, _ ->
              change.consume()
              val currentRootX = fabCoords?.localToRoot(change.position)?.x ?: return@detectDragGestures
              val nextX = (dragStartFabX + (currentRootX - dragStartRootX))
                .coerceIn(currentLeftRestX, currentRightRestX)
              scope.launch(start = CoroutineStart.UNDISPATCHED) {
                fabXAnimatable.snapTo(nextX)
              }
            },
            onDragEnd = {
              val centerX = fabXAnimatable.value + currentFabSizePx / 2f
              val snapRight = centerX > currentMaxWidthPx / 2f
              targetOnRight = snapRight
              onSetFabOnRight(snapRight)
              isDragging = false
            },
            onDragCancel = {
              isDragging = false
            },
          )
        }
        .testTag("notes_fab"),
    ) {
      Icon(
        imageVector = if (menuOpen) Icons.Rounded.Close else Icons.Rounded.Add,
        contentDescription = "New note",
        modifier = Modifier.size(28.dp),
      )
    }

    val pendingShare = shareTargetNote
    if (pendingShare != null) {
      NoteFormatDialog(
        title = "Share note",
        subtitle = "Choose how you want to share this note:",
        actionPrefix = "Share as",
        tagPrefix = "share_note",
        onSelect = { format ->
          val target = pendingShare
          shareTargetNote = null
          scope.launch {
            val ok = when (format) {
              NoteFileFormat.PDF -> ExportUtils.shareNoteAsPdf(context, target)
              NoteFileFormat.IMAGE -> ExportUtils.shareNoteAsImage(context, target)
              NoteFileFormat.HTML -> ExportUtils.shareNoteAsHtml(context, target)
            }
            if (!ok) {
              onShowToast("Couldn't share note as ${format.label}.")
            }
          }
        },
        onDismiss = { shareTargetNote = null },
      )
    }

    val pendingSave = saveTargetNote
    if (pendingSave != null) {
      NoteFormatDialog(
        title = "Save note",
        subtitle = "Choose how you want to save this note:",
        actionPrefix = "Save as",
        tagPrefix = "save_note",
        onSelect = { format ->
          val target = pendingSave
          saveTargetNote = null
          pendingSaveNoteId = target.id
          pendingSaveFormatName = format.name
          pendingSaveSnapshot = target
          val fileName = ExportUtils.suggestedNoteFileName(target, format)
          try {
            when (format) {
              NoteFileFormat.PDF -> savePdfLauncher.launch(fileName)
              NoteFileFormat.IMAGE -> saveImageLauncher.launch(fileName)
              NoteFileFormat.HTML -> saveHtmlLauncher.launch(fileName)
            }
          } catch (_: Exception) {
            pendingSaveNoteId = null
            pendingSaveFormatName = null
            pendingSaveSnapshot = null
            onShowToast("Couldn't open file picker.")
          }
        },
        onDismiss = { saveTargetNote = null },
      )
    }
  }
}

@Composable
private fun NoteFormatDialog(
  title: String,
  subtitle: String,
  actionPrefix: String,
  tagPrefix: String,
  onSelect: (NoteFileFormat) -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.card,
    titleContentColor = colors.ink,
    textContentColor = colors.ink,
    title = {
      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = colors.mute,
        )
        NoteFormatOptionCard(
          icon = Icons.Rounded.PictureAsPdf,
          title = "$actionPrefix PDF",
          description = "Clean A4 document with text and photos",
          testTag = "${tagPrefix}_pdf",
          onClick = { onSelect(NoteFileFormat.PDF) },
        )
        NoteFormatOptionCard(
          icon = Icons.Rounded.Image,
          title = "$actionPrefix Image",
          description = "Renders the note and photos as a JPEG card",
          testTag = "${tagPrefix}_image",
          onClick = { onSelect(NoteFileFormat.IMAGE) },
        )
        NoteFormatOptionCard(
          icon = Icons.Rounded.Code,
          title = "$actionPrefix HTML",
          description = "Formatted webpage file with embedded photos",
          testTag = "${tagPrefix}_html",
          onClick = { onSelect(NoteFileFormat.HTML) },
        )
      }
    },
    confirmButton = {},
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel", color = colors.acc)
      }
    },
  )
}

@Composable
private fun NoteFormatOptionCard(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  title: String,
  description: String,
  testTag: String,
  onClick: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = colors.field,
    border = BorderStroke(1.dp, colors.line),
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(icon, contentDescription = null, tint = colors.acc)
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = colors.ink)
        Text(
          description,
          style = MaterialTheme.typography.bodySmall,
          color = colors.mute,
        )
      }
    }
  }
}

@Composable
private fun NoteCardItem(
  index: Int,
  note: KeepNote,
  onUpdate: (KeepNote, Boolean) -> Unit,
  onPickPhoto: (KeepNote) -> Unit,
  onShare: (KeepNote) -> Unit,
  onSaveFile: (KeepNote) -> Unit,
  onDelete: () -> Unit,
) {
  val colors = LocalLedgerColors.current

  var title by remember(note.id) { mutableStateOf(note.title) }
  var body by remember(note.id) { mutableStateOf(note.body) }
  var items by remember(note.id) { mutableStateOf(note.items) }
  var newItemText by remember(note.id) { mutableStateOf("") }

  var pendingDeleteNote by remember(note.id) { mutableStateOf(false) }
  var pendingDeletePhotoIdx by remember(note.id) { mutableStateOf<Int?>(null) }

  LaunchedEffect(pendingDeleteNote) {
    if (pendingDeleteNote) {
      delay(3000)
      pendingDeleteNote = false
    }
  }
  LaunchedEffect(pendingDeletePhotoIdx) {
    if (pendingDeletePhotoIdx != null) {
      delay(3000)
      pendingDeletePhotoIdx = null
    }
  }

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
      // Title row with number prefix
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "$index.",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = colors.mute,
        )
        OutlinedTextField(
          value = title,
          onValueChange = {
            if (it.length <= 80) {
              title = it
              onUpdate(note.copy(title = it, body = body, items = items), false)
            }
          },
          placeholder = { Text(if (note.noteType == "list") "List title" else "Title") },
          singleLine = true,
          shape = RoundedCornerShape(12.dp),
          colors = ledgerFieldColors(),
          modifier = Modifier.weight(1f),
        )
      }

      if (note.noteType == "list") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          items.forEachIndexed { idx, item ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Checkbox(
                checked = item.done,
                onCheckedChange = { checked ->
                  val updated = items.toMutableList().apply {
                    set(idx, item.copy(done = checked))
                  }
                  items = updated
                  onUpdate(note.copy(title = title, body = body, items = updated), true)
                },
                colors = CheckboxDefaults.colors(checkedColor = colors.acc),
              )
              BasicTextField(
                value = item.text,
                onValueChange = { txt ->
                  if (txt.length <= 120) {
                    val updated = items.toMutableList().apply {
                      set(idx, item.copy(text = txt))
                    }
                    items = updated
                    onUpdate(note.copy(title = title, body = body, items = updated), false)
                  }
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                  color = if (item.done) colors.mute else colors.ink,
                  textDecoration = if (item.done) TextDecoration.LineThrough else TextDecoration.None,
                ),
                cursorBrush = SolidColor(colors.acc),
                modifier = Modifier
                  .weight(1f)
                  .background(colors.field, RoundedCornerShape(8.dp))
                  .border(1.dp, colors.line, RoundedCornerShape(8.dp))
                  .padding(horizontal = 10.dp, vertical = 10.dp),
              )
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.field,
                border = BorderStroke(1.dp, colors.line),
                modifier = Modifier
                  .size(44.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable {
                    val updated = items.toMutableList().apply { removeAt(idx) }
                    items = updated
                    onUpdate(note.copy(title = title, body = body, items = updated), true)
                  },
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text("✕", color = colors.mute, style = MaterialTheme.typography.labelMedium)
                }
              }
            }
          }

          // Add checklist item row
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = newItemText,
              onValueChange = { if (it.length <= 120) newItemText = it },
              placeholder = { Text("Add an item") },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              colors = ledgerFieldColors(),
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
              keyboardActions = KeyboardActions(onDone = {
                val trimmed = newItemText.trim()
                if (trimmed.isNotEmpty() && items.size < 100) {
                  val updated = items + ChecklistItem(text = trimmed, done = false)
                  items = updated
                  newItemText = ""
                  onUpdate(note.copy(title = title, body = body, items = updated), true)
                }
              }),
              modifier = Modifier.weight(1f),
            )
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = colors.acc.copy(alpha = 0.12f),
              border = BorderStroke(1.dp, colors.acc.copy(alpha = 0.4f)),
              modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  val trimmed = newItemText.trim()
                  if (trimmed.isNotEmpty() && items.size < 100) {
                    val updated = items + ChecklistItem(text = trimmed, done = false)
                    items = updated
                    newItemText = ""
                    onUpdate(note.copy(title = title, body = body, items = updated), true)
                  }
                },
            ) {
              Box(modifier = Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text("Add", color = colors.acc, style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }
      } else {
        // Ruled notebook text area (horizontal blue rules + left red margin line)
        val lineHeightDp = 28.dp
        val ruleColor = Color(0x615A8CD2)
        val marginColor = Color(0x59D25050)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.field)
            .border(1.dp, colors.line, RoundedCornerShape(12.dp))
            .drawBehind {
              val stepPx = lineHeightDp.toPx()
              val marginX = 14.dp.toPx()
              drawLine(
                color = marginColor,
                start = Offset(marginX, 0f),
                end = Offset(marginX, size.height),
                strokeWidth = 1.5.dp.toPx(),
              )
              var y = stepPx
              while (y < size.height) {
                drawLine(
                  color = ruleColor,
                  start = Offset(0f, y),
                  end = Offset(size.width, y),
                  strokeWidth = 1.dp.toPx(),
                )
                y += stepPx
              }
            }
            .padding(start = 22.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        ) {
          BasicTextField(
            value = body,
            onValueChange = {
              if (it.length <= 10000) {
                body = it
                onUpdate(note.copy(title = title, body = it, items = items), false)
              }
            },
            textStyle = TextStyle(
              fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
              fontSize = 15.sp,
              lineHeight = 28.sp,
              color = colors.ink,
            ),
            cursorBrush = SolidColor(colors.acc),
            minLines = 6,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
              if (body.isEmpty()) {
                Text(
                  text = "Write here…",
                  style = TextStyle(
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    fontSize = 15.sp,
                    lineHeight = 28.sp,
                    color = colors.mute,
                  ),
                )
              }
              inner()
            },
          )
        }
      }

      // Attached Photos Row
      if (note.photos.isNotEmpty()) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          note.photos.forEachIndexed { photoIdx, b64 ->
            val bmp = remember(b64) { ExportUtils.decodeBase64Bitmap(b64) }
            Box(
              modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, colors.line, RoundedCornerShape(12.dp)),
            ) {
              if (bmp != null) {
                Image(
                  bitmap = bmp.asImageBitmap(),
                  contentDescription = "Attached photo ${photoIdx + 1}",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              }
              val confirming = pendingDeletePhotoIdx == photoIdx
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = colors.card.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, if (confirming) colors.exp else colors.line),
                modifier = Modifier
                  .align(Alignment.TopEnd)
                  .padding(4.dp)
                  .clip(RoundedCornerShape(8.dp))
                  .clickable {
                    if (confirming) {
                      pendingDeletePhotoIdx = null
                      val updatedPhotos = note.photos.toMutableList().apply { removeAt(photoIdx) }
                      onUpdate(note.copy(title = title, body = body, items = items, photos = updatedPhotos), true)
                    } else {
                      pendingDeletePhotoIdx = photoIdx
                    }
                  },
              ) {
                Text(
                  text = if (confirming) "Delete?" else "✕",
                  style = MaterialTheme.typography.labelSmall,
                  color = if (confirming) colors.exp else colors.ink,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
              }
            }
          }
        }
      }

      // Note Actions Row
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        NoteActionChip(
          icon = Icons.Rounded.PhotoCamera,
          label = "Photo",
          tint = colors.ink,
          borderColor = colors.line,
          onClick = { onPickPhoto(note.copy(title = title, body = body, items = items)) },
        )
        NoteActionChip(
          icon = Icons.Rounded.Share,
          label = "Share",
          tint = colors.ink,
          borderColor = colors.line,
          onClick = { onShare(note.copy(title = title, body = body, items = items)) },
        )
        NoteActionChip(
          icon = Icons.Rounded.SaveAlt,
          label = "Save file",
          tint = colors.ink,
          borderColor = colors.line,
          onClick = { onSaveFile(note.copy(title = title, body = body, items = items)) },
        )
        NoteActionChip(
          icon = Icons.Rounded.DeleteOutline,
          label = if (pendingDeleteNote) "Delete?" else "Delete",
          tint = if (pendingDeleteNote) colors.exp else colors.mute,
          borderColor = if (pendingDeleteNote) colors.exp else colors.line,
          onClick = {
            if (pendingDeleteNote) {
              pendingDeleteNote = false
              onDelete()
            } else {
              pendingDeleteNote = true
            }
          },
        )
      }
    }
  }
}

@Composable
private fun NoteActionChip(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  tint: Color,
  borderColor: Color,
  onClick: () -> Unit,
) {
  val colors = LocalLedgerColors.current
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = colors.field,
    border = BorderStroke(1.dp, borderColor),
    modifier = Modifier
      .height(38.dp)
      .clip(RoundedCornerShape(10.dp))
      .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
      Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
  }
}
