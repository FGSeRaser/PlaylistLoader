package de.fgseraser.playlistloader

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Welche Videos schon geladen sind (je Format) – für „Nur neue laden“. – FGSeRaser */
object Geladen {
    private lateinit var p: SharedPreferences
    private val ids = HashSet<String>()
    val anzahl = MutableStateFlow(0)

    fun init(ctx: Context) {
        p = ctx.getSharedPreferences("geladen", Context.MODE_PRIVATE)
        ids.addAll(p.getStringSet("ids", emptySet()) ?: emptySet())
        anzahl.value = ids.size
    }

    @Synchronized
    fun hat(f: Format, id: String): Boolean = "${f.name}:$id" in ids

    @Synchronized
    fun merke(f: Format, id: String) {
        if (ids.add("${f.name}:$id")) {
            p.edit().putStringSet("ids", HashSet(ids)).apply()
            anzahl.value = ids.size
        }
    }
}

/**
 * Deine eigenen Änderungen an der Sortierung (Video verschoben, Ordner umbenannt) –
 * bleiben erhalten, wenn die Playlist später neu gelesen wird. – FGSeRaser
 */
object Zuordnung {
    private lateinit var p: SharedPreferences
    private const val TRENN = '\u001F'

    fun init(ctx: Context) { p = ctx.getSharedPreferences("zuordnung", Context.MODE_PRIVATE) }

    /** Eigene Zuordnung eines Videos: (Ordner oder null = Hauptordner, Folge). null = keine. */
    fun hole(id: String): Pair<String?, Int?>? {
        val s = p.getString(id, null) ?: return null
        val i = s.lastIndexOf(TRENN)
        if (i < 0) return null
        val reihe = s.substring(0, i).ifEmpty { null }
        return (reihe?.let { name(it) }) to s.substring(i + 1).toIntOrNull()
    }

    fun setze(id: String, reihe: String?, folge: Int?) {
        p.edit().putString(id, (reihe ?: "") + TRENN + (folge?.toString() ?: "")).apply()
    }

    /** Ordner umbenannt: alter Name -> neuer Name (gilt auch für neue Folgen, die später dazukommen). */
    fun umbenannt(alt: String, neu: String) {
        if (alt == neu) return
        // der neue Name zeigt selbst nirgends mehr hin -> keine Kreise
        p.edit().putString("name:$alt", neu).remove("name:$neu").apply()
    }

    /** Aktueller Name eines (automatisch erkannten) Ordners nach allen Umbenennungen. */
    fun name(reihe: String): String {
        var n = reihe
        repeat(8) { n = p.getString("name:$n", null)?.takeIf { it != n } ?: return n }
        return n
    }
}

/** Eine gemerkte Playlist. */
data class Gemerkt(val url: String, val titel: String, val anzahl: Int, val zeit: Long)

/** „Meine Playlists“ – mit einem Tipp nach neuen Videos schauen. – FGSeRaser */
object Playlists {
    val liste = MutableStateFlow<List<Gemerkt>>(emptyList())
    private lateinit var p: SharedPreferences

    fun init(ctx: Context) {
        p = ctx.getSharedPreferences("einstellungen", Context.MODE_PRIVATE)
        liste.value = try {
            val a = JSONArray(p.getString("playlists", "[]"))
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Gemerkt(o.getString("url"), o.optString("titel"), o.optInt("anzahl"), o.optLong("zeit"))
            }
        } catch (_: Exception) { emptyList() }
    }

    /** Playlist-ID aus dem Link („list=…“), damit derselbe Link nicht doppelt auftaucht. */
    fun schluessel(url: String): String = Regex("[?&]list=([\\w-]+)").find(url)?.groupValues?.get(1) ?: url.trim()

    fun istPlaylist(url: String): Boolean = Regex("[?&]list=[\\w-]+").containsMatchIn(url)

    fun merke(url: String, titel: String, anzahl: Int) {
        val k = schluessel(url)
        liste.value = listOf(Gemerkt(url.trim(), titel, anzahl, System.currentTimeMillis())) + liste.value.filter { schluessel(it.url) != k }
        schreibe()
    }

    fun entferne(url: String) {
        val k = schluessel(url)
        liste.value = liste.value.filter { schluessel(it.url) != k }
        schreibe()
    }

    private fun schreibe() {
        val a = JSONArray()
        liste.value.forEach { g -> a.put(JSONObject().put("url", g.url).put("titel", g.titel).put("anzahl", g.anzahl).put("zeit", g.zeit)) }
        p.edit().putString("playlists", a.toString()).apply()
    }
}
