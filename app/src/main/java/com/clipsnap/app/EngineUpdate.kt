package com.clipsnap.app

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps yt-dlp fresh without downloading it on every launch:
 * at most once a day normally, and at most once an hour when a download failed
 * in a way that usually means the site changed (see [Errors.looksOutdated]).
 */
object EngineUpdate {
    private const val KEY = "ytdlp_checked_at"
    private const val KEY_AUTO = "ytdlp_auto_update"
    private const val DAY = 24 * 60 * 60 * 1000L
    private const val HOUR = 60 * 60 * 1000L
    private val lock = Mutex()

    /**
     * Opt-in, off by default: auto-update fetches an executable yt-dlp binary, so it must only
     * happen after the user turns it on (required by F-Droid, IzzyOnDroid and most stores).
     */
    fun isAutoEnabled(ctx: Context): Boolean =
        ctx.getSharedPreferences("clipsnap", Context.MODE_PRIVATE).getBoolean(KEY_AUTO, false)

    fun setAutoEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences("clipsnap", Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO, on).apply()
    }

    /** Returns true when a newer yt-dlp was installed. Never throws. */
    suspend fun maybeUpdate(ctx: Context, afterFailure: Boolean = false): Boolean = lock.withLock {
        val prefs = ctx.getSharedPreferences("clipsnap", Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_AUTO, false)) return@withLock false
        val since = System.currentTimeMillis() - prefs.getLong(KEY, 0)
        if (since in 0 until (if (afterFailure) HOUR else DAY)) return false
        try {
            val status = YoutubeDL.getInstance().updateYoutubeDL(ctx.applicationContext, YoutubeDL.UpdateChannel._STABLE)
            prefs.edit().putLong(KEY, System.currentTimeMillis()).apply()
            Log.i("ClipSnap", "yt-dlp update: $status (${YoutubeDL.getInstance().version(ctx)})")
            status == YoutubeDL.UpdateStatus.DONE
        } catch (e: Exception) {
            Log.w("ClipSnap", "yt-dlp update failed", e) // offline etc.: try again next launch
            false
        }
    }
}
