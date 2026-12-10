package com.example.callershieldapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramNotificationParserTest {

    @Test
    fun normalizeBotUsername_stripsAtLinksAndQueryParams() {
        assertEquals("sherlockproject_robot", TelegramNotificationParser.normalizeBotUsername(" @sherlockproject_robot "))
        assertEquals("Leak_Osinten_Robot", TelegramNotificationParser.normalizeBotUsername("https://t.me/Leak_Osinten_Robot?start=123"))
        assertEquals("MetaAngelBot", TelegramNotificationParser.normalizeBotUsername("t.me/MetaAngelBot/"))
        assertEquals("InfoBot", TelegramNotificationParser.normalizeBotUsername("http://t.me/InfoBot"))
    }

    @Test
    fun isTelegramPackage_matchesSupportedClientsOnly() {
        assertTrue(TelegramNotificationParser.isTelegramPackage("org.telegram.messenger"))
        assertTrue(TelegramNotificationParser.isTelegramPackage("org.telegram.messenger.web"))
        assertTrue(TelegramNotificationParser.isTelegramPackage("org.thunderdog.challegram"))
        assertTrue(TelegramNotificationParser.isTelegramPackage("org.telegram.plus"))
        assertTrue(TelegramNotificationParser.isTelegramPackage("tw.nekomimi.nekogram"))
        assertFalse(TelegramNotificationParser.isTelegramPackage("com.whatsapp"))
        assertFalse(TelegramNotificationParser.isTelegramPackage(null))
        assertFalse(TelegramNotificationParser.isTelegramPackage(""))
    }

    @Test
    fun matchesConfiguredBot_supportsDisplayNameAliasesAndUsername() {
        assertTrue(
            TelegramNotificationParser.matchesConfiguredBot(
                notificationTitle = "Шерлок",
                senderName = null,
                botUsername = "sherlockproject_robot",
                botTitleFilter = "Шерлок"
            )
        )
        assertTrue(
            TelegramNotificationParser.matchesConfiguredBot(
                notificationTitle = "Sherlock Search",
                senderName = "Bot",
                botUsername = "sherlockproject_robot",
                botTitleFilter = "Шерлок, sherlock"
            )
        )
        assertTrue(
            TelegramNotificationParser.matchesConfiguredBot(
                notificationTitle = "@sherlockproject_robot",
                senderName = null,
                botUsername = "sherlockproject_robot",
                botTitleFilter = ""
            )
        )
        assertFalse(
            TelegramNotificationParser.matchesConfiguredBot(
                notificationTitle = "Иван Петров",
                senderName = "Иван",
                botUsername = "sherlockproject_robot",
                botTitleFilter = "Шерлок"
            )
        )
        assertFalse(
            TelegramNotificationParser.matchesConfiguredBot(
                notificationTitle = "Шерлок",
                senderName = null,
                botUsername = "",
                botTitleFilter = ""
            )
        )
    }

    @Test
    fun shouldAcceptReply_deduplicatesIdenticalAndAcceptsEdits() {
        assertFalse(TelegramNotificationParser.shouldAcceptReply(null, null))
        assertFalse(TelegramNotificationParser.shouldAcceptReply("   ", null))
        assertFalse(TelegramNotificationParser.shouldAcceptReply("Идёт поиск...", "Идёт поиск..."))
        assertFalse(TelegramNotificationParser.shouldAcceptReply("  Идёт поиск... ", "Идёт поиск..."))
        assertTrue(
            TelegramNotificationParser.shouldAcceptReply(
                "Найден оператор: МТС",
                "Идёт поиск..."
            )
        )
    }

    @Test
    fun buildBotDeepLinks_returnsTgAndHttpsLinks() {
        val (tgLink, httpsLink) = TelegramNotificationParser.buildBotDeepLinks("@sherlockproject_robot")
        assertEquals("tg://resolve?domain=sherlockproject_robot", tgLink)
        assertEquals("https://t.me/sherlockproject_robot", httpsLink)
    }
}
