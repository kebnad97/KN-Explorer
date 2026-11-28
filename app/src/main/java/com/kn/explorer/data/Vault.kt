package com.kn.explorer.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.kn.explorer.data.remote.AppContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class VaultEntry(val id: String, val name: String, val origDir: String, val size: Long, val added: Long)

/** Private files: AES-GCM encrypted with a key that never leaves the Android Keystore, behind a PIN. */
object Vault {
    private const val ALIAS = "kn_vault_key"
    private val dir get() = File(AppContext.app.filesDir, "vault").also { it.mkdirs() }
    private val index get() = File(dir, "index.json")
    private val cache get() = File(AppContext.app.cacheDir, "vault").also { it.mkdirs() }
    private fun p() = AppContext.app.getSharedPreferences("vault", 0)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build(),
        )
        return g.generateKey()
    }

    private fun hash(pin: String, salt: String) =
        MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString("") { "%02x".format(it) }

    fun hasPin() = p().contains("pin")
    fun setPin(pin: String) {
        val salt = UUID.randomUUID().toString()
        p().edit().putString("salt", salt).putString("pin", hash(pin, salt)).apply()
    }
    fun checkPin(pin: String) = hasPin() && p().getString("pin", "") == hash(pin, p().getString("salt", "") ?: "")

    @Synchronized
    fun list(): List<VaultEntry> {
        if (!index.exists()) return emptyList()
        return runCatching {
            val a = JSONArray(index.readText())
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                VaultEntry(o.getString("id"), o.getString("name"), o.getString("dir"), o.getLong("size"), o.getLong("added"))
            }
        }.getOrDefault(emptyList())
    }

    private fun save(l: List<VaultEntry>) {
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("dir", it.origDir).put("size", it.size).put("added", it.added)) }
        index.writeText(a.toString())
    }

    /** Encrypts and removes the originals. Folders are skipped. Returns how many files were locked. */
    @Synchronized
    fun add(files: List<File>): Int {
        var ok = 0
        val all = list().toMutableList()
        for (f in files.filter { it.isFile }) {
            runCatching {
                val id = UUID.randomUUID().toString()
                val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
                File(dir, id).outputStream().use { out ->
                    out.write(c.iv)
                    CipherOutputStream(out, c).use { o -> f.inputStream().use { it.copyTo(o) } }
                }
                all += VaultEntry(id, f.name, f.parent ?: "", f.length(), System.currentTimeMillis())
                save(all)
                f.delete()
                ok++
            }
        }
        return ok
    }

    private fun decryptTo(e: VaultEntry, target: File) {
        File(dir, e.id).inputStream().use { inp ->
            val iv = ByteArray(12); inp.read(iv)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
            target.outputStream().use { out -> CipherInputStream(inp, c).use { it.copyTo(out) } }
        }
    }

    /** Decrypts to a temporary file for viewing. */
    fun open(e: VaultEntry): File = File(cache, e.name).also { decryptTo(e, it) }

    /** Decrypts back to the original folder and removes it from the vault. */
    @Synchronized
    fun restore(e: VaultEntry): File {
        val d = File(e.origDir).takeIf { it.isDirectory } ?: android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
        val t = FileOps.uniqueTarget(d, e.name, false)
        decryptTo(e, t)
        remove(e)
        return t
    }

    @Synchronized
    fun remove(e: VaultEntry) {
        File(dir, e.id).delete()
        save(list().filter { it.id != e.id })
    }

    fun clearCache() { cache.listFiles()?.forEach { it.delete() } }
}
