/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.blend

/**
 * Collects the QR codes a friend's phone shows in turn, in whatever order the camera catches
 * them. The first one is all it takes to make the playlist; the others only bring the photo.
 */
class TasteScan {
    private var code: String? = null
    private var profile: TasteProfile? = null
    private val photos = HashMap<Int, Array<ByteArray?>>()

    fun add(text: String) {
        val part = TasteCode.photoPart(text)
        if (part != null) {
            photos.getOrPut(part.hash) { arrayOfNulls(part.count) }.let { if (part.index < it.size) it[part.index] = part.bytes }
            return
        }
        // Anything else is kept as well: the page explains that it isn't a taste code.
        val found = TasteCode.parse(text)
        if (found != null || profile == null) {
            code = text
            profile = found
        }
    }

    /** What was read so far, with the photo if it is complete; null before the first code. */
    val text: String?
        get() {
            val found = profile ?: return code
            val photo = photo() ?: return code
            return TasteCode.link(found.copy(avatar = photo))
        }

    val isComplete: Boolean
        get() = code != null && (profile?.avatar?.let { it.isComplete || photo() != null } ?: true)

    private fun photo(): TasteAvatar? {
        val hash = profile?.avatar?.photoHash ?: return null
        val parts = photos[hash]?.filterNotNull()?.takeIf { it.size == photos.getValue(hash).size } ?: return null
        return TasteAvatar.ofPhoto(parts.fold(ByteArray(0), ByteArray::plus)).takeIf { it.photoHash == hash }
    }
}
