package com.example.callershieldapp

/**
 * Чистый парсер текстовых отчётов от OSINT-бота (например, @sh433_bot) и DEF/MNP-сводок.
 */
object OsintReportParser {

    enum class RiskLevel {
        LOW,
        CAUTION,
        HIGH,
        UNKNOWN
    }

    data class ParsedCallerReport(
        val phone: String,
        val displayName: String?,
        val carrier: String?,
        val region: String?,
        val ageOrDob: String?,
        val phonebookTags: List<String>,
        val extraNamesCount: Int?,
        val interestCount: Int?,
        val telegramHandles: List<String>,
        val riskLevel: RiskLevel,
        val summaryPairs: List<Pair<String, String>>,
        val rawText: String
    )

    private val SPAM_KEYWORDS = listOf(
        "спам", "мошен", "коллект", "развод", "реклам",
        "обзвон", "не брать", "скам", "scam", "spam"
    )

    private val ERROR_PREFIXES = listOf(
        "ошибка", "нет связи", "некорректный", "таймаут", "сессия telegram web не авторизована"
    )

    private val EXTRA_NAMES_REGEX = Regex("""и\s+ещ[её]\s+(\d+)\s+им[а-яё]*""", RegexOption.IGNORE_CASE)
    private val DIGITS_REGEX = Regex("""[\d\s,.\u00a0]+""")
    private val TELEGRAM_HANDLE_REGEX = Regex("""@[A-Za-z0-9_]{3,}""")

    fun formatPhonePretty(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        if (digits.isEmpty()) return phone.trim()
        if (digits.length == 11 && (digits.startsWith("7") || digits.startsWith("8"))) {
            val cc = if (digits.startsWith("8")) "8" else "+7"
            return "$cc ${digits.substring(1, 4)} ${digits.substring(4, 7)}-${digits.substring(7, 9)}-${digits.substring(9, 11)}"
        }
        return if (phone.trim().startsWith("+")) "+$digits" else digits
    }

    fun parse(phone: String, rawReport: String): ParsedCallerReport {
        val normalizedRaw = rawReport.replace("\u00a0", " ").trim()
        val prettyPhone = formatPhonePretty(phone.ifBlank { extractPhoneFromText(normalizedRaw) })

        if (normalizedRaw.isBlank()) {
            return emptyReport(prettyPhone, normalizedRaw)
        }

        val lowerRaw = normalizedRaw.lowercase()
        if (ERROR_PREFIXES.any { lowerRaw.startsWith(it) }) {
            return emptyReport(prettyPhone, normalizedRaw)
        }

        val kv = linkedMapOf<String, String>()
        for (rawLine in normalizedRaw.lineSequence()) {
            val cleanedLine = rawLine
                .trimStart(' ', '\t', '├', '└', '│', '─', '•')
                .removePrefix("🔍")
                .trimStart(' ', '\t', '├', '└', '│', '─', '•')
                .trim()
            if (cleanedLine.isEmpty()) continue
            val colonIdx = cleanedLine.indexOf(':')
            if (colonIdx <= 0) continue
            val key = cleanedLine.substring(0, colonIdx).trim()
            val value = cleanedLine.substring(colonIdx + 1).trim()
            if (key.isNotEmpty() && value.isNotEmpty() && !kv.containsKey(key.lowercase())) {
                kv[key.lowercase()] = value
            }
        }

        val displayName = kv["фио"] ?: kv["имя"]
        val carrier = kv["оператор"]
        val region = kv["регион"] ?: kv["город (по коду)"] ?: kv["страна"]
        val dob = kv["дата рождения"]
        val age = kv["возраст"]
        val ageOrDob = when {
            dob != null && age != null -> "$dob ($age)"
            dob != null -> dob
            age != null -> age
            else -> null
        }

        val rawPhonebooks = kv["телефонные книги"].orEmpty()
        val extraNamesCount = EXTRA_NAMES_REGEX.find(rawPhonebooks)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()
        val phonebookTags = parseTags(rawPhonebooks)

        val interestCount = kv["интересовались этим"]?.let { value ->
            val digitsOnly = DIGITS_REGEX.find(value)?.value?.filter { it.isDigit() }
            digitsOnly?.toIntOrNull()
        }

        val telegramHandles = TELEGRAM_HANDLE_REGEX
            .findAll(kv["telegram"].orEmpty())
            .map { it.value }
            .distinct()
            .toList()

        val summaryPairs = buildList {
            displayName?.let { add("ФИО" to it) }
            ageOrDob?.let { add("Возраст / ДР" to it) }
            carrier?.let { add("Оператор" to it) }
            region?.let { add("Регион" to it) }
            kv["страна"]?.takeIf { it != region }?.let { add("Страна" to it) }
            kv["тип"]?.let { add("Тип линии" to it) }
            kv["мобильный банк"]?.let { add("Мобильный банк" to it) }
            if (telegramHandles.isNotEmpty()) {
                add("Telegram" to telegramHandles.joinToString(", "))
            }
            kv["e-mail"]?.let { add("E-mail" to it) }
            kv["инн"]?.let { add("ИНН" to it) }
            interestCount?.let { add("Интересовались" to formatCount(it)) }
        }

        val hasSpamSignal = SPAM_KEYWORDS.any { kw ->
            phonebookTags.any { it.lowercase().contains(kw) } || lowerRaw.contains(kw)
        }

        val riskLevel = when {
            hasSpamSignal || (interestCount ?: 0) >= 500 -> RiskLevel.HIGH
            (interestCount ?: 0) >= 50 || (extraNamesCount ?: 0) >= 20 -> RiskLevel.CAUTION
            displayName != null || carrier != null || region != null || phonebookTags.isNotEmpty() -> RiskLevel.LOW
            else -> RiskLevel.UNKNOWN
        }

        return ParsedCallerReport(
            phone = prettyPhone,
            displayName = displayName,
            carrier = carrier,
            region = region,
            ageOrDob = ageOrDob,
            phonebookTags = phonebookTags,
            extraNamesCount = extraNamesCount,
            interestCount = interestCount,
            telegramHandles = telegramHandles,
            riskLevel = riskLevel,
            summaryPairs = summaryPairs,
            rawText = normalizedRaw
        )
    }

    private fun parseTags(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val withoutTail = EXTRA_NAMES_REGEX.replace(raw, "").trim()
        return withoutTail
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals("и", ignoreCase = true) }
            .distinct()
            .take(5)
    }

    private fun extractPhoneFromText(text: String): String {
        val firstLine = text.lineSequence().firstOrNull().orEmpty()
        val digits = firstLine.filter { it.isDigit() }
        return if (digits.length >= 7) "+$digits" else ""
    }

    private fun formatCount(value: Int): String {
        val raw = value.toString()
        val sb = StringBuilder()
        var count = 0
        for (i in raw.length - 1 downTo 0) {
            sb.append(raw[i])
            count++
            if (count % 3 == 0 && i > 0) sb.append(' ')
        }
        return sb.reverse().toString()
    }

    private fun emptyReport(prettyPhone: String, rawText: String): ParsedCallerReport {
        return ParsedCallerReport(
            phone = prettyPhone,
            displayName = null,
            carrier = null,
            region = null,
            ageOrDob = null,
            phonebookTags = emptyList(),
            extraNamesCount = null,
            interestCount = null,
            telegramHandles = emptyList(),
            riskLevel = RiskLevel.UNKNOWN,
            summaryPairs = emptyList(),
            rawText = rawText
        )
    }
}
