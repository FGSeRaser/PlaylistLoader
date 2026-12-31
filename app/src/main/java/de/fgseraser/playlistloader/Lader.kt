package de.fgseraser.playlistloader

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File

/** Ein Video aus der Playlist. */
data class Video(val id: String, val titel: String, val position: Int)

enum class Format(val endung: String, val mime: String) { MP3("mp3", "audio/mpeg"), VIDEO("mp4", "video/mp4") }

/**
 * yt-dlp auf dem Handy: Playlist lesen, ein Video als MP3/MP4 laden und in Musik/ bzw. Filme/ ablegen.
 * – von FGSeRaser (https://github.com/FGSeRaser)
 */
object Lader {
    const val HAUPTORDNER = "PlaylistLoader"

    enum class Zustand { START, BEREIT, FEHLER }
    val zustand = MutableStateFlow(Zustand.START)
    val version = MutableStateFlow("")
    val meldung = MutableStateFlow("")
    /** Ist die JS-Laufzeit (QuickJS) dabei? YouTube verlangt sie seit Ende 2025 für viele Videos. */
    val jsBereit = MutableStateFlow(false)

    /** QuickJS liegt als „libqjs.so“ bei den nativen Bibliotheken der App (nur dort darf Android Programme starten). */
    fun jsLaufzeit(ctx: Context): File? = File(ctx.applicationInfo.nativeLibraryDir, "libqjs.so").takeIf { it.exists() }

    /** Einmal beim Start (Python + yt-dlp + ffmpeg entpacken). Blockiert. */
    @Synchronized
    fun init(ctx: Context) {
        if (zustand.value == Zustand.BEREIT) return
        try {
            YoutubeDL.getInstance().init(ctx)
            FFmpeg.getInstance().init(ctx)
            version.value = YoutubeDL.getInstance().versionName(ctx) ?: ""
            jsBereit.value = jsLaufzeit(ctx) != null
            zustand.value = Zustand.BEREIT
        } catch (e: Throwable) {
            meldung.value = e.message ?: e.toString()
            zustand.value = Zustand.FEHLER
        }
    }

    /** yt-dlp auf die neueste Version bringen (YouTube ändert öfter etwas). Gibt Text fürs Log zurück. */
    fun aktualisiere(ctx: Context): String {
        if (zustand.value != Zustand.BEREIT) return tr("yt-dlp ist noch nicht bereit", "yt-dlp is not ready yet")
        return try {
            val s = YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel.STABLE)
            version.value = YoutubeDL.getInstance().versionName(ctx) ?: version.value
            if (s == YoutubeDL.UpdateStatus.DONE) tr("yt-dlp aktualisiert auf ${version.value}", "yt-dlp updated to ${version.value}")
            else tr("yt-dlp ist aktuell (${version.value})", "yt-dlp is up to date (${version.value})")
        } catch (e: Throwable) {
            tr("Update fehlgeschlagen", "Update failed") + ": ${e.message?.take(120)}"
        }
    }

    /** Playlist (oder ein einzelnes Video) lesen – nur Titel, noch nichts laden. Blockiert. */
    fun lesePlaylist(url: String): Pair<String, List<Video>> {
        val r = YoutubeDLRequest(url.trim())
        r.addOption("--flat-playlist")
        r.addOption("-J")
        r.addOption("--ignore-errors")
        val antwort = YoutubeDL.getInstance().execute(r)
        val j = JSONObject(antwort.out.substring(antwort.out.indexOf('{')))
        val titel = j.optString("title", "Playlist")
        val liste = ArrayList<Video>()
        val eintraege = j.optJSONArray("entries")
        if (eintraege == null) {
            // einzelnes Video
            liste += Video(j.optString("id"), j.optString("title"), 1)
        } else {
            for (i in 0 until eintraege.length()) {
                val e = eintraege.optJSONObject(i) ?: continue
                val t = e.optString("title")
                val id = e.optString("id")
                if (id.isEmpty() || t == "[Private video]" || t == "[Deleted video]" || t == "[Privates Video]" || t == "[Gelöschtes Video]") continue
                if (liste.any { it.id == id }) continue   // doppelt in der Playlist -> nur einmal
                liste += Video(id, t, i + 1)
            }
        }
        return titel to liste
    }

    /** Ordner unter Musik/ bzw. Filme/ (mit „/“ am Ende, wie MediaStore es speichert). */
    fun relPfad(format: Format, ordner: String?): String {
        val basis = if (format == Format.MP3) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        return "$basis/$HAUPTORDNER/" + (ordner?.let { Gruppierung.dateiname(it) + "/" } ?: "")
    }

    private fun sammlung(format: Format): Uri =
        if (format == Format.MP3) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Gibt es die Datei schon (z. B. nach einem Abbruch)? Dann wird sie übersprungen. */
    fun existiert(ctx: Context, format: Format, rel: String, name: String): Boolean =
        try {
            ctx.contentResolver.query(sammlung(format), arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(rel, name), null)
                ?.use { it.count > 0 } ?: false
        } catch (_: Exception) { false }

    /** Für Metadaten: Zeichen raus, die yt-dlp-Vorlagen stören würden. */
    private fun fuerVorlage(s: String) = s.replace(Regex("[(){}|%:&\\\\\"]"), " ").replace(Regex("\\s{2,}"), " ").trim()

    /**
     * Ein Video laden und ablegen. [fortschritt] bekommt 0..100. [platz] = Nummer des gleichzeitigen Downloads.
     * Wirft eine Exception, wenn es nicht klappt.
     */
    fun ladeEins(
        ctx: Context, video: Video, format: Format, hoch: Boolean, cover: Boolean, laut: Boolean,
        reihe: String?, folge: Int?, dateiname: String, platz: Int, prozessId: String, fortschritt: (Float) -> Unit
    ) {
        // jeder gleichzeitige Download hat seinen eigenen Zwischenordner
        val tmp = File(ctx.cacheDir, "laden-$platz").apply { mkdirs() }
        tmp.listFiles()?.forEach { it.delete() }
        val r = YoutubeDLRequest("https://www.youtube.com/watch?v=${video.id}")
        r.addOption("--no-playlist")
        r.addOption("--no-mtime")
        r.addOption("-o", File(tmp, "${video.id}.%(ext)s").absolutePath)
        r.addOption("--embed-metadata")
        // JS-Laufzeit für YouTubes Rätsel (ohne sie lehnt YouTube viele Videos mit 403 ab)
        jsLaufzeit(ctx)?.let { r.addOption("--js-runtimes", "quickjs:${it.absolutePath}") }
        r.addOption("--remote-components", "ejs:github")
        r.addOption("--cache-dir", File(ctx.cacheDir, "ytdlp-cache").absolutePath)
        r.addOption("--retries", "5")
        r.addOption("--fragment-retries", "5")
        if (format == Format.MP3) {
            r.addOption("-x")
            r.addOption("--audio-format", "mp3")
            r.addOption("--audio-quality", if (hoch) "0" else "5")
            if (cover) r.addOption("--embed-thumbnail")
            // Lautstärke angleichen: leise und laute Folgen klingen gleich laut
            if (laut) r.addOption("--postprocessor-args", "ExtractAudio:-af loudnorm=I=-16:LRA=11:TP=-1.5 -ar 44100")
        } else {
            val h = if (hoch) 1080 else 720
            r.addOption("-f", "bv*[height<=?$h][ext=mp4]+ba[ext=m4a]/b[height<=?$h][ext=mp4]/bv*[height<=?$h]+ba/b")
            r.addOption("--merge-output-format", "mp4")
        }
        // Album = Buch/Reihe, Titelnummer = Folge -> Hörbuch-Player sortieren richtig
        if (reihe != null) {
            val a = fuerVorlage(reihe)
            if (a.isNotEmpty()) r.addOption("--parse-metadata", "%(id&$a)s:%(album)s")
            if (folge != null) r.addOption("--parse-metadata", "%(id&$folge)s:%(track_number)s")
        }
        YoutubeDL.getInstance().execute(r, prozessId) { p, _, _ -> fortschritt(p.coerceIn(0f, 100f)) }

        val datei = tmp.listFiles()?.filter { it.name.startsWith(video.id) && it.extension.lowercase() == format.endung }?.maxByOrNull { it.length() }
            ?: tmp.listFiles()?.filter { it.name.startsWith(video.id) && !it.name.endsWith(".part") }?.maxByOrNull { it.length() }
            ?: throw IllegalStateException(tr("Datei nach dem Laden nicht gefunden", "File not found after download"))

        val werte = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$dateiname.${format.endung}")
            put(MediaStore.MediaColumns.MIME_TYPE, format.mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPfad(format, reihe))
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = ctx.contentResolver.insert(sammlung(format), werte) ?: throw IllegalStateException("MediaStore")
        try {
            ctx.contentResolver.openOutputStream(uri)?.use { aus -> datei.inputStream().use { it.copyTo(aus, 256 * 1024) } }
            ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            ctx.contentResolver.delete(uri, null, null); throw e
        } finally {
            tmp.listFiles()?.forEach { it.delete() }
        }
    }

    fun abbrechen(prozessId: String) { try { YoutubeDL.getInstance().destroyProcessById(prozessId) } catch (_: Exception) {} }
}
