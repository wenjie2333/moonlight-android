package com.limelight.ui.miuix

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

@Preview(name = "界面设置 · 浅色", widthDp = 411, heightDp = 915, locale = "zh-rCN", apiLevel = 36)
@Preview(
    name = "界面设置 · 深色",
    widthDp = 411,
    heightDp = 915,
    locale = "zh-rCN",
    apiLevel = 36,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun InterfaceSettingsPreview() {
    MoonlightTheme(
        options = InterfaceOptions(
            mode = AppearanceMode.System,
            themeColor = ThemeColor.Blue,
            dynamicColors = true,
            blur = false,
            progressiveTopBarBlur = true,
            predictiveBack = true,
            backStyle = BackStyle.Aosp,
            smallIcons = true,
        ),
    ) {
        InterfaceSettingsPage(
            onBack = {},
            openLanguage = { false },
            languageTag = "",
            onLanguageSelected = {},
            updatePreferences = {},
        )
    }
}
