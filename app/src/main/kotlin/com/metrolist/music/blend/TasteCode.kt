/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.blend

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import java.util.zip.CRC32

data class TasteGenre(
    val key: Int,
    val percent: Int,
)

/**
 * The summary of one listener that a taste code carries. Songs and artists are in order, most
 * played first. The first songs come with their id so the friend's app can play them; the
 * rest, like artists and genres, are only fingerprints: enough to notice "we both listen to this"
 * without saying what it is.
 */
data class TasteProfile(
    val id: Int,
    val name: String,
    val dayParts: List<Int>,
    val genres: List<TasteGenre>,
    val songIds: List<String>,
    val songKeys: List<Int>,
    val artistKeys: List<Int>,
)

/**
 * Turns a [TasteProfile] into a short text and back. It has to fit in a QR code that another
 * phone can read from a screen, so it is packed by hand: about 370 bytes for a full profile. The
 * limits below are what keeps the squares of the QR code large enough for a camera.
 */
object TasteCode {
    const val MAX_SONG_IDS = 12
    const val MAX_SONGS = 45
    const val MAX_ARTISTS = 30
    const val MAX_GENRES = 6
    private const val VERSION = 1
    private const val MAX_NAME_BYTES = 24
    private const val WEB_LINK = "https://kskeskin09.github.io/musicard/b#" // docs/b.html

    const val APP_SCHEME = "musicard"
    const val APP_HOST = "blend"

    fun link(profile: TasteProfile): String = WEB_LINK + encode(profile)

    /** Finds the code in a scanned or pasted text: a web link, an app link, or the bare code. */
    fun parse(text: String): TasteProfile? {
        val trimmed = text.trim()
        val candidate =
            LINK.find(trimmed)?.groupValues?.get(1)
                ?: trimmed.takeIf { it.matches(Regex("[A-Z2-7]{60,}")) }
                ?: return null
        return decode(candidate)
    }

    private val LINK = Regex("(?:/musicard/b(?:\\.html)?#|$APP_SCHEME://$APP_HOST\\?c=)([A-Z2-7]+)")

    fun isLink(text: String): Boolean = LINK.containsMatchIn(text)

    fun encode(profile: TasteProfile): String {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).run {
            writeByte(VERSION)
            writeInt(profile.id)
            writeText(profile.name)
            repeat(4) { writeByte(profile.dayParts.getOrElse(it) { 0 }) }
            val genres = profile.genres.take(MAX_GENRES)
            writeByte(genres.size)
            genres.forEach {
                writeByte(it.percent)
                writeKey(it.key)
            }
            val ids = profile.songIds.take(MAX_SONG_IDS).mapNotNull(::videoIdBytes)
            writeByte(ids.size)
            ids.forEach(::write)
            writeKeys(profile.songKeys.take(MAX_SONGS))
            writeKeys(profile.artistKeys.take(MAX_ARTISTS))
        }
        val body = bytes.toByteArray()
        return toBase32(body + checksum(body))
    }

    fun decode(code: String): TasteProfile? =
        runCatching {
            val all = fromBase32(code)
            val body = all.copyOf(all.size - 2)
            if (!checksum(body).contentEquals(all.copyOfRange(body.size, all.size))) return null
            DataInputStream(ByteArrayInputStream(body)).run {
                if (readUnsignedByte() != VERSION) return null
                TasteProfile(
                    id = readInt(),
                    name = readText(),
                    dayParts = List(4) { readUnsignedByte() },
                    genres =
                        List(readUnsignedByte()) {
                            val percent = readUnsignedByte()
                            TasteGenre(readKey(), percent)
                        },
                    songIds = List(readUnsignedByte()) { VIDEO_ID.encodeToString(ByteArray(8).also(::readFully)) },
                    songKeys = readKeys(),
                    artistKeys = readKeys(),
                )
            }
        }.getOrNull()

    private val VIDEO_ID = Base64.getUrlEncoder().withoutPadding()

    /** YouTube ids are 8 bytes written as 11 characters; null for anything else (uploads, local files). */
    private fun videoIdBytes(id: String): ByteArray? =
        runCatching { Base64.getUrlDecoder().decode(id) }
            .getOrNull()
            ?.takeIf { it.size == 8 && VIDEO_ID.encodeToString(it) == id }

    fun isShareable(songId: String): Boolean = videoIdBytes(songId) != null

    private fun checksum(body: ByteArray): ByteArray {
        val crc = CRC32().apply { update(body) }.value
        return byteArrayOf((crc shr 8).toByte(), crc.toByte())
    }

    private fun DataOutputStream.writeText(text: String) {
        var cut = text
        while (cut.toByteArray().size > MAX_NAME_BYTES) cut = cut.substring(0, cut.offsetByCodePoints(cut.length, -1))
        val bytes = cut.toByteArray()
        writeByte(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readText(): String = String(ByteArray(readUnsignedByte()).also(::readFully))

    private fun DataOutputStream.writeKeys(keys: List<Int>) {
        writeByte(keys.size)
        keys.forEach { writeKey(it) }
    }

    private fun DataOutputStream.writeKey(key: Int) {
        writeByte(key shr 16)
        writeShort(key)
    }

    private fun DataInputStream.readKeys(): List<Int> = List(readUnsignedByte()) { readKey() }

    private fun DataInputStream.readKey(): Int = (readUnsignedByte() shl 16) or readUnsignedShort()

    // Capital letters and digits take less room in a QR code than mixed-case text does.
    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    private fun toBase32(bytes: ByteArray): String =
        buildString {
            var buffer = 0
            var bits = 0
            for (byte in bytes) {
                buffer = ((buffer shl 8) or (byte.toInt() and 0xFF)) and 0xFFFF
                bits += 8
                while (bits >= 5) {
                    bits -= 5
                    append(BASE32[(buffer shr bits) and 31])
                }
            }
            if (bits > 0) append(BASE32[(buffer shl (5 - bits)) and 31])
        }

    private fun fromBase32(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (char in text) {
            buffer = ((buffer shl 5) or BASE32.indexOf(char).also { require(it >= 0) }) and 0xFFFF
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write(buffer shr bits)
            }
        }
        return out.toByteArray()
    }

    // The same song often exists twice on YouTube Music (the song and its video), under different
    // ids. Fingerprints are made from the cleaned title and artist, so both versions match.

    fun songKey(
        title: String,
        artist: String,
    ): Int {
        val artistKey = normalize(artist)
        var name = title.replace(EXTRAS, " ")
        val dash = name.indexOf(" - ")
        if (dash > 0 && normalize(name.substring(0, dash)) == artistKey) name = name.substring(dash + 3)
        val titleKey = normalize(name).ifEmpty { title.trim().lowercase(Locale.ROOT) }
        return fingerprint("$titleKey|$artistKey")
    }

    fun genreKey(name: String): Int = fingerprint(name.lowercase(Locale.ROOT))

    fun artistKey(name: String): Int = fingerprint(normalize(name).ifEmpty { name.trim().lowercase(Locale.ROOT) })

    /** "(Official Video)", "[Lyrics]", "(feat. X)" and the like; "(Live)" or "(Remix)" is another song. */
    private val EXTRAS =
        Regex(
            "[(\\[][^)\\]]*\\b(official|video|audio|lyrics?|visualizer|visualiser|feat|ft|prod|klip|clip|hd|4k|explicit)\\b[^)\\]]*[)\\]]",
            RegexOption.IGNORE_CASE,
        )

    private fun normalize(text: String): String =
        Normalizer
            .normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace("ı", "i")
            .filter { it.isLetterOrDigit() }

    private fun fingerprint(text: String): Int {
        val hash = MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        return ((hash[0].toInt() and 0xFF) shl 16) or ((hash[1].toInt() and 0xFF) shl 8) or (hash[2].toInt() and 0xFF)
    }
}
