package es.vidacontigo

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

data class PendingLocationShare(
    val contactName: String,
    val phone: String,
    val lat: Double,
    val lng: Double,
    val label: String
)

data class Result(
    val text: String,
    val emergency: Boolean = false,
    val med: Med? = null,
    val callNumber: String? = null,
    val callLabel: String? = null,
    val pendingShare: PendingLocationShare? = null,
    val openMapsTab: Boolean = false,
    val routeTarget: Triple<Double, Double, String>? = null,
    val places: List<PlaceItem> = emptyList()
)

object Assistant {
    private data class PendingReminder(val title: String, val date: LocalDate, val repeat: String)
    private data class PendingMed(val name: String, val dose: String, val days: Set<Int>)

    private var pendingReminder: PendingReminder? = null
    private var pendingMed: PendingMed? = null

    private val HHMM = DateTimeFormatter.ofPattern("HH:mm")

    private val days = mapOf(
        "lunes" to DayOfWeek.MONDAY,
        "martes" to DayOfWeek.TUESDAY,
        "miercoles" to DayOfWeek.WEDNESDAY,
        "jueves" to DayOfWeek.THURSDAY,
        "viernes" to DayOfWeek.FRIDAY,
        "sabado" to DayOfWeek.SATURDAY,
        "domingo" to DayOfWeek.SUNDAY
    )

    private val dayNumbers = mapOf(
        "lunes" to 1, "martes" to 2, "miercoles" to 3, "jueves" to 4,
        "viernes" to 5, "sabado" to 6, "domingo" to 7
    )

    private val months = mapOf(
        "enero" to Month.JANUARY, "febrero" to Month.FEBRUARY, "marzo" to Month.MARCH,
        "abril" to Month.APRIL, "mayo" to Month.MAY, "junio" to Month.JUNE,
        "julio" to Month.JULY, "agosto" to Month.AUGUST, "septiembre" to Month.SEPTEMBER,
        "setiembre" to Month.SEPTEMBER, "octubre" to Month.OCTOBER, "noviembre" to Month.NOVEMBER,
        "diciembre" to Month.DECEMBER
    )

    fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    fun parseRelativeDateTime(rawNorm: String, base: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
        val t = norm(rawNorm)
        Regex("(?:dentro de|en)\\s+(media hora|una hora|1 hora|\\d{1,2}\\s+horas?|\\d{1,3}\\s+minutos?)").find(t)?.let { m ->
            val expr = m.groupValues[1]
            return when {
                "media hora" in expr -> base.plusMinutes(30)
                "una hora" in expr || "1 hora" in expr -> base.plusHours(1)
                "hora" in expr -> base.plusHours(expr.filter(Char::isDigit).toLongOrNull() ?: 1L)
                "minuto" in expr -> base.plusMinutes(expr.filter(Char::isDigit).toLongOrNull() ?: 10L)
                else -> null
            }
        }
        return null
    }

    private val spokenHours = mapOf(
        "una" to "1", "dos" to "2", "tres" to "3", "cuatro" to "4",
        "cinco" to "5", "seis" to "6", "siete" to "7", "ocho" to "8",
        "nueve" to "9", "diez" to "10", "once" to "11", "doce" to "12"
    )

    private fun replaceSpokenHours(t: String): String {
        var out = t
        spokenHours.forEach { (word, digit) ->
            out = out.replace(Regex("\\b(a las|a la|de las|de la|sobre las|sobre la|para las|para la|las)\\s+$word\\b")) { m ->
                "${m.groupValues[1]} $digit"
            }
        }
        return out
    }

    fun parseTime(rawNorm: String): LocalTime? {
        val t = replaceSpokenHours(norm(rawNorm))
        parseRelativeDateTime(t)?.let { return it.toLocalTime().withSecond(0).withNano(0) }
        if ("mediodia" in t && !Regex("\\d").containsMatchIn(t)) return LocalTime.of(14, 0)
        if ("medianoche" in t && !Regex("\\d").containsMatchIn(t)) return LocalTime.of(0, 0)

        val prepRegex = Regex(
            "(?:a las|a la|de las|de la|sobre las|sobre la|para las|para la|las|la)\\s*(\\d{1,2})(?:[:.h]\\s*(\\d{2}))?(?:\\s*(?:y\\s*(media|cuarto)|menos\\s*(cuarto)))?(?:\\s*(?:de|por)\\s*la\\s*(manana|tarde|noche)|\\s*(am|pm))?"
        )
        val colonRegex = Regex(
            "\\b(\\d{1,2})[:.h](\\d{2})(?:\\s*(?:de|por)\\s*la\\s*(manana|tarde|noche)|\\s*(am|pm))?\\b"
        )
        val bareHourWithPeriod = Regex(
            "\\b(\\d{1,2})\\s*(?:y\\s*(media|cuarto)|menos\\s*(cuarto))?\\s*(?:(?:de|por)\\s*la\\s*(manana|tarde|noche)|(am|pm))\\b"
        )

        val m = prepRegex.find(t) ?: colonRegex.find(t) ?: bareHourWithPeriod.find(t)
        if (m == null) {
            return when {
                Regex("(?:por|de) la manana").containsMatchIn(t) -> LocalTime.of(9, 0)
                Regex("(?:por|de) la tarde").containsMatchIn(t) -> LocalTime.of(17, 0)
                Regex("(?:por|de) la noche").containsMatchIn(t) -> LocalTime.of(21, 0)
                else -> null
            }
        }

        var h = m.groupValues[1].toIntOrNull() ?: return null
        val min: Int
        val period: String

        when (m.groupValues.size) {
            7 -> {
                val baseMin = m.groupValues[2].toIntOrNull() ?: 0
                val plusWord = m.groupValues[3]
                val minusWord = m.groupValues[4]
                period = m.groupValues[5].ifBlank { m.groupValues[6] }
                min = when {
                    plusWord == "media" -> 30
                    plusWord == "cuarto" -> 15
                    minusWord == "cuarto" -> {
                        h = if (h <= 1) 12 else h - 1
                        45
                    }
                    else -> baseMin
                }
            }
            5 -> {
                min = m.groupValues[2].toIntOrNull() ?: 0
                period = m.groupValues[3].ifBlank { m.groupValues[4] }
            }
            else -> {
                val plusWord = m.groupValues[2]
                val minusWord = m.groupValues[3]
                period = m.groupValues[4].ifBlank { m.groupValues[5] }
                min = when {
                    plusWord == "media" -> 30
                    plusWord == "cuarto" -> 15
                    minusWord == "cuarto" -> {
                        h = if (h <= 1) 12 else h - 1
                        45
                    }
                    else -> 0
                }
            }
        }

        val globalPeriod = period.ifBlank {
            when {
                Regex("(?:de|por) la noche|(?:de|por) la tarde|\\bpm\\b").containsMatchIn(t) -> "tarde"
                Regex("(?:de|por) la manana|\\bam\\b").containsMatchIn(t) -> "manana"
                else -> ""
            }
        }

        if ((globalPeriod == "tarde" || globalPeriod == "pm") && h in 1..11) {
            h += 12
        } else if (globalPeriod == "noche" && h in 6..11) {
            h += 12
        } else if (globalPeriod == "noche" && h == 12) {
            h = 0
        } else if ((globalPeriod == "manana" || globalPeriod == "am") && h == 12) {
            h = 0
        }

        return if (h in 0..23 && min in 0..59) LocalTime.of(h, min) else null
    }

    fun parseDate(rawNorm: String, tm: LocalTime?, today: LocalDate = LocalDate.now(), nowTime: LocalTime = LocalTime.now()): LocalDate {
        val t = norm(rawNorm)
            .replace(Regex("(?:de|por)\\s+la\\s+manana"), "")
            .replace("manana a ", "manana ")

        parseRelativeDateTime(t, LocalDateTime.of(today, nowTime))?.let { return it.toLocalDate() }

        Regex("(?:dentro de|en)\\s+(\\d{1,3})\\s+dias?").find(t)?.let { m ->
            val n = m.groupValues[1].toLongOrNull()
            if (n != null && n in 1..365) return today.plusDays(n)
        }
        if ("la semana que viene" in t || "proxima semana" in t) return today.plusWeeks(1)
        if ("pasado manana" in t) return today.plusDays(2)
        if (Regex("\\bmanana\\b").containsMatchIn(t)) return today.plusDays(1)
        if (Regex("\\bhoy\\b").containsMatchIn(t)) return today

        Regex("\\b(\\d{1,2})\\s+de\\s+(enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre)\\b")
            .find(t)?.let { m ->
                val day = m.groupValues[1].toIntOrNull()
                val month = months[m.groupValues[2]]
                if (day != null && month != null) {
                    val candidate = runCatching { LocalDate.of(today.year, month, day) }.getOrNull()
                    if (candidate != null) return if (candidate.isBefore(today)) candidate.plusYears(1) else candidate
                }
            }

        Regex("(?:el\\s+)?dia\\s+(\\d{1,2})\\b").find(t)?.let { m ->
            val day = m.groupValues[1].toIntOrNull()
            if (day != null && day in 1..31) {
                val thisMonth = runCatching { today.withDayOfMonth(day) }.getOrNull()
                if (thisMonth != null && !thisMonth.isBefore(today)) return thisMonth
                val nextMonth = runCatching { today.plusMonths(1).withDayOfMonth(day) }.getOrNull()
                if (nextMonth != null) return nextMonth
            }
        }

        if (!Regex("de\\s+lunes\\s+a").containsMatchIn(t)) {
            days.entries.firstOrNull { Regex("\\b${it.key}\\b").containsMatchIn(t) }?.let {
                return today.with(TemporalAdjusters.nextOrSame(it.value)).let { cand ->
                    if (cand == today && tm != null && tm.isBefore(nowTime)) today.plusWeeks(1) else cand
                }
            }
        }

        return if (tm != null && LocalDateTime.of(today, tm).isBefore(LocalDateTime.of(today, nowTime))) {
            today.plusDays(1)
        } else {
            today
        }
    }

    fun parseRepeat(rawNorm: String): String {
        val t = norm(rawNorm)
        return when {
            Regex("todos los dias|cada dia|diariamente|diari[ao]s?").containsMatchIn(t) -> "d"
            Regex("cada semana|todas las semanas|semanalmente|semanal|todos los (lunes|martes|miercoles|jueves|viernes|sabados|domingos)").containsMatchIn(t) -> "w"
            Regex("cada mes|todos los meses|mensualmente|mensual").containsMatchIn(t) -> "m"
            Regex("cada ano|todos los anos|anualmente|anual").containsMatchIn(t) -> "y"
            else -> ""
        }
    }

    fun parseDaysOfWeek(rawNorm: String): Set<Int> {
        val t = norm(rawNorm)
        if (Regex("de\\s+lunes\\s+a\\s+viernes|lunes\\s+a\\s+viernes|entre\\s+semana|dias\\s+laborables").containsMatchIn(t)) {
            return setOf(1, 2, 3, 4, 5)
        }
        if (Regex("de\\s+lunes\\s+a\\s+sabado|lunes\\s+a\\s+sabado").containsMatchIn(t)) {
            return setOf(1, 2, 3, 4, 5, 6)
        }
        if (Regex("fines\\s+de\\s+semana|fin\\s+de\\s+semana|sabado\\s+y\\s+domingo").containsMatchIn(t)) {
            return setOf(6, 7)
        }
        if (Regex("todos\\s+los\\s+dias|cada\\s+dia|diario").containsMatchIn(t)) {
            return emptySet()
        }
        val found = mutableSetOf<Int>()
        dayNumbers.forEach { (word, num) ->
            if (Regex("\\b${word}s?\\b").containsMatchIn(t)) found.add(num)
        }
        return found
    }

    /** Extrae un título corto y natural de respaldo cuando no hay conexión con Gemini. */
    fun extractReminderTitle(raw: String): String {
        var s = replaceSpokenHours(norm(raw))
        s = s.replace(Regex("^(?:hola|oye|por favor|asistente|disculpa)[,\\s]+"), "")
        s = s.replace(Regex("^(?:me puedes|puedes|quiero que|quiero|necesito que|necesito|haz el favor de)\\s+"), "")
        s = s.replace(
            Regex("^(?:recuerdame|recuerda|avisame|avisa|anademe|anade|apuntame|apunta|agregame|agrega|poneme|ponme|pone|poner|ponga|pon|guardame|guarda|creame|crea|programame|programa|meteme|mete|dime)(?:\\s+(?:que|para|a|en))?\\b"),
            ""
        ).trim()

        s = s.replace(Regex("(?:dentro de|en)\\s+(?:media hora|una hora|1 hora|\\d{1,2}\\s+horas?|\\d{1,3}\\s+minutos?)"), " ")
        s = s.replace(
            Regex("(?:a las|a la|de las|de la|sobre las|sobre la|para las|para la|las|la)\\s*\\d{1,2}(?:[:.h]\\s*\\d{2})?(?:\\s*(?:y\\s*(?:media|cuarto)|menos\\s*cuarto))?(?:\\s*(?:de|por)\\s*la\\s*(?:manana|tarde|noche)|\\s*(?:am|pm))?"),
            " "
        )
        s = s.replace(Regex("\\b\\d{1,2}[:.h]\\d{2}(?:\\s*(?:de|por)\\s*la\\s*(?:manana|tarde|noche)|\\s*(?:am|pm))?\\b"), " ")
        s = s.replace(Regex("\\b\\d{1,2}\\s*(?:y\\s*(?:media|cuarto)|menos\\s*cuarto)?\\s*(?:(?:de|por)\\s*la\\s*(?:manana|tarde|noche)|am|pm)\\b"), " ")
        s = s.replace(Regex("(?:de|por)\\s+la\\s+(?:manana|tarde|noche)|al\\s+mediodia|a\\s+medianoche"), " ")

        s = s.replace(Regex("(?:dentro de|en)\\s+\\d{1,3}\\s+dias?"), " ")
        s = s.replace(Regex("la\\s+semana\\s+que\\s+viene|proxima\\s+semana"), " ")
        s = s.replace(Regex("pasado\\s+manana|\\bmanana\\b|\\bhoy\\b"), " ")
        s = s.replace(Regex("\\b\\d{1,2}\\s+de\\s+(?:enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre)\\b"), " ")
        s = s.replace(Regex("(?:el\\s+)?dia\\s+\\d{1,2}\\b"), " ")
        s = s.replace(Regex("(?:el\\s+|los\\s+|proximo\\s+)?\\b(?:lunes|martes|miercoles|jueves|viernes|sabado|domingo)s?\\b"), " ")
        s = s.replace(Regex("\\b(?:todos los dias|cada dia|cada semana|cada mes|cada ano|diariamente|diari[ao]s?|semanal(?:mente)?|mensual(?:mente)?|anual(?:mente)?)\\b"), " ")

        s = s.replace(Regex("\\s+"), " ").trim().trim(',', '.', ':', ';', '-', '¿', '?')
        var prev: String
        do {
            prev = s
            s = s.replace(
                Regex("^(?:munas|munos|muna|unas|unos|una|un|el|la|los|las)?\\s*(?:alarmas?|despertador(?:es)?|recordatorios?|avisos?|tareas?)(?:\\s+(?:de|para|que|con|a))?\\b"),
                ""
            ).trim()
            s = s.replace(Regex("^(?:que\\s+)?(?:tengo\\s+que|hay\\s+que)\\s+"), "").trim()
            s = s.replace(Regex("^(?:para\\s+)?(?:tomar(?:me|se|nos)?)(?:\\s+(?:una|un|el|la|las|los))?(?:\\s+(?:pastillas?|comprimidos?|capsulas?|dosis)\\s+(?:de)?)?\\b"), "").trim()
            s = s.replace(Regex("^(?:munas|unas|unos|una|un|para|de|el|la|los|las|que)\\s+"), "").trim()
        } while (s != prev)

        s = s.replace(Regex("\\s+(?:de|para|a|el|la|los|las)$"), "").trim().trim(',', '.', ':', ';', '-')

        if (s.isBlank() || s in setOf("alarma", "alarmas", "despertador", "recordatorio", "aviso", "hora", "e", "y", "a", "de", "la", "el", "una", "un", "munas", "diaria", "diario")) {
            return ""
        }

        if (Regex("^cita\\s+(?:del|de|con el)?\\s*medico$").matches(s)) {
            return "Cita médico"
        }

        return s.replace(Regex("\\bmedico\\b"), "médico")
            .replace(Regex("\\bmedica\\b"), "médica")
            .replace(Regex("\\bmatematicas\\b"), "matemáticas")
            .replace(Regex("\\btelefono\\b"), "teléfono")
            .replace(Regex("\\bdia\\b"), "día")
            .replaceFirstChar { it.uppercase() }
    }

    fun extractMedInfo(raw: String): Triple<String, String, Set<Int>> {
        val t = norm(raw)
        val daysSet = parseDaysOfWeek(t)

        val doseMatch = Regex("\\b(\\d+(?:[.,]\\d+)?\\s*(?:mg|g|ml|pastillas?|comprimidos?|capsulas?|gotas?))\\b").find(t)
        val dose = doseMatch?.groupValues?.get(1)?.trim() ?: "Según receta"

        var candidate = ""
        Regex("(?:llamad[ao]|que se llama|de nombre)\\s+([a-z0-9\\s-]+?)(?=\\s+(?:de\\s+lunes|lunes|martes|miercoles|jueves|viernes|sabado|domingo|todos|cada|a\\s+las|a\\s+la|de\\s+las|por\\s+la|\\d|$))")
            .find(t)?.let { candidate = it.groupValues[1].trim() }

        if (candidate.isBlank()) {
            var s = t
            s = s.replace(Regex("^(?:hola|por favor|oye)[,\\s]+"), "")
            s = s.replace(Regex("^(?:recuerdame|avisame|anademe|anade|apuntame|apunta|agregame|agrega|poneme|ponme|pone|poner|pon|guardame|guarda|creame|crea|tengo que)(?:\\s+tomar)?\\b"), " ")
            s = s.replace(Regex("(?:a las|a la|de las|de la|sobre las|para las)\\s*\\d{1,2}(?:[:.h]\\s*\\d{2})?(?:\\s*(?:y\\s*(?:media|cuarto)|menos\\s*cuarto))?(?:\\s*(?:de|por)\\s*la\\s*(?:manana|tarde|noche)|\\s*(?:am|pm))?"), " ")
            s = s.replace(Regex("\\b\\d{1,2}[:.h]\\d{2}\\b"), " ")
            s = s.replace(Regex("(?:de|por)\\s+la\\s+(?:manana|tarde|noche)"), " ")
            s = s.replace(Regex("de\\s+lunes\\s+a\\s+(?:viernes|sabado)|fines?\\s+de\\s+semana|todos\\s+los\\s+dias|cada\\s+dia|entre\\s+semana"), " ")
            s = s.replace(Regex("\\b(?:lunes|martes|miercoles|jueves|viernes|sabado|domingo)s?\\b"), " ")
            s = s.replace(Regex("\\b(?:una|un|la|el|las|los|mi|mis)?\\s*(?:pastillas?|medicamentos?|medicinas?|medicacion|pildoras?|capsulas?|jarabes?|gotas?|comprimidos?|tomas?)\\b"), " ")
            s = s.replace(Regex("\\b(?:llamad[ao]|tomar|de|para|con|la|el|una|un)\\b"), " ")
            if (doseMatch != null) s = s.replace(doseMatch.value, " ")
            candidate = s.replace(Regex("\\s+"), " ").trim().trim(',', '.')
        }

        if (candidate.isNotBlank() && doseMatch != null) {
            candidate = candidate.replace(doseMatch.value, " ").replace(Regex("\\s+"), " ").trim()
        }
        val cleanName = candidate.ifBlank { "Medicación" }.replaceFirstChar { it.uppercase() }
        return Triple(cleanName, dose, daysSet)
    }

    fun extractListItems(raw: String): List<String> {
        val clean = raw.replace(Regex("(?i)\\b(?:(?:en|a)\\s+)?(?:la\\s+|mi\\s+)?lista(?:\\s+de\\s+(?:la\\s+)?compra)?\\b"), " ")
        val skip = setOf("hola", "oye", "por", "favor", "asistente", "anade", "anademe", "apunta", "apuntame", "agrega", "agregame", "pon", "pone", "ponme", "mete", "meteme", "guarda", "guardame", "escribe")
        val glue = setOf("de", "del", "con", "sin", "para", "al")
        val starters = setOf("un", "una", "unos", "unas", "dos", "tres", "cuatro", "cinco", "seis", "medio", "media")
        val adjectives = setOf("higienico", "integral", "entera", "desnatada", "semidesnatada", "verde", "rojo", "roja", "negro", "blanco", "frito", "molido", "rallado", "dental", "picada", "cola")
        val items = mutableListOf<MutableList<String>>()
        var joinNext = false
        var start = true
        var cut = false
        Regex("[^\\s,;.]+|[,;]").findAll(clean).map { it.value }.forEach { w ->
            val n = norm(w)
            when {
                start && n in skip -> Unit
                n == "," || n == ";" || n == "y" || n == "e" -> { cut = true; joinNext = false }
                else -> {
                    start = false
                    val attach = !cut && items.isNotEmpty() && (joinNext || n in glue || n in adjectives)
                    if (attach) items.last().add(w) else items.add(mutableListOf(w))
                    joinNext = n in glue || n in starters || n.all { it.isDigit() } || (joinNext && n in setOf("la", "el"))
                    cut = false
                }
            }
        }
        return items.map { it.joinToString(" ").replaceFirstChar { c -> c.uppercase() } }
    }

    private val addVerb = Regex("^(?:(?:hola|oye|por favor)[, ]+)?(?:anade|anademe|apunta|apuntame|agrega|agregame|pon|pone|ponme|mete|meteme|guarda|escribe)\\b")

    private suspend fun handleLocal(raw: String, t: String, c: Context): Result? {
        if (addVerb.containsMatchIn(t) && Regex("\\blista\\b").containsMatchIn(t) && !Regex("alarma|recordatorio|a las \\d").containsMatchIn(t)) {
            val items = if (addVerb.containsMatchIn(t)) extractListItems(raw) else emptyList()
            if (items.isNotEmpty()) {
                items.forEach { Store.addTodo(it) }
                return Result("Añadido a tu lista: ${items.joinToString(", ")}.")
            }
        }
        if (Regex("\\b(abre|abreme|ensename|muestra|muestrame|ve a|ir a)\\b.{0,20}\\bmapas?\\b").containsMatchIn(t)) {
            return Result("Abro Mapas.", openMapsTab = true)
        }
        val place = Regex("farmacia|hospital|centro de salud|supermercado|restaurante|cafeteria|gasolinera|cajero|banco|parque|gimnasio|hotel|\\bbar\\b").find(t)?.value
        if (place != null && !addVerb.containsMatchIn(t) && Regex("cerca|cercan|donde hay|^busca|en el mapa").containsMatchIn(t)) {
            val loc = if (DeviceActions.hasLocation(c)) DeviceActions.fetchExactLocation(c, recordHistory = true) else null
            if (loc == null) return Result("Activa el GPS y el permiso de ubicación para buscar en Mapas.", openMapsTab = true)
            val found = DeviceActions.searchNearbyPlaces(c, place, loc.latitude, loc.longitude)
            MapState.centerLat = loc.latitude
            MapState.centerLng = loc.longitude
            MapState.lastQuery = place
            MapState.places.clear()
            MapState.places.addAll(found)
            MapState.selectedPlace = found.firstOrNull()
            val msg = if (found.isEmpty()) "No he encontrado resultados para $place cerca." else "El más cercano es ${found.first().name}. Te lo enseño en Mapas."
            return Result(msg, openMapsTab = true, places = found.take(5))
        }
        return null
    }

    private fun formatDaysSummary(daysSet: Set<Int>): String {
        if (daysSet.isEmpty() || daysSet.size == 7) return "todos los días"
        if (daysSet == setOf(1, 2, 3, 4, 5)) return "de lunes a viernes"
        val names = mapOf(1 to "lunes", 2 to "martes", 3 to "miércoles", 4 to "jueves", 5 to "viernes", 6 to "sábado", 7 to "domingo")
        return daysSet.sorted().mapNotNull { names[it] }.joinToString(", ")
    }

    /* -------------------- Ejecución de herramientas reales para Gemini -------------------- */

    private class ToolContextResult {
        var callNumber: String? = null
        var callLabel: String? = null
        var pendingShare: PendingLocationShare? = null
        var openMapsTab: Boolean = false
        var routeTarget: Triple<Double, Double, String>? = null
        var places: List<PlaceItem> = emptyList()
    }

    private suspend fun executeGeminiTool(
        name: String,
        args: JSONObject,
        c: Context,
        sideEffects: ToolContextResult
    ): JSONObject {
        return when (name) {
            "crear_alarma_recordatorio" -> {
                val titulo = args.optString("titulo", "").trim().take(120)
                val fechaStr = args.optString("fecha", LocalDate.now().toString())
                val horaStr = args.optString("hora", "").trim()
                val repRaw = args.optString("repeticion", "none")
                val rep = if (repRaw in listOf("d", "w", "m", "y")) repRaw else ""
                val isMed = args.optBoolean("es_medicacion", false)

                val date = runCatching { LocalDate.parse(fechaStr) }.getOrDefault(LocalDate.now())
                val time = horaStr.takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }

                val nowDt = LocalDateTime.now()
                if (date.isBefore(nowDt.toLocalDate()) || (time != null && LocalDateTime.of(date, time).isBefore(nowDt.minusMinutes(1)))) {
                    return JSONObject()
                        .put("ok", false)
                        .put("error", "La fecha o la hora solicitada ya han pasado. Pide una fecha/hora futura.")
                }

                if (isMed) {
                    val medTime = time ?: LocalTime.of(9, 0)
                    val dose = args.optString("dosis", "").ifBlank { "Según receta" }
                    val daysArr = args.optJSONArray("dias_semana")
                    val daysSet = mutableSetOf<Int>()
                    if (daysArr != null) {
                        for (i in 0 until daysArr.length()) {
                            val d = daysArr.optInt(i, 0)
                            if (d in 1..7) daysSet.add(d)
                        }
                    }
                    val medName = titulo.ifBlank { "Medicación" }
                    val med = Med(System.currentTimeMillis(), medName, dose, listOf(medTime), daysSet, null)
                    Store.addMed(c, med)
                    JSONObject()
                        .put("ok", true)
                        .put("tipo", "medicacion")
                        .put("nombre", medName)
                        .put("hora", medTime.format(HHMM))
                        .put("dias", formatDaysSummary(daysSet))
                } else {
                    val rem = Reminder(System.currentTimeMillis(), titulo, date, time, rep)
                    Store.addRem(c, rem)
                    JSONObject()
                        .put("ok", true)
                        .put("tipo", "alarma_agenda")
                        .put("id", rem.id)
                        .put("titulo", titulo)
                        .put("fecha", date.toString())
                        .put("hora", time?.format(HHMM) ?: "")
                        .put("repeticion", rep)
                        .put("programada_en_android", true)
                }
            }

            "consultar_agenda" -> {
                val fechaStr = args.optString("fecha", "").ifBlank { LocalDate.now().toString() }
                val d = runCatching { LocalDate.parse(fechaStr) }.getOrDefault(LocalDate.now())
                val rems = JSONArray()
                Store.rems.filter { Store.occurs(it, d) && !Store.isDone(it, d) }
                    .sortedBy { it.time ?: LocalTime.MAX }
                    .forEach { r ->
                        rems.put(
                            JSONObject()
                                .put("id", r.id)
                                .put("titulo", r.title.ifBlank { "Alarma" })
                                .put("fecha", r.date.toString())
                                .put("hora", r.time?.format(HHMM) ?: "Todo el día")
                                .put("repeticion", r.repeat)
                        )
                    }
                val meds = JSONArray()
                Store.doses(d).forEach { dose ->
                    meds.put(
                        JSONObject()
                            .put("medicamento", dose.med.name)
                            .put("hora", dose.time.format(HHMM))
                            .put("estado", when (dose.state) { 'T' -> "tomada"; 'S' -> "omitida"; else -> "pendiente" })
                    )
                }
                JSONObject().put("fecha", d.toString()).put("alarmas_recordatorios", rems).put("medicacion", meds)
            }

            "modificar_alarma" -> {
                val q = norm(args.optString("buscar_titulo", ""))
                val target = if (q == "ultima" || q == "ultimo" || q.isBlank()) {
                    Store.rems.lastOrNull()
                } else {
                    Store.rems.lastOrNull { q in norm(it.title) || norm(it.title) in q }
                }
                if (target == null) {
                    JSONObject().put("ok", false).put("error", "No encontré esa alarma en tu agenda.")
                } else {
                    val newTitle = args.optString("nuevo_titulo", "").takeIf { it.isNotBlank() }
                    val newDate = args.optString("nueva_fecha", "").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    val newTime = args.optString("nueva_hora", "").takeIf { it.isNotBlank() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                    val updated = Store.updateRem(c, target.id, newTitle, newDate, newTime)
                    if (updated != null) {
                        JSONObject()
                            .put("ok", true)
                            .put("titulo", updated.title)
                            .put("fecha", updated.date.toString())
                            .put("hora", updated.time?.format(HHMM) ?: "")
                    } else {
                        JSONObject().put("ok", false).put("error", "No se pudo modificar.")
                    }
                }
            }

            "eliminar_alarma" -> {
                val q = norm(args.optString("buscar_titulo", ""))
                val target = if (q == "ultima" || q == "ultimo" || q.isBlank()) {
                    Store.rems.lastOrNull()
                } else {
                    Store.rems.lastOrNull { q in norm(it.title) || norm(it.title) in q }
                }
                if (target == null) {
                    JSONObject().put("ok", false).put("error", "No encontré ninguna alarma con ese nombre.")
                } else {
                    Store.delRem(c, target)
                    JSONObject().put("ok", true).put("eliminada", target.title.ifBlank { target.time?.format(HHMM) ?: "Alarma" })
                }
            }

            "consultar_medicacion" -> {
                val fechaStr = args.optString("fecha", "").ifBlank { LocalDate.now().toString() }
                val d = runCatching { LocalDate.parse(fechaStr) }.getOrDefault(LocalDate.now())
                val arr = JSONArray()
                Store.doses(d).forEach { dose ->
                    arr.put(
                        JSONObject()
                            .put("nombre", dose.med.name)
                            .put("dosis", dose.med.dose)
                            .put("hora", dose.time.format(HHMM))
                            .put("estado", when (dose.state) { 'T' -> "tomada"; 'S' -> "omitida"; else -> "pendiente" })
                    )
                }
                JSONObject().put("fecha", d.toString()).put("tomas", arr)
            }

            "consultar_lista" -> {
                val arr = JSONArray()
                Store.todos.forEach { t ->
                    arr.put(JSONObject().put("texto", t.text).put("completado", t.done))
                }
                JSONObject().put("elementos", arr)
            }

            "anadir_elementos_lista" -> {
                val arr = args.optJSONArray("elementos") ?: JSONArray()
                val added = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val txt = arr.optString(i).trim()
                    if (txt.isNotBlank()) {
                        Store.addTodo(txt)
                        added.add(txt.replaceFirstChar { it.uppercase() })
                    }
                }
                JSONObject().put("ok", added.isNotEmpty()).put("anadidos", JSONArray(added))
            }

            "modificar_elemento_lista" -> {
                val q = args.optString("buscar_texto", "")
                val done = if (args.has("completado")) args.optBoolean("completado") else null
                val newTxt = args.optString("nuevo_texto", "").takeIf { it.isNotBlank() }
                val updated = Store.toggleTodoByQuery(q, done, newTxt)
                if (updated != null) JSONObject().put("ok", true).put("elemento", updated.text).put("completado", updated.done)
                else JSONObject().put("ok", false).put("error", "No encontré ese elemento en la lista.")
            }

            "eliminar_elemento_lista" -> {
                val q = args.optString("buscar_texto", "")
                val removed = Store.delTodoByQuery(q)
                if (removed != null) JSONObject().put("ok", true).put("eliminado", removed.text)
                else JSONObject().put("ok", false).put("error", "No encontré ese elemento en la lista.")
            }

            "buscar_contacto" -> {
                val q = args.optString("consulta", "")
                val matches = DeviceActions.searchContacts(c, q)
                val arr = JSONArray()
                matches.forEach { m ->
                    arr.put(JSONObject().put("nombre", m.name).put("telefono", m.phone).put("origen", m.relationOrSource))
                }
                JSONObject()
                    .put("permiso_contactos", DeviceActions.hasContacts(c))
                    .put("cantidad", matches.size)
                    .put("contactos", arr)
            }

            "obtener_ubicacion_actual" -> {
                if (!DeviceActions.hasLocation(c)) {
                    JSONObject().put("ok", false).put("error", "No hay permiso de ubicación concedido.")
                } else {
                    val loc = DeviceActions.fetchExactLocation(c, recordHistory = true)
                    if (loc == null) {
                        JSONObject().put("ok", false).put("error", "No se pudo obtener el GPS ahora. Comprueba que la ubicación esté activada.")
                    } else {
                        val lbl = LocationHistory.resolveLabel(c, loc.latitude, loc.longitude)
                        MapState.centerLat = loc.latitude
                        MapState.centerLng = loc.longitude
                        JSONObject()
                            .put("ok", true)
                            .put("lat", loc.latitude)
                            .put("lng", loc.longitude)
                            .put("direccion_aprox", lbl)
                    }
                }
            }

            "consultar_historial_ubicaciones" -> {
                val soloUltimo = args.optBoolean("solo_ultimo", false)
                val habituales = args.optBoolean("lugares_habituales", false)
                val fechaStr = args.optString("fecha", "").trim()
                if (!Store.locationHistoryEnabled && LocationHistory.entries.isEmpty()) {
                    JSONObject().put("ok", false).put("error", "El historial de ubicaciones está desactivado en Ajustes o todavía no hay registros.")
                } else if (habituales) {
                    val freq = LocationHistory.frequentPlaces(c)
                    val arr = JSONArray()
                    freq.forEach { (e, count) ->
                        arr.put(JSONObject().put("lugar", e.label).put("visitas", count).put("lat", e.lat).put("lng", e.lng))
                    }
                    JSONObject().put("ok", true).put("lugares_habituales", arr)
                } else if (soloUltimo || fechaStr.isBlank()) {
                    val latest = LocationHistory.latest(c)
                    if (latest == null) JSONObject().put("ok", false).put("error", "No hay ubicaciones guardadas todavía.")
                    else JSONObject().put("ok", true).put("ultimo", JSONObject().put("fecha", latest.date).put("hora", latest.time).put("lugar", latest.label).put("lat", latest.lat).put("lng", latest.lng))
                } else {
                    val d = runCatching { LocalDate.parse(fechaStr) }.getOrNull()
                    if (d == null) JSONObject().put("ok", false).put("error", "Fecha no válida.")
                    else {
                        val list = LocationHistory.byDate(c, d).take(8)
                        val arr = JSONArray()
                        list.forEach { e -> arr.put(JSONObject().put("hora", e.time).put("lugar", e.label).put("lat", e.lat).put("lng", e.lng)) }
                        JSONObject().put("ok", true).put("fecha", d.toString()).put("registros", arr)
                    }
                }
            }

            "preparar_envio_ubicacion" -> {
                val cname = args.optString("nombre_contacto", "").trim()
                val phone = args.optString("telefono", "").trim()
                if (!DeviceActions.hasLocation(c)) {
                    JSONObject().put("ok", false).put("error", "Falta el permiso de ubicación.")
                } else {
                    val loc = DeviceActions.fetchExactLocation(c, recordHistory = true)
                    if (loc == null) {
                        JSONObject().put("ok", false).put("error", "No se pudo obtener la ubicación actual.")
                    } else {
                        val lbl = LocationHistory.resolveLabel(c, loc.latitude, loc.longitude)
                        sideEffects.pendingShare = PendingLocationShare(cname, phone, loc.latitude, loc.longitude, lbl)
                        JSONObject()
                            .put("ok", true)
                            .put("requiere_confirmacion_usuario", true)
                            .put("destinatario", cname)
                            .put("telefono", phone)
                            .put("ubicacion", lbl)
                    }
                }
            }

            "llamar_contacto" -> {
                val label = args.optString("nombre_o_numero", "").trim()
                val phoneArg = args.optString("telefono", "").trim()
                val n = norm(label)
                val num = when {
                    "policia" in n || n == "911" -> "911"
                    "ambulancia" in n || "emergencia" in n || n == "112" -> "112"
                    phoneArg.isNotBlank() -> phoneArg
                    else -> DeviceActions.searchContacts(c, label).firstOrNull()?.phone ?: label
                }
                sideEffects.callNumber = num
                sideEffects.callLabel = label.ifBlank { num }
                JSONObject().put("ok", true).put("llamando_a", sideEffects.callLabel).put("numero", num)
            }

            "buscar_lugares_cercanos" -> {
                val q = args.optString("consulta_o_categoria", "").trim()
                val fromHist = args.optBoolean("usar_ultima_ubicacion_historial", false)
                val radius = args.optInt("radio_metros", 2500)
                val pinFirst = args.optBoolean("fijar_primero", false)

                var lat: Double? = null
                var lng: Double? = null
                if (fromHist) {
                    val last = LocationHistory.latest(c)
                    if (last != null) { lat = last.lat; lng = last.lng }
                }
                if (lat == null || lng == null) {
                    val loc = DeviceActions.fetchExactLocation(c, recordHistory = true)
                    if (loc != null) { lat = loc.latitude; lng = loc.longitude }
                }
                if (lat == null || lng == null) {
                    JSONObject().put("ok", false).put("error", "No se pudo obtener la ubicación para buscar lugares cercanos.")
                } else {
                    val found = DeviceActions.searchNearbyPlaces(c, q, lat, lng, radius)
                    MapState.centerLat = lat
                    MapState.centerLng = lng
                    MapState.lastQuery = q
                    MapState.places.clear()
                    MapState.places.addAll(found)
                    MapState.selectedPlace = found.firstOrNull()
                    if (pinFirst && found.isNotEmpty()) {
                        Store.pinPlace(found.first())
                    }
                    sideEffects.places = found.take(5)
                    sideEffects.openMapsTab = found.isNotEmpty()
                    val arr = JSONArray()
                    found.take(6).forEach { p ->
                        arr.put(
                            JSONObject()
                                .put("nombre", p.name)
                                .put("direccion", p.address)
                                .put("distancia_metros", p.distanceMeters)
                                .put("lat", p.lat)
                                .put("lng", p.lng)
                                .put("valoracion", p.rating ?: JSONObject.NULL)
                                .put("horario", p.hours)
                        )
                    }
                    JSONObject()
                        .put("ok", true)
                        .put("total", found.size)
                        .put("fijado_en_mapas", pinFirst && found.isNotEmpty())
                        .put("lugares", arr)
                }
            }

            "abrir_ruta_en_mapas" -> {
                val placeName = args.optString("nombre_lugar", "").trim()
                var lat = if (args.has("lat")) args.optDouble("lat") else Double.NaN
                var lng = if (args.has("lng")) args.optDouble("lng") else Double.NaN
                if (lat.isNaN() || lng.isNaN()) {
                    val match = (MapState.places + MapState.pinned).firstOrNull {
                        norm(placeName) in norm(it.name) || norm(it.name) in norm(placeName)
                    } ?: MapState.selectedPlace
                    if (match != null) {
                        lat = match.lat; lng = match.lng
                    }
                }
                if (lat.isNaN() || lng.isNaN()) {
                    JSONObject().put("ok", false).put("error", "No tengo coordenadas del lugar. Primero búscalo en Mapas o dime qué sitio quieres buscar.")
                } else {
                    sideEffects.routeTarget = Triple(lat, lng, placeName)
                    JSONObject().put("ok", true).put("abriendo_indicaciones_para", placeName)
                }
            }

            else -> JSONObject().put("ok", false).put("error", "Herramienta no reconocida: $name")
        }
    }

    private suspend fun postBackendChat(payload: JSONObject): JSONObject? = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.BACKEND_URL.trimEnd('/')
        if (baseUrl.isBlank()) return@withContext null
        runCatching {
            val conn = URL("$baseUrl/chat").openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 9000
                conn.readTimeout = 28000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("Accept", "application/json")
                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
                } else null
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    /** Ejecuta la conversación con Gemini y su bucle de Function Calling sobre toda la app. */
    private suspend fun askGeminiWithTools(raw: String, hist: List<Pair<String, String>>, c: Context): Result? {
        val sideEffects = ToolContextResult()
        val initialPayload = JSONObject()
            .put("message", raw)
            .put("assistantName", Store.assistantName)
            .put("userName", Store.userName)
            .put("today", LocalDate.now().toString())
            .put("now", LocalTime.now().format(HHMM))
            .put("timezone", ZoneId.systemDefault().id)
            .put(
                "history",
                JSONArray(hist.takeLast(8).map { JSONObject().put("role", it.first).put("content", it.second) })
            )

        var resp = postBackendChat(initialPayload) ?: return null
        var rounds = 0

        while (resp.optString("status") == "tool_calls" && rounds < 4) {
            rounds++
            val calls = resp.optJSONArray("calls") ?: break
            val contents = resp.optJSONArray("contents") ?: break
            val fnResponses = JSONArray()

            for (i in 0 until calls.length()) {
                val call = calls.getJSONObject(i)
                val name = call.getString("name")
                val args = call.optJSONObject("args") ?: JSONObject()
                val toolOut = executeGeminiTool(name, args, c, sideEffects)
                fnResponses.put(JSONObject().put("name", name).put("response", toolOut))
            }

            val nextPayload = JSONObject()
                .put("assistantName", Store.assistantName)
                .put("userName", Store.userName)
                .put("today", LocalDate.now().toString())
                .put("now", LocalTime.now().format(HHMM))
                .put("timezone", ZoneId.systemDefault().id)
                .put(
                    "toolRound",
                    JSONObject()
                        .put("contents", contents)
                        .put("functionResponses", fnResponses)
                )

            resp = postBackendChat(nextPayload) ?: return null
        }

        val text = resp.optString("text", "").trim()
        if (text.isBlank()) return null

        return Result(
            text = text,
            emergency = sideEffects.callNumber in setOf("911", "112"),
            callNumber = sideEffects.callNumber,
            callLabel = sideEffects.callLabel,
            pendingShare = sideEffects.pendingShare,
            openMapsTab = sideEffects.openMapsTab,
            routeTarget = sideEffects.routeTarget,
            places = sideEffects.places
        )
    }

    /* -------------------- Punto de entrada principal -------------------- */

    suspend fun handle(raw: String, hist: List<Pair<String, String>>, c: Context): Result {
        val t = norm(raw)
        val bot = Store.assistantName

        // 1. Seguridad inmediata ante frases de riesgo (0 latencia, siempre local)
        if (Regex("suicid|matarme|quitarme la vida|hacerme dano|no quiero vivir|autolesi").containsMatchIn(t)) {
            pendingReminder = null; pendingMed = null
            return Result(
                "Siento mucho que estés sufriendo así. No tienes que pasar por esto a solas. Voy a abrir el teléfono para que hables ahora mismo con ayuda.",
                emergency = true,
                callNumber = "024",
                callLabel = "Línea 024"
            )
        }

        // 2. Emergencias directas inmediatas (911 / 112 sin esperar red)
        val isReminderPhrase = Regex("^(?:recuerd\\w*|avis\\w*|apunt\\w*|anad\\w*|pon\\w*|cre\\w*|program\\w*)\\b").containsMatchIn(t) ||
            Regex("\\b(alarma|recordatorio)\\b").containsMatchIn(t)
        if (!isReminderPhrase && Regex("\\b(ambulancia|emergencia|112|socorro|auxilio)\\b").containsMatchIn(t) && Regex("llama|necesito|pide|urge").containsMatchIn(t)) {
            return Result("Te redirijo ahora mismo para llamar a la Ambulancia (112).", emergency = true, callNumber = "112", callLabel = "Ambulancia")
        }
        if (!isReminderPhrase && Regex("\\b(policia|911)\\b").containsMatchIn(t) && Regex("llama|necesito|pide|urge").containsMatchIn(t)) {
            return Result("Te redirijo ahora mismo para llamar a la Policía (911).", emergency = true, callNumber = "911", callLabel = "Policía")
        }

        // 3. Saludo directo con identidad personalizada (0 consumo de API)
        if (Regex("^(hola|buenos dias|buenas tardes|buenas noches|quien eres|como te llamas)[!?.\\s]*$").matches(t)) {
            val u = Store.userName
            val greet = if (u.isNotBlank()) "¡Hola, $u!" else "¡Hola!"
            return Result("$greet Soy $bot, ¿en qué puedo ayudarte hoy?")
        }

        // 4. Intentar primero con el motor central Gemini + Function Calling (comprende todo el lenguaje natural y contexto)
        handleLocal(raw, t, c)?.let { return it }
        askGeminiWithTools(raw, hist, c)?.let { return it }

        // 5. Respaldo inteligente local si el dispositivo no tiene internet o el backend aún no está desplegado
        return handleOfflineFallback(raw, t, c)
    }

    private suspend fun handleOfflineFallback(raw: String, t: String, c: Context): Result {
        // Pendientes locales de hora
        val hasNewIntent = Regex("recuerd|avisa|alarma|recordatorio|cita|anad|apunta|agrega|^pon|guarda|crea|que tengo|agenda|pastilla|medic|lista").containsMatchIn(t)
        if (!hasNewIntent) {
            pendingMed?.let { pm ->
                parseTime(t)?.let { tm ->
                    pendingMed = null
                    val med = Med(System.currentTimeMillis(), pm.name, pm.dose, listOf(tm), pm.days, null)
                    Store.addMed(c, med)
                    return Result("Hecho (modo sin conexión). He guardado «${pm.name}» (${formatDaysSummary(pm.days)}) a las ${tm.format(HHMM)} en Salud.")
                }
            }
            pendingReminder?.let { pr ->
                parseTime(t)?.let { tm ->
                    pendingReminder = null
                    val rem = Reminder(System.currentTimeMillis(), pr.title, pr.date, tm, pr.repeat)
                    Store.addRem(c, rem)
                    return Result("Hecho (modo sin conexión). Guardado «${pr.title.ifBlank { tm.format(HHMM) }}» para el ${pr.date} a las ${tm.format(HHMM)}.")
                }
            }
        } else {
            pendingReminder = null
            pendingMed = null
        }

        if (Regex("\\blista\\b").containsMatchIn(t)) {
            val items = extractListItems(raw)
            if (items.isNotEmpty()) {
                items.forEach { Store.addTodo(it) }
                return Result("Añadido a tu lista: ${items.joinToString(", ")}.")
            }
            val pend = Store.todos.filter { !it.done }
            return Result(if (pend.isEmpty()) "Tu lista está vacía." else "En tu lista tienes:\n" + pend.joinToString("\n") { "• ${it.text}" })
        }

        val medKeyword = Regex("\\b(pastillas?|medicamentos?|medicinas?|medicacion|pildoras?|capsulas?|jarabes?|gotas|comprimidos?)\\b").containsMatchIn(t)
        val actionVerbs = Regex("\\b(recuerd\\w*|avis\\w*|alarma\\w*|recordatorio\\w*|anad\\w*|apunt\\w*|agreg\\w*|pon\\w*|guard\\w*|cre\\w*|program\\w*|met\\w*|cita)\\b")
        if (medKeyword && (actionVerbs.containsMatchIn(t) || "llamada" in t || "de lunes" in t)) {
            val (name, dose, daysSet) = extractMedInfo(raw)
            val tm = parseTime(t)
            if (tm == null) {
                pendingMed = PendingMed(name, dose, daysSet)
                return Result("¿A qué hora tienes que tomar $name?")
            }
            Store.addMed(c, Med(System.currentTimeMillis(), name, dose, listOf(tm), daysSet, null))
            return Result("He añadido «$name» (${formatDaysSummary(daysSet)}) a las ${tm.format(HHMM)} en Salud.")
        }

        if (actionVerbs.containsMatchIn(t)) {
            val tm = parseTime(t)
            val date = parseDate(t, tm)
            val rep = parseRepeat(t)
            val title = extractReminderTitle(raw)
            if (tm == null) {
                pendingReminder = PendingReminder(title, date, rep)
                return Result("¿A qué hora pongo ${if (title.isBlank()) "esa alarma" else "«$title»"}?")
            }
            Store.addRem(c, Reminder(System.currentTimeMillis(), title, date, tm, rep))
            return Result("Hecho. Guardado ${if (title.isBlank()) "alarma" else "«$title»"} el $date a las ${tm.format(HHMM)}.")
        }

        if (Regex("(envia|manda|comparte).*(ubicacion|donde estoy)").containsMatchIn(t)) {
            val loc = DeviceActions.fetchExactLocation(c, recordHistory = true)
            val pref = Store.preferredContact
            return if (loc != null && pref != null) {
                val lbl = LocationHistory.resolveLabel(c, loc.latitude, loc.longitude)
                Result(
                    "¿Confirmas enviar tu ubicación actual ($lbl) a ${pref.name}?",
                    pendingShare = PendingLocationShare(pref.name, pref.phone, loc.latitude, loc.longitude, lbl)
                )
            } else {
                Result("Comprueba que tengas permiso de ubicación y un contacto seleccionado.")
            }
        }

        return Result(
            "No pude conectar con Gemini en este momento, pero sin conexión sigo pudiendo poner alarmas, apuntar en tu lista, guardar pastillas y llamar a emergencias."
        )
    }
}
