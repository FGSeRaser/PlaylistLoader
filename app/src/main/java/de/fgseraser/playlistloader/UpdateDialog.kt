package de.fgseraser.playlistloader

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.fgseraser.playlistloader.ui.Farbe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Automatische App-Updates über GitHub-Releases – von FGSeRaser (https://github.com/FGSeRaser)

fun autoUpdateAn(ctx: Context) = ctx.getSharedPreferences("einstellungen", Context.MODE_PRIVATE).getBoolean("auto_update", true)

/** Fragt beim Start (höchstens alle 6 Stunden) nach einem Update und bietet die Installation an. */
@Composable
fun UpdateDialog(automatisch: Boolean, manuell: Int = 0, ergebnis: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<Updater.Info?>(null) }
    var fortschritt by remember { mutableIntStateOf(-1) }
    var fehler by remember { mutableStateOf("") }

    LaunchedEffect(manuell) {
        val p = ctx.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
        if (automatisch) {
            if (!autoUpdateAn(ctx) || System.currentTimeMillis() - p.getLong("update_zuletzt", 0) < 6 * 3600_000L) return@LaunchedEffect
        } else if (manuell == 0) return@LaunchedEffect
        val neu = withContext(Dispatchers.IO) { try { Updater.pruefe() } catch (e: Exception) { null } }
        p.edit().putLong("update_zuletzt", System.currentTimeMillis()).apply()
        info = neu
        if (!automatisch) ergebnis(if (neu == null) tr("Du hast die neueste Version ✅", "You have the latest version ✅") else "")
    }

    val i = info ?: return
    AlertDialog(
        onDismissRequest = { if (fortschritt < 0) info = null },
        title = { Text("⬆️ " + tr("Update verfügbar", "Update available")) },
        text = {
            Column {
                Text("${i.name}\n\n${i.text.take(400)}")
                if (fortschritt >= 0) { LinearProgressIndicator(progress = { fortschritt / 100f }, modifier = Modifier.padding(top = 12.dp)) }
                if (fehler.isNotEmpty()) Text(fehler, color = Farbe.Rot)
            }
        },
        confirmButton = {
            TextButton(enabled = fortschritt < 0, onClick = {
                if (!Updater.darfInstallieren(ctx)) {
                    fehler = tr("Bitte „Apps installieren“ für PlaylistLoader erlauben und nochmal tippen.", "Please allow 'install apps' for PlaylistLoader and tap again.")
                    Updater.erlaubnisOeffnen(ctx)
                } else {
                    fortschritt = 0; fehler = ""
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { Updater.ladeUndInstalliere(ctx, i) { p -> fortschritt = p } }
                            info = null
                        } catch (e: Exception) {
                            fehler = tr("Download fehlgeschlagen", "Download failed") + ": ${e.message}"
                        }
                        fortschritt = -1
                    }
                }
            }) { Text(tr("Jetzt installieren", "Install now")) }
        },
        dismissButton = { TextButton(enabled = fortschritt < 0, onClick = { info = null }) { Text(tr("Später", "Later")) } }
    )
}

