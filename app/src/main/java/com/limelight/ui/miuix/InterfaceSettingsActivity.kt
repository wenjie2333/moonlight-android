package com.limelight.ui.miuix

import android.app.LocaleManager
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import com.limelight.utils.LocalizedActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.limelight.R
import com.limelight.preferences.LanguagePreference
import com.limelight.preferences.PreferenceConfiguration
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.squircleBorder
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.theme.MiuixTheme

class InterfaceSettingsActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val systemLanguage = LanguagePreference(this)
        showPage(onBackWithoutPreview = ::finish, previewPreviousPage = true) {
            val prefs = rememberDefaultPreferences()
            InterfaceSettingsPage(
                onBack = ::finish,
                openLanguage = systemLanguage::openSystemLanguageSettings,
                languageTag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags()
                } else {
                    prefs.getString(PreferenceConfiguration.LANGUAGE_PREF_STRING, null).orEmpty()
                },
                onLanguageSelected = { tag ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
                    } else {
                        prefs.edit {
                            putString(PreferenceConfiguration.LANGUAGE_PREF_STRING, tag.ifEmpty { PreferenceConfiguration.DEFAULT_LANGUAGE })
                        }
                        recreate()
                    }
                },
                updatePreferences = { change -> prefs.edit(action = change) },
            )
        }
    }
}

@Composable
internal fun InterfaceSettingsPage(
    onBack: () -> Unit,
    openLanguage: () -> Boolean,
    languageTag: String,
    onLanguageSelected: (String) -> Unit,
    updatePreferences: (SharedPreferences.Editor.() -> Unit) -> Unit,
) {
    val options = LocalInterfaceOptions.current
    val systemDark = isSystemInDarkTheme()
    val dark = options.mode.fixedDark ?: systemDark
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    var showLanguagePicker by remember { mutableStateOf(false) }
    val selectMode: (AppearanceMode) -> Unit = { mode ->
        updatePreferences { putString(InterfaceOptionKeys.Mode, mode.name) }
    }
    MoonlightPage(
        title = stringResource(R.string.category_ui_settings).trim(),
        onBack = onBack,
        scrollHaptics = true,
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().consumeWindowInsets(insets),
            contentPadding = pagePadding(insets),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreview(stringResource(R.string.miuix_light_mode), false, !dark, wide, Modifier.weight(1f)) {
                        selectMode(AppearanceMode.Light)
                    }
                    ThemePreview(stringResource(R.string.miuix_dark_mode), true, dark, wide, Modifier.weight(1f)) {
                        selectMode(AppearanceMode.Dark)
                    }
                }
            }
            item {
                Card {
                    SwitchPreference(
                        title = stringResource(R.string.miuix_follow_system),
                        checked = options.mode == AppearanceMode.System,
                        onCheckedChange = { follow ->
                            selectMode(when {
                                follow -> AppearanceMode.System
                                dark -> AppearanceMode.Dark
                                else -> AppearanceMode.Light
                            })
                        },
                    )
                }
            }
            item {
                InterfaceSection(R.string.miuix_colors) {
                    SwitchPreference(
                        title = stringResource(R.string.miuix_dynamic_colors),
                        checked = options.dynamicColors,
                        onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.DynamicColors, it) } },
                    )
                    if (options.dynamicColors) {
                        GlassDropdownPreference(
                            backdrop = LocalPageBackdrop.current,
                            items = ThemeColor.entries.map { stringResource(it.label) },
                            selectedIndex = options.themeColor.ordinal,
                            title = stringResource(R.string.miuix_theme_color),
                            onSelectedIndexChange = { index ->
                                updatePreferences { putString(InterfaceOptionKeys.Color, ThemeColor.entries[index].name) }
                            },
                        )
                    }
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    InterfaceSection(R.string.miuix_appearance_interaction) {
                        SwitchPreference(
                            title = stringResource(R.string.miuix_enable_blur),
                            summary = stringResource(R.string.miuix_enable_blur_summary),
                            checked = options.blur,
                            onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.Blur, it) } },
                        )
                        SwitchPreference(
                            title = stringResource(R.string.miuix_predictive_back),
                            checked = options.predictiveBack,
                            onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.PredictiveBack, it) } },
                        )
                        if (options.predictiveBack && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            GlassDropdownPreference(
                                backdrop = LocalPageBackdrop.current,
                                items = listOf("Miuix", "AOSP"),
                                selectedIndex = options.backStyle.ordinal,
                                title = stringResource(R.string.miuix_back_style),
                                onSelectedIndexChange = { index ->
                                    updatePreferences { putString(InterfaceOptionKeys.BackStyle, BackStyle.entries[index].name) }
                                },
                            )
                        }
                    }
                }
            }
            item {
                Card {
                    if (showLanguagePicker) {
                        val tags = stringArrayResource(R.array.language_values)
                        GlassDropdownPreference(
                            backdrop = LocalPageBackdrop.current,
                            title = stringResource(R.string.title_language_list),
                            items = stringArrayResource(R.array.language_names).toList(),
                            selectedIndex = tags.indexOf(languageTag).coerceAtLeast(0),
                            onSelectedIndexChange = { index ->
                                onLanguageSelected(tags[index].takeUnless { it == "default" }.orEmpty())
                            },
                        )
                    } else {
                        ArrowPreference(
                            title = stringResource(R.string.title_language_list),
                            onClick = { showLanguagePicker = !openLanguage() },
                        )
                    }
                    SwitchPreference(
                        title = stringResource(R.string.title_checkbox_small_icon_mode),
                        checked = options.smallIcons,
                        onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.SmallIcons, it) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun InterfaceSection(title: Int, content: @Composable () -> Unit) {
    Column {
        SmallTitle(
            stringResource(title),
            insideMargin = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 8.dp),
        )
        Card { content() }
    }
}

@Composable
private fun ThemePreview(
    title: String,
    dark: Boolean,
    selected: Boolean,
    wide: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val cardRadius = 20.dp
    val frameInset = 6.dp
    val frameRadius = cardRadius + frameInset
    Column(
        modifier.squircleClip(frameRadius).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .squircleBorder(3.dp, if (selected) colors.primary else Color.Transparent, frameRadius)
                .padding(frameInset),
        ) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(if (wide) 2f else 1f).squircleClip(cardRadius)
                    .background(Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA)))),
                contentAlignment = Alignment.Center,
            ) {
                val panel = if (dark) Color(0xFF183B71).copy(alpha = 0.42f) else Color.White.copy(alpha = 0.26f)
                val line = if (dark) Color.White.copy(alpha = 0.52f) else Color(0xFF285ABC).copy(alpha = 0.60f)
                Column(Modifier.fillMaxWidth(0.84f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(2) {
                        Column(
                            Modifier.fillMaxWidth().squircleClip(12.dp).background(panel).padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Spacer(Modifier.fillMaxWidth().height(5.dp).squircleClip(3.dp).background(line))
                            Spacer(Modifier.fillMaxWidth(0.68f).height(5.dp).squircleClip(3.dp).background(line))
                        }
                    }
                }
            }
        }
        Text(
            title,
            style = MiuixTheme.textStyles.body2,
            color = if (selected) colors.primary else colors.onSurfaceSecondary,
        )
    }
}
