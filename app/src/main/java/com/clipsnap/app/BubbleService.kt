package com.clipsnap.app

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Floating ClipSnap bubble that stays on top of YouTube / Facebook.
 * Tap → the clip panel opens (link taken from the clipboard). Drag → move it.
 * Drag onto the ✕ at the bottom → bubble closes.
 */
class BubbleService : Service() {

    companion object {
        private const val CH = "bubble"
        private const val FG_ID = 2
        private const val ACTION_STOP = "com.clipsnap.app.STOP_BUBBLE"

        @Volatile var running = false; private set
        private var instance: BubbleService? = null

        fun start(ctx: Context) {
            if (!Settings.canDrawOverlays(ctx)) return
            val i = Intent(ctx, BubbleService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, BubbleService::class.java))

        /** Hide the bubble while the clip panel is open so it doesn't cover it. */
        fun setHidden(hidden: Boolean) {
            instance?.bubble?.visibility = if (hidden) View.GONE else View.VISIBLE
        }
    }

    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private var bubble: View? = null
    private var closeTarget: View? = null
    private lateinit var params: WindowManager.LayoutParams

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        goForeground()
        if (bubble == null && Settings.canDrawOverlays(this)) addBubble()
        instance = this
        running = true
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        instance = null
        bubble?.let { runCatching { wm.removeView(it) } }
        closeTarget?.let { runCatching { wm.removeView(it) } }
        bubble = null; closeTarget = null
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun overlayType() =
        if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubble() {
        val size = dp(56)
        val view = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(getColor(R.color.brand_light)) // green disc, black glyph
            }
            elevation = dp(8).toFloat()
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_stat_clipsnap)
                setColorFilter(Color.BLACK)
            }, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
            contentDescription = "ClipSnap"
        }
        params = WindowManager.LayoutParams(
            size, size, overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - size - dp(8)
            y = resources.displayMetrics.heightPixels / 3
        }

        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragging = false
        view.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; dragging = false
                    v.alpha = 1f
                    v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start() // press feedback
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!dragging && hypot(dx, dy) > dp(8)) { dragging = true; showCloseTarget(true) }
                    if (dragging) {
                        params.x = startX + dx.toInt(); params.y = startY + dy.toInt()
                        wm.updateViewLayout(v, params)
                        closeTarget?.scaleX = if (overClose(e)) 1.3f else 1f
                        closeTarget?.scaleY = closeTarget?.scaleX ?: 1f
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
                    if (dragging) {
                        val close = overClose(e)
                        showCloseTarget(false)
                        if (close) { stopSelf(); return@setOnTouchListener true }
                        snapToEdge(v)
                    } else openPanel()
                    true
                }
                MotionEvent.ACTION_CANCEL -> { v.animate().scaleX(1f).scaleY(1f).start(); showCloseTarget(false); true }
                else -> false
            }
        }
        wm.addView(view, params)
        bubble = view
    }

    private fun snapToEdge(v: View) {
        val w = resources.displayMetrics.widthPixels
        val size = params.width
        params.x = if (params.x + size / 2 < w / 2) dp(8) else w - size - dp(8)
        params.y = params.y.coerceIn(dp(24), resources.displayMetrics.heightPixels - size - dp(48))
        wm.updateViewLayout(v, params)
    }

    private fun showCloseTarget(show: Boolean) {
        if (show && closeTarget == null) {
            val t = TextView(this).apply {
                text = "✕"
                textSize = 22f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(Color.parseColor("#CCB3261E"))
                }
            }
            val p = WindowManager.LayoutParams(
                dp(64), dp(64), overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = dp(64) }
            wm.addView(t, p)
            closeTarget = t
        } else if (!show) {
            closeTarget?.let { runCatching { wm.removeView(it) } }
            closeTarget = null
        }
    }

    private fun overClose(e: MotionEvent): Boolean {
        val dm = resources.displayMetrics
        val cx = dm.widthPixels / 2f
        val cy = dm.heightPixels - dp(64) - dp(32)
        return abs(e.rawX - cx) < dp(64) && abs(e.rawY - cy) < dp(72)
    }

    private var grabbing = false

    private fun openPanel() {
        if (grabbing) return
        val a11y = ClipA11yService.instance
        if (a11y == null) { launchPanel(autoLink = false); return }
        grabbing = true
        bubble?.alpha = 0.4f
        a11y.grabLink { ok ->
            grabbing = false
            bubble?.alpha = 1f
            launchPanel(autoLink = ok)
        }
    }

    private fun launchPanel(autoLink: Boolean) {
        val i = Intent(this, ShareActivity::class.java)
            .putExtra(ShareActivity.EXTRA_FROM_BUBBLE, true)
            .putExtra(ShareActivity.EXTRA_AUTO_LINK, autoLink)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel(CH, "Floating bubble", NotificationManager.IMPORTANCE_MIN))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, BubbleService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = DownloadService.builder(this, CH)
            .setSmallIcon(R.drawable.ic_stat_clipsnap)
            .setContentTitle("ClipSnap bubble is on")
            .setContentText("Tap the bubble on a video to clip it")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Turn off", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(FG_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(FG_ID, n)
    }
}
