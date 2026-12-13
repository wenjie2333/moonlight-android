package com.limelight.ui.miuix

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as MaterialText
import androidx.compose.material3.Icon as MaterialIcon
import com.limelight.ui.expressive.ExpressiveHost
import com.limelight.ui.expressive.LocalExpressive
import com.limelight.ui.components.AppCard
import com.limelight.ui.components.AppPage

import androidx.core.graphics.scale

import android.content.Context
import com.limelight.ui.state.GameEntry
import com.limelight.ui.state.rememberHosts
import com.limelight.ui.state.rememberGames
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.limelight.AppView
import com.limelight.R
import com.limelight.grid.AppGridAdapter
import com.limelight.grid.assets.CachedAppAssetLoader
import com.limelight.grid.PcGridAdapter
import com.limelight.nvstream.http.ComputerDetails
import java.util.function.Consumer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.FloatingActionButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

object LibraryUi {
    @JvmStatic
    fun hosts(
        activity: ComponentActivity,
        adapter: PcGridAdapter,
        add: Runnable,
        settings: Runnable,
        open: Consumer<ComputerDetails>,
        more: Consumer<ComputerDetails>
    ) = activity.showPage(onBackWithoutPreview = {
        if (activity.isTaskRoot) activity.moveTaskToBack(false) else activity.finish()
    }) {
        val hosts = rememberHosts(adapter, open, more)
        AppPage(
            title = stringResource(R.string.miuix_hosts),
            actions = {
                if (LocalExpressive.current) {
                    androidx.compose.material3.FilledTonalIconButton(onClick = settings::run, modifier = Modifier.padding(end = 12.dp)) {
                        MaterialIcon(rememberSymbolPainter(MiuixIcons.Symbol.Settings), stringResource(R.string.miuix_settings), Modifier.size(24.dp))
                    }
                } else PageIcon(MiuixIcons.Symbol.Settings, stringResource(R.string.miuix_settings), settings::run)
            },
            floatingActionButton = {
                if (LocalExpressive.current) {
                    androidx.compose.material3.FloatingActionButton(onClick = add::run) {
                        MaterialIcon(rememberSymbolPainter(MiuixIcons.Symbol.Add), stringResource(R.string.title_add_pc), Modifier.size(24.dp))
                    }
                } else FloatingActionButton(
                    onClick = add::run,
                    containerColor = ThemeColor.Blue.color ?: MiuixTheme.colorScheme.primary,
                ) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Add),
                        contentDescription = stringResource(R.string.title_add_pc),
                        tint = Color.White,
                    )
                }
            },
        ) { insets ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().consumeWindowInsets(insets),
                contentPadding = pagePadding(insets, extraBottomPadding = FloatingActionButtonDefaults.MinHeight + 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (hosts.isEmpty()) item {
                    if (LocalExpressive.current) LibraryHint(stringResource(R.string.miuix_discovery), Modifier)
                    else SmallTitle(
                        stringResource(R.string.miuix_discovery),
                        insideMargin = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 8.dp),
                    )
                }
                items(hosts, key = { it.uuid }) { host ->
                    val status = stringResource(host.status)
                    if (LocalExpressive.current) ExpressiveHost(host, status) else AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 10.dp)) {
                            Column(
                                Modifier.weight(1f).clickable { host.open() }.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(host.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(status, style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                            PageIcon(MiuixIcons.Symbol.More, stringResource(R.string.miuix_more)) { host.more() }
                        }
                    }
                }
            }
        }
    }
}

class GamesUi(
    activity: ComponentActivity,
    title: String,
    onOpen: (AppView.AppObject, Bitmap?) -> Unit,
) {
    private var adapter by mutableStateOf<AppGridAdapter?>(null)

    init {
        activity.showPage(onBackWithoutPreview = activity::finish, previewPreviousPage = true) {
            val current = adapter
            AppPage(title, onBack = activity::finish, scrollHaptics = true) { insets ->
                if (current == null) {
                    LibraryHint(stringResource(R.string.miuix_loading_apps), modifier = Modifier.padding(insets))
                } else {
                    val apps = rememberGames(current, onOpen)
                    val compact = LocalInterfaceOptions.current.smallIcons
                    if (apps.isEmpty()) {
                        LibraryHint(stringResource(R.string.miuix_no_games), modifier = Modifier.padding(insets))
                    } else LazyVerticalGrid(
                        columns = GridCells.Adaptive(if (compact) 100.dp else 145.dp),
                        modifier = Modifier.fillMaxSize().consumeWindowInsets(insets),
                        contentPadding = pagePadding(insets),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(apps, key = { it.id }) { entry ->
                            GameCard(current, entry)
                        }
                    }
                }
            }
        }
    }

    fun showApps(adapter: AppGridAdapter?) {
        this.adapter = adapter
    }
}

@Composable
private fun LibraryHint(label: String, modifier: Modifier) {
    if (LocalExpressive.current) MaterialText(label, modifier.padding(20.dp),
        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    else SmallTitle(label, modifier)
}

private class BoxArtLoaderView(context: Context) : ImageView(context) {
    val placeholder = TextView(context)
    var onArtChanged: ((Bitmap?) -> Unit)? = null

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        // The box-art loader installs its placeholders as drawables and delivers covers as bitmaps.
        onArtChanged?.invoke(null)
    }

    override fun setImageBitmap(bitmap: Bitmap?) {
        super.setImageBitmap(bitmap)
        onArtChanged?.invoke(bitmap)
    }
}

private fun coverAccent(bitmap: Bitmap): Color? {
    val scale = 48f / maxOf(bitmap.width, bitmap.height)
    val sample = if (scale < 1f) bitmap.scale(
        (bitmap.width * scale).toInt().coerceAtLeast(1),
        (bitmap.height * scale).toInt().coerceAtLeast(1),
        true,
    ) else bitmap
    val readable = if (sample.config == Bitmap.Config.HARDWARE) {
        sample.copy(Bitmap.Config.ARGB_8888, false)
    } else sample
    val pixels = IntArray(readable.width * readable.height)
    readable.getPixels(pixels, 0, readable.width, 0, 0, readable.width, readable.height)
    var red = 0f
    var green = 0f
    var blue = 0f
    var totalWeight = 0f
    for (pixel in pixels) {
        val color = Color(pixel)
        val chroma = maxOf(color.red, color.green, color.blue) - minOf(color.red, color.green, color.blue)
        // Keep neutral areas in the average while giving more weight to the artwork's color.
        val weight = color.alpha * (0.2f + chroma)
        red += color.red * weight
        green += color.green * weight
        blue += color.blue * weight
        totalWeight += weight
    }
    if (totalWeight == 0f) return null
    return Color(red / totalWeight, green / totalWeight, blue / totalWeight)
}

@Composable
private fun GameCard(
    adapter: AppGridAdapter,
    entry: GameEntry,
) {
    var art by remember(adapter, entry.id) { mutableStateOf<Bitmap?>(null) }
    val cover = remember(art) { art?.asImageBitmap() }
    val accent = art?.let { bitmap ->
        key(bitmap) {
            produceState<Color?>(null) {
                value = withContext(Dispatchers.Default) { coverAccent(bitmap) }
            }.value
        }
    }
    val expressive = LocalExpressive.current
    val titleColor = when {
        cover != null -> Color.White
        expressive -> MaterialTheme.colorScheme.onSurface
        else -> MiuixTheme.colorScheme.onSurfaceContainer
    }
    var footerHeight by remember { mutableIntStateOf(0) }
    val status = entry.status
    val open = { entry.open(art) }
    val content: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxWidth().aspectRatio(3f / 4f)
                .then(if (expressive) Modifier else Modifier.clickable(onClick = open)),
        ) {
            // Keep the existing async box-art loader; Compose draws its bitmap with both effects.
            AndroidView(
                factory = ::BoxArtLoaderView,
                modifier = Modifier.size(0.dp),
                update = { view ->
                    view.onArtChanged = { art = it }
                    adapter.bindBoxArt(entry.app, view, view.placeholder)
                },
                onRelease = {
                    it.onArtChanged = null
                    CachedAppAssetLoader.releaseImage(it)
                },
            )
            if (cover != null) {
                GameCover(cover, accent, footerHeight, Modifier.matchParentSize())
            }
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .onSizeChanged { footerHeight = it.height }.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                if (expressive) {
                    MaterialText(entry.title, color = titleColor, style = MaterialTheme.typography.titleMedium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    status?.let { MaterialText(stringResource(it), color = titleColor.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelMedium) }
                    return@Column
                }
                Text(
                    entry.title,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                status?.let {
                    Text(
                        stringResource(it),
                        color = titleColor.copy(alpha = 0.85f),
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
            }
        }
    }
    if (expressive) {
        androidx.compose.material3.Card(onClick = open, shape = MaterialTheme.shapes.large) { content() }
    } else AppCard(content = content)
}

@Composable
internal fun pagePadding(insets: PaddingValues, extraBottomPadding: Dp = 0.dp) = PaddingValues(
    start = insets.calculateStartPadding(LocalLayoutDirection.current) + 12.dp,
    end = insets.calculateEndPadding(LocalLayoutDirection.current) + 12.dp,
    top = insets.calculateTopPadding() + 10.dp,
    bottom = insets.calculateBottomPadding() + 12.dp + extraBottomPadding,
)
