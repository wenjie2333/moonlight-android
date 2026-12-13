package com.limelight.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.limelight.ui.expressive.LocalExpressive
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField

@Composable
internal fun SettingField(
    state: TextFieldState, modifier: Modifier, label: String, keyboardOptions: KeyboardOptions,
    lineLimits: TextFieldLineLimits,
) {
    if (LocalExpressive.current) androidx.compose.material3.OutlinedTextField(
        state, modifier, label = { androidx.compose.material3.Text(label) },
        keyboardOptions = keyboardOptions, lineLimits = lineLimits,
    ) else TextField(state, modifier, label = label, keyboardOptions = keyboardOptions, lineLimits = lineLimits)
}

@Composable
internal fun SettingText(
    text: String, modifier: Modifier = Modifier, style: TextStyle? = null, color: Color = Color.Unspecified,
) {
    if (LocalExpressive.current) androidx.compose.material3.Text(
        text, modifier, style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    ) else if (style == null) Text(text, modifier)
    else Text(text, modifier, style = style, color = color)
}
