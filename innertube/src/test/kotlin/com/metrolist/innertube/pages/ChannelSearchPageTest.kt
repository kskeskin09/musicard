package com.metrolist.innertube.pages

import com.metrolist.innertube.models.ArtistItem
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ChannelSearchPageTest {
    private fun renderer(id: String, title: String, extra: String) =
        """{"channelRenderer":{"channelId":"$id","title":{"simpleText":"$title"},"thumbnail":{"thumbnails":[{"url":"//a/s"},{"url":"//a/l"}]}$extra}}"""

    private val handle = ""","subscriberCountText":{"simpleText":"@x"},"videoCountText":{"simpleText":"21M subscribers"}"""
    private val artistBadge = ""","ownerBadges":[{"metadataBadgeRenderer":{"style":"BADGE_STYLE_TYPE_VERIFIED_ARTIST"}}]"""

    private fun parse(vararg renderers: String) =
        ChannelSearchPage.parse(Json.parseToJsonElement("""{"contents":[{"itemSectionRenderer":{"contents":[${renderers.joinToString(",")}]}}]}"""))

    @Test
    fun `reads channels and skips topic channels`() {
        val channels = parse(renderer("UC1", "Marques Brownlee", handle), renderer("UC2", "Tarkan - Topic", ""))
        assertEquals(listOf("UC1"), channels.map { it.id })
        assertEquals("https://a/l", channels[0].thumbnail)
        assertEquals("@x • 21M subscribers", channels[0].channelInfo)
        assertEquals(true, channels[0].isProfile)
    }

    @Test
    fun `artists come first and are not repeated by their own channel`() {
        val artist = ArtistItem(id = "UCa", title = "Tarkan", thumbnail = null, shuffleEndpoint = null, radioEndpoint = null)
        val channels =
            parse(
                renderer("UCb", "TARKAN", handle + artistBadge),
                renderer("UCc", "Tarkan", handle),
                renderer("UCd", "Other", handle + artistBadge),
            )
        assertEquals(listOf("UCa", "UCc", "UCd"), ChannelSearchPage.artistsThenChannels(listOf(artist), channels).map { it.id })
        assertEquals(listOf("UCb", "UCc", "UCd"), ChannelSearchPage.artistsThenChannels(emptyList(), channels).map { it.id })
    }
}
