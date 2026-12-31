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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ein Auftrag: dieses Video in diesen Ordner mit diesem Namen. */
data class Auftrag(val video: Video, val reihe: String?, val folge: Int?, val dateiname: String)

/** Stand der Downloads – die Oberfläche schaut hier zu. */
object Warteschlange {
    val laeuft = MutableStateFlow(false)
    val gesamt = MutableStateFlow(0)
    val erledigt = MutableStateFlow(0)
    val uebersprungen = MutableStateFlow(0)
    val aktuell = MutableStateFlow("")
    val prozent = MutableStateFlow(0f)
    val fehler = MutableStateFlow<List<Pair<Auftrag, String>>>(emptyList())
    val log = MutableStateFlow<List<String>>(emptyList())

    @Volatile var auftraege: List<Auftrag> = emptyList()
    @Volatile var format = Format.MP3
    @Volatile var hoch = false
    @Volatile var cover = true
    @Volatile var stopp = false

    private val zeit = SimpleDateFormat("HH:mm:ss", Locale.US)
    fun log(t: String) { log.value = (log.value + "[${zeit.format(Date())}] $t").takeLast(300) }

    fun starte(ctx: Context, liste: List<Auftrag>, f: Format, hochwertig: Boolean, mitCover: Boolean) {
        if (laeuft.value) return
        auftraege = liste; format = f; hoch = hochwertig; cover = mitCover; stopp = false
        gesamt.value = liste.size; erledigt.value = 0; uebersprungen.value = 0; fehler.value = emptyList(); prozent.value = 0f
        val i = Intent(ctx, LadeDienst::class.java)
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    fun stoppe(ctx: Context) {
        stopp = true
        Lader.abbrechen(LadeDienst.PROZESS)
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
        private const val ID = 7
    }

    private var faden: Thread? = null
    private var wach: PowerManager.WakeLock? = null
    private var wlan: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOPP) {
            Warteschlange.stopp = true
            Lader.abbrechen(PROZESS)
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
        Lader.abbrechen(PROZESS)
    }

    private fun arbeite() {
        val w = Warteschlange
        w.laeuft.value = true
        w.log("⬇️ ${w.auftraege.size} " + tr("Videos werden geladen", "videos are downloading") + " (${w.format.name})")
        try {
            if (Lader.zustand.value != Lader.Zustand.BEREIT) Lader.init(applicationContext)
            w.auftraege.forEachIndexed { i, a ->
                if (w.stopp) return@forEachIndexed
                val name = "${a.dateiname}.${w.format.endung}"
                w.aktuell.value = a.dateiname; w.prozent.value = 0f
                zeige(a.dateiname, i, w.auftraege.size)
                if (Lader.existiert(this, w.format, Lader.relPfad(w.format, a.reihe), name)) {
                    w.uebersprungen.value++; w.erledigt.value++
                    return@forEachIndexed
                }
                var versuch = 0
                while (!w.stopp) {
                    versuch++
                    try {
                        Lader.ladeEins(this, a.video, w.format, w.hoch, w.cover, a.reihe, a.folge, a.dateiname, PROZESS) { p ->
                            w.prozent.value = p
                        }
                        w.erledigt.value++
                        w.log("✅ " + (a.reihe?.let { "$it/" } ?: "") + name)
                        break
                    } catch (e: Throwable) {
                        if (w.stopp) break
                        val text = (e.message ?: e.toString()).lines().lastOrNull { it.isNotBlank() }?.take(160) ?: "?"
                        if (versuch < 2) { w.log("🔁 ${a.video.titel}: $text"); Thread.sleep(3000); continue }
                        w.fehler.value = w.fehler.value + (a to text)
                        w.log("⚠️ ${a.video.titel}: $text")
                        break
                    }
                }
            }
        } finally {
            val fertig = w.erledigt.value
            w.log(if (w.stopp) "⏹ " + tr("Gestoppt", "Stopped") + " ($fertig/${w.gesamt.value})"
                else "🎉 " + tr("Fertig", "Done") + ": $fertig/${w.gesamt.value}" + if (w.fehler.value.isNotEmpty()) " · ⚠️ ${w.fehler.value.size} " + tr("Fehler", "errors") else "")
            w.laeuft.value = false
            w.aktuell.value = ""
            try { wach?.release() } catch (_: Exception) {}
            try { wlan?.release() } catch (_: Exception) {}
            fertigMeldung(fertig, w.gesamt.value, w.fehler.value.size)
            stopForeground(STOP_FOREGROUND_DETACH)
            stopSelf()
        }
    }

    private fun kanal() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(KANAL) == null)
            nm.createNotificationChannel(NotificationChannel(KANAL, tr("Downloads", "Downloads"), NotificationManager.IMPORTANCE_LOW))
    }

    private fun oeffnen() = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun benachrichtigung(text: String, nr: Int, gesamt: Int): Notification {
        val stopp = PendingIntent.getService(this, 1, Intent(this, LadeDienst::class.java).setAction(STOPP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(if (gesamt > 0) "PlaylistLoader · ${nr + 1}/$gesamt" else "PlaylistLoader")
            .setContentText(text)
            .setProgress(maxOf(gesamt, 1), nr, gesamt == 0)
            .setOngoing(true)
            .setContentIntent(oeffnen())
            .addAction(Notification.Action.Builder(null, tr("Stopp", "Stop"), stopp).build())
            .build()
    }

    private fun zeige(text: String, nr: Int, gesamt: Int) {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(ID, benachrichtigung(text, nr, gesamt))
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
