package com.clipsnap.app

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File

/** Validates the Netscape cookie export before it reaches yt-dlp. */
internal object NetscapeCookies {
    fun validate(text: String) {
        val hasCookie = text.lineSequence().map { it.trim() }.any { line ->
            when {
                line.isEmpty() -> false
                line.startsWith("#HttpOnly_") -> line.removePrefix("#HttpOnly_").split('\t').size == 7
                line.startsWith("#") -> false
                else -> line.split('\t').size == 7
            }
        }
        require(hasCookie) { "Choose a Netscape cookies.txt file with at least one cookie row." }
    }
}

/** Cookies stay in app-private storage; the UI can delete them without touching downloads. */
internal object CookieStore {
    private const val MAX_COOKIES_BYTES = 1024 * 1024

    fun file(context: Context): File = File(context.filesDir, "cookies.txt")

    fun exists(context: Context): Boolean = file(context).isFile

    fun import(context: Context, uri: Uri) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= MAX_COOKIES_BYTES) { "That cookie file is larger than 1 MB." }
                output.write(buffer, 0, read)
            }
            output.toByteArray()
        } ?: error("ClipSnap could not read that file.")

        NetscapeCookies.validate(bytes.toString(Charsets.UTF_8))
        file(context).writeBytes(bytes)
    }

    fun delete(context: Context): Boolean = file(context).delete()
}
