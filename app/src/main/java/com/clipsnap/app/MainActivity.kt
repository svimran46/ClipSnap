package com.clipsnap.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface UiState {
    data object Idle : UiState
    data object Loading : UiState
    data class Ready(val meta: VideoMeta) : UiState
    /** [path] is the message shown to the user once the job is queued. */
    data class Done(val meta: VideoMeta, val path: String) : UiState
    data class Error(val msg: String, val meta: VideoMeta? = null) : UiState
}

class ClipViewModel : ViewModel() {
    var state by mutableStateOf<UiState>(UiState.Idle); private set
    var url by mutableStateOf("")
    private var job: Job? = null

    fun load(u: String) {
        url = u
        state = UiState.Loading
        job = viewModelScope.launch {
            state = try { UiState.Ready(Engine.fetchMeta(u)) }
            catch (e: Exception) { UiState.Error(e.message ?: "Could not read this link") }
        }
    }

    /**
     * Hands the job to [DownloadService] (same queue as the share panel), so it keeps running
     * after the user leaves the app. Progress and Cancel live in the notification.
     */
    fun download(ctx: android.content.Context, meta: VideoMeta, s: Int, e: Int, h: Int, audio: Boolean) {
        DownloadService.enqueue(ctx.applicationContext, meta.url, s, e, h, audio)
        val what = when { audio -> "Audio"; e < 0 -> "Full video"; else -> "Clip ${Engine.fmt(s)} → ${Engine.fmt(e)}" }
        state = UiState.Done(meta, "$what added to downloads. You can leave the app: the notification shows progress.")
    }
    fun back(meta: VideoMeta) { state = UiState.Ready(meta) }
}

class MainActivity : ComponentActivity() {
    private val vm: ClipViewModel by viewModels()

    companion object { const val EXTRA_SETUP_A11Y = "setup_a11y" }

    private val bubbleOn = mutableStateOf(false)
    private val autoOn = mutableStateOf(false)
    private val showA11ySetup = mutableStateOf(false)
    private var wantBubble = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        // Download progress, Cancel and "saved" all live in notifications
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 3)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column {
                        BubbleCard(bubbleOn.value, autoOn.value, ::toggleBubble) { showA11ySetup.value = true }
                        ClipScreen(vm)
                    }
                    if (showA11ySetup.value) A11ySetupDialog(onDismiss = { showA11ySetup.value = false })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Back from the "Display over other apps" screen: start the bubble if it was just allowed
        if (wantBubble && android.provider.Settings.canDrawOverlays(this)) BubbleService.start(this)
        wantBubble = false
        bubbleOn.value = BubbleService.running
        autoOn.value = ClipA11yService.instance != null
        window.decorView.postDelayed({
            bubbleOn.value = BubbleService.running
            autoOn.value = ClipA11yService.instance != null
            // Back from settings with detection now on: the guide has done its job
            if (autoOn.value) showA11ySetup.value = false
        }, 500)
    }

    private fun toggleBubble() {
        if (BubbleService.running) { BubbleService.stop(this); bubbleOn.value = false; return }
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2)
        }
        if (!android.provider.Settings.canDrawOverlays(this)) {
            wantBubble = true
            android.widget.Toast.makeText(this, "Allow ClipSnap to display over other apps", android.widget.Toast.LENGTH_LONG).show()
            startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:$packageName")))
            return
        }
        BubbleService.start(this)
        bubbleOn.value = true
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_SETUP_A11Y, false) == true) showA11ySetup.value = true
        if (i?.action == Intent.ACTION_SEND) Engine.extractUrl(i.getStringExtra(Intent.EXTRA_TEXT))?.let(vm::load)
    }
}

@Composable
private fun BubbleCard(on: Boolean, autoOn: Boolean, onToggle: () -> Unit, onSetupAuto: () -> Unit) {
    Card(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Floating bubble", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Stays on top of YouTube & Facebook. Tap it on a video, type the time.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = { onToggle() })
        }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (autoOn) "✓ Auto link detection is on" else "Auto link detection is off — you'd have to copy links",
                style = MaterialTheme.typography.bodySmall,
                color = if (autoOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            if (!autoOn) TextButton(onClick = onSetupAuto) { Text("Turn on") }
        }
    }
}

@Composable
fun ClipScreen(vm: ClipViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val ready by Engine.ready.collectAsState()
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ContentCut, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Text("ClipSnap", style = MaterialTheme.typography.headlineSmall)
        }
        OutlinedTextField(
            value = vm.url, onValueChange = { vm.url = it },
            label = { Text("YouTube or Facebook link") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { Engine.extractUrl(vm.url)?.let(vm::load) },
            enabled = ready && vm.state !is UiState.Loading,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (ready) "Load video" else "Preparing engine…") }

        when (val s = vm.state) {
            UiState.Idle -> Text("Tip: tap Share in YouTube or Facebook and choose ClipSnap.",
                style = MaterialTheme.typography.bodySmall)
            UiState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
            is UiState.Ready -> Picker(s.meta) { a, b, h, audio -> vm.download(ctx, s.meta, a, b, h, audio) }
            is UiState.Done -> {
                Header(s.meta)
                Text(s.path)
                OutlinedButton(onClick = { vm.back(s.meta) }) { Text("Cut another clip") }
            }
            is UiState.Error -> {
                Text(s.msg, color = MaterialTheme.colorScheme.error)
                s.meta?.let { m -> OutlinedButton(onClick = { vm.back(m) }) { Text("Back") } }
            }
        }
    }
}

@Composable
private fun Header(m: VideoMeta) {
    m.thumbnail?.let {
        AsyncImage(it, null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(12.dp)))
    }
    Text(m.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(m: VideoMeta, onGo: (Int, Int, Int, Boolean) -> Unit) {
    val dur = m.durationSec.coerceAtLeast(1)
    var range by remember(m) { mutableStateOf(0f..minOf(dur, 30).toFloat()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var height by remember { mutableIntStateOf(Quality.get(ctx)) }
    var audio by remember { mutableStateOf(false) }
    val a = range.start.toInt(); val b = range.endInclusive.toInt()

    Header(m)
    RangeSlider(value = range, onValueChange = { range = it }, valueRange = 0f..dur.toFloat())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Start ${Engine.fmt(a)}"); Text("${b - a}s"); Text("End ${Engine.fmt(b)}")
    }
    // fine-tune buttons: sliders are imprecise on long videos
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Nudge("Start −1s") { range = (a - 1).coerceAtLeast(0).toFloat()..range.endInclusive }
        Nudge("Start +1s") { range = (a + 1).coerceAtMost(b - 1).toFloat()..range.endInclusive }
        Nudge("End −1s") { range = range.start..(b - 1).coerceAtLeast(a + 1).toFloat() }
        Nudge("End +1s") { range = range.start..(b + 1).coerceAtMost(dur).toFloat() }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Quality.OPTIONS.forEach { h ->
            FilterChip(selected = !audio && height == h, onClick = { audio = false; height = h; Quality.set(ctx, h) },
                label = { Text(Quality.label(h)) })
        }
        FilterChip(selected = audio, onClick = { audio = true }, label = { Text("MP3") })
    }
    Button(onClick = { onGo(a, b, height, audio) }, enabled = b > a, modifier = Modifier.fillMaxWidth()) {
        Text("Download clip")
    }
    // end = -1 → whole video
    OutlinedButton(onClick = { onGo(0, -1, height, audio) }, modifier = Modifier.fillMaxWidth()) {
        Text("Download full video")
    }
}

@Composable
private fun Nudge(label: String, onClick: () -> Unit) =
    AssistChip(onClick = onClick, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
