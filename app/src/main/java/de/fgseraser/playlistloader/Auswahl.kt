package de.fgseraser.playlistloader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ein Video in der Liste: in welche Reihe (null = Hauptordner), welche Folge, ausgewählt, doppelt? */
data class Eintrag(val video: Video, val reihe: String?, val folge: Int?, val an: Boolean = true, val doppelt: Boolean = false)

/** Die gelesene Playlist mit der Sortierung – bleibt erhalten, solange die App läuft. – FGSeRaser */
object Auswahl {
    var playlistTitel by mutableStateOf("")
    val eintraege = mutableStateListOf<Eintrag>()

    fun setze(titel: String, videos: List<Video>) {
        playlistTitel = titel
        val erkannt = Gruppierung.erkenne(videos.map { it.titel })
        eintraege.clear()
        // eigene Änderungen (verschoben/umbenannt) gehen vor die automatische Erkennung
        eintraege.addAll(videos.mapIndexed { i, v ->
            val eigen = Zuordnung.hole(v.id)
            if (eigen != null) Eintrag(v, eigen.first, eigen.second)
            else Eintrag(v, erkannt[i].reihe?.let { Zuordnung.name(it) }, erkannt[i].folge)
        })
        markiereDoppelte()
    }

    // Füllwörter, die bei einem erneuten Hochladen gern dazukommen – für den Doppelt-Vergleich egal
    private val RAUSCHEN = Regex("\\b(hd|4k|1080p|720p|neu|new|reupload|re upload|neu hochgeladen|remastered|remaster|v2|version 2|korrigiert|fixed)\\b")

    /** Woran ein Doppelter erkannt wird: gleiches Buch + gleiche Folge, sonst gleicher Titel. */
    private fun doppelSchluessel(e: Eintrag): String =
        if (e.reihe != null && e.folge != null) "r:" + Gruppierung.schluessel(e.reihe) + "#" + e.folge
        else "t:" + RAUSCHEN.replace(Gruppierung.schluessel(e.video.titel), " ").replace(Regex("\\s+"), " ").trim()

    /**
     * Doppelte Hörspiele/Folgen finden (z. B. zweimal hochgeladen): das erste bleibt,
     * jedes weitere wird als „doppelt“ markiert und abgewählt.
     */
    fun markiereDoppelte() {
        val gesehen = HashSet<String>()
        for (i in eintraege.indices) {
            val e = eintraege[i]
            val doppelt = !gesehen.add(doppelSchluessel(e))
            if (doppelt != e.doppelt) eintraege[i] = e.copy(doppelt = doppelt, an = if (doppelt) false else e.an)
        }
    }

    val doppelte: Int get() = eintraege.count { it.doppelt }

    /** Video von Hand einem Ordner zuordnen (null = Hauptordner) – wird gemerkt. */
    fun zuordne(id: String, reihe: String?, folge: Int?) {
        aendere(id) { it.copy(reihe = reihe, folge = folge) }
        Zuordnung.setze(id, reihe, folge)
        markiereDoppelte()
    }

    /** Nur Videos auswählen, die in diesem Format noch nicht geladen sind. */
    fun nurNeue(f: Format) {
        for (i in eintraege.indices) eintraege[i] = eintraege[i].copy(an = !eintraege[i].doppelt && !Geladen.hat(f, eintraege[i].video.id))
    }

    /** Reihen mit ihren Folgen, sortiert nach Name; Folgen nach Nummer, sonst nach Playlist-Position. */
    fun reihen(): List<Pair<String, List<Eintrag>>> =
        eintraege.filter { it.reihe != null }.groupBy { it.reihe!! }.toList()
            .map { (r, l) -> r to l.sortedWith(compareBy<Eintrag>({ it.folge ?: Int.MAX_VALUE }, { it.video.position })) }
            .sortedBy { it.first.lowercase() }

    fun einzelne(): List<Eintrag> = eintraege.filter { it.reihe == null }.sortedBy { it.video.position }

    fun aendere(id: String, f: (Eintrag) -> Eintrag) {
        val i = eintraege.indexOfFirst { it.video.id == id }
        if (i >= 0) eintraege[i] = f(eintraege[i])
    }

    fun umbenennen(alt: String, neu: String) {
        val n = neu.trim().ifEmpty { return }
        for (i in eintraege.indices) if (eintraege[i].reihe == alt) eintraege[i] = eintraege[i].copy(reihe = n)
        Zuordnung.umbenannt(alt, n)
        markiereDoppelte()
    }

    fun alle(an: Boolean, nurReihen: Boolean = false) {
        // Doppelte bleiben abgewählt – die kann man bei Bedarf einzeln anhaken
        for (i in eintraege.indices) {
            val e = eintraege[i]
            eintraege[i] = e.copy(an = !e.doppelt && if (nurReihen) e.reihe != null else an)
        }
    }

    /** Die Downloads mit fertigen Dateinamen: „03 - Titel“ in der Reihe, sonst „Titel“. */
    fun auftraege(): List<Auftrag> {
        val liste = ArrayList<Auftrag>()
        for ((reihe, folgen) in reihen()) {
            val stellen = maxOf(2, (folgen.mapNotNull { it.folge }.maxOrNull() ?: 0).toString().length)
            for (e in folgen) if (e.an) {
                val titel = Gruppierung.dateiname(e.video.titel)
                val name = e.folge?.let { it.toString().padStart(stellen, '0') + " - " + titel } ?: titel
                liste += Auftrag(e.video, reihe, e.folge, name)
            }
        }
        for (e in einzelne()) if (e.an) liste += Auftrag(e.video, null, null, Gruppierung.dateiname(e.video.titel))
        // gleiche Namen im selben Ordner unterscheiden
        val gesehen = HashMap<String, Int>()
        return liste.map { a ->
            val k = (a.reihe ?: "") + "/" + a.dateiname.lowercase()
            val n = (gesehen[k] ?: 0) + 1; gesehen[k] = n
            if (n == 1) a else a.copy(dateiname = "${a.dateiname} ($n)")
        }
    }
}
