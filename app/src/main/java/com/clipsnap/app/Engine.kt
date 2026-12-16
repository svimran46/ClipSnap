package com.clipsnap.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class VideoMeta(val url: String, val title: String, val durationSec: Int, val thumbnail: String?)
data class Saved(val name: String, val uri: Uri?)

object Engine {
    val ready = MutableStateFlow(false)
    private const val PROC = "clip-job"

    fun extractUrl(text: String?): String? =
        text?.let { Regex("""https?://\S+""").find(it)?.value?.trimEnd('.', ',', ')') }

    suspend fun fetchMeta(ctx: Context, url: String): VideoMeta = withContext(Dispatchers.IO) {
        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            withCookies(ctx)
        }
        val info = YoutubeDL.getInstance().getInfo(request)
        VideoMeta(url, info.title ?: "video", info.duration, info.thumbnail)
    }

    /** Use the imported account cookies when present; otherwise retain the prefetch's session jar. */
    private fun YoutubeDLRequest.withCookies(ctx: Context, sessionCookies: File? = null): YoutubeDLRequest = apply {
        val imported = CookieStore.file(ctx)
        when {
            imported.isFile -> addOption("--cookies", imported.absolutePath)
            sessionCookies != null -> addOption("--cookies", sessionCookies.absolutePath)
        }
    }

    // ---- Prefetch: find the video (page + JS challenge, ~20s on a phone) while the user types the time ----

    private class Prefetch(val at: Long, val dir: File, val job: Deferred<File?>)
    private val prefetches = ConcurrentHashMap<String, Prefetch>()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val PREFETCH_MAX_AGE_MS = 20 * 60 * 1000L // stream URLs in the info expire after a few hours

    /** Start resolving [url] in the background. Safe to call repeatedly; one run per link. */
    fun prefetch(ctx: Context, url: String) {
        val app = ctx.applicationContext
        prefetches[url]?.let { if (SystemClock.elapsedRealtime() - it.at < PREFETCH_MAX_AGE_MS) return }
        val dir = File(app.cacheDir, "prefetch/${System.nanoTime()}").apply { mkdirs() }
        val job = prefetchScope.async {
            ready.first { it }
            val t0 = SystemClock.elapsedRealtime()
            try {
                val req = YoutubeDLRequest(url).apply {
                    addOption("--no-playlist")
                    addOption("--skip-download")
                    addOption("--write-info-json")
                    addOption("-o", "${dir.absolutePath}/info.%(ext)s")
                    // Keep the session cookies YouTube hands out when no imported jar is present;
                    // the stream URLs can depend on them.
                    withCookies(ctx, File(dir, "cookies.txt"))
                }
                YoutubeDL.getInstance().execute(req, "prefetch-${System.nanoTime()}")
                val f = dir.listFiles()?.firstOrNull { it.name.endsWith(".info.json") }
                Log.i("ClipSnap", "prefetch ${if (f != null) "ok" else "no file"} in ${(SystemClock.elapsedRealtime() - t0) / 1000}s")
                f
            } catch (e: Exception) {
                Log.w("ClipSnap", "prefetch failed", e); null
            }
        }
        prefetches.put(url, Prefetch(SystemClock.elapsedRealtime(), dir, job))?.dir?.deleteRecursively()
    }

    /** The resolved info for [url] if a prefetch was started (waits for it to finish), else null. */
    private suspend fun takePrefetch(url: String): Pair<File, File>? {
        val p = prefetches.remove(url) ?: return null
        if (SystemClock.elapsedRealtime() - p.at > PREFETCH_MAX_AGE_MS) { p.dir.deleteRecursively(); return null }
        val f = withTimeoutOrNull(90_000) { p.job.await() }
        return if (f != null) f to p.dir else { p.dir.deleteRecursively(); null }
    }

    /**
     * Downloads [startSec, endSec] of [url]; endSec < 0 → the whole video (no cutting, no re-encode).
     * maxHeight: null → 1080p cap, 0 → best available (no cap), else cap at that height.
     */
    suspend fun downloadSection(
        ctx: Context,
        url: String,
        startSec: Int,
        endSec: Int,
        maxHeight: Int? = null,
        audioOnly: Boolean = false,
        onProgress: (Float, String) -> Unit,
    ): Saved = withContext(Dispatchers.IO) {
        val work = File(ctx.cacheDir, "clips/${System.nanoTime()}").apply { mkdirs() }
        val pre = takePrefetch(url)
        val full = endSec < 0
        fun request(info: Pair<File, File>?) = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            // Reuse the already-resolved video (yt-dlp ignores the URL then, with a warning)
            if (info != null) {
                addOption("--load-info-json", info.first.absolutePath)
            }
            withCookies(ctx, info?.second?.let { File(it, "cookies.txt") })
            if (!full) addOption("--download-sections", "*${fmt(startSec)}-${fmt(endSec)}")
            addOption("-o", "${work.absolutePath}/%(title).70B.%(ext)s")
            if (audioOnly) {
                addOption("-f", "ba/b"); addOption("-x"); addOption("--audio-format", "mp3")
            } else {
                // Default cap 1080p: a cut is re-encoded on the phone, and 4K takes minutes. 0 = no cap.
                val h = maxHeight ?: 1080
                val cap = if (h > 0) "[height<=$h]" else ""
                val res = if (h > 0) "res:$h" else "res"
                addOption("-f", "bv*$cap+ba/b$cap/bv*+ba/b")
                if (full) {
                    // Whole file, no cutting: quality first, then a direct stream, then the most compatible codec
                    addOption("-S", "$res,proto:https,vcodec:h264,fps,br")
                } else {
                    // Direct https streams first: ffmpeg can jump straight to the start time.
                    // HLS (m3u8) streams make it fetch everything from 0:00, which looks like a hang.
                    addOption("-S", "proto:https,$res,vcodec:h264,fps,br")
                    addOption("--force-keyframes-at-cuts")
                    // The exact cut is re-encoded with x264; its default "medium" preset is very slow on a phone.
                    addOption("--downloader-args", "ffmpeg_o:-preset veryfast -crf 20")
                }
                addOption("--merge-output-format", "mp4")
            }
        }
        val progress = { p: Float, _: Long, line: String -> onProgress(p.coerceIn(0f, 100f) / 100f, line) }
        try {
            try {
                YoutubeDL.getInstance().execute(request(pre), PROC, callback = progress)
            } catch (e: Exception) {
                if (pre == null || e is kotlinx.coroutines.CancellationException ||
                    e is YoutubeDL.CanceledException) throw e
                // Saved info was refused (e.g. 403): fall back to a normal full run
                Log.w("ClipSnap", "prefetched info failed, retrying without it: ${e.message?.lineSequence()?.lastOrNull { it.isNotBlank() }}")
                work.listFiles()?.forEach { it.deleteRecursively() }
                YoutubeDL.getInstance().execute(request(null), PROC, callback = progress)
            }
            val out = work.listFiles()?.firstOrNull { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?: error("No output file produced")
            val name = if (full) "${safe(out.nameWithoutExtension)}.${out.extension}"
                else "${safe(out.nameWithoutExtension)}_${fmt(startSec).replace(":", "")}-${fmt(endSec).replace(":", "")}.${out.extension}"
            saveToGallery(ctx, out, name, audioOnly)
        } finally {
            work.deleteRecursively()
            pre?.second?.deleteRecursively()
        }
    }

    /** Stops the running clip job (only one runs at a time: DownloadService queues them). */
    fun cancel() { YoutubeDL.getInstance().destroyProcessById(PROC) }

    private fun saveToGallery(ctx: Context, src: File, name: String, audio: Boolean): Saved {
        val folder = if (audio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val mime = if (audio) "audio/mpeg" else "video/mp4"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val coll = if (audio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/ClipSnap")
            }
            val uri = ctx.contentResolver.insert(coll, values) ?: error("MediaStore insert failed")
            ctx.contentResolver.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
            Saved(name, uri)
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(folder), "ClipSnap").apply { mkdirs() }
            val dest = File(dir, name); src.copyTo(dest, overwrite = true)
            Saved(name, null)
        }
    }

    fun fmt(s: Int): String = "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
    private fun safe(t: String) = t.replace(Regex("""[^\w\- ]"""), "").trim().take(60).ifBlank { "clip" }
}
