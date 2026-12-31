package de.fgseraser.playlistloader

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.fgseraser.playlistloader.ui.Designs
import de.fgseraser.playlistloader.ui.Farbe
import de.fgseraser.playlistloader.ui.Thema
import de.fgseraser.playlistloader.ui.FlacherKnopf
import de.fgseraser.playlistloader.ui.GrosserKnopf
import de.fgseraser.playlistloader.ui.Karte
import de.fgseraser.playlistloader.ui.Klein
import de.fgseraser.playlistloader.ui.Titel
import de.fgseraser.playlistloader.ui.Wert
import de.fgseraser.playlistloader.ui.WosTheme
import de.fgseraser.playlistloader.ui.clickableOhneWelle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** PlaylistLoader – von FGSeRaser (https://github.com/FGSeRaser) */
class MainActivity : ComponentActivity() {
    private var geteilt by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        geteilt = linkAus(intent)
        setContent { WosTheme { Hauptfenster(geteilt) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        linkAus(intent).takeIf { it.isNotEmpty() }?.let { geteilt = it }
    }

    /** Link aus „Teilen“ (YouTube-App) holen. */
    private fun linkAus(i: Intent?): String =
        if (i?.action == Intent.ACTION_SEND) Regex("https?://\\S+").find(i.getStringExtra(Intent.EXTRA_TEXT) ?: "")?.value ?: "" else ""
}

private fun prefs(ctx: Context) = ctx.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Hauptfenster(geteilt: String) {
    var seite by rememberSaveable { mutableIntStateOf(0) }
    var player by rememberSaveable { mutableStateOf(false) }
    val anzahl by Abspieler.anzahl.collectAsState()
    val laeuft by Warteschlange.laeuft.collectAsState()
    LaunchedEffect(geteilt) { if (geteilt.isNotEmpty()) { seite = 0; player = false } }
    LaunchedEffect(anzahl) { if (anzahl == 0) player = false }
    Scaffold(
        containerColor = Farbe.Hintergrund,
        topBar = {
            if (!player) TopAppBar(
                title = {
                    Column {
                        Text("📥 PlaylistLoader", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Farbe.EisHell)
                        Text("v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE} · ${tr("von", "by")} ${App.AUTOR}", fontSize = 11.sp, color = Farbe.Grau)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Farbe.Hintergrund)
            )
        },
        bottomBar = {
            Column {
                if (anzahl > 0 && !player) MiniPlayer { player = true }
                NavigationBar(containerColor = Farbe.Karte) {
                    val farben = NavigationBarItemDefaults.colors(
                        indicatorColor = Farbe.KarteHell, selectedTextColor = Farbe.EisHell, unselectedTextColor = Farbe.Grau
                    )
                    NavigationBarItem(seite == 0 && !player, { seite = 0; player = false },
                        icon = { Text(if (laeuft) "⏬" else "⬇️", fontSize = 20.sp) }, label = { Text(tr("Laden", "Download")) }, colors = farben)
                    NavigationBarItem(seite == 1 || player, { seite = 1; player = false },
                        icon = { Text("🎧", fontSize = 20.sp) }, label = { Text(tr("Hören", "Listen")) }, colors = farben)
                    NavigationBarItem(seite == 2 && !player, { seite = 2; player = false },
                        icon = { Text("⚙️", fontSize = 20.sp) }, label = { Text(tr("Einstellungen", "Settings")) }, colors = farben)
                }
            }
        }
    ) { abstand ->
        Box(Modifier.padding(abstand).fillMaxSize()) {
            when {
                player -> PlayerSeite { player = false }
                seite == 1 -> HoerenSeite()
                seite == 2 -> Einstellungen()
                else -> Laden(geteilt)
            }
        }
    }
    UpdateDialog(automatisch = true)
    LoeschAnfrage()
}

@Composable
private fun Laden(geteilt: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf(prefs(ctx).getString("url", "") ?: "") }
    var format by remember { mutableStateOf(if (prefs(ctx).getString("format", "MP3") == "VIDEO") Format.VIDEO else Format.MP3) }
    var liest by remember { mutableStateOf(false) }
    var suche by remember { mutableStateOf("") }
    var offen by remember { mutableStateOf(setOf<String>()) }
    var verschiebe by remember { mutableStateOf<Eintrag?>(null) }
    var umbenennen by remember { mutableStateOf<String?>(null) }
    val zustand by Lader.zustand.collectAsState()
    val version by Lader.version.collectAsState()
    val meldung by Lader.meldung.collectAsState()
    val laeuft by Warteschlange.laeuft.collectAsState()
    val gesamt by Warteschlange.gesamt.collectAsState()
    val erledigt by Warteschlange.erledigt.collectAsState()
    val uebersprungen by Warteschlange.uebersprungen.collectAsState()
    val plaetze by Warteschlange.plaetze.collectAsState()
    val fehler by Warteschlange.fehler.collectAsState()
    val log by Warteschlange.log.collectAsState()
    val pauseBis by Warteschlange.pauseBis.collectAsState()
    val jsBereit by Lader.jsBereit.collectAsState()
    var fehlerOffen by remember { mutableStateOf(false) }
    val playlists by Playlists.liste.collectAsState()
    Geladen.anzahl.collectAsState().value
    val anfrage = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    LaunchedEffect(geteilt) { if (geteilt.isNotEmpty()) url = geteilt }

    /** Playlist lesen. [nurNeue] = danach nur auswählen, was noch nicht geladen ist. */
    fun lesen(link: String = url, nurNeue: Boolean = false) {
        if (link.isBlank()) return
        url = link
        prefs(ctx).edit().putString("url", link).apply()
        liest = true
        scope.launch {
            try {
                val (titel, videos) = withContext(Dispatchers.IO) {
                    if (Lader.zustand.value != Lader.Zustand.BEREIT) Lader.init(ctx.applicationContext)
                    Lader.lesePlaylist(link)
                }
                Auswahl.setze(titel, videos)
                if (Playlists.istPlaylist(link)) Playlists.merke(link, titel, videos.size)
                val neu = videos.count { !Geladen.hat(format, it.id) }
                if (nurNeue) Auswahl.nurNeue(format)
                Toast.makeText(ctx, tr("${videos.size} Videos gelesen · $neu neu", "${videos.size} videos read · $neu new"), Toast.LENGTH_SHORT).show()
            } catch (e: Throwable) {
                val t = (e.message ?: e.toString()).lines().lastOrNull { it.isNotBlank() } ?: "?"
                Toast.makeText(ctx, tr("Playlist ließ sich nicht lesen", "Could not read the playlist") + ": " + t.take(150), Toast.LENGTH_LONG).show()
            }
            liest = false
        }
    }

    fun starten(liste: List<Auftrag>) {
        if (liste.isEmpty()) { Toast.makeText(ctx, tr("Nichts ausgewählt", "Nothing selected"), Toast.LENGTH_SHORT).show(); return }
        anfrage.launch(rechte())
        prefs(ctx).edit().putString("format", format.name).apply()
        val p = prefs(ctx)
        Warteschlange.starte(ctx.applicationContext, liste, format, p.getBoolean("hoch", false), p.getBoolean("cover", true),
            p.getInt("parallel", 2), p.getBoolean("laut", false))
    }

    val reihen = Auswahl.reihen()
    val einzelne = Auswahl.einzelne()
    val filter = suche.trim().lowercase()
    fun passt(e: Eintrag) = filter.isEmpty() || e.video.titel.lowercase().contains(filter) || (e.reihe?.lowercase()?.contains(filter) ?: false)

    LazyColumn(Modifier.fillMaxWidth()) {
        // ---- Link + Format ----
        item {
            Karte(akzent = Farbe.Eis) {
                Titel(tr("Playlist-Link", "Playlist link"), "🔗")
                OutlinedTextField(url, { url = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("https://www.youtube.com/playlist?list=…") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlacherKnopf("📋 " + tr("Einfügen", "Paste"), Modifier.weight(1f)) {
                        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.let { t -> Regex("https?://\\S+").find(t)?.value?.let { url = it } ?: run { url = t.trim() } }
                    }
                    GrosserKnopf(if (liest) "⏳ " + tr("Lese …", "Reading …") else "🔍 " + tr("Playlist lesen", "Read playlist"), Modifier.weight(1.3f), aktiv = !liest && !laeuft && zustand != Lader.Zustand.START) { lesen() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(format == Format.MP3, { format = Format.MP3 }, label = { Text("🎵 MP3") })
                    FilterChip(format == Format.VIDEO, { format = Format.VIDEO }, label = { Text("🎬 Video (MP4)") })
                }
                Klein(when (zustand) {
                    Lader.Zustand.START -> "⏳ " + tr("yt-dlp wird vorbereitet (beim ersten Start ein paar Sekunden) …", "Preparing yt-dlp (a few seconds on first start) …")
                    Lader.Zustand.BEREIT -> "✅ yt-dlp $version" + (if (jsBereit) " · JS ✓" else " · JS ✗") + if (meldung.isNotEmpty()) " · $meldung" else ""
                    Lader.Zustand.FEHLER -> "⚠️ yt-dlp: $meldung"
                })
                Klein(tr("Tipp: In der YouTube-App bei der Playlist auf „Teilen“ → PlaylistLoader. Die Playlist muss öffentlich oder „nicht gelistet“ sein.",
                    "Tip: In the YouTube app tap 'Share' on the playlist → PlaylistLoader. The playlist must be public or unlisted."))
            }
        }

        // ---- Meine Playlists ----
        if (playlists.isNotEmpty()) item {
            Karte(akzent = Farbe.Feuer) {
                Titel(tr("Meine Playlists", "My playlists"), "📌")
                playlists.forEach { pl ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(pl.titel.ifEmpty { "Playlist" }, color = Farbe.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Klein("${pl.anzahl} Videos · " + datum(pl.zeit))
                        }
                        TextButton(onClick = { lesen(pl.url, nurNeue = true) }, enabled = !liest && !laeuft && zustand == Lader.Zustand.BEREIT) {
                            Text("🔄 " + tr("Neue", "New"), color = Farbe.EisHell)
                        }
                        TextButton(onClick = { Playlists.entferne(pl.url) }) { Text("✕", color = Farbe.Grau) }
                    }
                }
                Klein(tr("🔄 liest die Playlist neu und wählt nur aus, was noch nicht geladen ist – neue Folgen landen automatisch im richtigen Buch, deine Änderungen bleiben.",
                    "🔄 re-reads the playlist and selects only what isn't downloaded yet – new episodes go into the right book, your changes are kept."))
            }
        }

        // ---- Fortschritt ----
        if (laeuft || log.isNotEmpty()) item {
            Karte(akzent = if (laeuft) Farbe.Feuer else Farbe.Gruen) {
                Titel(if (laeuft) tr("Lade $erledigt von $gesamt", "Downloading $erledigt of $gesamt") else tr("Fertig: $erledigt von $gesamt", "Done: $erledigt of $gesamt"), if (laeuft) "⬇️" else "✅")
                if (laeuft) {
                    LinearProgressIndicator(progress = { if (gesamt > 0) erledigt / gesamt.toFloat() else 0f }, modifier = Modifier.fillMaxWidth())
                    val neuGeladen = erledigt - uebersprungen
                    val rest = gesamt - erledigt
                    if (neuGeladen > 0 && rest > 0) {
                        val eta = (System.currentTimeMillis() - Warteschlange.startZeit) / neuGeladen * rest
                        Klein("⏱ " + tr("noch ca. ", "about ") + stunden(eta) + tr("", " left") + if (uebersprungen > 0) " · ⏭ $uebersprungen " + tr("schon da", "already there") else "", Farbe.Text)
                    }
                    if (pauseBis > System.currentTimeMillis()) Klein("⏸ " + tr("YouTube bremst gerade – geht um ${uhrzeit(pauseBis)} automatisch weiter (langsamer).",
                        "YouTube is throttling – continues automatically at ${uhrzeit(pauseBis)} (slower)."), Farbe.Feuer)
                    plaetze.toSortedMap().values.forEach { (name, p) ->
                        Text("🎧 $name", color = Farbe.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(progress = { p / 100f }, modifier = Modifier.fillMaxWidth(), color = Farbe.Feuer)
                    }
                    GrosserKnopf("⏹ Stopp", Modifier.fillMaxWidth(), farbe = Farbe.Rot) { Warteschlange.stoppe(ctx) }
                    Klein(tr("Läuft im Hintergrund weiter, auch bei ausgeschaltetem Bildschirm.", "Keeps running in the background, even with the screen off."))
                } else {
                    Klein("📂 " + tr("Gespeichert in", "Saved in") + " ${if (Warteschlange.format == Format.MP3) tr("Musik", "Music") else tr("Filme", "Movies")}/${Lader.HAUPTORDNER}" +
                        if (Warteschlange.format == Format.MP3) tr(" – zum Anhören unten auf 🎧 Hören", " – tap 🎧 Listen below to play") else "", Farbe.Text)
                    if (fehler.isNotEmpty()) GrosserKnopf("🔁 " + tr("${fehler.size} Fehlgeschlagene nochmal", "Retry ${fehler.size} failed"), Modifier.fillMaxWidth(), farbe = Farbe.Feuer) {
                        starten(fehler.map { it.first })
                    }
                }
                if (fehler.isNotEmpty()) {
                    fehler.takeLast(3).forEach { (a, f) -> Klein("${f.art.symbol} ${a.video.titel}\n    " + f.text, Farbe.Rot) }
                    FlacherKnopf("🔎 " + tr("Alle ${fehler.size} Fehler ansehen", "View all ${fehler.size} errors"), Modifier.fillMaxWidth()) { fehlerOffen = true }
                }
                log.takeLast(6).reversed().forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Farbe.Grau, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }

        // ---- Übersicht ----
        if (Auswahl.eintraege.isNotEmpty()) {
            item {
                val ausgewaehlt = Auswahl.eintraege.count { it.an }
                val neu = Auswahl.eintraege.count { !Geladen.hat(format, it.video.id) }
                Karte(akzent = Farbe.Feuer) {
                    Titel(Auswahl.playlistTitel.ifEmpty { "Playlist" }, "📚")
                    Wert(tr("Videos", "Videos"), "${Auswahl.eintraege.size}")
                    Wert(tr("Erkannte Bücher/Reihen", "Detected books/series"), "${reihen.size} (${reihen.sumOf { it.second.size }} " + tr("Folgen", "episodes") + ")", Farbe.Feuer)
                    Wert(tr("Einzelne Videos", "Single videos"), "${einzelne.size}")
                    Wert(tr("Neu (noch nicht als ${format.name} geladen)", "New (not yet downloaded as ${format.name})"), "$neu", Farbe.Gruen)
                    val doppelt = Auswahl.doppelte
                    if (doppelt > 0) {
                        Wert("⧉ " + tr("Doppelte (abgewählt)", "Duplicates (unticked)"), "$doppelt", Farbe.Feuer)
                        Klein(tr("Gleiches Buch + gleiche Folge oder gleicher Titel kommt mehrmals vor – nur das erste wird geladen. Anhaken, wenn du doch beide willst.",
                            "Same book + episode or same title appears more than once – only the first is downloaded. Tick it if you want both."))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlacherKnopf(tr("Alle", "All"), Modifier.weight(1f)) { Auswahl.alle(true) }
                        FlacherKnopf(tr("Keine", "None"), Modifier.weight(1f)) { Auswahl.alle(false) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlacherKnopf("📚 " + tr("Nur Bücher", "Books only"), Modifier.weight(1f)) { Auswahl.alle(true, nurReihen = true) }
                        FlacherKnopf("✨ " + tr("Nur neue", "New only"), Modifier.weight(1f)) { Auswahl.nurNeue(format) }
                    }
                    OutlinedTextField(suche, { suche = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("🔎 " + tr("Suchen", "Search")) })
                    GrosserKnopf("⬇️ " + tr("$ausgewaehlt herunterladen", "Download $ausgewaehlt") + " (${if (format == Format.MP3) "MP3" else "MP4"})", Modifier.fillMaxWidth(), aktiv = !laeuft && ausgewaehlt > 0) {
                        starten(Auswahl.auftraege())
                    }
                    Klein(tr("Jedes Buch kommt in EINEN Ordner, die Folgen heißen „01 - …“, „02 - …“. Einzelne Videos landen direkt im Hauptordner. Antippen = in ein anderes Buch verschieben. ✓ = schon geladen.",
                        "Each book goes into ONE folder, episodes are named '01 - …', '02 - …'. Single videos go straight into the main folder. Tap = move to another book. ✓ = already downloaded."))
                }
            }

            // ---- Bücher / Reihen ----
            items(reihen.filter { (r, l) -> filter.isEmpty() || r.lowercase().contains(filter) || l.any(::passt) }, key = { "r:" + it.first }) { (reihe, folgen) ->
                val auf = reihe in offen || filter.isNotEmpty()
                val an = folgen.count { it.an }
                val schonDa = folgen.count { Geladen.hat(format, it.video.id) }
                val doppeltHier = folgen.count { it.doppelt }
                Karte {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = an == folgen.size, onCheckedChange = { c -> folgen.forEach { e -> Auswahl.aendere(e.video.id) { it.copy(an = c) } } },
                            colors = CheckboxDefaults.colors(checkedColor = Farbe.Eis))
                        Column(Modifier.weight(1f).clickableOhneWelle { offen = if (reihe in offen) offen - reihe else offen + reihe }) {
                            Text("📁 $reihe", fontWeight = FontWeight.Bold, color = Farbe.EisHell, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Klein("${folgen.size} " + tr("Folgen", "episodes") + " · $an " + tr("ausgewählt", "selected") + (if (schonDa > 0) " · ✓ $schonDa" else "") +
                                if (doppeltHier > 0) " · ⧉ $doppeltHier " + tr("doppelt", "duplicate") else "")
                        }
                        TextButton(onClick = { umbenennen = reihe }) { Text("✏️") }
                        TextButton(onClick = { offen = if (reihe in offen) offen - reihe else offen + reihe }) { Text(if (auf) "▲" else "▼") }
                    }
                    if (auf) folgen.filter(::passt).forEach { e -> Zeile(e, format) { verschiebe = e } }
                }
            }

            // ---- Einzelne ----
            val sichtbar = einzelne.filter(::passt)
            if (sichtbar.isNotEmpty()) item {
                Text("🎵 " + tr("Einzelne Videos (Hauptordner)", "Single videos (main folder)") + " · ${sichtbar.size}", fontWeight = FontWeight.Bold,
                    color = Farbe.EisHell, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            }
            items(sichtbar, key = { "e:" + it.video.id }) { e ->
                Box(Modifier.padding(horizontal = 10.dp)) { Zeile(e, format) { verschiebe = e } }
            }
        }
        item { Spacer(Modifier.size(40.dp)) }
    }

    if (fehlerOffen) FehlerDialog(fehler, laeuft, { fehlerOffen = false }) { fehlerOffen = false; starten(fehler.map { it.first }) }
    verschiebe?.let { e -> Verschieben(e, reihen.map { it.first }) { verschiebe = null } }
    umbenennen?.let { alt ->
        var neu by remember(alt) { mutableStateOf(alt) }
        AlertDialog(
            onDismissRequest = { umbenennen = null },
            title = { Text("✏️ " + tr("Ordner umbenennen", "Rename folder")) },
            text = { OutlinedTextField(neu, { neu = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { Auswahl.umbenennen(alt, neu); umbenennen = null }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { umbenennen = null }) { Text(tr("Abbrechen", "Cancel")) } }
        )
    }
}

private fun uhrzeit(ms: Long): String = SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(ms))

/** Alle Fehler mit Erklärung und Original-Meldung – zum Kopieren und Weitergeben. */
@Composable
private fun FehlerDialog(fehler: List<Pair<Auftrag, Fehler>>, laeuft: Boolean, zu: () -> Unit, nochmal: () -> Unit) {
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = zu,
        title = { Text("⚠️ " + tr("${fehler.size} Fehler", "${fehler.size} errors"), fontWeight = FontWeight.Bold) },
        text = {
            LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(fehler) { (a, f) ->
                    Column(Modifier.fillMaxWidth().background(Farbe.KarteHell, RoundedCornerShape(12.dp)).padding(10.dp)) {
                        Text("${f.art.symbol} ${a.video.titel}", fontWeight = FontWeight.Bold, color = Farbe.Text, fontSize = 14.sp)
                        Text(f.text, color = Farbe.EisHell, fontSize = 13.sp)
                        if (f.roh.isNotEmpty()) Text(f.roh, color = Farbe.Grau, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = {
                    val bericht = buildString {
                        append("PlaylistLoader ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · yt-dlp ${Lader.version.value} · JS ${if (Lader.jsBereit.value) "ok" else "fehlt"} · Android ${Build.VERSION.SDK_INT}\n")
                        fehler.forEach { (a, f) -> append("\n• ${a.video.titel} (${a.video.id})\n  ${f.art.name}: ${f.roh}\n") }
                    }
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("PlaylistLoader Fehler", bericht))
                    Toast.makeText(ctx, tr("Kopiert – kannst du mir schicken", "Copied"), Toast.LENGTH_SHORT).show()
                }) { Text("📋 " + tr("Kopieren", "Copy")) }
                if (!laeuft) TextButton(onClick = nochmal) { Text("🔁 " + tr("Nochmal", "Retry")) }
            }
        },
        dismissButton = { TextButton(onClick = zu) { Text(tr("Schließen", "Close")) } }
    )
}

private fun datum(ms: Long): String = if (ms <= 0) "" else SimpleDateFormat("dd.MM. HH:mm", Locale.GERMANY).format(Date(ms))

@Composable
private fun Zeile(e: Eintrag, format: Format, antippen: () -> Unit) {
    val schonDa = Geladen.hat(format, e.video.id)
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = e.an, onCheckedChange = { c -> Auswahl.aendere(e.video.id) { it.copy(an = c) } }, colors = CheckboxDefaults.colors(checkedColor = Farbe.Eis))
        if (e.folge != null) Text(e.folge.toString().padStart(2, '0'), color = Farbe.Feuer, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.width(34.dp))
        Text(e.video.titel, color = if (schonDa) Farbe.Grau else Farbe.Text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickableOhneWelle(antippen).padding(vertical = 6.dp))
        if (e.doppelt) Text("⧉ " + tr("doppelt", "dup."), color = Farbe.Feuer, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
        if (schonDa) Text("✓", color = Farbe.Gruen, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
    }
}

/** Video in ein anderes Buch schieben, neues Buch anlegen oder in den Hauptordner. */
@Composable
private fun Verschieben(e: Eintrag, reihen: List<String>, fertig: () -> Unit) {
    var neu by remember { mutableStateOf("") }
    var folge by remember { mutableStateOf(e.folge?.toString() ?: "") }
    AlertDialog(
        onDismissRequest = fertig,
        title = { Text(e.video.titel, fontSize = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(folge, { folge = it.filter { c -> c.isDigit() }.take(4) }, label = { Text(tr("Folge-Nummer", "Episode number")) },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Klein(tr("In welchen Ordner?", "Which folder?"))
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    item {
                        Text("🎵 " + tr("Hauptordner (einzeln)", "Main folder (single)"), color = Farbe.Text, modifier = Modifier.fillMaxWidth()
                            .clickableOhneWelle { Auswahl.zuordne(e.video.id, null, folge.toIntOrNull()); fertig() }.padding(8.dp))
                    }
                    items(reihen) { r ->
                        Text("📁 $r", color = if (r == e.reihe) Farbe.Feuer else Farbe.Text, modifier = Modifier.fillMaxWidth()
                            .clickableOhneWelle { Auswahl.zuordne(e.video.id, r, folge.toIntOrNull()); fertig() }.padding(8.dp))
                    }
                }
                OutlinedTextField(neu, { neu = it }, singleLine = true, label = { Text("➕ " + tr("Neues Buch / neuer Ordner", "New book / folder")) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val r = neu.trim().ifEmpty { e.reihe }
                Auswahl.zuordne(e.video.id, r, folge.toIntOrNull())
                fertig()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = fertig) { Text(tr("Abbrechen", "Cancel")) } }
    )
}

@Composable
private fun Einstellungen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pruefen by remember { mutableIntStateOf(0) }
    var ytdlpText by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Karte {
                Titel(tr("Sprache", "Language"), "🌍")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GrosserKnopf("🇩🇪 Deutsch", Modifier.weight(1f), farbe = if (Sprache.deutsch) Farbe.Eis else Farbe.KarteHell) { Sprache.setze(ctx, true) }
                    GrosserKnopf("🇬🇧 English", Modifier.weight(1f), farbe = if (!Sprache.deutsch) Farbe.Eis else Farbe.KarteHell) { Sprache.setze(ctx, false) }
                }
            }
        }
        item {
            Karte(akzent = Farbe.Eis) {
                Titel("Design", "🎨")
                Designs.alle.chunked(2).forEach { paar ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        paar.forEach { t -> DesignKachel(t, Modifier.weight(1f)) { Designs.setze(ctx, t) } }
                        if (paar.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            Karte {
                Titel(tr("Qualität", "Quality"), "🎚")
                Schalter(tr("Hohe Qualität (MP3 beste Qualität, Video 1080p)", "High quality (best MP3, 1080p video)"), prefs(ctx).getBoolean("hoch", false)) { prefs(ctx).edit().putBoolean("hoch", it).apply() }
                Klein(tr("Aus = kleinere Dateien (MP3 ca. 130 kbit/s, Video 720p) – fürs Vorlesen völlig genug.", "Off = smaller files (MP3 ~130 kbit/s, video 720p) – plenty for spoken word."))
                Schalter(tr("Vorschaubild als Cover in die MP3", "Thumbnail as cover in the MP3"), prefs(ctx).getBoolean("cover", true)) { prefs(ctx).edit().putBoolean("cover", it).apply() }
                Schalter("🔊 " + tr("Lautstärke angleichen (MP3)", "Normalize volume (MP3)"), prefs(ctx).getBoolean("laut", false)) { prefs(ctx).edit().putBoolean("laut", it).apply() }
                Klein(tr("Leise und laute Aufnahmen klingen danach gleich laut – ideal fürs Vorlesen. Dauert pro Folge etwas länger.",
                    "Quiet and loud recordings end up equally loud – great for read-aloud books. Takes a bit longer per episode."))
            }
        }
        item {
            var parallel by remember { mutableIntStateOf(prefs(ctx).getInt("parallel", 2)) }
            Karte(akzent = Farbe.Feuer) {
                Titel(tr("Gleichzeitig laden", "Parallel downloads"), "⚡")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..LadeDienst.MAX).forEach { n ->
                        FilterChip(parallel == n, { parallel = n; prefs(ctx).edit().putInt("parallel", n).apply() },
                            label = { Text(if (n == 1) "1" else "$n×") }, modifier = Modifier.weight(1f))
                    }
                }
                Klein(tr("Mehr = schneller durch die Playlist. Bei 3–4 kann YouTube manchmal bremsen – dann wieder auf 2.",
                    "More = faster through the playlist. At 3–4 YouTube may throttle sometimes – then go back to 2."))
            }
        }
        item {
            Karte(akzent = Farbe.Eis) {
                Titel("Updates", "⬆️")
                Wert(tr("App", "App"), "v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}")
                Wert("yt-dlp", Lader.version.collectAsState().value.ifEmpty { "…" })
                Schalter(tr("Beim Start nach App-Updates schauen", "Check for app updates on start"), prefs(ctx).getBoolean("auto_update", true)) { prefs(ctx).edit().putBoolean("auto_update", it).apply() }
                GrosserKnopf("🔄 " + tr("App-Update suchen", "Check app update"), Modifier.fillMaxWidth()) { pruefen++ }
                FlacherKnopf("🛠 " + tr("yt-dlp aktualisieren (wenn YouTube zickt)", "Update yt-dlp (if YouTube acts up)"), Modifier.fillMaxWidth()) {
                    ytdlpText = "⏳"
                    scope.launch { ytdlpText = withContext(Dispatchers.IO) { Lader.aktualisiere(ctx.applicationContext) } }
                }
                if (ytdlpText.isNotEmpty()) Klein(ytdlpText, Farbe.Text)
            }
        }
        item {
            Karte {
                Titel(tr("Über die App", "About"), "📥")
                Klein(tr("PlaylistLoader – lädt deine YouTube-Playlists als MP3 oder Video, sortiert Bücher mit mehreren Folgen in eigene Ordner und spielt sie mit eingebautem Hörbuch-Player ab. Gemacht von FGSeRaser.",
                    "PlaylistLoader – downloads your YouTube playlists as MP3 or video, sorts multi-part books into their own folders and plays them in the built-in audiobook player. Made by FGSeRaser."), Farbe.Text)
                FlacherKnopf("👤 github.com/FGSeRaser", Modifier.fillMaxWidth()) {
                    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(App.GITHUB)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                Klein(tr("Nur für eigene Videos oder Inhalte, die du speichern darfst. Nutzt yt-dlp und ffmpeg (Open Source).",
                    "Only for your own videos or content you may save. Uses yt-dlp and ffmpeg (open source)."))
            }
            Spacer(Modifier.size(30.dp))
        }
    }
    UpdateDialog(automatisch = false, manuell = pruefen) { t -> if (t.isNotEmpty()) Toast.makeText(ctx, t, Toast.LENGTH_SHORT).show() }
}

/** Vorschau-Kachel für ein Design: Hintergrund, Karte und die zwei Akzentfarben. */
@Composable
private fun DesignKachel(t: Thema, modifier: Modifier, waehlen: () -> Unit) {
    val aktiv = Designs.aktuell.id == t.id
    val form = RoundedCornerShape(14.dp)
    Column(
        modifier.background(Color(t.hintergrund), form)
            .border(if (aktiv) 3.dp else 1.dp, if (aktiv) Color(t.akzent) else Color(t.grau).copy(alpha = 0.4f), form)
            .clickableOhneWelle(waehlen).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(22.dp).background(Color(t.akzent), CircleShape))
            Box(Modifier.size(22.dp).background(Color(t.zweit), CircleShape))
            Box(Modifier.weight(1f).height(22.dp).background(Color(t.karteHell), RoundedCornerShape(6.dp)))
        }
        Text((if (aktiv) "✓ " else "") + t.name(), color = Color(t.text), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
private fun Schalter(text: String, wert: Boolean, setze: (Boolean) -> Unit) {
    var an by remember { mutableStateOf(wert) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Farbe.Text, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(an, { an = it; setze(it) })
    }
}
