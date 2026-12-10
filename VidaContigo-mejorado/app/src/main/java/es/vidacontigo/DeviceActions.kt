package es.vidacontigo

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.provider.ContactsContract
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

@Immutable
data class ContactMatch(
    val name: String,
    val phone: String,
    val relationOrSource: String
)

object DeviceActions {
    fun hasLocation(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasPhone(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    fun hasContacts(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasSms(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED

    fun hasMic(c: Context): Boolean =
        ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasNotifications(c: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun hasExactAlarm(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = c.getSystemService(AlarmManager::class.java) ?: return true
        return am.canScheduleExactAlarms()
    }

    fun hasReadySim(c: Context): Boolean {
        val tm = c.getSystemService(TelephonyManager::class.java) ?: return false
        return runCatching { tm.simState == TelephonyManager.SIM_STATE_READY }.getOrDefault(false)
    }

    fun sanitizePhone(raw: String): String = raw.trim().filter { it.isDigit() || it == '+' }

    /** Abre la app de llamadas (o llama directamente si está permitido y no es un código corto de emergencia). */
    fun dialNumber(c: Context, rawNumber: String, directIfPermitted: Boolean = false) {
        val number = sanitizePhone(rawNumber)
        if (number.isBlank()) return
        val isShortEmergency = number in setOf("911", "091", "061", "112", "092", "080", "024")
        val useCall = directIfPermitted && !isShortEmergency && hasPhone(c)
        val action = if (useCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { c.startActivity(intent) }.onFailure {
            if (action == Intent.ACTION_CALL) {
                runCatching {
                    c.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
    }

    /** Abre indicaciones / ruta en Google Maps hacia unas coordenadas o nombre. */
    fun openMapsDirections(c: Context, lat: Double, lng: Double, label: String = "") {
        val navUri = Uri.parse("google.navigation:q=$lat,$lng")
        val navIntent = Intent(Intent.ACTION_VIEW, navUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { c.startActivity(navIntent) }.isSuccess) return
        val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lng&query=${Uri.encode(label)}")
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openInGoogleMaps(c: Context, lat: Double, lng: Double, label: String = "") {
        val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
        val geoIntent = Intent(Intent.ACTION_VIEW, geoUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { c.startActivity(geoIntent) }.isSuccess) return
        val webUri = Uri.parse("https://maps.google.com/?q=$lat,$lng")
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchExactLocation(c: Context, recordHistory: Boolean = true): Location? {
        if (!hasLocation(c)) return null
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val enabled = runCatching { lm.getProviders(true) }.getOrNull().orEmpty()
        val allKnown = (enabled + LocationManager.PASSIVE_PROVIDER).distinct()
        val lastBest = allKnown.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .maxByOrNull { it.time }

        val loc = if (lastBest != null && System.currentTimeMillis() - lastBest.time < 30_000L && lastBest.accuracy <= 60f) {
            lastBest
        } else {
            val provider = when {
                Build.VERSION.SDK_INT >= 31 && LocationManager.FUSED_PROVIDER in enabled -> LocationManager.FUSED_PROVIDER
                LocationManager.GPS_PROVIDER in enabled -> LocationManager.GPS_PROVIDER
                LocationManager.NETWORK_PROVIDER in enabled -> LocationManager.NETWORK_PROVIDER
                else -> enabled.firstOrNull()
            }
            val fresh = if (provider != null) {
                withTimeoutOrNull(4500L) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        if (Build.VERSION.SDK_INT >= 30) {
                            val sig = CancellationSignal()
                            cont.invokeOnCancellation { sig.cancel() }
                            runCatching {
                                lm.getCurrentLocation(provider, sig, c.mainExecutor) { l ->
                                    if (cont.isActive) cont.resume(l)
                                }
                            }.onFailure { if (cont.isActive) cont.resume(null) }
                        } else {
                            val listener = object : LocationListener {
                                override fun onLocationChanged(location: Location) {
                                    runCatching { lm.removeUpdates(this) }
                                    if (cont.isActive) cont.resume(location)
                                }
                                @Deprecated("Deprecated in API 29")
                                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                                override fun onProviderEnabled(provider: String) {}
                                override fun onProviderDisabled(provider: String) {}
                            }
                            cont.invokeOnCancellation { runCatching { lm.removeUpdates(listener) } }
                            runCatching {
                                @Suppress("DEPRECATION")
                                lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                            }.onFailure { if (cont.isActive) cont.resume(null) }
                        }
                    }
                }
            } else null
            fresh ?: lastBest
        }

        if (loc != null && recordHistory) {
            LocationHistory.recordIfAuthorized(c, loc.latitude, loc.longitude)
        }
        return loc
    }

    /** Envía la ubicación exacta a un destinatario concreto (usado tras confirmación o botón directo). */
    suspend fun sendLocationToRecipient(
        c: Context,
        recipientName: String,
        recipientPhone: String,
        lat: Double,
        lng: Double,
        placeLabel: String = ""
    ): Pair<Boolean, String> {
        val who = Store.fullName.ifBlank { "un familiar tuyo (VidaContigo)" }
        val coords = String.format(Locale.US, "%.6f,%.6f", lat, lng)
        val extraPlace = if (placeLabel.isNotBlank()) " ($placeLabel)" else ""
        val msg = "Hola, soy $who. Esta es mi ubicación actual$extraPlace: https://maps.google.com/?q=$coords"
        val clean = sanitizePhone(recipientPhone)
        val hasSim = hasReadySim(c)

        if (Store.autoSendLocation && clean.length >= 3 && hasSim && hasSms(c)) {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val sms = if (Build.VERSION.SDK_INT >= 31) c.getSystemService(SmsManager::class.java)
                    else { @Suppress("DEPRECATION") SmsManager.getDefault() }
                    val parts = sms?.divideMessage(msg) ?: return@runCatching false
                    sms.sendMultipartTextMessage(clean, null, parts, null, null)
                    true
                }.getOrDefault(false)
            }
            if (ok) return true to "Ubicación enviada por SMS a $recipientName ($clean)."
        }

        if (clean.length >= 3 && hasSim) {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$clean"))
                .putExtra("sms_body", msg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { c.startActivity(smsIntent) }.isSuccess) {
                return true to "Abriendo SMS con tu ubicación para $recipientName."
            }
        }

        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg)
        val chooser = Intent.createChooser(send, "Enviar ubicación a $recipientName").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (runCatching { c.startActivity(chooser) }.isSuccess) {
            val reason = if (!hasSim) "Sin tarjeta SIM para SMS automático. Elige cómo enviarla a $recipientName." else "Elige cómo enviar tu ubicación a $recipientName."
            true to reason
        } else {
            false to "No se pudo abrir ninguna aplicación para enviar la ubicación."
        }
    }

    /** Envía la ubicación exacta al contacto preferente / familiares desde Inicio o Ajustes. */
    suspend fun sendLocationToFamily(
        c: Context,
        forceChooser: Boolean = false
    ): Pair<Boolean, String> {
        if (!hasLocation(c)) return false to "Falta el permiso de ubicación. Actívalo en Ajustes."
        val loc = fetchExactLocation(c)
            ?: return false to "No encuentro tu ubicación ahora. Activa el GPS e inténtalo de nuevo."

        val targets = buildList {
            Store.preferredContact?.let { add(it) }
            Store.family.filter { it.id != Store.preferredContact?.id }.forEach { add(it) }
        }
        if (!forceChooser && targets.isNotEmpty()) {
            val first = targets.first()
            return sendLocationToRecipient(c, first.name, first.phone, loc.latitude, loc.longitude)
        }

        val who = Store.fullName.ifBlank { "un familiar tuyo (VidaContigo)" }
        val coords = String.format(Locale.US, "%.6f,%.6f", loc.latitude, loc.longitude)
        val msg = "Hola, soy $who. Necesito compartir mi ubicación exacta contigo: https://maps.google.com/?q=$coords"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, msg)
        val chooser = Intent.createChooser(send, "Enviar mi ubicación exacta").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (runCatching { c.startActivity(chooser) }.isSuccess) {
            true to "Elige cómo enviar tu ubicación exacta."
        } else {
            false to "No se pudo abrir ninguna aplicación para enviar la ubicación."
        }
    }

    /** Busca contactos en familiares guardados y en la agenda autorizada del teléfono. */
    suspend fun searchContacts(c: Context, query: String): List<ContactMatch> {
        val nq = Assistant.norm(query)
        val results = mutableListOf<ContactMatch>()
        val seenPhones = HashSet<String>()

        Store.family.forEach { fc ->
            val fn = Assistant.norm(fc.name)
            val match = nq.isBlank() || fn.contains(nq) || (fc.isPreferred && ("preferente" in nq || "favorito" in nq))
            if (match) {
                val clean = sanitizePhone(fc.phone)
                if (seenPhones.add(clean)) {
                    results.add(ContactMatch(fc.name, fc.phone, if (fc.isPreferred) "Contacto preferente" else "Familiar guardado"))
                }
            }
        }

        if (hasContacts(c)) {
            val phoneContacts = loadPhoneContacts(c)
            val queryTokens = nq.split(" ").filter { it.length >= 2 }
            phoneContacts.forEach { (name, phone) ->
                val cn = Assistant.norm(name)
                val matches = nq.isBlank() || cn.contains(nq) || (queryTokens.isNotEmpty() && queryTokens.all { it in cn })
                if (matches) {
                    val clean = sanitizePhone(phone)
                    if (seenPhones.add(clean)) {
                        results.add(ContactMatch(name, phone, "Agenda del teléfono"))
                    }
                }
            }
        }
        return results.take(10)
    }

    /** Carga los contactos del teléfono en segundo plano. */
    suspend fun loadPhoneContacts(c: Context): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (!hasContacts(c)) return@withContext emptyList()
        val list = mutableListOf<Pair<String, String>>()
        val seen = HashSet<String>()
        runCatching {
            val proj = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            c.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                proj,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { cur ->
                val nameIdx = cur.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numIdx = cur.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cur.moveToNext() && list.size < 400) {
                    val name = if (nameIdx >= 0) cur.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawNum = if (numIdx >= 0) cur.getString(numIdx)?.trim().orEmpty() else ""
                    val clean = sanitizePhone(rawNum)
                    if (name.isNotBlank() && clean.length >= 3 && seen.add("$name|$clean")) {
                        list.add(name to rawNum)
                    }
                }
            }
        }
        list
    }

    /** Consulta establecimientos cercanos en el backend (/places) con caché en MapState. */
    suspend fun searchNearbyPlaces(
        c: Context,
        query: String,
        lat: Double,
        lng: Double,
        radiusMeters: Int = 2500
    ): List<PlaceItem> = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.BACKEND_URL.trimEnd('/')
        val body = JSONObject()
            .put("query", query)
            .put("lat", lat)
            .put("lng", lng)
            .put("radius", radiusMeters)

        runCatching {
            val conn = URL("$baseUrl/places").openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 9000
                conn.readTimeout = 16000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode !in 200..299) return@withContext emptyList<PlaceItem>()
                val txt = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val arr = JSONObject(txt).optJSONArray("places") ?: return@withContext emptyList<PlaceItem>()
                val out = mutableListOf<PlaceItem>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    out.add(
                        PlaceItem(
                            id = o.optString("id", "$i"),
                            name = o.optString("name", query),
                            address = o.optString("address", ""),
                            lat = o.getDouble("lat"),
                            lng = o.getDouble("lng"),
                            distanceMeters = o.optInt("distanceMeters", 0),
                            rating = if (o.has("rating") && !o.isNull("rating")) o.getDouble("rating") else null,
                            openNow = if (o.has("openNow") && !o.isNull("openNow")) o.getBoolean("openNow") else null,
                            hours = o.optString("hours", ""),
                            category = o.optString("category", query)
                        )
                    )
                }
                out
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList()).ifEmpty { searchOsm(query, lat, lng) }
    }

    /** Búsqueda directa en OpenStreetMap si el servidor no responde. */
    private fun searchOsm(query: String, lat: Double, lng: Double): List<PlaceItem> = runCatching {
        val d = 0.05
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val conn = URL("https://nominatim.openstreetmap.org/search?format=json&limit=12&bounded=1&q=$q&viewbox=${lng - d},${lat + d},${lng + d},${lat - d}").openConnection() as HttpURLConnection
        conn.connectTimeout = 6000
        conn.readTimeout = 8000
        conn.setRequestProperty("User-Agent", "VidaContigo/3.0")
        conn.setRequestProperty("Accept-Language", "es")
        val arr = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val plat = o.getString("lat").toDouble()
            val plng = o.getString("lon").toDouble()
            val dist = FloatArray(1)
            android.location.Location.distanceBetween(lat, lng, plat, plng, dist)
            val full = o.optString("display_name")
            PlaceItem(id = o.optString("place_id"), name = o.optString("name").ifBlank { full.substringBefore(",") }, address = full, lat = plat, lng = plng, distanceMeters = dist[0].toInt(), rating = null, openNow = null, hours = "", category = query)
        }.sortedBy { it.distanceMeters }
    }.getOrDefault(emptyList())
}
