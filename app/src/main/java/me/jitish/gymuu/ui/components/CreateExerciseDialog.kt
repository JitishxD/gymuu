package me.jitish.gymuu.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.jitish.gymuu.FilePicker
import me.jitish.gymuu.data.routine.CreateExerciseDraft
import me.jitish.gymuu.data.routine.CustomExercise
import me.jitish.gymuu.data.routine.TIME_INPUT_PATTERN
import me.jitish.gymuu.data.routine.isRemoteMedia
import me.jitish.gymuu.ui.media.PickedMedia
import me.jitish.gymuu.ui.media.checkPickedMedia
import me.jitish.gymuu.ui.media.inferExerciseMediaMimeType
import me.jitish.gymuu.ui.media.mediaAttachmentLabel
import me.jitish.gymuu.ui.media.savePickedMedia
import me.jitish.gymuu.ui.media.webMediaLinkError
import me.jitish.gymuu.ui.theme.GymuuBorder
import me.jitish.gymuu.ui.theme.GymuuCard
import me.jitish.gymuu.ui.theme.GymuuCardAlt
import me.jitish.gymuu.ui.theme.GymuuDanger
import me.jitish.gymuu.ui.theme.GymuuMuted

@Composable
internal fun CreateExerciseDialog(initial: CustomExercise?, onDismiss: () -> Unit, onConfirm: (CreateExerciseDraft) -> Unit) {
    val context = LocalContext.current.applicationContext
    var name by rememberSaveable(initial?.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(textFieldValueAtEnd(initial?.name.orEmpty()))
    }
    var sets by rememberSaveable(initial?.id) { mutableIntStateOf(initial?.sets ?: 3) }
    var reps by rememberSaveable(initial?.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(textFieldValueAtEnd(initial?.reps.orEmpty()))
    }
    var rest by rememberSaveable(initial?.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(textFieldValueAtEnd(initial?.rest.orEmpty()))
    }
    val initialMediaUrl = initial?.mediaUrl.orEmpty()
    val initialMediaIsLink = initialMediaUrl.isRemoteMedia()
    var mediaMode by rememberSaveable(initial?.id, initial?.mediaUrl, initial?.mediaMimeType) {
        mutableStateOf(if (initialMediaIsLink) MEDIA_MODE_LINK else MEDIA_MODE_UPLOAD)
    }
    var pickedUrl by rememberSaveable(initial?.id, initial?.mediaUrl, initial?.mediaMimeType) {
        mutableStateOf<String?>(null)
    }
    var linkMediaUrl by rememberSaveable(initial?.id, initial?.mediaUrl, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(textFieldValueAtEnd(if (initialMediaIsLink) initialMediaUrl else ""))
    }
    var mediaRemoved by rememberSaveable(initial?.id, initial?.mediaUrl, initial?.mediaMimeType) {
        mutableStateOf(false)
    }
    var pickNumber by remember { mutableIntStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf<Job?>(null) }
    fun selectMedia(uri: Uri?) {
        uri ?: return
        mediaMode = MEDIA_MODE_UPLOAD
        pickedUrl = uri.toString()
        pickNumber++
    }
    val filePicker = rememberLauncherForActivityResult(FilePicker, ::selectMedia)
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), ::selectMedia)

    // Restore and revalidate the selection, but never replay confirmation after recreation.
    val upload = pickedUrl.takeIf { mediaMode == MEDIA_MODE_UPLOAD }
    var checked by remember(upload, pickNumber) { mutableStateOf<PickedMedia?>(null) }
    var copyError by remember(upload, pickNumber) { mutableStateOf<String?>(null) }
    if (upload != null) {
        LaunchedEffect(upload, pickNumber) {
            checked = withContext(Dispatchers.IO) { checkPickedMedia(context, upload.toUri()) }
        }
    }
    val validatingMedia = upload != null && checked == null
    val selectedMediaUrl = upload ?: linkMediaUrl.text.trim().takeIf {
        mediaMode == MEDIA_MODE_LINK && it.isNotBlank()
    } ?: initialMediaUrl.takeUnless { mediaRemoved }.orEmpty()
    val unchanged = upload == null && selectedMediaUrl == initialMediaUrl
    val selectedMediaMimeType = when {
        upload != null -> checked?.mimeType
        unchanged -> initial?.mediaMimeType
        else -> inferExerciseMediaMimeType(selectedMediaUrl, null)
    }
    val mediaErrorMessage = when {
        upload != null -> checked?.error
        unchanged -> null
        else -> webMediaLinkError(selectedMediaUrl, selectedMediaMimeType)
    }
    val validRest = rest.text == initial?.rest || rest.text.isBlank() ||
        (rest.text.any(Char::isDigit) && TIME_INPUT_PATTERN.matches(rest.text.trim()))
    val canConfirm = name.text.isNotBlank() && validRest && !validatingMedia && mediaErrorMessage == null

    fun dismiss() {
        saving?.cancel()
        onDismiss()
    }

    Dialog(onDismissRequest = ::dismiss) {
        Surface(shape = RoundedCornerShape(25.dp), color = GymuuCard, border = BorderStroke(1.dp, GymuuBorder), modifier = Modifier.fillMaxWidth()) {
            if (saving != null) {
                Column(Modifier.padding(20.dp)) {
                    Text("Saving media…", color = Color.White)
                    TextButton(onClick = ::dismiss) { Text("CANCEL", color = Color.White) }
                }
                return@Surface
            }
            Column(
                Modifier
                    .padding(20.dp)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    if (initial == null) "CREATE EXERCISE" else "EDIT EXERCISE",
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                GymuuInput(label = "NAME", value = name, onValueChange = { name = it }, placeholder = "e.g. Bench Press", autoFocus = copyError == null)
                Column {
                    Text("SETS", color = GymuuMuted, fontSize = 12.sp, letterSpacing = 0.8.sp)
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .border(1.dp, GymuuBorder, RoundedCornerShape(9.dp))
                                .clickable { expanded = true }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(sets.toString(), color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = GymuuMuted)
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.background(GymuuCardAlt)) {
                            (1..10).forEach { count ->
                                DropdownMenuItem(text = { Text(count.toString(), color = Color.White) }, onClick = {
                                    sets = count
                                    expanded = false
                                })
                            }
                        }
                    }
                }
                GymuuInput(
                    label = "REPS",
                    value = reps,
                    onValueChange = { reps = it },
                    placeholder = "e.g. 10",
                    trailing = { Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = GymuuMuted) },
                    helper = "Enter a number or a range, such as 10-12."
                )
                GymuuInput(
                    label = "REST (MIN)",
                    value = rest,
                    onValueChange = { rest = it },
                    placeholder = "e.g. 1:30 or 2",
                    trailing = { Icon(Icons.Default.Timer, contentDescription = null, tint = GymuuMuted) },
                    helper = if (validRest) null else "Use minutes or minutes:seconds, for example 1:30."
                )
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("MEDIA", color = GymuuMuted, fontSize = 12.sp, letterSpacing = 0.8.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        MediaModeButton(
                            label = "UPLOAD",
                            icon = Icons.Default.UploadFile,
                            selected = mediaMode == MEDIA_MODE_UPLOAD,
                            onClick = { mediaMode = MEDIA_MODE_UPLOAD },
                            modifier = Modifier.weight(1f).widthIn(min = 113.dp)
                        )
                        MediaModeButton(
                            label = "LINK",
                            icon = Icons.Default.Link,
                            selected = mediaMode == MEDIA_MODE_LINK,
                            onClick = { mediaMode = MEDIA_MODE_LINK },
                            modifier = Modifier.weight(1f).widthIn(min = 113.dp)
                        )
                    }
                    if (mediaMode == MEDIA_MODE_UPLOAD) {
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            TextButton(onClick = { filePicker.launch(Unit) }) {
                                Text("CHOOSE FILE", color = Color.White)
                            }
                            TextButton(onClick = { photos.launch(PickVisualMediaRequest()) }) {
                                Text("PHOTOS", color = Color.White)
                            }
                        }
                    } else {
                        GymuuInput(
                            label = "WEB LINK",
                            value = linkMediaUrl,
                            onValueChange = { linkMediaUrl = it },
                            placeholder = "https://example.com/demo.mp4",
                            trailing = { Icon(Icons.Default.Link, contentDescription = null, tint = GymuuMuted) }
                        )
                    }
                    if (selectedMediaUrl.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, tint = GymuuMuted)
                            Text(
                                mediaAttachmentLabel(selectedMediaUrl, selectedMediaMimeType),
                                color = GymuuMuted,
                                fontSize = 11.sp,
                                letterSpacing = 0.8.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                if (mediaMode == MEDIA_MODE_LINK || linkMediaUrl.text == selectedMediaUrl) {
                                    linkMediaUrl = TextFieldValue()
                                }
                                if (upload != null) pickedUrl = null
                                mediaRemoved = true
                            }) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = GymuuMuted)
                                Text("REMOVE", color = GymuuMuted, letterSpacing = 0.8.sp)
                            }
                        }
                    }
                    if (validatingMedia) {
                        Text("Checking media…", color = GymuuMuted, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    (mediaErrorMessage ?: copyError)?.let { message ->
                        Text(message, color = GymuuDanger, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
                Spacer(Modifier.heightIn(min = 14.dp))
                FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = ::dismiss) { Text("CANCEL", color = Color.White, letterSpacing = 0.8.sp) }
                    TextButton(enabled = canConfirm, onClick = {
                        if (saving != null) return@TextButton
                        val draft = CreateExerciseDraft(
                            id = initial?.id, name = name.text.trim(), sets = sets, reps = reps.text, rest = rest.text,
                            mediaUrl = selectedMediaUrl.takeIf { it.isNotBlank() },
                            mediaMimeType = selectedMediaMimeType
                        )
                        if (upload == null) {
                            onConfirm(draft)
                        } else {
                            saving = scope.launch {
                                if (!savePickedMedia(context, draft, onConfirm)) {
                                    copyError = "Could not save the file. Check storage and choose a readable file up to 64 MiB."
                                    saving = null
                                }
                            }
                        }
                    }) { Text("CONFIRM", color = if (canConfirm) Color.White else GymuuMuted, letterSpacing = 0.8.sp) }
                }
            }
        }
    }
}

@Composable
private fun MediaModeButton(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) Color.White else Color(0xFF151515),
        border = BorderStroke(1.dp, if (selected) Color.White else GymuuBorder),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) Color.Black else Color.White)
            Text(label, color = if (selected) Color.Black else Color.White, fontSize = 11.sp, letterSpacing = 0.8.sp)
        }
    }
}

private const val MEDIA_MODE_UPLOAD = "upload"
private const val MEDIA_MODE_LINK = "link"
