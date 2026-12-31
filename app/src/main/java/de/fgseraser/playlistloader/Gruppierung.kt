package de.fgseraser.playlistloader

/**
 * Erkennt Reihen/Bücher am Videotitel: „Momo Folge 3“, „Eragon (Kapitel 4)“, „Hobbit Teil 2 von 12“,
 * „Gregs Tagebuch #2“, „Die drei ??? 1/3“, „Tintenherz Episode 01“, „Momo - 2“ …
 * Alles mit dem gleichen Namen kommt in EINEN Ordner, nummeriert nach Folge.
 * – von FGSeRaser (https://github.com/FGSeRaser)
 */
object Gruppierung {
    private const val TRENN = "[\\s\\-–—:|,.·•_/]*"
    private val FOLGE = Regex("(?i)" + TRENN + "[(\\[{]?\\s*\\b(folge|folgen|teil|part|pt\\.?|kapitel|kap\\.?|chapter|ch\\.?|episode|ep\\.?|abschnitt|lesung|tag|nr\\.?|no\\.?|nummer)\\s*(\\d{1,4})\\b(?:\\s*(?:von|of|/)\\s*\\d{1,4})?\\s*[)\\]}]?")
    private val BRUCH = Regex("(?i)" + TRENN + "[(\\[{]?\\s*(\\d{1,4})\\s*(?:/|von|of)\\s*\\d{1,4}\\s*[)\\]}]?")
    private val RAUTE = Regex(TRENN + "[(\\[{]?\\s*#\\s*(\\d{1,4})\\b\\s*[)\\]}]?")
    private val ENDE = Regex("^(.*?\\D)" + TRENN + "[(\\[{]?\\s*(\\d{1,3})\\s*[)\\]}]?\\s*$")

    data class Erkannt(val reihe: String?, val folge: Int?)

    private fun sauber(s: String): String =
        s.replace(Regex("\\s{2,}"), " ").trim(' ', '\t', '-', '–', '—', ':', '|', ',', '.', '·', '•', '_', '/', '(', ')', '[', ']', '{', '}', '"', '\'')

    /** Vergleichs-Schlüssel: klein, ohne Satzzeichen. */
    fun schluessel(s: String): String =
        s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    private fun einzeln(titel: String): Erkannt? {
        for ((rx, gruppe) in listOf(FOLGE to 2, BRUCH to 1, RAUTE to 1)) {
            val m = rx.find(titel) ?: continue
            val nr = m.groupValues[gruppe].toIntOrNull() ?: continue
            val rest = sauber(titel.substring(0, m.range.first) + " " + titel.substring(m.range.last + 1))
            if (rest.isNotEmpty()) return Erkannt(rest, nr)
        }
        return null
    }

    /** Für alle Titel einer Playlist: Reihe (oder null = Einzelstück) und Folge. */
    fun erkenne(titel: List<String>): List<Erkannt> {
        val erg = titel.map { einzeln(it) ?: Erkannt(null, null) }.toMutableList()

        // 2. Durchgang: „Momo - 2“ = Zahl am Ende – nur wenn mindestens 2 Titel gleich anfangen
        val anfang = HashMap<String, Int>()
        titel.forEachIndexed { i, t ->
            if (erg[i].reihe == null) ENDE.find(t)?.let { m -> val k = schluessel(sauber(m.groupValues[1])); if (k.isNotEmpty()) anfang[k] = (anfang[k] ?: 0) + 1 }
        }
        titel.forEachIndexed { i, t ->
            if (erg[i].reihe != null) return@forEachIndexed
            val m = ENDE.find(t) ?: return@forEachIndexed
            val name = sauber(m.groupValues[1])
            if ((anfang[schluessel(name)] ?: 0) >= 2) erg[i] = Erkannt(name, m.groupValues[2].toIntOrNull())
        }

        // Gleiche Reihe in verschiedener Schreibweise zusammenführen („Harry potter“ = „Harry Potter“,
        // „Vorlesen: Das Sams“ = „Das Sams“). Angezeigt wird die häufigste Schreibweise.
        val schluesselListe = erg.mapNotNull { it.reihe?.let(::schluessel) }.distinct()
        val ziel = HashMap<String, String>()
        for (k in schluesselListe) {
            // kürzester anderer Schlüssel, mit dem dieser endet (Vorsilben wie „Vorlesen:“ fallen weg)
            val kuerzer = schluesselListe.filter { it != k && it.length >= 3 && k.endsWith(" $it") }.minByOrNull { it.length }
            ziel[k] = kuerzer ?: k
        }
        val schreibweisen = HashMap<String, MutableMap<String, Int>>()
        erg.forEach { e -> e.reihe?.let { r -> val z = ziel[schluessel(r)] ?: schluessel(r); val m = schreibweisen.getOrPut(z) { HashMap() }; m[r] = (m[r] ?: 0) + 1 } }
        val anzeige = schreibweisen.mapValues { (z, m) ->
            m.entries.filter { schluessel(it.key) == z }.maxByOrNull { it.value }?.key ?: m.maxByOrNull { it.value }!!.key
        }
        return erg.map { e -> if (e.reihe == null) e else Erkannt(anzeige[ziel[schluessel(e.reihe)] ?: schluessel(e.reihe)] ?: e.reihe, e.folge) }
    }

    /** Erlaubter Datei-/Ordnername. */
    fun dateiname(s: String): String =
        s.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").replace(Regex("\\s{2,}"), " ").trim().trim('.').take(120).ifEmpty { "Video" }
}
