@file:OptIn(ExperimentalMaterial3Api::class)
package es.vidacontigo

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ES = Locale("es", "ES")
private val HHMM = DateTimeFormatter.ofPattern("HH:mm")
private val HHMMSS = DateTimeFormatter.ofPattern("HH:mm:ss")
private val DATE_FMT = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES)
private val MONTH_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", ES)

private val DAILY_QUOTES = listOf(
    "Cada día es una nueva oportunidad para sonreír.",
    "Hoy es un buen día para cuidarte y disfrutar con calma.",
    "Tu experiencia y tu cariño iluminan a quienes te rodean.",
    "Paso a paso, todo se consigue con tranquilidad.",
    "Regálate hoy un momento bonito para ti.",
    "La vida se disfruta más cuando nos cuidamos con amor.",
    "Siempre hay un motivo para agradecer y seguir adelante.",
    "Hoy será un gran día: confía en tu ritmo.",
    "Una sonrisa tuya alegra el día de tu familia.",
    "Cuidar tu salud hoy es quererte mucho.",
    "Cada mañana trae algo bueno por descubrir.",
    "Con calma y buena compañía todo es más fácil.",
    "Tu bienestar es lo más importante hoy y siempre.",
    "Disfruta de las pequeñas cosas que hacen grande el día.",
    "Eres valioso y tu familia te quiere mucho.",
    "Respira hondo, sonríe y vive el presente.",
    "Hoy mereces paz, alegría y buenos momentos.",
    "Pequeños cuidados cada día hacen una gran diferencia.",
    "Lo mejor de cada día empieza con una buena actitud.",
    "Nunca es tarde para aprender algo nuevo y sonreír.",
    "Que hoy te acompañen la serenidad y la alegría."
)

fun dailyMotivationalQuote(date: LocalDate = LocalDate.now()): String {
    val idx = ((date.toEpochDay() % DAILY_QUOTES.size) + DAILY_QUOTES.size) % DAILY_QUOTES.size
    return DAILY_QUOTES[idx.toInt()]
}

fun pickTime(c: Context, onPick: (LocalTime) -> Unit) =
    TimePickerDialog(c, { _, h, m -> onPick(LocalTime.of(h, m)) }, 9, 0, true).show()

@Composable fun Title(t: String) =
    Text(t, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink, modifier = Modifier.padding(bottom = 4.dp))

@Composable fun Sub(t: String) = Text(t, fontSize = 15.sp, color = Pal.sub)

/* ======================= INICIO ======================= */

/** Reloj aislado con segundos: solo recompone este texto cada segundo sin redibujar HeroArt (óptimo para gama baja). */
@Composable
private fun LiveClock() {
    var now by remember { mutableStateOf(LocalTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            delay(1000L)
        }
    }
    Text(
        now.format(HHMMSS),
        color = Color.White,
        fontSize = capSp(44f, 1.05f),
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1
    )
}

@Composable
fun Hero(name: String) {
    val today = LocalDate.now()
    val shape = RoundedCornerShape(28.dp)
    val dateText = remember(today) { today.format(DATE_FMT).replaceFirstChar { it.uppercase() } }
    val quote = remember(today) { dailyMotivationalQuote(today) }
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (Pal.hc) SolidColor(Color.Black) else SolidColor(Color(0xFF0E6B4E)))
            .then(if (Pal.hc) Modifier.border(2.dp, Color.Black, shape) else Modifier)
    ) {
        if (!Pal.hc) HeroArt(Modifier.matchParentSize())
        Column(Modifier.padding(20.dp)) {
            LiveClock()
            Text(dateText, color = Color.White.copy(alpha = 0.92f), fontSize = 17.sp)
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth(0.55f).height(1.dp).background(Color.White.copy(alpha = 0.35f)))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (name.isBlank()) "¡Hola!" else "¡Hola, $name!",
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.width(8.dp))
                SmileIcon(30.dp)
            }
            Spacer(Modifier.height(2.dp))
            Text(
                quote,
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 16.5.sp
            )
        }
    }
}

@Composable
fun MiniCard(
    brush: Brush,
    art: @Composable () -> Unit,
    label: String,
    title: String,
    sub: String,
    button: String,
    buttonBrush: Brush,
    modifier: Modifier,
    onCard: () -> Unit,
    onButton: () -> Unit
) {
    Glass(brush, modifier, radius = 24.dp, onClick = onCard) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            art()
            Spacer(Modifier.width(8.dp))
            Label(label)
        }
        Spacer(Modifier.height(10.dp))
        Text(title, color = Pal.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2)
        Text(sub, color = Pal.sub, fontSize = 15.sp, maxLines = 2)
        Spacer(Modifier.weight(1f))
        PillButton(button, buttonBrush, Color.White, Modifier.fillMaxWidth().padding(top = 10.dp), fontSize = capSp(15.5f, 1.15f), onClick = onButton)
    }
}

@Composable
fun Home(go: (Int) -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }

    val nx by remember(today) {
        derivedStateOf { Store.doses(today).firstOrNull { it.state == 'P' } }
    }
    val up by remember(today) {
        derivedStateOf { Store.rems.filter { Store.occurs(it, today) && !Store.isDone(it, today) }.minByOrNull { it.time ?: LocalTime.MAX } }
    }
    val pref = Store.preferredContact
    var sendingLoc by remember { mutableStateOf(false) }
    var locFeedback by remember { mutableStateOf<String?>(null) }

    val orange = remember(Pal.hc) {
        if (Pal.hc) SolidColor(Color.Black) else Brush.linearGradient(listOf(Color(0xFFF5A53A), Color(0xFFD97706)))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Hero(Store.userName)
        Spacer(Modifier.height(12.dp))

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniCard(
                Pal.tint(Color(0xFFE4EFFC), Color(0xFFCEE0FC)),
                { PillArt(50.dp) },
                "Próxima dosis",
                nx?.med?.name ?: "Todo al día",
                if (nx != null) "Hoy · ${nx!!.time.format(HHMM)}" else "Sin tomas pendientes",
                if (nx != null) "Ya la tomé" else "Ver salud",
                Pal.primary(),
                Modifier.weight(1f).fillMaxHeight(),
                { go(2) },
                { if (nx != null) Store.take(ctx, nx!!, "T") else go(2) }
            )
            MiniCard(
                Pal.tint(Color(0xFFFFF1D9), Color(0xFFFFE0AD)),
                { CalendarArt(50.dp) },
                "Próximo evento",
                up?.let { it.title.ifBlank { it.time?.format(HHMM) ?: "Alarma" } } ?: "Sin avisos",
                if (up != null) {
                    val tStr = up!!.time?.format(HHMM)
                    if (up!!.title.isBlank()) "Hoy · Alarma" else "Hoy · ${tStr ?: "todo el día"}"
                } else "Hoy está libre",
                if (up != null) "Ver detalles" else "Abrir agenda",
                orange,
                Modifier.weight(1f).fillMaxHeight(),
                { go(3) },
                { go(3) }
            )
        }

        Spacer(Modifier.height(12.dp))
        Glass(Pal.tint(Color(0xFFECE3FF), Color(0xFFD4C4FF)), Modifier.fillMaxWidth(), onClick = { go(1) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RobotArt(100.dp, 88.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Asistente ${Store.assistantName}", color = Pal.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Pide alarmas, citas, listas, mapas o llamadas.", color = Pal.sub, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    PillButton(
                        "Hablar",
                        SolidColor(if (Pal.hc) Color.Black else Color(0xFF4B3A9E)),
                        Color.White,
                        icon = { IcMic(Color.White, 20.dp) }
                    ) {
                        Store.autoMic = true
                        go(1)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Glass(Pal.tint(Color(0xFFFFE6E9), Color(0xFFFFCBD1)), Modifier.fillMaxWidth(), onClick = { go(2) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeartPulseArt(72.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tu salud", color = Pal.ink, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Tu medicación y tus tomas, siempre a mano.", color = Pal.sub, fontSize = 15.sp)
                }
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    IcChevron(Pal.ink, 20.dp)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Glass(Pal.tint(Color(0xFFECF7E0), Color(0xFFD6ECC0)), Modifier.fillMaxWidth(), radius = 24.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PinArt(50.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Enviar ubicación exacta a familia", color = Pal.ink, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        if (pref != null) "Contacto preferente: ${pref.name}"
                        else "Elige un contacto preferente en Ajustes para envío automático.",
                        color = Pal.sub,
                        fontSize = 14.sp
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            PillButton(
                text = if (sendingLoc) "Obteniendo GPS…" else if (pref != null && Store.autoSendLocation) "Enviar ubicación automática" else "Enviar ubicación ahora",
                brush = Pal.primary(),
                fg = Color.White,
                modifier = Modifier.fillMaxWidth(),
                fontSize = 16.sp
            ) {
                if (!sendingLoc) {
                    sendingLoc = true
                    scope.launch {
                        val (_, msg) = DeviceActions.sendLocationToFamily(ctx)
                        locFeedback = msg
                        sendingLoc = false
                    }
                }
            }
            if (pref == null) {
                PillButton(
                    text = "Elegir contacto preferente",
                    brush = SolidColor(Color.White),
                    fg = Pal.green,
                    border = Pal.cardBorder,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    fontSize = 15.sp
                ) { onOpenSettings() }
            }
            AnimatedVisibility(visible = locFeedback != null, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    locFeedback.orEmpty(),
                    color = Pal.green,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/* ======================= SALUD ======================= */

private fun formatDaysLabel(days: Set<Int>): String {
    if (days.isEmpty() || days.size == 7) return "Todos los días"
    val map = mapOf(1 to "L", 2 to "M", 3 to "X", 4 to "J", 5 to "V", 6 to "S", 7 to "D")
    return days.sorted().mapNotNull { map[it] }.joinToString(", ")
}

@Composable
fun Health() {
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    var name by remember { mutableStateOf("") }
    var dose by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("") }
    val times = remember { mutableStateListOf<LocalTime>() }
    val days = remember { mutableStateListOf<Int>() }
    val doses by remember(today) { derivedStateOf { Store.doses(today) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        item(key = "title") { Title("Mi medicación de hoy") }

        item(key = "today_doses") {
            Card2 {
                if (doses.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PillArt(54.dp)
                        Spacer(Modifier.width(12.dp))
                        Text("Sin medicación para hoy. Añade tu primer medicamento abajo o pídeselo al Asistente.", color = Pal.sub, fontSize = 16.sp)
                    }
                }
                doses.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${d.time.format(HHMM)} · ${d.med.name}", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Pal.ink)
                            Text(d.med.dose, color = Pal.sub, fontSize = 15.sp)
                        }
                        when (d.state) {
                            'T' -> {
                                val fg = if (Pal.hc) Color.White else Pal.green
                                StatusChip("Tomada", if (Pal.hc) Color.Black else Color(0xFFD5F0E1), fg, { IcCheck(fg, 16.dp) })
                            }
                            'S' -> StatusChip("Omitida", if (Pal.hc) Color(0xFFDDDDDD) else Color(0xFFE8E8E4), Pal.ink)
                            else -> StatusChip("Pendiente", if (Pal.hc) Color(0xFFFFEB3B) else Color(0xFFFFE9C2), if (Pal.hc) Color.Black else Color(0xFF8A5200))
                        }
                    }
                    if (d.state == 'P') {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) { Big("Tomada") { Store.take(ctx, d, "T") } }
                            Box(Modifier.weight(1f)) { Big("Omitir", false) { Store.take(ctx, d, "S") } }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Sub("Una toma solo se marca como tomada cuando tú lo confirmas.")
            }
        }

        item(key = "add_med") {
            Card2 {
                Text("Añadir medicamento", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, shape = FieldShape, colors = fieldColors())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(dose, { dose = it }, Modifier.fillMaxWidth(), label = { Text("Dosis (como en tu receta)") }, shape = FieldShape, colors = fieldColors())
                Spacer(Modifier.height(8.dp))
                Text("Horas: " + if (times.isEmpty()) "ninguna" else times.sorted().joinToString(", ") { it.format(HHMM) }, color = Pal.ink, fontSize = 16.sp)
                Big("Añadir hora", false) { pickTime(ctx) { if (it !in times) times.add(it) } }
                Spacer(Modifier.height(8.dp))
                Text("Días (sin marcar = todos)", color = Pal.ink, fontSize = 16.sp)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(1 to "L", 2 to "M", 3 to "X", 4 to "J", 5 to "V", 6 to "S", 7 to "D").forEach { (n, l) ->
                        FilterChip(n in days, { if (n in days) days.remove(n) else days.add(n) }, { Text(l) }, Modifier.padding(end = 6.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(stock, { stock = it.filter(Char::isDigit) }, Modifier.fillMaxWidth(), label = { Text("Pastillas que tienes (opcional)") }, shape = FieldShape, colors = fieldColors())
                Big("Guardar medicamento") {
                    if (name.isNotBlank()) {
                        Store.addMed(
                            ctx,
                            Med(
                                System.currentTimeMillis(),
                                name.trim(),
                                dose.ifBlank { "Según receta" },
                                times.sorted().ifEmpty { listOf(LocalTime.of(9, 0)) },
                                days.toSet(),
                                stock.toIntOrNull()
                            )
                        )
                        name = ""; dose = ""; stock = ""; times.clear(); days.clear()
                    }
                }
                Spacer(Modifier.height(8.dp))
                Sub("La app no diagnostica ni cambia dosis. Consulta siempre con tu médico o farmacéutico.")
            }
        }

        if (Store.meds.isNotEmpty()) {
            item(key = "med_list_header") {
                Card2 {
                    Text("Mis medicamentos", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                    Spacer(Modifier.height(4.dp))
                    Store.meds.toList().forEach { m ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(m.name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
                                Text(
                                    "${formatDaysLabel(m.days)} · ${m.times.joinToString(", ") { it.format(HHMM) }}" +
                                        (m.stock?.let { " · quedan $it" } ?: ""),
                                    color = Pal.sub,
                                    fontSize = 14.sp
                                )
                                if ((m.stock ?: 99) <= 5) {
                                    Text("Renueva la receta pronto", color = Pal.red, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }
                            TextButton({ Store.delMed(ctx, m) }) { Text("Quitar", color = Pal.red, fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
        }

        item(key = "bottom_space") { Spacer(Modifier.height(12.dp)) }
    }
}

/* ======================= AGENDA ======================= */

@Composable
fun Agenda() {
    val ctx = LocalContext.current
    var ym by remember { mutableStateOf(YearMonth.now()) }
    var sel by remember { mutableStateOf(LocalDate.now()) }
    var title by remember { mutableStateOf("") }
    var time by remember { mutableStateOf<LocalTime?>(null) }
    var rep by remember { mutableStateOf("") }

    val selectedRems by remember(sel) {
        derivedStateOf { Store.rems.filter { Store.occurs(it, sel) }.sortedBy { it.time ?: LocalTime.MAX } }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        item(key = "calendar") {
            Card2 {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Pal.soft).clickable { ym = ym.minusMonths(1) }, contentAlignment = Alignment.Center) {
                        IcChevron(Pal.green, 20.dp, left = true)
                    }
                    Text(
                        ym.format(MONTH_FMT).replaceFirstChar { it.uppercase() },
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        color = Pal.ink
                    )
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Pal.soft).clickable { ym = ym.plusMonths(1) }, contentAlignment = Alignment.Center) {
                        IcChevron(Pal.green, 20.dp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row { listOf("L", "M", "X", "J", "V", "S", "D").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = Pal.sub, fontWeight = FontWeight.Bold) } }
                val off = ym.atDay(1).dayOfWeek.value - 1
                val today = LocalDate.now()
                for (r in 0 until (off + ym.lengthOfMonth() + 6) / 7) Row {
                    for (c in 0 until 7) {
                        val n = r * 7 + c - off + 1
                        if (n < 1 || n > ym.lengthOfMonth()) Spacer(Modifier.weight(1f)) else {
                            val d = ym.atDay(n)
                            val has = Store.rems.any { Store.occurs(it, d) }
                            val shape = RoundedCornerShape(16.dp)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .padding(2.dp)
                                    .heightIn(min = 46.dp)
                                    .clip(shape)
                                    .background(if (d == sel) Pal.green else Color.Transparent)
                                    .then(if (d == today && d != sel) Modifier.border(2.dp, Pal.green, shape) else Modifier)
                                    .clickable { sel = d },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "$n",
                                        color = if (d == sel) Color.White else Pal.ink,
                                        fontWeight = if (has) FontWeight.ExtraBold else FontWeight.Normal,
                                        fontSize = 17.sp
                                    )
                                    Box(
                                        Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(if (has) (if (d == sel) Color.White else Pal.accent) else Color.Transparent)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "day_list") {
            Card2 {
                Text(
                    sel.format(DATE_FMT).replaceFirstChar { it.uppercase() },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Pal.ink
                )
                Spacer(Modifier.height(4.dp))
                if (selectedRems.isEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Nada apuntado este día.", color = Pal.sub, fontSize = 16.sp, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                        CalendarArt(48.dp)
                    }
                }
                selectedRems.forEach { r ->
                    val done = Store.isDone(r, sel)
                    val timeStr = r.time?.format(HHMM) ?: "Todo el día"
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (r.title.isBlank()) {
                                // Si no se puso nombre a la alarma, solo aparece la hora
                                Text(
                                    timeStr + if (r.repeat.isNotEmpty()) " · se repite" else "",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp,
                                    color = Pal.ink
                                )
                            } else {
                                Text(
                                    timeStr + if (r.repeat.isNotEmpty()) " · se repite" else "",
                                    color = Pal.sub,
                                    fontSize = 14.sp
                                )
                                Text(r.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Pal.ink)
                            }
                        }
                        if (done) {
                            val fg = if (Pal.hc) Color.White else Pal.green
                            StatusChip("Hecho", if (Pal.hc) Color.Black else Color(0xFFD5F0E1), fg, { IcCheck(fg, 16.dp) })
                        } else {
                            TextButton({ Store.log["R|${r.id}|$sel"] = "T"; Store.save(); Alarms.scheduleAll(ctx) }) {
                                Text("Hecho", fontWeight = FontWeight.Bold, color = Pal.green)
                            }
                        }
                        TextButton({ Store.delRem(ctx, r) }) {
                            Text("Borrar", fontWeight = FontWeight.Bold, color = Pal.red)
                        }
                    }
                }
            }
        }

        item(key = "add_rem") {
            Card2 {
                Text("Apuntar en este día", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("¿Qué quieres apuntar? (opcional si es solo alarma)") }, shape = FieldShape, colors = fieldColors())
                Big(if (time == null) "Elegir hora" else "Hora: ${time!!.format(HHMM)}", false) { pickTime(ctx) { time = it } }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    listOf("" to "No se repite", "d" to "Cada día", "w" to "Cada semana", "m" to "Cada mes", "y" to "Cada año").forEach { (k, l) ->
                        FilterChip(rep == k, { rep = k }, { Text(l) }, Modifier.padding(end = 6.dp))
                    }
                }
                Big("Guardar") {
                    if (title.isNotBlank() || time != null) {
                        Store.addRem(ctx, Reminder(System.currentTimeMillis(), title.trim(), sel, time, rep))
                        title = ""; time = null; rep = ""
                    } else {
                        Toast.makeText(ctx, "Escribe un nombre o elige una hora.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        item(key = "agenda_bottom") { Spacer(Modifier.height(12.dp)) }
    }
}

/* ======================= ASISTENTE (ESCRIBIR Y CONVERSACIÓN HABLANDO) ======================= */

private data class ChatEntry(
    val id: Long,
    val fromUser: Boolean,
    val text: String,
    val callNumber: String? = null,
    val callLabel: String? = null,
    val places: List<PlaceItem> = emptyList()
)

@Composable
fun Chat(
    speak: (text: String, force: Boolean, onDone: (() -> Unit)?) -> Unit,
    stopSpeak: () -> Unit,
    onOpenMaps: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<ChatEntry>() }
    var voiceMode by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pendingMed by remember { mutableStateOf<Med?>(null) }
    var pendingShare by remember { mutableStateOf<PendingLocationShare?>(null) }
    val list = rememberLazyListState()
    val line = if (Pal.hc) Color.Black else Color(0xFFCFE0D7)

    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.size - 1)
    }

    fun send(t: String, forceSpeak: Boolean = false, onSpokenDone: (() -> Unit)? = null) {
        if (t.isBlank() || busy) return
        val hist = msgs.map { (if (it.fromUser) "user" else "assistant") to it.text }
        msgs.add(ChatEntry(System.nanoTime(), true, t))
        input = ""
        busy = true
        scope.launch {
            val r = Assistant.handle(t, hist, ctx)
            msgs.add(ChatEntry(System.nanoTime(), false, r.text, r.callNumber, r.callLabel, r.places))

            if (r.med != null) pendingMed = r.med
            if (r.pendingShare != null) pendingShare = r.pendingShare

            if (r.openMapsTab) onOpenMaps()

            if (r.routeTarget != null) {
                val (lat, lng, label) = r.routeTarget
                DeviceActions.openMapsDirections(ctx, lat, lng, label)
            }

            if (r.callNumber != null) {
                speak(r.text, forceSpeak, null)
                DeviceActions.dialNumber(ctx, r.callNumber, directIfPermitted = true)
            } else {
                speak(r.text, forceSpeak, onSpokenDone)
            }
            busy = false
        }
    }

    val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { send(it) }
    }

    fun launchMic() {
        runCatching {
            mic.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            )
        }.onFailure {
            Toast.makeText(ctx, "El dictado por voz no está disponible en este teléfono.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        if (Store.autoMic) {
            Store.autoMic = false
            voiceMode = true
        }
    }

    pendingMed?.let { m ->
        AlertDialog(
            onDismissRequest = { pendingMed = null },
            title = { Text("¿Añado este medicamento?") },
            text = { Text("${m.name}\n${m.dose}\n${formatDaysLabel(m.days)} a las ${m.times[0].format(HHMM)}") },
            confirmButton = {
                TextButton({
                    Store.addMed(ctx, m)
                    msgs.add(ChatEntry(System.nanoTime(), false, "Hecho. He añadido «${m.name}»."))
                    pendingMed = null
                }) { Text("Sí, añadir") }
            },
            dismissButton = { TextButton({ pendingMed = null }) { Text("No") } }
        )
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        // Selector superior claro entre Escribir y Conversación hablando
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.weight(1f)) {
                PillButton(
                    text = "Chat escrito",
                    brush = if (!voiceMode) Pal.primary() else SolidColor(Color.White),
                    fg = if (!voiceMode) Color.White else Pal.green,
                    border = if (!voiceMode) null else Pal.cardBorder,
                    fontSize = capSp(15f, 1.15f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    stopSpeak()
                    voiceMode = false
                }
            }
            Box(Modifier.weight(1f)) {
                PillButton(
                    text = "Hablar con IA",
                    brush = if (voiceMode) Pal.primary() else SolidColor(Color.White),
                    fg = if (voiceMode) Color.White else Pal.green,
                    icon = { IcMic(if (voiceMode) Color.White else Pal.green, 18.dp) },
                    border = if (voiceMode) null else Pal.cardBorder,
                    fontSize = capSp(15f, 1.15f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    voiceMode = true
                }
            }
        }

        if (voiceMode) {
            VoiceConversationPanel(
                msgs = msgs,
                busy = busy,
                onSendVoice = { spoken, onDone -> send(spoken, forceSpeak = true, onSpokenDone = onDone) },
                onFallbackIntentMic = { launchMic() },
                onStopSpeak = stopSpeak
            )
        } else {
            LazyColumn(Modifier.weight(1f), state = list) {
                if (msgs.isEmpty()) {
                    item(key = "welcome") {
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            RobotArt(120.dp, 106.dp)
                            Spacer(Modifier.height(6.dp))
                            Text("Hola, soy ${Store.assistantName}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                            Text("Escribe o pulsa «Hablar con IA» arriba para conversar.", color = Pal.sub, fontSize = 15.sp, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            listOf(
                                "Ponme una alarma mañana a las ocho para ir al instituto",
                                "Añade leche, pan y huevos a mi lista",
                                "Busca una farmacia cerca de mí",
                                "Envía mi ubicación a mi contacto preferente"
                            ).forEach { s ->
                                val shape = RoundedCornerShape(18.dp)
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clip(shape)
                                        .background(Color.White)
                                        .border(1.dp, line, shape)
                                        .clickable { send(s) }
                                        .padding(13.dp)
                                ) {
                                    Text(s, color = Pal.ink, fontSize = 15.5.sp)
                                }
                            }
                        }
                    }
                }
                items(msgs, key = { it.id }) { item ->
                    val shape = RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (item.fromUser) 20.dp else 6.dp,
                        bottomEnd = if (item.fromUser) 6.dp else 20.dp
                    )
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalAlignment = if (item.fromUser) Alignment.End else Alignment.Start
                    ) {
                        Box(
                            Modifier
                                .widthIn(max = 310.dp)
                                .clip(shape)
                                .background(if (item.fromUser) Pal.primary() else SolidColor(Color.White))
                                .then(if (!item.fromUser) Modifier.border(1.dp, line, shape) else Modifier)
                        ) {
                            Text(item.text, Modifier.padding(14.dp), color = if (item.fromUser) Color.White else Pal.ink, fontSize = 17.sp)
                        }
                        if (!item.fromUser && item.callNumber != null) {
                            Spacer(Modifier.height(6.dp))
                            PillButton(
                                text = "Llamar a ${item.callLabel ?: item.callNumber} (${item.callNumber})",
                                brush = SolidColor(Pal.red),
                                fg = Color.White,
                                icon = { IcPhone(Color.White, 18.dp) },
                                fontSize = 15.sp
                            ) {
                                DeviceActions.dialNumber(ctx, item.callNumber, directIfPermitted = true)
                            }
                        }
                        if (!item.fromUser && item.places.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            item.places.take(3).forEach { pl ->
                                Glass(SolidColor(Color.White), Modifier.fillMaxWidth().padding(vertical = 3.dp), radius = 16.dp) {
                                    Text(pl.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Pal.ink)
                                    Text("${formatDistance(pl.distanceMeters)} · ${pl.address}", fontSize = 14.sp, color = Pal.sub)
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton({ MapState.selectedPlace = pl; onOpenMaps() }) {
                                            Text("Ver en Mapas", fontWeight = FontWeight.Bold, color = Pal.green)
                                        }
                                        TextButton({ DeviceActions.openMapsDirections(ctx, pl.lat, pl.lng, pl.name) }) {
                                            Text("Cómo llegar", fontWeight = FontWeight.Bold, color = Pal.blue)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (busy) {
                    item(key = "thinking") {
                        Text("Pensando…", color = Pal.sub, fontStyle = FontStyle.Italic, modifier = Modifier.padding(8.dp))
                    }
                }
            }

            // Tarjeta obligatoria de confirmación antes de enviar ubicación a un contacto
            pendingShare?.let { share ->
                Card2 {
                    Text("Confirmar envío de ubicación", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Pal.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("Para: ${share.contactName} (${share.phone})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Pal.green)
                    Text("Ubicación: ${share.label}", fontSize = 14.sp, color = Pal.sub)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) {
                            PillButton("Sí, enviar", Pal.primary(), Color.White, Modifier.fillMaxWidth(), fontSize = 15.sp) {
                                val target = share
                                pendingShare = null
                                scope.launch {
                                    val (_, msg) = DeviceActions.sendLocationToRecipient(
                                        ctx, target.contactName, target.phone, target.lat, target.lng, target.label
                                    )
                                    msgs.add(ChatEntry(System.nanoTime(), false, msg))
                                    speak(msg, false, null)
                                }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            PillButton("Cancelar", SolidColor(Color.White), Pal.red, Modifier.fillMaxWidth(), border = Pal.cardBorder, fontSize = 15.sp) {
                                pendingShare = null
                                msgs.add(ChatEntry(System.nanoTime(), false, "Envío de ubicación cancelado."))
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                input,
                { input = it },
                Modifier.fillMaxWidth(),
                placeholder = { Text("Escribe aquí…") },
                shape = FieldShape,
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) })
            )
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    PillButton("Enviar", Pal.primary(), Color.White, Modifier.fillMaxWidth(), fontSize = 16.sp) { send(input) }
                }
                Box(Modifier.weight(1f)) {
                    PillButton(
                        "Hablar",
                        SolidColor(Color.White),
                        Pal.green,
                        Modifier.fillMaxWidth(),
                        icon = { IcMic(Pal.green, 20.dp) },
                        border = if (Pal.hc) Color.Black else Color(0xFFB9CFC5),
                        fontSize = 16.sp
                    ) { launchMic() }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.VoiceConversationPanel(
    msgs: List<ChatEntry>,
    busy: Boolean,
    onSendVoice: (String, onDone: () -> Unit) -> Unit,
    onFallbackIntentMic: () -> Unit,
    onStopSpeak: () -> Unit
) {
    val ctx = LocalContext.current
    var active by remember { mutableStateOf(false) }
    var continuous by remember { mutableStateOf(true) }
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(ctx)) SpeechRecognizer.createSpeechRecognizer(ctx) else null
    }

    fun startListeningInternal() {
        if (recognizer == null) {
            onFallbackIntentMic()
            return
        }
        errorMsg = null
        partial = ""
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        listening = true
        runCatching { recognizer.startListening(intent) }.onFailure {
            listening = false
            onFallbackIntentMic()
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            active = true
            startListeningInternal()
        } else {
            Toast.makeText(ctx, "Necesitamos permiso de micrófono para hablar.", Toast.LENGTH_LONG).show()
        }
    }

    DisposableEffect(recognizer) {
        if (recognizer != null) {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { listening = true }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { listening = false }
                override fun onError(error: Int) {
                    listening = false
                    if (active && error == SpeechRecognizer.ERROR_NO_MATCH) {
                        errorMsg = "No te oí bien. Toca el micrófono para hablar."
                    } else if (error != SpeechRecognizer.ERROR_CLIENT) {
                        errorMsg = "Toca el micrófono cuando quieras hablar."
                    }
                    active = false
                }
                override fun onResults(results: Bundle?) {
                    listening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (spoken.isNotBlank()) {
                        partial = ""
                        onSendVoice(spoken) {
                            if (active && continuous) startListeningInternal()
                        }
                    } else {
                        active = false
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        onDispose {
            runCatching { recognizer?.destroy() }
        }
    }

    val lastReply = msgs.lastOrNull { !it.fromUser }?.text
    val lastUser = msgs.lastOrNull { it.fromUser }?.text
    val pulseTransition = rememberInfiniteTransition(label = "voicePulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (listening) 1.09f else 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "orbScale"
    )

    Column(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card2 {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                RobotArt(104.dp, 90.dp)
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        listening -> "Te escucho… habla ahora"
                        busy -> "Pensando respuesta…"
                        active -> "Hablando contigo…"
                        else -> "Conversación por voz"
                    },
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Pal.ink,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))

                Box(
                    Modifier
                        .size((118 * pulseScale).dp)
                        .clip(CircleShape)
                        .background(if (listening) SolidColor(Pal.red) else Pal.primary())
                        .clickable {
                            if (listening || active) {
                                active = false
                                listening = false
                                runCatching { recognizer?.stopListening() }
                                onStopSpeak()
                            } else if (DeviceActions.hasMic(ctx)) {
                                active = true
                                startListeningInternal()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    IcMic(Color.White, 48.dp)
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    if (listening || active) "Toca el círculo para parar" else "Toca el círculo para empezar a hablar",
                    color = Pal.sub,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )

                if (partial.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text("«$partial»", color = Pal.green, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
                } else if (errorMsg != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMsg!!, color = Pal.sub, fontSize = 14.sp, textAlign = TextAlign.Center)
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Pal.soft)
                        .clickable { continuous = !continuous }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Seguir escuchando al terminar", Modifier.weight(1f), color = Pal.ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Switch(checked = continuous, onCheckedChange = { continuous = it })
                }
            }
        }

        if (lastUser != null || lastReply != null) {
            Card2 {
                if (lastUser != null) {
                    Text("TÚ DIJISTE:", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Pal.sub)
                    Text(lastUser, fontSize = 17.sp, color = Pal.ink, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                }
                if (lastReply != null) {
                    Text("ASISTENTE:", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Pal.green)
                    Text(lastReply, fontSize = 18.sp, color = Pal.ink)
                }
            }
        }
    }
}

/* ======================= APARTADO LISTA ======================= */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TodoListScreen() {
    var input by remember { mutableStateOf("") }
    val pending by remember { derivedStateOf { Store.todos.filter { !it.done } } }
    val completed by remember { derivedStateOf { Store.todos.filter { it.done } } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
    ) {
        item(key = "list_header") {
            Title("Mi lista")
            Sub("Apunta la compra, recados o cosas que necesites recordar.")
            Spacer(Modifier.height(8.dp))
        }

        item(key = "list_add") {
            Card2 {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Añadir a la lista (ej. Leche, Pan…)") },
                    shape = FieldShape,
                    colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (input.isNotBlank()) { Store.addTodo(input); input = "" }
                    })
                )
                Big("Añadir a la lista") {
                    if (input.isNotBlank()) {
                        Store.addTodo(input)
                        input = ""
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("Añadir rápido:", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Pal.sub)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Pan", "Leche", "Agua", "Fruta", "Huevos", "Farmacia").forEach { quick ->
                        FilterChip(
                            selected = false,
                            onClick = { Store.addTodo(quick) },
                            label = { Text("+ $quick", fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
            }
        }

        if (Store.todos.isEmpty()) {
            item(key = "list_empty") {
                Card2 {
                    Text(
                        "Tu lista está vacía. Añade cosas arriba o díselo al Asistente («Añade pan y leche a la lista»).",
                        color = Pal.sub,
                        fontSize = 16.sp
                    )
                }
            }
        }

        if (pending.isNotEmpty()) {
            item(key = "pending_title") {
                Spacer(Modifier.height(6.dp))
                Label("Pendiente (${pending.size})")
            }
            items(pending, key = { it.id }) { item ->
                TodoRow(item)
            }
        }

        if (completed.isNotEmpty()) {
            item(key = "done_title") {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Label("Completado (${completed.size})") }
                    TextButton({ Store.clearDoneTodos() }) {
                        Text("Limpiar completados", color = Pal.red, fontWeight = FontWeight.Bold)
                    }
                }
            }
            items(completed, key = { it.id }) { item ->
                TodoRow(item)
            }
        }

        item(key = "list_bottom") { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun TodoRow(item: TodoItem) {
    val bg by animateColorAsState(
        if (item.done) Color(0xFFEAF3EE) else Color.White,
        tween(180),
        label = "todoBg"
    )
    Glass(
        brush = SolidColor(bg),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        radius = 20.dp,
        onClick = { Store.toggleTodo(item.id) }
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (item.done) Pal.green else Color.White)
                    .border(2.dp, if (item.done) Pal.green else Pal.sub, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (item.done) IcCheck(Color.White, 18.dp)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = item.text,
                modifier = Modifier.weight(1f),
                fontSize = 18.sp,
                fontWeight = if (item.done) FontWeight.Normal else FontWeight.Bold,
                color = if (item.done) Pal.sub else Pal.ink
            )
            TextButton({ Store.delTodo(item) }) {
                Text("Quitar", color = Pal.red, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/* ======================= APARTADO MAPAS ======================= */

private fun formatDistance(meters: Int): String =
    if (meters < 1000) "$meters m" else String.format(ES, "%.1f km", meters / 1000.0)

private val MAP_CATEGORIES = listOf(
    "Farmacia", "Hospital", "Centro médico", "Clínica", "Médico",
    "Supermercado", "Restaurante", "Bar", "Cafetería",
    "Gimnasio", "Centro deportivo", "Parque", "Banco", "Cajero",
    "Tienda", "Gasolinera", "Hotel", "Centro comercial"
)

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapsScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(MapState.lastQuery) }
    var useHistory by remember { mutableStateOf(false) }
    var mapReady by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun pushMapUpdate() {
        val wv = webViewRef ?: return
        if (!mapReady) return
        val lat = MapState.centerLat ?: return
        val lng = MapState.centerLng ?: return
        val allVisible = (MapState.places + MapState.pinned).distinctBy { it.id }
        val arr = JSONArray()
        allVisible.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("address", p.address)
                    .put("lat", p.lat)
                    .put("lng", p.lng)
            )
        }
        val sel = MapState.selectedPlace
        val fLat = sel?.lat?.toString() ?: "null"
        val fLng = sel?.lng?.toString() ?: "null"
        val jsonStr = JSONObject.quote(arr.toString())
        wv.evaluateJavascript("window.updateMap($lat, $lng, $jsonStr, $fLat, $fLng);", null)
    }

    fun runSearch(searchTerm: String) {
        val q = searchTerm.trim()
        if (q.isBlank() || MapState.loading) return
        MapState.loading = true
        MapState.statusText = "Buscando «$q»…"
        scope.launch {
            var lat: Double? = null
            var lng: Double? = null
            if (useHistory) {
                val last = LocationHistory.latest(ctx)
                if (last != null) { lat = last.lat; lng = last.lng }
            }
            if (lat == null || lng == null) {
                val loc = DeviceActions.fetchExactLocation(ctx, recordHistory = true)
                if (loc != null) { lat = loc.latitude; lng = loc.longitude }
            }
            if (lat == null || lng == null) {
                MapState.loading = false
                MapState.statusText = "No encuentro tu ubicación. Activa el GPS y concede permiso de ubicación."
                return@launch
            }
            MapState.centerLat = lat
            MapState.centerLng = lng
            MapState.lastQuery = q
            val found = DeviceActions.searchNearbyPlaces(ctx, q, lat, lng, 3000)
            MapState.places.clear()
            MapState.places.addAll(found)
            MapState.selectedPlace = found.firstOrNull()
            MapState.statusText = if (found.isEmpty()) "No encontré lugares cercanos para «$q»." else "${found.size} lugares encontrados cerca."
            MapState.loading = false
            pushMapUpdate()
        }
    }

    LaunchedEffect(Unit) {
        if (MapState.centerLat == null && DeviceActions.hasLocation(ctx)) {
            val loc = DeviceActions.fetchExactLocation(ctx, recordHistory = true)
            if (loc != null) {
                MapState.centerLat = loc.latitude
                MapState.centerLng = loc.longitude
                pushMapUpdate()
            }
        }
    }

    LaunchedEffect(MapState.places.size, MapState.pinned.size, MapState.selectedPlace, mapReady) {
        pushMapUpdate()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { webViewRef?.destroy() }
            webViewRef = null
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    ) {
        item(key = "map_header") {
            Title("Mapas y lugares cercanos")
            Sub("Busca farmacias, hospitales, bares, restaurantes o cualquier lugar cerca de ti.")
            Spacer(Modifier.height(8.dp))
        }

        item(key = "map_search") {
            Card2 {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Buscar lugar o categoría (ej. panadería, farmacia)…") },
                    shape = FieldShape,
                    colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch(query) })
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    MAP_CATEGORIES.forEach { cat ->
                        FilterChip(
                            selected = query.equals(cat, ignoreCase = true),
                            onClick = { query = cat; runSearch(cat) },
                            label = { Text(cat, fontSize = 14.sp, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.padding(end = 6.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        PillButton(
                            if (MapState.loading) "Buscando…" else "Buscar cerca",
                            Pal.primary(),
                            Color.White,
                            Modifier.fillMaxWidth(),
                            fontSize = 15.sp
                        ) { runSearch(query.ifBlank { "Farmacia" }) }
                    }
                    Box(Modifier.weight(1f)) {
                        PillButton(
                            if (useHistory) "Desde último sitio" else "Mi GPS actual",
                            SolidColor(Color.White),
                            Pal.green,
                            Modifier.fillMaxWidth(),
                            border = Pal.cardBorder,
                            fontSize = 14.sp
                        ) { useHistory = !useHistory }
                    }
                }
                MapState.statusText?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Pal.green, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }

        item(key = "map_view") {
            val shape = RoundedCornerShape(24.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .padding(vertical = 6.dp)
                    .clip(shape)
                    .border(1.dp, Pal.cardBorder, shape)
                    .background(Color(0xFFE8F3ED))
            ) {
                AndroidView(
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun onSelectPlace(id: String) {
                                    post {
                                        val match = (MapState.places + MapState.pinned).firstOrNull { it.id == id }
                                        if (match != null) MapState.selectedPlace = match
                                    }
                                }
                            }, "VidaMapBridge")
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    mapReady = true
                                    pushMapUpdate()
                                }
                            }
                            loadUrl("file:///android_asset/map.html")
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (MapState.pinned.isNotEmpty()) {
            item(key = "pinned_title") {
                Spacer(Modifier.height(4.dp))
                Label("Lugares fijados (${MapState.pinned.size})")
            }
            items(MapState.pinned, key = { "pin_${it.id}" }) { pl ->
                PlaceResultCard(
                    place = pl,
                    isPinned = true,
                    isSelected = MapState.selectedPlace?.id == pl.id,
                    onFocus = { MapState.selectedPlace = pl },
                    onTogglePin = { Store.unpinPlace(pl) },
                    onDirections = { DeviceActions.openMapsDirections(ctx, pl.lat, pl.lng, pl.name) },
                    onOpenGmaps = { DeviceActions.openInGoogleMaps(ctx, pl.lat, pl.lng, pl.name) },
                    onAddList = {
                        Store.addTodo("${pl.name} (${pl.address})")
                        Toast.makeText(ctx, "Añadido a tu Lista.", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        if (MapState.places.isNotEmpty()) {
            item(key = "results_title") {
                Spacer(Modifier.height(6.dp))
                Label("Resultados cercanos (${MapState.places.size})")
            }
            items(MapState.places, key = { "res_${it.id}" }) { pl ->
                val pinned = MapState.pinned.any { it.id == pl.id || (it.name == pl.name && it.address == pl.address) }
                PlaceResultCard(
                    place = pl,
                    isPinned = pinned,
                    isSelected = MapState.selectedPlace?.id == pl.id,
                    onFocus = { MapState.selectedPlace = pl },
                    onTogglePin = { if (pinned) Store.unpinPlace(pl) else Store.pinPlace(pl) },
                    onDirections = { DeviceActions.openMapsDirections(ctx, pl.lat, pl.lng, pl.name) },
                    onOpenGmaps = { DeviceActions.openInGoogleMaps(ctx, pl.lat, pl.lng, pl.name) },
                    onAddList = {
                        Store.addTodo("${pl.name} (${pl.address})")
                        Toast.makeText(ctx, "Añadido a tu Lista.", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }

        item(key = "map_bottom") { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun PlaceResultCard(
    place: PlaceItem,
    isPinned: Boolean,
    isSelected: Boolean,
    onFocus: () -> Unit,
    onTogglePin: () -> Unit,
    onDirections: () -> Unit,
    onOpenGmaps: () -> Unit,
    onAddList: () -> Unit
) {
    val bg = if (isSelected) Color(0xFFE2F3EB) else Color.White
    Glass(
        brush = SolidColor(bg),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        radius = 20.dp,
        onClick = onFocus
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(place.name, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Pal.ink)
                if (place.address.isNotBlank()) {
                    Text(place.address, fontSize = 14.sp, color = Pal.sub)
                }
                val meta = buildList {
                    if (place.distanceMeters > 0) add(formatDistance(place.distanceMeters))
                    place.rating?.let { add("★ $it") }
                    place.openNow?.let { add(if (it) "Abierto ahora" else "Cerrado") }
                    if (place.hours.isNotBlank()) add(place.hours)
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Pal.green)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton("Cómo llegar", Pal.primary(), Color.White, fontSize = 14.sp) { onDirections() }
            PillButton("Google Maps", SolidColor(Color.White), Pal.green, border = Pal.cardBorder, fontSize = 14.sp) { onOpenGmaps() }
            PillButton(if (isPinned) "Fijado ✓" else "Fijar", SolidColor(Color.White), Pal.ink, border = Pal.cardBorder, fontSize = 14.sp) { onTogglePin() }
            PillButton("+ Lista", SolidColor(Color.White), Pal.ink, border = Pal.cardBorder, fontSize = 14.sp) { onAddList() }
        }
    }
}
