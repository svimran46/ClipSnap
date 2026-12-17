package com.clipsnap.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger

/** Runs clip jobs one after another in the background, with a progress notification. */
class DownloadService : Service() {

    companion object {
        private const val TAG = "ClipSnap"
        private const val CH_PROGRESS = "clip_progress"
        private const val CH_DONE = "clip_done"
        private const val FG_ID = 1
        private const val ACTION_CANCEL = "com.clipsnap.app.CANCEL_DOWNLOADS"
        private val doneIds = AtomicInteger(100)

        /** end < 0 → whole video. height: 0 = best, else max height (see [Quality]). audio → MP3. */
        fun enqueue(ctx: Context, url: String, start: Int, end: Int, height: Int, audio: Boolean = false) {
            val i = Intent(ctx, DownloadService::class.java)
                .putExtra("url", url).putExtra("start", start).putExtra("end", end).putExtra("height", height)
                .putExtra("audio", audio)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        /** Notification.Builder(ctx, channel) only exists on Android 8+. */
        fun builder(ctx: Context, channel: String): Notification.Builder =
            (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel)
            else @Suppress("DEPRECATION") Notification.Builder(ctx))
                .setColor(ctx.getColor(R.color.brand_light)) // green accent on icon and action buttons
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queueLock = Mutex()
    private val pending = AtomicInteger(0)
    private val nm by lazy { getSystemService(NotificationManager::class.java) }

    /** True only while a job is running; late progress callbacks must not re-post the notification. */
    @Volatile private var jobActive = false
    @Volatile private var stage = "Starting…"
    /** Bumped by Cancel: every job enqueued before it (running or still queued) is dropped. */
    @Volatile private var cancelGen = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannels()
        goForeground(progressNotif("Queued…"))
        if (intent?.action == ACTION_CANCEL) {
            cancelGen++
            Engine.cancel() // stops the running yt-dlp process; queued jobs see the new generation and skip
            finishIfIdle()
            return START_NOT_STICKY
        }
        val url = intent?.getStringExtra("url")
        if (url == null) { finishIfIdle(); return START_NOT_STICKY }
        val start = intent.getIntExtra("start", 0)
        val end = intent.getIntExtra("end", 0)
        val height = intent.getIntExtra("height", 1080)
        val audio = intent.getBooleanExtra("audio", false)
        val full = end < 0
        val label = (if (full) "Full video" else "${Engine.fmt(start)} → ${Engine.fmt(end)}") +
            " · ${if (audio) "MP3" else Quality.label(height)}"
        val gen = cancelGen
        pending.incrementAndGet()

        scope.launch {
          try {
            queueLock.withLock {
                if (gen != cancelGen) return@withLock // cancelled while waiting in the queue
                stage = "Preparing…"
                jobActive = true
                val t0 = SystemClock.elapsedRealtime()
                // Show stage + elapsed seconds: section downloads go through ffmpeg, which reports no percentage.
                val ticker = launch {
                    while (isActive && jobActive) {
                        val s = (SystemClock.elapsedRealtime() - t0) / 1000
                        nm.notify(FG_ID, progressNotif("$stage  $label  ·  ${s}s"))
                        delay(1000)
                    }
                }
                try {
                    Engine.ready.first { it } // wait for yt-dlp to be unpacked on first launch
                    suspend fun run(): Saved {
                        stage = "Finding video…"
                        return Engine.downloadSection(this@DownloadService, url, start, end, height, audio) { p, line ->
                            Log.d(TAG, line)
                            stageFrom(line, full)?.let { stage = it }
                            // Whole-file downloads report a real percentage (cuts go through ffmpeg: none)
                            if (full && line.startsWith("[download]") && p > 0f) stage = "Downloading ${(p * 100).toInt()}%"
                        }
                    }
                    val saved = try { run() } catch (e: Exception) {
                        // Site changed and yt-dlp is behind: update it once and retry (opt-in only)
                        if (gen != cancelGen || !Errors.looksOutdated(e) || !EngineUpdate.isAutoEnabled(this@DownloadService)) throw e
                        stage = "Updating download engine…"
                        if (!EngineUpdate.maybeUpdate(this@DownloadService, afterFailure = true)) throw e
                        Log.i(TAG, "yt-dlp updated after failure, retrying")
                        run()
                    }
                    Log.i(TAG, "saved ${saved.name} in ${(SystemClock.elapsedRealtime() - t0) / 1000}s")
                    val what = if (audio) "Audio saved ✓" else if (full) "Video saved ✓" else "Clip saved ✓"
                    notifyDone(what, "${saved.name} · ${if (audio) "Music" else "Movies"}/ClipSnap", saved.uri, audio)
                } catch (e: Exception) {
                    if (gen != cancelGen) {
                        Log.i(TAG, "cancelled by user ($label)")
                    } else {
                        Log.e(TAG, "clip failed", e)
                        notifyDone("${if (full) "Download" else "Clip"} failed ($label)", Errors.friendly(e), null, audio)
                    }
                } finally {
                    jobActive = false
                    ticker.cancelAndJoin()
                }
            }
          } finally {
            pending.decrementAndGet()
            finishIfIdle()
          }
        }
        return START_NOT_STICKY
    }

    private fun stageFrom(line: String, full: Boolean): String? = when {
        line.startsWith("[youtube]") || line.startsWith("[facebook]") || line.startsWith("[info]") -> "Finding video…"
        line.startsWith("[download]") -> if (full) "Downloading…" else "Cutting clip…"
        line.startsWith("[Merger]") || line.startsWith("[FixupM") -> "Finishing…"
        else -> null
    }

    private fun finishIfIdle() {
        if (pending.get() > 0) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        nm.cancel(FG_ID)
        stopSelf()
    }

    override fun onDestroy() { jobActive = false; scope.cancel(); nm.cancel(FG_ID); super.onDestroy() }

    private fun goForeground(n: Notification) {
        if (Build.VERSION.SDK_INT >= 29) startForeground(FG_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(FG_ID, n)
    }

    private fun progressNotif(text: String): Notification =
        builder(this, CH_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("ClipSnap")
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(0, 0, true)
            .addAction(Notification.Action.Builder(null, "Cancel", cancelIntent).build())
            .build()

    private val cancelIntent by lazy {
        PendingIntent.getService(this, 1, Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notifyDone(title: String, text: String, uri: android.net.Uri?, audio: Boolean = false) {
        val b = builder(this, CH_DONE)
            .setSmallIcon(R.drawable.ic_stat_clipsnap)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text)) // error explanations are longer than one line
            .setAutoCancel(true)
        if (uri != null) {
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, if (audio) "audio/mpeg" else "video/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            b.setContentIntent(PendingIntent.getActivity(this, uri.hashCode(), view, PendingIntent.FLAG_IMMUTABLE))
        }
        nm.notify(doneIds.incrementAndGet(), b.build())
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        nm.createNotificationChannel(NotificationChannel(CH_PROGRESS, "Clip progress", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(CH_DONE, "Finished clips", NotificationManager.IMPORTANCE_DEFAULT))
    }
}
