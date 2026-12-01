package com.clipsnap.app

import android.content.Context

/** The user's chosen video quality, remembered across launches. 0 = best available. */
object Quality {
    val OPTIONS = listOf(360, 480, 720, 1080, 0)
    private const val KEY = "quality"

    fun label(h: Int) = if (h == 0) "Best" else "${h}p"

    fun get(ctx: Context): Int =
        ctx.getSharedPreferences("clipsnap", Context.MODE_PRIVATE).getInt(KEY, 1080).takeIf { it in OPTIONS } ?: 1080

    fun set(ctx: Context, h: Int) {
        ctx.getSharedPreferences("clipsnap", Context.MODE_PRIVATE).edit().putInt(KEY, h).apply()
    }
}
