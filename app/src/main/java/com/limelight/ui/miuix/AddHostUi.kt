package com.limelight.ui.miuix

import com.limelight.ui.components.AppDialog
import com.limelight.ui.components.DialogButtons

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.limelight.R
import java.util.function.Consumer
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TextField

object AddHostUi {
    @JvmStatic
    fun attach(activity: ComponentActivity, onAdd: Consumer<String>) = activity.showPage {
        val address = rememberTextFieldState()
        val keyboard = LocalSoftwareKeyboardController.current
        val value = address.text.toString().trim()
        val submit = {
            if (value.isNotEmpty()) {
                keyboard?.hide()
                onAdd.accept(value)
            }
        }
        if (com.limelight.ui.expressive.LocalExpressive.current) {
            com.limelight.ui.expressive.ExpressiveAddHost(address, submit, activity::finish)
            return@showPage
        }
        Scaffold(containerColor = Color.Transparent) {
            AppDialog(show = true, title = stringResource(R.string.title_add_pc), onDismissRequest = activity::finish) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TextField(
                        address,
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(R.string.miuix_address),
                        lineLimits = TextFieldLineLimits.SingleLine,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        onKeyboardAction = { submit() },
                    )
                    DialogButtons(
                        positive = stringResource(R.string.miuix_add),
                        onPositive = submit,
                        negative = stringResource(android.R.string.cancel),
                        onNegative = activity::finish,
                        enabled = value.isNotEmpty(),
                    )
                }
            }
        }
    }
}
