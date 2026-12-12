package com.example.callershieldapp

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerProtocolTest {

    @Test
    fun normalizeServerUrl_addsHttpAndTrimsTrailingSlash() {
        assertEquals("http://10.0.2.2:8000", ServerProtocol.normalizeServerUrl(" 10.0.2.2:8000/ "))
        assertEquals("https://osint.example.com", ServerProtocol.normalizeServerUrl("https://osint.example.com///"))
        assertEquals("", ServerProtocol.normalizeServerUrl("   "))
    }

    @Test
    fun normalizeBotUsername_andNormalizePhone() {
        assertEquals("sherlockproject_robot", ServerProtocol.normalizeBotUsername("https://t.me/sherlockproject_robot?start=1"))
        assertEquals("MetaAngelBot", ServerProtocol.normalizeBotUsername(" @MetaAngelBot "))
        assertEquals("+79991234567", ServerProtocol.normalizePhone("+7 (999) 123-45-67"))
        assertEquals("", ServerProtocol.normalizePhone("Неизвестный номер"))
    }

    @Test
    fun buildLookupRequestJson_containsNormalizedFields() {
        val json = JSONObject(
            ServerProtocol.buildLookupRequestJson("+7 (999) 123-45-67", "@sherlockproject_robot", 30)
        )
        assertEquals("+79991234567", json.getString("phone"))
        assertEquals("sherlockproject_robot", json.getString("bot_username"))
        assertEquals(30, json.getInt("timeout_sec"))
    }

    @Test
    fun parseLookupResponse_handlesSuccessAndErrors() {
        val okBody = """
            {"ok": true, "phone": "+79991234567", "bot": "sherlockproject_robot", "report": "Оператор: МТС", "elapsed_ms": 120}
        """.trimIndent()
        val okResult = ServerProtocol.parseLookupResponse(200, okBody)
        assertTrue(okResult is ServerProtocol.LookupResult.Success)
        okResult as ServerProtocol.LookupResult.Success
        assertEquals("+79991234567", okResult.phone)
        assertEquals("sherlockproject_robot", okResult.bot)
        assertEquals("Оператор: МТС", okResult.report)
        assertEquals(120, okResult.elapsedMs)

        val err503 = ServerProtocol.parseLookupResponse(
            503,
            """{"ok": false, "error": "Требуется --login"}"""
        )
        assertTrue(err503 is ServerProtocol.LookupResult.Failure)
        assertEquals("Требуется --login", (err503 as ServerProtocol.LookupResult.Failure).message)

        val err504 = ServerProtocol.parseLookupResponse(
            504,
            """{"ok": false, "error": "Таймаут ожидания ответа"}"""
        )
        assertEquals("Таймаут ожидания ответа", (err504 as ServerProtocol.LookupResult.Failure).message)

        val malformed = ServerProtocol.parseLookupResponse(502, "not-json")
        assertTrue(malformed is ServerProtocol.LookupResult.Failure)
    }

    @Test
    fun parseHealthResponse_handlesHealthyAndUnhealthy() {
        val healthy = ServerProtocol.parseHealthResponse(
            200,
            """{"status": "ok", "mode": "telegram_web", "logged_in": true, "default_bot": "sherlockproject_robot"}"""
        )
        assertTrue(healthy is ServerProtocol.HealthResult.Healthy)
        healthy as ServerProtocol.HealthResult.Healthy
        assertEquals("telegram_web", healthy.mode)
        assertTrue(healthy.loggedIn)
        assertEquals("sherlockproject_robot", healthy.defaultBot)

        val authErr = ServerProtocol.parseHealthResponse(401, """{"detail": "Неверный X-API-Key"}""")
        assertTrue(authErr is ServerProtocol.HealthResult.Unhealthy)
        assertFalse((authErr as ServerProtocol.HealthResult.Unhealthy).message.isBlank())
    }
}
