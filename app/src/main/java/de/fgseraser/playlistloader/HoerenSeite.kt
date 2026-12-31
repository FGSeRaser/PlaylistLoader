package de.fgseraser.playlistloader

import android.Manifest
import android.app.Activity
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.compose.material3.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import de.fgseraser.playlistloader.ui.Farbe
import de.fgseraser.playlistloader.ui.FlacherKnopf
import de.fgseraser.playlistloader.ui.GrosserKnopf
import de.fgseraser.playlistloader.ui.Karte
import de.fgseraser.playlistloader.ui.Klein
import de.fgseraser.playlistloader.ui.Titel
import de.fgseraser.playlistloader.ui.clickableOhneWelle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

// ---------------------------------------------------------------------------------------------
//  🎧 Hören: Bibliothek, Buch-Ansicht, Player und Mini-Player – von FGSeRaser
// ---------------------------------------------------------------------------------------------

/** 1:05:09 bzw. 5:09 */
fun zeit(ms: Long): String {
    val s = ms.coerceAtLeast(0L) / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sek = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sek) else "%d:%02d".format(m, sek)
}

/** „3 h 20 min“ */
fun stunden(ms: Long): String {
    val min = ms / 60_000
    return when {
        min < 1 -> "< 1 min"
        min >= 60 -> "${min / 60} h ${min % 60} min"
        else -> "$min min"
    }
}

/** Darf die App auch Dateien sehen, die sie nicht selbst angelegt hat (z. B. nach Neuinstallation)? */
fun hatLeserecht(ctx: Context): Boolean = ContextCompat.checkSelfPermission(
    ctx, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
) == PackageManager.PERMISSION_GRANTED

/** Alle Berechtigungen, die die App braucht (Lesen + Benachrichtigung). */
fun rechte(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.POST_NOTIFICATIONS)
    else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

/** Cover aus der MP3 (eingebettetes Vorschaubild), zwischengespeichert. */
object Cover {
    private val cache = LruCache<String, ImageBitmap>(80)
    private val fehlt = ConcurrentHashMap.newKeySet<String>()

    fun hole(ctx: Context, uri: Uri, px: Int): ImageBitmap? {
        val k = "$uri@$px"
        cache.get(k)?.let { return it }
        if (fehlt.contains(k)) return null
        return try {
            ctx.contentResolver.loadThumbnail(uri, Size(px, px), null).asImageBitmap().also { cache.put(k, it) }
        } catch (_: Throwable) {
            fehlt.add(k)
            null
        }
    }
}

@Composable
fun CoverBild(uri: Uri?, groesse: Dp, platzhalter: String, ecke: Dp = 14.dp) {
    val ctx = LocalContext.current
    val px = if (groesse > 120.dp) 720 else 240
    val bild by produceState<ImageBitmap?>(null, uri, px) {
        value = if (uri == null) null else withContext(Dispatchers.IO) { Cover.hole(ctx.applicationContext, uri, px) }
    }
    Box(
        Modifier.size(groesse).clip(RoundedCornerShape(ecke))
            .background(Brush.linearGradient(listOf(Farbe.Eis, Farbe.Feuer))),
        contentAlignment = Alignment.Center
    ) {
        val b = bild
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Text(platzhalter, fontSize = (groesse.value * 0.4f).sp)
    }
}

@Composable
private fun Kachel(zahl: String, text: String, modifier: Modifier) {
    Column(modifier.background(Farbe.Hintergrund.copy(alpha = 0.55f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(zahl, color = Farbe.Feuer, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1)
        Text(text, color = Farbe.Grau, fontSize = 12.sp)
    }
}

/** Die Hören-Seite: Weiterhören, Statistik, alle Bücher. */
@Composable
fun HoerenSeite() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val buecher by Bibliothek.buecher.collectAsState()
    val laedt by Bibliothek.laedt.collectAsState()
    val laeuft by Warteschlange.laeuft.collectAsState()
    val laufend by Abspieler.buchPfad.collectAsState()
    Hoerstand.aenderung.collectAsState().value
    var offen by rememberSaveable { mutableStateOf<String?>(null) }
    var suche by remember { mutableStateOf("") }
    var recht by remember { mutableStateOf(hatLeserecht(ctx)) }
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        recht = hatLeserecht(ctx)
        scope.launch(Dispatchers.IO) { Bibliothek.lade(ctx.applicationContext) }
    }
    LaunchedEffect(laeuft) { if (!laeuft) withContext(Dispatchers.IO) { Bibliothek.lade(ctx.applicationContext) } }
    BackHandler(enabled = offen != null) { offen = null }

    val buch = offen?.let { p -> buecher.firstOrNull { it.pfad == p } }
    if (buch != null) {
        BuchSeite(buch) { offen = null }
        return
    }

    val alleFolgen = buecher.flatMap { it.folgen }
    val gehoert = alleFolgen.filter { Hoerstand.gehoert(it.schluessel) }
    val weiterPfad = laufend.ifEmpty { Hoerstand.zuletzt ?: "" }
    val weiter = buecher.firstOrNull { it.pfad == weiterPfad }
    val filter = suche.trim().lowercase()
    val sichtbar = if (filter.isEmpty()) buecher else buecher.filter { b -> b.name.lowercase().contains(filter) || b.folgen.any { it.titel.lowercase().contains(filter) } }

    LazyColumn(Modifier.fillMaxWidth()) {
        if (weiter != null) item {
            val st = Hoerstand.stand(weiter.pfad)
            val fi = weiter.folgen.indexOfFirst { it.schluessel == st?.first }
            val f = weiter.folgen.getOrNull(fi)
            Karte(akzent = Farbe.Feuer) {
                Titel(tr("Weiterhören", "Continue listening"), "🎧")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverBild(weiter.folgen.firstOrNull()?.uri, 78.dp, if (weiter.einzeln) "🎵" else "📖")
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(weiter.name, fontWeight = FontWeight.Bold, color = Farbe.EisHell, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (f != null && st != null) {
                            Klein(tr("Folge ${fi + 1} von ${weiter.folgen.size}", "Episode ${fi + 1} of ${weiter.folgen.size}") + " · " + zeit(st.second) + " / " + zeit(f.dauer), Farbe.Text)
                            Text(f.titel, color = Farbe.Grau, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                GrosserKnopf("▶  " + tr("Weiterhören", "Continue"), Modifier.fillMaxWidth()) { Abspieler.spiele(ctx, weiter) }
            }
        }

        item {
            Karte {
                Titel(tr("Deine Hörbücher", "Your audiobooks"), "📊")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kachel("${buecher.count { !it.einzeln }}", tr("Bücher", "Books"), Modifier.weight(1f))
                    Kachel("${alleFolgen.size}", tr("Folgen", "Episodes"), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kachel(stunden(alleFolgen.sumOf { it.dauer }), tr("Hörzeit gesamt", "Total time"), Modifier.weight(1f))
                    Kachel(if (alleFolgen.isEmpty()) "0 %" else "${gehoert.size * 100 / alleFolgen.size} %", tr("schon gehört", "listened"), Modifier.weight(1f))
                }
                if (laedt) Klein("⏳ " + tr("Lese Bibliothek …", "Reading library …"))
            }
        }

        if (!recht) item {
            Karte {
                Klein(tr("Die App sieht gerade nur Dateien, die sie selbst geladen hat. Erlaube den Zugriff, damit auch ältere Downloads (z. B. von vor einer Neuinstallation) auftauchen.",
                    "The app only sees files it downloaded itself. Allow access so older downloads (e.g. from before a reinstall) show up too."))
                FlacherKnopf("🔓 " + tr("Ältere Downloads auch anzeigen", "Show older downloads too"), Modifier.fillMaxWidth()) { anfrage.launch(rechte()) }
            }
        }

        if (buecher.size > 5) item {
            OutlinedTextField(suche, { suche = it }, singleLine = true, label = { Text("🔎 " + tr("Buch oder Folge suchen", "Search book or episode")) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp))
        }

        if (buecher.isEmpty() && !laedt) item {
            Karte {
                Titel(tr("Noch leer", "Still empty"), "📭")
                Klein(tr("Lade unter ⬇️ Laden eine Playlist als 🎵 MP3 – danach stehen deine Bücher hier, mit Cover, Fortschritt und Player.",
                    "Download a playlist as 🎵 MP3 under ⬇️ Download – your books will show up here with cover, progress and player."))
            }
        }

        items(sichtbar, key = { it.pfad }) { b ->
            BuchKarte(b, b.pfad == laufend, { offen = b.pfad }) { Abspieler.spiele(ctx, b) }
        }
        item { Spacer(Modifier.size(30.dp)) }
    }
}

@Composable
private fun BuchKarte(b: Buch, laeuftGerade: Boolean, oeffnen: () -> Unit, abspielen: () -> Unit) {
    val gehoert = b.folgen.count { Hoerstand.gehoert(it.schluessel) }
    Karte(Modifier.clickableOhneWelle(oeffnen), akzent = if (laeuftGerade) Farbe.Eis else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverBild(b.folgen.firstOrNull()?.uri, 62.dp, if (b.einzeln) "🎵" else "📖")
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text((if (laeuftGerade) "🔊 " else "") + b.name, fontWeight = FontWeight.Bold, color = Farbe.EisHell, fontSize = 15.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                Klein("${b.folgen.size} " + tr("Folgen", "episodes") + " · " + stunden(b.dauer) + " · ✅ $gehoert")
                LinearProgressIndicator(
                    progress = { if (b.folgen.isEmpty()) 0f else gehoert / b.folgen.size.toFloat() },
                    modifier = Modifier.fillMaxWidth().height(5.dp), color = Farbe.Gruen, trackColor = Farbe.Hintergrund
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(46.dp).clip(CircleShape).background(Farbe.Eis).clickableOhneWelle(abspielen), contentAlignment = Alignment.Center) {
                Text("▶", color = Farbe.AufAkzent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Ein Buch mit allen Folgen: antippen = ab hier abspielen, ✓ = als gehört markieren. */
@Composable
private fun BuchSeite(b: Buch, zurueck: () -> Unit) {
    val ctx = LocalContext.current
    val laufend by Abspieler.buchPfad.collectAsState()
    val index by Abspieler.index.collectAsState()
    val spielt by Abspieler.spielt.collectAsState()
    Hoerstand.aenderung.collectAsState().value
    val gehoert = b.folgen.count { Hoerstand.gehoert(it.schluessel) }
    val stand = Hoerstand.stand(b.pfad)
    val zfLaeuft by Zusammenfuegen.laeuft.collectAsState()
    val zfBuch by Zusammenfuegen.buch.collectAsState()
    val zfProzent by Zusammenfuegen.prozent.collectAsState()
    val zfMeldung by Zusammenfuegen.meldung.collectAsState()
    var frage by remember { mutableStateOf(false) }
    if (frage) {
        var loeschen by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { frage = false },
            title = { Text("🧩 " + tr("Zu einer Datei zusammenfügen", "Merge into one file")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(tr("Alle ${b.folgen.size} Teile von „${b.name}“ werden zu EINER MP3 (${stunden(b.dauer)}) – ohne Qualitätsverlust, mit einem Kapitel pro Teil und Cover. Deine Hör-Stelle bleibt erhalten.",
                        "All ${b.folgen.size} parts of '${b.name}' become ONE MP3 (${stunden(b.dauer)}) – no quality loss, one chapter per part, with cover. Your listening position is kept."),
                        color = Farbe.Text, fontSize = 14.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Einzelteile danach löschen", "Delete the parts afterwards"), color = Farbe.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Switch(loeschen, { loeschen = it })
                    }
                    Klein(tr("Android fragt vor dem Löschen einmal nach. Kommen später neue Folgen dazu, kannst du einfach nochmal zusammenfügen.",
                        "Android asks once before deleting. If new episodes arrive later, just merge again."))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    frage = false
                    // läuft das Buch gerade? Erst Stelle sichern und anhalten, die Dateien ändern sich gleich
                    AbspielDienst.speichereJetzt()
                    if (AbspielDienst.buch == b.pfad) {
                        AbspielDienst.spieler?.let { it.stop(); it.clearMediaItems() }
                        AbspielDienst.buch = ""
                        Abspieler.buchPfad.value = ""
                    }
                    Zusammenfuegen.starte(ctx, b, loeschen)
                }) { Text("🧩 " + tr("Los", "Go")) }
            },
            dismissButton = { TextButton(onClick = { frage = false }) { Text(tr("Abbrechen", "Cancel")) } }
        )
    }
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Karte(akzent = Farbe.Eis) {
                TextButton(onClick = zurueck) { Text("←  " + tr("Alle Bücher", "All books"), color = Farbe.EisHell) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CoverBild(b.folgen.firstOrNull()?.uri, 112.dp, if (b.einzeln) "🎵" else "📖", 18.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(b.name, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Farbe.EisHell)
                        Klein("${b.folgen.size} " + tr("Folgen", "episodes") + " · " + stunden(b.dauer), Farbe.Text)
                        Klein("✅ $gehoert / ${b.folgen.size} " + tr("gehört", "listened"))
                        LinearProgressIndicator(
                            progress = { if (b.folgen.isEmpty()) 0f else gehoert / b.folgen.size.toFloat() },
                            modifier = Modifier.fillMaxWidth().height(6.dp), color = Farbe.Gruen, trackColor = Farbe.Hintergrund
                        )
                    }
                }
                GrosserKnopf("▶  " + if (stand != null) tr("Weiterhören", "Continue") else tr("Abspielen", "Play"), Modifier.fillMaxWidth()) { Abspieler.spiele(ctx, b) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlacherKnopf("✓ " + tr("Alle gehört", "All listened"), Modifier.weight(1f)) { Hoerstand.markiereAlle(b.folgen.map { it.schluessel }, true) }
                    FlacherKnopf("↺ " + tr("Von vorn", "Start over"), Modifier.weight(1f)) { Hoerstand.zuruecksetzen(b.pfad, b.folgen.map { it.schluessel }) }
                }
                if (!b.einzeln && b.folgen.size >= 2) {
                    if (zfLaeuft && zfBuch == b.pfad) {
                        Klein("🧩 $zfMeldung", Farbe.Text)
                        LinearProgressIndicator(progress = { zfProzent }, modifier = Modifier.fillMaxWidth(), color = Farbe.Feuer)
                    } else {
                        FlacherKnopf("🧩 " + tr("Alle ${b.folgen.size} Teile zu EINER Datei machen", "Merge all ${b.folgen.size} parts into ONE file"), Modifier.fillMaxWidth()) { frage = true }
                        if (zfBuch == b.pfad && zfMeldung.isNotEmpty()) Klein(zfMeldung, if (zfMeldung.startsWith("⚠")) Farbe.Rot else Farbe.Gruen)
                    }
                }
            }
        }
        itemsIndexed(b.folgen, key = { _, f -> f.id }) { i, f ->
            val hier = laufend == b.pfad && index == i
            val fertig = Hoerstand.gehoert(f.schluessel)
            val pausiertBei = if (stand != null && stand.first == f.schluessel && !fertig) stand.second else -1L
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (hier) Farbe.KarteHell else Color.Transparent)
                    .clickableOhneWelle { Abspieler.spiele(ctx, b, i) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    when { hier && spielt -> "🔊"; fertig -> "✅"; else -> "%02d".format(i + 1) },
                    color = Farbe.Feuer, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.width(36.dp)
                )
                Column(Modifier.weight(1f)) {
                    Text(f.titel, color = if (fertig && !hier) Farbe.Grau else Farbe.Text, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (hier) FontWeight.Bold else FontWeight.Normal)
                    Text(zeit(f.dauer) + if (pausiertBei >= 0) "  ·  ⏸ " + zeit(pausiertBei) else "", color = Farbe.Grau, fontSize = 12.sp)
                }
                TextButton(onClick = { Hoerstand.markiere(f.schluessel, !fertig) }) { Text(if (fertig) "↺" else "✓", color = Farbe.EisHell, fontSize = 18.sp) }
            }
        }
        item { Spacer(Modifier.size(30.dp)) }
    }
}

@Composable
private fun RundKnopf(symbol: String, groesse: Dp, voll: Boolean = false, unten: String = "", klick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(groesse).clip(CircleShape).background(if (voll) Farbe.Eis else Farbe.KarteHell).clickableOhneWelle(klick),
            contentAlignment = Alignment.Center
        ) { Text(symbol, fontSize = (groesse.value * 0.42f).sp, color = if (voll) Farbe.AufAkzent else Farbe.EisHell) }
        if (unten.isNotEmpty()) Text(unten, color = Farbe.Grau, fontSize = 11.sp)
    }
}

/** Großer Player: Cover, Zeitleiste, ±30 s, Tempo, Schlaf-Timer, Stille überspringen. */
@Composable
fun PlayerSeite(zuklappen: () -> Unit) {
    val spielt by Abspieler.spielt.collectAsState()
    val titel by Abspieler.titel.collectAsState()
    val buchName by Abspieler.buchName.collectAsState()
    val index by Abspieler.index.collectAsState()
    val anzahl by Abspieler.anzahl.collectAsState()
    val tempo by Abspieler.tempo.collectAsState()
    val stille by Abspieler.stille.collectAsState()
    val uri by Abspieler.uri.collectAsState()
    val fehler by Abspieler.fehler.collectAsState()
    val bis by Schlaf.bis.collectAsState()
    val folgenEnde by Schlaf.folgenEnde.collectAsState()
    var pos by remember { mutableLongStateOf(0L) }
    var dauer by remember { mutableLongStateOf(0L) }
    var jetzt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var zieht by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            AbspielDienst.spieler?.let { pos = it.currentPosition.coerceAtLeast(0L); dauer = it.duration.coerceAtLeast(0L) }
            jetzt = System.currentTimeMillis()
            delay(500)
        }
    }
    BackHandler { zuklappen() }

    LazyColumn(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                TextButton(onClick = zuklappen) { Text("⌄  " + tr("Zuklappen", "Close"), color = Farbe.EisHell) }
            }
        }
        item { CoverBild(uri, 250.dp, "📖", 26.dp) }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(titel.ifEmpty { "–" }, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Farbe.EisHell, textAlign = TextAlign.Center,
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(buchName, color = Farbe.Feuer, fontSize = 14.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (anzahl > 1) Text(tr("Folge ${index + 1} von $anzahl", "Episode ${index + 1} of $anzahl"), color = Farbe.Grau, fontSize = 12.sp)
                if (fehler.isNotEmpty()) Text("⚠️ $fehler", color = Farbe.Rot, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
                val anteil = zieht ?: if (dauer > 0) (pos.toFloat() / dauer).coerceIn(0f, 1f) else 0f
                Slider(
                    value = anteil,
                    onValueChange = { zieht = it },
                    onValueChangeFinished = { zieht?.let { z -> Abspieler.springe((z * dauer).toLong()) }; zieht = null },
                    colors = SliderDefaults.colors(thumbColor = Farbe.Eis, activeTrackColor = Farbe.Eis, inactiveTrackColor = Farbe.KarteHell)
                )
                Row {
                    Text(zeit((anteil * dauer).toLong()), color = Farbe.Grau, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text("-" + zeit(dauer - (anteil * dauer).toLong()), color = Farbe.Grau, fontSize = 12.sp)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                RundKnopf("⏮", 48.dp) { Abspieler.vorige() }
                RundKnopf("⏪", 56.dp, unten = "30 s") { Abspieler.zurueck() }
                RundKnopf(if (spielt) "⏸" else "▶", 80.dp, voll = true) { Abspieler.umschalten() }
                RundKnopf("⏩", 56.dp, unten = "30 s") { Abspieler.vor() }
                RundKnopf("⏭", 48.dp) { Abspieler.naechste() }
            }
        }
        item {
            Karte {
                Titel(tr("Tempo", "Speed") + "  ·  ${"%.2f".format(tempo).trimEnd('0').trimEnd('.', ',')}×", "⚡")
                listOf(0.8f, 1f, 1.2f, 1.5f, 1.75f, 2f).chunked(3).forEach { reihe ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        reihe.forEach { t ->
                            FilterChip(tempo == t, { Abspieler.setzeTempo(t) }, label = { Text("${t}×".replace(".0×", "×")) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("🤫 " + tr("Stille überspringen", "Skip silence"), color = Farbe.Text, fontSize = 14.sp)
                        Klein(tr("Pausen beim Vorlesen werden gekürzt", "Pauses in reading get shortened"))
                    }
                    Switch(stille, { Abspieler.setzeStille(it) })
                }
            }
        }
        item {
            Karte {
                Titel(tr("Schlaf-Timer", "Sleep timer"), "🌙")
                val rest = bis - jetzt
                Klein(when {
                    folgenEnde -> tr("Stoppt am Ende dieser Folge", "Stops at the end of this episode")
                    bis > 0 && rest > 0 -> tr("Stoppt in ", "Stops in ") + zeit(rest) + tr(" (wird sanft leiser)", " (fades out gently)")
                    else -> tr("Aus", "Off")
                }, if (folgenEnde || bis > 0) Farbe.Feuer else Farbe.Grau)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(bis == 0L && !folgenEnde, { Schlaf.aus() }, label = { Text(tr("Aus", "Off")) }, modifier = Modifier.weight(1f))
                    FilterChip(folgenEnde, { Schlaf.amFolgenEnde() }, label = { Text(tr("Folgenende", "End of ep.")) }, modifier = Modifier.weight(1.6f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { m ->
                        FilterChip(false, { Schlaf.minuten(m) }, label = { Text("$m′") }, modifier = Modifier.weight(1f))
                    }
                }
            }
            Spacer(Modifier.size(30.dp))
        }
    }
}

/** Kleiner Player über der Leiste unten – antippen öffnet den großen. */
@Composable
fun MiniPlayer(oeffnen: () -> Unit) {
    val spielt by Abspieler.spielt.collectAsState()
    val titel by Abspieler.titel.collectAsState()
    val buchName by Abspieler.buchName.collectAsState()
    val uri by Abspieler.uri.collectAsState()
    var anteil by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            AbspielDienst.spieler?.let { val d = it.duration; anteil = if (d > 0) (it.currentPosition.toFloat() / d).coerceIn(0f, 1f) else 0f }
            delay(1000)
        }
    }
    Column(Modifier.fillMaxWidth().background(Farbe.KarteHell)) {
        LinearProgressIndicator(progress = { anteil }, modifier = Modifier.fillMaxWidth().height(2.dp), color = Farbe.Eis, trackColor = Farbe.KarteHell)
        Row(Modifier.fillMaxWidth().clickableOhneWelle(oeffnen).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverBild(uri, 44.dp, "🎧", 10.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(titel, color = Farbe.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(buchName, color = Farbe.Grau, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { Abspieler.zurueck() }) { Text("⏪", fontSize = 20.sp) }
            Box(Modifier.size(42.dp).clip(CircleShape).background(Farbe.Eis).clickableOhneWelle { Abspieler.umschalten() }, contentAlignment = Alignment.Center) {
                Text(if (spielt) "⏸" else "▶", color = Farbe.AufAkzent, fontSize = 18.sp)
            }
        }
    }
}

/**
 * Nach dem Zusammenfügen: Einzelteile löschen. Eigene Dateien direkt, fremde (z. B. nach Neuinstallation)
 * über die Android-Nachfrage. Hängt im Hauptfenster, damit es auch klappt, wenn du gerade woanders bist.
 */
@Composable
fun LoeschAnfrage() {
    val ctx = LocalContext.current
    val ergebnis by Zusammenfuegen.fertig.collectAsState()
    val scope = rememberCoroutineScope()
    val nachfrage = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        Toast.makeText(ctx, if (r.resultCode == Activity.RESULT_OK) tr("Einzelteile gelöscht", "Parts deleted") else tr("Einzelteile behalten", "Parts kept"), Toast.LENGTH_SHORT).show()
        scope.launch(Dispatchers.IO) { Bibliothek.lade(ctx.applicationContext) }
    }
    LaunchedEffect(ergebnis) {
        val e = ergebnis ?: return@LaunchedEffect
        Zusammenfuegen.fertig.value = null
        if (!e.loeschen || e.teile.isEmpty()) return@LaunchedEffect
        val uebrig = withContext(Dispatchers.IO) {
            e.teile.filter { u ->
                try { ctx.contentResolver.delete(u, null, null) <= 0 } catch (_: Exception) { true }
            }
        }
        if (uebrig.isNotEmpty() && Build.VERSION.SDK_INT >= 30) {
            try {
                val pi = MediaStore.createDeleteRequest(ctx.contentResolver, uebrig)
                nachfrage.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            } catch (_: Exception) {
                Toast.makeText(ctx, tr("Einzelteile konnten nicht gelöscht werden", "Could not delete the parts"), Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(ctx, if (uebrig.isEmpty()) tr("Einzelteile gelöscht", "Parts deleted")
                else tr("${uebrig.size} Teile konnten nicht gelöscht werden", "${uebrig.size} parts could not be deleted"), Toast.LENGTH_SHORT).show()
        }
        withContext(Dispatchers.IO) { Bibliothek.lade(ctx.applicationContext) }
    }
}
