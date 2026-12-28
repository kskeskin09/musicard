package com.metrolist.innertube.pages

import com.metrolist.innertube.models.ArtistItem
import com.metrolist.innertube.models.SearchRelevance
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Channel results of a regular YouTube search. */
object ChannelSearchPage {
    /** Search filter "Type: Channel". */
    internal const val PARAMS = "EgIQAg%3D%3D"

    fun parse(response: JsonElement): List<ArtistItem> {
        val renderers = mutableListOf<JsonObject>()
        collect(response, renderers)
        return renderers.mapNotNull(::toChannel).distinctBy { it.id }
    }

    /**
     * Artists first, then the channels. A channel named like one of the artists and marked by YouTube
     * as an artist's channel is that artist's own channel, so it is not listed a second time.
     */
    fun artistsThenChannels(
        artists: List<ArtistItem>,
        channels: List<ArtistItem>,
    ): List<ArtistItem> {
        val artistNames = artists.mapTo(HashSet()) { SearchRelevance.normalize(it.title) }
        return (artists + channels.filterNot { !it.isProfile && SearchRelevance.normalize(it.title) in artistNames })
            .distinctBy { it.id }
    }

    private fun collect(
        element: JsonElement,
        into: MutableList<JsonObject>,
    ) {
        when (element) {
            is JsonObject ->
                element.forEach { (key, value) ->
                    if (key == "channelRenderer" && value is JsonObject) into += value else collect(value, into)
                }
            is JsonArray -> element.forEach { collect(it, into) }
            else -> Unit
        }
    }

    private fun toChannel(renderer: JsonObject): ArtistItem? {
        // YouTube puts the handle in the subscriber field and the subscribers in the video field.
        val info = listOfNotNull(text(renderer["subscriberCountText"]), text(renderer["videoCountText"]))
        // Auto-made "Artist - Topic" channels have neither.
        if (info.isEmpty()) return null
        val isArtist =
            (renderer["ownerBadges"] as? JsonArray).orEmpty().any {
                val badge = (it as? JsonObject)?.get("metadataBadgeRenderer") as? JsonObject
                (badge?.get("style") as? JsonPrimitive)?.contentOrNull == "BADGE_STYLE_TYPE_VERIFIED_ARTIST"
            }
        val thumbnails = (renderer["thumbnail"] as? JsonObject)?.get("thumbnails") as? JsonArray
        val thumbnail = ((thumbnails?.lastOrNull() as? JsonObject)?.get("url") as? JsonPrimitive)?.contentOrNull
        return ArtistItem(
            id = (renderer["channelId"] as? JsonPrimitive)?.contentOrNull ?: return null,
            title = text(renderer["title"]) ?: return null,
            thumbnail = thumbnail?.let { if (it.startsWith("//")) "https:$it" else it },
            shuffleEndpoint = null,
            radioEndpoint = null,
            isProfile = !isArtist,
            channelInfo = info.joinToString(" • "),
        )
    }

    private fun text(element: JsonElement?): String? {
        val holder = element as? JsonObject ?: return null
        val simple = (holder["simpleText"] as? JsonPrimitive)?.contentOrNull
        val runs = (holder["runs"] as? JsonArray)?.joinToString("") { ((it as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull.orEmpty() }
        return (simple ?: runs)?.takeIf { it.isNotBlank() }
    }
}
