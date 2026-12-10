package es.vidacontigo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/* ---------- formas reutilizables ---------- */

private fun heartPath(ox: Float, oy: Float, s: Float): Path = Path().apply {
    moveTo(ox + 0.50f * s, oy + 0.92f * s)
    cubicTo(ox + 0.05f * s, oy + 0.60f * s, ox - 0.02f * s, oy + 0.25f * s, ox + 0.22f * s, oy + 0.12f * s)
    cubicTo(ox + 0.38f * s, oy + 0.04f * s, ox + 0.48f * s, oy + 0.16f * s, ox + 0.50f * s, oy + 0.24f * s)
    cubicTo(ox + 0.52f * s, oy + 0.16f * s, ox + 0.62f * s, oy + 0.04f * s, ox + 0.78f * s, oy + 0.12f * s)
    cubicTo(ox + 1.02f * s, oy + 0.25f * s, ox + 0.95f * s, oy + 0.60f * s, ox + 0.50f * s, oy + 0.92f * s)
    close()
}

private fun leafPath(bx: Float, by: Float, tx: Float, ty: Float, w: Float): Path {
    val dx = tx - bx
    val dy = ty - by
    val len = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val nx = -dy / len * w
    val ny = dx / len * w
    return Path().apply {
        moveTo(bx, by)
        cubicTo(bx + dx * 0.22f + nx, by + dy * 0.22f + ny, tx - dx * 0.24f + nx * 0.85f, ty - dy * 0.24f + ny * 0.85f, tx, ty)
        cubicTo(tx - dx * 0.24f - nx * 0.85f, ty - dy * 0.24f - ny * 0.85f, bx + dx * 0.22f - nx, by + dy * 0.22f - ny, bx, by)
        close()
    }
}

private fun shieldPath(s: Float, pad: Float = 0.08f): Path = Path().apply {
    val l = s * pad
    val r = s * (1f - pad)
    val cx = s * 0.5f
    moveTo(cx, s * 0.06f)
    lineTo(r, s * 0.20f)
    cubicTo(r, s * 0.58f, s * 0.80f, s * 0.80f, cx, s * 0.94f)
    cubicTo(s * 0.20f, s * 0.80f, l, s * 0.58f, l, s * 0.20f)
    close()
}

private fun DrawScope.clockFace(c: Offset, r: Float, ring: Color) {
    drawCircle(Color.White, r, c)
    drawCircle(ring, r * 0.84f, c, style = Stroke(r * 0.22f))
    drawLine(ring, c, Offset(c.x, c.y - r * 0.46f), strokeWidth = r * 0.16f, cap = StrokeCap.Round)
    drawLine(ring, c, Offset(c.x + r * 0.34f, c.y + r * 0.18f), strokeWidth = r * 0.16f, cap = StrokeCap.Round)
}

private fun diag(a: Color, b: Color, s: Float): Brush = Brush.linearGradient(listOf(a, b), Offset(0f, 0f), Offset(s, s))
private fun vert(a: Color, b: Color, y0: Float, y1: Float): Brush = Brush.linearGradient(listOf(a, b), Offset(0f, y0), Offset(0f, y1))

/* ---------- ilustraciones principales rediseñadas ---------- */

/** Logotipo profesional: insignia limpia con dos hojas y corazón protector. */
@Composable fun LogoMark(sz: Dp = 48.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawRoundRect(
            brush = diag(Color(0xFFE3F5EC), Color(0xFFC5EBDA), s),
            topLeft = Offset(s * 0.04f, s * 0.04f),
            size = Size(s * 0.92f, s * 0.92f),
            cornerRadius = CornerRadius(s * 0.28f)
        )
        val left = leafPath(s * 0.52f, s * 0.86f, s * 0.14f, s * 0.26f, s * 0.16f)
        val right = leafPath(s * 0.48f, s * 0.86f, s * 0.86f, s * 0.26f, s * 0.16f)
        drawPath(left, diag(Color(0xFF0B5A40), Color(0xFF17855E), s))
        drawPath(right, diag(Color(0xFF34B883), Color(0xFF17855E), s))
        drawPath(heartPath(s * 0.34f, s * 0.18f, s * 0.32f), diag(Color(0xFFFF6B6B), Color(0xFFD92D20), s))
        drawLine(Color.White.copy(alpha = 0.6f), Offset(s * 0.51f, s * 0.80f), Offset(s * 0.23f, s * 0.38f), strokeWidth = s * 0.022f, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.6f), Offset(s * 0.49f, s * 0.80f), Offset(s * 0.77f, s * 0.38f), strokeWidth = s * 0.022f, cap = StrokeCap.Round)
    }
}

@Composable fun SmileIcon(sz: Dp = 30.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val ink = Color(0xFF5A3A00)
        drawCircle(diag(Color(0xFFFFEA78), Color(0xFFFFB01F), s), s * 0.48f)
        drawCircle(Color.White.copy(alpha = 0.35f), s * 0.16f, Offset(s * 0.34f, s * 0.24f))
        drawCircle(ink, s * 0.068f, Offset(s * 0.35f, s * 0.41f))
        drawCircle(ink, s * 0.068f, Offset(s * 0.65f, s * 0.41f))
        drawArc(ink, 22f, 136f, false, Offset(s * 0.25f, s * 0.31f), Size(s * 0.50f, s * 0.44f), style = Stroke(s * 0.075f, cap = StrokeCap.Round))
    }
}

/** Píldora moderna con reloj de toma. */
@Composable fun PillArt(sz: Dp = 56.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawRoundRect(
            brush = diag(Color(0xFFD9EAFF), Color(0xFFB4D3FF), s),
            topLeft = Offset(s * 0.02f, s * 0.02f),
            size = Size(s * 0.96f, s * 0.96f),
            cornerRadius = CornerRadius(s * 0.30f)
        )
        val w = s * 0.60f
        val h = s * 0.26f
        val pivot = Offset(s * 0.46f, s * 0.45f)
        val tl = Offset(pivot.x - w / 2, pivot.y - h / 2)
        rotate(-38f, pivot) {
            drawRoundRect(Color.White, tl, Size(w, h), CornerRadius(h / 2))
            clipRect(tl.x, tl.y, tl.x + w / 2, tl.y + h) {
                drawRoundRect(Color(0xFF1D5FD6), tl, Size(w, h), CornerRadius(h / 2))
            }
            drawLine(
                Color.White.copy(alpha = 0.55f),
                Offset(tl.x + w * 0.14f, tl.y + h * 0.26f),
                Offset(tl.x + w * 0.44f, tl.y + h * 0.26f),
                strokeWidth = h * 0.14f,
                cap = StrokeCap.Round
            )
        }
        clockFace(Offset(s * 0.72f, s * 0.72f), s * 0.20f, Color(0xFF0E6B4E))
    }
}

/** Calendario moderno con anillas y reloj. */
@Composable fun CalendarArt(sz: Dp = 56.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawRoundRect(
            brush = diag(Color(0xFFFFECCC), Color(0xFFFFD38C), s),
            topLeft = Offset(s * 0.02f, s * 0.02f),
            size = Size(s * 0.96f, s * 0.96f),
            cornerRadius = CornerRadius(s * 0.30f)
        )
        val tl = Offset(s * 0.19f, s * 0.23f)
        val bs = Size(s * 0.56f, s * 0.52f)
        val cr = CornerRadius(s * 0.10f)
        drawRoundRect(Color.White, tl, bs, cr)
        clipRect(tl.x, tl.y, tl.x + bs.width, tl.y + bs.height * 0.30f) {
            drawRoundRect(Color(0xFFD93B30), tl, bs, cr)
        }
        for (x in listOf(0.33f, 0.61f)) {
            drawRoundRect(Color(0xFF8C1F18), Offset(s * x - s * 0.02f, s * 0.15f), Size(s * 0.04f, s * 0.12f), CornerRadius(s * 0.02f))
        }
        for (r in 0..1) for (c in 0..2) {
            val col = if (r == 0 && c == 2) Color(0xFFD93B30) else Color(0xFFD8D6D0)
            drawRoundRect(col, Offset(s * (0.26f + c * 0.15f), s * (0.46f + r * 0.13f)), Size(s * 0.10f, s * 0.08f), CornerRadius(s * 0.02f))
        }
        clockFace(Offset(s * 0.73f, s * 0.73f), s * 0.20f, Color(0xFFD97706))
    }
}

/** Asistente profesional: compañero digital cercano con visor luminoso y emblema de salud. */
@Composable fun RobotArt(w: Dp = 112.dp, h: Dp = 98.dp) {
    Canvas(Modifier.size(w, h)) {
        val cw = size.width
        val ch = size.height
        val cyan = Color(0xFF4BF2E6)
        // Antena superior
        drawLine(Color(0xFF5B4BB5), Offset(cw * 0.5f, ch * 0.02f), Offset(cw * 0.5f, ch * 0.12f), strokeWidth = ch * 0.045f, cap = StrokeCap.Round)
        drawCircle(Color(0xFF4BF2E6), ch * 0.055f, Offset(cw * 0.5f, ch * 0.04f))
        // Cuerpo suave
        drawRoundRect(
            vert(Color.White, Color(0xFFD8D4F5), ch * 0.68f, ch),
            Offset(cw * 0.27f, ch * 0.70f),
            Size(cw * 0.46f, ch * 0.30f),
            CornerRadius(cw * 0.16f)
        )
        // Auriculares
        drawCircle(Color(0xFF5B4BB5), ch * 0.13f, Offset(cw * 0.12f, ch * 0.42f))
        drawCircle(Color(0xFF5B4BB5), ch * 0.13f, Offset(cw * 0.88f, ch * 0.42f))
        // Cabeza redondeada
        drawRoundRect(
            vert(Color.White, Color(0xFFE7E4FA), ch * 0.10f, ch * 0.72f),
            Offset(cw * 0.15f, ch * 0.10f),
            Size(cw * 0.70f, ch * 0.61f),
            CornerRadius(ch * 0.26f)
        )
        // Visor oscuro
        drawRoundRect(Color(0xFF17203E), Offset(cw * 0.22f, ch * 0.19f), Size(cw * 0.56f, ch * 0.40f), CornerRadius(ch * 0.18f))
        // Ojos amables
        for (x in listOf(0.37f, 0.63f)) {
            drawArc(cyan, 200f, 140f, false, Offset(cw * x - cw * 0.06f, ch * 0.28f), Size(cw * 0.12f, ch * 0.12f), style = Stroke(ch * 0.045f, cap = StrokeCap.Round))
        }
        // Sonrisa
        drawArc(cyan, 20f, 140f, false, Offset(cw * 0.43f, ch * 0.37f), Size(cw * 0.14f, ch * 0.10f), style = Stroke(ch * 0.04f, cap = StrokeCap.Round))
        // Emblema pequeño en el pecho
        drawPath(heartPath(cw * 0.44f, ch * 0.77f, cw * 0.12f), Color(0xFF16A36E))
    }
}

/** Corazón profesional con aura y trazo ECG. */
@Composable fun HeartPulseArt(sz: Dp = 76.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawCircle(Color(0xFFFFD8DD), s * 0.48f)
        drawPath(heartPath(s * 0.10f, s * 0.10f, s * 0.80f), diag(Color(0xFFFF6B7A), Color(0xFFD92D20), s))
        val p = Path().apply {
            moveTo(s * 0.20f, s * 0.52f)
            lineTo(s * 0.36f, s * 0.52f)
            lineTo(s * 0.43f, s * 0.37f)
            lineTo(s * 0.54f, s * 0.66f)
            lineTo(s * 0.61f, s * 0.50f)
            lineTo(s * 0.80f, s * 0.50f)
        }
        drawPath(p, Color.White, style = Stroke(s * 0.055f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Chincheta GPS moderna con ondas. */
@Composable fun PinArt(sz: Dp = 54.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val cx = s * 0.5f
        val cy = s * 0.38f
        val r = s * 0.27f
        drawCircle(Color(0x33128056), s * 0.44f, Offset(cx, s * 0.66f))
        drawCircle(Color(0x22128056), s * 0.32f, Offset(cx, s * 0.72f))
        val br = diag(Color(0xFF28A36D), Color(0xFF0E6B4E), s)
        val tri = Path().apply {
            moveTo(cx - r * 0.88f, cy + r * 0.44f)
            lineTo(cx, s * 0.90f)
            lineTo(cx + r * 0.88f, cy + r * 0.44f)
            close()
        }
        drawPath(tri, br)
        drawCircle(br, r, Offset(cx, cy))
        drawCircle(Color.White, r * 0.40f, Offset(cx, cy))
    }
}

/** Escudo policial para el botón SOS de Policía (091). */
@Composable fun PoliceArt(sz: Dp = 56.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawPath(shieldPath(s), diag(Color(0xFF2563EB), Color(0xFF1E3A8A), s))
        drawPath(shieldPath(s, 0.13f), Color.White.copy(alpha = 0.22f), style = Stroke(s * 0.04f))
        // Estrella central
        val star = Path().apply {
            val cx = s * 0.50f; val cy = s * 0.48f
            val outer = s * 0.20f; val inner = s * 0.085f
            for (i in 0 until 10) {
                val angle = Math.toRadians((-90 + i * 36).toDouble())
                val rad = if (i % 2 == 0) outer else inner
                val px = cx + (rad * cos(angle)).toFloat()
                val py = cy + (rad * sin(angle)).toFloat()
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(star, Color(0xFFFACC15))
    }
}

/** Emblema médico para el botón SOS de Ambulancia (061). */
@Composable fun AmbulanceArt(sz: Dp = 56.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawCircle(Color.White, s * 0.46f)
        drawCircle(Color(0xFFFEE2E2), s * 0.41f)
        val red = Color(0xFFD92D20)
        drawRoundRect(red, Offset(s * 0.41f, s * 0.21f), Size(s * 0.18f, s * 0.58f), CornerRadius(s * 0.05f))
        drawRoundRect(red, Offset(s * 0.21f, s * 0.41f), Size(s * 0.58f, s * 0.18f), CornerRadius(s * 0.05f))
    }
}

/** Fondo rediseñado de la cabecera de Inicio: moderno, sereno y con alto contraste para personas mayores. */
@Composable fun HeroArt(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(
            Brush.linearGradient(
                listOf(Color(0xFF0A4D39), Color(0xFF127053), Color(0xFF289668)),
                Offset(0f, 0f),
                Offset(w, h)
            )
        )
        val sun = Offset(w * 0.84f, h * 0.22f)
        drawCircle(
            Brush.radialGradient(listOf(Color(0x55FFE694), Color(0x00FFE694)), sun, h * 0.85f),
            h * 0.85f,
            sun
        )
        drawCircle(Color.White.copy(alpha = 0.06f), h * 0.42f, Offset(w * 0.90f, h * 0.18f))
        drawCircle(Color.White.copy(alpha = 0.05f), h * 0.28f, Offset(w * 0.72f, h * 0.10f))
        val wave1 = Path().apply {
            moveTo(0f, h * 0.84f)
            cubicTo(w * 0.28f, h * 0.64f, w * 0.62f, h * 0.98f, w, h * 0.66f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(wave1, Color(0x28FFFFFF))
        val wave2 = Path().apply {
            moveTo(0f, h * 0.94f)
            cubicTo(w * 0.36f, h * 0.78f, w * 0.70f, h * 1.02f, w, h * 0.82f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(wave2, Color(0x33063829))
        drawPath(leafPath(w * 0.86f, h * 1.02f, w * 0.74f, h * 0.34f, w * 0.036f), Color(0x7734C085))
        drawPath(leafPath(w * 0.90f, h * 1.02f, w * 0.97f, h * 0.28f, w * 0.032f), Color(0x8852D69E))
    }
}

/* ---------- iconos de navegación y acciones ---------- */

@Composable fun IcHome(color: Color, cut: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val body = Path().apply {
            moveTo(s * 0.5f, s * 0.10f); lineTo(s * 0.92f, s * 0.48f); lineTo(s * 0.80f, s * 0.48f); lineTo(s * 0.80f, s * 0.90f)
            lineTo(s * 0.20f, s * 0.90f); lineTo(s * 0.20f, s * 0.48f); lineTo(s * 0.08f, s * 0.48f); close()
        }
        drawPath(body, color)
        drawRoundRect(cut, Offset(s * 0.41f, s * 0.58f), Size(s * 0.18f, s * 0.32f), CornerRadius(s * 0.05f))
    }
}

@Composable fun IcRobot(color: Color, cut: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawLine(color, Offset(s * 0.5f, s * 0.08f), Offset(s * 0.5f, s * 0.22f), strokeWidth = s * 0.07f, cap = StrokeCap.Round)
        drawRoundRect(color, Offset(s * 0.12f, s * 0.22f), Size(s * 0.76f, s * 0.62f), CornerRadius(s * 0.22f))
        drawRoundRect(color, Offset(s * 0.03f, s * 0.42f), Size(s * 0.07f, s * 0.22f), CornerRadius(s * 0.035f))
        drawRoundRect(color, Offset(s * 0.90f, s * 0.42f), Size(s * 0.07f, s * 0.22f), CornerRadius(s * 0.035f))
        drawCircle(cut, s * 0.07f, Offset(s * 0.36f, s * 0.46f))
        drawCircle(cut, s * 0.07f, Offset(s * 0.64f, s * 0.46f))
        drawArc(cut, 20f, 140f, false, Offset(s * 0.38f, s * 0.50f), Size(s * 0.24f, s * 0.16f), style = Stroke(s * 0.055f, cap = StrokeCap.Round))
    }
}

@Composable fun IcHeart(color: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawPath(heartPath(s * 0.02f, s * 0.04f, s * 0.96f), color)
    }
}

@Composable fun IcCalendar(color: Color, cut: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawRoundRect(color, Offset(s * 0.10f, s * 0.18f), Size(s * 0.80f, s * 0.74f), CornerRadius(s * 0.16f))
        drawRoundRect(color, Offset(s * 0.28f, s * 0.06f), Size(s * 0.09f, s * 0.20f), CornerRadius(s * 0.045f))
        drawRoundRect(color, Offset(s * 0.63f, s * 0.06f), Size(s * 0.09f, s * 0.20f), CornerRadius(s * 0.045f))
        drawRect(cut, Offset(s * 0.10f, s * 0.38f), Size(s * 0.80f, s * 0.05f))
        for (r in 0..1) for (c in 0..2) {
            drawRoundRect(cut, Offset(s * (0.22f + c * 0.22f), s * (0.50f + r * 0.20f)), Size(s * 0.12f, s * 0.11f), CornerRadius(s * 0.03f))
        }
    }
}

/** Ruedita de Ajustes limpia y clara. */
@Composable fun IcGear(color: Color, cut: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val cx = s * 0.5f
        val cy = s * 0.5f
        for (i in 0 until 8) {
            rotate(i * 45f, Offset(cx, cy)) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(cx - s * 0.085f, s * 0.06f),
                    size = Size(s * 0.17f, s * 0.22f),
                    cornerRadius = CornerRadius(s * 0.05f)
                )
            }
        }
        drawCircle(color, s * 0.33f, Offset(cx, cy))
        drawCircle(cut, s * 0.15f, Offset(cx, cy))
    }
}

@Composable fun IcFamily(color: Color, sz: Dp = 24.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawCircle(color, s * 0.16f, Offset(s * 0.36f, s * 0.30f))
        drawArc(color, 180f, 180f, true, Offset(s * 0.12f, s * 0.52f), Size(s * 0.48f, s * 0.54f))
        drawCircle(color.copy(alpha = 0.8f), s * 0.13f, Offset(s * 0.70f, s * 0.36f))
        drawArc(color.copy(alpha = 0.8f), 180f, 180f, true, Offset(s * 0.52f, s * 0.56f), Size(s * 0.38f, s * 0.46f))
    }
}

@Composable fun IcBack(color: Color, sz: Dp = 22.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val p = Path().apply {
            moveTo(s * 0.62f, s * 0.20f)
            lineTo(s * 0.30f, s * 0.50f)
            lineTo(s * 0.62f, s * 0.80f)
        }
        drawPath(p, color, style = Stroke(s * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable fun IcMic(color: Color, sz: Dp = 24.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawRoundRect(color, Offset(s * 0.36f, s * 0.06f), Size(s * 0.28f, s * 0.50f), CornerRadius(s * 0.14f))
        drawArc(color, 0f, 180f, false, Offset(s * 0.22f, s * 0.26f), Size(s * 0.56f, s * 0.46f), style = Stroke(s * 0.08f, cap = StrokeCap.Round))
        drawLine(color, Offset(s * 0.5f, s * 0.72f), Offset(s * 0.5f, s * 0.90f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
        drawLine(color, Offset(s * 0.34f, s * 0.92f), Offset(s * 0.66f, s * 0.92f), strokeWidth = s * 0.08f, cap = StrokeCap.Round)
    }
}

@Composable fun IcCheck(color: Color, sz: Dp = 22.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val p = Path().apply { moveTo(s * 0.18f, s * 0.54f); lineTo(s * 0.42f, s * 0.76f); lineTo(s * 0.84f, s * 0.26f) }
        drawPath(p, color, style = Stroke(s * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable fun IcChevron(color: Color, sz: Dp = 20.dp, left: Boolean = false) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val a = if (left) 0.65f else 0.35f
        val b = if (left) 0.32f else 0.68f
        val p = Path().apply { moveTo(s * a, s * 0.2f); lineTo(s * b, s * 0.5f); lineTo(s * a, s * 0.8f) }
        drawPath(p, color, style = Stroke(s * 0.12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable fun IcWarning(sz: Dp, fill: Color, mark: Color) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val tri = Path().apply { moveTo(s * 0.5f, s * 0.10f); lineTo(s * 0.92f, s * 0.84f); lineTo(s * 0.08f, s * 0.84f); close() }
        drawPath(tri, fill)
        drawPath(tri, fill, style = Stroke(s * 0.08f, join = StrokeJoin.Round))
        drawLine(mark, Offset(s * 0.5f, s * 0.36f), Offset(s * 0.5f, s * 0.57f), strokeWidth = s * 0.10f, cap = StrokeCap.Round)
        drawCircle(mark, s * 0.055f, Offset(s * 0.5f, s * 0.71f))
    }
}

@Composable fun IcPhone(color: Color, sz: Dp = 24.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawRoundRect(color, Offset(s * 0.28f, s * 0.06f), Size(s * 0.44f, s * 0.88f), CornerRadius(s * 0.10f), style = Stroke(s * 0.08f))
        drawLine(color, Offset(s * 0.43f, s * 0.80f), Offset(s * 0.57f, s * 0.80f), strokeWidth = s * 0.07f, cap = StrokeCap.Round)
    }
}

@Composable fun IcList(color: Color, cut: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        drawRoundRect(color, Offset(s * 0.14f, s * 0.10f), Size(s * 0.72f, s * 0.80f), CornerRadius(s * 0.14f))
        for (i in 0..2) {
            val y = s * (0.31f + i * 0.20f)
            drawCircle(cut, s * 0.045f, Offset(s * 0.30f, y))
            drawLine(cut, Offset(s * 0.41f, y), Offset(s * 0.72f, y), strokeWidth = s * 0.07f, cap = StrokeCap.Round)
        }
    }
}

@Composable fun IcMap(color: Color, cut: Color, sz: Dp = 26.dp) {
    Canvas(Modifier.size(sz)) {
        val s = size.minDimension
        val p = Path().apply {
            moveTo(s * 0.50f, s * 0.08f)
            cubicTo(s * 0.76f, s * 0.08f, s * 0.84f, s * 0.36f, s * 0.50f, s * 0.90f)
            cubicTo(s * 0.16f, s * 0.36f, s * 0.24f, s * 0.08f, s * 0.50f, s * 0.08f)
            close()
        }
        drawPath(p, color)
        drawCircle(cut, s * 0.14f, Offset(s * 0.50f, s * 0.37f))
    }
}
