package com.kn.explorer.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.kn.explorer.data.smb.Keyring
import com.kn.explorer.data.smb.SmbServer
import com.kn.explorer.data.smb.SmbStore
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.FormBody
import okhttp3.Request
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * OAuth sign-in for Dropbox, OneDrive and Google Drive. You create a free "app" at each provider and paste its
 * client id (see the in-app guide). Tokens are stored encrypted with the Android Keystore.
 */
object CloudAuth {
    const val REDIRECT = "knexplorer://oauth"
    private const val PREFS = "cloud_tokens"

    private val _version = MutableStateFlow(0)
    /** Bumps whenever someone signs in or out, so screens can refresh. */
    val version: StateFlow<Int> = _version
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    private class Pending(val serverId: String, val verifier: String, val server: SmbServer)
    private val pending = HashMap<String, Pending>() // by OAuth state

    private fun prefs() = AppContext.app.getSharedPreferences(PREFS, 0)

    fun isSignedIn(id: String) = prefs().contains(id)

    fun signOut(context: Context, id: String) {
        context.getSharedPreferences(PREFS, 0).edit().remove(id).apply()
        _version.value++
    }

    private data class Tokens(val access: String, val refresh: String, val expiresAt: Long)

    private fun load(id: String): Tokens? = prefs().getString(id, null)?.let { enc ->
        Keyring.decrypt(enc)?.let { runCatching { JSONObject(it) }.getOrNull() }?.let {
            Tokens(it.optString("a"), it.optString("r"), it.optLong("e"))
        }
    }

    private fun store(id: String, t: Tokens) {
        val j = JSONObject().put("a", t.access).put("r", t.refresh).put("e", t.expiresAt).toString()
        prefs().edit().putString(id, Keyring.encrypt(j)).apply()
        _version.value++
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)

    private fun tokenUrl(type: String) = when (type) {
        "dropbox" -> "https://api.dropboxapi.com/oauth2/token"
        "onedrive" -> "https://login.microsoftonline.com/common/oauth2/v2.0/token"
        else -> "https://oauth2.googleapis.com/token"
    }

    private fun secretOf(s: SmbServer) = if (s.type == "gdrive") SmbStore.password(s) else ""

    /** Opens the provider's login page in the browser. Dropbox/OneDrive come back through knexplorer://oauth, Google through a one-shot local page. */
    fun begin(context: Context, s: SmbServer) {
        val verifier = b64(ByteArray(48).also { SecureRandom().nextBytes(it) })
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = b64(ByteArray(12).also { SecureRandom().nextBytes(it) })
        pending[state] = Pending(s.id, verifier, s)
        _message.value = null
        val clientId = s.user.trim()
        val redirect = if (s.type == "gdrive") startLoopback(state) else REDIRECT
        val base = when (s.type) {
            "dropbox" -> "https://www.dropbox.com/oauth2/authorize"
            "onedrive" -> "https://login.microsoftonline.com/common/oauth2/v2.0/authorize"
            else -> "https://accounts.google.com/o/oauth2/v2/auth"
        }
        val b = Uri.parse(base).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", redirect)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
        when (s.type) {
            "dropbox" -> b.appendQueryParameter("token_access_type", "offline")
            "onedrive" -> b.appendQueryParameter("scope", "Files.ReadWrite.All offline_access")
            else -> b.appendQueryParameter("scope", "https://www.googleapis.com/auth/drive")
                .appendQueryParameter("access_type", "offline").appendQueryParameter("prompt", "consent")
        }
        context.startActivity(Intent(Intent.ACTION_VIEW, b.build()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Called from MainActivity with knexplorer://oauth?code=…&state=… */
    fun handleRedirect(uri: Uri?) {
        if (uri == null || uri.scheme != "knexplorer" || uri.host != "oauth") return
        val state = uri.getQueryParameter("state") ?: return
        val code = uri.getQueryParameter("code")
        if (code == null) { _message.value = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error"); return }
        exchange(state, code, REDIRECT)
    }

    private fun exchange(state: String, code: String, redirect: String) {
        val p = pending.remove(state) ?: return
        Thread {
            try {
                val form = FormBody.Builder().add("grant_type", "authorization_code").add("code", code)
                    .add("client_id", p.server.user.trim()).add("redirect_uri", redirect).add("code_verifier", p.verifier)
                secretOf(p.server).takeIf { it.isNotEmpty() }?.let { form.add("client_secret", it) }
                val j = Http.json(Request.Builder().url(tokenUrl(p.server.type)).post(form.build()).build())
                store(p.serverId, Tokens(j.getString("access_token"), j.optString("refresh_token"), System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000 - 60_000))
                Remote.forget(p.serverId)
                _message.value = "OK"
            } catch (t: Throwable) {
                _message.value = t.message ?: t.javaClass.simpleName
            }
        }.start()
    }

    /** Google only accepts a loopback address for installed apps: a tiny local server catches the redirect once. */
    private fun startLoopback(state: String): String {
        val srv = object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response {
                val code = session.parameters["code"]?.firstOrNull()
                val st = session.parameters["state"]?.firstOrNull() ?: state
                if (code != null) exchange(st, code, "http://127.0.0.1:$listeningPort")
                else _message.value = session.parameters["error"]?.firstOrNull()
                Thread { Thread.sleep(1500); stop() }.start()
                return newFixedLengthResponse("<html><body style='font-family:sans-serif;background:#111;color:#eee;text-align:center;padding-top:20vh'><h2>KN Explorer</h2><p>You can close this page and go back to the app.</p></body></html>")
            }
        }
        srv.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
        // Stop waiting after 10 minutes
        Thread { Thread.sleep(600_000); runCatching { srv.stop() } }.apply { isDaemon = true }.start()
        return "http://127.0.0.1:${srv.listeningPort}"
    }

    /** A valid access token (refreshed when it is about to expire). Blocking. */
    @Synchronized
    fun token(s: SmbServer): String {
        val t = load(s.id) ?: throw java.io.IOException("Not signed in: open the server and tap Sign in")
        if (System.currentTimeMillis() < t.expiresAt) return t.access
        if (t.refresh.isEmpty()) throw java.io.IOException("Session expired: sign in again")
        val form = FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", t.refresh).add("client_id", s.user.trim())
        secretOf(s).takeIf { it.isNotEmpty() }?.let { form.add("client_secret", it) }
        if (s.type == "onedrive") form.add("scope", "Files.ReadWrite.All offline_access")
        val j = Http.json(Request.Builder().url(tokenUrl(s.type)).post(form.build()).build())
        val nt = Tokens(j.getString("access_token"), j.optString("refresh_token").ifEmpty { t.refresh }, System.currentTimeMillis() + j.optLong("expires_in", 3600) * 1000 - 60_000)
        store(s.id, nt)
        return nt.access
    }
}
