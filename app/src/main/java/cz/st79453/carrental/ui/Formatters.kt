package cz.st79453.carrental.ui

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Pomocné funkce pro zobrazení čísel a dat v češtině (pro celou aplikaci)

private val czech: Locale = Locale.forLanguageTag("cs-CZ")
private val dateFormatter = DateTimeFormatter.ofPattern("d. M. yyyy", czech)
private val dateTimeFormatter = DateTimeFormatter.ofPattern("d. M. yyyy HH:mm", czech)

// 3300.0 -> "3 300 Kč" (oddělovač tisíců podle češtiny)
fun formatPrice(value: Double): String = String.format(czech, "%,.0f Kč", value)

// 250.0 -> "250 Kč/h"
fun formatRate(value: Double): String = String.format(czech, "%,.0f Kč/h", value)

// 4.666 -> "4,7"
fun formatRating(value: Double): String = String.format(czech, "%.1f", value)

// 8 -> "08:00"
fun formatHour(hour: Int): String = String.format(czech, "%02d:00", hour)

fun formatDate(date: LocalDate): String = date.format(dateFormatter)

fun formatDateTime(dateTime: LocalDateTime): String = dateTime.format(dateTimeFormatter)
