package de.fgseraser.playlistloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger

/** Ein Auftrag: dieses Video in diesen Ordner mit diesem Namen. */
data class Auftrag(val video: Video, val reihe: String?, val folge: Int?, val dateiname: String)

/** Stand der Downloads – die Oberfläche schaut hier zu. */
object Warteschlange {
    val laeuft = MutableStateFlow(false)
    val gesamt = MutableStateFlow(0)
    val erledigt = MutableStateFlow(0)
    val uebersprungen = MutableStateFlow(0)
    /** Gleichzeitige Downloads: Platz -> (Name, Prozent). */
    val plaetze = MutableStateFlow<Map<Int, Pair<String, Float>>>(emptyMap())
    val fehler = MutableStateFlow<List<Pair<Auftrag, Fehler>>>(emptyList())
    /** YouTube bremst: bis dahin wird nichts Neues gestartet (0 = keine Pause). */
    val pauseBis = MutableStateFlow(0L)
    val log = MutableStateFlow<List<String>>(emptyList())

    @Volatile var auftraege: List<Auftrag> = emptyList()
    @Volatile var format = Format.MP3
    @Volatile var hoch = false
    @Volatile var cover = true
    @Volatile var laut = false
    @Volatile var parallel = 2
    @Volatile var stopp = false
    @Volatile var startZeit = 0L
    /** Wie viele Plätze noch neue Videos anfangen dürfen (sinkt auf 1, wenn YouTube bremst). */
    @Volatile var aktivePlaetze = 2
    /** Mindestabstand zwischen zwei Download-Starts – schont das YouTube-Limit (ca. 300 Videos/Stunde). */
    @Volatile var abstand = 6_000L
    @Volatile var ytdlpAktualisiert = false
    private var naechsterStart = 0L

    private val zeit = DateTimeFormatter.ofPattern("HH:mm:ss")
    fun log(t: String) {
        val z = "[${LocalTime.now().format(zeit)}] $t"
        log.update { (it + z).takeLast(300) }
    }

    /** Schläft in kleinen Stücken, damit „Stopp“ sofort wirkt. */
    fun schlafe(ms: Long) {
        val ende = System.currentTimeMillis() + ms
        while (!stopp && System.currentTimeMillis() < ende) Thread.sleep(minOf(500L, maxOf(1L, ende - System.currentTimeMillis())))
    }

    /** Vor jedem Download: Pause abwarten und den Abstand zum letzten Start einhalten. */
    fun warteAufFreigabe() {
        while (!stopp && System.currentTimeMillis() < pauseBis.value) Thread.sleep(500)
        val warte: Long
        synchronized(this) {
            val jetzt = System.currentTimeMillis()
            val start = maxOf(jetzt, naechsterStart)
            naechsterStart = start + abstand
            warte = start - jetzt
        }
        if (warte > 0) schlafe(warte)
    }

    /** YouTube bremst: 3 Minuten Pause, danach nur noch ein Download gleichzeitig und mehr Abstand. */
    @Synchronized
    fun bremse() {
        val bis = System.currentTimeMillis() + 3 * 60_000L
        if (bis > pauseBis.value + 30_000L) {
            pauseBis.value = bis
            log("⏸ " + tr("YouTube bremst – 3 Minuten Pause, danach geht es langsamer automatisch weiter.",
                "YouTube is throttling – pausing 3 minutes, then continuing slower automatically."))
        }
        aktivePlaetze = 1
        abstand = 15_000L
    }

    fun platz(k: Int, name: String?, p: Float = 0f) {
        plaetze.update { if (name == null) it - k else it + (k to (name to p)) }
    }

    fun starte(ctx: Context, liste: List<Auftrag>, f: Format, hochwertig: Boolean, mitCover: Boolean, gleichzeitig: Int, lautAngleichen: Boolean) {
        if (laeuft.value) return
        auftraege = liste; format = f; hoch = hochwertig; cover = mitCover; stopp = false
        parallel = gleichzeitig.coerceIn(1, LadeDienst.MAX); laut = lautAngleichen
        aktivePlaetze = parallel; abstand = 6_000L; naechsterStart = 0L; pauseBis.value = 0L; ytdlpAktualisiert = false
        gesamt.value = liste.size; erledigt.value = 0; uebersprungen.value = 0; fehler.value = emptyList()
        plaetze.value = emptyMap()
        val i = Intent(ctx, LadeDienst::class.java)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    fun stoppe(ctx: Context) {
        stopp = true
        LadeDienst.abbrechenAlle()
        ctx.startService(Intent(ctx, LadeDienst::class.java).setAction(LadeDienst.STOPP))
    }
}

/**
 * Lädt die Warteschlange im Hintergrund (mit Benachrichtigung), auch bei ausgeschaltetem Bildschirm.
 * Schon vorhandene Dateien werden übersprungen – nach einem Abbruch einfach nochmal starten.
 * – von FGSeRaser (https://github.com/FGSeRaser)
 */
class LadeDienst : Service() {
    companion object {
        const val KANAL = "laden"
        const val STOPP = "stopp"
        const val PROZESS = "playlistloader"
        const val MAX = 4
        private const val ID = 7

        fun prozess(k: Int) = "$PROZESS-$k"
        fun abbrechenAlle() { for (k in 0 until MAX) Lader.abbrechen(prozess(k)) }
    }

    private var faden: Thread? = null
    private var wach: PowerManager.WakeLock? = null
    private var wlan: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOPP) {
            Warteschlange.stopp = true
            abbrechenAlle()
            return START_NOT_STICKY
        }
        kanal()
        val n = benachrichtigung(tr("Startet …", "Starting …"), 0, 0)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID, n)
        if (faden?.isAlive != true) {
            wach = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "playlistloader:laden").apply { acquire(12 * 3600_000L) }
            @Suppress("DEPRECATION")
            wlan = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "playlistloader:wlan").apply { acquire() }
            faden = Thread({ arbeite() }, "playlistloader").apply { start() }
        }
        return START_NOT_STICKY
    }

    // Android 15: Hintergrund-Downloads dürfen höchstens ~6 Stunden am Tag laufen
    override fun onTimeout(startId: Int, fgsType: Int) {
        Warteschlange.log("⏰ " + tr("Android hat die Zeit für Hintergrund-Downloads beendet – später einfach nochmal starten, Fertiges wird übersprungen.",
            "Android ended the background download time – just start again later, finished files are skipped."))
        Warteschlange.stopp = true
        abbrechenAlle()
    }

    private fun arbeite() {
        val w = Warteschlange
        val liste = w.auftraege
        w.laeuft.value = true
        w.startZeit = System.currentTimeMillis()
        val n = w.parallel.coerceIn(1, MAX).coerceAtMost(maxOf(1, liste.size))
        w.log("⬇️ ${liste.size} " + tr("Videos werden geladen", "videos are downloading") + " (${w.format.name}, $n× " + tr("gleichzeitig", "at once") + ")")
        try {
            if (Lader.zustand.value != Lader.Zustand.BEREIT) Lader.init(applicationContext)
            if (!Lader.jsBereit.value) w.log("⚠️ " + tr("JS-Laufzeit fehlt – manche YouTube-Videos können scheitern.", "JS runtime missing – some YouTube videos may fail."))
            durchgang(liste, n)
            // Zweiter Durchgang: alles, was nur vorübergehend scheiterte, nach einer Minute nochmal – einzeln und langsam
            val nochmal = w.fehler.value.filter { !it.second.art.dauerhaft }.map { it.first }
            if (nochmal.isNotEmpty() && !w.stopp) {
                w.log("🔁 " + tr("Zweiter Durchgang für ${nochmal.size} Videos in 1 Minute …", "Second pass for ${nochmal.size} videos in 1 minute …"))
                w.fehler.update { l -> l.filter { it.second.art.dauerhaft } }
                w.aktivePlaetze = 1
                w.abstand = maxOf(w.abstand, 10_000L)
                w.schlafe(60_000L)
                if (!w.stopp) durchgang(nochmal, 1)
            }
        } finally {
            val fertig = w.erledigt.value
            w.log(if (w.stopp) "⏹ " + tr("Gestoppt", "Stopped") + " ($fertig/${w.gesamt.value})"
                else "🎉 " + tr("Fertig", "Done") + ": $fertig/${w.gesamt.value}" + if (w.fehler.value.isNotEmpty()) " · ⚠️ ${w.fehler.value.size} " + tr("Fehler", "errors") else "")
            w.laeuft.value = false
            w.plaetze.value = emptyMap()
            w.pauseBis.value = 0L
            try { wach?.release() } catch (_: Exception) {}
            try { wlan?.release() } catch (_: Exception) {}
            fertigMeldung(fertig, w.gesamt.value, w.fehler.value.size)
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    /** Eine Liste mit [n] Plätzen gleichzeitig abarbeiten. */
    private fun durchgang(liste: List<Auftrag>, n: Int) {
        val naechster = AtomicInteger(0)
        val faeden = (0 until n).map { k -> Thread({ arbeiter(k, liste, naechster) }, "playlistloader-$k").apply { start() } }
        faeden.forEach { it.join() }
    }

    /** Ein Download-Platz: holt sich das nächste Video, bis alle durch sind. */
    private fun arbeiter(k: Int, liste: List<Auftrag>, naechster: AtomicInteger) {
        val w = Warteschlange
        try {
            while (!w.stopp) {
                if (k >= w.aktivePlaetze) break          // YouTube bremst -> weniger gleichzeitig
                val i = naechster.getAndIncrement()
                if (i >= liste.size) break
                val a = liste[i]
                val name = "${a.dateiname}.${w.format.endung}"
                w.platz(k, a.dateiname, 0f)
                zeige()
                if (Lader.existiert(this, w.format, Lader.relPfad(w.format, a.reihe), name)) {
                    Geladen.merke(w.format, a.video.id)
                    w.uebersprungen.update { it + 1 }
                    w.erledigt.update { it + 1 }
                    continue
                }
                val f: Fehler? = ladeMitVersuchen(k, a)
                if (f == null) {
                    Geladen.merke(w.format, a.video.id)
                    w.erledigt.update { it + 1 }
                    w.log("✅ " + (a.reihe?.let { "$it/" } ?: "") + name)
                } else if (f.art != Art.GESTOPPT) {
                    val paar: Pair<Auftrag, Fehler> = Pair(a, f)
                    w.fehler.update { l -> l.filter { it.first.video.id != a.video.id } + listOf(paar) }
                    w.log("${f.art.symbol} ${a.video.titel}: ${f.roh.take(140)}")
                }
                zeige()
            }
        } finally {
            w.platz(k, null)
        }
    }

    /**
     * Ein Video mit mehreren Versuchen laden. null = geklappt.
     * Bremst YouTube -> Pause; Umwandeln scheitert -> ohne Cover/Angleichung; YouTube geändert -> yt-dlp-Update.
     */
    private fun ladeMitVersuchen(k: Int, a: Auftrag): Fehler? {
        val w = Warteschlange
        var cover = w.cover
        var laut = w.laut
        var versuch = 0
        var bremsen = 0
        var letzter: Fehler? = null
        while (!w.stopp) {
            w.warteAufFreigabe()
            if (w.stopp) break
            versuch++
            try {
                Lader.ladeEins(this, a.video, w.format, w.hoch, cover, laut, a.reihe, a.folge, a.dateiname, k, prozess(k)) { p ->
                    w.platz(k, a.dateiname, p)
                }
                return null
            } catch (e: Throwable) {
                if (w.stopp) break
                val f = Fehlerbild.erkenne(e.message ?: e.toString())
                letzter = f
                if (f.art.dauerhaft) return f
                w.log("🔁 ${f.art.symbol} ${a.video.titel}: ${f.roh.take(120)}")
                when (f.art) {
                    Art.BREMSE -> {
                        bremsen++
                        if (bremsen > 3) return f
                        w.bremse()
                        versuch--          // eine Bremse zählt nicht als Fehlversuch
                        continue
                    }
                    Art.VERALTET -> aktualisiereEinmal()
                    Art.UMWANDELN -> { cover = false; laut = false }
                    else -> {}
                }
                if (versuch >= 3) return f
                w.schlafe(if (versuch == 1) 5_000L else 20_000L)
            }
        }
        return if (w.stopp) Fehler(Art.GESTOPPT, "") else letzter
    }

    /** yt-dlp höchstens einmal pro Durchlauf aktualisieren (hilft, wenn YouTube etwas geändert hat). */
    private fun aktualisiereEinmal() {
        val w = Warteschlange
        synchronized(w) {
            if (w.ytdlpAktualisiert) return
            w.ytdlpAktualisiert = true
        }
        w.log("🛠 " + Lader.aktualisiere(applicationContext))
    }

    private fun kanal() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(KANAL) == null)
            nm.createNotificationChannel(NotificationChannel(KANAL, tr("Downloads", "Downloads"), NotificationManager.IMPORTANCE_LOW))
    }

    private fun oeffnen() = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun benachrichtigung(text: String, fertig: Int, gesamt: Int): Notification {
        val stopp = PendingIntent.getService(this, 1, Intent(this, LadeDienst::class.java).setAction(STOPP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (gesamt > 0) "PlaylistLoader · $fertig/$gesamt" else "PlaylistLoader")
            .setContentText(text)
            .setProgress(maxOf(gesamt, 1), fertig, gesamt == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(oeffnen())
            .addAction(Notification.Action.Builder(null, tr("Stopp", "Stop"), stopp).build())
            .build()
    }

    /** Benachrichtigung auffrischen: wie viele fertig, was gerade lädt. */
    private fun zeige() {
        val w = Warteschlange
        val namen = w.plaetze.value.toSortedMap().values.map { it.first }
        val text = namen.firstOrNull()?.let { it + if (namen.size > 1) "  +${namen.size - 1}" else "" } ?: "…"
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(ID, benachrichtigung(text, w.erledigt.value, w.gesamt.value))
    }

    private fun fertigMeldung(fertig: Int, gesamt: Int, fehler: Int) {
        val n = Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("PlaylistLoader")
            .setContentText(tr("$fertig von $gesamt fertig", "$fertig of $gesamt done") + if (fehler > 0) " · $fehler " + tr("Fehler", "errors") else "")
            .setContentIntent(oeffnen())
            .setAutoCancel(true)
            .build()
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(ID + 1, n)
    }
}
