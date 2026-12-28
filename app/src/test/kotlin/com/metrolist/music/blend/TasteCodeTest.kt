package com.metrolist.music.blend

import com.metrolist.music.ui.screens.blend.qrMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import kotlin.random.Random

class TasteCodeTest {
    private fun videoId(random: Random) = Base64.getUrlEncoder().withoutPadding().encodeToString(random.nextBytes(8))

    private fun profile(
        seed: Int,
        songs: List<Int>? = null,
        artists: List<Int>? = null,
        genres: List<TasteGenre> = listOf(TasteGenre(1, 60), TasteGenre(2, 25), TasteGenre(3, 15)),
    ): TasteProfile {
        val random = Random(seed)
        return TasteProfile(
            id = random.nextInt(),
            name = "Şükrü",
            dayParts = listOf(10, 20, 30, 40),
            genres = genres,
            songIds = List(TasteCode.MAX_SONG_IDS) { videoId(random) },
            songKeys = songs ?: List(TasteCode.MAX_SONGS) { random.nextInt(1 shl 24) },
            artistKeys = artists ?: List(TasteCode.MAX_ARTISTS) { random.nextInt(1 shl 24) },
        )
    }

    @Test
    fun `a full profile survives the round trip and fits a readable QR code`() {
        val profile = profile(1, genres = List(6) { TasteGenre(TasteCode.genreKey("Genre $it"), 16) })
        val link = TasteCode.link(profile)
        assertEquals(profile, TasteCode.parse("Bak: $link"))
        // Denser codes than this could not be read reliably from a camera picture.
        assertTrue("size ${qrMatrix(link).width}", qrMatrix(link).width <= 77)
    }

    @Test
    fun `picture links travel inside the code`() {
        val full = profile(1, genres = List(6) { TasteGenre(TasteCode.genreKey("Genre $it"), 16) }).copy(name = "k".repeat(40))
        val id = "ACg8ocK" + "x_Yz-9".repeat(9)
        val google = full.copy(avatar = TasteAvatar(url = "https://lh3.googleusercontent.com/a/$id=s96-c"))
        assertEquals("https://lh3.googleusercontent.com/a/$id=s176-c", TasteCode.parse(TasteCode.link(google))!!.avatar!!.url)
        assertEquals(1, TasteCode.qrTexts(google).size)
        assertTrue(qrMatrix(TasteCode.link(google)).width <= 81)

        val own = full.copy(avatar = TasteAvatar("https://i.example.com/me.jpg", 1.5f, -0.25f, 1f))
        assertEquals(own, TasteCode.parse(TasteCode.link(own)))
        assertFalse(TasteCode.fitsAsLink("https://example.com/" + "a".repeat(100), cropped = false))
        assertFalse(TasteCode.fitsAsLink("file:///data/me.jpg", cropped = false))
    }

    @Test
    fun `a photo follows in more codes, read in any order`() {
        val photo = TasteAvatar.ofPhoto(Random(3).nextBytes(740))
        val profile = profile(1).copy(avatar = photo)
        assertEquals(profile, TasteCode.parse(TasteCode.link(profile)))
        assertEquals(profile, TasteCode.parse("musicard://blend?c=" + TasteCode.full(profile)))

        val codes = TasteCode.qrTexts(profile)
        assertEquals(3, codes.size)
        codes.forEach { assertTrue(qrMatrix(it).width <= 77) }
        for (order in listOf(listOf(0, 1, 2), listOf(2, 0, 2, 1), listOf(1, 2, 0))) {
            val scan = TasteScan()
            order.forEach {
                assertFalse(scan.isComplete)
                scan.add(codes[it])
            }
            assertTrue(scan.isComplete)
            assertEquals(profile, TasteCode.parse(scan.text!!))
        }

        // Without the rest of the photo the code still works.
        val partly = TasteScan().apply { add(codes[1]) }
        assertNull(partly.text)
        partly.add(codes[0])
        assertFalse(partly.isComplete)
        assertFalse(TasteCode.parse(partly.text!!)!!.avatar!!.isComplete)
    }

    @Test
    fun `the scan ends at once without a photo`() {
        assertTrue(TasteScan().apply { add(TasteCode.link(profile(1))) }.isComplete)
        val other = TasteScan().apply { add("https://example.com") }
        assertTrue(other.isComplete)
        assertEquals("https://example.com", other.text)
    }

    @Test
    fun `long names are cut between letters`() {
        val name = TasteCode.parse(TasteCode.encode(profile(1).copy(name = "Ş".repeat(40))))!!.name
        assertEquals("Ş".repeat(20), name)
    }

    @Test
    fun `app links and bare codes are read, damaged ones are not`() {
        val profile = profile(2)
        val code = TasteCode.encode(profile)
        assertEquals(profile, TasteCode.parse("musicard://blend?c=$code"))
        assertEquals(profile, TasteCode.parse(code))
        assertNull(TasteCode.parse(code.dropLast(6)))
        assertNull(TasteCode.parse(code.replaceRange(40, 41, if (code[40] == 'A') "B" else "A")))
        assertNull(TasteCode.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(TasteCode.parse(""))
    }

    @Test
    fun `song and video versions share a fingerprint, remixes do not`() {
        val song = TasteCode.songKey("Işıklar", "Nova Grup")
        assertEquals(song, TasteCode.songKey("Nova Grup - Işıklar (Official Video)", "Nova Grup"))
        assertEquals(song, TasteCode.songKey("IŞIKLAR (feat. Someone)", "nova grup"))
        assertNotEquals(song, TasteCode.songKey("Işıklar (Remix)", "Nova Grup"))
        assertNotEquals(TasteCode.songKey("夜に駆ける", "A"), TasteCode.songKey("怪物", "A"))
    }

    @Test
    fun `only real YouTube ids are shareable`() {
        assertTrue(TasteCode.isShareable("dQw4w9WgXcQ"))
        assertTrue(!TasteCode.isShareable("LAabcdefgh"))
        assertTrue(!TasteCode.isShareable("content://media/1"))
    }

    @Test
    fun `the match is the same from both sides`() {
        val a = profile(3)
        val b = profile(4, songs = a.songKeys.shuffled(Random(1)).take(12) + List(30) { it }, artists = a.artistKeys.take(9).reversed() + List(20) { it })
        val ab = TasteMatcher.match(a, b)
        val ba = TasteMatcher.match(b, a)
        assertEquals(ab.percent, ba.percent)
        assertEquals(ab.songs.map { it.key }, ba.songs.map { it.key })
        assertEquals(ab.artists.map { it.key }, ba.artists.map { it.key })
        assertEquals(12, ab.songs.size)
        assertEquals(9, ab.artists.size)
        assertEquals(3, ab.dayPart)
    }

    @Test
    fun `the percentage goes from strangers to twins`() {
        val a = profile(5)
        assertEquals(100, TasteMatcher.match(a, a.copy(id = 9)).percent)
        val stranger = profile(6, genres = listOf(TasteGenre(9, 100)))
        assertTrue(TasteMatcher.match(a, stranger).percent <= 5)
        val friend =
            profile(7, songs = a.songKeys.filterIndexed { i, _ -> i % 6 == 0 } + List(30) { it }, artists = a.artistKeys.filterIndexed { i, _ -> i % 4 == 0 } + List(20) { it })
        assertTrue(TasteMatcher.match(a, friend).percent in 45..85)
    }

    @Test
    fun `missing genres do not lower the match`() {
        val a = profile(8, genres = emptyList())
        assertEquals(100, TasteMatcher.match(a, a).percent)
    }

    @Test
    fun `the playlist starts with shared songs and then takes turns`() {
        assertEquals(
            listOf("b1", "b2", "f1", "m1", "s1", "f2", "s2", "s3"),
            TasteMatcher.arrange(listOf("b1", "b2"), listOf("m1"), listOf("f1", "f2"), listOf("s1", "s2", "s3"), 50),
        )
        assertEquals(3, TasteMatcher.arrange(listOf(1, 2), listOf(3), listOf(4), listOf(5), 3).size)
    }
}
