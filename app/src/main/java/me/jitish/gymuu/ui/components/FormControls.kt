package me.jitish.gymuu.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import me.jitish.gymuu.ui.theme.GymuuBorder
import me.jitish.gymuu.ui.theme.GymuuCard
import me.jitish.gymuu.ui.theme.GymuuDanger
import me.jitish.gymuu.ui.theme.GymuuMuted

@Composable
internal fun GymuuInput(
    label: String,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    trailing: @Composable (() -> Unit)? = null,
    helper: String? = null,
    autoFocus: Boolean = false
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            delay(150)
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = GymuuMuted, fontSize = 12.sp, letterSpacing = 0.8.sp)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = Color(0xFF6E6E6E)) },
            trailingIcon = trailing,
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedContainerColor = Color(0xFF151515),
                unfocusedContainerColor = Color(0xFF151515),
                focusedBorderColor = GymuuBorder,
                unfocusedBorderColor = GymuuBorder,
                cursorColor = Color.White
            ),
            shape = RoundedCornerShape(9.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clearFocusOnKeyboardDismiss()
                .semantics { contentDescription = label }
                .focusRequester(focusRequester)
        )
        helper?.let { Text(it, color = GymuuMuted, fontSize = 11.sp) }
    }
}

@Composable
internal fun NameDialog(title: String, initialValue: String, label: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by rememberSaveable(initialValue, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(textFieldValueAtEnd(initialValue))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GymuuCard,
        title = { Text(title, color = Color.White) },
        text = { GymuuInput(label = label, value = value, onValueChange = { value = it }, placeholder = "e.g. Push Day", autoFocus = true) },
        confirmButton = {
            TextButton(enabled = value.text.isNotBlank(), onClick = { onConfirm(value.text) }) {
                Text("CONFIRM")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = GymuuMuted) } }
    )
}

@Composable
internal fun ConfirmDeleteDialog(title: String, text: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = GymuuCard,
        title = { Text(title, color = Color.White) },
        text = { Text(text, color = GymuuMuted) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("DELETE", color = GymuuDanger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = Color.White) } }
    )
}

@Composable
internal fun InlineEditText(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier,
    placeholder: String = "",
    label: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    inputTransformation: InputTransformation? = null
) {
    val state = remember { TextFieldState(value) }
    val update by rememberUpdatedState(onValueChange)
    val model by rememberUpdatedState(value)
    var focused by remember { mutableStateOf(false) }

    // A late model update must not reset an active IME selection or composing region.
    LaunchedEffect(state) {
        var previous = value
        snapshotFlow { state.text.toString() to if (focused) null else model }.collect { (text, external) ->
            if (text != previous) {
                previous = text
                update(text)
            } else if (external != null && external != text) {
                previous = external
                state.setTextAndPlaceCursorAtEnd(external)
            }
        }
    }

    val centered = label != null
    val style = TextStyle(
        color = Color.White, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start
    )
    BasicTextField(
        state = state,
        inputTransformation = inputTransformation,
        lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
        textStyle = style,
        modifier = modifier
            .heightIn(min = 48.dp)
            .semantics { if (label != null) contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .clearFocusOnKeyboardDismiss(),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        decorator = { inner ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                if (label != null) Text(label, color = GymuuMuted, fontSize = 10.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp)
                Box(Modifier.fillMaxWidth(), contentAlignment = if (centered) Alignment.Center else Alignment.CenterStart) {
                    if (state.text.isBlank() && placeholder.isNotEmpty()) {
                        Text(placeholder, style = style, color = if (centered) Color.White else GymuuMuted)
                    }
                    inner()
                }
            }
        }
    )
}

internal fun textFieldValueAtEnd(text: String): TextFieldValue {
    return TextFieldValue(
        text = text,
        selection = TextRange(text.length)
    )
}
