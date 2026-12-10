package es.vidacontigo

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat

/** Pantalla de alarma: se abre sobre la pantalla de bloqueo para que las personas mayores la vean con claridad. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Store.init(this)

        val title = intent.getStringExtra("t") ?: "Aviso"
        val body = intent.getStringExtra("b") ?: ""
        val key = intent.getStringExtra("k")
        val n = intent.getIntExtra("n", 0)
        val isPre = intent.getBooleanExtra("pre", false)
        val ink = Color(0xFF14342B)

        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Color(0xFF0E6B4E), onPrimary = Color.White)) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFFF3F8F5))
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isPre) Color(0xFFFFE9C2) else Color(0xFFD7EFE3))
                            .padding(horizontal = 18.dp, vertical = 8.dp)
                    ) {
                        Text(
                            if (isPre) "AVISO PREVIO" else "ALARMA ACTIVA",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (isPre) Color(0xFF8A5200) else Color(0xFF0E6B4E)
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    if (key != null) PillArt(88.dp) else CalendarArt(88.dp)
                    Spacer(Modifier.height(20.dp))
                    Text(
                        title,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ink,
                        textAlign = TextAlign.Center
                    )
                    if (body.isNotBlank()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            body,
                            fontSize = 23.sp,
                            color = Color(0xFF3E5A51),
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(Modifier.height(44.dp))
                    if (key != null) {
                        Button(
                            onClick = {
                                Store.log[key] = "T"
                                Store.save()
                                stop(n)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp),
                            shape = RoundedCornerShape(36.dp)
                        ) {
                            Text("Ya la tomé", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    OutlinedButton(
                        onClick = { stop(n) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp),
                        shape = RoundedCornerShape(36.dp)
                    ) {
                        Text("Entendido · Parar", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    private fun stop(n: Int) {
        NotificationManagerCompat.from(this).cancel(n)
        finish()
    }
}
