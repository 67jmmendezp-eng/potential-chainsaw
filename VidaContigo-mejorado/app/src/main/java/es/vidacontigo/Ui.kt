@file:OptIn(ExperimentalMaterial3Api::class)
package es.vidacontigo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Paleta profesional, cálida y muy legible (o blanco/negro en alto contraste). */
object Pal {
    val hc: Boolean get() = Store.contrast
    val ink: Color get() = if (hc) Color.Black else Color(0xFF14342B)
    val sub: Color get() = if (hc) Color.Black else Color(0xFF4B625A)
    val green: Color get() = if (hc) Color.Black else Color(0xFF0E6B4E)
    val nav: Color get() = if (hc) Color.Black else Color(0xFF456258)
    val red: Color get() = if (hc) Color(0xFF9A0000) else Color(0xFFD92D20)
    val blue: Color get() = if (hc) Color.Black else Color(0xFF1D4ED8)
    val accent: Color get() = if (hc) Color.Black else Color(0xFFD97706)
    val soft: Color get() = if (hc) Color.White else Color(0xFFE5F2EC)
    val cardBorder: Color get() = if (hc) Color.Black else Color(0x1814342B)

    fun bg(): Brush = if (hc) SolidColor(Color.White)
    else Brush.verticalGradient(listOf(Color(0xFFE0F1E8), Color(0xFFF9F7EE), Color(0xFFE8F3ED)))

    fun primary(): Brush = if (hc) SolidColor(Color.Black)
    else Brush.linearGradient(listOf(Color(0xFF198762), Color(0xFF0B5F45)))

    fun tint(a: Color, b: Color): Brush = if (hc) SolidColor(Color.White) else Brush.linearGradient(listOf(a, b))
}

/** Tamaño de letra escalable pero acotado para botones/barras fijas. */
fun capSp(base: Float, maxScale: Float): TextUnit = (base * minOf(Store.scale, maxScale) / Store.scale).sp

/** Tarjeta ligera optimizada para móviles gama baja (sin capas de sombra costosas al hacer scroll). */
@Composable fun Glass(
    brush: Brush,
    modifier: Modifier = Modifier,
    radius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(radius)
    var m = modifier
        .clip(shape)
        .background(brush)
        .border(if (Pal.hc) 2.dp else 1.dp, Pal.cardBorder, shape)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Column(m.padding(16.dp), content = content)
}

@Composable fun PillButton(
    text: String,
    brush: Brush,
    fg: Color,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    border: Color? = null,
    fontSize: TextUnit = 18.sp,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    var m = modifier.heightIn(min = 52.dp).clip(shape).background(brush)
    if (border != null) m = m.border(1.5.dp, border, shape) else if (Pal.hc) m = m.border(2.dp, Color.Black, shape)
    Row(
        m.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) { icon(); Spacer(Modifier.width(8.dp)) }
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = fontSize, textAlign = TextAlign.Center)
    }
}

@Composable fun Card2(content: @Composable ColumnScope.() -> Unit) =
    Glass(SolidColor(Color.White.copy(alpha = 0.96f)), Modifier.fillMaxWidth().padding(vertical = 6.dp), content = content)

@Composable fun Big(text: String, primary: Boolean = true, onClick: () -> Unit) {
    val m = Modifier.fillMaxWidth().padding(top = 8.dp)
    if (primary) PillButton(text, Pal.primary(), Color.White, m, onClick = onClick)
    else PillButton(text, SolidColor(Color.White), Pal.green, m, border = if (Pal.hc) Color.Black else Color(0xFFB9CFC5), onClick = onClick)
}

@Composable fun Label(t: String) =
    Text(t.uppercase(), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Pal.green, letterSpacing = 0.8.sp)

@Composable fun StatusChip(text: String, bg: Color, fg: Color, icon: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { icon(); Spacer(Modifier.width(6.dp)) }
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White,
    focusedBorderColor = Pal.green,
    unfocusedBorderColor = if (Pal.hc) Color.Black else Color(0xFFB9CFC5)
)

val FieldShape = RoundedCornerShape(18.dp)

/** Cabecera con logotipo, ruedita de Ajustes y botón SOS. */
@Composable fun Header(onSettings: () -> Unit, onSos: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LogoMark(46.dp)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text("VidaContigo", color = Pal.green, fontSize = capSp(23f, 1.15f), fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text("Tu bienestar, nuestra prioridad", color = Pal.sub, fontSize = capSp(11.5f, 1.15f), fontStyle = FontStyle.Italic, maxLines = 1)
        }
        Spacer(Modifier.width(6.dp))
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(if (Pal.hc) 2.dp else 1.dp, Pal.cardBorder, CircleShape)
                .clickable(role = Role.Button, onClick = onSettings),
            contentAlignment = Alignment.Center
        ) {
            IcGear(Pal.green, Color.White, 25.dp)
        }
        Spacer(Modifier.width(8.dp))
        PillButton(
            "SOS",
            SolidColor(Pal.red),
            Color.White,
            icon = { IcWarning(22.dp, Color.White, Pal.red) },
            fontSize = capSp(16f, 1.15f),
            onClick = onSos
        )
    }
}

/** Barra inferior de 6 secciones compactas y legibles (Inicio, IA, Salud, Agenda, Lista, Mapas). */
@Composable fun NavBar(tab: Int, onTab: (Int) -> Unit) {
    val labels = listOf("Inicio", "IA", "Salud", "Agenda", "Lista", "Mapas")
    val shape = RoundedCornerShape(28.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .clip(shape)
            .background(Color.White)
            .border(if (Pal.hc) 2.dp else 1.dp, Pal.cardBorder, shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        labels.forEachIndexed { i, l ->
            val sel = tab == i
            val bgColor by animateColorAsState(if (sel) Pal.green else Color.Transparent, tween(200), label = "navBg")
            val fgColor by animateColorAsState(if (sel) Color.White else Pal.nav, tween(200), label = "navFg")
            val cutColor = if (sel) Pal.green else Color.White
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 1.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(bgColor)
                    .clickable(role = Role.Tab) { onTab(i) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (i) {
                    0 -> IcHome(fgColor, cutColor, 22.dp)
                    1 -> IcRobot(fgColor, cutColor, 22.dp)
                    2 -> IcHeart(fgColor, 22.dp)
                    3 -> IcCalendar(fgColor, cutColor, 22.dp)
                    4 -> IcList(fgColor, cutColor, 22.dp)
                    else -> IcMap(fgColor, cutColor, 22.dp)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    l,
                    color = fgColor,
                    fontSize = capSp(10.5f, 1.15f),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
