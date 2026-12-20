package com.limelight.ui.miuix

import com.limelight.ui.expressive.GroupItem

import com.limelight.ui.expressive.LocalExpressive
import com.limelight.ui.components.AppPage
import com.limelight.ui.components.AppCard
import androidx.compose.material3.MaterialTheme
import com.limelight.ui.components.AppSetting

import android.os.Bundle
import com.limelight.utils.LocalizedActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.limelight.BuildConfig
import com.limelight.R
import com.limelight.utils.HelpLauncher
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val GITHUB = "https://github.com"
private const val PROJECT = "$GITHUB/wenjie2333/moonlight-android"
private const val UPSTREAM = "$GITHUB/moonlight-stream/moonlight-android"

class AboutActivity : LocalizedActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showPage(onBackWithoutPreview = ::finish, previewPreviousPage = true) {
            AboutPage(onBack = ::finish)
        }
    }
}

@Composable
private fun AboutPage(onBack: () -> Unit) {
    if (LocalExpressive.current) {
        AppPage(stringResource(R.string.miuix_about), onBack) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val resources = LocalResources.current
                    val theme = LocalContext.current.theme
                    val iconSize = 80.dp
                    val pixels = with(LocalDensity.current) { iconSize.roundToPx() }
                    val launcherIcon = remember(resources, theme, LocalConfiguration.current, pixels) {
                        resources.getDrawable(R.mipmap.ic_launcher, theme)
                            .toBitmap(pixels, pixels).asImageBitmap()
                    }
                    Image(launcherIcon, null, Modifier.padding(vertical = 20.dp).size(iconSize))
                    androidx.compose.material3.Text(stringResource(R.string.miuix_about_app_name),
                        style = MaterialTheme.typography.headlineMedium)
                    androidx.compose.material3.Text(
                        stringResource(R.string.miuix_about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(28.dp))
                    AppCard { ProjectLinks() }
                    Spacer(Modifier.height(12.dp))
                    AppCard { LicenseLinks() }
                }
            }
        }
        return
    }
    val dark = LocalInterfaceOptions.current.mode.fixedDark ?: isSystemInDarkTheme()
    val colors = MiuixTheme.colorScheme
    val shader = rememberAboutBackgroundShader()
    val backdrop = if (shader != null) rememberLayerBackdrop(backgroundColor = colors.surface) else null
    val brandBlend = remember(dark) {
        if (dark) {
            listOf(
                BlendColorEntry(Color(0xE6A1A1A1), BlurBlendMode.ColorDodge),
                BlendColorEntry(Color(0x4DE6E6E6), BlurBlendMode.LinearLight),
                BlendColorEntry(Color(0xFF1AF500), BlurBlendMode.Lab),
            )
        } else {
            listOf(
                BlendColorEntry(Color(0xCC4A4A4A), BlurBlendMode.ColorBurn),
                BlendColorEntry(Color(0xFF4F4F4F), BlurBlendMode.LinearLight),
                BlendColorEntry(Color(0xFF1AF200), BlurBlendMode.Lab),
            )
        }
    }
    val brandTexture = if (backdrop != null) {
        Modifier.textureBlur(
            backdrop = backdrop,
            shape = RectangleShape,
            blurRadius = 100f,
            colors = BlurDefaults.blurColors(blendColors = brandBlend),
            contentBlendMode = BlendMode.DstIn,
        )
    } else Modifier
    Box(Modifier.fillMaxSize()) {
        val background = Modifier.matchParentSize()
        AboutBackground(shader, dark, if (backdrop != null) background.layerBackdrop(backdrop) else background)
        AboutContent(onBack, brandTexture)
    }
}

@Composable
private fun AboutContent(
    onBack: () -> Unit,
    brandTexture: Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Box(
            modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            PageIcon(MiuixIcons.Symbol.ChevronBackward, stringResource(R.string.miuix_back), onBack)
        }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val spaceAboveLogo = (maxHeight * 0.095f).coerceIn(12.dp, 78.dp)
            val spaceAboveLinks = (maxHeight * 0.14f).coerceIn(28.dp, 120.dp)
            Column(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(spaceAboveLogo))
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier
                        // The launcher foreground has a transparent inset around the mark.
                        .size(152.dp)
                        .then(brandTexture),
                    colorFilter = ColorFilter.tint(colors.onBackground),
                )
                Text(
                    text = stringResource(R.string.miuix_about_app_name),
                    modifier = Modifier.semantics { heading() }.then(brandTexture),
                    color = colors.onBackground,
                    style = MiuixTheme.textStyles.main.copy(
                        fontSize = 34.sp,
                        lineHeight = 40.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(R.string.miuix_about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    color = colors.onSurfaceSecondary,
                    style = MiuixTheme.textStyles.body2,
                )
                Spacer(Modifier.height(spaceAboveLinks))
                GlassCard(Modifier.fillMaxWidth()) {
                    ProjectLinks()
                }
                Spacer(Modifier.height(12.dp))
                GlassCard(Modifier.fillMaxWidth()) {
                    LicenseLinks()
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun AboutLink(title: String, url: String, detail: String? = null) {
    val context = LocalContext.current
    val onClick = { HelpLauncher.launchUrl(context, url) }
    if (LocalExpressive.current) {
        AppSetting(title = title, summary = detail, onClick = onClick)
    } else if (detail == null) {
        AppSetting(title = title, onClick = onClick)
    } else {
        AppSetting(
            title = title,
            endActions = {
                Text(detail, color = MiuixTheme.colorScheme.onSurfaceVariantActions, style = MiuixTheme.textStyles.body2)
            },
            onClick = onClick,
        )
    }
}

@Composable
private fun ProjectLinks() {
    GroupItem(0, 2) { AboutLink(stringResource(R.string.miuix_about_source), "$PROJECT/tree/miuix", "GitHub") }
    GroupItem(1, 2) { AboutLink(stringResource(R.string.miuix_about_upstream), UPSTREAM, "GitHub") }
}

@Composable
private fun LicenseLinks() {
    GroupItem(0, 2) { AboutLink(stringResource(R.string.miuix_about_license), "$PROJECT/blob/miuix/LICENSE.txt", "GPL-3.0") }
    GroupItem(1, 2) { AboutLink(stringResource(R.string.miuix_about_third_party), "$PROJECT/blob/miuix/docs/upstream-sources.md") }
}
