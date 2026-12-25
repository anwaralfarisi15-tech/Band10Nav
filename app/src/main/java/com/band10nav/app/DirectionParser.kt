package com.band10nav.app

import android.app.Notification
import android.os.Bundle
import java.util.Locale

data class ParsedNavigation(
    val arrow: String,
    val title: String,
    val body: String,
    val maneuverKey: String,
    val distanceMeters: Int
)

object DirectionParser {

    private val DISTANCE_REGEX = Regex(
        """(\d+(?:[.,]\d+)?)\s*(km|m|ft|mi|yd)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(extras: Bundle): ParsedNavigation? {
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val rawBigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.trim().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val rawBigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val rawSubText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

        val primary = when {
            rawTitle.isNotEmpty() -> rawTitle
            rawBigTitle.isNotEmpty() -> rawBigTitle
            else -> ""
        }

        val secondary = when {
            rawBigText.isNotEmpty() -> rawBigText
            rawText.isNotEmpty() -> rawText
            else -> ""
        }

        val combined = listOf(primary, secondary, rawSubText)
            .filter { it.isNotEmpty() }
            .joinToString(" ")

        if (combined.isBlank()) return null

        // Abaikan notifikasi non-navigasi (mis. "Mencari GPS...", "Downloading...")
        val lower = combined.lowercase(Locale.ROOT)
        if (lower.contains("searching for gps") ||
            lower.contains("mencari gps") ||
            lower.contains("download") ||
            lower.contains("mengunduh")
        ) {
            return null
        }

        val arrow = detectArrow(lower)
        val distanceMatch = DISTANCE_REGEX.find(primary) ?: DISTANCE_REGEX.find(secondary)
        val distanceText = distanceMatch?.value?.trim().orEmpty()
        val distanceMeters = parseDistanceMeters(distanceMatch)

        val bandTitle = if (distanceText.isNotEmpty()) {
            "$arrow $distanceText"
        } else {
            "$arrow ${primary.take(24).ifEmpty { "Navigasi" }}"
        }

        val detailParts = mutableListOf<String>()
        if (primary.isNotEmpty() && !primary.equals(distanceText, ignoreCase = true)) {
            detailParts.add(primary)
        }
        if (secondary.isNotEmpty() && secondary != primary) {
            detailParts.add(secondary)
        }
        if (rawSubText.isNotEmpty() && !detailParts.any { it.contains(rawSubText, ignoreCase = true) }) {
            detailParts.add(rawSubText)
        }

        val bandBody = detailParts.joinToString(" • ").ifEmpty { "Ikuti rute" }.take(120)

        // Normalisasi kunci manuver (hapus angka jarak agar tidak dianggap belokan baru tiap 10 meter)
        val normalizedInstruction = DISTANCE_REGEX.replace(
            "$primary $secondary".lowercase(Locale.ROOT),
            ""
        ).replace(Regex("""\s+"""), " ").trim()

        val maneuverKey = "$arrow|$normalizedInstruction"

        return ParsedNavigation(
            arrow = arrow,
            title = bandTitle,
            body = bandBody,
            maneuverKey = maneuverKey,
            distanceMeters = distanceMeters
        )
    }

    private fun detectArrow(lower: String): String {
        return when {
            lower.contains("putar balik") || lower.contains("u-turn") ||
                lower.contains("make a u") || lower.contains("bundaran") ||
                lower.contains("roundabout") -> "🔄"

            lower.contains("tiba") || lower.contains("sampai") ||
                lower.contains("arrive") || lower.contains("destination") ||
                lower.contains("tujuan") -> "🏁"

            lower.contains("agak ke kiri") || lower.contains("tetap di kiri") ||
                lower.contains("slight left") || lower.contains("keep left") ||
                lower.contains("bear left") -> "↖️"

            lower.contains("agak ke kanan") || lower.contains("tetap di kanan") ||
                lower.contains("slight right") || lower.contains("keep right") ||
                lower.contains("bear right") -> "↗️"

            lower.contains("belok kiri") || lower.contains("ke kiri") ||
                lower.contains("turn left") || lower.contains("sharp left") ||
                lower.contains("left onto") || lower.contains("left toward") ||
                lower.contains("kiri ke") -> "⬅️"

            lower.contains("belok kanan") || lower.contains("ke kanan") ||
                lower.contains("turn right") || lower.contains("sharp right") ||
                lower.contains("right onto") || lower.contains("right toward") ||
                lower.contains("kanan ke") -> "➡️"

            lower.contains("lurus") || lower.contains("lanjut") ||
                lower.contains("continue") || lower.contains("straight") ||
                lower.contains("head ") || lower.contains("menuju") -> "⬆️"

            else -> "🧭"
        }
    }

    private fun parseDistanceMeters(match: MatchResult?): Int {
        if (match == null) return -1
        val rawNumber = match.groupValues[1].replace(',', '.')
        val unit = match.groupValues[2].lowercase(Locale.ROOT)
        val value = rawNumber.toDoubleOrNull() ?: return -1

        return when (unit) {
            "km" -> (value * 1000).toInt()
            "m" -> value.toInt()
            "mi" -> (value * 1609.34).toInt()
            "ft" -> (value * 0.3048).toInt()
            "yd" -> (value * 0.9144).toInt()
            else -> -1
        }
    }
}
