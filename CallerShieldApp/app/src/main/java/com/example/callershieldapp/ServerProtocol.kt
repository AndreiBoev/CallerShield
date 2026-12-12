package com.example.callershieldapp

import org.json.JSONObject

/**
 * Чистая логика протокола взаимодействия Android-приложения с веб-сервером CallerShield.
 */
object ServerProtocol {

    const val DEFAULT_SERVER_URL = "http://10.0.2.2:8000"

    sealed class LookupResult {
        data class Success(
            val phone: String,
            val bot: String,
            val report: String,
            val elapsedMs: Int
        ) : LookupResult()

        data class Failure(val message: String) : LookupResult()
    }

    sealed class HealthResult {
        data class Healthy(
            val mode: String,
            val loggedIn: Boolean,
            val defaultBot: String
        ) : HealthResult()

        data class Unhealthy(val message: String) : HealthResult()
    }

    fun normalizeServerUrl(raw: String): String {
        var trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed = "http://$trimmed"
        }
        return trimmed.trimEnd('/')
    }

    fun normalizeBotUsername(raw: String): String {
        var value = raw.trim()
        for (prefix in listOf("https://t.me/", "http://t.me/", "t.me/")) {
            if (value.startsWith(prefix, ignoreCase = true)) {
                value = value.substring(prefix.length)
                break
            }
        }
        value = value.removePrefix("@")
        val cutIndex = value.indexOfAny(charArrayOf('?', '/'))
        if (cutIndex >= 0) {
            value = value.substring(0, cutIndex)
        }
        return value.trim()
    }

    fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.isNotEmpty()) "+$digits" else ""
    }

    fun buildLookupRequestJson(
        phone: String,
        botUsername: String,
        timeoutSec: Int = 35
    ): String {
        return JSONObject()
            .put("phone", normalizePhone(phone))
            .put("bot_username", normalizeBotUsername(botUsername))
            .put("timeout_sec", timeoutSec)
            .toString()
    }

    fun parseLookupResponse(httpCode: Int, body: String): LookupResult {
        if (body.isBlank()) {
            return LookupResult.Failure("Пустой ответ сервера (HTTP $httpCode)")
        }
        return try {
            val json = JSONObject(body)
            val ok = json.optBoolean("ok", false)
            if (httpCode in 200..299 && ok) {
                val phone = json.optString("phone", "")
                val bot = json.optString("bot", "")
                val report = json.optString("report", "").ifBlank {
                    "Ответ получен, но текст отчёта пуст."
                }
                val elapsedMs = json.optInt("elapsed_ms", 0)
                LookupResult.Success(
                    phone = phone,
                    bot = bot,
                    report = report,
                    elapsedMs = elapsedMs
                )
            } else {
                val err = json.optString("error")
                    .ifBlank { json.optString("detail") }
                    .ifBlank { "Ошибка сервера HTTP $httpCode" }
                LookupResult.Failure(err)
            }
        } catch (_: Exception) {
            LookupResult.Failure("Некорректный ответ сервера (HTTP $httpCode)")
        }
    }

    fun parseHealthResponse(httpCode: Int, body: String): HealthResult {
        if (httpCode !in 200..299) {
            val detail = try {
                JSONObject(body).optString("detail")
            } catch (_: Exception) {
                ""
            }
            return HealthResult.Unhealthy(
                detail.ifBlank { "Сервер вернул HTTP $httpCode" }
            )
        }
        return try {
            val json = JSONObject(body)
            val status = json.optString("status", "")
            if (!status.equals("ok", ignoreCase = true)) {
                return HealthResult.Unhealthy("Статус сервера: ${status.ifBlank { "unknown" }}")
            }
            HealthResult.Healthy(
                mode = json.optString("mode", "telegram_web"),
                loggedIn = json.optBoolean("logged_in", false),
                defaultBot = json.optString("default_bot", "")
            )
        } catch (_: Exception) {
            HealthResult.Unhealthy("Некорректный JSON от /health")
        }
    }
}
