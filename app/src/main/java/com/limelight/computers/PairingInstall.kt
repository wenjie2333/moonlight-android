package com.limelight.computers

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.system.Os
import android.system.OsConstants
import com.limelight.nvstream.http.ComputerDetails
import java.io.File
import java.util.UUID

/** The database transaction is the commit point. Only its identifier goes in SQLite.
 * Staging and final files share a directory so each rename is atomic and replayable. */
internal object PairingInstall {
    val names = listOf("uniqueid", "client.crt", "client.key")
    private const val MARKER = "pairing-restore.pending"
    private const val TABLE = "PairingInstall"

    private fun File.writeSynced(data: ByteArray) = outputStream().use {
        it.write(data)
        it.fd.sync()
    }

    private fun syncDirectory(root: File) {
        val fd = Os.open(root.path, OsConstants.O_RDONLY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }

    @JvmStatic
    fun recordCommit(db: SQLiteDatabase, id: String) {
        check(db.inTransaction())
        db.execSQL("CREATE TABLE IF NOT EXISTS $TABLE (slot INTEGER PRIMARY KEY, token TEXT NOT NULL)")
        db.execSQL("INSERT OR REPLACE INTO $TABLE VALUES (1, ?)", arrayOf(id))
    }

    @Synchronized
    fun ensureReady(context: Context) {
        if (!File(context.filesDir, MARKER).exists()) return
        context.openOrCreateDatabase(ComputerDatabaseManager.COMPUTER_DB_NAME, 0, null).use {
            recover(context, it)
        }
    }

    @Synchronized
    fun recover(context: Context, db: SQLiteDatabase) {
        val root = context.filesDir
        val marker = File(root, MARKER)
        if (!marker.exists()) return
        val id = marker.readText()
        val exists = db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(TABLE))
            .use { it.moveToFirst() }
        val committed = exists && db.rawQuery("SELECT 1 FROM $TABLE WHERE slot=1 AND token=?", arrayOf(id))
            .use { it.moveToFirst() }
        finish(root, committed)
    }

    private fun finish(root: File, committed: Boolean) {
        for (name in names) {
            val next = File(root, "$name.incoming")
            if (next.exists()) {
                if (committed) Os.rename(next.path, File(root, name).path)
                else check(next.delete())
            }
            // A missing staged file after commit has already been renamed.
            if (committed) check(File(root, name).isFile)
        }
        syncDirectory(root)
        check(File(root, MARKER).delete())
        syncDirectory(root)
    }

    @Synchronized
    fun install(context: Context, db: ComputerDatabaseManager, hosts: List<ComputerDetails>, identity: List<ByteArray>) {
        ensureReady(context)
        val root = context.filesDir
        val id = UUID.randomUUID().toString()
        try {
            File(root, MARKER).writeSynced(id.toByteArray())
            syncDirectory(root)
            names.forEachIndexed { i, name -> File(root, "$name.incoming").writeSynced(identity[i]) }
            syncDirectory(root)
            db.replacePairing(hosts, id)
            finish(root, true)
        } catch (error: Exception) {
            // Never restore old files over a committed host list.
            runCatching { ensureReady(context) }.onFailure(error::addSuppressed)
            throw error
        }
    }
}
