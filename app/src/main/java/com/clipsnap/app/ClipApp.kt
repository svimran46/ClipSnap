package com.clipsnap.app

import android.app.Application
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ClipApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            try {
                YoutubeDL.getInstance().init(this@ClipApp)
                FFmpeg.getInstance().init(this@ClipApp)
                Engine.ready.value = true
                // YouTube changes often; keep yt-dlp fresh on every launch
                YoutubeDL.getInstance().updateYoutubeDL(this@ClipApp, YoutubeDL.UpdateChannel._STABLE)
            } catch (e: Exception) {
                Log.e("ClipSnap", "engine init/update failed", e)
                Engine.ready.value = true // init may have succeeded even if update failed
            }
        }
    }
}
