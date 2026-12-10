# VIDA CONTIGO (Android nativo: Kotlin + Jetpack Compose)

## Abrir y ejecutar
1. Instala Android Studio (versión reciente) y abre esta carpeta (`File > Open`).
2. Deja que sincronice Gradle (descargará todo lo necesario).
3. Conecta un móvil (depuración USB) o crea un emulador y pulsa ▶ Run.

## Qué incluye
- Inicio, Asistente (texto y voz), Salud (medicación), Agenda (calendario mensual con repeticiones) y Ayuda/SOS.
- Medicación: varias horas al día, días de la semana, stock y aviso de renovación. Una toma solo pasa a «tomada» si la persona pulsa el botón (también desde la notificación).
- Avisos con `AlarmManager` (suenan con la app cerrada) y reprogramación al reiniciar el móvil.
- Llamada al 112 con el marcador del móvil (la persona pulsa llamar).
- Asistente: reglas locales sin internet (avisos, agenda, medicación, frases de riesgo) + IA opcional por servidor propio.

## Activar la IA
```
cd server
ANTHROPIC_API_KEY=tu_clave node server.js
```
Despliega el servidor en la UE con HTTPS, añade autenticación y un límite de uso, y pega su URL en la app: `Ayuda > Servidor del asistente`. La clave nunca va dentro de la app.

## Antes de Google Play
- Sube `targetSdk` al que Google exija y cambia el icono (`android:icon` usa uno provisional).
- Genera un paquete firmado: `Build > Generate Signed App Bundle`.
- Política de privacidad, formulario de seguridad de datos y declaraciones de salud/alarmas exactas en Play Console.
- Interfaz renovada: ilustraciones e iconos dibujados con Canvas (sin emojis), icono de app propio y botón para compartir ubicación.

## Permisos al arrancar
Tras aceptar el aviso inicial, la app pide uno tras otro: ubicación, actividad física, notificaciones y alarmas exactas (esta última abre los ajustes del sistema). Se preguntan una sola vez. Los avisos suenan como un despertador (`setAlarmClock`, canal con sonido de alarma, pantalla `AlarmActivity` sobre el bloqueo).
