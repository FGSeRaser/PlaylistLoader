package de.fgseraser.playlistloader

/** Was ist schiefgegangen? [dauerhaft] = nochmal versuchen bringt nichts. */
enum class Art(val dauerhaft: Boolean, val symbol: String) {
    BREMSE(false, "⏸"),      // YouTube bremst (zu viele Anfragen)
    VERALTET(false, "🛠"),   // YouTube hat etwas geändert / Format fehlt / 403
    NETZ(false, "📶"),       // Verbindung
    UMWANDELN(false, "🎛"),  // ffmpeg / Cover / Metadaten
    PRIVAT(true, "🔒"),
    WEG(true, "🚫"),
    ALTER(true, "🔞"),
    MITGLIEDER(true, "💎"),
    SPEICHER(true, "💾"),
    GESTOPPT(false, "⏹"),
    SONST(false, "⚠️")
}

/** Ein Fehler mit verständlicher Erklärung und der Original-Meldung von yt-dlp. */
data class Fehler(val art: Art, val roh: String) {
    val text: String get() = Fehlerbild.text(art)
}

/** Übersetzt die (englischen) yt-dlp-Fehler in Klartext. – FGSeRaser */
object Fehlerbild {
    fun erkenne(meldung: String): Fehler {
        val zeilen = meldung.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val fehlerZeilen = zeilen.filter { it.startsWith("ERROR", true) }
        val roh = (fehlerZeilen.lastOrNull() ?: zeilen.lastOrNull() ?: meldung).take(400)
        // nur die ERROR-Zeilen bewerten (Warnungen davor führen sonst in die Irre)
        val m = (if (fehlerZeilen.isNotEmpty()) fehlerZeilen.joinToString("\n") else meldung).lowercase()
        fun hat(vararg w: String) = w.any { m.contains(it) }
        val art = when {
            hat("not a bot", "http error 429", "too many requests", "rate-limit", "rate limit", "rate-limited", "try again later",
                "content isn't available", "content is not available", "session has been") -> Art.BREMSE
            hat("no space left", "enospc", "disk full") -> Art.SPEICHER
            hat("confirm your age", "age-restricted", "age restricted", "inappropriate for some users") -> Art.ALTER
            hat("private video", "video is private") -> Art.PRIVAT
            hat("members-only", "members only", "join this channel") -> Art.MITGLIEDER
            hat("requested format is not available", "http error 403", "forbidden", "javascript", "js runtime", "js challenge",
                "nsig", "n challenge", "signature", "unable to extract", "precondition", "po token") -> Art.VERALTET
            hat("video unavailable", "has been removed", "no longer available", "account associated", "terminated",
                "copyright", "not available in your country", "this video is not available") -> Art.WEG
            hat("postprocessing", "ffmpeg", "conversion failed", "error opening output", "embedding", "thumbnail", "metadata") -> Art.UMWANDELN
            hat("timed out", "timeout", "connection", "network", "getaddrinfo", "name resolution", "ssl", "unable to download",
                "incomplete", "reset by peer", "eof occurred", "read operation") -> Art.NETZ
            else -> Art.SONST
        }
        return Fehler(art, roh)
    }

    fun text(a: Art): String = when (a) {
        Art.BREMSE -> tr("YouTube bremst gerade (zu viele Downloads am Stück). Die App macht automatisch Pause und versucht es danach nochmal.",
            "YouTube is throttling (too many downloads in a row). The app pauses automatically and tries again.")
        Art.VERALTET -> tr("YouTube hat den Download abgelehnt oder etwas geändert. Die App holt sich ein yt-dlp-Update und versucht es nochmal.",
            "YouTube refused the download or changed something. The app updates yt-dlp and tries again.")
        Art.NETZ -> tr("Verbindungsproblem – WLAN/Mobilfunk prüfen, wird automatisch wiederholt.",
            "Connection problem – check Wi-Fi/mobile data, retried automatically.")
        Art.UMWANDELN -> tr("Umwandeln in MP3/Cover einbetten ging schief – wird ohne Cover/Lautstärke-Angleichung nochmal versucht.",
            "Converting to MP3/embedding the cover failed – retried without cover/volume normalization.")
        Art.PRIVAT -> tr("Das Video ist privat – in YouTube auf „Öffentlich“ oder „Nicht gelistet“ stellen.",
            "The video is private – set it to public or unlisted in YouTube.")
        Art.WEG -> tr("YouTube sagt: Video nicht verfügbar (gelöscht, gesperrt oder nicht in Deutschland).",
            "YouTube says: video unavailable (removed, blocked or not in your country).")
        Art.ALTER -> tr("Altersbeschränktes Video – geht ohne Anmeldung nicht.", "Age-restricted video – doesn't work without signing in.")
        Art.MITGLIEDER -> tr("Nur für Kanalmitglieder.", "Members only.")
        Art.SPEICHER -> tr("Speicher voll – Platz auf dem Handy schaffen.", "Storage full – free up space on the phone.")
        Art.GESTOPPT -> tr("Gestoppt.", "Stopped.")
        Art.SONST -> tr("Unbekannter Fehler – Meldung unten.", "Unknown error – message below.")
    }
}
