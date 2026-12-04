package com.metrolist.innertube.pages

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads YouTube's "Most replayed" graph from a /next response and finds its highest point.
 * The graph is a list of markers, each with a start time and an intensity from 0 to 1. It comes
 * in two shapes: the current macroMarkersListEntity (startMillis + intensityScoreNormalized) and
 * the older heatMarkerRenderer (timeRangeStartMillis + heatMarkerIntensityScoreNormalized).
 */
object MostReplayed {
    data class Marker(
        val startMs: Long,
        val intensity: Double,
    )

    fun markers(root: JsonElement): List<Marker> {
        val found = mutableListOf<Marker>()
        collect(root, found)
        return found.distinctBy { it.startMs }.sortedBy { it.startMs }
    }

    /**
     * The start of the most replayed part, or null when the video has no graph. Markers in the
     * first [skipLeadingFraction] of the video are ignored, because the very start is high on
     * every graph simply because every play begins there.
     */
    fun peakStartMs(
        root: JsonElement,
        skipLeadingFraction: Double = 0.05,
    ): Long? {
        val markers = markers(root)
        if (markers.size < 5) return null
        val lastStart = markers.last().startMs
        val candidates = markers.filter { it.startMs >= lastStart * skipLeadingFraction }
        return candidates.maxByOrNull { it.intensity }?.startMs
    }

    private fun collect(
        element: JsonElement,
        into: MutableList<Marker>,
    ) {
        when (element) {
            is JsonObject -> {
                val start = element.number("startMillis") ?: element.number("timeRangeStartMillis")
                val intensity =
                    element.number("intensityScoreNormalized")
                        ?: element.number("heatMarkerIntensityScoreNormalized")
                if (start != null && intensity != null) {
                    into += Marker(start.toLong(), intensity)
                }
                element.values.forEach { collect(it, into) }
            }
            is JsonArray -> element.forEach { collect(it, into) }
            else -> Unit
        }
    }

    private fun JsonObject.number(key: String): Double? =
        (this[key] as? JsonPrimitive)?.content?.toDoubleOrNull()
}
