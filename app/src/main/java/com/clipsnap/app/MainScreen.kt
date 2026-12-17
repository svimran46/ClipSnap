package com.clipsnap.app

import android.content.Intent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

@Composable
fun BubbleCard(on: Boolean, autoOn: Boolean, onToggle: () -> Unit, onSetupAuto: () -> Unit) {
    SnapCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Floating bubble", style = MaterialTheme.typography.titleMedium)
                Text("Stays on top of YouTube & Facebook. Tap it on a video, type the time.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Subdued)
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = { onToggle() }, colors = snapSwitchColors())
        }
        HorizontalDivider(color = Palette.Highlight)
        Row(Modifier.padding(start = 16.dp, end = 4.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (autoOn) Palette.Green else Palette.Error))
            Spacer(Modifier.width(10.dp))
            Text(if (autoOn) "Auto link detection is on" else "Auto link detection is off",
                style = MaterialTheme.typography.bodySmall, color = Palette.Subdued, modifier = Modifier.weight(1f))
            if (!autoOn) LinkAction("Turn on", onSetupAuto)
        }
    }
}

@Composable
fun EngineUpdateCard(on: Boolean, onToggle: (Boolean) -> Unit) {
    SnapCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Auto-update download engine", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Off by default. When on, ClipSnap downloads the latest yt-dlp engine from GitHub " +
                        "(at most once a day) so downloads keep working when sites change. " +
                        "That downloads executable code, so leave it off if you prefer manual app updates.",
                    style = MaterialTheme.typography.bodySmall, color = Palette.Subdued
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = on, onCheckedChange = { onToggle(it) }, colors = snapSwitchColors())
        }
    }
}

@Composable
private fun UpdateCard(v: NewVersion) {
    val ctx = LocalContext.current
    SnapCard(Modifier.fillMaxWidth(), color = Palette.GreenDeep) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("ClipSnap ${v.version} is available", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f))
            LinkAction("Get it", { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(v.pageUrl))) })
        }
    }
}

@Composable
fun CrashDialog(onReport: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Highlight,
        title = { Text("ClipSnap closed unexpectedly", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text("Sorry about that. You can report it on GitHub: a pre-filled issue opens in your browser, " +
                "and you can read it before sending. Nothing is sent automatically.", color = Palette.Subdued)
        },
        confirmButton = { PrimaryPill("Report", onReport) },
        dismissButton = { LinkAction("Not now", onDismiss) },
    )
}

/** Shown before sending the user to Android's "Display over other apps" screen. */
@Composable
fun OverlayInfoDialog(onContinue: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Highlight,
        title = { Text("Allow the floating bubble", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text("The bubble needs Android's \"Display over other apps\" permission so it can float on top of " +
                "YouTube and Facebook. ClipSnap uses it only to draw the bubble: it cannot see or read other apps " +
                "through it.\n\nThe bubble is optional. You can always use Share → ClipSnap instead, and turn the " +
                "bubble off any time.", color = Palette.Subdued)
        },
        confirmButton = { PrimaryPill("Continue", onContinue) },
        dismissButton = { LinkAction("Not now", onDismiss) },
    )
}

/** Which body is showing; the screen animates when this changes (not on every state copy). */
private fun UiState.key() = when (this) {
    UiState.Idle -> 0; UiState.Loading -> 1; is UiState.Ready -> 2; is UiState.Done -> 3; is UiState.Error -> 4
}

@Composable
fun ClipScreen(vm: ClipViewModel, update: NewVersion?, settings: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val ready by Engine.ready.collectAsState()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .systemBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Palette.orb), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.ContentCut, null, tint = Color.Black, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("ClipSnap", style = MaterialTheme.typography.headlineMedium)
                Text("Cut any moment, keep the best part", style = MaterialTheme.typography.bodySmall,
                    color = Palette.Subdued)
            }
        }
        AnimatedVisibility(update != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            update?.let { UpdateCard(it) }
        }
        OutlinedTextField(
            value = vm.url, onValueChange = { vm.url = it },
            placeholder = { Text("Paste a YouTube or Facebook link") }, singleLine = true,
            shape = RoundedCornerShape(8.dp), colors = snapFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        PrimaryPill(
            if (ready) "Load video" else "Preparing engine…",
            onClick = { Engine.extractUrl(vm.url)?.let(vm::load) },
            enabled = ready && vm.state !is UiState.Loading,
            modifier = Modifier.fillMaxWidth()
        )

        AnimatedContent(
            targetState = vm.state,
            contentKey = { it.key() },
            transitionSpec = {
                (fadeIn(tween(300, delayMillis = 80)) +
                    slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 12 })
                    .togetherWith(fadeOut(tween(150)))
                    .using(SizeTransform(clip = false))
            },
            label = "screen"
        ) { s ->
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (s) {
                    UiState.Idle -> Text("Tip: tap Share in YouTube or Facebook and choose ClipSnap.",
                        style = MaterialTheme.typography.bodyMedium, color = Palette.Subdued)
                    UiState.Loading -> LoadingSkeleton()
                    is UiState.Ready -> Picker(s.meta) { a, b, h, audio -> vm.download(ctx, s.meta, a, b, h, audio) }
                    is UiState.Done -> DoneCard(s) { vm.back(s.meta) }
                    is UiState.Error -> SnapCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(16.dp)) {
                            Icon(Icons.Default.ErrorOutline, null, tint = Palette.Error)
                            Spacer(Modifier.width(12.dp))
                            Text(s.msg, style = MaterialTheme.typography.bodyMedium)
                        }
                        s.meta?.let { m ->
                            SecondaryPill("Back", { vm.back(m) }, Modifier.padding(start = 16.dp, bottom = 16.dp))
                        }
                    }
                }
            }
        }

        Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
        settings()

        Text(
            "For personal use. Only save videos you have the right to keep, and respect copyright and each " +
                "site's terms. ClipSnap is not affiliated with YouTube, Google, Facebook or Meta.",
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
        )
    }
}

/** Pulsing placeholder while the video's details load. */
@Composable
private fun LoadingSkeleton() {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0.35f, 0.8f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha"
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.graphicsLayer { alpha = pulse }) {
        Box(Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(8.dp)).background(Palette.Highlight))
        Box(Modifier.fillMaxWidth(0.7f).height(20.dp).clip(RoundedCornerShape(4.dp)).background(Palette.Highlight))
        Box(Modifier.fillMaxWidth(0.4f).height(14.dp).clip(RoundedCornerShape(4.dp)).background(Palette.Highlight))
    }
}

@Composable
private fun DoneCard(s: UiState.Done, onAgain: () -> Unit) {
    // The check mark pops in with a small bounce
    val pop = remember { Animatable(0f) }
    LaunchedEffect(s) { pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
    Header(s.meta)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .clip(CircleShape).background(Palette.orb), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, null, tint = Color.Black)
        }
        Spacer(Modifier.width(14.dp))
        Text(s.path, style = MaterialTheme.typography.bodyMedium, color = Palette.Subdued)
    }
    SecondaryPill("Cut another clip", onAgain, Modifier.fillMaxWidth())
}

@Composable
private fun Header(m: VideoMeta) {
    m.thumbnail?.let {
        AsyncImage(it, null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16 / 9f).clip(RoundedCornerShape(8.dp))
                .background(Palette.Highlight))
    }
    Text(m.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Picker(m: VideoMeta, onGo: (Int, Int, Int, Boolean) -> Unit) {
    val dur = m.durationSec.coerceAtLeast(1)
    var range by remember(m) { mutableStateOf(0f..minOf(dur, 30).toFloat()) }
    val ctx = LocalContext.current
    var height by remember { mutableIntStateOf(Quality.get(ctx)) }
    var audio by remember { mutableStateOf(false) }
    val a = range.start.toInt(); val b = range.endInclusive.toInt()

    Header(m)
    Column {
        RangeSlider(value = range, onValueChange = { range = it }, valueRange = 0f..dur.toFloat(),
            colors = snapSliderColors())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(Engine.fmt(a), style = MaterialTheme.typography.labelMedium, color = Palette.Subdued)
            Text("${b - a}s", style = MaterialTheme.typography.labelLarge, color = Palette.GreenText)
            Text(Engine.fmt(b), style = MaterialTheme.typography.labelMedium, color = Palette.Subdued)
        }
    }
    // fine-tune buttons: sliders are imprecise on long videos
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillChip("Start −1s", false) { range = (a - 1).coerceAtLeast(0).toFloat()..range.endInclusive }
        PillChip("Start +1s", false) { range = (a + 1).coerceAtMost(b - 1).toFloat()..range.endInclusive }
        PillChip("End −1s", false) { range = range.start..(b - 1).coerceAtLeast(a + 1).toFloat() }
        PillChip("End +1s", false) { range = range.start..(b + 1).coerceAtMost(dur).toFloat() }
    }
    Text("Quality", style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Quality.OPTIONS.forEach { h ->
            PillChip(Quality.label(h), !audio && height == h) { audio = false; height = h; Quality.set(ctx, h) }
        }
        PillChip("MP3", audio) { audio = true }
    }
    PrimaryPill("Download clip", { onGo(a, b, height, audio) }, Modifier.fillMaxWidth(), enabled = b > a)
    // end = -1 → whole video
    SecondaryPill("Download full video", { onGo(0, -1, height, audio) }, Modifier.fillMaxWidth())
}
