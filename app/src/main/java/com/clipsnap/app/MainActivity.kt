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
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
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
            catch (e: Exception) { UiState.Error(Errors.friendly(e)) }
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
    private val engineAutoOn = mutableStateOf(false)
    private val showA11ySetup = mutableStateOf(false)
    private val showOverlayInfo = mutableStateOf(false)
    private var wantBubble = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        engineAutoOn.value = EngineUpdate.isAutoEnabled(this)
        // Download progress, Cancel and "saved" all live in notifications
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 3)
        }
        val crash = mutableStateOf(CrashLog.pending(this))
        setContent {
            ClipSnapTheme {
                Surface(Modifier.fillMaxSize(), color = Palette.Bg) {
                    val update by AppUpdate.available.collectAsState()
                    ClipScreen(vm, update) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            BubbleCard(bubbleOn.value, autoOn.value, ::toggleBubble) { showA11ySetup.value = true }
                            EngineUpdateCard(engineAutoOn.value) { on ->
                                EngineUpdate.setAutoEnabled(this@MainActivity, on)
                                engineAutoOn.value = on
                                if (on) {
                                    // Explicit user opt-in: fetch a fresh engine now, once
                                    (application as ClipApp).scope.launch { EngineUpdate.maybeUpdate(this@MainActivity) }
                                }
                            }
                        }
                    }
                    if (showA11ySetup.value) A11ySetupDialog(onDismiss = { showA11ySetup.value = false })
                    if (showOverlayInfo.value) OverlayInfoDialog(::openOverlaySettings) { showOverlayInfo.value = false }
                    crash.value?.let { report ->
                        CrashDialog(
                            onReport = { CrashLog.openIssue(this, report); CrashLog.clear(this); crash.value = null },
                            onDismiss = { CrashLog.clear(this); crash.value = null },
                        )
                    }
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
            showOverlayInfo.value = true // explain first; the dialog's Continue opens the settings screen
            return
        }
        BubbleService.start(this)
        bubbleOn.value = true
    }

    private fun openOverlaySettings() {
        showOverlayInfo.value = false
        wantBubble = true
        startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            android.net.Uri.parse("package:$packageName")))
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(i: Intent?) {
        if (i?.getBooleanExtra(EXTRA_SETUP_A11Y, false) == true) showA11ySetup.value = true
        if (i?.action == Intent.ACTION_SEND) Engine.extractUrl(i.getStringExtra(Intent.EXTRA_TEXT))?.let(vm::load)
    }
}

