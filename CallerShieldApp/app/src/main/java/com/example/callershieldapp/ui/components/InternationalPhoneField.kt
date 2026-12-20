package com.example.callershieldapp.ui.components

import android.telephony.TelephonyManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.callershieldapp.PhoneNumberInput
import com.example.callershieldapp.R

@Composable
internal fun InternationalPhoneField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    imeAction: ImeAction = ImeAction.Done,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val locale = LocalConfiguration.current.locales[0]
    val defaultRegion = rememberDefaultPhoneRegion()
    var selectedRegion by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val detectedRegion = remember(value.text) { PhoneNumberInput.regionOf(value.text) }
    val region = selectedRegion ?: detectedRegion
    val countryName = region?.let { PhoneNumberInput.countryName(it, locale) }
        ?: stringResource(R.string.lookup_country_unknown)
    val pickerDescription = stringResource(R.string.lookup_country_button, countryName)
    val hintColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val phoneMask = remember(selectedRegion, defaultRegion, hintColor) {
        InternationalPhoneMask(selectedRegion, defaultRegion, hintColor)
    }

    OutlinedTextField(
        value = value,
        onValueChange = {
            val edited = normalizePhoneEdit(value, it, defaultRegion, selectedRegion)
            if (edited.text != value.text) {
                selectedRegion = PhoneNumberInput.keepSelectedRegion(selectedRegion, edited.text)
            }
            onValueChange(edited)
        },
        label = { Text(label) },
        trailingIcon = {
            Row(
                modifier = Modifier.padding(start = 4.dp, end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.width(1.dp).height(24.dp).background(MaterialTheme.colorScheme.outlineVariant)
                )
                IconButton(
                    onClick = { pickerOpen = true },
                    modifier = Modifier.semantics { contentDescription = pickerDescription }
                ) {
                    Text(
                        region?.let(PhoneNumberInput::flag) ?: "🌐",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
            }
        },
        singleLine = true,
        visualTransformation = phoneMask,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = imeAction),
        keyboardActions = keyboardActions,
        modifier = Modifier.fillMaxWidth()
    )

    if (pickerOpen) {
        PhoneCountryPicker(
            onDismiss = { pickerOpen = false },
            onCountrySelected = { country ->
                val number = PhoneNumberInput.replaceCountryCode(value.text, country)
                selectedRegion = country.region
                onValueChange(TextFieldValue(number, TextRange(number.length)))
                pickerOpen = false
            }
        )
    }
}

@Composable
internal fun rememberInternationalPhoneInput(initialNumber: String = ""): MutableState<TextFieldValue> {
    val region = rememberDefaultPhoneRegion()
    return rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val number = PhoneNumberInput.normalizePaste(initialNumber, region)
        mutableStateOf(TextFieldValue(number, TextRange(number.length)))
    }
}

@Composable
private fun rememberDefaultPhoneRegion(): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(context, locale.country) {
        val simCountry = runCatching { context.getSystemService(TelephonyManager::class.java)?.simCountryIso }
            .getOrNull()
        PhoneNumberInput.defaultRegion(simCountry, locale.country)
    }
}

internal fun normalizePhoneEdit(
    previous: TextFieldValue,
    next: TextFieldValue,
    region: String,
    selectedRegion: String? = null
): TextFieldValue {
    if (previous.text == next.text) return next

    if (selectedRegion != null && previous.selection == TextRange(previous.text.length)) {
        val prefix = PhoneNumberInput.dialCode(selectedRegion)
        if (previous.text == prefix && next.text.startsWith(prefix)) {
            val pasted = next.text.removePrefix(prefix)
            val digits = PhoneNumberInput.digits(pasted)
            if (digits.length > 1) {
                val number = PhoneNumberInput.normalizeCountryPaste(pasted, selectedRegion)
                return TextFieldValue(number, TextRange(number.length))
            }
        }
    }

    val before = previous.text.substring(0, previous.selection.min)
    val after = previous.text.substring(previous.selection.max)
    if (PhoneNumberInput.digits(before + after).isEmpty()) {
        val inserted = if (next.text.length >= before.length + after.length &&
            next.text.startsWith(before) && next.text.endsWith(after)
        ) {
            next.text.substring(before.length, next.text.length - after.length)
        } else {
            next.text
        }
        if (PhoneNumberInput.digits(inserted).length > 1) {
            val normalized = PhoneNumberInput.normalizePaste(inserted, selectedRegion ?: region)
            return TextFieldValue(normalized, TextRange(normalized.length))
        }
    }

    val normalized = "+${PhoneNumberInput.digits(next.text)}"
    if (normalized.length == 1) return TextFieldValue(normalized, TextRange(1))
    if (normalized == next.text) return next

    fun offset(position: Int): Int =
        if (position == 0) 0 else 1 + PhoneNumberInput.digits(next.text.take(position)).length

    val selection = TextRange(offset(next.selection.start), offset(next.selection.end))
    return TextFieldValue(normalized, selection)
}

internal class InternationalPhoneMask(
    private val region: String? = null,
    private val previewRegion: String? = null,
    private val hintColor: Color = Color.Unspecified
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val completion = previewRegion?.let { PhoneNumberInput.exampleCompletion(raw, region, it) }
        val formatted = PhoneNumberInput.format(completion ?: raw, region)
        val toFormatted = IntArray(raw.length + 1)
        val toRaw = IntArray(formatted.length + 1)
        var consumed = 0
        formatted.forEachIndexed { index, char ->
            if (consumed < raw.length && char == raw[consumed]) {
                consumed++
                toFormatted[consumed] = index + 1
            }
            toRaw[index + 1] = consumed
        }
        if (consumed != raw.length) return TransformedText(text, OffsetMapping.Identity)

        val display = if (completion == null) {
            AnnotatedString(formatted)
        } else {
            val hintStart = toFormatted[raw.length]
            buildAnnotatedString {
                append(formatted.take(hintStart))
                formatted.drop(hintStart).forEach { append(if (it.isDigit()) '0' else it) }
                addStyle(SpanStyle(color = hintColor), hintStart, length)
            }
        }

        return TransformedText(display, object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = toFormatted[offset]
            override fun transformedToOriginal(offset: Int): Int = toRaw[offset]
        })
    }
}
