package com.limelight.ui.miuix

import com.limelight.ui.expressive.GroupItem

import com.limelight.ui.expressive.*
import com.limelight.ui.components.AppChoice
import com.limelight.ui.components.AppCard
import com.limelight.ui.components.AppPage
import com.limelight.ui.components.AppSection
import com.limelight.ui.components.AppSetting
import com.limelight.ui.components.AppSwitch

import android.app.LocaleManager
import android.content.SharedPreferences
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import com.limelight.utils.LocalizedActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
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
import top.yukonga.miuix.kmp.basic.Text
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
    var showLanguagePicker by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) }
    val selectMode: (AppearanceMode) -> Unit = { mode ->
        updatePreferences { putString(InterfaceOptionKeys.Mode, mode.name) }
    }
    InterfaceTheme(options, dark) {
        val expressive = LocalExpressive.current
        AppPage(
            title = stringResource(R.string.category_ui_settings).trim(),
            onBack = onBack,
            scrollHaptics = true,
        ) { insets ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().consumeWindowInsets(insets).padding(horizontal = if (expressive) 4.dp else 0.dp),
                contentPadding = pagePadding(insets),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (expressive) {
                    item {
                        Column {
                            androidx.compose.material3.Text(
                                stringResource(R.string.miuix_stream_display),
                                Modifier.padding(start = 8.dp, top = 16.dp, bottom = 10.dp),
                                color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                            )
                            ExpressiveModeButtons(options.mode, selectMode)
                        }
                    }
                } else {
                    item {
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            ThemePreview(stringResource(R.string.miuix_light_mode), false, !dark, wide, Modifier.weight(1f)) {
                                selectMode(AppearanceMode.Light)
                            }
                            ThemePreview(stringResource(R.string.miuix_dark_mode), true, dark, wide, Modifier.weight(1f)) {
                                selectMode(AppearanceMode.Dark)
                            }
                        }
                    }
                    item {
                        AppCard {
                            AppSwitch(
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
                }
                item {
                    AppCard {
                        AppChoice(
                            title = stringResource(R.string.interface_style),
                            items = UiStyle.entries.map { it.label },
                            selectedIndex = options.style.ordinal,
                            onSelectedIndexChange = { index ->
                                updatePreferences { putString(InterfaceOptionKeys.Style, UiStyle.entries[index].name) }
                            },
                        )
                    }
                }
                if (!expressive) item {
                    AppSection(stringResource(R.string.miuix_colors)) {
                        AppSwitch(
                            title = stringResource(R.string.miuix_dynamic_colors),
                            checked = options.dynamicColors,
                            onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.DynamicColors, it) } },
                        )
                        if (options.dynamicColors) {
                            AppChoice(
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
                        AppSection(stringResource(R.string.miuix_appearance_interaction)) {
                            val showStyle = options.predictiveBack && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                            if (!expressive) AppSwitch(
                                title = stringResource(R.string.miuix_enable_blur),
                                summary = stringResource(R.string.miuix_enable_blur_summary),
                                checked = options.blur,
                                onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.Blur, it) } },
                            )
                            GroupItem(0, if (showStyle) 2 else 1) {
                                AppSwitch(
                                    title = stringResource(R.string.miuix_predictive_back),
                                    checked = options.predictiveBack,
                                    onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.PredictiveBack, it) } },
                                )
                            }
                            if (showStyle) {
                                GroupItem(1, 2) {
                                    AppChoice(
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
                }
                item {
                    AppCard {
                        val tags = stringArrayResource(R.array.language_values)
                        val names = stringArrayResource(R.array.language_names)
                        val tag = languageTag.substringBefore(',').ifBlank { "default" }
                        val index = tags.indexOfFirst { it.equals(tag, ignoreCase = true) }
                        GroupItem(0, 2) {
                            if (showLanguagePicker) {
                                AppChoice(
                                    title = stringResource(R.string.title_language_list),
                                    items = names.toList(),
                                    selectedIndex = index.coerceAtLeast(0),
                                    onSelectedIndexChange = { index ->
                                        onLanguageSelected(tags[index].takeUnless { it == "default" }.orEmpty())
                                    },
                                )
                            } else {
                                AppSetting(
                                    title = stringResource(R.string.title_language_list),
                                    endActions = {
                                        if (expressive) ExpressiveValue(names.getOrNull(index) ?: tag)
                                    },
                                    onClick = { showLanguagePicker = !openLanguage() },
                                )
                            }
                        }
                        GroupItem(1, 2) {
                            AppSwitch(
                                title = stringResource(R.string.title_checkbox_small_icon_mode),
                                checked = options.smallIcons,
                                onCheckedChange = { updatePreferences { putBoolean(InterfaceOptionKeys.SmallIcons, it) } },
                            )
                        }
                    }
                }
            }
        }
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
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier.fillMaxWidth()
                .squircleBorder(3.dp, if (selected) colors.primary else Color.Transparent, frameRadius)
                .padding(frameInset),
        ) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(if (wide) 2f else 1f).squircleClip(cardRadius)) {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF406EFF), Color(0xFF55B9FA))))
                val panel = (if (dark) Color.Black else Color.White).copy(alpha = 0.2f)
                val line = if (dark) Color.White.copy(alpha = 0.35f) else Color(0xFF285ABC).copy(alpha = 0.6f)
                // Miuix Demo uses a 680-unit illustration, centered in 70% of a wide card.
                val dx = size.width * (if (wide) 0.7f else 1f) / 680f
                val dy = size.height / 680f
                val unit = minOf(dx, dy)
                val left = center.x - 292f * dx
                repeat(2) { row ->
                    val top = (148f + row * 208f) * dy
                    drawRoundRect(panel, Offset(left, top), Size(584f * dx, 176f * dy), CornerRadius(44f * unit))
                    repeat(2) { index ->
                        val width = if (index == 0) 460f else 312f
                        drawRoundRect(line, Offset(left + 64f * dx, top + (52f + index * 48f) * dy),
                            Size(width * dx, 24f * dy), CornerRadius(12f * unit))
                    }
                }
            }
        }
        Text(
            title,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurfaceSecondary,
        )
    }
}
