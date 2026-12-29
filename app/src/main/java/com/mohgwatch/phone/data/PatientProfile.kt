package com.mohgwatch.phone.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Name and birth date from Profil, used only in the PDF report header. */
internal object PatientProfile {
    private val display = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    /** Empty, or an ISO date that is not in the future. */
    fun isValidBirthDate(value: String): Boolean = value.isEmpty() ||
        runCatching { !LocalDate.parse(value).isAfter(LocalDate.now()) }.getOrDefault(false)

    fun birthDate(value: String): LocalDate? = value.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun formatBirthDate(value: String): String = birthDate(value)?.format(display).orEmpty()
}
