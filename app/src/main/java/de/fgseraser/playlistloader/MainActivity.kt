package de.fgseraser.playlistloader

import android.Manifest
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
    var einstellungen by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = Farbe.Hintergrund,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("📥 PlaylistLoader", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Farbe.EisHell)
                        Text("v${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE} · ${tr("von", "by")} ${App.AUTOR}", fontSize = 11.sp, color = Farbe.Grau)
                    }
                },
                actions = { TextButton(onClick = { einstellungen = !einstellungen }) { Text(if (einstellungen) "✕" else "⚙️", fontSize = 22.sp) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Farbe.Hintergrund)
            )
        }
    ) { abstand ->
        Box(Modifier.padding(abstand).fillMaxSize()) {
            if (einstellungen) Einstellungen() else Laden(geteilt)
        }
    }
    UpdateDialog(automatisch = true)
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
    val aktuell by Warteschlange.aktuell.collectAsState()
    val prozent by Warteschlange.prozent.collectAsState()
    val fehler by Warteschlange.fehler.collectAsState()
    val log by Warteschlange.log.collectAsState()
    val benachrichtigung = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(geteilt) { if (geteilt.isNotEmpty()) url = geteilt }

    fun lesen() {
        if (url.isBlank()) return
        prefs(ctx).edit().putString("url", url).apply()
        liest = true
        scope.launch {
            try {
                val (titel, videos) = withContext(Dispatchers.IO) {
                    if (Lader.zustand.value != Lader.Zustand.BEREIT) Lader.init(ctx.applicationContext)
                    Lader.lesePlaylist(url)
                }
                Auswahl.setze(titel, videos)
                Toast.makeText(ctx, tr("${videos.size} Videos gelesen", "${videos.size} videos read"), Toast.LENGTH_SHORT).show()
            } catch (e: Throwable) {
                val t = (e.message ?: e.toString()).lines().lastOrNull { it.isNotBlank() } ?: "?"
                Toast.makeText(ctx, tr("Playlist ließ sich nicht lesen", "Could not read the playlist") + ": " + t.take(150), Toast.LENGTH_LONG).show()
            }
            liest = false
        }
    }

    fun starten(liste: List<Auftrag>) {
        if (liste.isEmpty()) { Toast.makeText(ctx, tr("Nichts ausgewählt", "Nothing selected"), Toast.LENGTH_SHORT).show(); return }
        if (Build.VERSION.SDK_INT >= 33) benachrichtigung.launch(Manifest.permission.POST_NOTIFICATIONS)
        prefs(ctx).edit().putString("format", format.name).apply()
        Warteschlange.starte(ctx.applicationContext, liste, format, prefs(ctx).getBoolean("hoch", false), prefs(ctx).getBoolean("cover", true))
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
                    Lader.Zustand.BEREIT -> "✅ yt-dlp $version" + if (meldung.isNotEmpty()) " · $meldung" else ""
                    Lader.Zustand.FEHLER -> "⚠️ yt-dlp: $meldung"
                })
                Klein(tr("Tipp: In der YouTube-App bei der Playlist auf „Teilen“ → PlaylistLoader. Die Playlist muss öffentlich oder „nicht gelistet“ sein.",
                    "Tip: In the YouTube app tap 'Share' on the playlist → PlaylistLoader. The playlist must be public or unlisted."))
            }
        }

        // ---- Fortschritt ----
        if (laeuft || log.isNotEmpty()) item {
            Karte(akzent = if (laeuft) Farbe.Feuer else Farbe.Gruen) {
                Titel(if (laeuft) tr("Lade $erledigt von $gesamt", "Downloading $erledigt of $gesamt") else tr("Fertig: $erledigt von $gesamt", "Done: $erledigt of $gesamt"), if (laeuft) "⬇️" else "✅")
                if (laeuft) {
                    LinearProgressIndicator(progress = { if (gesamt > 0) erledigt / gesamt.toFloat() else 0f }, modifier = Modifier.fillMaxWidth())
                    if (aktuell.isNotEmpty()) {
                        Klein("🎧 $aktuell · ${prozent.toInt()} %", Farbe.Text)
                        LinearProgressIndicator(progress = { prozent / 100f }, modifier = Modifier.fillMaxWidth(), color = Farbe.Feuer)
                    }
                    GrosserKnopf("⏹ Stopp", Modifier.fillMaxWidth(), farbe = Farbe.Rot) { Warteschlange.stoppe(ctx) }
                    Klein(tr("Läuft im Hintergrund weiter, auch bei ausgeschaltetem Bildschirm.", "Keeps running in the background, even with the screen off."))
                } else {
                    Klein("📂 " + tr("Gespeichert in", "Saved in") + " ${if (Warteschlange.format == Format.MP3) tr("Musik", "Music") else tr("Filme", "Movies")}/${Lader.HAUPTORDNER}", Farbe.Text)
                    if (fehler.isNotEmpty()) GrosserKnopf("🔁 " + tr("${fehler.size} Fehlgeschlagene nochmal", "Retry ${fehler.size} failed"), Modifier.fillMaxWidth(), farbe = Farbe.Feuer) {
                        starten(fehler.map { it.first })
                    }
                }
                if (fehler.isNotEmpty()) Klein("⚠️ " + fehler.takeLast(3).joinToString("\n") { "${it.first.video.titel}: ${it.second}" }, Farbe.Rot)
                log.takeLast(6).reversed().forEach { Text(it, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Farbe.Grau, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }

        // ---- Übersicht ----
        if (Auswahl.eintraege.isNotEmpty()) {
            item {
                val ausgewaehlt = Auswahl.eintraege.count { it.an }
                Karte(akzent = Farbe.Feuer) {
                    Titel(Auswahl.playlistTitel.ifEmpty { "Playlist" }, "📚")
                    Wert(tr("Videos", "Videos"), "${Auswahl.eintraege.size}")
                    Wert(tr("Erkannte Bücher/Reihen", "Detected books/series"), "${reihen.size} (${reihen.sumOf { it.second.size }} " + tr("Folgen", "episodes") + ")", Farbe.Feuer)
                    Wert(tr("Einzelne Videos", "Single videos"), "${einzelne.size}")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlacherKnopf(tr("Alle", "All"), Modifier.weight(1f)) { Auswahl.alle(true) }
                        FlacherKnopf(tr("Nur Bücher", "Books only"), Modifier.weight(1.3f)) { Auswahl.alle(true, nurReihen = true) }
                        FlacherKnopf(tr("Keine", "None"), Modifier.weight(1f)) { Auswahl.alle(false) }
                    }
                    OutlinedTextField(suche, { suche = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("🔎 " + tr("Suchen", "Search")) })
                    GrosserKnopf("⬇️ " + tr("$ausgewaehlt herunterladen", "Download $ausgewaehlt") + " (${if (format == Format.MP3) "MP3" else "MP4"})", Modifier.fillMaxWidth(), aktiv = !laeuft && ausgewaehlt > 0) {
                        starten(Auswahl.auftraege())
                    }
                    Klein(tr("Jedes Buch kommt in EINEN Ordner, die Folgen heißen „01 - …“, „02 - …“. Einzelne Videos landen direkt im Hauptordner. Antippen = in ein anderes Buch verschieben.",
                        "Each book goes into ONE folder, episodes are named '01 - …', '02 - …'. Single videos go straight into the main folder. Tap = move to another book."))
                }
            }

            // ---- Bücher / Reihen ----
            items(reihen.filter { (r, l) -> filter.isEmpty() || r.lowercase().contains(filter) || l.any(::passt) }, key = { "r:" + it.first }) { (reihe, folgen) ->
                val auf = reihe in offen || filter.isNotEmpty()
                val an = folgen.count { it.an }
                Karte {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = an == folgen.size, onCheckedChange = { c -> folgen.forEach { e -> Auswahl.aendere(e.video.id) { it.copy(an = c) } } },
                            colors = CheckboxDefaults.colors(checkedColor = Farbe.Eis))
                        Column(Modifier.weight(1f).clickableOhneWelle { offen = if (reihe in offen) offen - reihe else offen + reihe }) {
                            Text("📁 $reihe", fontWeight = FontWeight.Bold, color = Farbe.EisHell, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Klein("${folgen.size} " + tr("Folgen", "episodes") + " · $an " + tr("ausgewählt", "selected"))
                        }
                        TextButton(onClick = { umbenennen = reihe }) { Text("✏️") }
                        TextButton(onClick = { offen = if (reihe in offen) offen - reihe else offen + reihe }) { Text(if (auf) "▲" else "▼") }
                    }
                    if (auf) folgen.filter(::passt).forEach { e -> Zeile(e) { verschiebe = e } }
                }
            }

            // ---- Einzelne ----
            val sichtbar = einzelne.filter(::passt)
            if (sichtbar.isNotEmpty()) item {
                Text("🎵 " + tr("Einzelne Videos (Hauptordner)", "Single videos (main folder)") + " · ${sichtbar.size}", fontWeight = FontWeight.Bold,
                    color = Farbe.EisHell, modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
            }
            items(sichtbar, key = { "e:" + it.video.id }) { e ->
                Box(Modifier.padding(horizontal = 10.dp)) { Zeile(e) { verschiebe = e } }
            }
        }
        item { Spacer(Modifier.size(40.dp)) }
    }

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

@Composable
private fun Zeile(e: Eintrag, antippen: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = e.an, onCheckedChange = { c -> Auswahl.aendere(e.video.id) { it.copy(an = c) } }, colors = CheckboxDefaults.colors(checkedColor = Farbe.Eis))
        if (e.folge != null) Text(e.folge.toString().padStart(2, '0'), color = Farbe.Feuer, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.width(34.dp))
        Text(e.video.titel, color = Farbe.Text, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickableOhneWelle(antippen).padding(vertical = 6.dp))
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
                            .clickableOhneWelle { Auswahl.aendere(e.video.id) { it.copy(reihe = null, folge = folge.toIntOrNull()) }; fertig() }.padding(8.dp))
                    }
                    items(reihen) { r ->
                        Text("📁 $r", color = if (r == e.reihe) Farbe.Feuer else Farbe.Text, modifier = Modifier.fillMaxWidth()
                            .clickableOhneWelle { Auswahl.aendere(e.video.id) { it.copy(reihe = r, folge = folge.toIntOrNull()) }; fertig() }.padding(8.dp))
                    }
                }
                OutlinedTextField(neu, { neu = it }, singleLine = true, label = { Text("➕ " + tr("Neues Buch / neuer Ordner", "New book / folder")) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val r = neu.trim().ifEmpty { e.reihe }
                Auswahl.aendere(e.video.id) { it.copy(reihe = r, folge = folge.toIntOrNull()) }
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
                Klein(tr("PlaylistLoader – lädt deine YouTube-Playlists als MP3 oder Video und sortiert Bücher mit mehreren Folgen in eigene Ordner. Gemacht von FGSeRaser.",
                    "PlaylistLoader – downloads your YouTube playlists as MP3 or video and sorts multi-part books into their own folders. Made by FGSeRaser."), Farbe.Text)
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
