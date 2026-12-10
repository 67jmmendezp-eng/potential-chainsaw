package es.vidacontigo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Servicio en primer plano para activación por voz («Hola Aura» / «Ok Aura»).
 * Requiere notificación persistente por normativa de privacidad de Android; si el usuario
 * fuerza el cierre de la app o falta permiso de micrófono, se detiene de forma limpia.
 */
class VoiceWakeService : Service() {
    companion object {
        const val CH_ID = "voice_wake"
        const val NOTIF_ID = 4401
        const val ACTION_STOP = "es.vidacontigo.STOP_WAKE"

        fun start(c: Context) {
            if (!DeviceActions.hasMic(c)) return
            val prefs = c.getSharedPreferences("vc", Context.MODE_PRIVATE)
            if (c is android.app.Activity && !android.provider.Settings.canDrawOverlays(c) && !prefs.getBoolean("overlay_asked", false)) {
                prefs.edit().putBoolean("overlay_asked", true).apply()
                android.widget.Toast.makeText(c, "Activa «Mostrar sobre otras apps» para que pueda abrirme sola.", android.widget.Toast.LENGTH_LONG).show()
                runCatching { c.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${c.packageName}"))) }
            }
            val i = Intent(c, VoiceWakeService::class.java)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, VoiceWakeService::class.java))
        }

        /** Extrae (esWake, comando) si la frase contiene "oye <nombre>" o "ok <nombre>". */
        fun extractWakeCommand(raw: String, assistantName: String): Pair<Boolean, String> {
            val n = Assistant.norm(raw)
            val bot = Assistant.norm(assistantName).ifBlank { "aura" }
            val name = bot.replace(" ", "").map { Regex.escape(it.toString()) }.joinToString("\\s*")
            val re = Regex("(?:^|\\b)(?:oye|ok|okay|hola|hey)[,\\s]+$name\\b[,.:\\s]*(.*)$")
            val m = re.find(n) ?: return false to ""
            return true to m.groupValues[1].trim()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var awaitingCommand = false
    private var running = false
    private var handlingCommand = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        createChannel()
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("es", "ES")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        handler.post {
                            handlingCommand = false
                            if (running) scheduleListen(450L)
                        }
                    }
                    @Deprecated("Deprecated in API 21")
                    override fun onError(utteranceId: String?) {
                        handler.post {
                            handlingCommand = false
                            if (running) scheduleListen(600L)
                        }
                    }
                })
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Store.wakeWordEnabled = false
            Store.savePrefs()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!DeviceActions.hasMic(this) || !SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoiceWakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val bot = Store.assistantName
        val notification = NotificationCompat.Builder(this, CH_ID)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Escucha activa: «Hola $bot»")
            .setContentText("Di «Hola $bot» seguido de tu petición")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Desactivar", stopIntent)
            .build()

        startForeground(NOTIF_ID, notification)
        running = true
        setupRecognizer()
        scheduleListen(300L)
        return START_STICKY
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CH_ID, "Activación por voz", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Notificación necesaria mientras «Hola asistente» está activo"
                }
            )
        }
    }

    private fun setupRecognizer() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {
                    val part = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (!opened && !awaitingCommand && extractWakeCommand(part, Store.assistantName).first) openApp(1)
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onError(error: Int) {
                    if (!running || handlingCommand) return
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        stopSelf()
                        return
                    }
                    val delay = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 700L
                        else -> 2500L
                    }
                    scheduleListen(delay)
                }

                override fun onResults(results: Bundle?) {
                    if (!running) return
                    val alreadyOpened = opened
                    opened = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (spoken.isBlank()) {
                        scheduleListen(500L)
                        return
                    }
                    if (awaitingCommand) {
                        awaitingCommand = false
                        executeCommand(spoken)
                        return
                    }
                    val (matched, cmd) = extractWakeCommand(spoken, Store.assistantName)
                    if (!matched) {
                        scheduleListen(500L)
                        return
                    }
                    if (!alreadyOpened) openApp(1)
                    if (cmd.isBlank()) {
                        awaitingCommand = true
                        speakReply("Dime, te escucho.")
                    } else {
                        executeCommand(cmd)
                    }
                }
            })
        }
    }

    private var opened = false

    private fun openApp(tab: Int) {
        opened = true
        Store.requestTab = tab
        runCatching {
            startActivity(Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
    }

    private fun executeCommand(cmd: String) {
        handlingCommand = true
        scope.launch {
            val res = Assistant.handle(cmd, emptyList(), applicationContext)
            if (res.openMapsTab) openApp(5)
            if (res.callNumber != null) {
                DeviceActions.dialNumber(applicationContext, res.callNumber, directIfPermitted = true)
            }
            if (res.pendingShare != null) {
                // Para compartir ubicación pedimos confirmación abriendo la app
                startActivity(Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                speakReply("Abre la pantalla para confirmar el envío de tu ubicación a ${res.pendingShare.contactName}.")
            } else {
                speakReply(res.text)
            }
        }
    }

    private fun speakReply(text: String) {
        handlingCommand = true
        val res = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "wake_${System.currentTimeMillis()}")
        if (res != TextToSpeech.SUCCESS) {
            handlingCommand = false
            if (running) scheduleListen(800L)
        }
    }

    private fun scheduleListen(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (!running || handlingCommand) return@postDelayed
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            }
            runCatching { recognizer?.startListening(intent) }.onFailure { scheduleListen(2500L) }
        }, delayMs)
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        runCatching { tts?.shutdown() }
        scope.cancel()
        super.onDestroy()
    }
}
