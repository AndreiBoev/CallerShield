package com.example.callershieldapp

import android.util.Log
import org.json.JSONObject
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/**
 * Собирает открытую информацию о номере (оператор, регион, страна и т.п.)
 * и формирует текст отчёта для отправки в Telegram.
 */
object OsintLookup {

    private const val TAG = "OsintLookup"
    private const val GEO_API = "https://htmlweb.ru/geo/api.php"
    private const val MNP_API = "https://htmlweb.ru/json/mnp/phone"

    fun buildReport(phoneDigits: String): String {
        val geo = fetchJson("$GEO_API?json&telcod=$phoneDigits&charset=utf-8")
        val mnp = fetchJson("$MNP_API/$phoneDigits")

        val lines = mutableListOf<String>()
        lines += "🔍 OSINT по номеру +$phoneDigits"
        lines += ""

        val country = geo?.optJSONObject("country")?.optString("name")
            ?: geo?.optString("country")
            ?: mnp?.optString("country")
        if (!country.isNullOrBlank() && country != "null") {
            lines += "Страна: $country"
        }

        val region = geo?.optJSONObject("region")?.optString("name")
            ?: mnp?.optJSONObject("region")?.optString("name")
            ?: geo?.optString("region")
        if (!region.isNullOrBlank() && region != "null") {
            lines += "Регион: $region"
        }

        val okrug = geo?.optJSONObject("region")?.optString("okrug")
            ?: mnp?.optJSONObject("region")?.optString("okrug")
            ?: geo?.optString("okrug")
        if (!okrug.isNullOrBlank() && okrug != "null") {
            lines += "Округ: $okrug"
        }

        val city = geo?.optJSONObject("0")?.optString("name")
            ?: geo?.optString("city")
        if (!city.isNullOrBlank() && city != "null") {
            lines += "Город (по коду): $city"
        }

        val operBrand = mnp?.optJSONObject("oper")?.optString("brand")
        val operName = mnp?.optJSONObject("oper")?.optString("name")
            ?: geo?.optString("oper")
        when {
            !operBrand.isNullOrBlank() && !operName.isNullOrBlank() && operBrand != operName ->
                lines += "Оператор: $operBrand ($operName)"
            !operBrand.isNullOrBlank() ->
                lines += "Оператор: $operBrand"
            !operName.isNullOrBlank() && operName != "null" ->
                lines += "Оператор: $operName"
        }

        val flags = mutableListOf<String>()
        if (mnp?.optBoolean("mobile", false) == true || geo?.optBoolean("mobile", false) == true) {
            flags += "мобильный"
        }
        if (geo?.optBoolean("sip", false) == true || mnp?.optBoolean("sip", false) == true) {
            flags += "SIP/IP"
        }
        if (geo?.optBoolean("free", false) == true || mnp?.optBoolean("free", false) == true) {
            flags += "бесплатный (8-800)"
        }
        if (geo?.optBoolean("payment", false) == true || mnp?.optBoolean("payment", false) == true) {
            flags += "повышенный тариф"
        }
        if (geo?.optBoolean("sputnik", false) == true || mnp?.optBoolean("sputnik", false) == true) {
            flags += "спутниковый"
        }
        if (flags.isNotEmpty()) {
            lines += "Тип: ${flags.joinToString(", ")}"
        }

        val tz = geo?.optString("tz")?.takeIf { it.isNotBlank() && it != "null" }
            ?: geo?.optJSONObject("0")?.optString("tz")
        if (!tz.isNullOrBlank() && tz != "null") {
            lines += "Часовой пояс: $tz"
        }

        if (lines.size <= 2) {
            lines += "Публичные источники не вернули данных по этому номеру."
        }

        lines += ""
        lines += "Источник: открытые справочники DEF/MNP"
        return lines.joinToString("\n")
    }

    private fun fetchJson(urlString: String): JSONObject? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(urlString)
            connection = url.openConnection() as HttpURLConnection
            connection.requestMethod = "GET"
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "CallerShieldApp/1.0")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let { InputStreamReader(it, StandardCharsets.UTF_8).readText() } ?: return null
            if (code !in 200..299) {
                Log.w(TAG, "HTTP $code for $urlString: $body")
                return null
            }
            JSONObject(body)
        } catch (e: Exception) {
            Log.e(TAG, "fetch failed: $urlString", e)
            null
        } finally {
            connection?.disconnect()
        }
    }
}
