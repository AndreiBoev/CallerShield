package com.example.callershieldapp

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

internal data class PhoneCountry(
    val region: String,
    val name: String,
    val englishName: String,
    val dialCode: String
)

internal object PhoneNumberInput {
    private const val UNKNOWN_REGION = "ZZ"
    private val phones by lazy { PhoneNumberUtil.getInstance() }
    private val combiningMarks = Regex("\\p{M}+")

    fun digits(text: String): String = PhoneNumberUtil.normalizeDigitsOnly(text)

    fun defaultRegion(simCountry: String?, localeCountry: String): String =
        listOfNotNull(simCountry, localeCountry)
            .map { it.uppercase(Locale.ROOT) }
            .firstOrNull(phones.supportedRegions::contains)
            ?: UNKNOWN_REGION

    fun normalizePaste(text: String, region: String): String {
        val number = digits(text)
        if (number.isEmpty()) return "+"
        val trimmed = text.trimStart()
        if (trimmed.startsWith('+') || trimmed.startsWith('＋')) return "+$number"
        if (number.startsWith("00") && number.length > 2) return "+${number.drop(2)}"

        val national = parse(number, region)
        return if (national != null && phones.isValidNumber(national)) {
            phones.format(national, PhoneNumberUtil.PhoneNumberFormat.E164)
        } else {
            "+$number"
        }
    }

    fun normalizeCountryPaste(text: String, region: String): String {
        val number = digits(text)
        val trimmed = text.trimStart()
        val normalized = normalizePaste(text, region)
        if (trimmed.startsWith('+') || trimmed.startsWith('＋') || number.startsWith("00")) return normalized

        val prefix = dialCode(region)
        return if (normalized.startsWith(prefix)) normalized else prefix + number
    }

    fun format(number: String, region: String? = null): String {
        val formatter = phones.getAsYouTypeFormatter(region ?: UNKNOWN_REGION)
        var formatted = ""
        number.forEach { formatted = formatter.inputDigit(it) }
        return formatted
    }

    fun exampleCompletion(number: String, selectedRegion: String?, defaultRegion: String): String? {
        val parsed = parse(number, UNKNOWN_REGION)
        if (parsed != null && phones.isValidNumber(parsed)) return null

        val code = callingCodeOf(number)
        val region = selectedRegion ?: regionOf(number)
            ?: code?.let(phones::getRegionCodeForCountryCode) ?: defaultRegion
        val example = when (region) {
            UNKNOWN_REGION -> null
            "001" -> code?.let(phones::getExampleNumberForNonGeoEntity)
            else -> phones.getExampleNumberForType(region, PhoneNumberUtil.PhoneNumberType.MOBILE)
                ?: phones.getExampleNumber(region)
        } ?: return null

        val template = phones.format(example, PhoneNumberUtil.PhoneNumberFormat.E164)
        if (number.length >= template.length || (code == null && !template.startsWith(number))) return null
        return number + template.drop(number.length)
    }

    fun regionOf(number: String): String? {
        val code = callingCodeOf(number) ?: return null
        val regions = phones.getRegionCodesForCountryCode(code)
        if (regions.size == 1) return regions.single().takeIf { it != "001" }
        return parse(number, UNKNOWN_REGION)?.let(phones::getRegionCodeForNumber)
    }

    fun countries(locale: Locale): List<PhoneCountry> {
        val collator = Collator.getInstance(locale)
        return phones.supportedRegions.map { region ->
            PhoneCountry(region, countryName(region, locale), countryName(region, Locale.ENGLISH), dialCode(region))
        }.sortedWith { left, right -> collator.compare(left.name, right.name) }
    }

    fun countryName(region: String, locale: Locale): String =
        Locale.Builder().setRegion(region).build().getDisplayCountry(locale)

    fun searchCountries(countries: List<PhoneCountry>, query: String): List<PhoneCountry> {
        val search = query.trim()
        if (search.isEmpty() || search == "+") return countries

        val code = digits(search)
        if (code.isNotEmpty() && search.none(Char::isLetter)) {
            return countries.filter { it.dialCode.startsWith("+$code") }
        }
        val name = search.searchKey()
        return countries.filter { country ->
            country.name.searchKey().contains(name) ||
                country.englishName.searchKey().contains(name) ||
                country.region.equals(search, ignoreCase = true)
        }
    }

    fun replaceCountryCode(number: String, country: PhoneCountry): String {
        val dialDigits = number.removePrefix("+")
        val previousCode = callingCodeOf(number)?.toString().orEmpty()
        return country.dialCode + dialDigits.removePrefix(previousCode)
    }

    fun keepSelectedRegion(region: String?, number: String): String? = region?.takeIf { selected ->
        number.startsWith(dialCode(selected)) && regionOf(number)?.let { it == selected } != false
    }

    fun dialCode(region: String): String = "+${phones.getCountryCodeForRegion(region)}"

    private fun callingCodeOf(number: String): Int? {
        val digits = number.removePrefix("+")
        return (1..minOf(3, digits.length)).asSequence()
            .mapNotNull { length -> digits.take(length).toIntOrNull() }
            .firstOrNull { phones.getRegionCodesForCountryCode(it).isNotEmpty() }
    }

    fun flag(region: String): String = buildString {
        region.forEach { appendCodePoint(0x1F1E6 + (it - 'A')) }
    }

    private fun String.searchKey(): String =
        Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(combiningMarks, "")

    private fun parse(number: String, region: String) = try {
        phones.parse(number, region)
    } catch (_: NumberParseException) {
        null
    }
}
