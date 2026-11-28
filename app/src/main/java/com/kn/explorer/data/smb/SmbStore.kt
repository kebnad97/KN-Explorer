package com.kn.explorer.data.smb

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A saved Windows PC / NAS. The password is stored encrypted (see [Keyring]). */
data class SmbServer(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val host: String,
    val port: Int = 445,
    val user: String = "",
    val domain: String = "",
    val guest: Boolean = false,
    val encPassword: String? = null,
    /** "smb" | "webdav" | "dropbox" | "onedrive" | "gdrive". Cloud drives keep their client id in [user] (and Google's secret as the password). */
    val type: String = "smb",
    /** WebDAV base address, e.g. https://cloud.example.com/remote.php/dav/files/me */
    val url: String = "",
    /** PC network card address for Wake-on-LAN, e.g. AA:BB:CC:DD:EE:FF */
    val mac: String = "",
) {
    val title: String get() = label.ifBlank { host.ifBlank { type } }
    val isCloud: Boolean get() = type == "dropbox" || type == "onedrive" || type == "gdrive"
}

/** A network folder pinned to Home. [path] is inside the share, "" = share root. */
data class SmbBookmark(val serverId: String, val share: String, val path: String, val label: String)

/** One file or folder on a share. [path] uses "/" and is relative to the share root. */
data class SmbEntry(val name: String, val path: String, val isDirectory: Boolean, val size: Long, val mtime: Long)

/** Encrypts passwords with a key that lives in the phone's hardware keystore and never leaves it. */
object Keyring {
    private const val ALIAS = "kn_smb_keyring"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray()), Base64.NO_WRAP)
    }

    fun decrypt(enc: String): String? = runCatching {
        val all = Base64.decode(enc, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all.copyOfRange(0, 12)))
        String(c.doFinal(all.copyOfRange(12, all.size)))
    }.getOrNull()
}

/** Saved servers and pinned network folders. */
object SmbStore {
    private const val PREFS = "smb"
    private val _servers = MutableStateFlow<List<SmbServer>>(emptyList())
    val servers: StateFlow<List<SmbServer>> = _servers
    private val _bookmarks = MutableStateFlow<List<SmbBookmark>>(emptyList())
    val bookmarks: StateFlow<List<SmbBookmark>> = _bookmarks
    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        val p = context.getSharedPreferences(PREFS, 0)
        _servers.value = runCatching {
            val a = JSONArray(p.getString("servers", "[]"))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                SmbServer(
                    id = o.getString("id"), label = o.optString("label"), host = o.getString("host"),
                    port = o.optInt("port", 445), user = o.optString("user"), domain = o.optString("domain"),
                    guest = o.optBoolean("guest"), encPassword = o.optString("pw").ifEmpty { null },
                    type = o.optString("type", "smb").ifEmpty { "smb" }, url = o.optString("url"), mac = o.optString("mac"),
                )
            }
        }.getOrDefault(emptyList())
        _bookmarks.value = runCatching {
            val a = JSONArray(p.getString("bookmarks", "[]"))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                SmbBookmark(o.getString("server"), o.getString("share"), o.optString("path"), o.optString("label"))
            }
        }.getOrDefault(emptyList())
        loaded = true
    }

    private fun save(context: Context) {
        val servers = JSONArray()
        _servers.value.forEach {
            servers.put(
                JSONObject().put("id", it.id).put("label", it.label).put("host", it.host).put("port", it.port)
                    .put("user", it.user).put("domain", it.domain).put("guest", it.guest).put("pw", it.encPassword ?: "")
                    .put("type", it.type).put("url", it.url).put("mac", it.mac)
            )
        }
        val bookmarks = JSONArray()
        _bookmarks.value.forEach {
            bookmarks.put(JSONObject().put("server", it.serverId).put("share", it.share).put("path", it.path).put("label", it.label))
        }
        context.getSharedPreferences(PREFS, 0).edit()
            .putString("servers", servers.toString()).putString("bookmarks", bookmarks.toString()).apply()
    }

    fun server(id: String): SmbServer? = _servers.value.firstOrNull { it.id == id }

    fun password(s: SmbServer): String = s.encPassword?.let { Keyring.decrypt(it) } ?: ""

    /** Adds or replaces. A null [password] keeps the stored one. */
    fun upsert(context: Context, s: SmbServer, password: String?) {
        load(context)
        val enc = when {
            password == null -> s.encPassword ?: server(s.id)?.encPassword
            password.isEmpty() -> null
            else -> Keyring.encrypt(password)
        }
        val saved = s.copy(encPassword = enc)
        _servers.value = _servers.value.filter { it.id != s.id } + saved
        save(context)
        Smb.forget(s.id)
        com.kn.explorer.data.remote.Remote.forget(s.id)
    }

    fun remove(context: Context, id: String) {
        _servers.value = _servers.value.filter { it.id != id }
        _bookmarks.value = _bookmarks.value.filter { it.serverId != id }
        save(context)
        Smb.forget(id)
        com.kn.explorer.data.remote.Remote.forget(id)
        com.kn.explorer.data.remote.CloudAuth.signOut(context, id)
    }

    fun toggleBookmark(context: Context, b: SmbBookmark) {
        load(context)
        val exists = _bookmarks.value.any { it.serverId == b.serverId && it.share == b.share && it.path == b.path }
        _bookmarks.value = if (exists) {
            _bookmarks.value.filterNot { it.serverId == b.serverId && it.share == b.share && it.path == b.path }
        } else _bookmarks.value + b
        save(context)
    }

    fun isBookmarked(serverId: String, share: String, path: String) =
        _bookmarks.value.any { it.serverId == serverId && it.share == share && it.path == path }
}
