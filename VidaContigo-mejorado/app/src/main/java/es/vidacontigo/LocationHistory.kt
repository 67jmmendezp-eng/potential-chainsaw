package es.vidacontigo

import android.content.Context
import android.location.Geocoder
import android.location.Location
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class LocationEntry(
    val id: Long,
    val timestampMs: Long,
    val date: String,
    val time: String,
    val lat: Double,
    val lng: Double,
    val label: String
)

/** Historial local inteligente de ubicaciones: optimizado para batería y privacidad. */
object LocationHistory {
    private const val PREF_NAME = "vc_loc_hist"
    private const val KEY_ITEMS = "items"
    private const val MAX_ITEMS = 160
    private val HHMM = DateTimeFormatter.ofPattern("HH:mm")

    val entries = mutableStateListOf<LocationEntry>()
    private var loaded = false

    fun init(c: Context) {
        if (loaded) return
        loaded = true
        val p = c.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        runCatching {
            val a = JSONArray(p.getString(KEY_ITEMS, "[]") ?: "[]")
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                entries.add(
                    LocationEntry(
                        id = o.getLong("id"),
                        timestampMs = o.getLong("ts"),
                        date = o.getString("d"),
                        time = o.getString("t"),
                        lat = o.getDouble("lat"),
                        lng = o.getDouble("lng"),
                        label = o.optString("lbl", "")
                    )
                )
            }
        }
    }

    private fun save(c: Context) {
        val a = JSONArray()
        entries.forEach { e ->
            a.put(
                JSONObject()
                    .put("id", e.id)
                    .put("ts", e.timestampMs)
                    .put("d", e.date)
                    .put("t", e.time)
                    .put("lat", e.lat)
                    .put("lng", e.lng)
                    .put("lbl", e.label)
            )
        }
        c.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, a.toString())
            .apply()
    }

    /** Registra un punto solo si el historial está autorizado y ha habido desplazamiento (>120 m) o >20 min. */
    suspend fun recordIfAuthorized(c: Context, lat: Double, lng: Double, forceLabel: String? = null) {
        init(c)
        if (!Store.locationHistoryEnabled) return
        val now = System.currentTimeMillis()
        val last = entries.firstOrNull()
        if (last != null) {
            val dist = FloatArray(1)
            Location.distanceBetween(last.lat, last.lng, lat, lng, dist)
            if (dist[0] < 120f && (now - last.timestampMs) < 20 * 60_000L) {
                return
            }
        }
        val label = forceLabel?.takeIf { it.isNotBlank() } ?: resolveLabel(c, lat, lng)
        val zdt = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val entry = LocationEntry(
            id = now,
            timestampMs = now,
            date = zdt.toLocalDate().toString(),
            time = zdt.toLocalTime().format(HHMM),
            lat = lat,
            lng = lng,
            label = label
        )
        entries.add(0, entry)
        while (entries.size > MAX_ITEMS) entries.removeAt(entries.lastIndex)
        save(c)
    }

    @Suppress("DEPRECATION")
    suspend fun resolveLabel(c: Context, lat: Double, lng: Double): String = withContext(Dispatchers.IO) {
        runCatching {
            val geo = Geocoder(c, Locale("es", "ES"))
            val list = geo.getFromLocation(lat, lng, 1)
            val addr = list?.firstOrNull()
            if (addr != null) {
                listOfNotNull(addr.thoroughfare, addr.subThoroughfare, addr.locality ?: addr.subAdminArea)
                    .joinToString(" ")
                    .trim()
                    .ifBlank { addr.getAddressLine(0) ?: "" }
            } else ""
        }.getOrDefault("").ifBlank {
            String.format(Locale.US, "%.4f, %.4f", lat, lng)
        }
    }

    fun latest(c: Context): LocationEntry? {
        init(c)
        return entries.firstOrNull()
    }

    fun byDate(c: Context, date: LocalDate): List<LocationEntry> {
        init(c)
        val key = date.toString()
        return entries.filter { it.date == key }
    }

    /** Agrupa registros cercanos (~180 m) para detectar lugares habituales cuando hay datos suficientes. */
    fun frequentPlaces(c: Context): List<Pair<LocationEntry, Int>> {
        init(c)
        if (entries.isEmpty()) return emptyList()
        val clusters = mutableListOf<Pair<LocationEntry, Int>>()
        val dist = FloatArray(1)
        entries.forEach { e ->
            val idx = clusters.indexOfFirst { (rep, _) ->
                Location.distanceBetween(rep.lat, rep.lng, e.lat, e.lng, dist)
                dist[0] < 180f
            }
            if (idx >= 0) {
                val (rep, count) = clusters[idx]
                clusters[idx] = rep to (count + 1)
            } else {
                clusters.add(e to 1)
            }
        }
        return clusters.filter { it.second >= 2 }.sortedByDescending { it.second }.take(5)
    }

    fun clear(c: Context) {
        init(c)
        entries.clear()
        save(c)
    }
}
