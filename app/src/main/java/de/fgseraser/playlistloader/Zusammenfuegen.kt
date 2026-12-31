package de.fgseraser.playlistloader

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.File

/**
 * 🧩 Macht aus allen Folgen eines Buchs EINE MP3 – ohne Qualitätsverlust (nur aneinandergehängt),
 * mit einem Kapitel pro Folge und dem Cover der ersten Folge. Nutzt das ffmpeg, das yt-dlp mitbringt.
 * – von FGSeRaser (https://github.com/FGSeRaser)
 */
object Zusammenfuegen {
    const val KOMPLETT = "(komplett)"

    /** Fertig – die Oberfläche fragt dann, ob die Einzelteile gelöscht werden dürfen. */
    data class Ergebnis(val buchPfad: String, val datei: String, val teile: List<Uri>, val loeschen: Boolean)

    val laeuft = MutableStateFlow(false)
    val buch = MutableStateFlow("")
    val prozent = MutableStateFlow(0f)
    val meldung = MutableStateFlow("")
    val fertig = MutableStateFlow<Ergebnis?>(null)

    private class Probe(val dauerMs: Long, val rate: String?, val kapitel: List<Triple<Long, Long, String>>)

    private fun bin(ctx: Context, name: String) = File(ctx.applicationInfo.nativeLibraryDir, name)

    /** ffmpeg/ffprobe aus youtubedl-android starten (die Bibliotheken liegen entpackt im App-Ordner). */
    private fun prozess(ctx: Context, programm: String, args: List<String>): Process {
        val pakete = File(ctx.noBackupFilesDir, "youtubedl-android/packages")
        val pb = ProcessBuilder(listOf(bin(ctx, programm).absolutePath) + args)
        pb.environment()["LD_LIBRARY_PATH"] = "${pakete.absolutePath}/ffmpeg/usr/lib:${pakete.absolutePath}/python/usr/lib"
        pb.environment()["TMPDIR"] = ctx.cacheDir.absolutePath
        pb.redirectErrorStream(true)
        return pb.start()
    }

    /** Länge, Abtastrate und vorhandene Kapitel einer Datei. */
    private fun probe(ctx: Context, d: File, ersatzDauer: Long): Probe = try {
        val p = prozess(ctx, "libffprobe.so", listOf("-v", "quiet", "-print_format", "json", "-show_format", "-show_chapters",
            "-show_streams", "-select_streams", "a:0", d.absolutePath))
        val text = p.inputStream.bufferedReader().readText()
        p.waitFor()
        val j = JSONObject(text.substring(text.indexOf('{')))
        val dauer = ((j.optJSONObject("format")?.optString("duration")?.toDoubleOrNull() ?: 0.0) * 1000).toLong()
        val rate = j.optJSONArray("streams")?.optJSONObject(0)?.optString("sample_rate")?.takeIf { it.isNotEmpty() }
        val kap = ArrayList<Triple<Long, Long, String>>()
        val ka = j.optJSONArray("chapters")
        if (ka != null) for (i in 0 until ka.length()) {
            val k = ka.getJSONObject(i)
            val a = ((k.optString("start_time").toDoubleOrNull() ?: 0.0) * 1000).toLong()
            val e = ((k.optString("end_time").toDoubleOrNull() ?: 0.0) * 1000).toLong()
            kap += Triple(a, e, k.optJSONObject("tags")?.optString("title") ?: "")
        }
        Probe(if (dauer > 0) dauer else ersatzDauer, rate, kap)
    } catch (_: Exception) {
        Probe(ersatzDauer, null, emptyList())
    }

    /** Sonderzeichen für die ffmpeg-Metadaten-Datei maskieren. */
    private fun maske(s: String) = s.replace("\\", "\\\\").replace("=", "\\=").replace(";", "\\;").replace("#", "\\#").replace("\n", " ")

    /** „03 - Momo Folge 3“ -> „Momo Folge 3“ */
    private fun kapitelName(titel: String) = titel.replace(Regex("^\\d{1,4}\\s*-\\s*"), "")

    /** Startet im Hintergrund. [loeschen] = Einzelteile danach löschen (Android fragt nach). */
    fun starte(ctx: Context, b: Buch, loeschen: Boolean) {
        if (laeuft.value || b.folgen.size < 2) return
        val app = ctx.applicationContext
        laeuft.value = true
        buch.value = b.pfad
        prozent.value = 0f
        meldung.value = tr("Bereite vor …", "Preparing …")
        Thread({ arbeite(app, b, loeschen) }, "zusammenfuegen").start()
    }

    private fun arbeite(ctx: Context, b: Buch, loeschen: Boolean) {
        val arbeit = File(ctx.cacheDir, "zusammen").apply { deleteRecursively(); mkdirs() }
        try {
            if (Lader.zustand.value != Lader.Zustand.BEREIT) Lader.init(ctx)
            // eine schon vorhandene Gesamtdatei kommt zuerst, neue Folgen dahinter
            val teile = b.folgen.sortedBy { if (it.titel.contains(KOMPLETT)) 0 else 1 }
            val platz = StatFs(ctx.cacheDir.absolutePath).availableBytes
            val noetig = teile.sumOf { it.groesse } * 2 + 50_000_000L
            if (platz < noetig) throw IllegalStateException(tr("Zu wenig Speicher frei (${noetig / 1_000_000} MB nötig)", "Not enough free space (${noetig / 1_000_000} MB needed)"))

            // 1) Folgen in den Zwischenordner kopieren (ffmpeg kann keine content://-Adressen lesen)
            val dateien = teile.mapIndexed { i, f ->
                meldung.value = tr("Kopiere Folge ${i + 1} von ${teile.size} …", "Copying episode ${i + 1} of ${teile.size} …")
                prozent.value = 0.3f * i / teile.size
                val d = File(arbeit, "%04d.mp3".format(i))
                (ctx.contentResolver.openInputStream(f.uri) ?: throw IllegalStateException(f.titel)).use { ein ->
                    d.outputStream().use { aus -> ein.copyTo(aus, 256 * 1024) }
                }
                d
            }

            // 2) Längen messen, Kapitel bauen
            meldung.value = tr("Messe Längen …", "Measuring lengths …")
            val proben = dateien.mapIndexed { i, d -> probe(ctx, d, teile[i].dauer) }
            val kapitel = ArrayList<Triple<Long, Long, String>>()
            val startVon = LongArray(teile.size)
            var versatz = 0L
            teile.forEachIndexed { i, f ->
                startVon[i] = versatz
                val pr = proben[i]
                if (pr.kapitel.isNotEmpty()) pr.kapitel.forEach { (a, e, t) -> kapitel += Triple(versatz + a, versatz + e, t) }
                else kapitel += Triple(versatz, versatz + pr.dauerMs, kapitelName(f.titel))
                versatz += pr.dauerMs
            }
            val gesamt = versatz.coerceAtLeast(1L)
            val name = b.name.replace(Regex("\\s*\\(komplett.*\\)\\s*$"), "")

            val meta = File(arbeit, "meta.txt")
            meta.writeText(buildString {
                append(";FFMETADATA1\n")
                append("title=${maske("$name $KOMPLETT")}\nalbum=${maske(name)}\nartist=${maske(name)}\n")
                kapitel.forEach { (a, e, t) ->
                    append("\n[CHAPTER]\nTIMEBASE=1/1000\nSTART=$a\nEND=${maxOf(e, a + 1)}\ntitle=${maske(t)}\n")
                }
            })
            val liste = File(arbeit, "liste.txt")
            liste.writeText(dateien.joinToString("") { "file '${it.absolutePath}'\n" })

            // 3) Zusammenfügen: gleiche Abtastrate -> nur kopieren (schnell, verlustfrei), sonst neu umwandeln
            val gleich = proben.mapNotNull { it.rate }.distinct().size <= 1
            val ziel = File(arbeit, "ziel.mp3")
            var ok = fuege(ctx, liste, meta, dateien[0], ziel, !gleich, gesamt)
            if (!ok && gleich) ok = fuege(ctx, liste, meta, dateien[0], ziel, true, gesamt)
            if (!ok || !ziel.exists() || ziel.length() == 0L) throw IllegalStateException(meldung.value)

            // 4) In den Buch-Ordner legen
            meldung.value = tr("Speichere …", "Saving …")
            prozent.value = 0.97f
            var dateiname = Gruppierung.dateiname("$name $KOMPLETT")
            var n = 2
            while (Lader.existiert(ctx, Format.MP3, b.pfad, "$dateiname.mp3")) dateiname = Gruppierung.dateiname("$name (komplett ${n++})")
            val werte = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$dateiname.mp3")
                put(MediaStore.MediaColumns.MIME_TYPE, "audio/mpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, b.pfad)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val sammlung = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = ctx.contentResolver.insert(sammlung, werte) ?: throw IllegalStateException("MediaStore")
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { aus -> ziel.inputStream().use { it.copyTo(aus, 256 * 1024) } }
                ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                ctx.contentResolver.delete(uri, null, null); throw e
            }

            // 5) Hör-Stelle mitnehmen: Stelle in Folge X -> gleiche Stelle in der Gesamtdatei
            val neueId = ContentUris.parseId(uri).toString()
            val stand = Hoerstand.stand(b.pfad)
            if (stand != null) {
                val i = teile.indexOfFirst { it.schluessel == stand.first }
                if (i >= 0) Hoerstand.speichere(b.pfad, neueId, startVon[i] + stand.second, alsZuletzt = false)
            }
            if (teile.all { Hoerstand.gehoert(it.schluessel) }) Hoerstand.markiere(neueId, true)

            prozent.value = 1f
            meldung.value = "✅ " + tr("Fertig: „$dateiname.mp3“ · ${kapitel.size} Kapitel · ${stunden(gesamt)}",
                "Done: '$dateiname.mp3' · ${kapitel.size} chapters · ${stunden(gesamt)}")
            fertig.value = Ergebnis(b.pfad, "$dateiname.mp3", teile.map { it.uri }, loeschen)
        } catch (e: Throwable) {
            meldung.value = "⚠️ " + tr("Zusammenfügen ging nicht", "Merging failed") + ": " + (e.message ?: e.toString()).take(200)
        } finally {
            arbeit.deleteRecursively()
            laeuft.value = false
            Bibliothek.lade(ctx)
        }
    }

    /** Ein ffmpeg-Lauf mit Fortschritt. true = hat geklappt. */
    private fun fuege(ctx: Context, liste: File, meta: File, erste: File, ziel: File, neuUmwandeln: Boolean, gesamtMs: Long): Boolean {
        ziel.delete()
        meldung.value = if (neuUmwandeln) tr("Wandle um und füge zusammen (dauert etwas) …", "Re-encoding and merging (takes a while) …")
        else tr("Füge zusammen …", "Merging …")
        val args = arrayListOf(
            "-y", "-v", "error", "-nostats", "-progress", "pipe:1",
            "-f", "concat", "-safe", "0", "-i", liste.absolutePath,
            "-i", meta.absolutePath,
            "-i", erste.absolutePath,
            "-map", "0:a", "-map", "2:v?", "-map_metadata", "1", "-map_chapters", "1"
        )
        args += if (neuUmwandeln) listOf("-c:a", "libmp3lame", "-q:a", "4", "-ar", "44100") else listOf("-c:a", "copy")
        args += listOf("-c:v", "copy", "-id3v2_version", "3", ziel.absolutePath)
        val p = prozess(ctx, "libffmpeg.so", args)
        val zeit = Regex("out_time_(?:us|ms)=(\\d+)")
        val letzte = ArrayDeque<String>()
        p.inputStream.bufferedReader().forEachLine { z ->
            zeit.find(z)?.let { m ->
                val ms = (m.groupValues[1].toLongOrNull() ?: 0L) / 1000
                prozent.value = 0.3f + 0.65f * (ms.toFloat() / gesamtMs).coerceIn(0f, 1f)
            }
            if (!z.contains('=')) { letzte.addLast(z); if (letzte.size > 4) letzte.removeFirst() }
        }
        val code = p.waitFor()
        if (code != 0) meldung.value = "ffmpeg ($code): " + letzte.joinToString(" ").take(200)
        return code == 0
    }
}
