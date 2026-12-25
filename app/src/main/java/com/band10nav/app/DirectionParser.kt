package com.band10nav.app

import android.app.Notification
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import java.util.Locale

data class ParsedNavigation(
    val direction: TurnDirection,
    val arrow: String,
    val title: String,
    val body: String,
    val maneuverKey: String,
    val distanceMeters: Int,
    val rawSummary: String
)

enum class TurnDirection(val symbol: String, val label: String) {
    LEFT("←", "KIRI"),
    RIGHT("→", "KANAN"),
    SLIGHT_LEFT("↖", "AGAK KIRI"),
    SLIGHT_RIGHT("↗", "AGAK KANAN"),
    STRAIGHT("↑", "LURUS"),
    UTURN("↺", "PUTAR BALIK"),
    ROUNDABOUT("↻", "BUNDARAN"),
    ARRIVE("★", "TIBA"),
    DEFAULT("▲", "ARAH")
}

object DirectionParser {

    private val DISTANCE_REGEX = Regex(
        """(\d+(?:[.,]\d+)?)\s*(km|m|ft|mi|yd)\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(context: Context, packageName: String, notification: Notification): ParsedNavigation? {
        val parts = extractAllTexts(context, packageName, notification)
        if (parts.isEmpty()) return null

        val combined = parts.joinToString(" • ")
        val lower = combined.lowercase(Locale.ROOT)

        // Abaikan notifikasi non-navigasi
        if (lower.contains("searching for gps") ||
            lower.contains("mencari gps") ||
            lower.contains("downloading") ||
            lower.contains("mengunduh") ||
            lower.contains("offline map") ||
            lower.contains("peta offline")
        ) {
            return null
        }

        val primary = parts.firstOrNull().orEmpty()
        val secondary = parts.drop(1).joinToString(" • ")

        val direction = detectDirection(lower)
        val arrow = "${direction.symbol} ${direction.label}"
        val distanceMatch = parts.firstNotNullOfOrNull { DISTANCE_REGEX.find(it) }
        val distanceText = distanceMatch?.value?.trim().orEmpty()
        val distanceMeters = parseDistanceMeters(distanceMatch)

        val bandTitle = if (distanceText.isNotEmpty()) {
            "$arrow • $distanceText"
        } else {
            "$arrow • ${primary.take(20).ifEmpty { "Navigasi" }}"
        }

        val detailParts = parts
            .filter { !it.equals(distanceText, ignoreCase = true) }
            .distinct()

        val bandBody = detailParts
            .joinToString(" • ")
            .ifEmpty { secondary.ifEmpty { primary.ifEmpty { "Ikuti rute" } } }
            .take(120)

        val normalizedInstruction = DISTANCE_REGEX.replace(
            detailParts.take(2).joinToString(" ").lowercase(Locale.ROOT),
            ""
        ).replace(Regex("""\s+"""), " ").trim()

        val maneuverKey = "$arrow|$normalizedInstruction"

        return ParsedNavigation(
            direction = direction,
            arrow = arrow,
            title = bandTitle,
            body = bandBody,
            maneuverKey = maneuverKey,
            distanceMeters = distanceMeters,
            rawSummary = combined.take(160)
        )
    }

    /**
     * Google Maps versi baru menaruh teks navigasi (jarak, nama jalan, ETA) di RemoteViews
     * (contentView / bigContentView / headsUpContentView), bukan hanya di Notification.extras.
     * Fungsi ini mengekstrak teks dari extras, tickerText, DAN RemoteViews.
     */
    fun extractAllTexts(
        context: Context,
        packageName: String,
        notification: Notification
    ): List<String> {
        val result = LinkedHashSet<String>()

        fun addClean(cs: CharSequence?) {
            val s = cs?.toString()?.replace(Regex("""\s+"""), " ")?.trim().orEmpty()
            if (s.isNotEmpty() && !s.equals("Exit navigation", true) && !s.equals("Keluar dari navigasi", true)) {
                result.add(s)
            }
        }

        val extras = notification.extras
        if (extras != null) {
            addClean(extras.getCharSequence(Notification.EXTRA_TITLE))
            addClean(extras.getCharSequence(Notification.EXTRA_TITLE_BIG))
            addClean(extras.getCharSequence(Notification.EXTRA_TEXT))
            addClean(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            addClean(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
            addClean(extras.getCharSequence(Notification.EXTRA_INFO_TEXT))
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { addClean(it) }
        }

        addClean(notification.tickerText)

        // Ekstrak dari RemoteViews (bigContentView, contentView, headsUpContentView)
        @Suppress("DEPRECATION")
        val remoteViewsList = listOfNotNull(
            notification.bigContentView,
            notification.contentView,
            notification.headsUpContentView
        )

        for (rv in remoteViewsList) {
            extractFromRemoteViewsReflection(rv).forEach { addClean(it) }
            extractFromRemoteViewsInflate(context, packageName, rv).forEach { addClean(it) }
        }

        return result.toList()
    }

    private fun extractFromRemoteViewsReflection(rv: RemoteViews): List<String> {
        val texts = mutableListOf<String>()
        try {
            val actionsField = rv.javaClass.getDeclaredField("mActions")
            actionsField.isAccessible = true
            val actions = actionsField.get(rv) as? List<*> ?: return texts

            for (action in actions) {
                if (action == null) continue
                try {
                    val methodField = findField(action.javaClass, "methodName") ?: continue
                    methodField.isAccessible = true
                    val methodName = methodField.get(action) as? String ?: continue
                    if (methodName == "setText") {
                        val valueField = findField(action.javaClass, "value") ?: continue
                        valueField.isAccessible = true
                        val value = valueField.get(action)
                        if (value is CharSequence && value.isNotBlank()) {
                            texts.add(value.toString())
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
        return texts
    }

    private fun findField(clazz: Class<*>, name: String): java.lang.reflect.Field? {
        var current: Class<*>? = clazz
        while (current != null && current != Any::class.java) {
            try {
                return current.getDeclaredField(name)
            } catch (_: NoSuchFieldException) {
                current = current.superclass
            }
        }
        return null
    }

    private fun extractFromRemoteViewsInflate(
        context: Context,
        packageName: String,
        rv: RemoteViews
    ): List<String> {
        val texts = mutableListOf<String>()
        try {
            val pkgContext = context.createPackageContext(
                packageName,
                Context.CONTEXT_IGNORE_SECURITY
            )
            val container = FrameLayout(pkgContext)
            val inflated = rv.apply(pkgContext, container)
            collectTextViews(inflated, texts)
        } catch (_: Throwable) {
        }
        return texts
    }

    private fun collectTextViews(view: View?, out: MutableList<String>) {
        if (view == null) return
        if (view is TextView) {
            val t = view.text?.toString()?.trim().orEmpty()
            if (t.isNotEmpty()) out.add(t)
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectTextViews(view.getChildAt(i), out)
            }
        }
    }

    private fun detectDirection(lower: String): TurnDirection {
        return when {
            lower.contains("putar balik") || lower.contains("u-turn") ||
                lower.contains("make a u") -> TurnDirection.UTURN

            lower.contains("bundaran") || lower.contains("roundabout") -> TurnDirection.ROUNDABOUT

            lower.contains("tiba") || lower.contains("sampai") ||
                lower.contains("arrive") || lower.contains("destination") ||
                lower.contains("tujuan") -> TurnDirection.ARRIVE

            lower.contains("agak ke kiri") || lower.contains("tetap di kiri") ||
                lower.contains("slight left") || lower.contains("keep left") ||
                lower.contains("bear left") -> TurnDirection.SLIGHT_LEFT

            lower.contains("agak ke kanan") || lower.contains("tetap di kanan") ||
                lower.contains("slight right") || lower.contains("keep right") ||
                lower.contains("bear right") -> TurnDirection.SLIGHT_RIGHT

            lower.contains("belok kiri") || lower.contains("ke kiri") ||
                lower.contains("turn left") || lower.contains("sharp left") ||
                lower.contains("left onto") || lower.contains("left toward") ||
                lower.contains("kiri ke") -> TurnDirection.LEFT

            lower.contains("belok kanan") || lower.contains("ke kanan") ||
                lower.contains("turn right") || lower.contains("sharp right") ||
                lower.contains("right onto") || lower.contains("right toward") ||
                lower.contains("kanan ke") -> TurnDirection.RIGHT

            lower.contains("lurus") || lower.contains("lanjut") ||
                lower.contains("continue") || lower.contains("straight") ||
                lower.contains("head ") || lower.contains("menuju") -> TurnDirection.STRAIGHT

            else -> TurnDirection.DEFAULT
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
