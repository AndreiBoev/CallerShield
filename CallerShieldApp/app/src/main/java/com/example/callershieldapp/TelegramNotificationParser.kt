package com.example.callershieldapp

/**
 * Чистая логика разбора и сопоставления уведомлений Telegram с настроенным OSINT-ботом.
 */
object TelegramNotificationParser {

    val TELEGRAM_PACKAGES: Set<String> = setOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
        "org.telegram.plus",
        "tw.nekomimi.nekogram"
    )

    fun isTelegramPackage(packageName: String?): Boolean =
        !packageName.isNullOrBlank() && TELEGRAM_PACKAGES.contains(packageName)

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

    fun parseTitleFilters(botTitleFilter: String, botUsername: String): List<String> {
        val tokens = mutableListOf<String>()
        botTitleFilter
            .split(',', ';')
            .map { it.trim().lowercase() }
            .filterTo(tokens) { it.isNotEmpty() }

        val normalizedUser = normalizeBotUsername(botUsername).lowercase()
        if (normalizedUser.isNotEmpty()) {
            tokens += normalizedUser
        }
        return tokens.distinct()
    }

    fun matchesConfiguredBot(
        notificationTitle: String?,
        senderName: String?,
        botUsername: String,
        botTitleFilter: String
    ): Boolean {
        val filters = parseTitleFilters(botTitleFilter, botUsername)
        if (filters.isEmpty()) return false

        val rawCandidates = listOfNotNull(notificationTitle, senderName)
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (rawCandidates.isEmpty()) return false

        val candidates = buildList {
            for (c in rawCandidates) {
                add(c)
                val stripped = c.removePrefix("@")
                if (stripped != c && stripped.isNotEmpty()) {
                    add(stripped)
                }
            }
        }

        return candidates.any { candidate ->
            filters.any { filter ->
                val cleanFilter = filter.removePrefix("@")
                candidate.contains(filter) || (cleanFilter.isNotEmpty() && candidate.contains(cleanFilter))
            }
        }
    }

    fun shouldAcceptReply(text: String?, lastText: String?): Boolean {
        val trimmed = text?.trim().orEmpty()
        if (trimmed.isEmpty()) return false
        return trimmed != lastText?.trim()
    }

    fun buildBotDeepLinks(botUsername: String): Pair<String, String> {
        val u = normalizeBotUsername(botUsername)
        return "tg://resolve?domain=$u" to "https://t.me/$u"
    }
}
