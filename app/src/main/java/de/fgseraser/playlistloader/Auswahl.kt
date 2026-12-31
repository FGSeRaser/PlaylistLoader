package de.fgseraser.playlistloader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ein Video in der Liste: in welche Reihe (null = Hauptordner), welche Folge, ausgewählt? */
data class Eintrag(val video: Video, val reihe: String?, val folge: Int?, val an: Boolean = true)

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
    }

    /** Video von Hand einem Ordner zuordnen (null = Hauptordner) – wird gemerkt. */
    fun zuordne(id: String, reihe: String?, folge: Int?) {
        aendere(id) { it.copy(reihe = reihe, folge = folge) }
        Zuordnung.setze(id, reihe, folge)
    }

    /** Nur Videos auswählen, die in diesem Format noch nicht geladen sind. */
    fun nurNeue(f: Format) {
        for (i in eintraege.indices) eintraege[i] = eintraege[i].copy(an = !Geladen.hat(f, eintraege[i].video.id))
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
    }

    fun alle(an: Boolean, nurReihen: Boolean = false) {
        for (i in eintraege.indices) eintraege[i] = eintraege[i].copy(an = if (nurReihen) eintraege[i].reihe != null else an)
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
