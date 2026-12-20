package com.example.callershieldapp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.callershieldapp.ui.components.InternationalPhoneMask
import com.example.callershieldapp.ui.components.normalizePhoneEdit
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumberInputTest {
    @Test
    fun formatsWhileTypingWithCountrySpecificGrouping() {
        assertEquals("+41 44 668 18 00", PhoneNumberInput.format("+41446681800"))
        assertEquals("+44 20 7946 0958", PhoneNumberInput.format("+442079460958"))
        assertEquals("+7 912 345-67-89", PhoneNumberInput.format("+79123456789"))
    }

    @Test
    fun resolvesCountriesWithoutGuessingSharedCallingCodes() {
        assertEquals("CH", PhoneNumberInput.regionOf("+41"))
        assertEquals("🇨🇭", PhoneNumberInput.flag("CH"))
        assertEquals("US", PhoneNumberInput.regionOf("+12025550123"))
        assertEquals("CA", PhoneNumberInput.regionOf("+14165550123"))
        assertEquals("KZ", PhoneNumberInput.regionOf("+77011234567"))
        assertNull(PhoneNumberInput.regionOf("+1"))
        assertNull(PhoneNumberInput.regionOf("+7"))
    }

    @Test
    fun normalizesInternationalAndNationalPastesBeforeFormatting() {
        assertEquals("+442079460958", PhoneNumberInput.normalizePaste("+44 (20) 7946 0958", "RU"))
        assertEquals("+442079460958", PhoneNumberInput.normalizePaste("0044 (20) 7946 0958", "US"))
        assertEquals("+79123456789", PhoneNumberInput.normalizePaste("8 (912) 345-67-89", "RU"))
        assertEquals("+12025550123", PhoneNumberInput.normalizePaste("(202) 555-0123", "US"))
        assertEquals("+442079460958", PhoneNumberInput.normalizePaste("+٤٤ (٢٠) ٧٩٤٦ ٠٩٥٨", "RU"))
    }

    @Test
    fun keepsThePlusAndNormalizesAnEntireFieldPaste() {
        val empty = TextFieldValue("+", TextRange(1))
        val pasted = "+8 (912) 345-67-89"
        val accepted = normalizePhoneEdit(empty, TextFieldValue(pasted, TextRange(pasted.length)), "RU")
        assertEquals("+79123456789", accepted.text)
        assertEquals(TextRange(12), accepted.selection)
        assertEquals(empty, normalizePhoneEdit(accepted, TextFieldValue(""), "RU"))
    }

    @Test
    fun mapsTheCaretAcrossInsertedFormattingCharacters() {
        val raw = "+442079460958"
        val masked = InternationalPhoneMask().filter(AnnotatedString(raw))
        assertEquals("+44 20 7946 0958", masked.text.text)
        assertEquals(5, masked.offsetMapping.originalToTransformed(4))
        assertEquals(3, masked.offsetMapping.transformedToOriginal(4))
        for (offset in 0..raw.length) {
            assertEquals(offset, masked.offsetMapping.transformedToOriginal(
                masked.offsetMapping.originalToTransformed(offset)
            ))
        }
    }

    @Test
    fun showsZerosOnlyForTheMissingPartOfThePhoneNumber() {
        val mask = InternationalPhoneMask("CH", "RU", Color.Gray)
        val raw = "+41446"
        val masked = mask.filter(AnnotatedString(raw))
        val hint = masked.text.spanStyles.single()

        assertEquals("+41 44 600 00 00", masked.text.text)
        assertEquals("00 00 00", masked.text.text.substring(hint.start, hint.end))
        assertEquals(Color.Gray, hint.item.color)
        assertEquals(hint.start, masked.offsetMapping.originalToTransformed(raw.length))
        assertEquals(raw.length, masked.offsetMapping.transformedToOriginal(masked.text.length))
    }

    @Test
    fun showsTheDefaultMaskBeforeInputAndStopsTheHintForACompleteNumber() {
        val mask = InternationalPhoneMask(previewRegion = "CH", hintColor = Color.Gray)
        val empty = mask.filter(AnnotatedString("+"))
        assertEquals("+00 00 000 00 00", empty.text.text)
        assertEquals(1, empty.text.spanStyles.single().start)

        val full = mask.filter(AnnotatedString("+41446681800"))
        assertEquals("+41 44 668 18 00", full.text.text)
        assertTrue(full.text.spanStyles.isEmpty())
    }

    @Test
    fun picksTheMaskForTheCountryCodeRatherThanTheDeviceRegion() {
        val mask = InternationalPhoneMask(previewRegion = "CH", hintColor = Color.Gray)
        assertEquals("+44 20 0000 0000", mask.filter(AnnotatedString("+4420")).text.text)
    }

    @Test
    fun searchesLocalizedCountryNamesAndSharedCallingCodes() {
        val countries = PhoneNumberInput.countries(Locale.forLanguageTag("ru-RU"))
        assertEquals("CH", PhoneNumberInput.searchCountries(countries, "швейцария").single().region)
        assertEquals("CH", PhoneNumberInput.searchCountries(countries, "Switzerland").single().region)
        assertEquals(setOf("KZ", "RU"), PhoneNumberInput.searchCountries(countries, "+7").map { it.region }.toSet())
        assertEquals("CH", PhoneNumberInput.searchCountries(countries, "41").single().region)
    }

    @Test
    fun replacingACountryCodeKeepsTheSubscriberDigitsAndChangesTheMask() {
        val swiss = PhoneNumberInput.countries(Locale.ENGLISH).first { it.region == "CH" }
        assertEquals("+41", PhoneNumberInput.replaceCountryCode("+", swiss))
        assertEquals("+417912345678", PhoneNumberInput.replaceCountryCode("+447912345678", swiss))
        val reprefixed = PhoneNumberInput.replaceCountryCode("+44446681800", swiss)
        assertEquals("+41 44 668 18 00", InternationalPhoneMask("CH").filter(AnnotatedString(reprefixed)).text.text)
    }

    @Test
    fun manualEditingCanResolveADifferentCountryAgain() {
        assertEquals("CA", PhoneNumberInput.keepSelectedRegion("CA", "+1"))
        assertEquals("CA", PhoneNumberInput.keepSelectedRegion("CA", "+14165550123"))
        assertNull(PhoneNumberInput.keepSelectedRegion("CA", "+12025550123"))
        assertNull(PhoneNumberInput.keepSelectedRegion("CA", "+41"))
        assertNull(PhoneNumberInput.keepSelectedRegion("CA", "+"))
    }

    @Test
    fun pastingAfterTheSelectedPrefixNormalizesNationalAndInternationalNumbers() {
        val selected = TextFieldValue("+44", TextRange(3))
        fun paste(text: String): String {
            val edited = selected.text + text
            return normalizePhoneEdit(selected, TextFieldValue(edited, TextRange(edited.length)), "RU", "GB").text
        }
        assertEquals("+442079460958", paste("020 7946 0958"))
        assertEquals("+41446681800", paste("+41 (44) 668 18 00"))
        assertEquals("+4420794", paste("20 794"))
    }
}
