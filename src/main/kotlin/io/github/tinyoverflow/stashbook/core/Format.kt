package io.github.tinyoverflow.stashbook.core

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToLong

fun groupedCount(count: Long, locale: Locale): String = NumberFormat.getIntegerInstance(locale).format(count)

/** Kurze Menge für das Raster: 999, 1,5k, 123k, 1,2M. */
fun compactCount(count: Long, locale: Locale): String {
    if (count < 1_000) return count.toString()
    val thousands = count / 1_000.0
    return when {
        thousands < 99.95 -> "%.1fk".format(locale, thousands)
        thousands.roundToLong() < 1_000 -> "${thousands.roundToLong()}k"
        else -> "%.1fM".format(locale, thousands / 1_000)
    }
}

/** Kalendertage seit [seen], nie negativ. */
fun daysAgo(seen: Instant, now: Instant, zone: ZoneId): Int =
    ChronoUnit.DAYS.between(seen.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate()).coerceAtLeast(0).toInt()
