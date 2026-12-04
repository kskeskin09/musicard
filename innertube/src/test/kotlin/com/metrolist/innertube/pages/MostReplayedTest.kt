package com.metrolist.innertube.pages

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MostReplayedTest {
    private fun marker(start: Long, intensity: Double) =
        """{"startMillis":"$start","durationMillis":"2000","intensityScoreNormalized":$intensity}"""

    @Test
    fun `finds the highest marker in a macro markers list`() {
        val markers = (0 until 100).joinToString(",") { i ->
            val intensity = when (i) {
                0 -> 1.0 // the very start is always high and must be skipped
                62 -> 0.97
                else -> 0.2
            }
            marker(i * 2000L, intensity)
        }
        val json = """{"frameworkUpdates":{"entityBatchUpdate":{"mutations":[{"payload":{"macroMarkersListEntity":
            {"markersList":{"markerType":"MARKER_TYPE_HEATMAP","markers":[$markers]}}}}]}}}"""
        assertEquals(124_000L, MostReplayed.peakStartMs(Json.parseToJsonElement(json)))
    }

    @Test
    fun `reads the older heat marker renderer`() {
        val markers = (0 until 20).joinToString(",") { i ->
            """{"heatMarkerRenderer":{"timeRangeStartMillis":${i * 5000},"markerDurationMillis":5000,
                "heatMarkerIntensityScoreNormalized":${if (i == 9) 0.9 else 0.1}}}"""
        }
        val json = """{"heatMarkers":[$markers]}"""
        assertEquals(45_000L, MostReplayed.peakStartMs(Json.parseToJsonElement(json)))
    }

    @Test
    fun `no graph gives null`() {
        assertNull(MostReplayed.peakStartMs(Json.parseToJsonElement("""{"contents":{}}""")))
    }
}
