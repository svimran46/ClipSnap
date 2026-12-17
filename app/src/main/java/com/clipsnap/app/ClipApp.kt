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
        CrashLog.install(this)
        scope.launch {
            try {
                YoutubeDL.getInstance().init(this@ClipApp)
                FFmpeg.getInstance().init(this@ClipApp)
            } catch (e: Exception) {
                Log.e("ClipSnap", "engine init failed", e)
            }
            Engine.ready.value = true
            // YouTube changes often; refresh yt-dlp at most once a day, only if the user opted in
            if (EngineUpdate.isAutoEnabled(this@ClipApp)) EngineUpdate.maybeUpdate(this@ClipApp)
        }
        scope.launch { AppUpdate.check(this@ClipApp) }
    }
}
