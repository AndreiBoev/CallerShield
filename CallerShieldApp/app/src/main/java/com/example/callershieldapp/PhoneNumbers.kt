package com.example.callershieldapp

object PhoneNumbers {
    fun normalize(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.isNotEmpty()) "+$digits" else ""
    }
}
