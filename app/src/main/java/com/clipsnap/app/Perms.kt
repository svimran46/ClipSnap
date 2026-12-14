package com.clipsnap.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build

/** Runtime permissions every download needs, asked for when a screen of ours opens. */
object Perms {
    /**
     * Android 13+: notifications (progress, Cancel, "saved").
     * Android 7-9: storage, to save into Movies/ClipSnap (Android 10+ saves through MediaStore without it).
     */
    fun requestForDownloads(a: Activity, requestCode: Int) {
        val wanted = buildList {
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT < 29) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.filter { a.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (wanted.isNotEmpty()) a.requestPermissions(wanted.toTypedArray(), requestCode)
    }
}
