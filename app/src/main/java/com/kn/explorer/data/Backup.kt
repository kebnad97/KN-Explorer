package com.kn.explorer.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Settings backup as one JSON file. Only an allow-list of stores is saved: the Vault,
 * its PIN and every server / transfer store are never included.
 */
object Backup {
    private const val VERSION = 1

    /** SharedPreferences files that are saved. */
    private val PREFS = listOf("home", "theme", "tags", "organize", "saved_searches", "bin", "viewer", "widgets", "tabs")

    suspend fun export(context: Context, out: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = JSONObject()
            PREFS.forEach { name ->
                val sp = context.getSharedPreferences(name, 0)
                val o = JSONObject()
                sp.all.forEach { (k, v) -> encode(v)?.let { o.put(k, it) } }
                prefs.put(name, o)
            }
            val stores = JSONObject()
            stores.put("browser_prefs", encodeStore(context.browserDataStore.data.first()))
            stores.put("user_store", encodeStore(context.userDataStore.data.first()))
            val root = JSONObject()
                .put("app", "KN Explorer")
                .put("version", VERSION)
                .put("created", System.currentTimeMillis())
                .put("prefs", prefs)
                .put("stores", stores)
            context.contentResolver.openOutputStream(out, "wt")!!.use { it.write(root.toString(2).toByteArray()) }
            true
        }.getOrDefault(false)
    }

    /** Returns false when the file is not a KN Explorer backup. */
    suspend fun import(context: Context, input: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(input)!!.use { String(it.readBytes()) }
            val root = JSONObject(text)
            if (root.optString("app") != "KN Explorer") return@runCatching false
            val prefs = root.optJSONObject("prefs") ?: JSONObject()
            PREFS.forEach { name ->
                val o = prefs.optJSONObject(name) ?: return@forEach
                val e = context.getSharedPreferences(name, 0).edit().clear()
                o.keys().forEach { k -> decodeInto(e, k, o.getJSONObject(k)) }
                e.commit()
            }
            val stores = root.optJSONObject("stores")
            stores?.optJSONObject("browser_prefs")?.let { o ->
                context.browserDataStore.edit { p -> p.clear(); decodeStore(p, o) }
            }
            stores?.optJSONObject("user_store")?.let { o ->
                context.userDataStore.edit { p -> p.clear(); decodeStore(p, o) }
            }
            true
        }.getOrDefault(false)
    }

    private fun encode(v: Any?): JSONObject? = when (v) {
        is String -> JSONObject().put("t", "s").put("v", v)
        is Int -> JSONObject().put("t", "i").put("v", v)
        is Boolean -> JSONObject().put("t", "b").put("v", v)
        is Long -> JSONObject().put("t", "l").put("v", v)
        is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
        is Double -> JSONObject().put("t", "d").put("v", v)
        is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
        else -> null
    }

    private fun decodeInto(e: android.content.SharedPreferences.Editor, k: String, o: JSONObject) {
        when (o.optString("t")) {
            "s" -> e.putString(k, o.getString("v"))
            "i" -> e.putInt(k, o.getInt("v"))
            "b" -> e.putBoolean(k, o.getBoolean("v"))
            "l" -> e.putLong(k, o.getLong("v"))
            "f" -> e.putFloat(k, o.getDouble("v").toFloat())
            "set" -> {
                val a = o.getJSONArray("v")
                e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
            }
        }
    }

    private fun encodeStore(p: Preferences): JSONObject {
        val o = JSONObject()
        p.asMap().forEach { (k, v) -> encode(v)?.let { o.put(k.name, it) } }
        return o
    }

    private fun decodeStore(p: androidx.datastore.preferences.core.MutablePreferences, o: JSONObject) {
        o.keys().forEach { k ->
            val e = o.getJSONObject(k)
            when (e.optString("t")) {
                "s" -> p[stringPreferencesKey(k)] = e.getString("v")
                "i" -> p[intPreferencesKey(k)] = e.getInt("v")
                "b" -> p[booleanPreferencesKey(k)] = e.getBoolean("v")
                "l" -> p[longPreferencesKey(k)] = e.getLong("v")
                "f" -> p[floatPreferencesKey(k)] = e.getDouble("v").toFloat()
                "d" -> p[doublePreferencesKey(k)] = e.getDouble("v")
                "set" -> {
                    val a = e.getJSONArray("v")
                    p[stringSetPreferencesKey(k)] = (0 until a.length()).map { a.getString(it) }.toSet()
                }
            }
        }
    }
}
