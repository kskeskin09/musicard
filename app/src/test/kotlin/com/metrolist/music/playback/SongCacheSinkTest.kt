package com.metrolist.music.playback

import android.app.Application
import android.net.Uri
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [33])
class SongCacheSinkTest {
    @get:Rule val folder = TemporaryFolder()

    /** The next song stays half loaded until it plays, and tempo shuffle reads its start before that. */
    @Test
    fun theStartOfASongCanBeReadWhileTheRestIsStillToCome() {
        val database = StandaloneDatabaseProvider(ApplicationProvider.getApplicationContext())
        val cache = SimpleCache(folder.newFolder(), NoOpCacheEvictor(), database)
        val source =
            CacheDataSource
                .Factory()
                .setCache(cache)
                .setCacheWriteDataSinkFactory(songCacheSinkFactory(cache))
                .setUpstreamDataSourceFactory { ByteArrayDataSource(ByteArray(4_000_000)) }
                .createDataSource()
        source.open(
            DataSpec
                .Builder()
                .setUri(Uri.parse("song"))
                .setKey("song")
                .setFlags(DataSpec.FLAG_ALLOW_CACHE_FRAGMENTATION) // as the player does
                .build(),
        )
        val buffer = ByteArray(64 * 1024)
        var loaded = 0
        while (loaded < 2_000_000) loaded += source.read(buffer, 0, buffer.size)

        assertTrue(cache.isCached("song", 0, 1_000_000))
        source.close()
        cache.release()
    }
}
