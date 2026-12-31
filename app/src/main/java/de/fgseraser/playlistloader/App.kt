package de.fgseraser.playlistloader

import android.app.Application
import android.content.Context

/** PlaylistLoader – von FGSeRaser (https://github.com/FGSeRaser) */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Sprache.init(this)
        de.fgseraser.playlistloader.ui.Designs.init(this)
        Geladen.init(this)
        Zuordnung.init(this)
        Playlists.init(this)
        Hoerstand.init(this)
        Abspieler.init(this)
        // yt-dlp vorbereiten (beim ersten Start einige Sekunden) und einmal am Tag aktualisieren
        Thread({
            Lader.init(this)
            val p = getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
            if (Lader.zustand.value == Lader.Zustand.BEREIT && System.currentTimeMillis() - p.getLong("ytdlp_update", 0) > 24 * 3600_000L) {
                Lader.meldung.value = Lader.aktualisiere(this)
                p.edit().putLong("ytdlp_update", System.currentTimeMillis()).apply()
            }
        }, "ytdlp-start").start()
    }

    companion object {
        const val AUTOR = "FGSeRaser"
        const val GITHUB = "https://github.com/FGSeRaser"
        const val REPO = "FGSeRaser/PlaylistLoader"
    }
}
