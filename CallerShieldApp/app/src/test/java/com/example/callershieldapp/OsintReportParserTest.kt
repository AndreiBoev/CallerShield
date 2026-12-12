package com.example.callershieldapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OsintReportParserTest {

    @Test
    fun formatPhonePretty_formatsRussianNumbers() {
        assertEquals("+7 999 123-45-67", OsintReportParser.formatPhonePretty("+79991234567"))
        assertEquals("8 999 123-45-67", OsintReportParser.formatPhonePretty("89991234567"))
        assertEquals("1234567", OsintReportParser.formatPhonePretty("123-4567"))
        assertEquals("+1234567", OsintReportParser.formatPhonePretty("+123-4567"))
    }

    @Test
    fun parse_realSh433BotOutput_extractsIdentityTagsAndHighRisk() {
        val sample = """
            ├ Телефон: 79991234567
            ├ Оператор: ТестТелеком
            ├ Регион: Москва
            └ Страна: Россия

            Основные данные
            ├ ФИО: Иванов Иван Иванович
            ├ Дата рождения: 01.01.1990
            └ Возраст: 36

            Телефонные книги: Курьер доставки, Тестовый контакт, Служба поддержки, Интернет-магазин, Офис и еще 42 имен

            Telegram: @demo_user_1 [100001], @demo_user_2 [100002]
            ИНН: 123456789012
            Интересовались этим: 1,135
        """.trimIndent()

        val parsed = OsintReportParser.parse("+79991234567", sample)
        assertEquals("+7 999 123-45-67", parsed.phone)
        assertEquals("Иванов Иван Иванович", parsed.displayName)
        assertEquals("ТестТелеком", parsed.carrier)
        assertEquals("Москва", parsed.region)
        assertEquals("01.01.1990 (36)", parsed.ageOrDob)
        assertEquals(
            listOf("Курьер доставки", "Тестовый контакт", "Служба поддержки", "Интернет-магазин", "Офис"),
            parsed.phonebookTags
        )
        assertEquals(42, parsed.extraNamesCount)
        assertEquals(1135, parsed.interestCount)
        assertEquals(listOf("@demo_user_1", "@demo_user_2"), parsed.telegramHandles)
        assertEquals(OsintReportParser.RiskLevel.HIGH, parsed.riskLevel)
    }

    @Test
    fun parse_defMnpOutput_returnsLowRisk() {
        val sample = """
            🔍 OSINT по номеру +79991234567

            Страна: Россия
            Регион: Москва
            Оператор: МТС
            Тип: мобильный
        """.trimIndent()

        val parsed = OsintReportParser.parse("+79991234567", sample)
        assertNull(parsed.displayName)
        assertEquals("МТС", parsed.carrier)
        assertEquals("Москва", parsed.region)
        assertEquals(OsintReportParser.RiskLevel.LOW, parsed.riskLevel)
    }

    @Test
    fun parse_errorText_returnsUnknownRisk() {
        val parsed = OsintReportParser.parse("+79991234567", "Ошибка связи с сервером: timeout")
        assertEquals(OsintReportParser.RiskLevel.UNKNOWN, parsed.riskLevel)
        assertTrue(parsed.summaryPairs.isEmpty())
    }

    @Test
    fun parse_spamKeywordInTags_returnsHighRisk() {
        val sample = """
            Оператор: Билайн
            Регион: Москва
            Телефонные книги: Иван, Спам реклама банка, Не брать
        """.trimIndent()

        val parsed = OsintReportParser.parse("+79991234567", sample)
        assertEquals(OsintReportParser.RiskLevel.HIGH, parsed.riskLevel)
    }
}
