package com.clipsnap.app

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Finds the link of the video on screen without the user copying it:
 * presses the app's own Share → Copy link, so the exact video URL lands on the clipboard.
 * Only acts when the bubble is tapped, and only inside YouTube / Facebook.
 */
class ClipA11yService : AccessibilityService() {

    companion object {
        @Volatile var instance: ClipA11yService? = null; private set

        private val SHARE = Regex("""Share(,\s*[\d.,]+[KkMm]?\s+shares?)?""", RegexOption.IGNORE_CASE)

        private val SUPPORTED = setOf(
            "com.google.android.youtube",
            "app.revanced.android.youtube",
            "com.facebook.katana",
            "com.facebook.lite",
        )
    }

    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    /** Package of the app the user is looking at (the bubble window never takes focus). */
    private fun foregroundRoot(): AccessibilityNodeInfo? =
        windows.filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
            .firstOrNull { it.isActive || it.isFocused }?.root
            ?: rootInActiveWindow

    /**
     * Press Share → Copy link in the foreground video app. [done] gets true once "Copy link" was pressed.
     */
    fun grabLink(done: (Boolean) -> Unit) {
        val root = foregroundRoot()
        val pkg = root?.packageName?.toString()
        if (root == null || pkg !in SUPPORTED) { done(false); return }

        // Strict: YouTube says "Share", Facebook Reels "Share, 423 shares", Facebook feed
        // "Share button. Double-tap to share the post." / "Send this to friends…".
        // Never anything like "Share now", which would post to the user's feed.
        val shares = findNodes(listOf(root)) { label ->
            SHARE.matches(label) || label.startsWith("Share button", true) || label.startsWith("Send this to friends", true)
        }
        val share = pickShareForVisibleVideo(root, shares)
        Log.d("ClipSnap", "grab: ${shares.size} share buttons, picked=${share?.let { (it.contentDescription ?: it.text) }}")
        if (share == null || !click(share)) { done(false); return }

        // The share sheet takes a moment to appear; poll for "Copy link"
        fun copyNode(): AccessibilityNodeInfo? {
            val roots = windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(rootInActiveWindow) }
            return findNode(roots) { it.equals("Copy link", true) }
        }
        var tries = 0
        var clicks = 0
        val facebook = pkg?.startsWith("com.facebook") == true
        fun copiedShown(): Boolean {
            if (!facebook) return false
            val roots = windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(rootInActiveWindow) }
            return findNode(roots) { it.equals("Copied", true) } != null
        }
        fun feedSheetOpen(): Boolean {
            val roots = windows.mapNotNull { it.root }.ifEmpty { listOfNotNull(rootInActiveWindow) }
            return findNode(roots) { it.equals("Share now", true) } != null
        }
        var seen = 0
        fun poll() {
            val copy = copyNode()
            if (copy != null) seen++ else seen = 0
            when {
                // Facebook's feed sheet (it has "Share now") stays open and keeps "Copy link" unchanged
                // after copying, so there is nothing to detect: wait until the sheet has settled,
                // press once, and treat it as copied. The panel reads/validates the clipboard itself.
                facebook && clicks == 0 && copy != null && feedSheetOpen() -> {
                    if (seen >= 3 && click(copy)) {
                        Log.d("ClipSnap", "grab: pressed Copy link once (fb feed sheet), link copied")
                        sheetLeftOpen = true
                        // Close the sheet first (Back must not hit our panel), then open the panel
                        main.postDelayed({ closeLeftoverSheet() }, 400)
                        main.postDelayed({ done(true) }, 1500)
                    } else if (++tries < 24) main.postDelayed(::poll, 150)
                    else { performGlobalAction(GLOBAL_ACTION_BACK); done(false) }
                }
                // Pressed and the sheet closed by itself (YouTube, Reels), or Facebook's feed sheet now
                // shows "Copied" (it stays open) → the link is on the clipboard
                clicks > 0 && (copy == null || copiedShown()) -> {
                    Log.d("ClipSnap", "link copied")
                    if (facebook) { sheetLeftOpen = true; closeLeftoverSheet() }
                    main.postDelayed({ done(true) }, 500)
                }
                // A press while the sheet is still sliding in gets ignored: press again
                copy != null && clicks < 4 && (clicks == 0 || tries % 3 == 0) && click(copy) -> {
                    Log.d("ClipSnap", "grab: pressed Copy link (try $tries)")
                    clicks++; tries++; main.postDelayed(::poll, 400)
                }
                ++tries < 24 -> main.postDelayed(::poll, 150)
                // Give up, but never leave the share sheet (with its "Share now") open
                else -> { if (copyNode() != null || clicks == 0) performGlobalAction(GLOBAL_ACTION_BACK); done(false) }
            }
        }
        main.postDelayed(::poll, 350)
    }

    /** Facebook's share sheet that we opened is still sitting behind the clip panel. */
    @Volatile private var sheetLeftOpen = false

    /** Called when the clip panel closes: shut the Facebook share sheet we left open. */
    fun closeLeftoverSheet() {
        if (!sheetLeftOpen) return
        sheetLeftOpen = false
        fun attempt(n: Int) {
            val roots = (windows.mapNotNull { it.root } + listOfNotNull(rootInActiveWindow))
                .filter { it.packageName?.startsWith("com.facebook") == true }
            val open = findNode(roots) { it.equals("Share now", true) } != null
            Log.d("ClipSnap", "leftover share sheet open=$open try=$n")
            when {
                open -> {
                    // The sheet's own Close handle; Back only if it has none (the sheet has focus then)
                    val close = findNode(roots) { it.equals("Close", true) }
                    if (close == null || !click(close)) performGlobalAction(GLOBAL_ACTION_BACK)
                    if (n < 4) main.postDelayed({ attempt(n + 1) }, 500)
                }
                // Nothing visible yet (Facebook still behind the panel / windows hidden): look again
                roots.isEmpty() && n < 12 -> main.postDelayed({ attempt(n + 1) }, 300)
            }
        }
        main.postDelayed({ attempt(0) }, 300)
    }

    private fun findNode(roots: List<AccessibilityNodeInfo>, match: (String) -> Boolean): AccessibilityNodeInfo? =
        findNodes(roots, match).firstOrNull()

    private fun findNodes(roots: List<AccessibilityNodeInfo>, match: (String) -> Boolean): List<AccessibilityNodeInfo> {
        val out = mutableListOf<AccessibilityNodeInfo>()
        val queue = ArrayDeque(roots)
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            val label = (n.contentDescription ?: n.text)?.toString()?.trim().orEmpty()
            if (label.isNotEmpty() && n.isVisibleToUser && match(label)) out += n
            for (i in 0 until n.childCount) n.getChild(i)?.let(queue::addLast)
        }
        return out
    }

    private fun bounds(n: AccessibilityNodeInfo) = android.graphics.Rect().also { n.getBoundsInScreen(it) }

    /**
     * A feed shows several posts, each with its own Share button. Pick the one under the video
     * that takes up most of the screen (the one the user is watching).
     */
    private fun pickShareForVisibleVideo(root: AccessibilityNodeInfo, shares: List<AccessibilityNodeInfo>): AccessibilityNodeInfo? {
        fun label(n: AccessibilityNodeInfo) = (n.contentDescription ?: n.text)?.toString().orEmpty()
        // Facebook feed posts ("Share button…") can be photos, ads, text: only go ahead if a video is on screen
        val feed = shares.any { label(it).startsWith("Share button", true) }
        if (shares.size <= 1 && !feed) return shares.firstOrNull()
        val videos = findNodes(listOf(root)) { label ->
            label.equals("Reel", true) || label.equals("Video", true) ||
                label.startsWith("Mute sound", true) || label.startsWith("Unmute", true) ||
                label.startsWith("Tap to show video controls", true)
        }.map { v ->
            // Only the part that's actually on screen counts (a post half-scrolled away loses)
            bounds(v).apply { intersect(0, 0, resources.displayMetrics.widthPixels, resources.displayMetrics.heightPixels) }
        }
        val screenH = resources.displayMetrics.heightPixels
        // Pair each video with the Share button right under it, then take the biggest video
        // (a video whose Share button is still off-screen can't be shared, so it's skipped)
        val shareRects = shares.map { it to bounds(it) }
        videos.mapNotNull { video ->
            shareRects.filter { (_, r) -> r.top >= video.bottom - 40 && r.top - video.bottom < 400 }
                .minByOrNull { (_, r) -> r.top - video.bottom }
                ?.let { video to it.first }
        }.maxByOrNull { (v, _) -> v.width().toLong() * v.height() }?.let { return it.second }
        if (feed) return null
        // No video found: the Share button nearest the middle of the screen
        return shares.minByOrNull { kotlin.math.abs(bounds(it).centerY() - screenH / 2) }
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        var n: AccessibilityNodeInfo? = node
        while (n != null && !n.isClickable) n = n.parent
        return n?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }
}
