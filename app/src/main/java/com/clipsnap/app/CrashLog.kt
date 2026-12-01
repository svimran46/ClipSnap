package com.clipsnap.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Crash reports without any server: a crash is written to a file on the phone, and on the next
 * launch the user is asked whether to report it. Reporting opens a pre-filled GitHub issue in the
 * browser; nothing is sent unless the user submits that issue themselves.
 */
object CrashLog {
    const val REPO = "svimran46/ClipSnap"
    private const val FILE = "last_crash.txt"

    fun install(ctx: Context) {
        val file = File(ctx.filesDir, FILE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                file.writeText(
                    "ClipSnap ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                        "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                        "Thread: ${thread.name}\n\n" + sw.toString().take(20_000)
                )
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, e)
        }
    }

    /** The report from the last crash, or null. */
    fun pending(ctx: Context): String? = File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(ctx: Context) { File(ctx.filesDir, FILE).delete() }

    /** Opens a pre-filled GitHub issue in the browser. The user reviews and submits it (or not). */
    fun openIssue(ctx: Context, report: String) {
        val title = "Crash: " + (report.lineSequence().drop(4).firstOrNull { it.isNotBlank() } ?: "ClipSnap closed")
            .take(80)
        // Browsers and GitHub cap URL length; the first lines of the stack trace are what matter
        val body = "**What were you doing when it closed?**\n\n\n**Crash report**\n```\n${report.take(5000)}\n```"
        val url = "https://github.com/$REPO/issues/new?title=${Uri.encode(title)}&body=${Uri.encode(body)}"
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
