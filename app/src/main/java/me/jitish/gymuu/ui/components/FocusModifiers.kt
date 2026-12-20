package me.jitish.gymuu.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Modifier.clearFocusOnKeyboardDismiss(): Modifier {
    var focused by remember { mutableStateOf(false) }
    if (focused) {
        val focusManager = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val visible = WindowInsets.isImeVisible
        var shown by remember { mutableStateOf(false) }

        BackHandler {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        }
        LaunchedEffect(visible) {
            if (visible) shown = true
            else if (shown) focusManager.clearFocus(force = true)
        }
    }
    return onFocusChanged { focused = it.isFocused }
}
