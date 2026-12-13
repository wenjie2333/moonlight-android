package com.limelight.ui.state

import android.database.DataSetObserver
import android.graphics.Bitmap
import android.widget.BaseAdapter
import androidx.compose.runtime.*
import com.limelight.AppView
import com.limelight.PcView
import com.limelight.R
import com.limelight.grid.AppGridAdapter
import com.limelight.grid.PcGridAdapter
import com.limelight.nvstream.http.ComputerDetails
import com.limelight.nvstream.http.PairingManager
import java.util.function.Consumer

internal class HostEntry(
    private val host: ComputerDetails,
    private val openHost: Consumer<ComputerDetails>,
    private val moreActions: Consumer<ComputerDetails>,
) {
    val uuid = host.uuid
    val name = host.name.orEmpty()
    val status = when (host.state) {
        ComputerDetails.State.ONLINE -> if (host.pairState == PairingManager.PairState.PAIRED) {
            R.string.pcview_menu_header_online
        } else R.string.pcview_menu_pair_pc
        ComputerDetails.State.OFFLINE -> R.string.pcview_menu_header_offline
        else -> R.string.pcview_menu_header_unknown
    }

    fun open() = openHost.accept(host)
    fun more() = moreActions.accept(host)
}

@Composable
internal fun rememberHosts(
    adapter: PcGridAdapter, open: Consumer<ComputerDetails>, more: Consumer<ComputerDetails>,
): List<HostEntry> {
    val revision = adapterRevision(adapter)
    return remember(adapter, revision, open, more) {
        List(adapter.count) {
            val item = adapter.getItem(it) as PcView.ComputerObject
            HostEntry(ComputerDetails(item.details), open, more)
        }
    }
}

internal class GameEntry(val app: AppView.AppObject, private val onOpen: (AppView.AppObject, Bitmap?) -> Unit) {
    val id = app.app.appId
    val title = app.app.appName
    val status = when {
        app.isRunning -> R.string.miuix_running
        app.isHidden -> R.string.miuix_hidden
        else -> null
    }

    fun open(cover: Bitmap?) = onOpen(app, cover)
}

@Composable
internal fun rememberGames(adapter: AppGridAdapter, onOpen: (AppView.AppObject, Bitmap?) -> Unit): List<GameEntry> {
    val revision = adapterRevision(adapter)
    return remember(adapter, revision, onOpen) {
        List(adapter.count) { GameEntry(adapter.getItem(it) as AppView.AppObject, onOpen) }
    }
}

@Composable
private fun adapterRevision(adapter: BaseAdapter): Int {
    var revision by remember(adapter) { mutableIntStateOf(0) }
    DisposableEffect(adapter) {
        val observer = object : DataSetObserver() {
            override fun onChanged() { revision++ }
            override fun onInvalidated() { revision++ }
        }
        adapter.registerDataSetObserver(observer)
        revision++
        onDispose { adapter.unregisterDataSetObserver(observer) }
    }
    return revision
}
