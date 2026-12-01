package com.clipsnap.app

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class NewVersion(val version: String, val pageUrl: String)

/**
 * Checks GitHub Releases for a newer ClipSnap, at most once a day. Only the public
 * "latest release" endpoint is called; no data about the user or the phone is sent.
 */
object AppUpdate {
    val available = MutableStateFlow<NewVersion?>(null)
    private const val KEY_AT = "app_update_checked_at"
    private const val KEY_VER = "app_update_latest"
    private const val KEY_URL = "app_update_url"
    private const val DAY = 24 * 60 * 60 * 1000L

    suspend fun check(ctx: Context) = withContext(Dispatchers.IO) {
        val prefs = ctx.getSharedPreferences("clipsnap", Context.MODE_PRIVATE)
        // Show what the last check found straight away (it may be up to a day old)
        publish(prefs.getString(KEY_VER, null), prefs.getString(KEY_URL, null))
        if (System.currentTimeMillis() - prefs.getLong(KEY_AT, 0) in 0 until DAY) return@withContext
        try {
            val conn = URL("https://api.github.com/repos/${CrashLog.REPO}/releases/latest")
                .openConnection() as HttpURLConnection
            conn.connectTimeout = 10_000; conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            val json = conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            conn.disconnect()
            val ver = json.getString("tag_name").removePrefix("v")
            val url = json.getString("html_url")
            prefs.edit().putLong(KEY_AT, System.currentTimeMillis())
                .putString(KEY_VER, ver).putString(KEY_URL, url).apply()
            publish(ver, url)
        } catch (e: Exception) {
            Log.w("ClipSnap", "update check failed: ${e.message}") // offline: try next launch
        }
    }

    private fun publish(ver: String?, url: String?) {
        available.value = if (ver != null && url != null && isNewer(ver, BuildConfig.VERSION_NAME)) NewVersion(ver, url) else null
    }

    /** "0.10.0" > "0.9.2": compares number by number; anything non-numeric counts as 0. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
