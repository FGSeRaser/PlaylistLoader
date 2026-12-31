package de.fgseraser.playlistloader

import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.flow.MutableStateFlow

/** Eine Datei in der Bibliothek. */
data class Folge(val id: Long, val uri: Uri, val titel: String, val dauer: Long, val groesse: Long = 0L) {
    val schluessel: String get() = id.toString()
}

/** Ein Ordner unter Musik/PlaylistLoader = ein Buch (der Hauptordner = „Einzelne Videos“). */
data class Buch(val pfad: String, val name: String, val einzeln: Boolean, val folgen: List<Folge>) {
    val dauer: Long get() = folgen.sumOf { it.dauer }
}

/** Liest alle geladenen MP3s aus Musik/PlaylistLoader. – FGSeRaser */
object Bibliothek {
    val buecher = MutableStateFlow<List<Buch>>(emptyList())
    val laedt = MutableStateFlow(false)
    private val basis: String get() = "${Environment.DIRECTORY_MUSIC}/${Lader.HAUPTORDNER}/"

    /** Blockiert – im Hintergrund aufrufen. */
    fun lade(ctx: Context) {
        laedt.value = true
        try {
            val sammlung = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            val spalten = arrayOf(
                MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DURATION, MediaStore.MediaColumns.SIZE
            )
            val gruppen = LinkedHashMap<String, MutableList<Pair<String, Folge>>>()
            ctx.contentResolver.query(sammlung, spalten, "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("$basis%"), null)?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val iPfad = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                val iDauer = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
                val iGroesse = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val datei = c.getString(iName) ?: continue
                    val pfad = c.getString(iPfad) ?: continue
                    val f = Folge(id, ContentUris.withAppendedId(sammlung, id), datei.substringBeforeLast('.'), c.getLong(iDauer), c.getLong(iGroesse))
                    gruppen.getOrPut(pfad) { ArrayList() }.add(datei.lowercase() to f)
                }
            }
            buecher.value = gruppen.map { (pfad, liste) ->
                val name = pfad.removePrefix(basis).trimEnd('/')
                Buch(pfad, name.ifEmpty { tr("Einzelne Videos", "Single videos") }, name.isEmpty(), liste.sortedBy { it.first }.map { it.second })
            }.sortedWith(compareBy<Buch>({ it.einzeln }, { it.name.lowercase() }))
        } catch (_: Exception) {
        } finally {
            laedt.value = false
        }
    }
}

/** Merkt sich pro Buch, wo du warst, und welche Folgen du schon gehört hast. – FGSeRaser */
object Hoerstand {
    private lateinit var p: SharedPreferences
    private val gehoertIds = HashSet<String>()
    val aenderung = MutableStateFlow(0)

    fun init(ctx: Context) {
        p = ctx.getSharedPreferences("hoeren", Context.MODE_PRIVATE)
        gehoertIds.addAll(p.getStringSet("gehoert", emptySet()) ?: emptySet())
    }

    fun speichere(buch: String, id: String, pos: Long, alsZuletzt: Boolean = true) {
        val e = p.edit().putString("stand:$buch", "$id|$pos")
        if (alsZuletzt) e.putString("zuletzt", buch)
        e.apply()
    }

    /** (Folge-ID, Position in ms) oder null. */
    fun stand(buch: String): Pair<String, Long>? {
        val s = p.getString("stand:$buch", null) ?: return null
        val i = s.lastIndexOf('|')
        if (i < 0) return null
        return s.substring(0, i) to (s.substring(i + 1).toLongOrNull() ?: 0L)
    }

    val zuletzt: String? get() = p.getString("zuletzt", null)

    fun gehoert(id: String): Boolean = id in gehoertIds

    fun markiere(id: String, an: Boolean) = markiereAlle(listOf(id), an)

    fun markiereAlle(ids: List<String>, an: Boolean) {
        var geaendert = false
        ids.forEach { if (if (an) gehoertIds.add(it) else gehoertIds.remove(it)) geaendert = true }
        if (geaendert) {
            p.edit().putStringSet("gehoert", HashSet(gehoertIds)).apply()
            aenderung.value = aenderung.value + 1
        }
    }

    fun zuruecksetzen(buch: String, ids: List<String>) {
        p.edit().remove("stand:$buch").apply()
        markiereAlle(ids, false)
        aenderung.value = aenderung.value + 1
    }
}

/** Schlaf-Timer: nach X Minuten (sanft ausblenden) oder am Ende der Folge anhalten. – FGSeRaser */
object Schlaf {
    val bis = MutableStateFlow(0L)
    val folgenEnde = MutableStateFlow(false)
    private val h = Handler(Looper.getMainLooper())
    private var schritt = 0

    private val ausblenden = object : Runnable {
        override fun run() {
            val s = AbspielDienst.spieler
            if (s == null) { bis.value = 0L; schritt = 0; return }
            schritt++
            if (schritt >= 20) {
                s.pause(); s.volume = 1f
                schritt = 0; bis.value = 0L
                return
            }
            s.volume = 1f - schritt / 20f
            h.postDelayed(this, 500)
        }
    }

    fun minuten(m: Int) {
        aus()
        val ms = m * 60_000L
        bis.value = System.currentTimeMillis() + ms
        h.postDelayed(ausblenden, ms - 10_000L)
    }

    fun amFolgenEnde() {
        aus()
        folgenEnde.value = true
        AbspielDienst.spieler?.pauseAtEndOfMediaItems = true
    }

    fun aus() {
        h.removeCallbacks(ausblenden)
        if (schritt > 0) AbspielDienst.spieler?.volume = 1f
        schritt = 0
        bis.value = 0L
        if (folgenEnde.value) {
            folgenEnde.value = false
            AbspielDienst.spieler?.pauseAtEndOfMediaItems = false
        }
    }
}

/** Steuerung des Hörbuch-Players für die Oberfläche. – FGSeRaser */
object Abspieler {
    val spielt = MutableStateFlow(false)
    val titel = MutableStateFlow("")
    val uri = MutableStateFlow<Uri?>(null)
    val buchName = MutableStateFlow("")
    val buchPfad = MutableStateFlow("")
    val index = MutableStateFlow(0)
    val anzahl = MutableStateFlow(0)
    val tempo = MutableStateFlow(1f)
    val stille = MutableStateFlow(false)
    val fehler = MutableStateFlow("")
    private lateinit var p: SharedPreferences

    fun init(ctx: Context) {
        p = ctx.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
        tempo.value = p.getFloat("tempo", 1f)
        stille.value = p.getBoolean("stille", false)
    }

    private val hoerer = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) { lies(player) }
        override fun onPlayerError(error: PlaybackException) { fehler.value = error.message ?: error.errorCodeName }
    }

    fun verbunden(s: ExoPlayer) { s.addListener(hoerer); lies(s) }

    fun getrennt() { spielt.value = false; anzahl.value = 0 }

    private fun lies(s: Player) {
        spielt.value = s.isPlaying
        val item = s.currentMediaItem
        titel.value = item?.mediaMetadata?.title?.toString() ?: ""
        uri.value = item?.localConfiguration?.uri
        index.value = s.currentMediaItemIndex
        anzahl.value = s.mediaItemCount
        if (s.isPlaying) fehler.value = ""
    }

    /** Wo soll es losgehen? Gespeicherte Stelle, sonst erste ungehörte Folge. */
    private fun start(b: Buch, ab: Int?): Pair<Int, Long> {
        val st = Hoerstand.stand(b.pfad)
        val gespeichert = if (st == null) -1 else b.folgen.indexOfFirst { it.schluessel == st.first }
        val ersteNeue = b.folgen.indexOfFirst { !Hoerstand.gehoert(it.schluessel) }.let { if (it < 0) 0 else it }
        if (ab != null) {
            val i = ab.coerceIn(0, b.folgen.lastIndex)
            val pos = if (i == gespeichert && st != null) (st.second - 3000L).coerceAtLeast(0L) else 0L
            return Pair(i, pos)
        }
        if (gespeichert < 0 || st == null) return ersteNeue to 0L
        val f = b.folgen[gespeichert]
        if (f.dauer > 0 && st.second > f.dauer - 4000L) {
            // die Folge war zu Ende -> die nächste ungehörte
            val naechste = (gespeichert + 1 until b.folgen.size).firstOrNull { !Hoerstand.gehoert(b.folgen[it].schluessel) }
            return (naechste ?: ersteNeue) to 0L
        }
        return gespeichert to (st.second - 3000L).coerceAtLeast(0L)
    }

    /** Buch abspielen – ohne [ab] an der gespeicherten Stelle weiter, mit [ab] ab dieser Folge. */
    fun spiele(ctx: Context, b: Buch, ab: Int? = null) {
        if (b.folgen.isEmpty()) return
        AbspielDienst.mit(ctx.applicationContext) { s ->
            if (AbspielDienst.buch == b.pfad && s.mediaItemCount == b.folgen.size) {
                if (ab != null && ab != s.currentMediaItemIndex) s.seekTo(ab, 0L)
                if (s.playbackState == Player.STATE_IDLE) s.prepare()
                if (s.playbackState == Player.STATE_ENDED) s.seekTo(s.currentMediaItemIndex, 0L)
                s.play()
                return@mit
            }
            val (idx, pos) = start(b, ab)
            AbspielDienst.speichereJetzt()
            AbspielDienst.buch = b.pfad
            buchPfad.value = b.pfad
            buchName.value = b.name
            val items = b.folgen.mapIndexed { i, f ->
                MediaItem.Builder()
                    .setMediaId(f.schluessel)
                    .setUri(f.uri)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(f.titel)
                            .setAlbumTitle(b.name)
                            .setArtist(b.name)
                            .setTrackNumber(i + 1)
                            .setTotalTrackCount(b.folgen.size)
                            .build()
                    ).build()
            }
            s.setMediaItems(items, idx, pos)
            s.setPlaybackSpeed(tempo.value)
            s.skipSilenceEnabled = stille.value
            s.prepare()
            s.play()
        }
    }

    fun umschalten() {
        val s = AbspielDienst.spieler ?: return
        if (s.isPlaying) { s.pause(); return }
        if (s.playbackState == Player.STATE_IDLE) s.prepare()
        if (s.playbackState == Player.STATE_ENDED) s.seekTo(s.currentMediaItemIndex, 0L)
        s.play()
    }

    fun zurueck() { AbspielDienst.spieler?.seekBack() }
    fun vor() { AbspielDienst.spieler?.seekForward() }
    fun vorige() { AbspielDienst.spieler?.seekToPrevious() }
    fun naechste() { AbspielDienst.spieler?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() } }
    fun springe(ms: Long) { AbspielDienst.spieler?.seekTo(ms) }

    fun setzeTempo(f: Float) {
        AbspielDienst.spieler?.setPlaybackSpeed(f)
        tempo.value = f
        p.edit().putFloat("tempo", f).apply()
    }

    fun setzeStille(an: Boolean) {
        AbspielDienst.spieler?.skipSilenceEnabled = an
        stille.value = an
        p.edit().putBoolean("stille", an).apply()
    }
}

/**
 * Spielt im Hintergrund weiter – mit Steuerung in der Benachrichtigung, auf dem Sperrbildschirm
 * und über Bluetooth-Kopfhörer. Speichert alle 10 Sekunden die Stelle. – FGSeRaser
 */
class AbspielDienst : MediaSessionService() {
    companion object {
        @Volatile var spieler: ExoPlayer? = null
        @Volatile var buch: String = ""
        private val warten = ArrayList<(ExoPlayer) -> Unit>()

        /** [f] mit dem Player ausführen – startet den Dienst, wenn er noch nicht läuft. */
        fun mit(ctx: Context, f: (ExoPlayer) -> Unit) {
            val s = spieler
            if (s != null) { f(s); return }
            warten.add(f)
            try {
                ctx.startService(Intent(ctx, AbspielDienst::class.java))
            } catch (e: Exception) {
                warten.clear()
                Abspieler.fehler.value = e.message ?: e.toString()
            }
        }

        fun speichereJetzt() {
            val s = spieler ?: return
            val item = s.currentMediaItem ?: return
            if (buch.isNotEmpty()) Hoerstand.speichere(buch, item.mediaId, s.currentPosition)
        }
    }

    private var sitzung: MediaSession? = null
    private val h = Handler(Looper.getMainLooper())
    private var letzte: String? = null

    private val regelmaessig = object : Runnable {
        override fun run() {
            if (spieler?.isPlaying == true) speichereJetzt()
            h.postDelayed(this, 10_000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val s = ExoPlayer.Builder(this)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(30_000L)
            .setSeekForwardIncrementMs(30_000L)
            .build()
        s.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) letzte?.let { Hoerstand.markiere(it, true) }
                letzte = mediaItem?.mediaId
                speichereJetzt()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    s.currentMediaItem?.let { Hoerstand.markiere(it.mediaId, true) }
                    speichereJetzt()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) speichereJetzt()
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                    s.currentMediaItem?.let { Hoerstand.markiere(it.mediaId, true) }
                    Schlaf.aus()
                }
            }
        })
        val oeffnen = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val m = MediaSession.Builder(this, s).setSessionActivity(oeffnen).build()
        sitzung = m
        addSession(m)
        spieler = s
        Abspieler.verbunden(s)
        h.postDelayed(regelmaessig, 10_000L)
        val liste = ArrayList(warten)
        warten.clear()
        liste.forEach { it(s) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sitzung

    override fun onTaskRemoved(rootIntent: Intent?) {
        val s = spieler
        if (s == null || !s.playWhenReady || s.mediaItemCount == 0) {
            speichereJetzt()
            stopSelf()
        }
    }

    override fun onDestroy() {
        speichereJetzt()
        h.removeCallbacksAndMessages(null)
        Schlaf.aus()
        sitzung?.let { it.player.release(); it.release() }
        sitzung = null
        spieler = null
        Abspieler.getrennt()
        super.onDestroy()
    }
}
