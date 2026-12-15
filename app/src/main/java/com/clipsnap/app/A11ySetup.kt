package com.clipsnap.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color

/**
 * Turning on "ClipSnap link detection".
 *
 * Android 13+ blocks accessibility services of apps installed from a file (not a store) until the
 * user taps ⋮ → "Allow restricted settings" on the app's info page. Without that step the switch
 * in Accessibility settings is greyed out, so we walk the user through both screens.
 */
object A11ySetup {
    /** Sideloaded installs on Android 13+ need the extra "Allow restricted settings" step. */
    val needsRestrictedStep: Boolean get() = Build.VERSION.SDK_INT >= 33

    fun openAppInfo(ctx: Context) = ctx.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    fun openAccessibility(ctx: Context) = ctx.startActivity(
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}

@Composable
fun A11ySetupDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Highlight,
        title = { Text("Turn on link detection", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "When you tap the bubble, ClipSnap presses the video app's own Share → Copy link for you. " +
                        "It only acts when you tap the bubble, only in YouTube and Facebook, and reads nothing else. " +
                        "Nothing on your screen is stored or sent anywhere: it never leaves your phone.\n\n" +
                        "This is optional. Without it, use the video app's Share → ClipSnap instead.",
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Subdued
                )
                var n = 1
                if (A11ySetup.needsRestrictedStep) {
                    Step(n++, "Allow restricted settings",
                        "Android hides this switch for apps installed from a file. On ClipSnap's App info page, " +
                            "tap ⋮ (top right) → Allow restricted settings, then confirm. " +
                            "No ⋮ menu? Skip this step: your phone doesn't need it.")
                    SecondaryPill("Open App info", { A11ySetup.openAppInfo(ctx) }, Modifier.fillMaxWidth())
                }
                Step(n, "Switch on ClipSnap link detection",
                    "In Accessibility, open Downloaded apps (or Installed services) → ClipSnap link detection → On.")
                SecondaryPill("Open Accessibility settings", { A11ySetup.openAccessibility(ctx) }, Modifier.fillMaxWidth())
                Text(
                    "Android switches it off again whenever ClipSnap is updated. Just repeat the last step.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted
                )
            }
        },
        confirmButton = { PrimaryPill("Done", onDismiss) }
    )
}

@Composable
private fun Step(n: Int, title: String, body: String) {
    Row {
        // numbered green dot, like a track number
        androidx.compose.foundation.layout.Box(
            Modifier.size(24.dp).clip(CircleShape).background(Palette.orb),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) { Text("$n", fontWeight = FontWeight.Bold, color = Color.Black, style = MaterialTheme.typography.labelMedium) }
        androidx.compose.foundation.layout.Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = Palette.Subdued)
        }
    }
}
