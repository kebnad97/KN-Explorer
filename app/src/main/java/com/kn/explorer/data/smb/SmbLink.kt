package com.kn.explorer.data.smb

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow

/** A server received through a QR code / link: knexplorer://smb?host=..&user=..&pass=..&name=..&domain=.. */
data class SmbLinkData(val host: String, val user: String, val pass: String, val name: String, val domain: String)

object SmbLink {
    val pending = MutableStateFlow<SmbLinkData?>(null)

    fun handle(uri: Uri?) {
        if (uri == null || uri.scheme != "knexplorer" || uri.host != "smb") return
        val host = uri.getQueryParameter("host")?.trim().orEmpty()
        if (host.isEmpty()) return
        pending.value = SmbLinkData(
            host = host,
            user = uri.getQueryParameter("user").orEmpty(),
            pass = uri.getQueryParameter("pass").orEmpty(),
            name = uri.getQueryParameter("name").orEmpty(),
            domain = uri.getQueryParameter("domain").orEmpty(),
        )
    }

    fun consume() { pending.value = null }
}
