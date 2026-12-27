package com.metrolist.innertube.pages

import com.metrolist.innertube.models.AlbumItem
import com.metrolist.innertube.models.Artist
import com.metrolist.innertube.models.EpisodeItem
import com.metrolist.innertube.models.PlaylistItem
import com.metrolist.innertube.models.SearchRelevance
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRelevanceTest {
    private fun song(id: String, title: String, artist: String, type: String = MUSIC_VIDEO_TYPE_ATV) =
        SongItem(id = id, title = title, artists = listOf(Artist(artist, null)), musicVideoType = type, thumbnail = "")

    @Test
    fun `YouTube order is kept and podcasts go last`() {
        val episode = EpisodeItem(id = "e", title = "Bad Guy", author = Artist("Podcast", null), thumbnail = "")
        val hit = song("hit", "bad guy", "Billie Eilish")
        val lyrics = song("lyrics", "Billie Eilish - bad guy (Lyrics)", "7clouds", "MUSIC_VIDEO_TYPE_UGC")
        val namesake = song("namesake", "Bad Guy", "Someone")
        val ranked = SearchRelevance.rank("bad guy", listOf(episode, hit, lyrics, namesake))
        assertEquals(listOf("hit", "lyrics", "namesake", "e"), ranked.map { it.id })
    }

    @Test
    fun `an artist's hits stay above items named like the artist`() {
        val hit = song("hit", "Şımarık", "Tarkan")
        val list = PlaylistItem(id = "list", title = "Tarkan", author = null, songCountText = null, thumbnail = "", playEndpoint = null, shuffleEndpoint = null, radioEndpoint = null)
        assertEquals(listOf("hit", "list"), SearchRelevance.rank("tarkan", listOf(hit, list)).map { it.id })
    }

    @Test
    fun `only listed songs may share no word with the query`() {
        val good = (1..5).map { song("g$it", "Idol $it", "YOASOBI") }
        val listed = song("listed", "アイドル", "X")
        val unrelated = AlbumItem(browseId = "a", playlistId = "p", title = "Karma", artists = listOf(Artist("Tarkan", null)), thumbnail = "")
        val extra = song("extra", "Pembe Mezarlık", "Model")
        val ids = SearchRelevance.rank("idol", listOf(listed, unrelated) + good, music = listOf(extra)).map { it.id }
        assertEquals(listOf("listed") + good.map { it.id }, ids)
    }

    @Test
    fun `nothing is dropped when few items match`() {
        val ranked = SearchRelevance.rank("tarkn kuzx", listOf(song("a", "Kuzu Kuzu", "Tarkan"), song("b", "Şımarık", "Tarkan")))
        assertEquals(2, ranked.size)
    }

    @Test
    fun `songs are mixed in only when the summary has none`() {
        val video = song("v", "Kuzu Kuzu", "Tarkan", "MUSIC_VIDEO_TYPE_OMV")
        val listed = song("l", "Kuzu Kuzu", "Tarkan")
        val extra = song("x", "Kuzu Kuzu", "Tarkan")
        assertEquals(listOf("x", "v"), SearchRelevance.rank("kuzu", listOf(video), listOf(extra)).map { it.id })
        assertEquals(listOf("v", "l", "x"), SearchRelevance.rank("kuzu", listOf(video, listed), listOf(extra)).map { it.id })
    }

    @Test
    fun `turkish letters and partial words match`() {
        assertEquals(1.0, SearchRelevance.coverage("simarik", song("a", "Şımarık", "Tarkan")), 0.0)
        assertEquals(0.8, SearchRelevance.coverage("tark", song("a", "Şımarık", "Tarkan")), 0.0)
    }

    @Test
    fun `apostrophes are dropped and an unrelated top result is replaced`() {
        val unrelated = song("k", "KOMM, SUSSER TOD (M-10 Director's Edit Version)", "Arianne")
        val wanted = song("t", "THANATOS -IF I CAN'T BE YOURS-", "LOREN & MASH")
        val query = "thanatos if i cant be yours"
        assertEquals(1.0, SearchRelevance.coverage(query, wanted), 0.0)
        val ranked = SearchRelevance.rank(query, listOf(unrelated, wanted))
        assertEquals("t", SearchRelevance.pickTop(query, unrelated, ranked)?.id)
        assertEquals("t", SearchRelevance.pickTop(query, wanted, ranked)?.id)
    }

    @Test
    fun `matching known songs move up`() {
        val a = song("a", "Kuzu Kuzu", "Tarkan")
        val b = song("b", "Kuzu Kuzu", "Tarkan")
        assertEquals("b", SearchRelevance.rank("kuzu kuzu", listOf(a, b), knownIds = setOf("b")).first().id)
    }

    @Test
    fun `own song beats another version of it`() {
        val query = "thanatos if i cant be yours"
        val mix = song("m", "THANATOS -IF I CAN'T BE YOURS- (Nine Years After Mix)", "LOREN & MASH")
        val cover = song("c", "Thanatos If I Can't Be Yours (Piano Cover)", "Someone", "MUSIC_VIDEO_TYPE_UGC")
        val own = song("t", "THANATOS -IF I CAN'T BE YOURS-", "LOREN & MASH")
        val known = setOf("t")
        val ranked = SearchRelevance.rank(query, listOf(mix, cover, own), knownIds = known)
        assertEquals("t", ranked.first().id)
        assertEquals("t", SearchRelevance.pickTop(query, mix, ranked, knownIds = known)?.id)
        // YouTube's pick stays when it already is the exact song.
        val other = song("o", "Thanatos If I Can't Be Yours", "LOREN & MASH")
        assertEquals("o", SearchRelevance.pickTop(query, other, ranked, knownIds = known)?.id)
    }

    @Test
    fun `top result found by lyrics or in another alphabet stays`() {
        val idol = song("j", "アイドル", "YOASOBI")
        val cover = song("c", "Idol", "Yoasobi Cover", "MUSIC_VIDEO_TYPE_UGC")
        assertEquals("j", SearchRelevance.pickTop("yoasobi idol", idol, listOf(cover, idol))?.id)
        val solo = song("s", "Blinding Lights", "The Weeknd")
        val other = song("o", "On My Own", "Darci")
        assertEquals("s", SearchRelevance.pickTop("ive been on my own for long enough", solo, listOf(other, solo))?.id)
    }

    @Test
    fun `close match is strict`() {
        val own = song("t", "THANATOS -IF I CAN'T BE YOURS-", "LOREN & MASH")
        assertTrue(SearchRelevance.isCloseMatch("thanatos if i cant be yours", own))
        assertTrue(SearchRelevance.isCloseMatch("loren mash thanatos if i cant be yours", own))
        assertFalse(SearchRelevance.isCloseMatch("thanatos", own))
        assertFalse(SearchRelevance.isCloseMatch("loren mash", own))
        assertFalse(SearchRelevance.isCloseMatch("tarkan", song("s", "Şımarık", "Tarkan")))
        assertTrue(SearchRelevance.isCloseMatch("tarkan simarik", song("s", "Şımarık", "Tarkan")))
    }
}
