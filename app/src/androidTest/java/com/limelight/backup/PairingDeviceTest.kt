package com.limelight.backup

import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import com.limelight.binding.crypto.AndroidCryptoProvider
import com.limelight.computers.ComputerDatabaseManager
import com.limelight.nvstream.http.ComputerDetails
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class PairingDeviceTest {
    private class TestFiles(private val root: File) : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        init { check(root.mkdirs()) }
        override fun getFilesDir() = root
        override fun getFileStreamPath(name: String) = File(root, name)
        override fun openFileInput(name: String) = getFileStreamPath(name).inputStream()
        override fun getDatabasePath(name: String) = File(root, name)
        override fun deleteDatabase(name: String) = SQLiteDatabase.deleteDatabase(getDatabasePath(name))
        override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?) =
            SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)
    }

    @Test fun encryptedPairingRestoresIdentityAndHostsTogether() {
        val root = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, UUID.randomUUID().toString())
        val source = TestFiles(File(root, "source"))
        val target = TestFiles(File(root, "target"))
        val sourceDb = ComputerDatabaseManager(source)
        val targetDb = ComputerDatabaseManager(target)
        try {
            val cert = requireNotNull(AndroidCryptoProvider(source).clientCertificate)
            source.getFileStreamPath("uniqueid").writeText("1234567890abcdef")
            val host = ComputerDetails().apply {
                uuid = UUID.randomUUID().toString()
                name = "测试桌面"
                manualAddress = ComputerDetails.AddressTuple("192.0.2.1", 47989)
                serverCert = cert
            }
            assertTrue(sourceDb.updateComputer(host))
            val password = "test-only-password".toCharArray()
            val encrypted = PairingBackup.snapshot(source).encrypt(password)
            val backup = PairingBackup.decrypt(encrypted, password)
            host.uuid = "previous"
            assertTrue(targetDb.updateComputer(host))
            try {
                targetDb.replaceComputers(backup.hosts) { error("simulated failure") }
                fail()
            } catch (_: IllegalStateException) {
                assertEquals("previous", targetDb.allComputers.single().uuid)
            }
            backup.restore(target, targetDb)
            val restored = targetDb.allComputers.single()
            assertEquals(backup.hosts.single().uuid, restored.uuid)
            assertEquals(host.manualAddress, restored.manualAddress)
            assertEquals(cert, restored.serverCert)
            assertEquals(cert, AndroidCryptoProvider(target).clientCertificate)
            assertEquals("1234567890abcdef", target.getFileStreamPath("uniqueid").readText())
            assertEquals(1, PairingBackup.snapshot(target).hosts.size)
        } finally {
            targetDb.close()
            sourceDb.close()
            root.deleteRecursively()
        }
    }
}
