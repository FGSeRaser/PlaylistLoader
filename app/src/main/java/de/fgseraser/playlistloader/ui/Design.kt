package de.fgseraser.playlistloader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.content.Context
import de.fgseraser.playlistloader.tr
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Ein Farb-Design. */
data class Thema(
    val id: String, val name: () -> String, val hell: Boolean,
    val hintergrund: Long, val karte: Long, val karteHell: Long,
    val akzent: Long, val akzentHell: Long, val zweit: Long, val text: Long, val grau: Long
)

/** Alle Designs der App – unter ⚙️ umschaltbar. – FGSeRaser */
object Designs {
    val alle = listOf(
        Thema("koralle", { tr("Koralle", "Coral") }, false, 0xFF121016, 0xFF1C1822, 0xFF27202F, 0xFFFF5A6E, 0xFFFFD0D6, 0xFFFFB04D, 0xFFF3ECF5, 0xFF9E92A8),
        Thema("eis", { tr("Eis", "Ice") }, false, 0xFF0E1720, 0xFF16232F, 0xFF1D2E3D, 0xFF66C0F4, 0xFFB8E4FF, 0xFFFF8A3D, 0xFFE6F1F8, 0xFF8FA6B8),
        Thema("neon", { "Neon" }, false, 0xFF07070D, 0xFF12121F, 0xFF1B1B2E, 0xFF00F0FF, 0xFFA8FBFF, 0xFFFF2BD6, 0xFFEFF6FF, 0xFF8A8FB5),
        Thema("wald", { tr("Wald", "Forest") }, false, 0xFF0D1410, 0xFF15201A, 0xFF1E2C24, 0xFF4CD38A, 0xFFC4F5D9, 0xFFF2C14E, 0xFFE8F3EC, 0xFF8EA898),
        Thema("sonne", { tr("Sonnenuntergang", "Sunset") }, false, 0xFF170E0A, 0xFF231510, 0xFF301D16, 0xFFFF7A3D, 0xFFFFD3B8, 0xFFFFD54F, 0xFFF8EEE8, 0xFFAA9286),
        Thema("galaxie", { tr("Galaxie", "Galaxy") }, false, 0xFF0F0B1A, 0xFF1A1430, 0xFF241C42, 0xFFB388FF, 0xFFE3D4FF, 0xFF64FFDA, 0xFFF0EBFF, 0xFF9A90B8),
        Thema("hell", { tr("Hell", "Light") }, true, 0xFFF4F5F8, 0xFFFFFFFF, 0xFFEDEFF4, 0xFFE0344B, 0xFF8A1526, 0xFFE07B00, 0xFF1C1E24, 0xFF666B78),
    )
    var aktuell by mutableStateOf(alle[0])
        private set

    fun init(ctx: Context) {
        val id = ctx.getSharedPreferences("einstellungen", Context.MODE_PRIVATE).getString("design", "koralle")
        aktuell = alle.firstOrNull { it.id == id } ?: alle[0]
    }

    fun setze(ctx: Context, t: Thema) {
        aktuell = t
        ctx.getSharedPreferences("einstellungen", Context.MODE_PRIVATE).edit().putString("design", t.id).apply()
    }
}

/** Farben vom aktuellen Design (ändern sich sofort beim Umschalten). */
object Farbe {
    private val t get() = Designs.aktuell
    val Hintergrund get() = Color(t.hintergrund)
    val Karte get() = Color(t.karte)
    val KarteHell get() = Color(t.karteHell)
    val Eis get() = Color(t.akzent)
    val EisHell get() = Color(t.akzentHell)
    val Feuer get() = Color(t.zweit)
    val Gruen get() = if (t.hell) Color(0xFF1E9E5A) else Color(0xFF4CD38A)
    val Rot get() = if (t.hell) Color(0xFFD32F2F) else Color(0xFFFF6B6B)
    val Text get() = Color(t.text)
    val Grau get() = Color(t.grau)
    val AufAkzent get() = if (t.hell) Color.White else Color(0xFF14080B)
}

@Composable
fun WosTheme(inhalt: @Composable () -> Unit) {
    val schema = if (Designs.aktuell.hell) lightColorScheme(
        primary = Farbe.Eis, onPrimary = Color.White, secondary = Farbe.Feuer, onSecondary = Color.White,
        background = Farbe.Hintergrund, onBackground = Farbe.Text, surface = Farbe.Karte, onSurface = Farbe.Text,
        surfaceVariant = Farbe.KarteHell, onSurfaceVariant = Farbe.Grau, surfaceContainer = Farbe.Karte, error = Farbe.Rot,
    ) else darkColorScheme(
        primary = Farbe.Eis, onPrimary = Farbe.AufAkzent, secondary = Farbe.Feuer, onSecondary = Color.Black,
        background = Farbe.Hintergrund, onBackground = Farbe.Text, surface = Farbe.Karte, onSurface = Farbe.Text,
        surfaceVariant = Farbe.KarteHell, onSurfaceVariant = Farbe.Grau, surfaceContainer = Farbe.Karte, error = Farbe.Rot,
    )
    MaterialTheme(colorScheme = schema, content = inhalt)
}

@Composable
fun Karte(modifier: Modifier = Modifier, akzent: Color? = null, inhalt: @Composable ColumnScope.() -> Unit) {
    val form = RoundedCornerShape(18.dp)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .background(Brush.verticalGradient(listOf(Farbe.KarteHell, Farbe.Karte)), form)
            .border(1.dp, (akzent ?: Farbe.Eis).copy(alpha = if (akzent != null) 0.7f else 0.18f), form)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = inhalt
    )
}

@Composable
fun Titel(text: String, symbol: String = "") {
    Text((if (symbol.isNotEmpty()) "$symbol  " else "") + text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Farbe.EisHell)
}

@Composable
fun Klein(text: String, farbe: Color = Farbe.Grau) { Text(text, fontSize = 13.sp, color = farbe, lineHeight = 18.sp) }

@Composable
fun GrosserKnopf(text: String, modifier: Modifier = Modifier, farbe: Color = Farbe.Eis, aktiv: Boolean = true, klick: () -> Unit) {
    Button(
        onClick = klick, enabled = aktiv, modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = farbe, contentColor = if (farbe.luminance() > 0.45f) Color(0xFF14080B) else Color.White)
    ) { Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2) }
}

@Composable
fun FlacherKnopf(text: String, modifier: Modifier = Modifier, klick: () -> Unit) {
    OutlinedButton(onClick = klick, modifier = modifier, shape = RoundedCornerShape(12.dp)) { Text(text, color = Farbe.EisHell) }
}

@Composable
fun Wert(beschriftung: String, wert: String, farbe: Color = Farbe.EisHell) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(beschriftung, color = Farbe.Grau, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(wert, color = farbe, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

fun Int.punkte(): String = "%,d".format(this).replace(',', '.')

fun Modifier.clickableOhneWelle(klick: () -> Unit): Modifier = this.clickable(onClick = klick)
