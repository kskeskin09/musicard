package com.metrolist.innertube.pages

import com.metrolist.innertube.models.Tabs
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextPageTabsTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    private fun tab(
        title: String,
        browseId: String? = null,
        pageType: String? = null,
    ): String {
        val endpoint =
            browseId?.let {
                ""","endpoint":{"browseEndpoint":{"browseId":"$it","browseEndpointContextSupportedConfigs":
                    {"browseEndpointContextMusicConfig":{"pageType":"$pageType"}}}}"""
            }.orEmpty()
        return """{"tabRenderer":{"title":"$title"$endpoint}}"""
    }

    private fun tabs(vararg tabs: String) = json.decodeFromString<Tabs>("""{"tabs":[${tabs.joinToString(",")}]}""").tabs

    private val lyrics = tab("Lyrics", "MPLYt_1", "MUSIC_PAGE_TYPE_TRACK_LYRICS")
    private val related = tab("Related", "MPTRt_1", "MUSIC_PAGE_TYPE_TRACK_RELATED")

    @Test
    fun `finds related and lyrics with a comments tab in between`() {
        val tabs = tabs(tab("Up next"), lyrics, tab("Comments"), related)
        assertEquals("MPLYt_1", tabs.lyricsEndpoint()?.browseId)
        assertEquals("MPTRt_1", tabs.relatedEndpoint()?.browseId)
    }

    @Test
    fun `finds related without a comments tab`() {
        assertEquals("MPTRt_1", tabs(tab("Up next"), lyrics, related).relatedEndpoint()?.browseId)
    }

    @Test
    fun `no related tab gives null`() {
        assertNull(tabs(tab("Up next"), lyrics, tab("Comments")).relatedEndpoint())
    }
}
