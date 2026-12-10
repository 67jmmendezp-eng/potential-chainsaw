@file:OptIn(ExperimentalMaterial3Api::class)
package es.vidacontigo

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/* ======================= ONBOARDING INICIAL ======================= */

private val PRESET_CALL_NAMES = listOf(
    "Abuelo", "Abuela", "Papá", "Mamá",
    "Carmen", "María", "Antonio", "José", "Manuel", "Pepe"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    // 0 = permisos, 1 = nombre y apellidos del usuario, 2 = elegir nombre de la IA (Aura, Nova, Alex, Luna, Vega o personalizado)
    var step by remember { mutableIntStateOf(0) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val hasLoc = remember(refreshTick) { DeviceActions.hasLocation(ctx) }
    val hasPhone = remember(refreshTick) { DeviceActions.hasPhone(ctx) }
    val hasContacts = remember(refreshTick) { DeviceActions.hasContacts(ctx) }
    val hasSms = remember(refreshTick) { DeviceActions.hasSms(ctx) }
    val hasMic = remember(refreshTick) { DeviceActions.hasMic(ctx) }
    val hasNotif = remember(refreshTick) { DeviceActions.hasNotifications(ctx) }
    val hasExact = remember(refreshTick) { DeviceActions.hasExactAlarm(ctx) }

    val runtimePerms = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    }

    val exactAlarmLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        Alarms.scheduleAll(ctx)
        refreshTick++
    }

    val multiPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshTick++
        if (Build.VERSION.SDK_INT >= 31 && !DeviceActions.hasExactAlarm(ctx)) {
            runCatching {
                exactAlarmLauncher.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
            }
        }
    }

    var autoLaunched by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!autoLaunched) {
            autoLaunched = true
            multiPermLauncher.launch(runtimePerms)
        }
    }

    var firstName by remember { mutableStateOf(Store.firstName) }
    var lastName by remember { mutableStateOf(Store.lastName) }
    var callName by remember { mutableStateOf(Store.callName) }
    var assistantName by remember { mutableStateOf(Store.assistantName.ifBlank { "Aura" }) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Pal.bg())
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        LogoMark(68.dp)
        Spacer(Modifier.height(10.dp))
        Text("Bienvenido a VidaContigo", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))

        when (step) {
            0 -> {
                Text("Paso 1 de 3 · Permisos necesarios", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Pal.green)
                Spacer(Modifier.height(12.dp))
                Card2 {
                    Text("Para ayudarte mejor, necesitamos acceso a:", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Pal.ink)
                    Spacer(Modifier.height(10.dp))
                    PermissionRow("Ubicación", "Para Mapas y enviar dónde estás si lo pides", hasLoc)
                    PermissionRow("Alarmas y avisos", "Para que suenen tus medicinas y citas", hasNotif && hasExact)
                    PermissionRow("Teléfonos y mensajes", "Para llamar a emergencias y avisar por SMS", hasPhone && hasSms)
                    PermissionRow("Contactos", "Para buscar y llamar a cualquier familiar", hasContacts)
                    PermissionRow("Micrófono", "Para hablar con tu asistente y activarlo por voz", hasMic)

                    Spacer(Modifier.height(14.dp))
                    Big("Conceder permisos ahora") {
                        multiPermLauncher.launch(runtimePerms)
                    }
                    if (Build.VERSION.SDK_INT >= 31 && !hasExact) {
                        Big("Permitir alarmas exactas", primary = false) {
                            runCatching {
                                exactAlarmLauncher.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Big("Continuar") { step = 1 }
            }

            1 -> {
                Text("Paso 2 de 3 · Tu nombre y apellidos", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Pal.green)
                Spacer(Modifier.height(12.dp))
                Card2 {
                    Text("¿Cómo te llamas?", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                    Spacer(Modifier.height(4.dp))
                    Sub("Usaremos tu nombre para saludarte y ponerlo cuando envíes tu ubicación a un familiar.")
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = firstName,
                        onValueChange = { firstName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Nombre") },
                        shape = FieldShape,
                        colors = fieldColors()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = lastName,
                        onValueChange = { lastName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Apellidos") },
                        shape = FieldShape,
                        colors = fieldColors()
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("¿Cómo prefieres que te llamemos?", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Pal.ink)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val options = (listOf(firstName.trim()) + PRESET_CALL_NAMES).filter { it.isNotBlank() }.distinct()
                        options.forEach { preset ->
                            FilterChip(
                                selected = callName.trim().equals(preset, ignoreCase = true),
                                onClick = { callName = preset },
                                label = { Text(preset, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Big("Siguiente") {
                        if (firstName.isBlank()) {
                            Toast.makeText(ctx, "Escribe al menos tu nombre para continuar.", Toast.LENGTH_SHORT).show()
                        } else {
                            if (callName.isBlank()) callName = firstName.trim()
                            step = 2
                        }
                    }
                    Big("Volver a permisos", primary = false) { step = 0 }
                }
            }

            else -> {
                Text("Paso 3 de 3 · Nombre de tu asistente", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Pal.green)
                Spacer(Modifier.height(12.dp))
                Card2 {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RobotArt(72.dp, 64.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Elige cómo se llama tu IA", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                            Sub("Podrás llamarla diciendo «Hola ${assistantName.ifBlank { "Aura" }}».")
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Store.PRESET_ASSISTANT_NAMES.forEach { bot ->
                            FilterChip(
                                selected = assistantName.trim().equals(bot, ignoreCase = true),
                                onClick = { assistantName = bot },
                                label = { Text(bot, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = assistantName,
                        onValueChange = { assistantName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("O escribe un nombre personalizado") },
                        shape = FieldShape,
                        colors = fieldColors()
                    )
                    Spacer(Modifier.height(10.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Pal.soft)
                            .padding(12.dp)
                    ) {
                        val previewBot = assistantName.trim().ifBlank { "Aura" }
                        Text(
                            "«¡Hola! Soy $previewBot, ¿en qué puedo ayudarte?»",
                            color = Pal.ink,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Sub("Tus datos personales se guardan en este teléfono. Esta app no sustituye a un médico ni a emergencias.")
                    Spacer(Modifier.height(10.dp))
                    Big("Guardar y empezar") {
                        Store.firstName = firstName.trim()
                        Store.lastName = lastName.trim()
                        Store.callName = callName.trim().ifBlank { firstName.trim() }
                        Store.assistantName = assistantName.trim().ifBlank { "Aura" }
                        Store.savePrefs()
                        Store.onboardingDone = true
                        if (DeviceActions.hasMic(ctx)) {
                            Store.wakeWordEnabled = true
                            Store.savePrefs()
                            VoiceWakeService.start(ctx)
                        }
                        Alarms.scheduleAll(ctx)
                        onDone()
                    }
                    Big("Volver atrás", primary = false) { step = 1 }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
            Text(desc, fontSize = 14.sp, color = Pal.sub)
        }
        Spacer(Modifier.width(8.dp))
        StatusChip(
            text = if (granted) "Listo" else "Pendiente",
            bg = if (granted) Color(0xFFD5F0E1) else Color(0xFFFFE9C2),
            fg = if (granted) Pal.green else Color(0xFF8A5200),
            icon = if (granted) { { IcCheck(Pal.green, 15.dp) } } else null
        )
    }
}

/* ======================= PANTALLA SOS (SOLO POLICÍA 911 Y AMBULANCIA 112) ======================= */

@Composable
fun SosScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onClose() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Pal.bg())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillButton("Volver", SolidColor(Color.White), Pal.ink, icon = { IcBack(Pal.ink, 20.dp) }, border = Pal.cardBorder) {
                onClose()
            }
            Spacer(Modifier.width(12.dp))
            Text("Emergencia SOS", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
        }

        Spacer(Modifier.height(18.dp))
        Text(
            "Elige a quién quieres llamar. Te llevaremos directamente a llamadas con el número marcado.",
            fontSize = 18.sp,
            color = Pal.sub
        )
        Spacer(Modifier.height(20.dp))

        // Policía · 911
        Glass(
            brush = if (Pal.hc) SolidColor(Color.Black) else Brush.linearGradient(listOf(Color(0xFF1E40AF), Color(0xFF1D4ED8))),
            modifier = Modifier.fillMaxWidth(),
            radius = 28.dp,
            onClick = { DeviceActions.dialNumber(ctx, "911") }
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                PoliceArt(68.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Policía", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Número: 911", color = Color.White.copy(alpha = 0.92f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Toca para abrir llamadas", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                }
                IcPhone(Color.White, 30.dp)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Ambulancia · 112
        Glass(
            brush = if (Pal.hc) SolidColor(Color(0xFF9A0000)) else Brush.linearGradient(listOf(Color(0xFFD92D20), Color(0xFFB42318))),
            modifier = Modifier.fillMaxWidth(),
            radius = 28.dp,
            onClick = { DeviceActions.dialNumber(ctx, "112") }
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AmbulanceArt(68.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Ambulancia", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Número: 112", color = Color.White.copy(alpha = 0.92f), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Toca para abrir llamadas", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                }
                IcPhone(Color.White, 30.dp)
            }
        }
    }
}

/* ======================= PANTALLA AJUSTES (SIN SERVIDOR EXTERNO) ======================= */

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler { onClose() }

    var firstName by remember { mutableStateOf(Store.firstName) }
    var lastName by remember { mutableStateOf(Store.lastName) }
    var callName by remember { mutableStateOf(Store.callName) }
    var assistantName by remember { mutableStateOf(Store.assistantName) }

    var showPicker by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var locStatus by remember { mutableStateOf<String?>(null) }
    var sendingLoc by remember { mutableStateOf(false) }
    var permTick by remember { mutableIntStateOf(0) }

    val contactsPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permTick++
        if (granted) showPicker = true
        else Toast.makeText(ctx, "Necesitamos permiso de contactos para mostrar tu agenda.", Toast.LENGTH_LONG).show()
    }

    val wakeMicLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permTick++
        if (granted) {
            Store.wakeWordEnabled = true
            Store.savePrefs()
            VoiceWakeService.start(ctx)
        } else {
            Toast.makeText(ctx, "Necesitas conceder permiso de micrófono para usar «Hola ${Store.assistantName}».", Toast.LENGTH_LONG).show()
        }
    }

    val allPermsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permTick++
    }

    if (showPicker) {
        ContactPickerDialog(
            onPick = { name, phone ->
                Store.setPreferredContact(name, phone)
                showPicker = false
                Toast.makeText(ctx, "$name guardado como contacto preferente.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showPicker = false }
        )
    }

    if (showManual) {
        var cName by remember { mutableStateOf("") }
        var cPhone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManual = false },
            title = { Text("Añadir familiar o preferente", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column {
                    OutlinedTextField(cName, { cName = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Nombre (ej. Hija María)") }, shape = FieldShape, colors = fieldColors())
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(cPhone, { cPhone = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Teléfono") }, shape = FieldShape, colors = fieldColors())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (cPhone.isNotBlank()) {
                        Store.setPreferredContact(cName, cPhone)
                        showManual = false
                    }
                }) { Text("Guardar como preferente", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showManual = false }) { Text("Cancelar") } }
        )
    }

    if (showHistoryDialog) {
        val frequent = remember(LocationHistory.entries.size) { LocationHistory.frequentPlaces(ctx) }
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Historial de lugares", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    if (frequent.isNotEmpty()) {
                        Text("LUGARES HABITUALES:", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Pal.green)
                        frequent.forEach { (e, cnt) ->
                            Text("• ${e.label} ($cnt visitas)", fontSize = 14.sp, color = Pal.ink, modifier = Modifier.padding(vertical = 2.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    Text("ÚLTIMOS REGISTROS:", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Pal.green)
                    if (LocationHistory.entries.isEmpty()) {
                        Text("No hay ubicaciones guardadas todavía.", color = Pal.sub, modifier = Modifier.padding(top = 6.dp))
                    } else {
                        LocationHistory.entries.take(25).forEach { e ->
                            Column(Modifier.padding(vertical = 4.dp)) {
                                Text("${e.date} · ${e.time}", fontSize = 12.sp, color = Pal.sub)
                                Text(e.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Pal.ink)
                            }
                            HorizontalDivider(color = Color(0x18000000))
                        }
                    }
                }
            },
            confirmButton = { TextButton({ showHistoryDialog = false }) { Text("Cerrar") } }
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("¿Borrar todos los datos?", fontWeight = FontWeight.ExtraBold) },
            text = { Text("Se borrarán tus medicamentos, citas, lista, contactos, historial de lugares y tu nombre. Esta acción no se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    VoiceWakeService.stop(ctx)
                    Store.wipe(ctx)
                    firstName = ""
                    lastName = ""
                    callName = ""
                    assistantName = Store.assistantName
                    showWipeConfirm = false
                    Toast.makeText(ctx, "Datos borrados.", Toast.LENGTH_SHORT).show()
                }) { Text("Sí, borrar todo", color = Pal.red, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("No, cancelar") } }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Pal.bg())
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PillButton("Volver", SolidColor(Color.White), Pal.ink, icon = { IcBack(Pal.ink, 20.dp) }, border = Pal.cardBorder) {
                onClose()
            }
            Spacer(Modifier.width(12.dp))
            Text("Ajustes", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            // 1. Personalización del nombre de la IA y activación por voz ("Hola Aura")
            Card2 {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RobotArt(52.dp, 46.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Tu asistente y activación por voz", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                }
                Spacer(Modifier.height(6.dp))
                Sub("Cambia el nombre de tu asistente cuando quieras. Se actualizará en toda la app.")
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Store.PRESET_ASSISTANT_NAMES.forEach { bot ->
                        FilterChip(
                            selected = assistantName.trim().equals(bot, ignoreCase = true),
                            onClick = {
                                assistantName = bot
                                Store.assistantName = bot
                                Store.savePrefs()
                                if (Store.wakeWordEnabled) VoiceWakeService.start(ctx)
                            },
                            label = { Text(bot, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = assistantName,
                    onValueChange = {
                        assistantName = it
                        if (it.isNotBlank()) {
                            Store.assistantName = it.trim()
                            Store.savePrefs()
                            if (Store.wakeWordEnabled) VoiceWakeService.start(ctx)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Nombre del asistente (personalizado)") },
                    shape = FieldShape,
                    colors = fieldColors()
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Pal.soft)
                        .clickable {
                            val next = !Store.wakeWordEnabled
                            if (next) {
                                if (DeviceActions.hasMic(ctx)) {
                                    Store.wakeWordEnabled = true
                                    Store.savePrefs()
                                    VoiceWakeService.start(ctx)
                                } else {
                                    wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            } else {
                                Store.wakeWordEnabled = false
                                Store.savePrefs()
                                VoiceWakeService.stop(ctx)
                            }
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Activar con «Hola ${Store.assistantName}»", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
                        Text(
                            "Mantiene una notificación activa para escuchar «Hola ${Store.assistantName}» o «Ok ${Store.assistantName}». Si fuerzas el cierre de la app o el ahorro de batería la detiene, Android pausa la escucha.",
                            fontSize = 13.5.sp,
                            color = Pal.sub
                        )
                    }
                    Switch(
                        checked = Store.wakeWordEnabled,
                        onCheckedChange = { on ->
                            if (on) {
                                if (DeviceActions.hasMic(ctx)) {
                                    Store.wakeWordEnabled = true
                                    Store.savePrefs()
                                    VoiceWakeService.start(ctx)
                                } else {
                                    wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            } else {
                                Store.wakeWordEnabled = false
                                Store.savePrefs()
                                VoiceWakeService.stop(ctx)
                            }
                        }
                    )
                }
            }

            // 2. Contacto preferente y ubicación
            Card2 {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IcFamily(Pal.green, 28.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Contacto preferente y ubicación", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                }
                Spacer(Modifier.height(6.dp))
                Sub("La IA también puede buscar y usar cualquiera de tus contactos autorizados.")

                Spacer(Modifier.height(10.dp))
                val pref = Store.preferredContact
                if (pref != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Pal.soft)
                            .padding(12.dp)
                    ) {
                        Column {
                            Text("CONTACTO PREFERENTE", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Pal.green)
                            Text(pref.name, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                            Text(pref.phone, fontSize = 16.sp, color = Pal.sub)
                        }
                    }
                } else {
                    Text("Aún no has elegido un contacto preferente.", color = Pal.red, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                Spacer(Modifier.height(8.dp))
                Big("Elegir de mis contactos") {
                    if (DeviceActions.hasContacts(ctx)) showPicker = true
                    else contactsPermLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
                Big("Escribir número a mano", primary = false) { showManual = true }

                if (Store.family.size > 1) {
                    Spacer(Modifier.height(10.dp))
                    Text("Otros familiares guardados:", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Pal.ink)
                    Store.family.toList().forEach { fc ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(fc.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Pal.ink)
                                Text(fc.phone, fontSize = 14.sp, color = Pal.sub)
                            }
                            if (!fc.isPreferred) {
                                TextButton({ Store.markPreferred(fc.id) }) { Text("Hacer preferente", fontWeight = FontWeight.Bold, color = Pal.green) }
                            }
                            TextButton({ Store.removeFamilyContact(fc) }) { Text("Quitar", fontWeight = FontWeight.Bold, color = Pal.red) }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xFFF5F8F6))
                        .clickable {
                            Store.autoSendLocation = !Store.autoSendLocation
                            Store.savePrefs()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Enviar ubicación automática", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
                        Text("Manda SMS automático si hay SIM activa al pulsar el botón", fontSize = 14.sp, color = Pal.sub)
                    }
                    Switch(Store.autoSendLocation, { Store.autoSendLocation = it; Store.savePrefs() })
                }

                Spacer(Modifier.height(6.dp))
                Big(if (sendingLoc) "Enviando ubicación…" else "Enviar mi ubicación exacta ahora") {
                    if (!sendingLoc) {
                        sendingLoc = true
                        scope.launch {
                            val (_, msg) = DeviceActions.sendLocationToFamily(ctx)
                            locStatus = msg
                            sendingLoc = false
                        }
                    }
                }
                Big("Compartir por WhatsApp / otra app", primary = false) {
                    if (!sendingLoc) {
                        sendingLoc = true
                        scope.launch {
                            val (_, msg) = DeviceActions.sendLocationToFamily(ctx, forceChooser = true)
                            locStatus = msg
                            sendingLoc = false
                        }
                    }
                }
                locStatus?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = Pal.green, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }

            // 3. Historial inteligente de ubicaciones
            Card2 {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PinArt(42.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Historial de lugares", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                }
                Spacer(Modifier.height(6.dp))
                Sub("Guarda solo en este teléfono los sitios que visitas al usar Ubicación o Mapas, para responder preguntas como «¿Dónde estuve ayer?» sin gastar batería con seguimiento continuo.")
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Pal.soft)
                        .clickable {
                            Store.locationHistoryEnabled = !Store.locationHistoryEnabled
                            Store.savePrefs()
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Registrar historial de ubicaciones", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
                        Text("${LocationHistory.entries.size} lugares guardados", fontSize = 14.sp, color = Pal.sub)
                    }
                    Switch(Store.locationHistoryEnabled, { Store.locationHistoryEnabled = it; Store.savePrefs() })
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        Big("Ver historial", primary = false) { showHistoryDialog = true }
                    }
                    Box(Modifier.weight(1f)) {
                        Big("Borrar historial", primary = false) {
                            LocationHistory.clear(ctx)
                            Toast.makeText(ctx, "Historial de ubicaciones borrado.", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            // 4. Tamaño de letra
            Card2 {
                Text("Tamaño de la letra", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                Spacer(Modifier.height(4.dp))
                Sub("Elige el tamaño que te resulte más cómodo para leer sin esfuerzo.")
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Pal.soft)
                        .padding(12.dp)
                ) {
                    Text("Ejemplo: Así verás tus mensajes y recordatorios.", color = Pal.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1.0f to "Normal", 1.25f to "Grande", 1.50f to "Muy grande").forEach { (sc, label) ->
                        val active = kotlin.math.abs(Store.scale - sc) < 0.08f
                        Box(Modifier.weight(1f)) {
                            PillButton(
                                text = label,
                                brush = if (active) Pal.primary() else SolidColor(Color.White),
                                fg = if (active) Color.White else Pal.green,
                                border = if (active) null else Pal.cardBorder,
                                fontSize = capSp(14f, 1.15f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Store.scale = sc
                                Store.savePrefs()
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        PillButton("Más pequeña", SolidColor(Color.White), Pal.green, Modifier.fillMaxWidth(), border = Pal.cardBorder, fontSize = capSp(15f, 1.1f)) {
                            Store.scale = (Store.scale - 0.1f).coerceAtLeast(0.9f)
                            Store.savePrefs()
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        PillButton("Más grande", Pal.primary(), Color.White, Modifier.fillMaxWidth(), fontSize = capSp(15f, 1.1f)) {
                            Store.scale = (Store.scale + 0.1f).coerceAtMost(1.65f)
                            Store.savePrefs()
                        }
                    }
                }
            }

            // 5. Lectura en voz alta y contraste
            Card2 {
                Text("Ayudas para leer y escuchar", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { Store.voice = !Store.voice; Store.savePrefs() }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Leer respuestas en voz alta", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
                        Text("El asistente te hablará en voz alta", fontSize = 14.sp, color = Pal.sub)
                    }
                    Switch(Store.voice, { Store.voice = it; Store.savePrefs() })
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { Store.contrast = !Store.contrast; Store.savePrefs() }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Alto contraste", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
                        Text("Letras negras sobre fondo blanco muy claro", fontSize = 14.sp, color = Pal.sub)
                    }
                    Switch(Store.contrast, { Store.contrast = it; Store.savePrefs() })
                }
            }

            // 6. Nombre y apellidos del usuario
            Card2 {
                Text("Tu nombre y apellidos", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it; Store.firstName = it; Store.savePrefs() },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Nombre") },
                    shape = FieldShape,
                    colors = fieldColors()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it; Store.lastName = it; Store.savePrefs() },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Apellidos") },
                    shape = FieldShape,
                    colors = fieldColors()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = callName,
                    onValueChange = { callName = it; Store.callName = it; Store.savePrefs() },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("¿Cómo quieres que te llamemos?") },
                    shape = FieldShape,
                    colors = fieldColors()
                )
            }

            // 7. Permisos y borrado de datos
            Card2 {
                Text("Permisos del teléfono", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Pal.ink)
                Spacer(Modifier.height(6.dp))
                key(permTick) {
                    PermissionRow("Ubicación", "GPS para Mapas y ayuda", DeviceActions.hasLocation(ctx))
                    PermissionRow("Teléfono y SMS", "Llamar y enviar ubicación", DeviceActions.hasPhone(ctx) && DeviceActions.hasSms(ctx))
                    PermissionRow("Contactos", "Buscar cualquier contacto", DeviceActions.hasContacts(ctx))
                    PermissionRow("Micrófono", "Conversar y activar por voz", DeviceActions.hasMic(ctx))
                    PermissionRow("Alarmas", "Avisos a su hora", DeviceActions.hasNotifications(ctx) && DeviceActions.hasExactAlarm(ctx))
                }
                Big("Revisar permisos", primary = false) {
                    val perms = buildList {
                        add(Manifest.permission.ACCESS_FINE_LOCATION)
                        add(Manifest.permission.ACCESS_COARSE_LOCATION)
                        add(Manifest.permission.CALL_PHONE)
                        add(Manifest.permission.SEND_SMS)
                        add(Manifest.permission.READ_CONTACTS)
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                    }.toTypedArray()
                    allPermsLauncher.launch(perms)
                }
                if (Build.VERSION.SDK_INT >= 31 && !DeviceActions.hasExactAlarm(ctx)) {
                    Big("Activar alarmas exactas", primary = false) {
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Big("Borrar todos mis datos", primary = false) { showWipeConfirm = true }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/* ======================= SELECTOR DE CONTACTOS GRANDE PARA MAYORES ======================= */

@Composable
private fun ContactPickerDialog(
    onPick: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(Unit) {
        contacts = DeviceActions.loadPhoneContacts(ctx)
        loading = false
    }

    val filtered by remember(query, contacts) {
        derivedStateOf {
            val q = Assistant.norm(query)
            if (q.isBlank()) contacts
            else contacts.filter { (n, p) -> Assistant.norm(n).contains(q) || p.contains(q) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Elige un contacto", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.heightIn(max = 400.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Buscar por nombre…") },
                    shape = FieldShape,
                    colors = fieldColors()
                )
                Spacer(Modifier.height(8.dp))
                if (loading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (filtered.isEmpty()) {
                    Text("No se encontraron contactos.", color = Pal.sub, modifier = Modifier.padding(12.dp))
                } else {
                    LazyColumn {
                        items(filtered, key = { "${it.first}|${it.second}" }) { (name, phone) ->
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onPick(name, phone) }
                                    .padding(vertical = 10.dp, horizontal = 8.dp)
                            ) {
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Pal.ink)
                                Text(phone, fontSize = 14.sp, color = Pal.sub)
                            }
                            HorizontalDivider(color = Color(0x18000000))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar", fontWeight = FontWeight.Bold) } }
    )
}
