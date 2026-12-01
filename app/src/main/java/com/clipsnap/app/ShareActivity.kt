package com.clipsnap.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color

/**
 * The panel that appears over YouTube/Facebook after Share → ClipSnap.
 * Type "0:15 to 0:20", hit Download → it closes and the clip downloads in the background.
 */
class ShareActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FROM_BUBBLE = "from_bubble"
        const val EXTRA_AUTO_LINK = "auto_link"
    }

    private var fromBubble = false
    private var autoLink = false
    private var clipboardChecked = false
    private val url = mutableStateOf("")
    /** Link box is shown only when the link couldn't be detected automatically. */
    private val askForLink = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        fromBubble = intent?.getBooleanExtra(EXTRA_FROM_BUBBLE, false) == true
        autoLink = intent?.getBooleanExtra(EXTRA_AUTO_LINK, false) == true
        if (!fromBubble) {
            val shared = Engine.extractUrl(intent?.getStringExtra(android.content.Intent.EXTRA_TEXT))
            if (shared == null) {
                Toast.makeText(this, "No video link found", Toast.LENGTH_SHORT).show(); finish(); return
            }
            url.value = shared
            Engine.prefetch(this, shared) // resolve the video while the user types the time
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent {
            ClipSnapTheme {
                // Why the link box is showing (bubble only): detection switched off, or it couldn't find Share
                val hint = when {
                    !fromBubble || !askForLink.value -> null
                    ClipA11yService.instance == null -> "Auto link detection is off (Android turns it off when ClipSnap is updated)."
                    else -> "Couldn't find this video's Share button. Check the link below."
                }
                Overlay(url, editableUrl = askForLink.value, hint = hint,
                    onEnableDetection = if (ClipA11yService.instance == null && fromBubble) ::openAccessibilitySettings else null,
                    onDismiss = ::finish) { link, ranges, height ->
                    // ranges == null → whole video
                    if (ranges == null) DownloadService.enqueue(this, link, 0, -1, height)
                    else ranges.forEach { (a, b) -> DownloadService.enqueue(this, link, a, b, height) }
                    val q = Quality.label(height)
                    val msg = when {
                        ranges == null -> "Downloading full video · $q…"
                        ranges.size == 1 -> "Downloading clip · $q…"
                        else -> "Downloading ${ranges.size} clips · $q…"
                    }
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
    }

    /** Opens the step-by-step guide (Android 13+ needs "Allow restricted settings" first). */
    private fun openAccessibilitySettings() {
        startActivity(android.content.Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_SETUP_A11Y, true)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    override fun onResume() { super.onResume(); BubbleService.setHidden(true) }
    override fun onPause() { BubbleService.setHidden(false); super.onPause() }

    // Facebook's feed keeps its share sheet open after "Copy link"; close it once the panel is gone
    override fun onDestroy() { if (fromBubble) ClipA11yService.instance?.closeLeftoverSheet(); super.onDestroy() }

    // Android only lets an app read the clipboard once its window has focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && fromBubble && !clipboardChecked) {
            clipboardChecked = true
            val cm = getSystemService(android.content.ClipboardManager::class.java)
            val clip = runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString() }.getOrNull()
            val link = Engine.extractUrl(clip)
            if (link != null) { url.value = link; Engine.prefetch(this, link) }
            // Detected automatically → just ask for the time. Otherwise let the user check/paste the link.
            askForLink.value = !(autoLink && link != null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Overlay(
    url: MutableState<String>,
    editableUrl: Boolean,
    hint: String?,
    onEnableDetection: (() -> Unit)?,
    onDismiss: () -> Unit,
    onSubmit: (String, List<Pair<Int, Int>>?, Int) -> Unit,
) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var quality by remember { mutableIntStateOf(Quality.get(ctx)) }
    val focus = remember { FocusRequester() }

    fun link(): String? = Engine.extractUrl(url.value).also {
        if (it == null) error = "Copy the video link first (Share → Copy link)"
    }

    fun submit() {
        val link = link() ?: return
        TimeRange.parse(text).fold(onSuccess = { onSubmit(link, it, quality) }, onFailure = { error = it.message })
    }

    fun submitFull() { link()?.let { onSubmit(it, null, quality) } }

    // Tapping the dimmed area closes the panel
    Box(
        Modifier.fillMaxSize().clickable(MutableInteractionSource(), null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .clickable(MutableInteractionSource(), null) {} // swallow taps on the panel
                .background(Palette.Elevated, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // grab handle
            Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(CircleShape).background(Palette.Muted))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Palette.orb), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.ContentCut, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text("Clip this video", style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
            if (hint != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(hint, style = MaterialTheme.typography.bodySmall, color = Palette.Error,
                        modifier = Modifier.weight(1f))
                    if (onEnableDetection != null) LinkAction("Turn on", onEnableDetection)
                }
            }
            if (editableUrl) {
                OutlinedTextField(
                    value = url.value,
                    onValueChange = { url.value = it; error = null },
                    placeholder = { Text("Video link (copied links appear here)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall,
                    shape = RoundedCornerShape(8.dp), colors = snapFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(url.value, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall, color = Palette.Subdued)
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                placeholder = { Text("0:15 to 0:20") },
                supportingText = { Text(error ?: "Several clips? 0:15 to 0:20, 1:00 to 1:10") },
                isError = error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(8.dp), colors = snapFieldColors(),
                textStyle = MaterialTheme.typography.titleMedium,
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
            )
            // Quality, remembered for next time. "Best" = highest available (cuts at 4K are slow on a phone).
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Quality.OPTIONS.forEach { h ->
                    PillChip(Quality.label(h), quality == h) { quality = h; Quality.set(ctx, h) }
                }
            }
            PrimaryPill("Download clip · ${Quality.label(quality)}", { submit() }, Modifier.fillMaxWidth(),
                enabled = text.isNotBlank())
            SecondaryPill("Download full video · ${Quality.label(quality)}", { submitFull() }, Modifier.fillMaxWidth())
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
