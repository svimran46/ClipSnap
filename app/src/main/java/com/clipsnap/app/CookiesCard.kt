package com.clipsnap.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CookiesCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var imported by remember { mutableStateOf(CookieStore.exists(context)) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageIsError by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            message = null
            val result = runCatching {
                withContext(Dispatchers.IO) { CookieStore.import(context, uri) }
            }
            busy = false
            result.onSuccess {
                imported = true
                messageIsError = false
                message = "Cookies imported. They stay on this device and can be deleted here."
            }.onFailure { error ->
                messageIsError = true
                message = error.message ?: "ClipSnap could not import that cookie file."
            }
        }
    }

    SnapCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Video-site cookies", style = MaterialTheme.typography.titleMedium)
            Text(
                if (imported) {
                    "A cookies.txt file is stored in ClipSnap's private storage for videos that need a login or an age check."
                } else {
                    "Optional: import a Netscape cookies.txt file for private or age-gated videos. It stays on this device."
                },
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Subdued,
            )
            message?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = if (messageIsError) Palette.Error else Palette.GreenText)
            }
            SecondaryPill(
                if (busy) "Importing…" else if (imported) "Replace cookies.txt" else "Import cookies.txt",
                { picker.launch("*/*") },
                Modifier.fillMaxWidth(),
                enabled = !busy,
            )
            if (imported) {
                LinkAction("Delete cookies", {
                    if (CookieStore.delete(context)) {
                        imported = false
                        messageIsError = false
                        message = "Cookies deleted."
                    } else {
                        messageIsError = true
                        message = "No imported cookie file was found."
                    }
                })
            }
        }
    }
}
