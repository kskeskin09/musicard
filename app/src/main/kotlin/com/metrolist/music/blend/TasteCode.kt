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
import kotlin.math.roundToInt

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
    val avatar: TasteAvatar? = null,
)

/**
 * Turns a [TasteProfile] into a short text and back. It has to fit in a QR code that another
 * phone can read from a screen, so it is packed by hand: about 370 bytes for a full profile. The
 * limits below are what keeps the squares of the QR code large enough for a camera.
 *
 * A profile picture that is a link travels inside the code. A photo from the phone doesn't fit
 * there: on screen it is split over a few more QR codes shown in turn with the first
 * ([qrTexts], put together by [TasteScan]), and in a sent link it follows the code after a dot.
 */
object TasteCode {
    const val MAX_SONG_IDS = 12
    const val MAX_SONGS = 45
    const val MAX_ARTISTS = 30
    const val MAX_GENRES = 6
    private const val VERSION = 1
    private const val MAX_NAME_BYTES = 40
    private const val MAX_LINK_BYTES = 80
    private const val PHOTO_PART_BYTES = 370
    private const val PHOTO_PART = "MUSICARD:"
    private const val AVATAR_NONE = 0
    private const val AVATAR_GOOGLE = 1
    private const val AVATAR_LINK = 2
    private const val AVATAR_PHOTO = 3
    private const val WEB_LINK = "https://kskeskin09.github.io/musicard/b#" // docs/b.html

    const val APP_SCHEME = "musicard"
    const val APP_HOST = "blend"

    /** The code with the photo, if there is one, behind it. */
    fun full(profile: TasteProfile): String = encode(profile) + profile.avatar?.photo?.let { ".$it" }.orEmpty()

    fun link(profile: TasteProfile): String = WEB_LINK + full(profile)

    /** What the QR codes say, to be shown in turn; just one unless a photo has to come along. */
    fun qrTexts(profile: TasteProfile): List<String> {
        val photo = profile.avatar?.photo?.let(TasteAvatar::photoBytes) ?: return listOf(WEB_LINK + encode(profile))
        val parts = photo.toList().chunked(PHOTO_PART_BYTES)
        val hash = checksum(photo)
        return listOf(WEB_LINK + encode(profile)) +
            parts.mapIndexed { index, part ->
                val body = hash + byteArrayOf(index.toByte(), parts.size.toByte()) + part.toByteArray()
                PHOTO_PART + toBase32(body + checksum(body))
            }
    }

    internal class PhotoPart(
        val hash: Int,
        val index: Int,
        val count: Int,
        val bytes: ByteArray,
    )

    internal fun photoPart(text: String): PhotoPart? =
        runCatching {
            if (!text.startsWith(PHOTO_PART)) return null
            val body = checked(text.removePrefix(PHOTO_PART)) ?: return null
            PhotoPart(short(body), body[2].toInt(), body[3].toInt(), body.copyOfRange(4, body.size))
                .takeIf { it.index in 0 until it.count }
        }.getOrNull()

    /** Finds the code in a scanned or pasted text: a web link, an app link, or the bare code. */
    fun parse(text: String): TasteProfile? {
        val trimmed = text.trim()
        val found = LINK.find(trimmed) ?: BARE.matchEntire(trimmed) ?: return null
        val profile = decode(found.groupValues[1]) ?: return null
        val photo = found.groupValues[2].ifEmpty { null } ?: return profile
        val hash = profile.avatar?.photoHash ?: return profile
        val bytes = TasteAvatar.photoBytes(photo) ?: return profile
        return if (short(checksum(bytes)) == hash) profile.copy(avatar = profile.avatar.copy(photo = photo)) else profile
    }

    private const val CODE = "([A-Z2-7]+)(?:\\.([A-Za-z0-9_-]+))?"
    private val LINK = Regex("(?:/musicard/b(?:\\.html)?#|$APP_SCHEME://$APP_HOST\\?c=)$CODE")
    private val BARE = Regex(CODE)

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
            writeAvatar(profile.avatar)
        }
        val body = bytes.toByteArray()
        return toBase32(body + checksum(body))
    }

    fun decode(code: String): TasteProfile? =
        runCatching {
            val body = checked(code) ?: return null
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
                    // Codes from before there were pictures end here.
                    avatar = if (available() > 0) readAvatar() else null,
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

    /** The bytes of [code] without their checksum, or null when it doesn't fit them. */
    private fun checked(code: String): ByteArray? {
        val all = fromBase32(code)
        val body = all.copyOf(all.size - 2)
        return body.takeIf { checksum(it).contentEquals(all.copyOfRange(it.size, all.size)) }
    }

    private fun short(bytes: ByteArray): Int = ((bytes[0].toInt() and 0xFF) shl 8) or (bytes[1].toInt() and 0xFF)

    internal fun photoHash(photo: ByteArray): Int = short(checksum(photo))

    // Google's picture addresses are long, but most of them is always the same.
    private val GOOGLE_HOSTS = listOf("yt3.ggpht.com", "yt3.googleusercontent.com", "lh3.googleusercontent.com")
    private val GOOGLE_FOLDERS = listOf("", "ytc/", "a/", "a-/")
    private val GOOGLE_PICTURE =
        Regex("https://(${GOOGLE_HOSTS.joinToString("|") { Regex.escape(it) }})/(ytc/|a/|a-/|)([A-Za-z0-9_-]{8,120})(?:=[^/]*)?")
    private const val BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /** Whether a picture's address is short enough to travel in the code. */
    fun fitsAsLink(
        url: String,
        cropped: Boolean,
    ): Boolean = (!cropped && GOOGLE_PICTURE.matches(url)) || (url.startsWith("https://") && url.toByteArray().size <= MAX_LINK_BYTES)

    private fun DataOutputStream.writeAvatar(avatar: TasteAvatar?) {
        val url = avatar?.url
        val google = url?.takeIf { !avatar.isCropped }?.let(GOOGLE_PICTURE::matchEntire)
        when {
            google != null -> {
                val (host, folder, name) = google.destructured
                writeByte(AVATAR_GOOGLE)
                writeByte(GOOGLE_HOSTS.indexOf(host) * 16 + GOOGLE_FOLDERS.indexOf(folder))
                writeByte(name.length)
                // Six bits for each of the 64 possible characters.
                name.chunked(4).forEach { four ->
                    val bits = four.padEnd(4, 'A').fold(0) { all, char -> (all shl 6) or BASE64.indexOf(char) }
                    writeKey(bits)
                }
            }

            url != null && fitsAsLink(url, avatar.isCropped) -> {
                writeByte(AVATAR_LINK)
                val bytes = url.toByteArray()
                writeByte(bytes.size)
                write(bytes)
                writeByte(((avatar.zoom - 1f) * 100).roundToInt())
                writeByte((avatar.offsetX * 100).roundToInt())
                writeByte((avatar.offsetY * 100).roundToInt())
            }

            avatar?.photoHash != null -> {
                writeByte(AVATAR_PHOTO)
                writeShort(avatar.photoHash)
            }

            else -> writeByte(AVATAR_NONE)
        }
    }

    private fun DataInputStream.readAvatar(): TasteAvatar? =
        when (readUnsignedByte()) {
            AVATAR_GOOGLE -> {
                val place = readUnsignedByte()
                val length = readUnsignedByte()
                val name =
                    buildString {
                        repeat((length + 3) / 4) {
                            val bits = readKey()
                            for (shift in 18 downTo 0 step 6) append(BASE64[(bits shr shift) and 63])
                        }
                    }.take(length)
                TasteAvatar(url = "https://${GOOGLE_HOSTS[place / 16]}/${GOOGLE_FOLDERS[place % 16]}$name=s176-c")
            }

            AVATAR_LINK -> {
                val url = readText()
                val zoom = readUnsignedByte() / 100f + 1f
                TasteAvatar(url, zoom, readByte() / 100f, readByte() / 100f).takeIf { url.startsWith("https://") }
            }

            AVATAR_PHOTO -> TasteAvatar(photoHash = readUnsignedShort())

            else -> null
        }

    /** [name] as the code carries it: cut between letters when it is very long. */
    fun shortName(name: String): String {
        var cut = name
        while (cut.toByteArray().size > MAX_NAME_BYTES) cut = cut.substring(0, cut.offsetByCodePoints(cut.length, -1))
        return cut
    }

    private fun DataOutputStream.writeText(text: String) {
        val bytes = shortName(text).toByteArray()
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
