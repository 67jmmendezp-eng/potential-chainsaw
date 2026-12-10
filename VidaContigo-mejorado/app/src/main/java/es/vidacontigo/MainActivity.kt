package es.vidacontigo

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingOnDone: (() -> Unit)? = null

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge()
        Store.init(this)
        Alarms.channel(this)
        Alarms.scheduleAll(this)
        if (Store.wakeWordEnabled && DeviceActions.hasMic(this)) {
            VoiceWakeService.start(this)
        }
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("es", "ES")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        val cb = pendingOnDone
                        pendingOnDone = null
                        if (cb != null) mainHandler.post { cb() }
                    }
                    @Deprecated("Deprecated in API 21")
                    override fun onError(utteranceId: String?) {
                        val cb = pendingOnDone
                        pendingOnDone = null
                        if (cb != null) mainHandler.post { cb() }
                    }
                })
            }
        }
        setContent {
            App(
                speak = { t, force, onDone ->
                    if (force || Store.voice) {
                        pendingOnDone = onDone
                        val uid = "vc_${System.currentTimeMillis()}"
                        val res = tts?.speak(t, TextToSpeech.QUEUE_FLUSH, null, uid)
                        if (res != TextToSpeech.SUCCESS) {
                            pendingOnDone = null
                            if (onDone != null) mainHandler.post { onDone() }
                        }
                    } else {
                        onDone?.invoke()
                    }
                },
                stopSpeak = {
                    pendingOnDone = null
                    tts?.stop()
                }
            )
        }
    }

    override fun onDestroy() {
        pendingOnDone = null
        tts?.shutdown()
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(
    speak: (text: String, force: Boolean, onDone: (() -> Unit)?) -> Unit,
    stopSpeak: () -> Unit
) {
    val d = LocalDensity.current
    val colors = if (Store.contrast) {
        lightColorScheme(
            primary = Color.Black,
            onPrimary = Color.White,
            background = Color.White,
            surface = Color.White,
            onSurface = Color.Black,
            secondaryContainer = Color(0xFFFFEB3B),
            onSecondaryContainer = Color.Black
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF0E6B4E),
            onPrimary = Color.White,
            secondaryContainer = Color(0xFFD7EFE3),
            onSecondaryContainer = Color(0xFF14342B),
            background = Color(0xFFF3F8F5),
            surface = Color.White,
            onSurface = Color(0xFF14342B)
        )
    }

    CompositionLocalProvider(LocalDensity provides Density(d.density, Store.scale)) {
        MaterialTheme(colorScheme = colors) {
            var onboardingDone by remember { mutableStateOf(Store.onboardingDone) }
            var showSos by remember { mutableStateOf(false) }
            var showSettings by remember { mutableStateOf(false) }

            val pagerState = rememberPagerState(initialPage = 0, pageCount = { 6 })
            val scope = rememberCoroutineScope()

            fun goToTab(index: Int) {
                scope.launch {
                    pagerState.animateScrollToPage(
                        page = index.coerceIn(0, 5),
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                    )
                }
            }

            LaunchedEffect(Store.requestTab, onboardingDone) {
                if (onboardingDone && Store.requestTab >= 0) { goToTab(Store.requestTab); Store.requestTab = -1 }
            }

            AnimatedContent(
                targetState = onboardingDone,
                transitionSpec = {
                    (fadeIn(tween(260)) + slideInHorizontally(tween(260)) { it / 8 })
                        .togetherWith(fadeOut(tween(200)))
                },
                label = "rootTransition"
            ) { ready ->
                if (!ready) {
                    OnboardingScreen(onDone = { onboardingDone = true })
                } else {
                    Box(Modifier.fillMaxSize().background(Pal.bg())) {
                        Column(Modifier.fillMaxSize().imePadding()) {
                            Header(
                                onSettings = { showSettings = true },
                                onSos = { showSos = true }
                            )
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 0,
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) { page ->
                                when (page) {
                                    0 -> Home(go = ::goToTab, onOpenSettings = { showSettings = true })
                                    1 -> Chat(speak = speak, stopSpeak = stopSpeak, onOpenMaps = { goToTab(5) })
                                    2 -> Health()
                                    3 -> Agenda()
                                    4 -> TodoListScreen()
                                    else -> MapsScreen()
                                }
                            }
                            NavBar(pagerState.currentPage, onTab = ::goToTab)
                        }

                        AnimatedVisibility(
                            visible = showSettings,
                            enter = slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)),
                            exit = slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180))
                        ) {
                            SettingsScreen(onClose = { showSettings = false })
                        }

                        AnimatedVisibility(
                            visible = showSos,
                            enter = slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 3 } + fadeIn(tween(200)),
                            exit = slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 3 } + fadeOut(tween(160))
                        ) {
                            SosScreen(onClose = { showSos = false })
                        }
                    }
                }
            }
        }
    }
}
