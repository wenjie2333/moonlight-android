package com.limelight.backup

import android.content.Context
import com.limelight.computers.ComputerDatabaseManager
import com.limelight.nvstream.http.ComputerDetails
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal object PairingArchive {
    private val header = "Moonlight-Miuix-Pairing-1\n".toByteArray()
    private val random = SecureRandom()

    private fun cipher(mode: Int, password: CharArray, salt: ByteArray, iv: ByteArray): Cipher {
        val spec = PBEKeySpec(password, salt, 600000, 256)
        val key = try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded }
        finally { spec.clearPassword() }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            key.fill(0)
            updateAAD(header)
        }
    }

    fun seal(data: ByteArray, password: CharArray): ByteArray {
        require(password.size >= 8)
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        return header + salt + iv + cipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(data)
    }

    fun open(bytes: ByteArray, password: CharArray): ByteArray {
        val n = header.size
        require(bytes.size > n + 44 && bytes.copyOf(n).contentEquals(header))
        return cipher(Cipher.DECRYPT_MODE, password, bytes.copyOfRange(n, n + 16), bytes.copyOfRange(n + 16, n + 28))
            .doFinal(bytes, n + 28, bytes.size - n - 28)
    }
}

internal class PairingBackup private constructor(val hosts: List<ComputerDetails>, private val identity: List<ByteArray>) {
    init {
        require(hosts.size in 1..1024 && hosts.map { it.uuid }.distinct().size == hosts.size)
        require(identity[0].decodeToString().matches(Regex("[0-9a-fA-F]{16}")))
        val cert = certificate(identity[1])
        val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(identity[2]))
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(key)
        signer.update(identity[0])
        val signature = signer.sign()
        signer.initVerify(cert)
        signer.update(identity[0])
        require(signer.verify(signature))
    }

    fun encrypt(password: CharArray): ByteArray {
        val json = JSONObject().put("identity", JSONArray(identity.map { Base64.getEncoder().encodeToString(it) }))
        val list = JSONArray()
        hosts.forEach { host ->
            list.put(JSONObject().apply {
                put("uuid", host.uuid)
                put("name", host.name)
                put("mac", host.macAddress)
                put("local", ComputerDatabaseManager.tupleToJson(host.localAddress))
                put("remote", ComputerDatabaseManager.tupleToJson(host.remoteAddress))
                put("manual", ComputerDatabaseManager.tupleToJson(host.manualAddress))
                put("ipv6", ComputerDatabaseManager.tupleToJson(host.ipv6Address))
                host.serverCert?.let { put("certificate", Base64.getEncoder().encodeToString(it.encoded)) }
            })
        }
        val data = json.put("hosts", list).toString().toByteArray()
        return try { PairingArchive.seal(data, password) } finally { data.fill(0) }
    }

    fun restore(context: Context, database: ComputerDatabaseManager) {
        val files = names.map { context.getFileStreamPath(it) }
        val previous = files.map { if (it.exists()) it.readBytes() else null }
        try {
            database.replaceComputers(hosts) {
                files.forEachIndexed { i, file -> file.writeBytes(identity[i]) }
            }
        } catch (error: Exception) {
            files.forEachIndexed { i, file ->
                runCatching { previous[i]?.let(file::writeBytes) ?: file.delete() }.onFailure(error::addSuppressed)
            }
            throw error
        }
    }

    class NoHosts : Exception()

    companion object {
        private val names = listOf("uniqueid", "client.crt", "client.key")
        private fun certificate(bytes: ByteArray) = CertificateFactory.getInstance("X.509")
            .generateCertificate(bytes.inputStream()) as X509Certificate

        fun snapshot(context: Context): PairingBackup {
            val database = ComputerDatabaseManager(context)
            val hosts = try { database.allComputers } finally { database.close() }
            if (hosts.isEmpty()) throw NoHosts()
            return PairingBackup(hosts, names.map { context.openFileInput(it).use { stream -> stream.readBytes() } })
        }

        fun decrypt(bytes: ByteArray, password: CharArray): PairingBackup {
            val data = PairingArchive.open(bytes, password)
            val json = try { JSONObject(data.decodeToString(throwOnInvalidSequence = true)) } finally { data.fill(0) }
            val list = json.getJSONArray("hosts")
            require(list.length() in 1..1024)
            val hosts = List(list.length()) { index ->
                val entry = list.getJSONObject(index)
                ComputerDetails().apply {
                    uuid = entry.getString("uuid").also { require(it.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) }
                    name = entry.getString("name").also { require(it.isNotBlank() && it.length <= 512) }
                    if (entry.has("mac")) macAddress = entry.getString("mac")
                    localAddress = ComputerDatabaseManager.tupleFromJson(entry, "local")
                    remoteAddress = ComputerDatabaseManager.tupleFromJson(entry, "remote")
                    manualAddress = ComputerDatabaseManager.tupleFromJson(entry, "manual")
                    ipv6Address = ComputerDatabaseManager.tupleFromJson(entry, "ipv6")
                    val addresses = listOfNotNull(localAddress, remoteAddress, manualAddress, ipv6Address)
                    require(addresses.isNotEmpty() && addresses.all { it.address.isNotBlank() && it.port in 1..65535 })
                    if (entry.has("certificate")) serverCert = certificate(Base64.getDecoder().decode(entry.getString("certificate")))
                }
            }
            val identity = json.getJSONArray("identity")
            return PairingBackup(hosts, List(3) { Base64.getDecoder().decode(identity.getString(it)) })
        }
    }
}
