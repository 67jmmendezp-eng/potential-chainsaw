package es.vidacontigo

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** days: 1=lunes..7=domingo; vacío = todos los días */
@Immutable
data class Med(
    val id: Long,
    val name: String,
    val dose: String,
    val times: List<LocalTime>,
    val days: Set<Int>,
    val stock: Int?
)

/** repeat: "" | d | w | m | y */
@Immutable
data class Reminder(
    val id: Long,
    val title: String,
    val date: LocalDate,
    val time: LocalTime?,
    val repeat: String
)

/** state: P pendiente, T tomada, S omitida */
@Immutable
data class Dose(
    val med: Med,
    val time: LocalTime,
    val key: String,
    val state: Char
)

@Immutable
data class FamilyContact(
    val id: Long,
    val name: String,
    val phone: String,
    val isPreferred: Boolean = false
)

@Immutable
data class TodoItem(
    val id: Long,
    val text: String,
    val done: Boolean = false
)

@Immutable
data class PlaceItem(
    val id: String,
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val distanceMeters: Int,
    val rating: Double? = null,
    val openNow: Boolean? = null,
    val hours: String = "",
    val category: String = "",
    val pinned: Boolean = false
)

object MapState {
    var centerLat by mutableStateOf<Double?>(null)
    var centerLng by mutableStateOf<Double?>(null)
    var lastQuery by mutableStateOf("")
    val places = mutableStateListOf<PlaceItem>()
    val pinned = mutableStateListOf<PlaceItem>()
    var selectedPlace by mutableStateOf<PlaceItem?>(null)
    var loading by mutableStateOf(false)
    var statusText by mutableStateOf<String?>(null)
}

object Store {
    val PRESET_ASSISTANT_NAMES = listOf("Aura", "VidaContigo", "Siri", "Nova", "Alex", "Luna")

    private lateinit var p: SharedPreferences
    val meds = mutableStateListOf<Med>()
    val rems = mutableStateListOf<Reminder>()
    val family = mutableStateListOf<FamilyContact>()
    val todos = mutableStateListOf<TodoItem>()
    val log = mutableStateMapOf<String, String>()

    var scale by mutableStateOf(1.1f)
    var voice by mutableStateOf(false)
    var contrast by mutableStateOf(false)
    var firstName by mutableStateOf("")
    var lastName by mutableStateOf("")
    var callName by mutableStateOf("")
    var assistantName by mutableStateOf("Aura")
    var requestTab by mutableStateOf(-1)
    var wakeWordEnabled by mutableStateOf(false)
    var locationHistoryEnabled by mutableStateOf(false)
    var autoSendLocation by mutableStateOf(true)
    var autoMic by mutableStateOf(false)

    val fullName: String
        get() = listOf(firstName.trim(), lastName.trim()).filter { it.isNotBlank() }.joinToString(" ")

    val userName: String
        get() = callName.trim().ifBlank { firstName.trim() }.ifBlank { fullName }

    val preferredContact: FamilyContact?
        get() = family.firstOrNull { it.isPreferred } ?: family.firstOrNull()

    var onboardingDone: Boolean
        get() = if (::p.isInitialized) p.getBoolean("ok_v3", false) else false
        set(v) { if (::p.isInitialized) p.edit().putBoolean("ok_v3", v).apply() }

    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    fun init(c: Context) {
        if (::p.isInitialized) return
        p = c.applicationContext.getSharedPreferences("vc", Context.MODE_PRIVATE)
        scale = p.getFloat("scale", 1.1f).coerceIn(0.9f, 1.65f)
        voice = p.getBoolean("voice", false)
        contrast = p.getBoolean("hc", false)
        autoSendLocation = p.getBoolean("auto_loc", true)
        wakeWordEnabled = p.getBoolean("wake_on", false)
        locationHistoryEnabled = p.getBoolean("loc_hist_on", false)
        assistantName = (p.getString("bot_name", "Aura") ?: "Aura").ifBlank { "Aura" }

        val legacyName = p.getString("name", "") ?: ""
        firstName = p.getString("fname", "") ?: ""
        lastName = p.getString("lname", "") ?: ""
        callName = p.getString("cname", "") ?: ""
        if (firstName.isBlank() && legacyName.isNotBlank()) {
            val parts = legacyName.trim().split(Regex("\\s+"), limit = 2)
            firstName = parts.getOrNull(0) ?: ""
            lastName = parts.getOrNull(1) ?: ""
        }
        if (!p.contains("ok_v3") && (p.getBoolean("ok_v2", false) || p.getBoolean("ok", false)) && firstName.isNotBlank()) {
            p.edit().putBoolean("ok_v3", true).apply()
        }

        runCatching {
            val a = JSONArray(p.getString("meds", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                meds.add(
                    Med(
                        o.getLong("id"),
                        o.getString("n"),
                        o.getString("d"),
                        strs(o.getJSONArray("t")).map { LocalTime.parse(it) },
                        strs(o.getJSONArray("w")).map { it.toInt() }.toSet(),
                        if (o.has("s")) o.getInt("s") else null
                    )
                )
            }
        }
        runCatching {
            val a = JSONArray(p.getString("rems", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                rems.add(
                    Reminder(
                        o.getLong("id"),
                        o.optString("t", ""),
                        LocalDate.parse(o.getString("d")),
                        o.optString("h", "").takeIf { it.isNotBlank() }?.let { LocalTime.parse(it) },
                        o.optString("r", "")
                    )
                )
            }
        }
        runCatching {
            val a = JSONArray(p.getString("fam", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                family.add(
                    FamilyContact(
                        o.getLong("id"),
                        o.getString("n"),
                        o.getString("p"),
                        o.optBoolean("pref", false)
                    )
                )
            }
        }
        runCatching {
            val a = JSONArray(p.getString("todos", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                todos.add(TodoItem(o.getLong("id"), o.getString("x"), o.optBoolean("d", false)))
            }
        }
        runCatching {
            val a = JSONArray(p.getString("pinned_places", "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                MapState.pinned.add(
                    PlaceItem(
                        id = o.getString("id"),
                        name = o.getString("n"),
                        address = o.optString("a", ""),
                        lat = o.getDouble("lat"),
                        lng = o.getDouble("lng"),
                        distanceMeters = o.optInt("dm", 0),
                        category = o.optString("cat", ""),
                        pinned = true
                    )
                )
            }
        }
        runCatching {
            val o = JSONObject(p.getString("log", "{}") ?: "{}")
            o.keys().forEach { k -> log[k] = o.getString(k) }
        }
        LocationHistory.init(c)
    }

    fun save() {
        val m = JSONArray()
        meds.forEach { md ->
            val o = JSONObject()
                .put("id", md.id)
                .put("n", md.name)
                .put("d", md.dose)
                .put("t", JSONArray(md.times.map { it.toString() }))
                .put("w", JSONArray(md.days.toList()))
            md.stock?.let { o.put("s", it) }
            m.put(o)
        }
        val r = JSONArray()
        rems.forEach {
            r.put(
                JSONObject()
                    .put("id", it.id)
                    .put("t", it.title)
                    .put("d", it.date.toString())
                    .put("h", it.time?.toString() ?: "")
                    .put("r", it.repeat)
            )
        }
        p.edit()
            .putString("meds", m.toString())
            .putString("rems", r.toString())
            .putString("log", JSONObject(log.toMap()).toString())
            .apply()
    }

    fun savePinnedPlaces() {
        val a = JSONArray()
        MapState.pinned.forEach { pl ->
            a.put(
                JSONObject()
                    .put("id", pl.id)
                    .put("n", pl.name)
                    .put("a", pl.address)
                    .put("lat", pl.lat)
                    .put("lng", pl.lng)
                    .put("dm", pl.distanceMeters)
                    .put("cat", pl.category)
            )
        }
        p.edit().putString("pinned_places", a.toString()).apply()
    }

    fun pinPlace(pl: PlaceItem) {
        if (MapState.pinned.none { it.id == pl.id || (it.name == pl.name && it.address == pl.address) }) {
            MapState.pinned.add(0, pl.copy(pinned = true))
            savePinnedPlaces()
        }
    }

    fun unpinPlace(pl: PlaceItem) {
        MapState.pinned.removeAll { it.id == pl.id }
        savePinnedPlaces()
    }

    fun saveTodos() {
        val a = JSONArray()
        todos.forEach { t -> a.put(JSONObject().put("id", t.id).put("x", t.text).put("d", t.done)) }
        p.edit().putString("todos", a.toString()).apply()
    }

    fun addTodo(text: String) {
        val clean = text.trim().replaceFirstChar { it.uppercase() }
        if (clean.isBlank()) return
        todos.add(0, TodoItem(System.nanoTime(), clean, false))
        saveTodos()
    }

    fun toggleTodo(id: Long) {
        val idx = todos.indexOfFirst { it.id == id }
        if (idx >= 0) {
            todos[idx] = todos[idx].copy(done = !todos[idx].done)
            saveTodos()
        }
    }

    fun toggleTodoByQuery(query: String, completed: Boolean? = null, newText: String? = null): TodoItem? {
        val nq = Assistant.norm(query)
        val idx = todos.indexOfFirst { nq in Assistant.norm(it.text) }
        if (idx < 0) return null
        val cur = todos[idx]
        val updated = cur.copy(
            text = newText?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() } ?: cur.text,
            done = completed ?: !cur.done
        )
        todos[idx] = updated
        saveTodos()
        return updated
    }

    fun delTodoByQuery(query: String): TodoItem? {
        val nq = Assistant.norm(query)
        val idx = todos.indexOfFirst { nq in Assistant.norm(it.text) }
        if (idx < 0) return null
        val removed = todos.removeAt(idx)
        saveTodos()
        return removed
    }

    fun delTodo(item: TodoItem) {
        todos.remove(item)
        saveTodos()
    }

    fun clearDoneTodos() {
        todos.removeAll { it.done }
        saveTodos()
    }

    fun saveFamily() {
        val f = JSONArray()
        family.forEach { fc ->
            f.put(
                JSONObject()
                    .put("id", fc.id)
                    .put("n", fc.name)
                    .put("p", fc.phone)
                    .put("pref", fc.isPreferred)
            )
        }
        p.edit().putString("fam", f.toString()).apply()
    }

    fun savePrefs() {
        p.edit()
            .putFloat("scale", scale)
            .putBoolean("voice", voice)
            .putBoolean("hc", contrast)
            .putBoolean("auto_loc", autoSendLocation)
            .putBoolean("wake_on", wakeWordEnabled)
            .putBoolean("loc_hist_on", locationHistoryEnabled)
            .putString("bot_name", assistantName.trim().ifBlank { "Aura" })
            .putString("fname", firstName.trim())
            .putString("lname", lastName.trim())
            .putString("cname", callName.trim())
            .putString("name", fullName)
            .apply()
    }

    fun setPreferredContact(name: String, phone: String) {
        val cleanPhone = phone.trim()
        val cleanName = name.trim().ifBlank { "Contacto preferente" }
        if (cleanPhone.isBlank()) return
        for (i in family.indices) {
            family[i] = family[i].copy(isPreferred = false)
        }
        val idx = family.indexOfFirst { it.phone.replace(" ", "") == cleanPhone.replace(" ", "") }
        if (idx >= 0) {
            family[idx] = family[idx].copy(name = cleanName, phone = cleanPhone, isPreferred = true)
        } else {
            family.add(0, FamilyContact(System.currentTimeMillis(), cleanName, cleanPhone, isPreferred = true))
        }
        saveFamily()
    }

    fun markPreferred(id: Long) {
        for (i in family.indices) {
            family[i] = family[i].copy(isPreferred = family[i].id == id)
        }
        saveFamily()
    }

    fun removeFamilyContact(contact: FamilyContact) {
        family.remove(contact)
        if (family.isNotEmpty() && family.none { it.isPreferred }) {
            family[0] = family[0].copy(isPreferred = true)
        }
        saveFamily()
    }

    fun key(d: LocalDate, m: Med, t: LocalTime) = "$d|${m.id}|$t"

    fun doses(d: LocalDate): List<Dose> =
        meds.filter { it.days.isEmpty() || d.dayOfWeek.value in it.days }
            .flatMap { m ->
                m.times.map { t ->
                    val k = key(d, m, t)
                    Dose(m, t, k, when (log[k]) { "T" -> 'T'; "S" -> 'S'; else -> 'P' })
                }
            }
            .sortedBy { it.time }

    fun occurs(r: Reminder, d: LocalDate): Boolean {
        if (d == r.date) return true
        if (d.isBefore(r.date)) return false
        return when (r.repeat) {
            "d" -> true
            "w" -> ChronoUnit.DAYS.between(r.date, d) % 7 == 0L
            "m" -> r.date.dayOfMonth == d.dayOfMonth
            "y" -> r.date.dayOfMonth == d.dayOfMonth && r.date.month == d.month
            else -> false
        }
    }

    fun isDone(r: Reminder, d: LocalDate) = log["R|${r.id}|$d"] == "T"

    fun take(c: Context, d: Dose, state: String) {
        log[d.key] = state
        if (state == "T") d.med.stock?.let { s ->
            val i = meds.indexOfFirst { it.id == d.med.id }
            if (i >= 0 && s > 0) meds[i] = meds[i].copy(stock = s - 1)
        }
        save()
        Alarms.scheduleAll(c)
    }

    fun addMed(c: Context, m: Med) {
        meds.add(m)
        save()
        Alarms.scheduleAll(c)
    }

    fun delMed(c: Context, m: Med) {
        Alarms.cancel(c, *Alarms.medIds(m).toTypedArray())
        meds.remove(m)
        save()
    }

    fun addRem(c: Context, r: Reminder) {
        rems.add(r)
        save()
        Alarms.scheduleAll(c)
    }

    fun updateRem(c: Context, id: Long, newTitle: String?, newDate: LocalDate?, newTime: LocalTime?): Reminder? {
        val idx = rems.indexOfFirst { it.id == id }
        if (idx < 0) return null
        val cur = rems[idx]
        Alarms.cancel(c, *Alarms.remIds(cur).toTypedArray())
        val updated = cur.copy(
            title = newTitle?.takeIf { it.isNotBlank() } ?: cur.title,
            date = newDate ?: cur.date,
            time = newTime ?: cur.time
        )
        rems[idx] = updated
        save()
        Alarms.scheduleAll(c)
        return updated
    }

    fun delRem(c: Context, r: Reminder) {
        Alarms.cancel(c, *Alarms.remIds(r).toTypedArray())
        rems.remove(r)
        save()
    }

    fun wipe(c: Context) {
        meds.forEach { Alarms.cancel(c, *Alarms.medIds(it).toTypedArray()) }
        rems.forEach { Alarms.cancel(c, *Alarms.remIds(it).toTypedArray()) }
        meds.clear()
        rems.clear()
        family.clear()
        todos.clear()
        MapState.pinned.clear()
        log.clear()
        LocationHistory.clear(c)
        firstName = ""
        lastName = ""
        callName = ""
        assistantName = "Aura"
        wakeWordEnabled = false
        locationHistoryEnabled = false
        scale = 1.1f
        voice = false
        contrast = false
        autoSendLocation = true
        save()
        saveTodos()
        saveFamily()
        savePinnedPlaces()
        savePrefs()
    }
}
