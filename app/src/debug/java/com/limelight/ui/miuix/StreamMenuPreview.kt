package com.limelight.ui.miuix

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.limelight.preferences.StreamDisplaySettings

@Preview(name = "串流菜单 · 浅色", widthDp = 915, heightDp = 411, locale = "zh-rCN", apiLevel = 36)
@Preview(
    name = "串流菜单 · 深色",
    widthDp = 915,
    heightDp = 411,
    locale = "zh-rCN",
    apiLevel = 36,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun StreamMenuPreview() {
    MoonlightTheme {
        StreamMenuPanel(
            appName = "Desktop",
            statisticsVisible = false,
            controlsVisible = true,
            displaySettings = StreamDisplaySettings(1920, 1080, 60, 20_000),
            onAction = {},
        )
    }
}
