package es.vidacontigo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AssistantTest {
    @Test
    fun `alarma sin nombre deja el titulo vacio y parsea las 9 de la noche`() {
        val raw = "pone munas alarma a las 9 de la noche"
        assertEquals(LocalTime.of(21, 0), Assistant.parseTime(raw))
        assertEquals("", Assistant.extractReminderTitle(raw))
    }

    @Test
    fun `alarma instituto extrae titulo limpio`() {
        val raw = "Ponme una alarma mañana a las ocho para ir al instituto"
        assertEquals("Ir al instituto", Assistant.extractReminderTitle(raw))
        assertEquals(LocalTime.of(8, 0), Assistant.parseTime(raw))
    }

    @Test
    fun `recordatorio estudiar matematicas extrae titulo limpio`() {
        val raw = "Recuérdame mañana a las diez que tengo que estudiar matemáticas"
        assertEquals("Estudiar matemáticas", Assistant.extractReminderTitle(raw))
        assertEquals(LocalTime.of(10, 0), Assistant.parseTime(raw))
    }

    @Test
    fun `alarma relativa dentro de media hora para sacar al perro`() {
        val raw = "Pon una alarma dentro de media hora para sacar al perro"
        val base = LocalDateTime.of(2026, 12, 10, 15, 0)
        val rel = Assistant.parseRelativeDateTime(raw, base)
        assertEquals(LocalDateTime.of(2026, 12, 10, 15, 30), rel)
        assertEquals("Sacar al perro", Assistant.extractReminderTitle(raw))
    }

    @Test
    fun `alarma relativa dentro de 2 horas`() {
        val base = LocalDateTime.of(2026, 12, 10, 10, 15)
        val rel = Assistant.parseRelativeDateTime("avísame dentro de 2 horas", base)
        assertEquals(LocalDateTime.of(2026, 12, 10, 12, 15), rel)
    }

    @Test
    fun `cita del medico de las 9 de la manana guarda nombre limpio`() {
        val raw = "apúntame una cita del médico de las 9 de la mañana"
        assertEquals(LocalTime.of(9, 0), Assistant.parseTime(raw))
        assertEquals("Cita médico", Assistant.extractReminderTitle(raw))
    }

    @Test
    fun `pastilla paracetamol de lunes a viernes`() {
        val raw = "pon una pastilla llamada paracetamol de lunes a viernes"
        val (name, dose, days) = Assistant.extractMedInfo(raw)
        assertEquals("Paracetamol", name)
        assertEquals("Según receta", dose)
        assertEquals(setOf(1, 2, 3, 4, 5), days)
        assertNull(Assistant.parseTime(raw))
    }

    @Test
    fun `pastilla con dosis y hora`() {
        val raw = "añade la pastilla ibuprofeno 600mg todos los días a las 9 de la mañana"
        val (name, dose, days) = Assistant.extractMedInfo(raw)
        assertEquals("Ibuprofeno", name)
        assertEquals("600mg", dose)
        assertEquals(emptySet<Int>(), days)
        assertEquals(LocalTime.of(9, 0), Assistant.parseTime(raw))
    }

    @Test
    fun `alarma diaria para tomarse paracetamol guarda solo Paracetamol y repeticion diaria`() {
        val raw = "ponme una alarma diaria a las 9 para tomarse un paracetamol"
        assertEquals(LocalTime.of(9, 0), Assistant.parseTime(raw))
        assertEquals("d", Assistant.parseRepeat(raw))
        assertEquals("Paracetamol", Assistant.extractReminderTitle(raw))
    }

    @Test
    fun `extrae varios elementos para la lista`() {
        val items = Assistant.extractListItems("añade leche, pan y huevos a mi lista")
        assertEquals(listOf("Leche", "Pan", "Huevos"), items)
    }

    @Test
    fun `separa elementos sin comas`() {
        assertEquals(listOf("Pan", "Agua"), Assistant.extractListItems("pon en la lista pan agua"))
        assertEquals(listOf("Papel higiénico", "Aceite de oliva"), Assistant.extractListItems("apunta papel higiénico aceite de oliva en mi lista"))
    }

    @Test
    fun `activacion por voz detecta nombre personalizado del asistente`() {
        val (hit1, cmd1) = VoiceWakeService.extractWakeCommand("Oye Aura, ponme una alarma mañana a las ocho", "Aura")
        assertTrue(hit1)
        assertEquals("ponme una alarma manana a las ocho", cmd1)

        val (hit2, cmd2) = VoiceWakeService.extractWakeCommand("Ok Nova qué tengo hoy", "Nova")
        assertTrue(hit2)
        assertEquals("que tengo hoy", cmd2)

        val (hit3, _) = VoiceWakeService.extractWakeCommand("Buenos días", "Aura")
        assertFalse(hit3)
    }

    @Test
    fun `frase motivadora cambia cada dia`() {
        val d1 = LocalDate.of(2026, 12, 4)
        val d2 = LocalDate.of(2026, 12, 5)
        assertNotEquals(dailyMotivationalQuote(d1), dailyMotivationalQuote(d2))
    }
}
