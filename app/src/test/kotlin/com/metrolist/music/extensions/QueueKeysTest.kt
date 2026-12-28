package com.metrolist.music.extensions

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [33])
class QueueKeysTest {
    private fun player(vararg ids: String) =
        ExoPlayer.Builder(ApplicationProvider.getApplicationContext<Context>()).build().apply {
            setMediaItems(ids.map { MediaItem.Builder().setMediaId(it).setUri(Uri.parse(it)).build() })
        }

    @Test
    fun `songs keep their keys in the second player`() {
        val first = player("a", "b", "a")
        val second = player("a", "b", "a").apply { seekTo(1, 0) }
        val before = first.getQueueWindows()
        val after = second.getQueueWindows()
        assertNotEquals(before.map { it.uid }, after.map { it.uid })
        assertEquals(before.map { it.uid }, after.map { matchQueueKeys(before, after)[it.uid] })
        first.release()
        second.release()
    }

    @Test
    fun `another queue gets no old keys`() {
        val first = player("a", "b")
        val second = player("c", "b")
        val before = first.getQueueWindows()
        val after = second.getQueueWindows()
        assertEquals(mapOf(after[1].uid to before[1].uid), matchQueueKeys(before, after))
        first.release()
        second.release()
    }
}
