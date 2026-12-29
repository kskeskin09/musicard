/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:Suppress("DEPRECATION")

package com.metrolist.music.playback

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.database.SQLException
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import com.metrolist.music.playback.audio.VolumeNormalizationAudioProcessor
import com.metrolist.music.utils.safeDataStoreEdit
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.datastore.preferences.core.Preferences
import androidx.core.app.ServiceCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.FlagSet
import androidx.media3.common.Player
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.MoreExecutors
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.lastfm.LastFM
import com.metrolist.music.MainActivity
import com.metrolist.music.R
import com.metrolist.music.constants.AddToPlaylistPosition
import com.metrolist.music.constants.AddToPlaylistPositionKey
import com.metrolist.music.constants.AndroidAutoTargetPlaylistKey
import com.metrolist.music.constants.AudioNormalizationKey
import com.metrolist.music.constants.AudioOffload
import com.metrolist.music.constants.AudioQualityKey
import com.metrolist.music.constants.AudioTrackPlaybackParamsKey
import com.metrolist.music.constants.AutoDownloadOnLikeKey
import com.metrolist.music.constants.AutoLoadMoreKey
import com.metrolist.music.constants.AutoSkipNextOnErrorKey
import com.metrolist.music.constants.AutoplayKey
import com.metrolist.music.constants.CrossfadeDurationKey
import com.metrolist.music.constants.CrossfadeEnabledKey
import com.metrolist.music.constants.CrossfadeGaplessKey
import com.metrolist.music.constants.DisableLoadMoreWhenRepeatAllKey
import com.metrolist.music.constants.DiscordActivityNameKey
import com.metrolist.music.constants.DiscordActivityTypeKey
import com.metrolist.music.constants.DiscordAdvancedModeKey
import com.metrolist.music.constants.DiscordButton1EnabledKey
import com.metrolist.music.constants.DiscordButton1LabelKey
import com.metrolist.music.constants.DiscordButton1UrlKey
import com.metrolist.music.constants.DiscordButton2EnabledKey
import com.metrolist.music.constants.DiscordButton2LabelKey
import com.metrolist.music.constants.DiscordButton2UrlKey
import com.metrolist.music.constants.DiscordDetailsTemplateKey
import com.metrolist.music.constants.DiscordStateTemplateKey
import com.metrolist.music.constants.DiscordUserStatusKey
import com.metrolist.music.constants.EnableDiscordRPCKey
import com.metrolist.music.discord.DiscordActivity
import com.metrolist.music.discord.DiscordDefaults
import com.metrolist.music.discord.DiscordRpcManager
import com.metrolist.music.discord.DiscordActivityBuilder
import com.metrolist.music.discord.DiscordTemplateRenderer
import com.metrolist.music.discord.PresenceStatus
import com.metrolist.music.constants.EnableLastFMScrobblingKey
import com.metrolist.music.constants.EnableSongCacheKey
import com.metrolist.music.constants.HideExplicitKey
import com.metrolist.music.constants.HideVideoSongsKey
import com.metrolist.music.constants.LastFMUseNowPlaying
import com.metrolist.music.constants.MediaSessionConstants
import com.metrolist.music.constants.NotificationButton
import com.metrolist.music.constants.NotificationButtons
import com.metrolist.music.constants.NotificationButtonsKey
import com.metrolist.music.constants.MediaSessionConstants.CommandAddToTargetPlaylist
import com.metrolist.music.constants.MediaSessionConstants.CommandToggleLike
import com.metrolist.music.constants.MediaSessionConstants.CommandToggleRepeatMode
import com.metrolist.music.constants.MediaSessionConstants.CommandToggleShuffle
import com.metrolist.music.constants.MediaSessionConstants.CommandToggleStartRadio
import com.metrolist.music.constants.PauseListenHistoryKey
import com.metrolist.music.constants.PauseOnMute
import com.metrolist.music.constants.PersistentQueueKey
import com.metrolist.music.constants.PersistentShuffleAcrossQueuesKey
import com.metrolist.music.constants.PlayerVolumeKey
import com.metrolist.music.constants.PreventDuplicateTracksInQueueKey
import com.metrolist.music.constants.RememberShuffleAndRepeatKey
import com.metrolist.music.constants.RepeatModeKey
import com.metrolist.music.constants.ResumeOnBluetoothConnectKey
import com.metrolist.music.constants.ScrobbleDelayPercentKey
import com.metrolist.music.constants.ScrobbleDelaySecondsKey
import com.metrolist.music.constants.ScrobbleMinSongDurationKey
import com.metrolist.music.constants.ShowLyricsKey
import com.metrolist.music.constants.ShuffleModeKey
import com.metrolist.music.constants.TEMPO_SHUFFLE_AHEAD_DEFAULT
import com.metrolist.music.constants.TempoShuffleAheadKey
import com.metrolist.music.constants.TempoShuffleKey
import com.metrolist.music.constants.TempoShuffleMobileDataKey
import com.metrolist.music.constants.ShufflePlaylistFirstKey
import com.metrolist.music.constants.SimilarContent
import com.metrolist.music.constants.SkipSilenceInstantKey
import com.metrolist.music.constants.SkipSilenceKey
import com.metrolist.music.constants.StopMusicOnTaskClearKey
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.Event
import com.metrolist.music.db.entities.FormatEntity
import com.metrolist.music.db.entities.LyricsEntity
import com.metrolist.music.db.entities.PlaylistEntity
import com.metrolist.music.db.entities.RelatedSongMap
import com.metrolist.music.db.entities.Song
import com.metrolist.music.di.DownloadCache
import com.metrolist.music.di.PlayerCache
import com.metrolist.music.eq.EqualizerService
import com.metrolist.music.eq.audio.CustomEqualizerAudioProcessor
import com.metrolist.music.eq.data.EQProfileRepository
import com.metrolist.music.extensions.SilentHandler
import com.metrolist.music.extensions.collect
import com.metrolist.music.extensions.collectLatest
import com.metrolist.music.extensions.currentMetadata
import com.metrolist.music.extensions.findNextMediaItemById
import com.metrolist.music.extensions.mediaItems
import com.metrolist.music.extensions.metadata
import com.metrolist.music.extensions.setOffloadEnabled
import com.metrolist.music.extensions.toEnum
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.extensions.toPersistQueue
import com.metrolist.music.extensions.toQueue
import com.metrolist.music.lyrics.LyricsHelper
import com.metrolist.music.models.PersistPlayerState
import com.metrolist.music.models.PersistQueue
import com.metrolist.music.models.toMediaMetadata
import com.metrolist.music.playback.alarm.MusicAlarmScheduler
import com.metrolist.music.playback.alarm.MusicAlarmStore
import com.metrolist.music.playback.audio.AudioTrackLead
import com.metrolist.music.playback.audio.SilenceDetectorAudioProcessor
import com.metrolist.music.playback.dj.BassCut
import com.metrolist.music.playback.dj.BassCutAudioProcessor
import com.metrolist.music.playback.dj.ChangePlan
import com.metrolist.music.playback.dj.DjTransition
import com.metrolist.music.playback.dj.JoinedPiecesDataSource
import com.metrolist.music.playback.dj.NextChange
import com.metrolist.music.playback.dj.SongBeatReader
import com.metrolist.music.playback.dj.SongTempos
import com.metrolist.music.playback.dj.TempoShuffler
import com.metrolist.music.playback.karaoke.Karaoke
import com.metrolist.music.playback.karaoke.KaraokeAudioProcessor
import com.metrolist.music.playback.karaoke.KaraokeModel
import com.metrolist.music.playback.karaoke.KaraokePreparer
import com.metrolist.music.playback.karaoke.SongDecoder
import com.metrolist.music.playback.queues.EmptyQueue
import com.metrolist.music.playback.sponsorblock.observeSponsorBlockSkipping
import com.metrolist.music.utils.aiblock.AiArtistBlocklist
import com.metrolist.music.playback.queues.ListQueue
import com.metrolist.music.playback.queues.Queue
import com.metrolist.music.playback.queues.YouTubeQueue
import com.metrolist.music.playback.queues.YouTubePlaylistQueue
import com.metrolist.music.playback.queues.filterExplicit
import com.metrolist.music.playback.queues.filterVideoSongs
import com.metrolist.music.constants.DEFAULT_KARAOKE_AHEAD_COUNT
import com.metrolist.music.constants.KaraokeAheadCountKey
import com.metrolist.music.constants.KaraokeAheadKey
import com.metrolist.music.constants.KaraokeMethod
import com.metrolist.music.constants.KaraokeMethodKey
import com.metrolist.music.constants.KaraokeVocalLevelKey
import com.metrolist.music.constants.MAX_KARAOKE_AHEAD_COUNT
import com.metrolist.music.constants.LoudnessLevel
import com.metrolist.music.constants.LoudnessLevelKey
import com.metrolist.music.utils.CoilBitmapLoader
import com.metrolist.music.utils.NetworkConnectivityObserver
import com.metrolist.music.utils.ScrobbleManager
import com.metrolist.music.utils.SyncUtils
import com.metrolist.music.utils.getArtistSeparator
import com.metrolist.music.utils.joinToArtistString
import com.metrolist.music.utils.InnerTubeXPlayer
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.get
import com.metrolist.music.utils.reportException
import com.metrolist.music.widget.MetrolistWidgetManager
import com.metrolist.music.widget.MusicWidgetReceiver
import com.metrolist.music.widget.PlaylistWidgetReceiver
import com.metrolist.music.widget.TurntableWidgetReceiver
import com.metrolist.music.ui.utils.resize
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import kotlin.math.abs
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.random.Random
import java.util.Collections

private const val INSTANT_SILENCE_SKIP_STEP_MS = 15_000L
private const val INSTANT_SILENCE_SKIP_SETTLE_MS = 350L
private const val LYRICS_PREFETCH_DELAY_MS = 4_000L

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener,
    PlaybackStatsListener.Callback {
    @Inject
    @com.metrolist.music.di.ApplicationScope
    lateinit var applicationScope: CoroutineScope

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var lyricsHelper: LyricsHelper

    @Inject
    lateinit var songGenreTagger: com.metrolist.music.genre.SongGenreTagger

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    lateinit var equalizerService: EqualizerService

    @Inject
    lateinit var eqProfileRepository: EQProfileRepository

    @Inject
    lateinit var widgetManager: MetrolistWidgetManager

    @Inject
    lateinit var listenTogetherManager: com.metrolist.music.listentogether.ListenTogetherManager

    private lateinit var audioManager: AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var lastAudioFocusState = AudioManager.AUDIOFOCUS_NONE
    private var wasPlayingBeforeAudioFocusLoss = false
    private var hasAudioFocus = false
    private var reentrantFocusGain = false
    private var wasPlayingBeforeVolumeMute = false
    private var isPausedByVolumeMute = false

    private var crossfadeEnabled = false
    private var crossfadeDuration = 5000f
    private var crossfadeGapless = true
    private var crossfadeMessage: PlayerMessage? = null

    private var djJob: Job? = null
    private var djGlideJob: Job? = null
    private var djSpeed: DjSpeed? = null

    private val _nextChange = MutableStateFlow<NextChange?>(null)

    /** How the playing song will go over to the next one; null while tempo shuffle isn't at work. */
    val nextChange = _nextChange.asStateFlow()

    private var djDropReason: NextChange.Reason? = null
    private val _missedBlend = MutableStateFlow<NextChange.Reason?>(null)

    /** Why the playing song started without a blend although tempo shuffle was on. */
    val missedBlend = _missedBlend.asStateFlow()

    /** How long the next song takes to be heard after it is told to play, learned as songs change. */
    private var djStartLatencyMs = 60.0

    private val songBeatReader by lazy {
        SongBeatReader(
            CacheDataSource
                .Factory()
                .setCache(downloadCache)
                .setCacheWriteDataSinkFactory(null)
                .setUpstreamDataSourceFactory(
                    CacheDataSource
                        .Factory()
                        .setCache(playerCache)
                        .setCacheWriteDataSinkFactory(null),
                ),
            // Loaded parts aren't stored: while this writes, the player could not store the song.
            createDataSourceFactory(VolumeNormalizationAudioProcessor(), stores = false) { null }.let { pieces ->
                DataSource.Factory { JoinedPiecesDataSource(pieces.createDataSource()) }
            },
            ExtractorsFactory { arrayOf(MatroskaExtractor(), FragmentedMp4Extractor(), Mp4Extractor()) },
            songTempos,
        )
    }

    private val songTempos by lazy { SongTempos(filesDir.resolve(SONG_TEMPOS_FILE)) }

    /** Not counted as stream traffic, which tells whether the playing song still loads. */
    private val lightSourceFactory by lazy { createHttpDataSourceFactory(listener = null) }

    private val _tempoShuffle = MutableStateFlow(false)

    /** Only means something while shuffle is on. */
    val tempoShuffle = _tempoShuffle.asStateFlow()

    /** Songs added with "Play next" that haven't played yet; tempo shuffle leaves them in place. */
    private val pinnedNextIds = HashSet<String>()

    /** Off until the setting has been read, so nothing is loaded against it. */
    @Volatile
    private var tempoOnMobileData = false
    private var tempoSongsAhead = TEMPO_SHUFFLE_AHEAD_DEFAULT

    private val tempoShuffler by lazy {
        TempoShuffler(
            scope = scope,
            player = { player },
            beats = songBeatReader,
            tempos = songTempos,
            loadStart = ::loadLightSongStart,
            songsAhead = { tempoSongsAhead },
            mayFetch = ::mayLoadForTempo,
            isPinned = { it in pinnedNextIds },
            isSuggestion = { cachedShufflePlaylistFirst && it in automixSongIds },
        )
    }

    /**
     * Asked from the playback thread. Tempo shuffle needs the end of the playing song and the start
     * of the next one early, so both are loaded at once then, unless it must spare mobile data.
     */
    private fun mustLoadSparingly(): Boolean =
        connectivityManager.isActiveNetworkMetered && !(_tempoShuffle.value && tempoOnMobileData)

    private fun mayLoadForTempo(): Boolean =
        isNetworkConnected.value && !stallTracker.isStallingRepeatedly() &&
            (tempoOnMobileData || !connectivityManager.isActiveNetworkMetered)

    private val isTempoShuffling: Boolean
        get() = _tempoShuffle.value && player.shuffleModeEnabled && listenTogetherManager.roomState.value == null

    /** Off, shuffle, tempo shuffle, and off again. */
    fun cycleShuffleMode() {
        when {
            !player.shuffleModeEnabled -> player.shuffleModeEnabled = true
            !_tempoShuffle.value -> {
                setTempoShuffle(true)
                Toast.makeText(this, R.string.tempo_shuffle_on, Toast.LENGTH_SHORT).show()
            }
            else -> player.shuffleModeEnabled = false
        }
    }

    private fun setTempoShuffle(enabled: Boolean) {
        if (_tempoShuffle.value == enabled) return
        _tempoShuffle.value = enabled
        if (isTempoShuffling) tempoShuffler.start() else tempoShuffler.stop()
        scheduleCrossfade()
        updateNotification()
        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            scope.launch { safeDataStoreEdit { it[TempoShuffleKey] = enabled } }
        }
    }

    /** The tempo and pitch the user chose. The player's own differ for a moment during a DJ transition. */
    val userPlaybackParameters: PlaybackParameters
        get() = djSpeed?.takeIf { it.isInCharge }?.base ?: player.playbackParameters

    @Volatile private var karaokeUsesAi = false

    /** How many upcoming songs to separate even while karaoke is off; 0 when that is switched off. */
    private val karaokeAhead = MutableStateFlow(0)

    /** Whether anything was played since the service started. A queue that was only restored isn't worth the battery. */
    private val hasPlayed = MutableStateFlow(false)

    private val karaokePreparerDelegate =
        lazy {
            KaraokePreparer(
                context = this,
                decoder =
                    SongDecoder(
                        createDataSourceFactory(VolumeNormalizationAudioProcessor()) { null },
                        ExtractorsFactory { arrayOf(MatroskaExtractor(), FragmentedMp4Extractor(), Mp4Extractor()) },
                    ),
                position = { withContext(Dispatchers.Main) { player.currentPosition } },
                nextSongs = {
                    val ahead = karaokeAhead.value.takeUnless { it > 0 && isSavingBattery() } ?: 0
                    // While karaoke is on, the next song is always made ready.
                    val count = if (Karaoke.isOn.value) maxOf(1, ahead) else ahead
                    withContext(Dispatchers.Main) {
                        upcomingQueueMetadata(count).filterNot { it.isEpisode }.map { it.id }
                    }
                },
            )
        }
    private val karaokePreparer by karaokePreparerDelegate

    private val secondaryPlayerListener =
        object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Timber.tag(TAG).e(error, "Secondary player error")
                secondaryPlayer?.let { failedPlayer ->
                    failedPlayer.removeListener(this)
                    failedPlayer.stop()
                    failedPlayer.clearMediaItems()
                    releaseExoPlayer(failedPlayer)
                }
                secondaryPlayer = null
            }
        }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val binder = MusicBinder()

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    private lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val waitingForNetworkConnection = MutableStateFlow(false)
    private val isNetworkConnected = MutableStateFlow(false)
    val currentStreamClient = MutableStateFlow<String?>(null)

    private lateinit var audioQuality: com.metrolist.music.constants.AudioQuality

    private var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null

    // Ids of the suggested songs that come after the list itself ran out. Songs the user adds
    // while the list plays are not in here: they still count as playing from the list.
    private val automixSongIds = HashSet<String>()

    /** The list's name, or "<name> Mix" while one of the songs suggested after its end is playing. */
    val displayQueueTitle: String?
        get() {
            val title = queueTitle?.takeIf { it.isNotBlank() } ?: return queueTitle
            // A song radio is a mix from its first song on, also when more suggestions follow it.
            if (title.endsWith(getString(R.string.queue_radio_title, ""))) return title
            return if (player.currentMediaItem?.mediaId in automixSongIds) getString(R.string.queue_mix_title, title) else title
        }

    /** "<song> Radio Mix" when [queue] is the radio of one song, else null. */
    private fun radioTitle(
        queue: Queue,
        items: List<MediaItem> = emptyList(),
    ): String? {
        val songId = queue.radioSongId ?: return null
        if (queue.preloadItem?.isEpisode == true) return null
        val song = queue.preloadItem ?: items.firstOrNull { it.mediaId == songId }?.metadata ?: return null
        return getString(R.string.queue_radio_title, song.title)
    }

    /** Remembers which of [items], just fetched from [queue], are suggestions and not the list's own songs. */
    private fun markSuggestions(
        queue: Queue,
        items: List<MediaItem>,
    ) {
        items.forEach { if (it.mediaId in queue.suggestedSongIds) automixSongIds.add(it.mediaId) }
    }

    val currentMediaMetadata = MutableStateFlow<com.metrolist.music.models.MediaMetadata?>(null)

    /** Bumped when the queue order changes, so what is fetched ahead follows the new upcoming songs. */
    private val lyricsPrefetchQueueVersion = MutableStateFlow(0)

    /** The next [count] songs that will play after the current one, in play order (shuffle aware). */
    private fun upcomingQueueMetadata(count: Int): List<com.metrolist.music.models.MediaMetadata> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val current = player.currentMediaItemIndex
        val repeatMode = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
        val result = mutableListOf<com.metrolist.music.models.MediaMetadata>()
        val seen = mutableSetOf<String>()
        var index = current
        val window = Timeline.Window()
        while (result.size < count) {
            index = timeline.getNextWindowIndex(index, repeatMode, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET || index == current) break
            val metadata = timeline.getWindow(index, window).mediaItem.metadata ?: continue
            if (seen.add(metadata.id)) result.add(metadata)
        }
        return result
    }
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.id)
            }.stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    lateinit var playerVolume: MutableStateFlow<Float>
    val isMuted = MutableStateFlow(false)
    private val sleepTimerVolumeMultiplier = MutableStateFlow(1f)
    private val audioFocusVolumeMultiplier = MutableStateFlow(1f)

    fun toggleMute() {
        val newMutedState = !isMuted.value
        isMuted.value = newMutedState
        applyEffectiveVolume()
    }

    fun setMuted(muted: Boolean) {
        isMuted.value = muted
        applyEffectiveVolume()
    }

    private fun calculateEffectiveVolume(
        volume: Float = playerVolume.value,
        muted: Boolean = isMuted.value,
        sleepTimerMultiplier: Float = sleepTimerVolumeMultiplier.value,
        focusMultiplier: Float = audioFocusVolumeMultiplier.value,
    ): Float {
        if (muted) return 0f
        return (volume * sleepTimerMultiplier * focusMultiplier).coerceIn(0f, 1f)
    }

    private fun applyEffectiveVolume() {
        if (!::player.isInitialized || isCrossfading) return
        player.volume = calculateEffectiveVolume()
    }

    var sleepTimer: SleepTimer? = null

    @Inject
    @PlayerCache
    lateinit var playerCache: Cache

    @Inject
    @DownloadCache
    lateinit var downloadCache: Cache

    lateinit var player: ExoPlayer
        private set
    private var secondaryPlayer: ExoPlayer? = null
    private var fadingPlayer: ExoPlayer? = null
    private var isCrossfading = false
    private var crossfadeJob: Job? = null
    private var taskCleared = false
    private var lastSavedPlayerState: PersistPlayerState? = null
    private var mediaSession: MediaLibrarySession? = null
    private var controllerFuture: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null

    private val playerInitialized = MutableStateFlow(false)
    val isPlayerReady: kotlinx.coroutines.flow.StateFlow<Boolean> = playerInitialized.asStateFlow()

    // Single batch-read of all DataStore preferences needed during onCreate().
    // Populated once at the very top of onCreate() to replace 15+ individual
    // runBlocking reads that were each blocking the main thread.
    @Volatile
    private var startupPrefs: Preferences? = null

    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow = _playerFlow.asStateFlow()

    private val playerSilenceProcessors = HashMap<Player, SilenceDetectorAudioProcessor>()

    private val instantSilenceSkipEnabled = MutableStateFlow(false)

    private var isAudioEffectSessionOpened = false
    private var openedAudioEffectSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private val historyReporters = HashMap<Player, YouTubeHistoryReporter>()
    private val playerNormalizationProcessors = HashMap<Player, VolumeNormalizationAudioProcessor>()
    private val playerBassCutProcessors = HashMap<Player, BassCutAudioProcessor>()
    private val playerEqualizerProcessors = HashMap<Player, CustomEqualizerAudioProcessor>()

    private var loudnessSetupJob: Job? = null
    private var loudnessSetupGeneration: Long = 0L

    @Volatile
    private var normalizationEnabledCached: Boolean = false

    @Volatile
    private var loudnessLevelCached: LoudnessLevel = LoudnessLevel.BALANCED

    private var cachedNormalizationMediaId: String? = null
    private var cachedNormalizationGainMb: Int? = null
    private var cachedNormalizationEnabled: Boolean = false

    @Volatile private var discordRpcEnabled = false
    @Volatile private var lastDiscordReconnectAttemptAtMs: Long = 0L
    @Volatile private var discordIntentionalDisconnect = false
    @Volatile private var isScreenOff = false
    private val screenOffHandler = Handler(Looper.getMainLooper())

    // The early startForeground() placeholder ("Music Player") must not outlive a start that
    // brings no playback (system media resumption, Bluetooth/Auto/Wear connecting, widget
    // refresh, opening the app with an empty queue); Media3 never removes it on its own.
    private val idleForegroundCheck = Runnable { dropForegroundIfIdle() }
    private val screenOffTimeout = Runnable {
        Timber.tag("DiscordSvc").i("screenOffTimeout: isPlaying=%s, isReady=%s",
            player.isPlaying, DiscordRpcManager.isReady())
        if (!player.isPlaying && DiscordRpcManager.isReady()) {
            Timber.tag("DiscordSvc").i("screenOffTimeout: disconnecting after long idle")
            discordIntentionalDisconnect = true
            DiscordRpcManager.disconnect()
        }
    }
    private val pauseTimeout = Runnable {
        Timber.tag("DiscordSvc").i("pauseTimeout: isPlaying=%s, isReady=%s",
            player.isPlaying, DiscordRpcManager.isReady())
        if (!player.isPlaying && DiscordRpcManager.isReady()) {
            Timber.tag("DiscordSvc").i("pauseTimeout: disconnecting after 1m paused")
            discordIntentionalDisconnect = true
            DiscordRpcManager.disconnect()
        }
    }
    private var lastPlaybackSpeed = 1.0f

    @Volatile
    private var latestMediaNotification: Notification? = null

    private var scrobbleManager: ScrobbleManager? = null

    val automixItems = MutableStateFlow<List<MediaItem>>(emptyList())

    private var consecutivePlaybackErr = 0
    private var retryJob: Job? = null
    private var retryCount = 0
    private var initialBufferRecoveryJob: Job? = null
    private var initialBufferRecoveryAttemptedMediaId: String? = null
    // True only when stopOnError() paused playback purely because of a network outage
    // (waitOnNetworkError exhausting its attempts). Lets triggerRetry() know it's safe —
    // and necessary — to explicitly resume playback once connectivity returns, rather than
    // leaving the player "prepared but paused" forever.
    private var pausedDueToNetworkError = false
    private var silenceSkipJob: Job? = null

    private var historyPaused = true

    // Cached preferences to avoid runBlocking DataStore reads in hot paths
    @Volatile
    private var cachedPersistentQueue = true
    @Volatile
    private var cachedAutoplay = true
    @Volatile
    private var cachedDisableLoadMoreWhenRepeatAll = false
    @Volatile
    private var cachedHideExplicit = false
    @Volatile
    private var cachedHideVideoSongs = false
    @Volatile
    private var cachedShufflePlaylistFirst = true
    @Volatile
    private var cachedAutoLoadMore = true

    // URL cache for stream URLs - class-level so it can be invalidated on errors
    private val songUrlCache = StreamUrlCache()

    private val stallTracker = StallTracker()

    // Bytes received for streams, to tell a slow connection from a dead stream.
    private val streamBytesReceived = java.util.concurrent.atomic.AtomicLong()
    private val streamTransferListener =
        object : TransferListener {
            override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

            override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit

            override fun onBytesTransferred(
                source: DataSource,
                dataSpec: DataSpec,
                isNetwork: Boolean,
                bytesTransferred: Int,
            ) {
                if (isNetwork) streamBytesReceived.addAndGet(bytesTransferred.toLong())
            }

            override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        }

    // Tracks mediaIds for which a recoverSong() coroutine is currently in flight.
    //
    // resolveDataSpec() (createDataSourceFactory()) calls recoverSong() on every
    // dataSpec/chunk resolution, not just once per song. For a song cached a long
    // time ago the cache index can be fragmented into many small CacheSpans
    // (interrupted downloads, LeastRecentlyUsedCacheEvictor reclaiming arbitrary
    // spans), so a single playback can re-resolve dozens or hundreds of times in a
    // very short window. Without this guard, every single resolve would launch its
    // own coroutine doing a Room read + a hop to Dispatchers.Main + a Room
    // transaction — all redundant, since they all converge on the same mediaId and
    // mostly no-op. If those launches outpace how fast they can drain (e.g. the
    // Main thread is busy with playback/UI work), dozens of them pile up in memory
    // at once, which is enough to blow past this app's heap limit on low-RAM
    // devices and surface as an OutOfMemoryError that looks like a leak.
    //
    // This set makes recoverSong() effectively a no-op while a call for the same
    // mediaId is already running, so at most one is ever in flight per song.
    private val recoveringSongs = Collections.synchronizedSet(mutableSetOf<String>())

    // Flag to bypass cache when quality changes - forces fresh stream fetch
    private val bypassCacheForQualityChange = mutableSetOf<String>()

    private var currentMediaIdRetryCount = mutableMapOf<String, Int>()
    private val MAX_RETRY_PER_SONG = 3
    private val RETRY_DELAY_MS = 1000L

    // Track failed songs to prevent infinite retry loops
    private val recentlyFailedSongs = mutableSetOf<String>()
    private var failedSongsClearJob: Job? = null

    var castConnectionHandler: CastConnectionHandler? = null
        private set

    private val screenStateReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        isScreenOff = true
                        stopWidgetUpdates()
                        Timber.tag("DiscordSvc").i("SCREEN_OFF: cancelling pause timeout, delaying disconnect 10m")
                        screenOffHandler.removeCallbacks(pauseTimeout)
                        screenOffHandler.postDelayed(screenOffTimeout, 600_000)
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        isScreenOff = false
                        if (::player.isInitialized && player.isPlaying) {
                            startWidgetUpdates()
                        }
                        Timber.tag("DiscordSvc").i("SCREEN_ON: removing disconnect delay")
                        screenOffHandler.removeCallbacks(screenOffTimeout)
                        screenOffHandler.removeCallbacks(pauseTimeout)
                        discordIntentionalDisconnect = false
                        syncDiscordState()
                    }
                }
            }
        }

    private val audioDeviceCallback =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                super.onAudioDevicesAdded(addedDevices)
                val hasBluetooth =
                    addedDevices?.any {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    } == true

                if (hasBluetooth) {
                    if (dataStore.get(ResumeOnBluetoothConnectKey, false)) {
                        if (player.playbackState == Player.STATE_READY && !player.isPlaying) {
                            player.play()
                        }
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        shutdownDeferred = kotlinx.coroutines.CompletableDeferred<Unit>()

        setListener(
            object : MediaSessionService.Listener {
                override fun onForegroundServiceStartNotAllowedException() {
                    handleForegroundServiceStartNotAllowed(null)
                }
            },
        )

        playerInitialized.value = false

        // Call startForeground() as early as possible to satisfy the
        // 5-second timeout imposed by Context.startForegroundService().
        // On some OEMs (e.g. MIUI), even a DataStore read can be slow
        // enough to miss the window, so we promote before any I/O.
        ensureForegroundChannelExists()
        if (!ensureStartedAsForegroundOrStop()) {
            return
        }

        // Read ALL startup preferences in one shot so that subsequent code
        // never calls dataStore.get() (which does runBlocking internally).
        // This consolidates ~15 main-thread-blocking DataStore reads into 1.
        startupPrefs = runBlocking(Dispatchers.IO) { dataStore.data.first() }
        historyPaused = startupPrefs!![PauseListenHistoryKey] ?: false
        notificationButtons = NotificationButtons.parse(startupPrefs!![NotificationButtonsKey])

        // 3. Connect the processor to the service
        // handled in createExoPlayer

        seedLoudnessCacheFromPrefs()
        songGenreTagger.start()

        val defaultMediaNotificationProvider =
            DefaultMediaNotificationProvider(
                this,
                { NOTIFICATION_ID },
                CHANNEL_ID,
                R.string.music_player,
            ).apply {
                setSmallIcon(R.drawable.small_icon)
            }

        setMediaNotificationProvider(
            object : MediaNotification.Provider {
                override fun createNotification(
                    mediaSession: MediaSession,
                    mediaButtonPreferences: ImmutableList<CommandButton>,
                    actionFactory: MediaNotification.ActionFactory,
                    onNotificationChangedCallback: MediaNotification.Provider.Callback,
                ): MediaNotification {
                    val trackingCallback =
                        MediaNotification.Provider.Callback { notification ->
                            if (taskCleared) return@Callback
                            latestMediaNotification = notification.notification
                            onNotificationChangedCallback.onNotificationChanged(notification)
                        }

                    return defaultMediaNotificationProvider
                        .createNotification(
                            mediaSession,
                            mediaButtonPreferences,
                            actionFactory,
                            trackingCallback,
                        ).also { mediaNotification ->
                            latestMediaNotification = mediaNotification.notification
                        }
                }

                override fun handleCustomCommand(
                    session: MediaSession,
                    action: String,
                    extras: Bundle,
                ): Boolean = defaultMediaNotificationProvider.handleCustomCommand(session, action, extras)

                override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
                    defaultMediaNotificationProvider.notificationChannelInfo
            },
        )
        player = createExoPlayer(prefs = startupPrefs!!)
        _playerFlow.value = player
        player.addListener(this@MusicService)
        sleepTimer =
            SleepTimer(scope, player) { multiplier ->
                sleepTimerVolumeMultiplier.value = multiplier
            }
        player.addListener(sleepTimer!!)

        playerInitialized.value = true
        Timber.tag(TAG).d("Player successfully initialized")

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        setupAudioFocusRequest()

        mediaLibrarySessionCallback.apply {
            service = this@MusicService
            toggleLike = ::toggleLike
            toggleStartRadio = ::toggleStartRadio
            cycleShuffle = ::cycleShuffleMode
            toggleLibrary = ::toggleLibrary
            addToTargetPlaylist = ::addToTargetPlaylist
        }
        mediaSession =
            MediaLibrarySession
                .Builder(this, player, mediaLibrarySessionCallback)
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setBitmapLoader(CoilBitmapLoader(this, scope))
                .build()
        player.repeatMode = startupPrefs!![RepeatModeKey] ?: REPEAT_MODE_OFF

        if (startupPrefs!![RememberShuffleAndRepeatKey] ?: true) {
            _tempoShuffle.value = startupPrefs!![ShuffleModeKey] == true && startupPrefs!![TempoShuffleKey] == true
            player.shuffleModeEnabled = startupPrefs!![ShuffleModeKey] ?: false
        }

        // Keep a connected controller so that notification works
        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture?.addListener({
            try {
                controllerFuture?.get()
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to initialize MediaController")
                controllerFuture = null
                stopSelf()
            }
        }, MoreExecutors.directExecutor())
        scheduleIdleForegroundCheck()

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        isScreenOff = getSystemService<PowerManager>()?.isInteractive == false
        val screenStateFilter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
        registerReceiver(screenStateReceiver, screenStateFilter)

        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)

        audioQuality = startupPrefs!![AudioQualityKey]?.let { value ->
            if (value == "VERY_HIGH") com.metrolist.music.constants.AudioQuality.HIGH
            else com.metrolist.music.constants.AudioQuality.entries.find { it.name == value }
        } ?: com.metrolist.music.constants.AudioQuality.AUTO
        playerVolume = MutableStateFlow((startupPrefs!![PlayerVolumeKey] ?: 1f).coerceIn(0f, 1f))

        initializeCast()

        // Collecting this flow activates the internal map that updates lyricsProviders in LyricsHelper
        lyricsHelper.preferred.collectLatest(scope) {}

        // 4. Watch for EQ profile changes
        scope.launch {
            eqProfileRepository.activeProfile.collect { profile ->
                if (profile != null) {
                    val result = equalizerService.applyProfile(profile)
                    if (result.isSuccess && player.playbackState == Player.STATE_READY && player.isPlaying) {
                        // Instant update: flush buffers and seek slightly to re-process audio
                        player.seekTo(player.currentPosition)
                    }
                } else {
                    equalizerService.disable()
                    if (player.playbackState == Player.STATE_READY && player.isPlaying) {
                        player.seekTo(player.currentPosition)
                    }
                }
            }
        }

        scope.launch {
            connectivityObserver.networkStatus.collect { isConnected ->
                isNetworkConnected.value = isConnected
                if (isConnected && waitingForNetworkConnection.value) {
                    triggerRetry()
                }
                if (isConnected && DiscordRpcManager.isReady()) {
                    Timber.tag("DiscordSvc").i("Network reconnected, syncing RPC")
                    syncDiscordState()
                }
            }
        }

        // Watch for audio quality setting changes
        var isFirstQualityEmit = true
        scope.launch {
            dataStore.data
                .map {
                    it[AudioQualityKey]?.let { value ->
                        if (value == "VERY_HIGH") com.metrolist.music.constants.AudioQuality.HIGH
                        else com.metrolist.music.constants.AudioQuality.entries.find { it.name == value }
                    } ?: com.metrolist.music.constants.AudioQuality.AUTO
                }.distinctUntilChanged()
                .collect { newQuality ->
                    val oldQuality = audioQuality
                    audioQuality = newQuality

                    if (isFirstQualityEmit) {
                        isFirstQualityEmit = false
                        Timber.tag(TAG).i("QUALITY INIT: $newQuality")
                        return@collect
                    }

                    Timber.tag(TAG).i("QUALITY CHANGED: $oldQuality -> $newQuality")

                    val mediaId = player.currentMediaItem?.mediaId ?: return@collect
                    val currentPosition = player.currentPosition
                    val wasPlaying = player.isPlaying
                    val currentIndex = player.currentMediaItemIndex

                    Timber.tag(TAG).i("RELOADING STREAM: $mediaId at position ${currentPosition}ms")

                    songUrlCache.invalidate(mediaId)

                    // CRITICAL: Clear caches synchronously to prevent format parsing errors
                    runBlocking(Dispatchers.IO) {
                        try {
                            playerCache.removeResource(mediaId)
                            downloadCache.removeResource(mediaId)
                            Timber.tag(TAG).d("Cleared player and download cache for $mediaId")
                        } catch (e: Exception) {
                            Timber.tag(TAG).e(e, "Failed to clear cache for $mediaId")
                        }
                    }

                    // Set bypass flag so resolver skips cache checks
                    bypassCacheForQualityChange.add(mediaId)
                    Timber.tag(TAG).d("Set bypass cache flag for $mediaId")

                    player.stop()
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()
                    if (wasPlaying) {
                        player.play()
                    }
                }
        }

        combine(
            playerVolume,
            isMuted,
            sleepTimerVolumeMultiplier,
            audioFocusVolumeMultiplier,
        ) { volume, muted, timerMultiplier, focusMultiplier ->
            calculateEffectiveVolume(
                volume = volume,
                muted = muted,
                sleepTimerMultiplier = timerMultiplier,
                focusMultiplier = focusMultiplier,
            )
        }.collectLatest(scope) {
            if (!isCrossfading) {
                player.volume = it
            }
        }

        playerVolume.debounce(1000).collect(scope) { volume ->
            safeDataStoreEdit { settings ->
                settings[PlayerVolumeKey] = volume
            }
        }

        dataStore.data
            .map { NotificationButtons.parse(it[NotificationButtonsKey]) }
            .distinctUntilChanged()
            .collect(scope) { buttons -> applyNotificationButtons(buttons) }

        currentSong.debounce(1000).collect(scope) { song ->
            updateNotification()
            updateWidgetUI(player.isPlaying)
        }

        combine(
            currentMediaMetadata.distinctUntilChangedBy { it?.id },
            dataStore.data.map { it[ShowLyricsKey] ?: false }.distinctUntilChanged(),
        ) { mediaMetadata, showLyrics ->
            mediaMetadata to showLyrics
        }.collectLatest(scope) { (mediaMetadata, showLyrics) ->
            if (showLyrics && mediaMetadata != null && database
                    .lyrics(mediaMetadata.id)
                    .first() == null
            ) {
                val lyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata)
                database.query {
                    upsert(
                        LyricsEntity(
                            id = mediaMetadata.id,
                            lyrics = lyricsWithProvider.lyrics,
                            provider = lyricsWithProvider.provider,
                        ),
                    )
                }
            }
        }

        // Fetch the lyrics of the next few songs in the queue ahead of time (Lyrics settings).
        combine(
            currentMediaMetadata.distinctUntilChangedBy { it?.id },
            lyricsPrefetchQueueVersion,
            dataStore.data
                .map { prefs ->
                    val enabled = prefs[com.metrolist.music.constants.PrefetchNextLyricsKey] ?: true
                    val count = (prefs[com.metrolist.music.constants.PrefetchNextLyricsCountKey]
                        ?: com.metrolist.music.constants.DEFAULT_PREFETCH_NEXT_LYRICS_COUNT)
                        .coerceIn(1, com.metrolist.music.constants.MAX_PREFETCH_NEXT_LYRICS_COUNT)
                    if (enabled) count else 0
                }.distinctUntilChanged(),
        ) { mediaMetadata, _, count ->
            mediaMetadata?.id to count
        }.collectLatest(scope) { (currentId, count) ->
            if (currentId == null || count <= 0) return@collectLatest
            // Let the current song's own lyrics load first, and don't fetch while the user is skipping.
            delay(LYRICS_PREFETCH_DELAY_MS)
            val upcoming = upcomingQueueMetadata(count)
            if (upcoming.isEmpty()) return@collectLatest
            withContext(Dispatchers.IO) {
                for (metadata in upcoming) {
                    if (!isActive) break
                    if (!connectivityObserver.isCurrentlyConnected()) break
                    if (isSavingBattery()) break
                    try {
                        if (database.lyrics(metadata.id).first() != null) continue
                        val fetched = lyricsHelper.getLyrics(metadata, cancelOtherJobs = false)
                        // Offline or timed out mid-fetch: don't store "not found" for a song that may have lyrics.
                        if (fetched.lyrics == LyricsEntity.LYRICS_NOT_FOUND && !connectivityObserver.isCurrentlyConnected()) break
                        database.query {
                            upsert(
                                LyricsEntity(
                                    id = metadata.id,
                                    lyrics = fetched.lyrics,
                                    provider = fetched.provider,
                                ),
                            )
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.tag("LyricsPrefetch").w(e, "Prefetch failed for ${metadata.id}")
                    }
                }
            }
        }

        dataStore.data
            .map { (it[SkipSilenceKey] ?: false) to (it[SkipSilenceInstantKey] ?: false) }
            .distinctUntilChanged()
            .collectLatest(scope) { (skipSilence, instantSkip) ->
                player.skipSilenceEnabled = skipSilence
                secondaryPlayer?.skipSilenceEnabled = skipSilence

                val enableInstant = skipSilence && instantSkip
                instantSilenceSkipEnabled.value = enableInstant

                playerSilenceProcessors.values.forEach { processor ->
                    processor.instantModeEnabled = enableInstant
                    if (!enableInstant) {
                        processor.resetTracking()
                    }
                }

                if (!enableInstant) {
                    silenceSkipJob?.cancel()
                }
            }

        combine(
            currentFormat,
            dataStore.data
                .map { it[AudioNormalizationKey] ?: false }
                .distinctUntilChanged(),
            dataStore.data
                .map { prefs -> prefs[LoudnessLevelKey].toEnum(LoudnessLevel.BALANCED) }
                .distinctUntilChanged(),
        ) { format, normalizeAudio, loudnessLevel ->
            Triple(format, normalizeAudio, loudnessLevel)
        }.collectLatest(scope) { (_, normalizeAudio, loudnessLevel) ->
            normalizationEnabledCached = normalizeAudio
            loudnessLevelCached = loudnessLevel
            setupAudioNormalization()
        }

        combine(
            dataStore.data.map { it[AudioOffload] ?: false },
            dataStore.data.map { it[CrossfadeEnabledKey] ?: false },
            _tempoShuffle,
            Karaoke.isOn,
        ) { offloadPref, crossfadeEnabled, tempoShuffle, karaokeOn ->
            // Force disable offload if songs are blended to prevent volume ramp issues.
            // Offloaded sound can't be changed by the app either, which karaoke needs.
            if (crossfadeEnabled || tempoShuffle || karaokeOn) false else offloadPref
        }.distinctUntilChanged()
            .collectLatest(scope) { useOffload ->
                player.setOffloadEnabled(useOffload)
                secondaryPlayer?.setOffloadEnabled(useOffload)
            }

        observeKaraoke()

        dataStore.data
            .map { (it[TempoShuffleMobileDataKey] ?: true) to (it[TempoShuffleAheadKey] ?: TEMPO_SHUFFLE_AHEAD_DEFAULT) }
            .distinctUntilChanged()
            .collectLatest(scope) { (allowed, songsAhead) ->
                tempoOnMobileData = allowed
                tempoSongsAhead = songsAhead
                if (isTempoShuffling) tempoShuffler.refresh()
            }

        dataStore.data
            .map { it[PauseListenHistoryKey] ?: false }
            .distinctUntilChanged()
            .collectLatest(scope) { paused ->
                historyPaused = paused
                historyReporters.values.forEach { it.refresh() }
            }

        var isFirstAudioTrackParamsEmit = true
        dataStore.data
            .map { it[AudioTrackPlaybackParamsKey] ?: true }
            .distinctUntilChanged()
            .collectLatest(scope) { useAudioTrackParams ->
                if (isFirstAudioTrackParamsEmit) {
                    isFirstAudioTrackParamsEmit = false
                    return@collectLatest
                }

                Timber.tag("MusicService").i("AudioTrackPlaybackParams changed to: $useAudioTrackParams")

                val currentIndex = player.currentMediaItemIndex
                val currentPosition = player.currentPosition
                val playWhenReady = player.playWhenReady
                val repeatMode = player.repeatMode
                val shuffleModeEnabled = player.shuffleModeEnabled
                val shuffleOrder = player.shuffleOrder
                val playbackParameters = userPlaybackParameters
                val volume = player.volume
                val mediaItems = List(player.mediaItemCount) { index ->
                    player.getMediaItemAt(index)
                }

                player.removeListener(this)
                sleepTimer?.let { player.removeListener(it) }
                releaseExoPlayer(player)

                val newPlayer = createExoPlayer()
                newPlayer.addListener(this@MusicService)
                sleepTimer?.let { newPlayer.addListener(it) }

                sleepTimer?.player = newPlayer

                try {
                    mediaSession?.let { (it as MediaSession).player = newPlayer }
                } catch (e: Exception) {
                    Timber.tag(TAG).e(e, "Failed to swap player in MediaSession")
                }

                newPlayer.setMediaItems(mediaItems, currentIndex, currentPosition)
                newPlayer.repeatMode = repeatMode
                newPlayer.shuffleModeEnabled = shuffleModeEnabled
                newPlayer.setShuffleOrder(shuffleOrder)
                newPlayer.playbackParameters = playbackParameters
                newPlayer.volume = volume
                newPlayer.playWhenReady = playWhenReady
                newPlayer.prepare()

                player = newPlayer
                _playerFlow.value = newPlayer

                Timber.tag("MusicService").i("Player recreated with AudioTrackPlaybackParams: $useAudioTrackParams")
            }

        // Initialize Discord RPC manager (rehydrates token, reconnects gateway)
        if (!DiscordRpcManager.isInitialized()) {
            DiscordRpcManager.init(this@MusicService)
        }

        dataStore.data
            .map { it[EnableDiscordRPCKey] ?: true }
            .debounce(300)
            .distinctUntilChanged()
            .collect(scope) { enabled ->
                Timber.tag("DiscordSvc").i("RPC toggle: enabled=%s, isReady=%s, hasToken=%s",
                    enabled, DiscordRpcManager.isReady(), DiscordRpcManager.getAccessToken() != null)
                discordRpcEnabled = enabled
                if (enabled) {
                    discordIntentionalDisconnect = false
                    if (DiscordRpcManager.isReady()) {
                        Timber.tag("DiscordSvc").i("RPC toggle: already ready, syncing RPC")
                        syncDiscordState()
                    } else if (DiscordRpcManager.getAccessToken() != null) {
                        Timber.tag("DiscordSvc").i("RPC toggle: not ready but has token, reconnecting")
                        scope.launch(Dispatchers.IO) {
                            if (!DiscordRpcManager.isInitialized()) {
                                Timber.tag("DiscordSvc").i("RPC toggle: initializing")
                                DiscordRpcManager.init(this@MusicService)
                            }
                            DiscordRpcManager.reconnectWithToken(DiscordRpcManager.getAccessToken()!!)
                        }
                    } else {
                        Timber.tag("DiscordSvc").w("RPC toggle: enabled but no token and not ready")
                    }
                } else if (DiscordRpcManager.isReady()) {
                    Timber.tag("DiscordSvc").i("RPC toggle: disabled, disconnecting")
                    scope.launch(Dispatchers.IO) {
                        DiscordRpcManager.disconnect()
                    }
                }
            }

        DiscordRpcManager.accessTokenFlow.collectLatest(scope) { token ->
                Timber.tag("DiscordSvc").i("Token change: hasToken=%s, initialized=%s, authorized=%s, enabled=%s",
                    token != null, DiscordRpcManager.isInitialized(), DiscordRpcManager.isAuthorized(), discordRpcEnabled)
                if (token == null) {
                    if (DiscordRpcManager.isReady()) {
                        Timber.tag("DiscordSvc").i("Token change: empty token, disconnecting")
                        DiscordRpcManager.disconnect()
                    }
                    return@collectLatest
                }
                if (!discordRpcEnabled) {
                    Timber.tag("DiscordSvc").i("Token change: RPC disabled, skipping reconnect")
                    return@collectLatest
                }
                if (!DiscordRpcManager.isInitialized()) {
                    Timber.tag("DiscordSvc").i("Token change: initializing")
                    DiscordRpcManager.init(this@MusicService)
                }
                if (!DiscordRpcManager.isAuthorized()) {
                    Timber.tag("DiscordSvc").i("Token change: reconnecting with token")
                    DiscordRpcManager.reconnectWithToken(token)
                } else {
                    Timber.tag("DiscordSvc").i("Token change: already authorized, skipping reconnect")
                }
            }

        scope.launch {
            DiscordRpcManager.connectionStatus.collect { status ->
                Timber.tag("DiscordSvc").i("Status change: %s (discordRpcEnabled=%s, playing=%s)",
                    status, discordRpcEnabled, player.isPlaying)
                if (status == DiscordRpcManager.Status.Connected && discordRpcEnabled) {
                    Timber.tag("DiscordSvc").i("Status change: connected, syncing RPC")
                    syncDiscordState()
                }
            }
        }

        scope.launch {
            DiscordRpcManager.settingsChanged.collect {
                if (discordRpcEnabled && DiscordRpcManager.isReady()) {
                    Timber.tag("DiscordSvc").i("Settings changed, syncing RPC")
                    syncDiscordState()
                }
            }
        }

        scope.launch {
            while (isActive) {
                delay(5_000)
                Timber.tag("DiscordSvc").v("polling: periodic syncDiscordState tick")
                syncDiscordState()
            }
        }

        dataStore.data
            .map { it[EnableLastFMScrobblingKey] ?: false }
            .debounce(300)
            .distinctUntilChanged()
            .collect(scope) { enabled ->
                if (enabled && scrobbleManager == null) {
                    val delayPercent = dataStore.get(ScrobbleDelayPercentKey, LastFM.DEFAULT_SCROBBLE_DELAY_PERCENT)
                    val minSongDuration =
                        dataStore.get(ScrobbleMinSongDurationKey, LastFM.DEFAULT_SCROBBLE_MIN_SONG_DURATION)
                    val delaySeconds = dataStore.get(ScrobbleDelaySecondsKey, LastFM.DEFAULT_SCROBBLE_DELAY_SECONDS)
                    scrobbleManager =
                        ScrobbleManager(
                            scope,
                            minSongDuration = minSongDuration,
                            scrobbleDelayPercent = delayPercent,
                            scrobbleDelaySeconds = delaySeconds,
                        )
                    scrobbleManager?.useNowPlaying = dataStore.get(LastFMUseNowPlaying, false)
                } else if (!enabled && scrobbleManager != null) {
                    scrobbleManager?.destroy()
                    scrobbleManager = null
                }
            }

        dataStore.data
            .map { it[LastFMUseNowPlaying] ?: false }
            .distinctUntilChanged()
            .collectLatest(scope) {
                scrobbleManager?.useNowPlaying = it
            }

        dataStore.data
            .map { prefs ->
                Triple(
                    prefs[ScrobbleDelayPercentKey] ?: LastFM.DEFAULT_SCROBBLE_DELAY_PERCENT,
                    prefs[ScrobbleMinSongDurationKey] ?: LastFM.DEFAULT_SCROBBLE_MIN_SONG_DURATION,
                    prefs[ScrobbleDelaySecondsKey] ?: LastFM.DEFAULT_SCROBBLE_DELAY_SECONDS,
                )
            }.distinctUntilChanged()
            .collect(scope) { (delayPercent, minSongDuration, delaySeconds) ->
                scrobbleManager?.let {
                    it.scrobbleDelayPercent = delayPercent
                    it.minSongDuration = minSongDuration
                    it.scrobbleDelaySeconds = delaySeconds
                }
            }

        combine(
            dataStore.data.map { prefs ->
                CrossfadeSettings(
                    enabled = prefs[CrossfadeEnabledKey] ?: false,
                    durationSeconds = prefs[CrossfadeDurationKey] ?: 5f,
                    skipGapless = prefs[CrossfadeGaplessKey] ?: true,
                )
            },
            listenTogetherManager.roomState,
        ) { settings, roomState ->
            settings.copy(enabled = settings.enabled && roomState == null)
        }.distinctUntilChanged()
            .collect(scope) { settings ->
                crossfadeEnabled = settings.enabled
                crossfadeDuration = settings.durationSeconds * 1000f // Convert to ms
                crossfadeGapless = settings.skipGapless
                // Applies to the song that is already playing too.
                if (::player.isInitialized) scheduleCrossfade()
            }

        // Observe and cache common preferences to avoid runBlocking reads in playback callbacks
        scope.launch {
            dataStore.data.map { it[PersistentQueueKey] ?: true }.distinctUntilChanged().collect { cachedPersistentQueue = it }
        }
        scope.launch {
            dataStore.data.map { it[AutoplayKey] ?: true }.distinctUntilChanged().collect { cachedAutoplay = it }
        }
        scope.launch {
            dataStore.data.map { it[DisableLoadMoreWhenRepeatAllKey] ?: false }.distinctUntilChanged().collect { cachedDisableLoadMoreWhenRepeatAll = it }
        }
        scope.launch {
            dataStore.data.map { it[HideExplicitKey] ?: false }.distinctUntilChanged().collect { cachedHideExplicit = it }
        }
        scope.launch {
            dataStore.data.map { it[HideVideoSongsKey] ?: false }.distinctUntilChanged().collect { cachedHideVideoSongs = it }
        }
        scope.launch {
            dataStore.data.map { it[ShufflePlaylistFirstKey] ?: true }.distinctUntilChanged().collect { cachedShufflePlaylistFirst = it }
        }
        scope.launch {
            dataStore.data.map { it[AutoLoadMoreKey] ?: true }.distinctUntilChanged().collect { cachedAutoLoadMore = it }
        }
        if (startupPrefs!![PersistentQueueKey] ?: true) {
            val queueFile = filesDir.resolve(PERSISTENT_QUEUE_FILE)
            if (queueFile.exists()) {
                runCatching {
                    queueFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistQueue
                        }
                    }
                }.onSuccess { queue ->
                    runCatching {
                        val restoredQueue = queue.toQueue()
                        val restoredSuggestions = readPersistedSuggestions()
                        scope.launch {
                            playerInitialized.first { it }
                            if (isActive) {
                                playQueue(
                                    queue = restoredQueue,
                                    playWhenReady = false,
                                    restoringQueue = true,
                                    restoredSuggestions = restoredSuggestions,
                                )
                            }
                        }
                    }.onFailure { error ->
                        Timber.tag(TAG).w(error, "Failed to restore persisted queue, clearing data")
                        clearPersistedQueueFiles()
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read persisted queue, clearing data")
                    clearPersistedQueueFiles()
                }
            }

            val automixFile = filesDir.resolve(PERSISTENT_AUTOMIX_FILE)
            if (automixFile.exists()) {
                runCatching {
                    automixFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistQueue
                        }
                    }
                }.onSuccess { queue ->
                    runCatching {
                        automixItems.value = queue.items.map { it.toMediaItem() }
                    }.onFailure { error ->
                        Timber.tag(TAG).w(error, "Failed to restore automix queue, clearing data")
                        clearPersistedQueueFiles()
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read automix queue, clearing data")
                    clearPersistedQueueFiles()
                }
            }

            val playerStateFile = filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE)
            if (playerStateFile.exists()) {
                runCatching {
                    playerStateFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistPlayerState
                        }
                    }
                }.onSuccess { playerState ->
                    scope.launch {
                        delay(1000) // Wait for queue to be loaded
                        // Don't restore repeat/shuffle from playerState as they are already set from DataStore (source of truth)
                        // player.repeatMode = playerState.repeatMode
                        // player.shuffleModeEnabled = playerState.shuffleModeEnabled
                        playerVolume.value = playerState.volume

                        if (playerState.currentMediaItemIndex < player.mediaItemCount) {
                            player.seekTo(playerState.currentMediaItemIndex, playerState.currentPosition)
                        }
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read player state, clearing data")
                    clearPersistedQueueFiles()
                }
            }
        }

        // Save queue periodically to prevent queue loss from crash or force kill
        scope.launch {
            while (isActive) {
                delay(60.seconds)
                if (cachedPersistentQueue) {
                    saveQueueToDisk()
                }
            }
        }

        scope.launch {
            while (isActive) {
                delay(15.seconds)
                if (cachedPersistentQueue) {
                    savePlayerStateToDisk()
                }
                val currentMetadata = player.currentMediaItem?.metadata
                if (currentMetadata?.isEpisode == true && player.isPlaying && player.currentPosition > 0) {
                    previousEpisodePosition = player.currentPosition
                    saveEpisodePosition(currentMetadata.id, player.currentPosition)
                }
            }
        }

        scope.launch {
            observeSponsorBlockSkipping(
                currentMetadata = currentMediaMetadata,
                preferences = dataStore.data,
                currentMediaId = { player.currentMediaItem?.mediaId },
                isPlaying = { player.isPlaying },
                positionMs = { player.currentPosition },
                durationMs = { player.duration },
                canSeek = { castConnectionHandler?.isCasting?.value != true && !isListenTogetherGuest() },
                seekTo = { player.seekTo(it) },
                onSkipped = {
                    Toast.makeText(this@MusicService, R.string.sponsorblock_skipped, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }

    private suspend fun isSavingBattery(): Boolean {
        val prefs = dataStore.data.first()
        return com.metrolist.music.utils.isBatteryOptimizationActive(
            context = this,
            enabled = prefs[com.metrolist.music.utils.BatteryOptimizationKey] ?: false,
            threshold = prefs[com.metrolist.music.utils.BatteryOptimizationThresholdKey]
                ?: com.metrolist.music.utils.DEFAULT_BATTERY_OPTIMIZATION_THRESHOLD,
            followSystem = prefs[com.metrolist.music.utils.BatteryOptimizationFollowSystemKey] ?: true,
        )
    }

    /**
     * With the AI method, separates the voice of the playing song while karaoke is on, or always if
     * the user wants songs to be ready ahead of time. Until that is done, and with the simple
     * method, the player's own estimate is used.
     */
    private fun observeKaraoke() {
        dataStore.data
            .map { it[KaraokeVocalLevelKey] ?: 0f }
            .distinctUntilChanged()
            .collect(scope) { Karaoke.vocalLevel = it }
        dataStore.data
            .map {
                if (it[KaraokeAheadKey] == true) {
                    (it[KaraokeAheadCountKey] ?: DEFAULT_KARAOKE_AHEAD_COUNT).coerceIn(1, MAX_KARAOKE_AHEAD_COUNT)
                } else {
                    0
                }
            }.distinctUntilChanged()
            .collect(scope) { karaokeAhead.value = it }

        KaraokeModel.entries.forEach { it.check(this) }
        combine(
            combine(Karaoke.isOn, karaokeAhead, hasPlayed) { isOn, ahead, played -> isOn || (ahead > 0 && played) },
            dataStore.data
                .map { it[KaraokeMethodKey].toEnum(KaraokeMethod.SIMPLE).model }
                .distinctUntilChanged()
                .flatMapLatest { model ->
                    karaokeUsesAi = model != null
                    // Only once it is there; until then the player's own estimate is used.
                    model?.state?.map { state -> model.takeIf { state == KaraokeModel.State.Ready } } ?: flowOf(null)
                },
            currentMediaMetadata.map { song -> song?.takeUnless { it.isEpisode }?.id }.distinctUntilChanged(),
        ) { isWanted, model, songId ->
            if (isWanted && songId != null && model?.isSupported(this) == true) songId to model else null
        }.distinctUntilChanged()
            .collectLatest(scope) { work ->
                val (songId, model) = work ?: return@collectLatest
                if (!Karaoke.isOn.value && isSavingBattery()) Karaoke.isOn.first { it }
                if (!karaokePreparer.prepare(songId, model)) return@collectLatest
                // Again when the queue, or how many songs to prepare, changes.
                combine(lyricsPrefetchQueueVersion, karaokeAhead, Karaoke.isOn) { _, _, _ -> }
                    .conflate()
                    .collect { karaokePreparer.prepareNext(songId, model) }
            }
    }

    private fun createExoPlayer(prefs: Preferences? = null): ExoPlayer {
        val normalizationProcessor = VolumeNormalizationAudioProcessor()
        val eqProcessor = CustomEqualizerAudioProcessor()
        val karaokeProcessor =
            KaraokeAudioProcessor(
                vocalLevel = { if (Karaoke.isOn.value) Karaoke.vocalLevel else null },
                trackFor = { if (karaokeUsesAi) Karaoke.tracks[it] else null },
            )

        val bassCutProcessor = BassCutAudioProcessor()

        val silenceProcessor = SilenceDetectorAudioProcessor { handleLongSilenceDetected() }

        // Set initial state — use pre-read prefs when available, otherwise fall back to DataStore
        val useAudioTrackPlaybackParams = if (prefs != null) {
            val skipSilence = prefs[SkipSilenceKey] ?: false
            val instantSkip = prefs[SkipSilenceInstantKey] ?: false
            silenceProcessor.instantModeEnabled = skipSilence && instantSkip
            prefs[AudioTrackPlaybackParamsKey] ?: true
        } else {
            runBlocking {
                val skipSilence = dataStore.get(SkipSilenceKey, false)
                val instantSkip = dataStore.get(SkipSilenceInstantKey, false)
                silenceProcessor.instantModeEnabled = skipSilence && instantSkip
                dataStore.get(AudioTrackPlaybackParamsKey, true)
            }
        }

        var createdPlayer: ExoPlayer? = null
        val player =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(
                    createMediaSourceFactory(normalizationProcessor) { createdPlayer },
                )
                .setRenderersFactory(createRenderersFactory(normalizationProcessor, eqProcessor, silenceProcessor, karaokeProcessor, bassCutProcessor, useAudioTrackPlaybackParams))
                .setLoadControl(MusicLoadControl(stallTracker, ::mustLoadSparingly))
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    false,
                ).setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .setDeviceVolumeControlEnabled(true)
                .build()
        createdPlayer = player

        playerNormalizationProcessors[player] = normalizationProcessor
        playerBassCutProcessors[player] = bassCutProcessor
        playerSilenceProcessors[player] = silenceProcessor
        playerEqualizerProcessors[player] = eqProcessor
        equalizerService.addAudioProcessor(eqProcessor)

        if (prefs != null) {
            val offload = prefs[AudioOffload] ?: false
            val crossfade = prefs[CrossfadeEnabledKey] ?: false
            player.setOffloadEnabled(if (crossfade || _tempoShuffle.value || Karaoke.isOn.value) false else offload)
            player.skipSilenceEnabled = prefs[SkipSilenceKey] ?: false
        } else {
            player.apply {
                runBlocking {
                    val offload = dataStore.get(AudioOffload, false)
                    val crossfade = dataStore.get(CrossfadeEnabledKey, false)
                    setOffloadEnabled(if (crossfade || _tempoShuffle.value || Karaoke.isOn.value) false else offload)
                    skipSilenceEnabled = dataStore.get(SkipSilenceKey, false)
                }
            }
        }
        val historyReporter = YouTubeHistoryReporter(
            player = player,
            // Media3 posts final stats after release, including after the service scope is cancelled.
            scope = CoroutineScope(applicationScope.coroutineContext + Dispatchers.Main),
            thresholdMs = { HISTORY_THRESHOLD_MS },
            isEnabled = { !historyPaused && !YouTube.cookie.isNullOrBlank() },
            createReport = { videoId ->
                val account = Triple(YouTube.cookie, YouTube.dataSyncId, YouTube.authUser)
                val nonce = com.metrolist.innertubex.extraction.generateClientPlaybackNonce()
                suspend {
                    withContext(Dispatchers.IO) {
                        YouTube.registerPlayback(videoId, nonce) {
                            !dataStore.get(PauseListenHistoryKey, false) &&
                                account == Triple(YouTube.cookie, YouTube.dataSyncId, YouTube.authUser)
                        }.onFailure { reportException(it) }
                            .getOrDefault(false)
                    }
                }
            },
            onStatsReady = this@MusicService,
        )
        historyReporters[player] = historyReporter
        player.addAnalyticsListener(historyReporter.statsListener)
        player.addAnalyticsListener(historyReporter.listener)

        // Cleanup handled manually in onDestroy/release. The app isn't told about this player here:
        // it may only be getting ready in the background while another one plays.
        return player
    }

    private fun setupAudioFocusRequest() {
        audioFocusRequest =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    android.media.AudioAttributes
                        .Builder()
                        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                ).setOnAudioFocusChangeListener { focusChange ->
                    handleAudioFocusChange(focusChange)
                }.setAcceptsDelayedFocusGain(true)
                .build()
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT,
            -> {
                hasAudioFocus = true
                audioFocusVolumeMultiplier.value = 1f

                if (wasPlayingBeforeAudioFocusLoss && !player.isPlaying && !reentrantFocusGain && !shortsOpen) {
                    reentrantFocusGain = true
                    scope.launch {
                        delay(300)
                        if (hasAudioFocus && wasPlayingBeforeAudioFocusLoss && !player.isPlaying && !shortsOpen) {
                            if (castConnectionHandler?.isCasting?.value != true) {
                                player.play()
                            }
                            wasPlayingBeforeAudioFocusLoss = false
                        }
                        reentrantFocusGain = false
                    }
                }

                applyEffectiveVolume()
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                audioFocusVolumeMultiplier.value = 1f
                wasPlayingBeforeAudioFocusLoss = player.isPlaying
                if (player.isPlaying) {
                    player.pause()
                }
                abandonAudioFocus()
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                audioFocusVolumeMultiplier.value = 1f
                wasPlayingBeforeAudioFocusLoss = player.isPlaying
                if (player.isPlaying) {
                    player.pause()
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = false
                audioFocusVolumeMultiplier.value = 0.2f
                wasPlayingBeforeAudioFocusLoss = player.isPlaying
                if (player.isPlaying) {
                    applyEffectiveVolume()
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                hasAudioFocus = true
                audioFocusVolumeMultiplier.value = 1f
                applyEffectiveVolume()
                lastAudioFocusState = focusChange
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true

        audioFocusRequest?.let { request ->
            val result = audioManager.requestAudioFocus(request)
            hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            return hasAudioFocus
        }
        return false
    }

    private fun abandonAudioFocus() {
        if (hasAudioFocus) {
            audioFocusRequest?.let { request ->
                audioManager.abandonAudioFocusRequest(request)
                hasAudioFocus = false
            }
        }
    }

    private fun clearPersistedQueueFiles() {
        runCatching { filesDir.resolve(PERSISTENT_QUEUE_FILE).delete() }
        runCatching { filesDir.resolve(PERSISTENT_AUTOMIX_FILE).delete() }
        runCatching { filesDir.resolve(PERSISTENT_SUGGESTIONS_FILE).delete() }
        runCatching { filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE).delete() }
        lastSavedPlayerState = null
    }

    /** The ids in the saved queue that were suggestions, so "<list> Mix" survives a restart. */
    private fun readPersistedSuggestions(): Set<String> =
        runCatching {
            filesDir.resolve(PERSISTENT_SUGGESTIONS_FILE).takeIf { it.exists() }?.readLines()?.toSet()
        }.getOrNull().orEmpty()

    private fun waitOnNetworkError() {
        if (waitingForNetworkConnection.value) return

        // Always arm the reconnect listener (connectivityObserver.networkStatus.collect)
        // before anything else can return early. Previously, hitting MAX_RETRY_COUNT while
        // still offline called stopOnError() and returned WITHOUT setting
        // waitingForNetworkConnection = true. That meant the "isConnected && waitingFor...
        // -> triggerRetry()" listener never fired once the network actually came back —
        // the player was left paused in a post-error state, and since ExoPlayer requires an
        // explicit prepare() after a fatal error before play() does anything, no song would
        // play again until the app was killed and relaunched (which recreates the player).
        waitingForNetworkConnection.value = true
        pausedDueToNetworkError = false

        if (retryCount >= MAX_RETRY_COUNT) {
            Timber.tag(TAG).w("Max retry count ($MAX_RETRY_COUNT) reached, pausing until network returns")
            pausedDueToNetworkError = true
            stopOnError()
            retryCount = 0
            // Don't schedule another backoff job — we're out of attempts for now — but stay
            // "waiting" so the connectivity listener can still auto-resume on reconnect.
            retryJob?.cancel()
            return
        }

        retryJob?.cancel()
        retryJob =
            scope.launch {
                val delayMs = networkRetryDelayMs(retryCount)
                Timber.tag(TAG).d("Waiting ${delayMs}ms before retry attempt ${retryCount + 1}/$MAX_RETRY_COUNT")
                delay(delayMs)

                if (isNetworkConnected.value && waitingForNetworkConnection.value) {
                    retryCount++
                    triggerRetry()
                }
                // If still offline when the timer fires, just let the job end — we stay
                // "waiting" and the connectivityObserver listener (not this job) is what
                // will catch the eventual reconnection and call triggerRetry().
            }
    }

    private fun triggerRetry() {
        waitingForNetworkConnection.value = false
        retryJob?.cancel()
        val shouldResumePlayback = pausedDueToNetworkError
        pausedDueToNetworkError = false

        if (player.currentMediaItem != null) {
            // After 3+ failed retries, try to refresh the stream URL by seeking to current position
            // This forces ExoPlayer to re-resolve the data source and get a fresh URL
            if (retryCount > 3) {
                Timber.tag(TAG).d("Retry count > 3, attempting to refresh stream URL")
                val currentPosition = player.currentPosition
                player.seekTo(player.currentMediaItemIndex, currentPosition)
            }
            player.prepare()
            if (shouldResumePlayback) {
                // We explicitly paused this ourselves (stopOnError) purely because of the
                // network outage — playWhenReady is now false, so prepare() alone would just
                // sit there "ready but paused" until the user manually pressed play again on
                // this exact item. Resume explicitly so reconnecting actually resumes audio.
                player.playWhenReady = true
            }
            // Otherwise (we never force-paused), leave playWhenReady as-is and let the
            // player auto-resume on its own — this avoids stealing audio focus on ordinary
            // mid-stream retries where the user never lost the "should be playing" intent.
        }
    }

    private fun skipOnError() {
        /**
         * Auto skip to the next media item on error.
         *
         * To prevent a "runaway diesel engine" scenario, force the user to take action after
         * too many errors come up too quickly. Pause to show player "stopped" state
         */
        consecutivePlaybackErr += 2
        val nextWindowIndex = player.nextMediaItemIndex

        if (consecutivePlaybackErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            player.seekTo(nextWindowIndex, C.TIME_UNSET)
            player.prepare()
            if (castConnectionHandler?.isCasting?.value != true) {
                player.play()
            }
            return
        }

        player.pause()
        consecutivePlaybackErr = 0
    }

    private fun stopOnError() {
        player.pause()
    }

    /** The user's notification buttons (Settings > Appearance > Notification center). */
    @Volatile
    private var notificationButtons: List<NotificationButton> = NotificationButtons.Default

    private var notificationLiked: Boolean? = null

    private fun currentLikedState(): Boolean? =
        currentSong.value?.song?.let { if (it.isEpisode) it.inLibrary != null else it.liked }

    /** The player commands the notification controller gets: previous/next are dropped when their slot holds another button. */
    fun notificationPlayerCommands(base: Player.Commands): Player.Commands {
        val buttons = notificationButtons
        return base.buildUpon().apply {
            if (buttons[0] != NotificationButton.PREVIOUS) {
                remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            }
            if (buttons[1] != NotificationButton.NEXT) {
                remove(Player.COMMAND_SEEK_TO_NEXT)
                remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            }
        }.build()
    }

    private fun notificationCommandButton(button: NotificationButton, isLiked: Boolean?, slot: Int): CommandButton {
        val hasSong = currentSong.value != null
        val builder = CommandButton.Builder()
        when (button) {
            NotificationButton.PREVIOUS -> builder
                .setDisplayName(getString(R.string.previous))
                .setIconResId(R.drawable.player_backward)
                .setSessionCommand(MediaSessionConstants.CommandSkipPrevious)

            NotificationButton.NEXT -> builder
                .setDisplayName(getString(R.string.next))
                .setIconResId(R.drawable.player_forward)
                .setSessionCommand(MediaSessionConstants.CommandSkipNext)

            NotificationButton.LIKE -> builder
                .setDisplayName(getString(if (isLiked == true) R.string.action_remove_like else R.string.action_like))
                .setIconResId(if (isLiked == true) R.drawable.player_heart_filled else R.drawable.player_heart)
                .setSessionCommand(CommandToggleLike)
                .setEnabled(hasSong)

            NotificationButton.REPEAT -> builder
                .setDisplayName(
                    getString(
                        when (player.repeatMode) {
                            REPEAT_MODE_ONE -> R.string.repeat_mode_one
                            REPEAT_MODE_ALL -> R.string.repeat_mode_all
                            else -> R.string.repeat_mode_off
                        },
                    ),
                ).setIconResId(
                    when (player.repeatMode) {
                        REPEAT_MODE_ONE -> R.drawable.player_repeat_one
                        REPEAT_MODE_ALL -> R.drawable.player_repeat
                        else -> R.drawable.player_repeat_off
                    },
                ).setSessionCommand(CommandToggleRepeatMode)

            NotificationButton.SHUFFLE -> builder
                .setDisplayName(
                    getString(
                        // What a press does next.
                        when {
                            !player.shuffleModeEnabled -> R.string.action_shuffle_on
                            !_tempoShuffle.value -> R.string.tempo_shuffle
                            else -> R.string.action_shuffle_off
                        },
                    ),
                ).setIconResId(
                    when {
                        !player.shuffleModeEnabled -> R.drawable.player_shuffle_off
                        _tempoShuffle.value -> R.drawable.player_shuffle_tempo
                        else -> R.drawable.player_shuffle
                    },
                )
                .setSessionCommand(CommandToggleShuffle)

            NotificationButton.SEEK_BACK_5 -> builder
                .setDisplayName(getString(R.string.seek_back_5))
                .setIconResId(R.drawable.player_seek_back_5)
                .setSessionCommand(MediaSessionConstants.CommandSeekBack5)
                .setEnabled(hasSong)

            NotificationButton.SEEK_FORWARD_5 -> builder
                .setDisplayName(getString(R.string.seek_forward_5))
                .setIconResId(R.drawable.player_seek_forward_5)
                .setSessionCommand(MediaSessionConstants.CommandSeekForward5)
                .setEnabled(hasSong)

            NotificationButton.START_RADIO -> builder
                .setDisplayName(getString(R.string.start_radio))
                .setIconResId(R.drawable.player_radio)
                .setSessionCommand(CommandToggleStartRadio)
                .setEnabled(hasSong)

            NotificationButton.ADD_TO_PLAYLIST -> builder
                .setDisplayName(getString(R.string.android_auto_target_playlist))
                .setIconResId(R.drawable.player_playlist_add)
                .setSessionCommand(CommandAddToTargetPlaylist)
                .setEnabled(hasSong)

            NotificationButton.AUDIO_OUTPUT -> builder
                .setDisplayName(getString(R.string.audio_output))
                .setIconResId(R.drawable.audio_output_auto)
                .setSessionCommand(MediaSessionConstants.CommandOpenAudioOutput)
        }
        return builder.setSlots(slot).build()
    }

    /**
     * Opens the app's own audio output sheet (from the notification's "Audio output" button).
     * Some Android versions don't let an app open a screen from a notification button; then a
     * short notification appears instead, and tapping it opens the sheet.
     */
    fun openAudioOutputSheet() {
        runCatching { startActivity(AudioOutputActivity.intent(this)) }
        scope.launch {
            delay(AUDIO_OUTPUT_OPEN_CHECK_MS)
            if (!AudioOutputActivity.isShowing) showAudioOutputPrompt()
        }
    }

    private fun showAudioOutputPrompt() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                AUDIO_OUTPUT_CHANNEL_ID,
                getString(R.string.audio_output),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        val pending =
            PendingIntent.getActivity(
                this,
                AUDIO_OUTPUT_NOTIFICATION_ID,
                AudioOutputActivity.intent(this),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            NotificationCompat
                .Builder(this, AUDIO_OUTPUT_CHANNEL_ID)
                .setSmallIcon(R.drawable.small_icon)
                .setContentTitle(getString(R.string.audio_output))
                .setContentText(getString(R.string.audio_output_tap_to_choose))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setTimeoutAfter(AUDIO_OUTPUT_PROMPT_TIMEOUT_MS)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .build()
        runCatching { nm.notify(AUDIO_OUTPUT_NOTIFICATION_ID, notification) }
    }

    /**
     * Buttons for the notification: the left slot (previous by default) and right slot (next by default)
     * sit around play/pause, followed by the two extra buttons. The remaining actions go to the overflow,
     * which Android Auto and other controllers can still show.
     */
    fun notificationButtonPreferences(isLiked: Boolean? = notificationLiked ?: currentLikedState()): List<CommandButton> {
        val buttons = notificationButtons
        val result = mutableListOf<CommandButton>()
        if (buttons[0] != NotificationButton.PREVIOUS) {
            result += notificationCommandButton(buttons[0], isLiked, CommandButton.SLOT_BACK)
        }
        if (buttons[1] != NotificationButton.NEXT) {
            result += notificationCommandButton(buttons[1], isLiked, CommandButton.SLOT_FORWARD)
        }
        result += notificationCommandButton(buttons[2], isLiked, CommandButton.SLOT_OVERFLOW)
        result += notificationCommandButton(buttons[3], isLiked, CommandButton.SLOT_OVERFLOW)
        NotificationButton.entries
            .filter {
                it !in buttons &&
                    it != NotificationButton.PREVIOUS &&
                    it != NotificationButton.NEXT &&
                    it != NotificationButton.SEEK_BACK_5 &&
                    it != NotificationButton.SEEK_FORWARD_5
            }.forEach { result += notificationCommandButton(it, isLiked, CommandButton.SLOT_OVERFLOW) }
        return result
    }

    private fun updateNotification(isLiked: Boolean? = currentLikedState()) {
        notificationLiked = isLiked
        val session = mediaSession ?: return
        session.setMediaButtonPreferences(notificationButtonPreferences(isLiked))
    }

    /** Applies a new button choice: the notification controller's commands change along with its buttons. */
    private fun applyNotificationButtons(buttons: List<NotificationButton>) {
        if (buttons == notificationButtons) return
        notificationButtons = buttons
        val session = mediaSession ?: return
        val controller = session.mediaNotificationControllerInfo
        val base = mediaLibrarySessionCallback.notificationBasePlayerCommands
        val sessionCommands = mediaLibrarySessionCallback.notificationSessionCommands
        if (controller != null && base != null && sessionCommands != null) {
            session.setAvailableCommands(controller, sessionCommands, notificationPlayerCommands(base))
        }
        updateNotification()
    }

    /**
     * Registers / refreshes song metadata (title, duration, isVideo, related songs)
     * for [mediaId]. Pure metadata bookkeeping only — does NOT touch [dateDownload].
     *
     * Looks across player, secondaryPlayer and fadingPlayer so metadata is still
     * found correctly while a crossfade swap is in progress.
     *
     * Safe to call frequently (e.g. on every dataSpec resolution) since it no longer
     * has any side effect tied to caching completeness.
     */
    private suspend fun recoverSong(
        mediaId: String,
        playbackData: InnerTubeXPlayer.PlaybackData? = null,
    ) {
        val song = database.song(mediaId).first()
        val mediaMetadata =
            withContext(Dispatchers.Main) {
                player.findNextMediaItemById(mediaId)?.metadata
                    ?: secondaryPlayer?.findNextMediaItemById(mediaId)?.metadata
                    ?: fadingPlayer?.findNextMediaItemById(mediaId)?.metadata
            }

        if (mediaMetadata == null && song == null) return

        val duration =
            song?.song?.duration?.takeIf { it != -1 }
                ?: mediaMetadata?.duration?.takeIf { it != -1 }
                ?: (
                    playbackData?.videoDetails
                )?.lengthSeconds?.toInt()
                ?: -1

        database.query {
            if (mediaMetadata != null && (song == null || song.orderedArtists.isEmpty())) {
                insert(mediaMetadata.copy(duration = duration))
            }
            if (song != null) {
                var updatedSong = song.song
                if (song.song.duration == -1) {
                    updatedSong = updatedSong.copy(duration = duration)
                }
                if (mediaMetadata != null && song.song.isVideo != mediaMetadata.isVideoSong) {
                    updatedSong = updatedSong.copy(isVideo = mediaMetadata.isVideoSong)
                }
                if (updatedSong != song.song) {
                    update(updatedSong)
                }
            }
        }

        if (!database.hasRelatedSongs(mediaId)) {
            val relatedEndpoint =
                YouTube.next(WatchEndpoint(videoId = mediaId)).getOrNull()?.relatedEndpoint
                    ?: return
            val relatedPage = YouTube.related(relatedEndpoint).getOrNull() ?: return
            database.query {
                relatedPage.songs
                    .map(SongItem::toMediaMetadata)
                    .onEach(::insert)
                    .map {
                        RelatedSongMap(
                            songId = mediaId,
                            relatedSongId = it.id,
                        )
                    }.forEach(::insert)
            }
        }
    }

    /**
     * Launches [recoverSong] for [mediaId] unless a call for the same mediaId is
     * already in flight, in which case this is a no-op.
     *
     * recoverSong() is called from resolveDataSpec() on every dataSpec/chunk
     * resolution rather than once per song, so without this guard a heavily
     * fragmented (e.g. long-cached) file can fan out dozens of redundant,
     * concurrent recoverSong() coroutines — each doing a Room read, a hop to
     * Dispatchers.Main, and a Room transaction — for work that's already done
     * after the first one completes. Always call this instead of launching
     * recoverSong() directly.
     */
    private fun recoverSongDeduped(
        mediaId: String,
        playbackData: InnerTubeXPlayer.PlaybackData? = null,
    ) {
        if (!recoveringSongs.add(mediaId)) return
        scope.launch(Dispatchers.IO) {
            try {
                recoverSong(mediaId, playbackData)
            } finally {
                recoveringSongs.remove(mediaId)
            }
        }
    }

    /**
     * Marks [mediaId] as belonging to the Cache Playlist by setting [dateDownload],
     * but ONLY if the full file (byte 0 through contentLength) is actually present
     * in playerCache. This must only be called from a genuine "track finished
     * naturally" signal (see onMediaItemTransition's AUTO-reason handling) —
     * never from raw dataSpec/chunk resolution, since the player's background
     * prefetch can finish downloading a short file in seconds, long before the
     * user has actually listened to it (or even if they skipped away early).
     *
     * No-op if already marked downloaded, or if the file's content length is unknown.
     */
    private suspend fun markCachedIfFullyDownloaded(mediaId: String) {
        val song = database.song(mediaId).first() ?: return
        if (song.song.dateDownload != null || song.song.isDownloaded) return
        val contentLength =
            song.format?.contentLength
                ?: ContentMetadata
                    .getContentLength(playerCache.getContentMetadata(mediaId))
                    .takeIf { it > 0L }
                ?: return
        if (!playerCache.isCached(mediaId, 0, contentLength)) {
            delay(1_000)
            if (!playerCache.isCached(mediaId, 0, contentLength)) return
        }
        database.query {
            update(song.song.copy(dateDownload = java.time.LocalDateTime.now()))
        }
    }

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
        restoringQueue: Boolean = false,
        restoredSuggestions: Set<String> = emptySet(),
        keepShuffle: Boolean = false,
    ) {
        if (taskCleared) return
        if (!playerInitialized.value) {
            Timber.tag(TAG).w("playQueue called before player initialization, queuing request")
            scope.launch {
                playerInitialized.first { it }
                playQueue(queue, playWhenReady, keepShuffle = keepShuffle)
            }
            return
        }

        // Prefer songs over videos: a tapped video starts as its song version when YouTube Music has one.
        if (!restoringQueue &&
            songVersionSwapper.lookUpBeforeStart(queue.preloadItem) { song ->
                playQueue(if (song != null) queue.withPreloadItem(song) else queue, playWhenReady, keepShuffle = keepShuffle)
            }
        ) {
            return
        }

        currentQueue = queue
        queueTitle = radioTitle(queue)
        playedLog.clear()
        automixSongIds.clear()
        automixSongIds.addAll(restoredSuggestions)
        if (!restoringQueue) {
            // Suggestions belong to the list they were fetched for.
            automixJob?.cancel()
            automixItems.value = emptyList()
        }
        val persistShuffleAcrossQueues = dataStore.get(PersistentShuffleAcrossQueuesKey, false)
        if (!persistShuffleAcrossQueues && !keepShuffle && !restoringQueue) {
            player.shuffleModeEnabled = false
        }
        loadingQueue = queue
        if (queue.preloadItem != null) {
            player.setMediaItem(queue.preloadItem!!.toMediaItem())
            player.prepare()
            player.playWhenReady = playWhenReady
        }
        val loadJob = scope.launch(SilentHandler) {
            val initialStatus =
                withContext(Dispatchers.IO) {
                    queue
                        .getInitialStatus()
                        .filterExplicit(dataStore.get(HideExplicitKey, false))
                        .filterVideoSongs(dataStore.get(HideVideoSongsKey, false))
                }
            if (queue.preloadItem != null && player.playbackState == STATE_IDLE) return@launch
            (radioTitle(queue, initialStatus.items) ?: initialStatus.title)?.let { queueTitle = it }
            if (initialStatus.items.isEmpty()) return@launch
            markSuggestions(queue, initialStatus.items)
            if (queue.preloadItem != null) {
                player.addMediaItems(
                    0,
                    initialStatus.items.subList(0, initialStatus.mediaItemIndex),
                )
                player.addMediaItems(
                    initialStatus.items.subList(
                        initialStatus.mediaItemIndex + 1,
                        initialStatus.items.size,
                    ),
                )
            } else {
                player.setMediaItems(
                    initialStatus.items,
                    if (initialStatus.mediaItemIndex >
                        0
                    ) {
                        initialStatus.mediaItemIndex
                    } else {
                        0
                    },
                    initialStatus.position,
                )
                player.prepare()
                player.playWhenReady = playWhenReady
            }

            if (player.shuffleModeEnabled) {
                val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, true)
                applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
            }
        }
        loadJob.invokeOnCompletion {
            scope.launch {
                if (loadingQueue === queue) {
                    loadingQueue = null
                    ensureUpcomingSongs()
                }
            }
        }
    }

    fun adoptQueue(queue: Queue, title: String? = null) {
        currentQueue = queue
        queueTitle = radioTitle(queue) ?: title
        automixSongIds.clear()
    }

    fun startRadioSeamlessly() {
        if (!playerInitialized.value) {
            Timber.tag(TAG).w("startRadioSeamlessly called before player initialization")
            return
        }

        val currentMediaMetadata = player.currentMetadata ?: return

        val currentIndex = player.currentMediaItemIndex
        val currentMediaId = currentMediaMetadata.id
        automixJob?.cancel()
        automixItems.value = emptyList()
        automixSongIds.clear()

        scope.launch(SilentHandler) {
            // Use simple videoId to let YouTube personalize recommendations
            val radioQueue =
                YouTubeQueue(
                    endpoint =
                        WatchEndpoint(
                            videoId = currentMediaId,
                        ),
                )

            try {
                val initialStatus =
                    withContext(Dispatchers.IO) {
                        radioQueue
                            .getInitialStatus()
                            .filterExplicit(dataStore.get(HideExplicitKey, false))
                            .filterVideoSongs(dataStore.get(HideVideoSongsKey, false))
                    }

                queueTitle = getString(R.string.queue_radio_title, currentMediaMetadata.title)

                val radioItems =
                    initialStatus.items.filter { item ->
                        item.mediaId != currentMediaId
                    }

                if (radioItems.isNotEmpty()) {
                    val itemCount = player.mediaItemCount
                    val played = shuffleKeep()

                    if (itemCount > currentIndex + 1) {
                        player.removeMediaItems(currentIndex + 1, itemCount)
                    }

                    player.addMediaItems(currentIndex + 1, radioItems)
                    if (player.shuffleModeEnabled) {
                        val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, true)
                        applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst, played)
                    }
                    showRadioStartedToast()
                }

                currentQueue = radioQueue
            } catch (e: Exception) {
                try {
                    val nextResult =
                        withContext(Dispatchers.IO) {
                            YouTube.next(WatchEndpoint(videoId = currentMediaId)).getOrNull()
                        }
                    nextResult?.relatedEndpoint?.let { relatedEndpoint ->
                        val relatedPage =
                            withContext(Dispatchers.IO) {
                                YouTube.related(relatedEndpoint).getOrNull()
                            }
                        relatedPage?.songs?.let { songs ->
                            val radioItems =
                                songs
                                    .filter { it.id != currentMediaId }
                                    .map { it.toMediaItem() }
                                    .filterExplicit(cachedHideExplicit)
                                    .filterNot { AiArtistBlocklist.isBlocked(it) }
                                    .filterVideoSongs(cachedHideVideoSongs)

                            if (radioItems.isNotEmpty()) {
                                queueTitle = getString(R.string.queue_radio_title, currentMediaMetadata.title)
                                val itemCount = player.mediaItemCount
                                val played = shuffleKeep()
                                if (itemCount > currentIndex + 1) {
                                    player.removeMediaItems(currentIndex + 1, itemCount)
                                }
                                player.addMediaItems(currentIndex + 1, radioItems)
                                if (player.shuffleModeEnabled) {
                                    applyShuffleOrder(
                                        player.currentMediaItemIndex,
                                        player.mediaItemCount,
                                        cachedShufflePlaylistFirst,
                                        played,
                                    )
                                }
                                showRadioStartedToast()
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private var automixJob: Job? = null

    /**
     * Fetches the songs to go on with when the list ends: YouTube's mix for [playlistId], or,
     * without one (or when that fails), songs similar to [seedSongId] / the current song.
     * Call it after playQueue, which drops the suggestions of the list before.
     */
    fun getAutomix(
        playlistId: String?,
        seedSongId: String? = null,
    ) {
        if (!dataStore.get(SimilarContent, true) ||
            (dataStore.get(DisableLoadMoreWhenRepeatAllKey, false) && player.repeatMode == REPEAT_MODE_ALL)
        ) {
            return
        }
        automixJob?.cancel()
        automixJob =
            scope.launch(SilentHandler) {
                val items =
                    withContext(Dispatchers.IO) {
                        val fromPlaylist =
                            playlistId?.let { id ->
                                YouTube.next(WatchEndpoint(playlistId = id)).getOrNull()?.let { first ->
                                    YouTube
                                        .next(WatchEndpoint(playlistId = first.endpoint.playlistId))
                                        .getOrNull()
                                        ?.items
                                        ?.takeIf { it.isNotEmpty() }
                                        ?: first.items
                                }
                            }
                        if (!fromPlaylist.isNullOrEmpty()) return@withContext fromPlaylist
                        val seedId =
                            seedSongId
                                ?: withContext(Dispatchers.Main) { player.currentMetadata?.id }
                                ?: return@withContext emptyList()
                        val radio = YouTube.next(WatchEndpoint(videoId = seedId)).getOrNull()
                        radio?.items?.filter { it.id != seedId }?.takeIf { it.isNotEmpty() }
                            ?: radio?.relatedEndpoint?.let { related ->
                                YouTube.related(related).getOrNull()?.songs?.filter { it.id != seedId }
                            }.orEmpty()
                    }
                if (items.isNotEmpty()) {
                    automixItems.value =
                        items
                            .map { it.toMediaItem() }
                            .filterExplicit(cachedHideExplicit)
                            .filterVideoSongs(cachedHideVideoSongs)
                }
            }
        // A short list may already need its next songs: they come from this mix.
        automixJob?.invokeOnCompletion { scope.launch { ensureUpcomingSongs() } }
    }

    fun addToQueueAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        // Suggested songs the list already holds are skipped.
        if ((0 until player.mediaItemCount).any { player.getMediaItemAt(it).mediaId == item.mediaId }) return
        automixSongIds.add(item.mediaId)
        addToQueue(listOf(item))
    }

    fun playNextAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        playNext(listOf(item))
    }

    fun clearAutomix() {
        automixItems.value = emptyList()
    }

    fun playNext(items: List<MediaItem>) {
        // If queue is empty or player is idle, play immediately instead
        if (player.mediaItemCount == 0 || player.playbackState == STATE_IDLE) {
            player.setMediaItems(items)
            player.prepare()
            if (castConnectionHandler?.isCasting?.value != true) {
                player.play()
            }
            return
        }

        if (dataStore.get(PreventDuplicateTracksInQueueKey, false)) {
            val itemIds = items.map { it.mediaId }.toSet()
            val indicesToRemove = mutableListOf<Int>()
            val currentIndex = player.currentMediaItemIndex

            for (i in 0 until player.mediaItemCount) {
                if (i != currentIndex && player.getMediaItemAt(i).mediaId in itemIds) {
                    indicesToRemove.add(i)
                }
            }

            // Remove from highest index to lowest to maintain index stability
            indicesToRemove.sortedDescending().forEach { index ->
                player.removeMediaItem(index)
            }
        }

        // Songs put right after a song of the list are still "playing from" the list; put among the
        // suggestions after its end, they belong to its mix.
        val inMix = player.currentMediaItem?.mediaId in automixSongIds
        items.forEach { if (inMix) automixSongIds.add(it.mediaId) else automixSongIds.remove(it.mediaId) }

        items.forEach { pinnedNextIds.add(it.mediaId) }

        val insertIndex = player.currentMediaItemIndex + 1
        val shuffleEnabled = player.shuffleModeEnabled

        // Insert items immediately after the current item in the window/index space
        player.addMediaItems(insertIndex, items)
        player.prepare()

        if (shuffleEnabled) {
            // Rebuild shuffle order so that newly inserted items are played next
            val timeline = player.currentTimeline
            if (!timeline.isEmpty) {
                val size = timeline.windowCount
                val currentIndex = player.currentMediaItemIndex

                // Newly inserted indices are a contiguous range [insertIndex, insertIndex + items.size)
                val newIndices = (insertIndex until (insertIndex + items.size)).toSet()

                // Collect existing shuffle traversal order excluding current index
                val orderAfter = mutableListOf<Int>()
                var idx = currentIndex
                while (true) {
                    idx = timeline.getNextWindowIndex(idx, Player.REPEAT_MODE_OFF, /*shuffleModeEnabled=*/true)
                    if (idx == C.INDEX_UNSET) break
                    if (idx != currentIndex) orderAfter.add(idx)
                }

                val prevList = mutableListOf<Int>()
                var pIdx = currentIndex
                while (true) {
                    pIdx = timeline.getPreviousWindowIndex(pIdx, Player.REPEAT_MODE_OFF, /*shuffleModeEnabled=*/true)
                    if (pIdx == C.INDEX_UNSET) break
                    if (pIdx != currentIndex) prevList.add(pIdx)
                }
                prevList.reverse() // preserve original forward order

                val existingOrder = (prevList + orderAfter).filter { it != currentIndex && it !in newIndices }

                // Build new shuffle order: current -> newly inserted (in insertion order) -> rest
                val nextBlock = (insertIndex until (insertIndex + items.size)).toList()
                val finalOrder = IntArray(size)
                var pos = 0
                prevList
                    .filter { it !in newIndices }
                    .forEach { if (it in 0 until size) finalOrder[pos++] = it }
                finalOrder[pos++] = currentIndex
                nextBlock.forEach { if (it in 0 until size) finalOrder[pos++] = it }
                orderAfter
                    .filter { it !in newIndices }
                    .forEach { if (pos < size) finalOrder[pos++] = it }

                // Fill any missing indices (safety) to ensure a full permutation
                if (pos < size) {
                    for (i in 0 until size) {
                        if (!finalOrder.contains(i)) {
                            finalOrder[pos++] = i
                            if (pos == size) break
                        }
                    }
                }

                player.setShuffleOrder(DefaultShuffleOrder(finalOrder, System.currentTimeMillis()))
            }
        }
    }

    fun addToQueue(items: List<MediaItem>) {
        if (dataStore.get(PreventDuplicateTracksInQueueKey, false)) {
            val itemIds = items.map { it.mediaId }.toSet()
            val indicesToRemove = mutableListOf<Int>()
            val currentIndex = player.currentMediaItemIndex

            for (i in 0 until player.mediaItemCount) {
                if (i != currentIndex && player.getMediaItemAt(i).mediaId in itemIds) {
                    indicesToRemove.add(i)
                }
            }

            // Remove from highest index to lowest to maintain index stability
            indicesToRemove.sortedDescending().forEach { index ->
                player.removeMediaItem(index)
            }
        }

        // The end of the queue is already the mix when suggestions were added before.
        val lastId = if (player.mediaItemCount > 0) player.getMediaItemAt(player.mediaItemCount - 1).mediaId else null
        if (lastId in automixSongIds) items.forEach { automixSongIds.add(it.mediaId) }

        val played = shuffleKeep()
        player.addMediaItems(items)
        if (player.shuffleModeEnabled) {
            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, true)
            applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst, played)
        }
        player.prepare()
    }

    fun toggleLibrary() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val isInLibrary = it.song.inLibrary != null
                val token = if (isInLibrary) it.song.libraryRemoveToken else it.song.libraryAddToken

                token?.let { feedbackToken ->
                    YouTube.feedback(listOf(feedbackToken))
                }

                database.query {
                    update(it.song.toggleLibrary())
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleLike() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let { librarySong ->
                val songEntity = librarySong.song

                // For podcast episodes, toggle save for later instead of like
                if (songEntity.isEpisode) {
                    toggleEpisodeSaveForLater(songEntity)
                    return@let
                }

                val song = songEntity.toggleLike(syncToYouTube = false)

                updateNotification(isLiked = song.liked)
                updateWidgetUI(player.isPlaying, isLiked = song.liked)

                database.query {
                    update(song)
                    syncUtils.likeSong(song)

                    if (dataStore.get(AutoDownloadOnLikeKey, false) && song.liked) {
                        downloadUtil.download(song.id)
                    }
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun addToTargetPlaylist() {
        scope.launch {
            val currentSong = currentSong.first() ?: return@launch
            val targetPlaylistId = dataStore.get(AndroidAutoTargetPlaylistKey, MediaSessionConstants.TARGET_PLAYLIST_AUTO)

            if (targetPlaylistId == MediaSessionConstants.TARGET_PLAYLIST_AUTO) {
                Handler(Looper.getMainLooper()).post {
                    Toast
                        .makeText(
                            this@MusicService,
                            getString(R.string.android_auto_target_playlist_not_set),
                            Toast.LENGTH_SHORT,
                        ).show()
                }
                return@launch
            }

            val targetPlaylist = database.playlist(targetPlaylistId).first()
            if (targetPlaylist != null) {
                val addToPlaylistPosition =
                    dataStore
                        .get(AddToPlaylistPositionKey, AddToPlaylistPosition.BEGINNING.name)
                        .toEnum(AddToPlaylistPosition.BEGINNING)
                database.addSongsToPlaylist(
                    targetPlaylist,
                    listOf(currentSong.id to null),
                    prepend = addToPlaylistPosition.prepend,
                )
            }
        }
    }

    private suspend fun toggleEpisodeSaveForLater(songEntity: com.metrolist.music.db.entities.SongEntity) {
        val isCurrentlySaved = songEntity.inLibrary != null
        val shouldBeSaved = !isCurrentlySaved

        updateNotification(isLiked = shouldBeSaved)
        updateWidgetUI(player.isPlaying, isLiked = shouldBeSaved)

        // Update database first (optimistic update)
        // Also ensure isEpisode = true so it appears in saved episodes list
        database.query {
            update(
                songEntity.copy(
                    inLibrary = if (isCurrentlySaved) null else java.time.LocalDateTime.now(),
                    isEpisode = true,
                ),
            )
        }
        currentMediaMetadata.value = player.currentMetadata

        // Sync with YouTube (handles login check internally)
        val setVideoId = if (isCurrentlySaved) database.getSetVideoId(songEntity.id)?.setVideoId else null
        syncUtils.saveEpisode(songEntity.id, shouldBeSaved, setVideoId)
    }

    // ---- Keep the queue going with suggested songs ----
    // When the list itself runs out (a song from Quick picks, a playlist or album that ends),
    // songs suggested from the end of the queue are added, so at least MIN_UPCOMING_SONGS songs
    // always come after the playing one and playback never just stops.

    /** The queue whose first songs are still loading in playQueue; nothing is added meanwhile. */
    private var loadingQueue: Queue? = null
    private var upcomingFillJob: Job? = null

    /** The suggestion radio used for [suggestionsOwner], fetched page by page. */
    private var suggestionRadio: YouTubeQueue? = null
    private var suggestionsOwner: Queue? = null
    private val suggestionSeeds = HashSet<String>()

    /** Number of songs that will play after the current one (in shuffle order when it is on), up to [limit]. */
    private fun upcomingSongCount(limit: Int): Int {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return 0
        var index = player.currentMediaItemIndex
        if (index !in 0 until timeline.windowCount) return 0
        var count = 0
        while (count < limit) {
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (index == C.INDEX_UNSET) break
            count++
        }
        return count
    }

    private fun isListenTogetherGuest(): Boolean =
        runCatching {
            listenTogetherManager.role.value == com.metrolist.music.listentogether.RoomRole.GUEST
        }.getOrDefault(false)

    // "Prefer songs over videos" while playing, see SongVersionSwapper.
    private val songVersionSwapper by lazy {
        SongVersionSwapper(
            scope = scope,
            player = { player },
            enabled = dataStore.data.map { it[com.metrolist.music.constants.PreferOfficialSongsKey] ?: true },
            canSwap = { castConnectionHandler?.isCasting?.value != true && !isListenTogetherGuest() },
            isDownloaded = { id ->
                downloadUtil.downloads.value[id]?.state == androidx.media3.exoplayer.offline.Download.STATE_COMPLETED
            },
            onSwap = { oldId, newId -> if (oldId in automixSongIds) automixSongIds.add(newId) },
        )
    }

    private fun ensureUpcomingSongs() {
        if (taskCleared || !playerInitialized.value) return
        if (upcomingFillJob?.isActive == true || loadingQueue != null) return
        if (!cachedAutoLoadMore || player.repeatMode == REPEAT_MODE_ALL) return
        if (player.mediaItemCount == 0 || player.currentMediaItem == null) return
        // A list that still has pages of its own loads those first (see onMediaItemTransition).
        if (currentQueue.hasNextPage()) return
        if (player.currentMetadata?.isEpisode == true || isListenTogetherGuest()) return
        // The list's own YouTube Music mix is still loading: wait for it (getAutomix calls back).
        if (automixJob?.isActive == true) return
        val missing = MIN_UPCOMING_SONGS - upcomingSongCount(MIN_UPCOMING_SONGS)
        if (missing <= 0) return

        val owner = currentQueue
        if (suggestionsOwner !== owner) {
            suggestionsOwner = owner
            suggestionRadio = null
            suggestionSeeds.clear()
        }

        upcomingFillJob =
            scope.launch(SilentHandler) {
                val known = HashSet<String>()
                for (i in 0 until player.mediaItemCount) known.add(player.getMediaItemAt(i).mediaId)
                val found = ArrayList<MediaItem>()
                // First the mix YouTube Music made for this playlist or album (shown under the
                // queue as suggestions), the way YouTube Music goes on when a list ends.
                val mix = automixItems.value
                if (mix.isNotEmpty()) {
                    val taken = HashSet<String>()
                    for (item in mix) {
                        if (found.size >= missing) break
                        if (item.metadata?.isEpisode == true || AiArtistBlocklist.isBlocked(item)) continue
                        if (known.add(item.mediaId)) {
                            found.add(item)
                            taken.add(item.mediaId)
                        }
                    }
                    automixItems.value = automixItems.value.filterNot { it.mediaId in taken }
                }
                var attempts = 0
                while (found.size < missing && attempts < 4) {
                    attempts++
                    val current = suggestionRadio
                    val page =
                        try {
                            if (current != null && current.hasNextPage()) {
                                withContext(Dispatchers.IO) { current.nextPage() }
                            } else {
                                val seed = pickSuggestionSeed() ?: break
                                suggestionSeeds.add(seed)
                                val radio = YouTubeQueue(WatchEndpoint(videoId = seed))
                                suggestionRadio = radio
                                withContext(Dispatchers.IO) { radio.getInitialStatus().items }
                            }
                        } catch (e: Exception) {
                            Timber.tag(TAG).w(e, "Could not fetch suggested songs")
                            suggestionRadio = null
                            emptyList()
                        }
                    page
                        .filterExplicit(cachedHideExplicit)
                        .filterNot { AiArtistBlocklist.isBlocked(it) }
                        .filterVideoSongs(cachedHideVideoSongs)
                        .forEach { item ->
                            if (item.metadata?.isEpisode != true && known.add(item.mediaId)) found.add(item)
                        }
                }
                if (found.isEmpty() || currentQueue !== owner || player.mediaItemCount == 0) return@launch
                found.forEach { automixSongIds.add(it.mediaId) }
                val played = shuffleKeep()
                player.addMediaItems(found)
                if (player.shuffleModeEnabled) {
                    applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, cachedShufflePlaylistFirst, played)
                }
            }
    }

    /** The last song in play order that has not been used for suggestions yet. */
    private fun pickSuggestionSeed(): String? {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return player.currentMetadata?.id
        val shuffle = player.shuffleModeEnabled
        var index = timeline.getLastWindowIndex(shuffle)
        var steps = 0
        while (index != C.INDEX_UNSET && steps < 50) {
            val item = player.getMediaItemAt(index)
            if (item.metadata?.isEpisode != true && item.mediaId !in suggestionSeeds) return item.mediaId
            index = timeline.getPreviousWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
            steps++
        }
        return null
    }

    private fun showRadioStartedToast() {
        Toast.makeText(this, getString(R.string.radio_started), Toast.LENGTH_SHORT).show()
    }

    fun toggleStartRadio() {
        startRadioSeamlessly()
    }

    private fun seedLoudnessCacheFromPrefs() {
        val prefs = startupPrefs!!
        normalizationEnabledCached = prefs[AudioNormalizationKey] ?: false
        loudnessLevelCached = prefs[LoudnessLevelKey].toEnum(LoudnessLevel.BALANCED)

        Timber.tag(TAG).d(
            "Seeded loudness cache: normalization=$normalizationEnabledCached, level=$loudnessLevelCached"
        )
    }

    private fun applyCachedAudioNormalizationNow() {
        if (isCrossfading) return
        val processor = playerNormalizationProcessors[player] ?: return
        try {
            val gain = cachedNormalizationGainMb
            if (cachedNormalizationMediaId == player.currentMediaItem?.mediaId &&
                cachedNormalizationEnabled &&
                gain != null
            ) {
                processor.setTargetGain(gain)
                processor.enabled = true
            } else {
                processor.enabled = false
            }
        } catch (e: Exception) {
            reportException(e)
            processor.enabled = false
        }
    }

    private fun applyAudioNormalization(
        processor: VolumeNormalizationAudioProcessor,
        mediaId: String,
        loudnessDb: Double?,
        perceptualLoudnessDb: Double?,
        updateCache: Boolean,
    ) {
        val gain =
            if (normalizationEnabledCached) {
                normalizationGainMb(loudnessDb, perceptualLoudnessDb, loudnessLevelCached.targetLufs)
            } else {
                null
            }

        if (gain != null) {
            processor.setTargetGain(gain)
            processor.enabled = true
        } else {
            processor.setTargetGain(0)
            processor.enabled = false
        }

        if (updateCache) {
            if (armedNextSongMediaId == mediaId) {
                armedNextSongMediaId = null
                processor.clearNextSongGain()
            }
            cachedNormalizationMediaId = mediaId
            cachedNormalizationGainMb = gain
            cachedNormalizationEnabled = gain != null
        }
    }

    /** The song whose gain is armed to switch in at the first sample of its audio. */
    private var armedNextSongMediaId: String? = null

    /** Loudness of songs loaded ahead of the current one, by media id. */
    private val upcomingLoudness = java.util.concurrent.ConcurrentHashMap<String, Pair<Double?, Double?>>()

    /** Sets the new song's gain at once when it starts, if its loudness is already known. */
    private fun applyUpcomingNormalizationNow(mediaId: String?) {
        if (::player.isInitialized && armedNextSongMediaId != null && armedNextSongMediaId != mediaId) {
            // Skipped somewhere else: the armed gain belongs to a song that is no longer next.
            armedNextSongMediaId = null
            playerNormalizationProcessors[player]?.clearNextSongGain()
        }
        if (mediaId == null || isCrossfading || !::player.isInitialized) return
        val (loudnessDb, perceptualLoudnessDb) = upcomingLoudness.remove(mediaId) ?: return
        val processor = playerNormalizationProcessors[player] ?: return
        try {
            applyAudioNormalization(
                processor = processor,
                mediaId = mediaId,
                loudnessDb = loudnessDb,
                perceptualLoudnessDb = perceptualLoudnessDb,
                updateCache = true,
            )
        } catch (e: Exception) {
            reportException(e)
        }
    }

    private fun applyAudioNormalizationBeforePlayback(
        processor: VolumeNormalizationAudioProcessor,
        playerProvider: () -> ExoPlayer?,
        mediaId: String,
        loudnessDb: Double?,
        perceptualLoudnessDb: Double?,
        preserveCachedIfMissing: Boolean = false,
    ) = runBlocking(Dispatchers.Main.immediate) {
        val targetPlayer = playerProvider() ?: return@runBlocking
        if (playerNormalizationProcessors[targetPlayer] !== processor) return@runBlocking
        if (targetPlayer.currentMediaItem?.mediaId != mediaId) {
            // The next song is loaded ahead of time: keep its loudness so its gain can be set the
            // moment it starts, instead of after a database read a few seconds in.
            if (loudnessDb != null || perceptualLoudnessDb != null) {
                upcomingLoudness[mediaId] = loudnessDb to perceptualLoudnessDb
            }
            // Also hand the gain to the audio processor so it switches at the very first sample
            // of the next song, not when the app hears about the song change a moment later.
            val nextIndex = targetPlayer.nextMediaItemIndex
            val isNextSong = nextIndex != C.INDEX_UNSET &&
                targetPlayer.getMediaItemAt(nextIndex).mediaId == mediaId
            if (isNextSong && ::player.isInitialized && targetPlayer === player && !isCrossfading) {
                val gain =
                    if (normalizationEnabledCached && (loudnessDb != null || perceptualLoudnessDb != null)) {
                        normalizationGainMb(loudnessDb, perceptualLoudnessDb, loudnessLevelCached.targetLufs)
                    } else {
                        null
                    }
                if (gain != null) {
                    processor.setNextSongGain(gain)
                    armedNextSongMediaId = mediaId
                } else if (armedNextSongMediaId != null && armedNextSongMediaId != mediaId) {
                    // The queue changed after another song was loaded ahead.
                    armedNextSongMediaId = null
                    processor.clearNextSongGain()
                }
            }
            return@runBlocking
        }

        val isCurrentPlayer = ::player.isInitialized && targetPlayer === player
        if (preserveCachedIfMissing &&
            loudnessDb == null &&
            perceptualLoudnessDb == null &&
            isCurrentPlayer &&
            cachedNormalizationMediaId == mediaId
        ) {
            return@runBlocking
        }
        if (isCurrentPlayer) {
            loudnessSetupGeneration++
            loudnessSetupJob?.cancel()
            loudnessSetupJob = null
        }
        applyAudioNormalization(
            processor = processor,
            mediaId = mediaId,
            loudnessDb = loudnessDb,
            perceptualLoudnessDb = perceptualLoudnessDb,
            updateCache = isCurrentPlayer,
        )
    }

    private fun setupAudioNormalization() {
        val requestGeneration = ++loudnessSetupGeneration
        loudnessSetupJob?.cancel()

        loudnessSetupJob = scope.launch {
            try {
                val currentMediaId = withContext(Dispatchers.Main) {
                    player.currentMediaItem?.mediaId
                }

                val normalizeAudio = normalizationEnabledCached

                if (normalizeAudio && currentMediaId != null) {
                    val format = withContext(Dispatchers.IO) {
                        database.format(currentMediaId).first()
                    }

                    Timber.tag(TAG).d("Audio normalization enabled: $normalizeAudio")

                    withContext(Dispatchers.Main) {
                        if (!isActive || requestGeneration != loudnessSetupGeneration) return@withContext
                        if (player.currentMediaItem?.mediaId != currentMediaId) return@withContext

                        val processor = playerNormalizationProcessors[player] ?: return@withContext
                        if (format != null || cachedNormalizationMediaId != currentMediaId) {
                            applyAudioNormalization(
                                processor = processor,
                                mediaId = currentMediaId,
                                loudnessDb = format?.loudnessDb,
                                perceptualLoudnessDb = format?.perceptualLoudnessDb,
                                updateCache = true,
                            )
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        if (!isActive || requestGeneration != loudnessSetupGeneration) return@withContext
                        cachedNormalizationMediaId = null
                        cachedNormalizationGainMb = null
                        cachedNormalizationEnabled = false
                        armedNextSongMediaId = null
                        playerNormalizationProcessors.values.forEach {
                            it.clearNextSongGain()
                            it.enabled = false
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportException(e)
                playerNormalizationProcessors.values.forEach { it.enabled = false }
            }
        }
    }

    private fun openAudioEffectSession() {
        val audioSessionId = player.audioSessionId
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            return
        }

        if (isAudioEffectSessionOpened && openedAudioEffectSessionId == audioSessionId) {
            return
        }

        if (isAudioEffectSessionOpened && openedAudioEffectSessionId > 0) {
            closeAudioEffectSession(sessionIdOverride = openedAudioEffectSessionId, clearNormalizationCache = false)
        }

        isAudioEffectSessionOpened = true
        openedAudioEffectSessionId = audioSessionId

        sendBroadcast(
            Intent(android.media.audiofx.AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(android.media.audiofx.AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                putExtra(android.media.audiofx.AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(android.media.audiofx.AudioEffect.EXTRA_CONTENT_TYPE, android.media.audiofx.AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession(sessionIdOverride: Int? = null, clearNormalizationCache: Boolean = true) {
        val sessionIdToClose = sessionIdOverride ?: openedAudioEffectSessionId

        loudnessSetupGeneration++
        loudnessSetupJob?.cancel()
        loudnessSetupJob = null

        // Guard: only release/reset state if closing the currently active session
        val isClosingCurrentSession =
            isAudioEffectSessionOpened &&
                    openedAudioEffectSessionId != C.AUDIO_SESSION_ID_UNSET &&
                    sessionIdToClose == openedAudioEffectSessionId

        if (isClosingCurrentSession) {

            isAudioEffectSessionOpened = false
            openedAudioEffectSessionId = C.AUDIO_SESSION_ID_UNSET
        }

        if (sessionIdToClose != C.AUDIO_SESSION_ID_UNSET && sessionIdToClose > 0) {
            sendBroadcast(
                Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionIdToClose)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                },
            )
        }
    }

    private var previousMediaItemIndex = C.INDEX_UNSET
    private var previousEpisodeId: String? = null

    // Tracks the mediaId that was playing immediately before the current
    // onMediaItemTransition call, so we can decide whether IT finished
    // naturally (and is therefore safe to mark as fully cached).
    private var lastTransitionedMediaId: String? = null

    // Ids of the songs played in this queue, oldest first (the current one is not in it). Turning
    // shuffle on keeps these before the current song, in this order.
    private val playedLog = ArrayList<String>()
    private var previousEpisodePosition: Long = 0L

    /**
     * Save podcast episode playback position to database.
     * Only saves if the item is an episode and position is meaningful (> 3 seconds).
     */
    private fun saveEpisodePosition(
        episodeId: String,
        positionMs: Long,
    ) {
        if (positionMs < 3000) return // Don't save if less than 3 seconds played
        scope.launch(Dispatchers.IO + SilentHandler) {
            database.updatePlaybackPosition(episodeId, positionMs)
            Timber.tag(TAG).d("Saved episode position: $episodeId at ${positionMs}ms")
        }
    }

    /**
     * Restore podcast episode playback position from database.
     * Seeks to saved position if available.
     */
    private fun restoreEpisodePosition(episodeId: String) {
        scope.launch(Dispatchers.IO + SilentHandler) {
            val savedPosition = database.getPlaybackPosition(episodeId)
            if (savedPosition != null && savedPosition > 0) {
                withContext(Dispatchers.Main) {
                    if (player.currentMediaItem?.mediaId == episodeId) {
                        player.seekTo(savedPosition)
                        Timber.tag(TAG).d("Restored episode position: $episodeId to ${savedPosition}ms")
                    }
                }
            }
        }
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        // The new song's volume level first, before anything else here.
        applyUpcomingNormalizationNow(mediaItem?.mediaId)
        // Only natural completion transitions mark the previous track as fully cached,
        // never a manual skip or seek. Read lastTransitionedMediaId before replacing it.
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
        ) {
            lastTransitionedMediaId?.let { previousId ->
                scope.launch(Dispatchers.IO) { markCachedIfFullyDownloaded(previousId) }
            }
        }
        val newMediaId = mediaItem?.mediaId
        if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
            lastTransitionedMediaId?.takeIf { it != newMediaId }?.let { previousId ->
                playedLog.remove(previousId)
                playedLog.add(previousId)
                if (playedLog.size > 500) playedLog.removeAt(0)
            }
        }
        newMediaId?.let { playedLog.remove(it) }
        lastTransitionedMediaId = newMediaId
        newMediaId?.let { pinnedNextIds.remove(it) }
        if (isTempoShuffling) tempoShuffler.refresh()
        newMediaId?.let(songUrlCache::clientName)?.let { currentStreamClient.value = it }
        initialBufferRecoveryJob?.cancel()
        initialBufferRecoveryJob = null
        initialBufferRecoveryAttemptedMediaId = null
        retryJob?.cancel()
        retryJob = null
        updateInitialBufferRecovery(player.playbackState)

        previousEpisodeId?.let { episodeId ->
            if (previousEpisodePosition > 0) {
                saveEpisodePosition(episodeId, previousEpisodePosition)
            }
        }
        previousEpisodeId = null
        previousEpisodePosition = 0L

        val newMetadata = mediaItem?.metadata
        if (newMetadata?.isEpisode == true) {
            previousEpisodeId = newMetadata.id
            scope.launch {
                delay(100)
                restoreEpisodePosition(newMetadata.id)
            }
        }

        // Force Repeat One if the player ignored it and auto-advanced
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            if (player.repeatMode == REPEAT_MODE_ONE &&
                previousMediaItemIndex != C.INDEX_UNSET &&
                previousMediaItemIndex != player.currentMediaItemIndex
            ) {
                player.seekTo(previousMediaItemIndex, 0)
            }
        }
        previousMediaItemIndex = player.currentMediaItemIndex

        lastPlaybackSpeed = -1.0f // force update song

        setupAudioNormalization()

        scrobbleManager?.onSongStop()
        if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
            scrobbleManager?.onSongStart(player.currentMetadata, duration = player.duration)
        }

        // Skip if this change was triggered by Cast sync (to prevent loops)
        if (castConnectionHandler?.isCasting?.value == true &&
            castConnectionHandler?.isSyncingFromCast != true &&
            mediaItem != null
        ) {
            val metadata = mediaItem.metadata
            if (metadata != null) {
                // Try to navigate to the item if it's already in Cast queue
                // This avoids a full reload which causes the widget to refresh
                val navigated = castConnectionHandler?.navigateToMediaIfInQueue(metadata.id) ?: false
                if (!navigated) {
                    castConnectionHandler?.loadMedia(metadata)
                }
            }
        }

        if (cachedAutoLoadMore &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            // With shuffle on, the place in the list says nothing about how many songs are left.
            (player.mediaItemCount - player.currentMediaItemIndex <= MIN_UPCOMING_SONGS || upcomingSongCount(MIN_UPCOMING_SONGS) < MIN_UPCOMING_SONGS) &&
            currentQueue.hasNextPage() &&
            !(cachedDisableLoadMoreWhenRepeatAll && player.repeatMode == REPEAT_MODE_ALL)
        ) {
            val queue = currentQueue
            scope.launch(SilentHandler) {
                val mediaItems =
                    withContext(Dispatchers.IO) {
                        queue
                            .nextPage()
                            .filterExplicit(cachedHideExplicit)
                            .let { items -> if (queue is YouTubeQueue) items.filterNot { AiArtistBlocklist.isBlocked(it) } else items }
                            .filterVideoSongs(cachedHideVideoSongs)
                    }
                if (currentQueue === queue && player.playbackState != STATE_IDLE && mediaItems.isNotEmpty()) {
                    markSuggestions(queue, mediaItems)
                    val played = shuffleKeep()
                    player.addMediaItems(mediaItems)
                    if (player.shuffleModeEnabled) {
                        applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, cachedShufflePlaylistFirst, played)
                    }
                }
            }
        }

        if (cachedPersistentQueue) {
            saveQueueToDisk()
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        updateInitialBufferRecovery(playbackState)

        if (playbackState == Player.STATE_ENDED) {
            player.currentMediaItem?.mediaId?.let { mediaId ->
                scope.launch(Dispatchers.IO) { markCachedIfFullyDownloaded(mediaId) }
            }

            // Check sleep timer guard - don't autoplay/repeat if sleep timer will pause
            val timer = sleepTimer ?: return
            if (timer.isActive && timer.pauseWhenSongEnd) {
                return
            }

            val repeatMode = player.repeatMode

            if (player.playWhenReady && repeatMode == REPEAT_MODE_ALL && player.mediaItemCount > 0) {
                player.seekTo(0, 0)
                player.prepare()
                player.play()
                return
            }

            if (player.playWhenReady && repeatMode == REPEAT_MODE_ONE) {
                player.seekTo(player.currentMediaItemIndex, 0)
                player.prepare()
                player.play()
                return
            }

            if (player.playWhenReady && cachedAutoplay && player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                if (castConnectionHandler?.isCasting?.value != true) {
                    player.play()
                }
            }
        }

        // Save state when playback state changes (but not during silence skipping)
        if (cachedPersistentQueue && !isSilenceSkipping) {
            saveQueueToDisk()
        }

        if (playbackState == Player.STATE_READY) {
            consecutivePlaybackErr = 0
            retryCount = 0
            waitingForNetworkConnection.value = false
            retryJob?.cancel()

            player.currentMediaItem?.mediaId?.let { mediaId ->
                resetRetryCount(mediaId)
                Timber.tag(TAG).d("Playback successful for $mediaId, reset retry count")
            }
            scheduleCrossfade()
        }

        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
            scrobbleManager?.onSongStop()
        }
    }

    override fun onPlayWhenReadyChanged(
        playWhenReady: Boolean,
        reason: Int,
    ) {
        // Safety net: if local player tries to start while casting, immediately pause it
        if (playWhenReady && castConnectionHandler?.isCasting?.value == true) {
            player.pause()
            return
        }

        if (playWhenReady) hasPlayed.value = true

        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
            if (playWhenReady) {
                isPausedByVolumeMute = false
            }

            if (!playWhenReady && !isPausedByVolumeMute) {
                wasPlayingBeforeVolumeMute = false
            }
        }

        if (!playWhenReady) {
            val currentMetadata = player.currentMediaItem?.metadata
            if (currentMetadata?.isEpisode == true && player.currentPosition > 0) {
                saveEpisodePosition(currentMetadata.id, player.currentPosition)
                previousEpisodePosition = player.currentPosition
            }
        }

        if (playWhenReady) {
            applyCachedAudioNormalizationNow()
        }

        updateInitialBufferRecovery(player.playbackState)
    }

    private fun updateInitialBufferRecovery(
        @Player.State playbackState: Int,
    ) {
        val mediaId = player.currentMediaItem?.mediaId
        val shouldWatch =
            playbackState == Player.STATE_BUFFERING &&
                player.playWhenReady &&
                player.currentPosition < INITIAL_BUFFER_RECOVERY_POSITION_MS &&
                mediaId != null &&
                initialBufferRecoveryAttemptedMediaId != mediaId

        if (!shouldWatch) {
            initialBufferRecoveryJob?.cancel()
            initialBufferRecoveryJob = null
            return
        }
        if (initialBufferRecoveryJob?.isActive == true) return

        initialBufferRecoveryJob =
            scope.launch {
                // While audio keeps arriving the connection is only slow: starting over would throw
                // away what is already here. Only a stream that sends nothing is replaced.
                do {
                    val receivedBefore = streamBytesReceived.get()
                    delay(INITIAL_BUFFER_RECOVERY_DELAY_MS)
                } while (streamBytesReceived.get() > receivedBefore)
                if (player.playbackState != Player.STATE_BUFFERING ||
                    !player.playWhenReady ||
                    player.currentPosition >= INITIAL_BUFFER_RECOVERY_POSITION_MS ||
                    player.currentMediaItem?.mediaId != mediaId
                ) {
                    return@launch
                }

                // Offline, a fresh stream wouldn't load either; don't blame (and exclude) the client.
                if (!isNetworkConnected.value) return@launch
                initialBufferRecoveryAttemptedMediaId = mediaId
                val failedStreamClient = songUrlCache.clientName(mediaId)
                Timber.tag(TAG).w(
                    "Initial stream stalled, refreshing mediaId=%s client=%s",
                    mediaId,
                    failedStreamClient ?: "unknown",
                )
                performAggressiveCacheClear(mediaId)
                refreshStreamAndRetry(
                    mediaId = mediaId,
                    failedStreamClient = failedStreamClient,
                    refreshCipherConfig = false,
                    retryReason = "initial buffer stall",
                )
            }
    }

    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
            )
        ) {
            scheduleCrossfade()
            val isBufferingOrReady =
                player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (isBufferingOrReady && player.playWhenReady) {
                val focusGranted = requestAudioFocus()
                if (focusGranted) {
                    openAudioEffectSession()
                }
            } else if (player.playbackState == Player.STATE_IDLE) {
                closeAudioEffectSession()
            }
        }
        if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
        }
        if (events.containsAny(EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) {
            lyricsPrefetchQueueVersion.value++
        }
        if (events.contains(EVENT_TIMELINE_CHANGED) && isTempoShuffling) tempoShuffler.onQueueChanged()
        if (events.containsAny(
                EVENT_TIMELINE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                Player.EVENT_REPEAT_MODE_CHANGED,
            )
        ) {
            ensureUpcomingSongs()
            songVersionSwapper.check()
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            if (isTempoShuffling) tempoShuffler.refresh()
            updateWidgetUI(player.isPlaying)
            if (player.isPlaying) {
                discordIntentionalDisconnect = false
                screenOffHandler.removeCallbacks(screenOffTimeout)
                screenOffHandler.removeCallbacks(pauseTimeout)
                startWidgetUpdates()
            } else {
                stopWidgetUpdates()
                if (isScreenOff) {
                    screenOffHandler.removeCallbacks(screenOffTimeout)
                    screenOffHandler.postDelayed(screenOffTimeout, 600_000)
                } else {
                    screenOffHandler.postDelayed(pauseTimeout, 60_000)
                }
            }
        }

        if (events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_IS_PLAYING_CHANGED,
            )
        ) {
            syncDiscordState()
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            scrobbleManager?.onPlayerStateChanged(player.isPlaying, player.currentMetadata, duration = player.duration)
        }
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        if (!shuffleModeEnabled) setTempoShuffle(false)
        updateNotification()
        if (shuffleModeEnabled) {
            if (player.mediaItemCount == 0) return

            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, true)
            val currentIndex = player.currentMediaItemIndex
            val totalCount = player.mediaItemCount

            applyShuffleOrder(currentIndex, totalCount, shufflePlaylistFirst, playedLogKeep())
        }

        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            scope.launch {
                safeDataStoreEdit { settings ->
                    settings[ShuffleModeKey] = shuffleModeEnabled
                }
            }
        }

        if (cachedPersistentQueue) {
            saveQueueToDisk()
        }
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateNotification()
        scope.launch {
            safeDataStoreEdit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }

        if (cachedPersistentQueue) {
            saveQueueToDisk()
        }
    }

    /** What a new shuffle order must leave alone: window uids of the played songs, oldest first, and of the next song. */
    private class ShuffleKeep(val played: List<Any>, val next: Any? = null)

    /**
     * The songs before the current one in shuffle order, and the one right after it. Take it
     * BEFORE adding songs: the player drops new songs at random places in the shuffle order, also
     * among the ones already played, and uids survive the index shifts of an insert.
     */
    private fun shuffleKeep(): ShuffleKeep? {
        val timeline = player.currentTimeline
        val currentIndex = player.currentMediaItemIndex
        if (!player.shuffleModeEnabled || timeline.isEmpty || currentIndex !in 0 until timeline.windowCount) {
            return null
        }
        val played = ArrayList<Any>()
        val window = Timeline.Window()
        var index = currentIndex
        while (played.size < timeline.windowCount) {
            index = timeline.getPreviousWindowIndex(index, REPEAT_MODE_OFF, true)
            if (index == C.INDEX_UNSET || index == currentIndex) break
            played.add(timeline.getWindow(index, window).uid)
        }
        val nextIndex = timeline.getNextWindowIndex(currentIndex, REPEAT_MODE_OFF, true)
        val next = if (nextIndex == C.INDEX_UNSET) null else timeline.getWindow(nextIndex, window).uid
        return ShuffleKeep(played.asReversed(), next)
    }

    /** The songs really played in this queue, oldest first. */
    private fun playedLogKeep(): ShuffleKeep? {
        val timeline = player.currentTimeline
        if (playedLog.isEmpty() || timeline.isEmpty) return null
        val currentIndex = player.currentMediaItemIndex
        val uidsById = HashMap<String, ArrayDeque<Any>>()
        val window = Timeline.Window()
        for (index in 0 until timeline.windowCount) {
            if (index == currentIndex) continue
            timeline.getWindow(index, window)
            uidsById.getOrPut(window.mediaItem.mediaId) { ArrayDeque() }.addLast(window.uid)
        }
        return ShuffleKeep(playedLog.mapNotNull { uidsById[it]?.removeFirstOrNull() })
    }

    /**
     * Shuffles the songs still to come, with the current song right before them. With [keep], the
     * played songs stay before the current one in their order and the next song stays next, so
     * the played part of the queue never changes and going back still works.
     */
    private fun applyShuffleOrder(
        currentIndex: Int,
        totalCount: Int,
        shufflePlaylistFirst: Boolean,
        keep: ShuffleKeep? = null,
    ) {
        if (totalCount == 0) return
        if (keep == null) {
            buildShuffleOrder(currentIndex, totalCount, shufflePlaylistFirst) { it }
            return
        }
        val timeline = player.currentTimeline
        val indexByUid = HashMap<Any, Int>()
        val window = Timeline.Window()
        for (index in 0 until minOf(totalCount, timeline.windowCount)) {
            indexByUid[timeline.getWindow(index, window).uid] = index
        }
        val played = LinkedHashSet<Int>()
        keep.played.forEach { uid -> indexByUid[uid]?.let { if (it != currentIndex) played.add(it) } }
        val next = keep.next?.let { indexByUid[it] }?.takeIf { it != currentIndex && it !in played }
        // buildShuffleOrder hands over the current song first, then everything else.
        buildShuffleOrder(currentIndex, totalCount, shufflePlaylistFirst) { order ->
            val result = ArrayList<Int>(order.size)
            result.addAll(played)
            result.add(currentIndex)
            next?.let { result.add(it) }
            order.forEach { if (it != currentIndex && it != next && it !in played) result.add(it) }
            result.toIntArray()
        }
    }

    private fun buildShuffleOrder(
        currentIndex: Int,
        totalCount: Int,
        shufflePlaylistFirst: Boolean,
        finish: (IntArray) -> IntArray,
    ) {
        val order =
            shuffledPlayOrder(currentIndex, totalCount) { index ->
                shufflePlaylistFirst && player.getMediaItemAt(index).mediaId in automixSongIds
            }
        player.setShuffleOrder(DefaultShuffleOrder(finish(order), System.currentTimeMillis()))
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        super.onPlaybackParametersChanged(playbackParameters)
        // The small tempo changes of a DJ transition are not the user's.
        if (djSpeed?.isInCharge == true) return
        if (playbackParameters.speed != lastPlaybackSpeed) {
            Timber.tag("DiscordSvc").d("onPlaybackParametersChanged: speed changed %s -> %s", lastPlaybackSpeed, playbackParameters.speed)
            lastPlaybackSpeed = playbackParameters.speed
            DiscordRpcManager.notifySettingsChanged()
            scope.launch {
                delay(1000)
                if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
                    syncDiscordState()
                }
            }
        }
    }

    /**
     * Extracts the HTTP response code from an error's cause chain.
     * Returns null if no HTTP response code is found.
     */
    private fun getHttpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    /**
     * Checks if the error is caused by an expired/forbidden URL (HTTP 403 or 410).
     * This typically happens when a YouTube stream URL expires.
     */
    private fun isExpiredUrlError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 403 || responseCode == 410
    }

    /**
     * Checks if the error is a Range Not Satisfiable error (HTTP 416).
     * This happens when cached data doesn't match the actual stream size.
     */
    private fun isRangeNotSatisfiableError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 416
    }

    /**
     * Checks if the error is a "page needs to be reloaded" error.
     * This is a YouTube-specific error that requires refreshing the stream.
     */
    private fun isPageReloadError(error: PlaybackException): Boolean {
        val errorMessage = error.message?.lowercase() ?: ""
        val causeMessage = error.cause?.message?.lowercase() ?: ""
        val innerCauseMessage =
            error.cause
                ?.cause
                ?.message
                ?.lowercase() ?: ""

        val reloadKeywords =
            listOf(
                "page needs to be reloaded",
                "pagina deve essere ricaricata",
                "la pagina deve essere ricaricata",
                "page must be reloaded",
                "reload",
                "ricaricata",
            )

        return reloadKeywords.any { keyword ->
            errorMessage.contains(keyword) ||
                causeMessage.contains(keyword) ||
                innerCauseMessage.contains(keyword)
        }
    }

    private fun isIoOrResolveError(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_REMOTE_ERROR ||
            error.errorCode in 2000..2999

    /** The connection is gone, or the failure itself is a timeout/dropped connection rather than a YouTube answer. */
    private fun isConnectionProblem(error: PlaybackException): Boolean {
        if (isAudioRendererError(error) || isFileNotFoundError(error)) return false
        if (!isNetworkConnected.value && isIoOrResolveError(error)) return true
        return NetworkFailureDetector.isNetworkFailure(error)
    }

    private fun isNetworkRelatedError(error: PlaybackException): Boolean {
        // Don't treat specific errors as network errors - they need special handling
        if (isExpiredUrlError(error) || isRangeNotSatisfiableError(error) || isPageReloadError(error)) {
            return false
        }
        return error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            error.cause is java.net.ConnectException ||
            error.cause is java.net.UnknownHostException ||
            (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
    }

    /**
     * Checks if the error is caused by AudioTrack write or initialization failures.
     * These errors indicate the audio renderer is in a corrupted/invalid state.
     */
    private fun isAudioRendererError(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
            (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
            (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED

    /**
     * Checks if the error is an IO_FILE_NOT_FOUND (ENOENT).
     *
     * In practice this surfaces when the player cache reports a chunk as cached
     * but the backing file has been evicted/removed (e.g. LRU eviction racing
     * with a buffer read, an external cache wipe, or partial corruption).
     * CacheDataSource then falls back to the upstream DefaultDataSource with a
     * URI that is just the bare mediaId (no scheme), which is interpreted as a
     * local file path and fails to open.
     */
    private fun isFileNotFoundError(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
            (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND

    private fun isRemotePlaybackError(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_REMOTE_ERROR

    private fun isStreamClientError(error: PlaybackException): Boolean =
        error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ||
            error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)

        if (!playerInitialized.value) {
            Timber.tag(TAG).e(error, "Player error occurred but player not initialized")
            return
        }

        val mediaId = player.currentMediaItem?.mediaId
        val failedStreamClient = mediaId?.let(songUrlCache::clientName)
        Timber
            .tag(TAG)
            .w(error, "Player error occurred for $mediaId: errorCode=${error.errorCode}, message=${error.message}")
        reportException(error)

        // A weak or missing connection is not the song's fault: keep the song and try it again
        // (backing off, and resuming on reconnect) instead of counting it toward the skip limit.
        if (isConnectionProblem(error)) {
            Timber.tag(TAG).d("Connection problem (connected=${isNetworkConnected.value}), retrying the same song")
            stallTracker.onConnectionError()
            waitOnNetworkError()
            return
        }

        if (mediaId != null && hasExceededRetryLimit(mediaId)) {
            Timber.tag(TAG).w("Song $mediaId has exceeded retry limit, skipping")
            markSongAsFailed(mediaId)
            handleFinalFailure()
            return
        }

        if (mediaId != null) {
            performAggressiveCacheClear(mediaId)
        }

        when {
            isAudioRendererError(error) -> {
                Timber.tag(TAG).d("AudioTrack error detected (${error.errorCode}), performing safe recovery")
                handleAudioRendererError(mediaId)
                return
            }

            isRangeNotSatisfiableError(error) -> {
                Timber.tag(TAG).d("Range Not Satisfiable (416) detected, performing strict recovery")
                handleRangeNotSatisfiableError(mediaId)
                return
            }

            isPageReloadError(error) -> {
                Timber.tag(TAG).d("Page reload error detected, performing strict recovery")
                handlePageReloadError(mediaId)
                return
            }

            isExpiredUrlError(error) -> {
                Timber.tag(TAG).d("Expired URL (403/410) detected, refreshing stream URL")
                handleExpiredUrlError(mediaId, failedStreamClient)
                return
            }

            isFileNotFoundError(error) -> {
                Timber.tag(TAG).d("Cache file missing (ENOENT) detected, refreshing stream")
                handleFileNotFoundError(mediaId)
                return
            }

            isRemotePlaybackError(error) -> {
                Timber.tag(TAG).d("Remote playback error detected (${error.errorCode}), refreshing stream URL")
                handleExpiredUrlError(mediaId, failedStreamClient)
                return
            }

            !isNetworkConnected.value -> {
                Timber.tag(TAG).d("No internet connection, waiting for connection")
                waitOnNetworkError()
                return
            }

            isNetworkRelatedError(error) -> {
                Timber.tag(TAG).d("Network-related error detected while connected, attempting recovery")
                handleGenericIOError(mediaId)
                return
            }

            isStreamClientError(error) -> {
                Timber.tag(TAG).d("Stream client error detected (${error.errorCode}), trying the next client")
                handleStreamClientError(mediaId, failedStreamClient)
                return
            }
        }

        if (dataStore.get(AutoSkipNextOnErrorKey, false)) {
            Timber.tag(TAG).d("Auto-skipping to next track due to unrecoverable error")
            skipOnError()
        } else {
            Timber.tag(TAG).d("Stopping playback due to unrecoverable error")
            stopOnError()
        }
    }

    /**
     * Performs aggressive cache clearing for a media item.
     * Clears both player cache and download cache, plus URL cache.
     */
    private fun performAggressiveCacheClear(mediaId: String) {
        Timber.tag(TAG).d("Performing aggressive cache clear")

        songUrlCache.invalidate(mediaId)

        try {
            playerCache.removeResource(mediaId)
            Timber.tag(TAG).d("Cleared player cache")
        } catch (e: Exception) {
            Timber.tag(TAG).e("Failed to clear player cache type=${e::class.simpleName ?: "unknown"}")
        }
    }

    /**
     * Checks if a song has exceeded the retry limit.
     */
    private fun hasExceededRetryLimit(mediaId: String): Boolean {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        return currentRetries >= MAX_RETRY_PER_SONG
    }

    /**
     * Increments the retry count for a song.
     */
    private fun incrementRetryCount(mediaId: String) {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        currentMediaIdRetryCount[mediaId] = currentRetries + 1
        Timber.tag(TAG).d("Retry count for $mediaId: ${currentRetries + 1}/$MAX_RETRY_PER_SONG")
    }

    /**
     * Resets the retry count for a song (called on successful playback).
     */
    private fun resetRetryCount(mediaId: String) {
        currentMediaIdRetryCount.remove(mediaId)
        recentlyFailedSongs.remove(mediaId)
    }

    /**
     * Marks a song as failed to prevent further retry attempts.
     */
    private fun markSongAsFailed(mediaId: String) {
        recentlyFailedSongs.add(mediaId)
        currentMediaIdRetryCount.remove(mediaId)

        failedSongsClearJob?.cancel()
        failedSongsClearJob =
            scope.launch {
                delay(5 * 60 * 1000L) // 5 minutes
                recentlyFailedSongs.clear()
                Timber.tag(TAG).d("Cleared recently failed songs list")
            }
    }

    /**
     * Handles AudioTrack errors (write failed, init failed) with safe recovery.
     * These errors indicate the audio renderer is corrupted and needs careful reset.
     */
    private fun handleAudioRendererError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob =
            scope.launch {
                try {
                    player.pause()
                    Timber.tag(TAG).d("Paused playback due to AudioTrack error")

                    // Wait longer for audio renderer to settle before retry
                    // This prevents the renderer from continuing to fail in a loop
                    delay(RETRY_DELAY_MS * 3) // 3 seconds instead of 1 second

                    if (!playerInitialized.value) {
                        Timber.tag(TAG).w("Player no longer initialized, aborting AudioTrack recovery")
                        return@launch
                    }

                    val currentIndex = player.currentMediaItemIndex
                    if (currentIndex != C.INDEX_UNSET) {
                        // Seek to current position to force a clean audio renderer reinit
                        val currentPosition = player.currentPosition
                        player.seekTo(currentIndex, currentPosition)
                        player.prepare()

                        Timber.tag(TAG).d("Retrying playback for $mediaId after AudioTrack error")

                        if (wasPlayingBeforeAudioFocusLoss && !shortsOpen) {
                            delay(500) // Brief delay to allow renderer to be ready
                            if (hasAudioFocus && playerInitialized.value) {
                                if (castConnectionHandler?.isCasting?.value != true) {
                                    player.play()
                                }
                            }
                        }
                    } else {
                        Timber.tag(TAG).w("Invalid media item index during AudioTrack recovery")
                        handleFinalFailure()
                    }
                } catch (e: Exception) {
                    Timber.tag(TAG).e(e, "Error during AudioTrack error recovery")
                    handleFinalFailure()
                }
            }
    }

    /**
     * Handles Range Not Satisfiable (416) errors with strict recovery.
     * This error occurs when cached data doesn't match the actual stream size.
     */
    private fun handleRangeNotSatisfiableError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob =
            scope.launch {
                performAggressiveCacheClear(mediaId)

                delay(RETRY_DELAY_MS)

                // Force re-prepare from position 0 to avoid range issues
                val currentIndex = player.currentMediaItemIndex
                player.seekTo(currentIndex, 0)
                player.prepare()

                Timber.tag(TAG).d("Retrying playback for $mediaId after 416 error (from position 0)")
            }
    }

    /**
     * Handles "page needs to be reloaded" errors with strict recovery.
     * This requires clearing decryption caches and getting fresh stream URLs.
     */
    private fun handlePageReloadError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob =
            scope.launch {
                Timber.tag(TAG).d("Handling page reload error for $mediaId")

                performAggressiveCacheClear(mediaId)

                // Additional delay for page reload errors as they may be rate-limited
                delay(RETRY_DELAY_MS * 2)

                val currentPosition = player.currentPosition
                val currentIndex = player.currentMediaItemIndex
                player.seekTo(currentIndex, currentPosition)
                player.prepare()

                Timber.tag(TAG).d("Retrying playback for $mediaId after page reload error")
            }
    }

    /**
     * Handles expired URL (403/410) errors by clearing caches and retrying.
     */
    private fun handleExpiredUrlError(
        mediaId: String?,
        failedStreamClient: String?,
    ) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        refreshStreamAndRetry(
            mediaId = mediaId,
            failedStreamClient = failedStreamClient,
            refreshCipherConfig = true,
            retryReason = "expired URL error",
        )
    }

    private fun refreshStreamAndRetry(
        mediaId: String,
        failedStreamClient: String?,
        refreshCipherConfig: Boolean,
        retryReason: String,
    ) {
        if (hasExceededRetryLimit(mediaId)) {
            Timber.tag(TAG).w("Song reached the retry limit during $retryReason")
            markSongAsFailed(mediaId)
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        songUrlCache.invalidate(mediaId)
        failedStreamClient?.let { InnerTubeXPlayer.markStreamClientFailed(mediaId, it) }
        Timber.tag(TAG).d("Cleared cached URL after $retryReason (client=$failedStreamClient)")

        if (refreshCipherConfig) {
            // A rejection can mean the cipher produced a wrong-but-non-throwing signature. If a
            // rate-limited refresh corrects the table, allow failed clients again on the next resolution.
            scope.launch {
                if (InnerTubeXPlayer.refreshAfterStreamRejection()) {
                    Timber.tag(TAG).d("Player config changed after stream rejection: restoring stream clients")
                    InnerTubeXPlayer.clearStreamClientFailures()
                }
            }
        }

        val retryPosition = player.currentPosition
        val retryIndex = player.currentMediaItemIndex
        val retryPlayWhenReady = player.playWhenReady
        retryJob?.cancel()
        retryJob =
            scope.launch {
                delay(RETRY_DELAY_MS)

                if (player.currentMediaItem?.mediaId != mediaId ||
                    player.currentMediaItemIndex != retryIndex ||
                    player.currentPosition != retryPosition ||
                    player.playWhenReady != retryPlayWhenReady
                ) {
                    Timber.tag(TAG).d("Skipping stale retry for $mediaId after $retryReason")
                    return@launch
                }

                retryJob = null
                player.seekTo(retryIndex, retryPosition)
                player.prepare()

                Timber.tag(TAG).d("Retrying playback for $mediaId after $retryReason")
            }
    }

    /**
     * Handles IO_FILE_NOT_FOUND (ENOENT) by purging any cached state for the
     * media item and forcing the resolver to fetch a fresh stream URL.
     *
     * The aggressive cache clear at the top of [onPlayerError] already drops
     * the player cache entry and the cached stream URL, so re-preparing the
     * player here causes the resolver to take the "fetch fresh stream" path
     * instead of attempting another cache read for a file that no longer
     * exists on disk.
     */
    private fun handleFileNotFoundError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob =
            scope.launch {
                val currentPosition = player.currentPosition
                val currentIndex = player.currentMediaItemIndex
                if (currentIndex == C.INDEX_UNSET) {
                    Timber.tag(TAG).w("Invalid media item index during file-not-found recovery")
                    handleFinalFailure()
                    return@launch
                }
                player.seekTo(currentIndex, currentPosition)
                player.prepare()

                Timber.tag(TAG).d("Retrying playback for $mediaId after IO_FILE_NOT_FOUND")
            }
    }

    private fun handleStreamClientError(
        mediaId: String?,
        failedStreamClient: String?,
    ) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        refreshStreamAndRetry(
            mediaId = mediaId,
            failedStreamClient = failedStreamClient,
            refreshCipherConfig = false,
            retryReason = "stream client error",
        )
    }

    /**
     * Handles generic IO errors with recovery attempt.
     */
    private fun handleGenericIOError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob =
            scope.launch {
                performAggressiveCacheClear(mediaId)
                delay(RETRY_DELAY_MS)

                val currentPosition = player.currentPosition
                val currentIndex = player.currentMediaItemIndex
                if (currentIndex != C.INDEX_UNSET) {
                    player.seekTo(currentIndex, currentPosition)
                }
                player.prepare()

                Timber.tag(TAG).d("Retrying playback for $mediaId after generic IO error")
            }
    }

    /**
     * Handles final failure when all recovery attempts have been exhausted.
     */
    private fun handleFinalFailure() {
        val autoSkipOnError = dataStore.get(AutoSkipNextOnErrorKey, false)
        val autoplay = dataStore.get(AutoplayKey, true)
        val canAdvance = player.hasNextMediaItem()

        if (autoSkipOnError || (autoplay && canAdvance)) {
            Timber.tag(TAG).d("All recovery attempts exhausted, auto-skipping to next track")
            skipOnError()
        } else {
            Timber.tag(TAG).d("All recovery attempts exhausted, stopping playback")
            stopOnError()
        }
    }

    override fun onDeviceVolumeChanged(
        volume: Int,
        muted: Boolean,
    ) {
        super.onDeviceVolumeChanged(volume, muted)
        val pauseOnMute = dataStore.get(PauseOnMute, false)

        if ((volume == 0 || muted) && pauseOnMute) {
            if (player.isPlaying) {
                wasPlayingBeforeVolumeMute = true
                isPausedByVolumeMute = true
                player.pause()
            }
        } else if (volume > 0 && !muted && pauseOnMute) {
            if (wasPlayingBeforeVolumeMute && !player.isPlaying && !shortsOpen && castConnectionHandler?.isCasting?.value != true) {
                wasPlayingBeforeVolumeMute = false
                isPausedByVolumeMute = false
                player.play()
            }
        }
    }

    private fun createHttpDataSourceFactory(listener: TransferListener?): DataSource.Factory =
        DefaultDataSource.Factory(
            this,
            OkHttpDataSource.Factory(
                OkHttpClient
                    .Builder()
                    .proxy(YouTube.proxy)
                    .proxyAuthenticator { _, response ->
                        YouTube.proxyAuth?.let { auth ->
                            response.request
                                .newBuilder()
                                .header("Proxy-Authorization", auth)
                                .build()
                        } ?: response.request
                    }.build(),
            ).setTransferListener(listener),
        )

    private fun createCacheDataSource(stores: Boolean = true): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(
                CacheDataSource
                    .Factory()
                    .setCache(playerCache)
                    .setCacheWriteDataSinkFactory(if (stores) songCacheSinkFactory(playerCache) else null)
                    .setUpstreamDataSourceFactory(
                        createHttpDataSourceFactory(streamTransferListener.takeIf { stores }),
                    ),
            ).setCacheWriteDataSinkFactory(null)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

    private var isSilenceSkipping = false

    private fun handleLongSilenceDetected() {
        if (!instantSilenceSkipEnabled.value) return
        if (silenceSkipJob?.isActive == true) return

        silenceSkipJob =
            scope.launch {
                // Debounce so short fades or transitions do not trigger a jump.
                delay(200)
                performInstantSilenceSkip()
            }
    }

    private suspend fun performInstantSilenceSkip() {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (duration <= INSTANT_SILENCE_SKIP_STEP_MS) return

        isSilenceSkipping = true
        try {
            var hops = 0
            val silenceProcessor = playerSilenceProcessors[player] ?: return
            while (coroutineContext.isActive && instantSilenceSkipEnabled.value && silenceProcessor.isCurrentlySilent()) {
                val current = player.currentPosition
                val target = (current + INSTANT_SILENCE_SKIP_STEP_MS).coerceAtMost(duration - 500)

                if (target <= current) break

                // Reset silence tracking before seeking to prevent immediate re-trigger
                silenceProcessor.resetTracking()
                player.seekTo(target)
                hops++

                if (hops >= 80 || target >= duration - 500) break

                delay(INSTANT_SILENCE_SKIP_SETTLE_MS)
            }
            if (hops > 0) {
                Timber.tag(TAG).d("Silence skip: jumped $hops times")
            }
        } finally {
            isSilenceSkipping = false
        }
    }

    private fun syncDiscordState() {
        if (!discordRpcEnabled) return

        val songId = player.currentMetadata?.id
        if (songId == null) {
            Timber.tag("DiscordSvc").d("syncDiscordState: no song, clearing presence")
            DiscordRpcManager.clear()
            return
        }

            if (!DiscordRpcManager.isReady()) {
            if (discordIntentionalDisconnect) {
                Timber.tag("DiscordSvc").d("syncDiscordState: not ready, skipping (intentional disconnect)")
                return
            }
            val token = DiscordRpcManager.getAccessToken()
            val now = System.currentTimeMillis()
            if (token != null && (now - lastDiscordReconnectAttemptAtMs) > 30_000L) {
                lastDiscordReconnectAttemptAtMs = now
                Timber.tag("DiscordSvc").i("syncDiscordState: not ready, attempting reconnect")
                scope.launch(Dispatchers.IO) {
                    if (!DiscordRpcManager.isInitialized()) {
                        DiscordRpcManager.init(this@MusicService)
                    }
                    DiscordRpcManager.reconnectWithToken(token)
                }
            }
            return
        }

        val isPlaying = player.isPlaying
        if (DiscordRpcManager.isShowingSong(songId, isPlaying)) {
            Timber.tag("DiscordSvc").d("syncDiscordState: dedup, already showing songId=%s isPlaying=%s", songId, isPlaying)
            return
        }

        scope.launch(Dispatchers.IO) {
            val (freshSongId, freshIsPlaying) = withContext(Dispatchers.Main.immediate) {
                player.currentMetadata?.id to player.isPlaying
            }
            if (freshSongId == null) return@launch
            val song = database.song(freshSongId).first() ?: return@launch
            updateDiscordRPC(song, freshIsPlaying)
        }
    }

    private suspend fun updateDiscordRPC(song: Song, isPlaying: Boolean) {
        if (!DiscordRpcManager.isReady()) {
            Timber.tag("DiscordSvc").w("updateDiscordRPC: skipping — not ready")
            return
        }
        if (!discordRpcEnabled) {
            Timber.tag("DiscordSvc").w("updateDiscordRPC: skipping — RPC disabled")
            return
        }

        Timber.tag("DiscordSvc").i("updateDiscordRPC: song=%s, isPlaying=%s", song.song.title, isPlaying)

        // ExoPlayer must be accessed on the main thread
        val (currentPosition, speed) = withContext(Dispatchers.Main.immediate) {
            player.currentPosition to userPlaybackParameters.speed
        }
        val adjustedTime = (currentPosition / speed).toLong()
        val now = System.currentTimeMillis()
        val startTime = if (isPlaying) now - adjustedTime else 0L
        val durationMs = song.song.duration.takeIf { it > 0 }?.times(1000L)
        val remainingMs = durationMs?.minus(currentPosition)?.coerceAtLeast(0L)
        val adjustedRemainingMs = remainingMs?.let { (it / speed).toLong() }
        val endTime = if (isPlaying && adjustedRemainingMs != null) now + adjustedRemainingMs else null

        val artistName = song.artists.joinToString { it.name }.ifEmpty { DiscordDefaults.UNKNOWN_ARTIST }
        val albumName = song.album?.title
        val songTitle = if (speed != 1.0f) {
            "${song.song.title} [${String.format("%.2fx", speed)}]"
        } else {
            song.song.title
        }
        val artistThumbnail = song.artists.firstOrNull()?.thumbnailUrl

        val advancedMode = dataStore.get(DiscordAdvancedModeKey, false)
        val activityType = dataStore.get(DiscordActivityTypeKey, DiscordDefaults.ACTIVITY_TYPE).toIntOrNull() ?: DiscordActivity.TYPE_LISTENING
        val activityName = dataStore.get(DiscordActivityNameKey, DiscordDefaults.ACTIVITY_NAME)
        val stateTemplate = dataStore.get(DiscordStateTemplateKey, DiscordDefaults.STATE_TEMPLATE)
        val detailsTemplate = dataStore.get(DiscordDetailsTemplateKey, DiscordDefaults.DETAILS_TEMPLATE)
        val btn1Enabled = dataStore.get(DiscordButton1EnabledKey, true)
        val btn1Label = dataStore.get(DiscordButton1LabelKey, DiscordDefaults.BUTTON1_LABEL)
        val btn1Url = dataStore.get(DiscordButton1UrlKey, DiscordDefaults.BUTTON1_URL_TEMPLATE)
        val btn2Enabled = dataStore.get(DiscordButton2EnabledKey, true)
        val btn2Label = dataStore.get(DiscordButton2LabelKey, DiscordDefaults.BUTTON2_LABEL)
        val btn2Url = dataStore.get(DiscordButton2UrlKey, DiscordDefaults.BUTTON2_URL)

        Timber.tag("DiscordSvc").d(
            "updateDiscordRPC: prefs — advancedMode=%s, activityType=%d, activityName=%s, stateTemplate=%s, detailsTemplate=%s",
            advancedMode, activityType, activityName, stateTemplate, detailsTemplate,
        )

        val activity = DiscordActivityBuilder.build(
            song = song,
            artistName = artistName,
            albumName = albumName,
            artistThumbnail = artistThumbnail,
            songTitle = songTitle,
            startTimestamp = startTime,
            endTimestamp = endTime,
            advancedMode = advancedMode,
            activityType = activityType,
            activityName = activityName,
            stateTemplate = stateTemplate,
            detailsTemplate = detailsTemplate,
            btn1Enabled = btn1Enabled,
            btn1Label = btn1Label,
            btn1Url = btn1Url,
            btn2Enabled = btn2Enabled,
            btn2Label = btn2Label,
            btn2Url = btn2Url,
        )

        Timber.tag("DiscordSvc").i("updateDiscordRPC: type=%d name=%s state=%s details=%s start=%d end=%d isPlaying=%s",
            activity.activityType, activity.name, activity.state, activity.details, startTime, endTime ?: 0L, isPlaying)

        val statusStr = dataStore.get(DiscordUserStatusKey, DiscordDefaults.USER_STATUS)
        val presenceStatus = when (statusStr) {
            DiscordDefaults.STATUS_IDLE -> if (advancedMode) PresenceStatus.Idle else PresenceStatus.Online
            DiscordDefaults.STATUS_DND -> if (advancedMode) PresenceStatus.Dnd else PresenceStatus.Online
            else -> PresenceStatus.Online
        }

        DiscordRpcManager.setActivity(
            activity,
            songId = song.song.id,
            isPlaying = isPlaying,
            status = presenceStatus,
        )

        val fetched = fetchArtistThumbnail(song)
        if (fetched != null && DiscordRpcManager.isReady() && discordRpcEnabled) {
            Timber.tag("DiscordSvc").i("updateDiscordRPC: updating with fetched thumbnail")
            val fetchedArtistName = fetched.artists.joinToString { it.name }.ifEmpty { DiscordDefaults.UNKNOWN_ARTIST }
            val fetchedAlbumName = fetched.album?.title
            val fetchedArtistThumbnail = fetched.artists.firstOrNull()?.thumbnailUrl

            val (freshPosition, freshSpeed, freshIsPlaying) = withContext(Dispatchers.Main.immediate) {
                Triple(player.currentPosition, userPlaybackParameters.speed, player.isPlaying)
            }
            val freshAdjustedTime = (freshPosition / freshSpeed).toLong()
            val freshNow = System.currentTimeMillis()
            val freshStartTime = if (freshIsPlaying) freshNow - freshAdjustedTime else 0L
            val freshDurationMs = fetched.song.duration.takeIf { it > 0 }?.times(1000L)
            val freshRemainingMs = freshDurationMs?.minus(freshPosition)?.coerceAtLeast(0L)
            val freshAdjustedRemainingMs = freshRemainingMs?.let { (it / freshSpeed).toLong() }
            val freshEndTime = if (freshIsPlaying && freshAdjustedRemainingMs != null) freshNow + freshAdjustedRemainingMs else null

            val fetchedActivity = DiscordActivityBuilder.build(
                song = fetched,
                artistName = fetchedArtistName,
                albumName = fetchedAlbumName,
                artistThumbnail = fetchedArtistThumbnail,
                songTitle = songTitle,
                startTimestamp = freshStartTime,
                endTimestamp = freshEndTime,
                advancedMode = advancedMode,
                activityType = activityType,
                activityName = activityName,
                stateTemplate = stateTemplate,
                detailsTemplate = detailsTemplate,
                btn1Enabled = btn1Enabled,
                btn1Label = btn1Label,
                btn1Url = btn1Url,
                btn2Enabled = btn2Enabled,
                btn2Label = btn2Label,
                btn2Url = btn2Url,
            )

            DiscordRpcManager.setActivity(
                fetchedActivity,
                songId = song.song.id,
                isPlaying = freshIsPlaying,
                status = presenceStatus,
            )
        } else {
            Timber.tag("DiscordSvc").i("updateDiscordRPC: fetched=%s (no thumbnail update)", fetched != null)
        }
    }

    private suspend fun fetchArtistThumbnail(song: Song): Song? {
        val artist = song.artists.firstOrNull()
        if (artist == null) {
            Timber.tag("DiscordSvc").d("fetchArtistThumbnail: no artist, skipping")
            return null
        }
        if (artist.thumbnailUrl != null) {
            Timber.tag("DiscordSvc").d("fetchArtistThumbnail: artist already has thumbnail, skipping")
            return null
        }

        val browseId = when {
            artist.channelId != null && !artist.channelId.startsWith("LA")
                && !artist.channelId.startsWith("FEmusic_library_privately_owned") -> {
                artist.channelId
            }
            !artist.id.startsWith("LA")
                && !artist.id.startsWith("FEmusic_library_privately_owned") -> {
                artist.id
            }
            else -> {
                Timber.tag("DiscordSvc").d("fetchArtistThumbnail: no valid browseId for artist %s", artist.name)
                return null
            }
        }

        Timber.tag("DiscordSvc").d("fetchArtistThumbnail: fetching for artist=%s, browseId=%s", artist.name, browseId)

        return try {
            val artistPage = withContext(Dispatchers.IO) {
                YouTube.artist(browseId).getOrNull()
            }
            val thumbnail = artistPage?.artist?.thumbnail?.resize(1080, 1080)
            if (thumbnail != null) {
                Timber.tag("DiscordSvc").d("fetchArtistThumbnail: got thumbnail for %s", artist.name)
                withContext(Dispatchers.IO) {
                    database.updateArtistThumbnail(artist.id, thumbnail)
                }
                database.getSongById(song.song.id)
            } else {
                Timber.tag("DiscordSvc").d("fetchArtistThumbnail: no thumbnail found for %s", artist.name)
                null
            }
        } catch (e: Exception) {
            Timber.tag("DiscordSvc").w(e, "fetchArtistThumbnail: failed for artist=%s", artist.name)
            null
        }
    }

    private val wrapPreviewPlayers = arrayOfNulls<ExoPlayer>(2)

    /**
     * Two quiet players for the year-end Wrap cards, which take turns so one song can fade out
     * while the next fades in. They load songs the same way as the main player (cache, downloads,
     * stream resolving), but plays are not recorded in the history, and they do not take audio
     * focus or touch the queue.
     */
    fun wrapPreviewPlayer(slot: Int): ExoPlayer =
        wrapPreviewPlayers[slot] ?: ExoPlayer
            .Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory(VolumeNormalizationAudioProcessor()) { wrapPreviewPlayers[slot] })
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            ).build()
            .also { wrapPreviewPlayers[slot] = it }

    fun releaseWrapPreviewPlayer() {
        wrapPreviewPlayers.forEachIndexed { i, player ->
            player?.release()
            wrapPreviewPlayers[i] = null
        }
    }

    private val shortsPlayers = arrayOfNulls<ExoPlayer>(2)

    /**
     * True while the song shorts are on screen. The main song stays paused then: nothing resumes
     * it by itself (audio focus coming back, playback recovery). Only the listener pressing play
     * (notification, headphones) does, and that closes the shorts.
     */
    var shortsOpen = false
        set(value) {
            field = value
            if (value) wasPlayingBeforeAudioFocusLoss = false
        }

    /**
     * Two players for "Find New Musics" (the song shorts in Search), which take turns like the
     * Wrap ones: one plays while the next song waits ready in the other. They load songs like the
     * main player (cache, downloads, stream resolving) but don't record history or touch the queue.
     */
    fun shortsPlayer(slot: Int): ExoPlayer =
        shortsPlayers[slot] ?: ExoPlayer
            .Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory(VolumeNormalizationAudioProcessor()) { shortsPlayers[slot] })
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            ).build()
            .also { shortsPlayers[slot] = it }

    fun releaseShortsPlayers() {
        shortsPlayers.forEachIndexed { i, player ->
            player?.release()
            shortsPlayers[i] = null
        }
    }

    /** True when some of the song is already stored (song cache or downloads). */
    fun isSongCached(mediaId: String): Boolean =
        runCatching {
            playerCache.getCachedSpans(mediaId).isNotEmpty() || downloadCache.getCachedSpans(mediaId).isNotEmpty()
        }.getOrDefault(false)

    /** True when the whole song is stored, so prefetching it again would do nothing. */
    fun isSongFullyCached(mediaId: String): Boolean =
        runCatching {
            listOf(downloadCache, playerCache).any { cache ->
                val length = ContentMetadata.getContentLength(cache.getContentMetadata(mediaId))
                length > 0 && cache.isCached(mediaId, 0, length)
            }
        }.getOrDefault(false)

    /**
     * Stores a whole song in the song cache ahead of time, for the song shorts: it is read once
     * through the same path the players use (stream lookup included), so playing it later needs
     * no network. Blocking; call it off the main thread.
     */
    fun prefetchSongToCache(mediaId: String) {
        val dataSource = createDataSourceFactory(VolumeNormalizationAudioProcessor()) { null }.createDataSource()
        try {
            dataSource.open(
                androidx.media3.datasource.DataSpec
                    .Builder()
                    .setUri(mediaId)
                    .setKey(mediaId)
                    .build(),
            )
            val buffer = ByteArray(64 * 1024)
            while (!Thread.currentThread().isInterrupted) {
                if (dataSource.read(buffer, 0, buffer.size) == C.RESULT_END_OF_INPUT) break
            }
        } finally {
            runCatching { dataSource.close() }
        }
    }

    /**
     * The first half minute of a song in the lightest quality (about 250 KB), to find its tempo. It
     * stays out of the song cache, whose pieces must all be of one quality.
     */
    private fun loadLightSongStart(mediaId: String): ByteArray {
        val playback =
            runBlocking(Dispatchers.IO) {
                InnerTubeXPlayer.playerResponseForPlayback(
                    mediaId,
                    audioQuality = com.metrolist.music.constants.AudioQuality.LOW,
                    connectivityManager = connectivityManager,
                )
            }.getOrThrow()
        // A little extra, as the bitrate is not the same all through the song.
        val wanted =
            (playback.format.bitrate / 8L * SongBeatReader.SHORT_PIECE_MS / 1000 * 13 / 10)
                .coerceAtMost(playback.format.contentLength ?: Long.MAX_VALUE)
                .coerceIn(1, MAX_LIGHT_START_BYTES)
        val inPieces = playback.requireBoundedRange || playback.useRangeChunks
        val stream =
            CachedStreamUrl(
                url = if (inPieces) playback.streamUrl else fullSpeedStreamUrl(playback.streamUrl, wanted),
                requestHeaders = playback.streamHeaders,
                clientName = playback.streamClient,
                requireBoundedRange = playback.requireBoundedRange,
                rangeChunkSizeBytes = playback.rangeChunkSizeBytes,
                useRangeChunks = playback.useRangeChunks,
            )
        val bytes = java.io.ByteArrayOutputStream(wanted.toInt())
        val dataSource = lightSourceFactory.createDataSource()
        while (bytes.size() < wanted) {
            val position = bytes.size().toLong()
            val spec =
                androidx.media3.datasource.DataSpec
                    .Builder()
                    .setUri(mediaId)
                    .setPosition(position)
                    .setLength(wanted - position)
                    .build()
                    .withResolvedStream(stream)
            try {
                dataSource.open(spec)
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = dataSource.read(buffer, 0, buffer.size)
                    if (read == C.RESULT_END_OF_INPUT) break
                    bytes.write(buffer, 0, read)
                }
            } finally {
                runCatching { dataSource.close() }
            }
            if (bytes.size().toLong() == position) break
        }
        return bytes.toByteArray()
    }

    /** Removes a song from the song cache (never from downloads). */
    fun removeSongFromCache(mediaId: String) {
        runCatching { playerCache.removeResource(mediaId) }
    }

    /** Likes or unlikes any song (not only the playing one), adding it to the database if needed. */
    fun toggleLikeSong(metadata: com.metrolist.music.models.MediaMetadata) {
        scope.launch(Dispatchers.IO) {
            val existing = database.song(metadata.id).first()?.song
            val toggled = (existing ?: metadata.toSongEntity()).toggleLike()
            database.query {
                if (existing == null) insert(metadata, com.metrolist.music.db.entities.SongEntity::toggleLike) else update(toggled)
                syncUtils.likeSong(toggled)
                if (dataStore.get(AutoDownloadOnLikeKey, false) && toggled.liked) {
                    downloadUtil.download(toggled.id)
                }
            }
            withContext(Dispatchers.Main) {
                if (player.currentMediaItem?.mediaId == metadata.id) {
                    currentMediaMetadata.value = player.currentMetadata
                }
            }
        }
    }

    private fun createDataSourceFactory(
        normalizationProcessor: VolumeNormalizationAudioProcessor,
        stores: Boolean = true,
        playerProvider: () -> ExoPlayer?,
    ): DataSource.Factory {
        return ResolvingDataSource.Factory(createCacheDataSource(stores)) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")
            val storedFormat = runBlocking(Dispatchers.IO) { database.format(mediaId).first() }
            applyAudioNormalizationBeforePlayback(
                processor = normalizationProcessor,
                playerProvider = playerProvider,
                mediaId = mediaId,
                loudnessDb = storedFormat?.loudnessDb,
                perceptualLoudnessDb = storedFormat?.perceptualLoudnessDb,
                preserveCachedIfMissing = true,
            )

            val shouldBypassCache = bypassCacheForQualityChange.contains(mediaId)

            if (!shouldBypassCache) {
                val usePlayerCache = dataStore.get(EnableSongCacheKey, true)

                val contentLength =
                    storedFormat?.contentLength
                        ?: ContentMetadata
                            .getContentLength(downloadCache.getContentMetadata(mediaId))
                            .takeIf { it > 0L }
                val requiredLength =
                    when {
                        dataSpec.length >= 0 -> dataSpec.length
                        contentLength != null -> (contentLength - dataSpec.position).coerceAtLeast(1)
                        else -> CHUNK_LENGTH // contentLength unknown yet — fall back to old probe size
                    }

                if (downloadCache.isCached(mediaId, dataSpec.position, requiredLength)) {
                    recoverSongDeduped(mediaId)
                    return@Factory dataSpec
                }

                if (usePlayerCache && playerCache.isCached(mediaId, dataSpec.position, requiredLength)) {
                    recoverSongDeduped(mediaId)
                    return@Factory dataSpec
                }

                songUrlCache[mediaId]?.let { cachedStream ->
                    recoverSongDeduped(mediaId)
                    showStreamClient(mediaId, cachedStream.clientName)
                    return@Factory dataSpec.withResolvedStream(cachedStream)
                }
            } else {
                Timber.tag(TAG).i("BYPASSING CACHE for $mediaId due to quality change")
            }

            val cacheGeneration = songUrlCache.generation(mediaId)
            // Playback keeps stalling: take the light stream for songs not started yet. A partly
            // stored song keeps its quality, because two formats can't be mixed in one file.
            val streamQuality =
                if (dataSpec.position == 0L && stallTracker.isStallingRepeatedly() && !isSongCached(mediaId)) {
                    com.metrolist.music.constants.AudioQuality.LOW
                } else {
                    audioQuality
                }
            Timber.tag(TAG).i("FETCHING STREAM: $mediaId | quality=$streamQuality")
            val playbackData =
                runBlocking(Dispatchers.IO) {
                    val song = database.songEntity(mediaId)
                    InnerTubeXPlayer.playerResponseForPlayback(
                        mediaId,
                        audioQuality = streamQuality,
                        connectivityManager = connectivityManager,
                        contentHints = ContentHints(
                            isExplicit = song?.explicit,
                            isUploaded = song?.isUploaded,
                        ),
                    )
                }.getOrElse { throwable ->
                    when (throwable) {
                        is PlaybackException -> {
                            throw throwable
                        }

                        is java.net.ConnectException, is java.net.UnknownHostException -> {
                            throw PlaybackException(
                                getString(R.string.error_no_internet),
                                throwable,
                                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                            )
                        }

                        is java.net.SocketTimeoutException -> {
                            throw PlaybackException(
                                getString(R.string.error_timeout),
                                throwable,
                                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                            )
                        }

                        else -> {
                            if (NetworkFailureDetector.isNetworkFailure(throwable)) {
                                val isTimeout = NetworkFailureDetector.isTimeout(throwable)
                                throw PlaybackException(
                                    getString(if (isTimeout) R.string.error_timeout else R.string.error_no_internet),
                                    throwable,
                                    if (isTimeout) {
                                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                                    } else {
                                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                                    },
                                )
                            }
                            throw PlaybackException(
                                getString(R.string.error_unknown),
                                throwable,
                                PlaybackException.ERROR_CODE_REMOTE_ERROR,
                            )
                        }
                    }
                }

            val nonNullPlayback =
                requireNotNull(playbackData) {
                    getString(R.string.error_unknown)
                }
            run {
                val format = nonNullPlayback.format
                val loudnessDb = nonNullPlayback.audioConfig?.loudnessDb
                val perceptualLoudnessDb = nonNullPlayback.audioConfig?.perceptualLoudnessDb

                Timber
                    .tag(TAG)
                    .d("Storing format for $mediaId with loudnessDb: $loudnessDb, perceptualLoudnessDb: $perceptualLoudnessDb")
                if (loudnessDb == null && perceptualLoudnessDb == null) {
                    Timber.tag(TAG).w("No loudness data available from YouTube for video: $mediaId")
                }
                applyAudioNormalizationBeforePlayback(
                    processor = normalizationProcessor,
                    playerProvider = playerProvider,
                    mediaId = mediaId,
                    loudnessDb = loudnessDb,
                    perceptualLoudnessDb = perceptualLoudnessDb,
                )

                // Stored pieces of another format (e.g. the light one picked during stalls) can't be
                // continued with this stream.
                if (dataSpec.position == 0L && storedFormat != null && storedFormat.itag != format.itag) {
                    removeSongFromCache(mediaId)
                }

                format.contentLength?.let { contentLength ->
                    database.query {
                        upsert(
                            FormatEntity(
                                id = mediaId,
                                itag = format.itag,
                                mimeType = format.mimeType.substringBefore(";"),
                                codecs =
                                    format.mimeType
                                        .substringAfter("codecs=", missingDelimiterValue = "")
                                        .substringBefore(";")
                                        .trim()
                                        .removeSurrounding("\""),
                                bitrate = format.bitrate,
                                sampleRate = format.audioSampleRate,
                                contentLength = contentLength,
                                loudnessDb = loudnessDb,
                                perceptualLoudnessDb = perceptualLoudnessDb,
                                playbackUrl = nonNullPlayback.playbackTracking?.videostatsPlaybackUrl?.baseUrl,
                            ),
                        )
                    }
                } ?: Timber.tag(TAG).w("Skipping format persistence without content length for $mediaId")
                recoverSongDeduped(mediaId, nonNullPlayback)

                if (bypassCacheForQualityChange.remove(mediaId)) {
                    Timber.tag(TAG).d("Cleared bypass cache flag for $mediaId after fresh fetch")
                }

                showStreamClient(mediaId, nonNullPlayback.streamClient)
                val streamUrl =
                    if (nonNullPlayback.requireBoundedRange || nonNullPlayback.useRangeChunks) {
                        nonNullPlayback.streamUrl // already requested in bounded pieces
                    } else {
                        fullSpeedStreamUrl(nonNullPlayback.streamUrl, nonNullPlayback.format.contentLength)
                    }
                songUrlCache.put(
                    mediaId = mediaId,
                    url = streamUrl,
                    requestHeaders = nonNullPlayback.streamHeaders,
                    clientName = nonNullPlayback.streamClient,
                    expiresInSeconds = nonNullPlayback.streamExpiresInSeconds,
                    requireBoundedRange = nonNullPlayback.requireBoundedRange,
                    rangeChunkSizeBytes = nonNullPlayback.rangeChunkSizeBytes,
                    useRangeChunks = nonNullPlayback.useRangeChunks,
                    expectedGeneration = cacheGeneration,
                )

                return@Factory dataSpec.withResolvedStream(
                    CachedStreamUrl(
                        url = streamUrl,
                        requestHeaders = nonNullPlayback.streamHeaders,
                        clientName = nonNullPlayback.streamClient,
                        requireBoundedRange = nonNullPlayback.requireBoundedRange,
                        rangeChunkSizeBytes = nonNullPlayback.rangeChunkSizeBytes,
                        useRangeChunks = nonNullPlayback.useRangeChunks,
                    ),
                )
            }
        }
    }

    private fun createMediaSourceFactory(
        normalizationProcessor: VolumeNormalizationAudioProcessor,
        playerProvider: () -> ExoPlayer?,
    ) =
        DefaultMediaSourceFactory(
            createDataSourceFactory(normalizationProcessor, playerProvider = playerProvider),
            ExtractorsFactory {
                arrayOf(MatroskaExtractor(), FragmentedMp4Extractor(), Mp4Extractor())
            },
        ).setLoadErrorHandlingPolicy(MusicLoadErrorPolicy())

    /** Songs are loaded ahead, so only the playing song's client is shown. */
    private fun showStreamClient(
        mediaId: String,
        clientName: String,
    ) {
        val playingId = currentMediaMetadata.value?.id
        if (playingId == null || playingId == mediaId) currentStreamClient.value = clientName
    }

    private fun createRenderersFactory(
        normalizationProcessor: VolumeNormalizationAudioProcessor,
        eqProcessor: CustomEqualizerAudioProcessor,
        silenceProcessor: SilenceDetectorAudioProcessor,
        karaokeProcessor: KaraokeAudioProcessor,
        bassCutProcessor: BassCutAudioProcessor,
        useAudioTrackPlaybackParams: Boolean,
    ) = object : DefaultRenderersFactory(this) {
        // With karaoke on, moving the vocal slider has to be heard at once.
        private val audioTrackLead = AudioTrackLead { if (Karaoke.isOn.value) KARAOKE_LEAD_MS else NORMAL_LEAD_MS }

        /** Only used on the playback thread. */
        private val songsByOffset =
            object : LinkedHashMap<Long, String?>() {
                override fun removeEldestEntry(eldest: Map.Entry<Long, String?>) = size > 8
            }

        private fun songIdOf(
            timeline: Timeline,
            mediaPeriodId: MediaSource.MediaPeriodId,
        ): String? {
            val index = timeline.getIndexOfPeriod(mediaPeriodId.periodUid)
            if (index == C.INDEX_UNSET) return null
            val window = timeline.getPeriod(index, Timeline.Period()).windowIndex
            return timeline.getWindow(window, Timeline.Window()).mediaItem.mediaId
        }

        override fun buildAudioRenderers(
            context: Context,
            extensionRendererMode: Int,
            mediaCodecSelector: MediaCodecSelector,
            enableDecoderFallback: Boolean,
            audioSink: AudioSink,
            eventHandler: Handler,
            eventListener: AudioRendererEventListener,
            out: ArrayList<Renderer>,
        ) {
            super.buildAudioRenderers(
                context,
                extensionRendererMode,
                mediaCodecSelector,
                enableDecoderFallback,
                audioSink,
                eventHandler,
                eventListener,
                out,
            )
            val coreRendererIndex = out.indexOfFirst { it is MediaCodecAudioRenderer }
            if (coreRendererIndex == -1) return
            out[coreRendererIndex] =
                object : MediaCodecAudioRenderer(
                    context,
                    mediaCodecSelector,
                    enableDecoderFallback,
                    eventHandler,
                    eventListener,
                    audioSink,
                ) {
                    override fun getCodecOperatingRateV23(
                        targetPlaybackSpeed: Float,
                        format: Format,
                        streamFormats: Array<Format>,
                    ): Float =
                        super.getCodecOperatingRateV23(
                            if (targetPlaybackSpeed in 0.95f..1.05f) 1f else targetPlaybackSpeed,
                            format,
                            streamFormats,
                        )

                    // Songs are decoded ahead of what is heard. The sound of each one carries its
                    // own time offset, which tells karaoke which song it is getting.
                    override fun onStreamChanged(
                        formats: Array<Format>,
                        startPositionUs: Long,
                        offsetUs: Long,
                        mediaPeriodId: MediaSource.MediaPeriodId,
                    ) {
                        super.onStreamChanged(formats, startPositionUs, offsetUs, mediaPeriodId)
                        songsByOffset[offsetUs] = songIdOf(timeline, mediaPeriodId)
                    }
                }
        }

        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink = object : ForwardingAudioSink(
            DefaultAudioSink
            .Builder(this@MusicService)
            .setAudioTrackProvider(audioTrackLead)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(useAudioTrackPlaybackParams)
            .setAudioProcessorChain(
                DefaultAudioSink.DefaultAudioProcessorChain(
                    arrayOf(
                        // First, so it gets the song exactly as it was decoded.
                        karaokeProcessor,
                        bassCutProcessor,
                        normalizationProcessor,
                        eqProcessor,
                        silenceProcessor,
                    ),
                    SilenceSkippingAudioProcessor(2_000_000, 20_000, 256),
                    SonicAudioProcessor(),
                ),
            ).build(),
        ) {
            // True after a seek or skip clears the audio, until new audio arrives. A new stream
            // set up in that window is not a seamless song change, so it must not switch gain.
            @Volatile private var flushedSinceLastBuffer = true

            private var streamOffsetUs = 0L

            override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
                streamOffsetUs = outputStreamOffsetUs
                super.setOutputStreamOffsetUs(outputStreamOffsetUs)
            }

            override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
                // During continuous playback this means the next song's audio is about to start:
                // let normalization switch gain at exactly that point.
                if (!flushedSinceLastBuffer) normalizationProcessor.onNewStreamConfigured()
                super.configure(inputFormat, specifiedBufferSize, outputChannels)
            }

            override fun handleBuffer(
                buffer: java.nio.ByteBuffer,
                presentationTimeUs: Long,
                encodedAccessUnitCount: Int,
            ): Boolean {
                flushedSinceLastBuffer = false
                audioTrackLead.update()
                val songId = songsByOffset[streamOffsetUs]
                val songTimeUs = presentationTimeUs - streamOffsetUs
                karaokeProcessor.onSongPosition(songId, songTimeUs)
                bassCutProcessor.onSongPosition(songId, songTimeUs)
                return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
            }

            override fun flush() {
                flushedSinceLastBuffer = true
                super.flush()
            }

            override fun reset() {
                flushedSinceLastBuffer = true
                super.reset()
            }
        }
    }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) {
        val mediaItem = eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem
        if (playbackStats.totalPlayTimeMs >= HISTORY_THRESHOLD_MS &&
            !dataStore.get(PauseListenHistoryKey, false)
        ) {
            database.query {
                incrementTotalPlayTime(mediaItem.mediaId, playbackStats.totalPlayTimeMs)
                try {
                    insert(
                        Event(
                            songId = mediaItem.mediaId,
                            timestamp = LocalDateTime.now(),
                            playTime = playbackStats.totalPlayTimeMs,
                        ),
                    )
                } catch (_: SQLException) {
                }
                // Tag the song with its genre (and any older songs still without one).
                songGenreTagger.start()
            }
        }
    }

    private fun saveQueueToDisk() {
        if (player.mediaItemCount == 0) {
            Timber.tag(TAG).d("Skipping queue save - no media items")
            return
        }

        try {
            val persistQueue =
                currentQueue.toPersistQueue(
                    title = queueTitle,
                    items = player.mediaItems.mapNotNull { it.metadata },
                    mediaItemIndex = player.currentMediaItemIndex,
                    position = player.currentPosition,
                )

            val persistAutomix =
                PersistQueue(
                    title = "automix",
                    items = automixItems.value.mapNotNull { it.metadata },
                    mediaItemIndex = 0,
                    position = 0,
                )

            runCatching {
                filesDir.resolve(PERSISTENT_QUEUE_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistQueue)
                    }
                }
                Timber.tag(TAG).d("Queue saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save queue")
                reportException(it)
            }

            runCatching {
                val suggestions = player.mediaItems.map { it.mediaId }.filter { it in automixSongIds }
                filesDir.resolve(PERSISTENT_SUGGESTIONS_FILE).writeText(suggestions.joinToString("\n"))
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save the suggested songs of the queue")
            }

            runCatching {
                filesDir.resolve(PERSISTENT_AUTOMIX_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistAutomix)
                    }
                }
                Timber.tag(TAG).d("Automix saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save automix")
                reportException(it)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during queue save operation")
            reportException(e)
        }
    }

    private fun savePlayerStateToDisk() {
        if (player.mediaItemCount == 0) return

        val playerState = PersistPlayerState(
            playWhenReady = player.playWhenReady,
            repeatMode = player.repeatMode,
            shuffleModeEnabled = player.shuffleModeEnabled,
            volume = playerVolume.value,
            currentPosition = player.currentPosition,
            currentMediaItemIndex = player.currentMediaItemIndex,
            playbackState = player.playbackState,
        )
        // While paused nothing changes, so skip the periodic rewrite.
        if (playerState == lastSavedPlayerState) return
        runCatching {
            filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE).outputStream().use { fos ->
                ObjectOutputStream(fos).use { oos ->
                    oos.writeObject(playerState)
                }
            }
            lastSavedPlayerState = playerState
            Timber.tag(TAG).d("Player state saved successfully")
        }.onFailure {
            Timber.tag(TAG).e(it, "Failed to save player state")
            reportException(it)
        }
    }

    /**
     * [Context.startForegroundService] requires [startForeground] to succeed quickly. If we cannot
     * enter the foreground state, stop immediately so the system does not ANR the app process.
     */
    private fun ensureStartedAsForegroundOrStop(): Boolean =
        startForegroundSafely(
            notification = createFallbackForegroundNotification(),
            deniedMessage = "Foreground service start not allowed; stopping service to avoid ANR",
            failureMessage = "Failed to enter foreground; stopping service to avoid ANR",
        )

    private fun ensureForegroundWithLatestNotificationOrStop(): Boolean =
        startForegroundSafely(
            notification = latestMediaNotification ?: createFallbackForegroundNotification(),
            deniedMessage = "Foreground promotion denied during notification update; stopping service",
            failureMessage = "Failed to promote service during notification update; stopping service",
            stopOnFailure = true,
        )

    private fun tryEnsureForegroundWithLatestNotification(): Boolean =
        startForegroundSafely(
            notification = latestMediaNotification ?: createFallbackForegroundNotification(),
            deniedMessage = "Foreground promotion denied during notification update",
            failureMessage = "Failed to promote service during notification update",
            stopOnFailure = false,
        )

    private fun ensureForegroundChannelExists() {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.music_player),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }

    private fun createFallbackForegroundNotification(): Notification {
        ensureForegroundChannelExists()
        val pending =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
        return NotificationCompat
            .Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.music_player))
            .setContentText("")
            .setSmallIcon(R.drawable.small_icon)
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
    }

    private fun scheduleIdleForegroundCheck() {
        screenOffHandler.removeCallbacks(idleForegroundCheck)
        screenOffHandler.postDelayed(idleForegroundCheck, IDLE_FOREGROUND_CHECK_DELAY_MS)
    }

    private fun dropForegroundIfIdle() {
        if (!isRunning || taskCleared || !::player.isInitialized) return
        if (player.playWhenReady || player.isPlaying) return
        if (castConnectionHandler?.isCasting?.value == true) return
        if (sessions.isNotEmpty()) {
            // Let Media3 decide: it removes the notification when there is nothing to show and
            // otherwise keeps the paused media controls as a normal, swipeable notification.
            triggerNotificationUpdate()
        } else {
            // No session is connected yet, so the only notification can be our placeholder.
            latestMediaNotification = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    private fun startForegroundSafely(
        notification: Notification,
        deniedMessage: String,
        failureMessage: String,
        stopOnFailure: Boolean = true,
    ): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: ForegroundServiceStartNotAllowedException) {
            Timber.tag(TAG).w(e, deniedMessage)
            if (stopOnFailure) {
                stopSelf()
            }
            false
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, failureMessage)
            reportException(e)
            if (stopOnFailure) {
                stopSelf()
            }
            false
        }

    override fun onDestroy() {
        isRunning = false

        if (!::player.isInitialized) {
            try {
                scope.cancel()
            } catch (_: Exception) {
            }
            super.onDestroy()
            shutdownDeferred.complete(Unit)
            return
        }

        val currentMetadata = player.currentMediaItem?.metadata
        if (currentMetadata?.isEpisode == true && player.currentPosition > 0) {
            runBlocking(Dispatchers.IO) {
                database.updatePlaybackPosition(currentMetadata.id, player.currentPosition)
            }
        }

        try {
            unregisterReceiver(screenStateReceiver)
        } catch (e: Exception) {
        }
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        castConnectionHandler?.release()
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
            savePlayerStateToDisk()
        }
        screenOffHandler.removeCallbacks(screenOffTimeout)
        screenOffHandler.removeCallbacks(pauseTimeout)
        screenOffHandler.removeCallbacks(idleForegroundCheck)
        if (DiscordRpcManager.isReady()) {
            Timber.tag("DiscordSvc").i("onDestroy: disconnecting Discord RPC")
            DiscordRpcManager.disconnect()
        }
        DiscordRpcManager.destroy()
        connectivityObserver.unregister()
        releaseWrapPreviewPlayer()
        abandonAudioFocus()
        closeAudioEffectSession()
        mediaLibrarySessionCallback.release()
        mediaSession?.release()
        crossfadeMessage?.cancel()
        crossfadeMessage = null
        crossfadeJob?.cancel()
        crossfadeJob = null
        djJob?.cancel()
        djGlideJob?.cancel()
        secondaryPlayer?.let { pendingPlayer ->
            pendingPlayer.removeListener(secondaryPlayerListener)
            releaseExoPlayer(pendingPlayer)
        }
        secondaryPlayer = null
        fadingPlayer?.let(::releaseExoPlayer)
        fadingPlayer = null
        isCrossfading = false
        player.removeListener(this)
        sleepTimer?.let { player.removeListener(it) }
        initialBufferRecoveryJob?.cancel()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        releaseExoPlayer(player)
        scope.cancel()
        Karaoke.setOn(false)
        if (karaokePreparerDelegate.isInitialized()) karaokePreparer.release()
        super.onDestroy()
        shutdownDeferred.complete(Unit)
    }

    override fun onBind(intent: Intent?) =
        super.onBind(intent) ?: binder.also {
            // The app UI rebinding to a still-alive instance means the user is back.
            taskCleared = false
        }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (dataStore.get(StopMusicOnTaskClearKey, false)) {
            stopOnTaskClear()
        } else {
            super.onTaskRemoved(rootIntent)
        }
    }

    /**
     * Idempotent hard stop: besides the current player, in-flight playQueue work, crossfade
     * players and late Media3 notification updates can otherwise resume audio or repost the
     * notification after the task is cleared.
     */
    fun stopOnTaskClear() {
        if (taskCleared) return
        taskCleared = true
        crossfadeJob?.cancel()
        crossfadeJob = null
        djJob?.cancel()
        djGlideJob?.cancel()
        crossfadeMessage?.cancel()
        // Remote playback (Cast) is independent of the local ExoPlayer; ending the session
        // is required or audio keeps playing on the Cast device.
        runCatching {
            if (castConnectionHandler?.isCasting?.value == true) {
                castConnectionHandler?.disconnect()
            }
            if (::player.isInitialized) {
                listOfNotNull(player, secondaryPlayer, fadingPlayer).forEach {
                    it.pause()
                    it.stop()
                }
                wasPlayingBeforeAudioFocusLoss = false
                abandonAudioFocus()
            }
        }.onFailure { Timber.tag(TAG).e(it, "Failed to stop playback on task clear") }
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        latestMediaNotification = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        // Media3: coordinates notification/foreground teardown and stopSelf; required when
        // playback was ongoing (default super.onTaskRemoved keeps the service alive).
        runCatching { pauseAllPlayersAndStopSelf() }.onFailure { stopSelf() }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        // External controllers (Android Auto, Bluetooth, Wear) only connect when the user is using
        // them, and they keep this instance alive after a task clear, so they must lift the guard.
        if (controllerInfo.packageName != packageName) taskCleared = false
        return mediaSession
    }

    override fun onUpdateNotification(
        session: MediaSession,
        startInForegroundRequired: Boolean,
    ) {
        if (taskCleared) return
        try {
            super.onUpdateNotification(session, startInForegroundRequired)
        } catch (e: ForegroundServiceStartNotAllowedException) {
            handleForegroundServiceStartNotAllowed(e)
        } catch (e: IllegalStateException) {
            if (isForegroundServiceStartNotAllowedException(e)) {
                handleForegroundServiceStartNotAllowed(e)
            } else {
                throw e
            }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (taskCleared) {
            // A media button press (headset, car) is the user resuming; anything else is a stale restart.
            if (intent?.action != Intent.ACTION_MEDIA_BUTTON) {
                stopSelf()
                return START_NOT_STICKY
            }
            taskCleared = false
        }
        // On Android O+, every startForegroundService() call requires
        // Service.startForeground() to be called within a short timeout.
        // Some OEMs (e.g. MIUI) strictly enforce this even when the
        // service is already in the foreground, so promote here unless Media3 is handling a
        // notification dismissal. Re-promoting that intent immediately restores the dismissed
        // media control.
        val isNotificationDismissal =
            intent?.getBooleanExtra(MediaNotification.NOTIFICATION_DISMISSED_EVENT_KEY, false) == true
        // Widget refreshes always arrive via plain startService(), so they never need a
        // foreground promotion; promoting there posted a notification while nothing played.
        val isWidgetRefresh =
            intent?.action == MusicWidgetReceiver.ACTION_UPDATE_WIDGET ||
                intent?.action == PlaylistWidgetReceiver.ACTION_UPDATE_WIDGET ||
                intent?.action == TurntableWidgetReceiver.ACTION_UPDATE_TURNTABLE_WIDGET
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isNotificationDismissal && !isWidgetRefresh) {
            if (!ensureForegroundWithLatestNotificationOrStop()) {
                return START_NOT_STICKY
            }
        }
        if (intent?.action == null || isWidgetRefresh) {
            scheduleIdleForegroundCheck()
        } else {
            // A command that may start playback (alarm, widget play, media button): don't
            // drop the foreground state while its queue is still loading.
            screenOffHandler.removeCallbacks(idleForegroundCheck)
        }

        when (intent?.action) {
            ACTION_ALARM_TRIGGER -> {
                handleAlarmTrigger(intent)
            }

            MusicWidgetReceiver.ACTION_PLAY_PAUSE -> {
                if (player.isPlaying) player.pause() else player.play()
                updateWidgetUI(player.isPlaying)
            }

            MusicWidgetReceiver.ACTION_LIKE -> {
                toggleLike()
            }

            MusicWidgetReceiver.ACTION_NEXT -> {
                player.seekToNext()
                updateWidgetUI(player.isPlaying)
            }

            MusicWidgetReceiver.ACTION_PREVIOUS -> {
                player.seekToPrevious()
                updateWidgetUI(player.isPlaying)
            }

            MusicWidgetReceiver.ACTION_UPDATE_WIDGET,
            PlaylistWidgetReceiver.ACTION_UPDATE_WIDGET,
            TurntableWidgetReceiver.ACTION_UPDATE_TURNTABLE_WIDGET -> {
                updateWidgetUI(player.isPlaying)
            }

            PlaylistWidgetReceiver.ACTION_PLAY_TARGET -> {
                handlePlaylistWidgetPlay(intent)
            }
        }

        return super.onStartCommand(intent, flags, startId)
    }


    private fun handlePlaylistWidgetPlay(intent: Intent) {
        scope.launch {
            try {
                val queue = withContext(Dispatchers.IO) {
                    buildPlaylistWidgetQueue(intent)
                }
                if (queue == null) {
                    openPlaylistWidgetTarget(intent)
                    return@launch
                }
                playQueue(queue, playWhenReady = true)
                updateWidgetUI(true)
            } catch (t: Throwable) {
                Timber.tag(TAG).e(t, "Failed to start playlist widget target")
                openPlaylistWidgetTarget(intent)
            }
        }
    }

    private fun openPlaylistWidgetTarget(source: Intent) {
        val activityIntent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_WIDGET_TARGET
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(
                MainActivity.EXTRA_WIDGET_TARGET_TYPE,
                source.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_TYPE),
            )
            putExtra(
                MainActivity.EXTRA_WIDGET_TARGET_ID,
                source.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_ID),
            )
        }
        try {
            startActivity(activityIntent)
        } catch (t: Throwable) {
            Timber.tag(TAG).e(t, "Failed to open playlist widget target")
        }
    }

    private suspend fun buildPlaylistWidgetQueue(intent: Intent): Queue? {
        val targetType = intent.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_TYPE) ?: return null
        val targetId = intent.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_ID).orEmpty()
        val targetTitle = intent.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_TITLE)

        return when (targetType) {
            PlaylistWidgetReceiver.TARGET_TYPE_LOCAL -> {
                if (targetId.isBlank()) return null
                val songs = database.playlistSongs(targetId).first()
                if (songs.isEmpty()) return null
                val playlistName = database.playlist(targetId).first()?.playlist?.name ?: targetTitle
                ListQueue(
                    title = playlistName,
                    items = songs.map { it.song.toMediaItem() },
                )
            }

            PlaylistWidgetReceiver.TARGET_TYPE_ONLINE -> {
                if (targetId.isBlank()) return null
                val cachedPlaylist = database.playlistByBrowseId(targetId).first()
                val cachedSongs = cachedPlaylist?.let { database.playlistSongs(it.playlist.id).first() }.orEmpty()
                if (cachedSongs.isNotEmpty()) {
                    ListQueue(
                        title = cachedPlaylist?.playlist?.name ?: targetTitle,
                        items = cachedSongs.map { it.song.toMediaItem() },
                    )
                } else {
                    YouTubePlaylistQueue(
                        playlistId = targetId,
                        playlistTitle = targetTitle,
                    )
                }
            }

            PlaylistWidgetReceiver.TARGET_TYPE_LIKED -> {
                val songs = database.likedSongsByCreateDateAsc().first()
                if (songs.isEmpty()) return null
                ListQueue(
                    title = getString(R.string.liked_songs),
                    items = songs.map { it.toMediaItem() },
                )
            }

            PlaylistWidgetReceiver.TARGET_TYPE_DOWNLOADED -> {
                val songs = database.downloadedSongsByCreateDateAsc().first()
                if (songs.isEmpty()) return null
                ListQueue(
                    title = getString(R.string.downloaded_songs),
                    items = songs.map { it.toMediaItem() },
                )
            }

            PlaylistWidgetReceiver.TARGET_TYPE_TOP -> {
                val limit = targetId.toIntOrNull() ?: 50
                val songs = database.mostPlayedSongs(LocalDateTime.of(1970, 1, 1, 0, 0), limit = limit).first()
                if (songs.isEmpty()) return null
                ListQueue(
                    title = getString(R.string.my_top),
                    items = songs.map { it.toMediaItem() },
                )
            }

            else -> null
        }
    }

    private fun handleAlarmTrigger(intent: Intent) {
        scope.launch(Dispatchers.IO) {
            try {
                MusicAlarmScheduler.scheduleFromPreferences(this@MusicService)
            } catch (t: Throwable) {
                Timber.tag(TAG).e(t, "Failed to reschedule alarms after trigger")
            }
        }
        val playlistId = intent.getStringExtra(EXTRA_ALARM_PLAYLIST_ID).orEmpty()
        val alarmId = intent.getStringExtra(EXTRA_ALARM_ID).orEmpty()
        if (playlistId.isBlank()) {
            if (alarmId.isNotBlank()) {
                scope.launch(Dispatchers.IO) {
                    try {
                        val alarms = MusicAlarmStore.load(this@MusicService)
                        val updated =
                            alarms.map { alarm ->
                                if (alarm.id == alarmId) alarm.copy(enabled = false, nextTriggerAt = -1L) else alarm
                            }
                        MusicAlarmScheduler.scheduleAll(this@MusicService, updated)
                    } catch (t: Throwable) {
                        Timber.tag(TAG).e(t, "Failed to disable alarm with invalid playlist")
                    }
                }
            }
            return
        }
        val randomSong = intent.getBooleanExtra(EXTRA_ALARM_RANDOM_SONG, false)
        scope.launch {
            try {
                val playlistSongs =
                    withContext(Dispatchers.IO) {
                        database.playlistSongs(playlistId).first()
                    }
                if (playlistSongs.isEmpty()) {
                    if (alarmId.isNotBlank()) {
                        withContext(Dispatchers.IO) {
                            val alarms = MusicAlarmStore.load(this@MusicService)
                            val updated =
                                alarms.map { alarm ->
                                    if (alarm.id == alarmId) alarm.copy(enabled = false, nextTriggerAt = -1L) else alarm
                                }
                            MusicAlarmScheduler.scheduleAll(this@MusicService, updated)
                        }
                    }
                    return@launch
                }
                val items = playlistSongs.map { it.song.toMediaItem() }
                val playlistName =
                    withContext(Dispatchers.IO) {
                        database
                            .playlist(playlistId)
                            .first()
                            ?.playlist
                            ?.name
                    }
                withContext(Dispatchers.IO) {
                    MusicAlarmScheduler.scheduleFromPreferences(this@MusicService)
                }

                val alarmItems =
                    if (randomSong) {
                        val firstIndex = Random.nextInt(items.size)
                        buildList(items.size) {
                            add(items[firstIndex])
                            items.forEachIndexed { index, item ->
                                if (index != firstIndex) add(item)
                            }
                        }
                    } else {
                        items
                    }

                player.stop()
                player.clearMediaItems()
                playQueue(
                    ListQueue(
                        title = playlistName,
                        items = alarmItems,
                        startIndex = 0,
                        position = 0L,
                    ),
                    playWhenReady = true,
                )
            } catch (t: Throwable) {
                Timber.tag(TAG).e(t, "Failed to start alarm playback")
            }
        }
    }

    private fun handleForegroundServiceStartNotAllowed(error: Throwable?) {
        if (error != null) {
            Timber.tag(TAG).w(error, "Foreground service start denied during notification update")
        } else {
            Timber.tag(TAG).w("Foreground service start denied by MediaSessionService listener")
        }

        if (tryEnsureForegroundWithLatestNotification()) {
            return
        }

        if (!::player.isInitialized) {
            stopSelf()
            return
        }

        if (player.isPlaying) {
            Timber.tag(TAG).w("Keeping playback alive after denied foreground restart request")
            return
        }

        runCatching {
            pauseAllPlayersAndStopSelf()
        }.onFailure {
            Timber.tag(TAG).w(it, "Failed to stop service after foreground start denial")
            stopSelf()
        }
    }

    private fun isForegroundServiceStartNotAllowedException(error: IllegalStateException): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            error.javaClass.name == ForegroundServiceStartNotAllowedException::class.java.name

    /**
     * Updates all app widgets with current playback state
     */
    private var widgetUpdateInFlight = false
    private var pendingWidgetUpdate: Pair<Boolean, Boolean?>? = null

    private fun updateWidgetUI(
        isPlaying: Boolean,
        isLiked: Boolean? = currentSong.value?.song?.let { if (it.isEpisode) it.inLibrary != null else it.liked }
    ) {
        pendingWidgetUpdate = isPlaying to isLiked
        if (widgetUpdateInFlight) return
        widgetUpdateInFlight = true

        scope.launch {
            try {
                while (true) {
                    val (playing, isLikedRequested) = pendingWidgetUpdate ?: break
                    pendingWidgetUpdate = null

                    val songData = currentSong.value
                    val song = songData?.song
                    val songTitle = song?.title ?: getString(R.string.no_song_playing)
                    val artistName = songData?.artists?.joinToArtistString(getArtistSeparator(this@MusicService)) { it.name } ?: getString(R.string.tap_to_open)
                    val resolvedIsLiked = isLikedRequested == true

                    widgetManager.updateWidgets(
                        title = songTitle,
                        artist = artistName,
                        artworkUri = song?.thumbnailUrl,
                        isPlaying = playing,
                        isLiked = resolvedIsLiked,
                        duration = if (player.duration != C.TIME_UNSET) player.duration else 0,
                        currentPosition = player.currentPosition,
                    )
                }
            } catch (e: Exception) {
            } finally {
                widgetUpdateInFlight = false
            }
        }
    }

    private var widgetUpdateJob: Job? = null

    private fun startWidgetUpdates() {
        widgetUpdateJob?.cancel()
        if (isScreenOff) {
            widgetUpdateJob = null
            return
        }
        widgetUpdateJob =
            scope.launch {
                while (isActive) {
                    delay(1.seconds)
                    if (player.isPlaying) {
                        widgetManager.updateProgress(
                            duration = if (player.duration != C.TIME_UNSET) player.duration else 0,
                            currentPosition = player.currentPosition,
                        )
                    }
                }
            }
    }

    private fun stopWidgetUpdates() {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = null
    }

    /**
     * Get the stream URL for a given media ID.
     * This is used for Google Cast to send the audio URL to Chromecast.
     */
    suspend fun getStreamUrl(mediaId: String): String? =
        withContext(Dispatchers.IO) {
            try {
                val song = database.songEntity(mediaId)
                val playbackData =
                    InnerTubeXPlayer
                        .playerResponseForPlayback(
                            videoId = mediaId,
                            audioQuality = audioQuality,
                            connectivityManager = connectivityManager,
                            contentHints = ContentHints(
                                isExplicit = song?.explicit,
                                isUploaded = song?.isUploaded,
                            ),
                        ).getOrNull()
                playbackData?.streamUrl
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to get stream URL for Cast")
                null
            }
        }

    /**
     * Initialize Google Cast support
     */
    private fun initializeCast() {
        // Cast can no longer be turned off in the settings (an old "off" value is ignored).
        run {
            try {
                castConnectionHandler = CastConnectionHandler(this, scope, this)
                castConnectionHandler?.initialize()
                timber.log.Timber.d("Google Cast initialized")
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to initialize Google Cast")
            }
        }
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
            noteMissedBlend()
        } else if (oldPosition.mediaItemIndex != newPosition.mediaItemIndex) {
            _missedBlend.value = null
            _nextChange.value = null
            djDropReason = null
        }
        // A song that followed without a crossfade (a gapless album) still needs its own.
        if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) {
            scheduleCrossfade()
        }
    }

    private fun scheduleCrossfade() {
        crossfadeMessage?.cancel()
        crossfadeMessage = null
        djJob?.cancel()
        djJob = null
        discardPreparedPlayer()
        if (!isTempoShuffling || player.repeatMode == REPEAT_MODE_ONE || !player.hasNextMediaItem()) {
            _nextChange.value = null
        }

        val duration = player.duration
        if (duration == C.TIME_UNSET) return
        if (!player.hasNextMediaItem() && player.repeatMode != REPEAT_MODE_ONE) return

        val crossfadeTime =
            (duration - crossfadeDuration.toLong()).takeIf {
                crossfadeEnabled && crossfadeDuration > 0f && it > 0 && it > player.currentPosition &&
                    !(crossfadeGapless && isNextItemGapless())
            }
        crossfadeTime?.let(::scheduleCrossfadeAt)
        if (isTempoShuffling && player.playWhenReady && player.repeatMode != REPEAT_MODE_ONE) {
            djJob = scope.launch { prepareDjTransition(crossfadeTime) }
        }
    }

    private fun mayCrossfadeNow(): Boolean = player.isPlaying && sleepTimer?.pauseWhenSongEnd != true

    private fun scheduleCrossfadeAt(triggerTime: Long) {
        val targetMediaId = player.currentMediaItem?.mediaId

        crossfadeMessage = player.createMessage { _, _ ->
            if (mayCrossfadeNow() && player.currentMediaItem?.mediaId == targetMediaId) {
                startCrossfade()
            }
        }.apply {
            setLooper(Looper.getMainLooper())
            setPosition(triggerTime)
            send()
        }
    }

    /**
     * Looks for a way to blend the next song in on the beat, in the last part of this one, and does
     * it. Until then the plain crossfade at [crossfadeTime] stays scheduled, if there is to be one.
     *
     * The moment is fixed for two songs: if the user jumps past it, the song plays to its end.
     */
    private suspend fun prepareDjTransition(crossfadeTime: Long?) {
        val current = player.currentMediaItem ?: return
        val duration = player.duration
        if (current.metadata?.isEpisode == true) {
            _nextChange.value = null
            return
        }
        if (_nextChange.value == null) _nextChange.value = NextChange.Checking
        // Songs that are only skipped through aren't looked at.
        if (player.currentPosition < DJ_SKIP_THROUGH_MS) delay(DJ_SKIP_THROUGH_MS)
        var tries = 0
        val loads = HashMap<String, Int>()
        while (player.currentPosition < duration - DJ_GIVE_UP_MS) {
            val next = nextMediaItem()
            if (next == null || next.metadata?.isEpisode == true) {
                _nextChange.value = null
                delay(DJ_RETRY_MS)
                continue
            }
            // The player usually stores both parts by itself. After a jump in the song, or while it
            // loads only a few minutes ahead, it doesn't, and they are loaded just for this.
            val isWaitOver = tries++ >= DJ_TRIES_BEFORE_LOADING || duration - player.currentPosition < DJ_LOAD_NOW_MS
            val loadsSoFar = loads[next.mediaId] ?: 0
            val mayLoad = isWaitOver && loadsSoFar < DJ_MAX_LOADS && mayLoadForTempo()
            if (mayLoad) loads[next.mediaId] = loadsSoFar + 1
            // Only the reading happens in the background; the player may only be asked from here.
            val (ending, beginning) =
                withContext(Dispatchers.IO) {
                    songBeatReader.ending(current.mediaId, duration, mayLoad) { isActive } to
                        songBeatReader.beginning(next.mediaId, mayLoad) { isActive }
                }
            val isStillNext = { nextMediaItem()?.mediaId == next.mediaId }
            if (!isStillNext()) continue
            // Reading takes a while, so the moment may be over by now.
            val plan =
                ChangePlan.of(
                    ending = ending,
                    beginning = beginning,
                    durationMs = duration.toDouble(),
                    blendMs = DJ_BLEND_MS,
                    reachableFromMs = (player.currentPosition + DJ_MIN_PREPARE_MS).toDouble(),
                    triedLoading = mayLoad || loadsSoFar > 0,
                )
            _nextChange.value = plan.change
            val transition = plan.transition
            if (transition != null) {
                Timber.tag(TAG).d("DJ transition into ${next.mediaId}: $transition")
                if (waitForPosition(transition.outMs.toLong() - DJ_PREPARE_LEAD_MS, isStillNext) &&
                    startDjTransition(transition, crossfadeTime)
                ) {
                    return
                }
                // There may be another next song.
                delay(DJ_TICK_MS)
                continue
            }
            // The songs may still be loading, or the queue may change.
            delay(DJ_RETRY_MS)
        }
        // After a jump to the very end, the blend that was planned can't happen anymore.
        if (_nextChange.value is NextChange.Blend) _nextChange.value = NextChange.Normal(NextChange.Reason.MomentOver)
    }

    /** Remembers why the song that starts now wasn't blended in. */
    private fun noteMissedBlend() {
        _missedBlend.value =
            when (val change = _nextChange.value) {
                null -> null
                is NextChange.Normal -> djDropReason ?: change.reason
                is NextChange.Checking -> djDropReason ?: NextChange.Reason.NotLoaded
                is NextChange.Blend -> djDropReason ?: NextChange.Reason.Interrupted
            }
        _nextChange.value = null
        djDropReason = null
    }

    /** False when the blend could not be done. */
    private suspend fun startDjTransition(
        transition: DjTransition,
        crossfadeTime: Long?,
    ): Boolean {
        if (isCrossfading) return false
        crossfadeMessage?.cancel()
        crossfadeMessage = null

        val base = userPlaybackParameters
        val songs = mediaIds(player)
        // Set early, as sound is processed ahead of being heard.
        setBassCut(player, player.currentMediaItem, transition.playingBassCut)
        val prepared =
            prepareSecondaryPlayer(
                index = player.nextMediaItemIndex,
                positionMs = transition.inMs.toLong(),
                parameters = PlaybackParameters((base.speed * transition.tempoRatio).toFloat(), base.pitch),
                play = false,
                bassCut = transition.nextBassCut,
            )
        waitForPosition((transition.outMs - djStartLatencyMs * base.speed).toLong())

        val isReady = prepared != null && prepared === secondaryPlayer && prepared.playbackState == Player.STATE_READY
        if (isReady && mayCrossfadeNow() && base == player.playbackParameters && songs == mediaIds(player)) {
            performCrossfadeSwap(transition)
            return true
        }
        Timber.tag(TAG).d("DJ transition dropped, next song ready: $isReady")
        djDropReason = if (isReady) NextChange.Reason.Interrupted else NextChange.Reason.NotReady
        discardPreparedPlayer()
        if (crossfadeTime != null) {
            if (player.currentPosition < crossfadeTime) {
                scheduleCrossfadeAt(crossfadeTime)
            } else if (mayCrossfadeNow()) {
                startCrossfade()
            }
        }
        return false
    }

    private fun setBassCut(
        player: Player,
        song: MediaItem?,
        cut: BassCut?,
    ) {
        playerBassCutProcessors[player]?.setCut(song?.mediaId ?: return, cut)
    }

    private fun mediaIds(player: Player) = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }

    private fun nextMediaItem(): MediaItem? =
        player.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET }?.let(player::getMediaItemAt)

    /** False if [isWanted] stopped being true before. */
    private suspend fun waitForPosition(
        positionMs: Long,
        isWanted: () -> Boolean = { true },
    ): Boolean {
        while (true) {
            if (!isWanted()) return false
            val speed = player.playbackParameters.speed.coerceAtLeast(0.01f)
            val remaining = ((positionMs - player.currentPosition) / speed).toLong()
            if (remaining <= 0) return true
            // Long waits are cut short, as the speed can change; the last bit is checked closely.
            delay(if (remaining > 400) (remaining - 200).coerceAtMost(5_000) else remaining.coerceAtMost(5))
        }
    }

    private fun discardPreparedPlayer() {
        // The playing song goes on without a blend, so it keeps its bass. During a blend it is the
        // next song already, whose cut has to stay.
        if (!isCrossfading) setBassCut(player, player.currentMediaItem, null)
        secondaryPlayer?.let {
            it.removeListener(secondaryPlayerListener)
            releaseExoPlayer(it)
        }
        secondaryPlayer = null
    }

    private fun isNextItemGapless(): Boolean {
        val current = player.currentMediaItem?.mediaMetadata ?: return false
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return false
        val next = player.getMediaItemAt(nextIndex).mediaMetadata
        return current.albumTitle != null && current.albumTitle == next.albumTitle
    }

    private fun startCrossfade() {
        if (isCrossfading) return

        // For repeat-one, crossfade back into the same track
        val targetIndex =
            if (player.repeatMode == REPEAT_MODE_ONE) {
                player.currentMediaItemIndex
            } else {
                player.nextMediaItemIndex
            }
        if (targetIndex == C.INDEX_UNSET) return

        prepareSecondaryPlayer(targetIndex, positionMs = 0, parameters = userPlaybackParameters, play = true) ?: return
        noteMissedBlend()
        performCrossfadeSwap()
    }

    /** Loads the queue into a second player, silent and standing at [index]. */
    private fun prepareSecondaryPlayer(
        index: Int,
        positionMs: Long,
        parameters: PlaybackParameters,
        play: Boolean,
        bassCut: BassCut? = null,
    ): ExoPlayer? {
        val secPlayer = createExoPlayer()
        secondaryPlayer = secPlayer
        setBassCut(secPlayer, player.getMediaItemAt(index), bassCut)
        secPlayer.addListener(secondaryPlayerListener)
        secPlayer.setMediaItems(List(player.mediaItemCount) { player.getMediaItemAt(it) })
        secPlayer.seekTo(index, positionMs)
        secPlayer.volume = 0f
        secPlayer.playbackParameters = parameters
        copyPlayOrder(secPlayer)

        try {
            secPlayer.prepare()
            secPlayer.playWhenReady = play
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to prepare secondary player for crossfade")
            discardPreparedPlayer()
            return null
        }
        return secPlayer
    }

    private fun copyPlayOrder(target: ExoPlayer) {
        target.repeatMode = player.repeatMode
        target.shuffleModeEnabled = player.shuffleModeEnabled
        if (target.shuffleOrder !== player.shuffleOrder) target.setShuffleOrder(player.shuffleOrder)
    }

    /** With a [transition] the next player is ready but not playing yet, and is started here. */
    private fun performCrossfadeSwap(transition: DjTransition? = null) {
        isCrossfading = true
        val nextPlayer = secondaryPlayer ?: return
        val currentPlayer = player
        djGlideJob?.cancel()
        djSpeed = null
        if (transition != null) {
            copyPlayOrder(nextPlayer)
            djSpeed = DjSpeed(nextPlayer, base = currentPlayer.playbackParameters)
            _nextChange.value = null
            _missedBlend.value = null
            djDropReason = null
        }

        fadingPlayer = currentPlayer
        player = nextPlayer
        secondaryPlayer = null

        // Do not persist the retired player's temporary repeat-off state.
        fadingPlayer?.removeListener(this)
        sleepTimer?.let { timer -> fadingPlayer?.removeListener(timer) }
        fadingPlayer?.repeatMode = Player.REPEAT_MODE_OFF
        fadingPlayer?.let {
            val currentIndex = it.currentMediaItemIndex
            if (currentIndex < it.mediaItemCount - 1) {
                it.removeMediaItems(currentIndex + 1, it.mediaItemCount)
            }
        }

        player.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isCrossfading && fadingPlayer != null) {
                        if (isPlaying) {
                            fadingPlayer?.play()
                        } else {
                            fadingPlayer?.pause()
                        }
                    } else {
                        player.removeListener(this)
                    }
                }
            },
        )

        nextPlayer.removeListener(secondaryPlayerListener)
        nextPlayer.addListener(this)
        sleepTimer?.let { nextPlayer.addListener(it) }
        if (transition != null) nextPlayer.play()
        // Only now, so the app never sees the new player standing still.
        _playerFlow.value = nextPlayer

        sleepTimer?.player = player

        try {
            mediaSession?.let { (it as MediaSession).player = player }
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Failed to swap player in MediaSession")
        }

        // secondaryPlayer was playing this item silently in the background without
        // `this` attached as a listener, so its real transition into this item never
        // reached onMediaItemTransition. Re-fire it manually now that the swap is done
        // so metadata recovery, cache marking, scrobbling, and normalization all run.
        onMediaItemTransition(player.currentMediaItem, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        if (transition != null) {
            // This player finished loading its queue before anyone listened, so say it now.
            onEvents(
                player,
                Player.Events(
                    FlagSet
                        .Builder()
                        .addAll(EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, EVENT_POSITION_DISCONTINUITY)
                        .build(),
                ),
            )
        }

        val previousAudioSessionId = fadingPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET

        openAudioEffectSession()

        crossfadeJob =
            scope.launch {
                if (transition != null) {
                    val songId = nextPlayer.currentMediaItem?.mediaId
                    blendOnBeat(transition, songId)
                    cleanupCrossfade(fadingPlayerSessionId = previousAudioSessionId)
                    djGlideJob = scope.launch { glideToNormalSpeed(songId) }
                    return@launch
                }
                val speed = fadingPlayer?.playbackParameters?.speed?.coerceAtLeast(0.01f) ?: 1f
                val duration = (crossfadeDuration / speed).toLong()
                val steps = 20
                val stepTime = duration / steps
                val startVolume =
                    try {
                        fadingPlayer?.volume ?: 1f
                    } catch (e: Exception) {
                        1f
                    }

                for (i in 0..steps) {
                    if (!isActive) break
                    while (!player.isPlaying && isActive) {
                        delay(100)
                    }

                    val progress = i / steps.toFloat()
                    val fadeIn = 1.0f - (1.0f - progress) * (1.0f - progress)
                    val fadeOut = (1.0f - progress) * (1.0f - progress)

                    try {
                        player.volume = startVolume * fadeIn
                        fadingPlayer?.volume = startVolume * fadeOut
                    } catch (e: Exception) {
                        break
                    }

                    delay(stepTime)
                }

                try {
                    fadingPlayer?.volume = 0f
                    player.volume = startVolume
                } catch (e: Exception) {
                }

                cleanupCrossfade(fadingPlayerSessionId = previousAudioSessionId)
            }
    }

    /** Fades from the old to the new song while holding the new one on the old one's beat. */
    private suspend fun blendOnBeat(
        transition: DjTransition,
        songId: String?,
    ) {
        val incoming = player
        val outgoing = fadingPlayer ?: return
        val speed = djSpeed ?: return
        val volume = outgoing.volume
        val errors = ArrayList<Double>()
        var measured = false
        // Reported positions are only right once the audio output has settled.
        var ticksToSkip = DJ_SETTLE_TICKS

        while (incoming.currentMediaItem?.mediaId == songId) {
            if (!incoming.isPlaying) {
                errors.clear()
                ticksToSkip = DJ_SETTLE_TICKS
                delay(100)
                continue
            }
            val outPosition = outgoing.currentPosition.toDouble()
            val inPosition = incoming.currentPosition.toDouble()
            val progress = (outPosition - transition.outMs) / transition.durationMs
            if (progress >= 1 || outgoing.playbackState != Player.STATE_READY) break
            val volumes =
                transition.volumesAt(
                    outPositionMs = outPosition,
                    inPositionMs = inPosition,
                    playingGain = playerNormalizationProcessors[outgoing]?.linearGain ?: 1.0,
                    nextGain = playerNormalizationProcessors[incoming]?.linearGain ?: 1.0,
                )
            incoming.volume = volume * volumes.next
            outgoing.volume = volume * volumes.playing

            if (ticksToSkip > 0) {
                ticksToSkip--
            } else {
                errors.add(transition.beatErrorMs(outPosition, inPosition))
                if (errors.size == DJ_ERROR_SAMPLES) {
                    val error = errors.sorted()[errors.size / 2]
                    errors.clear()
                    if (!measured) {
                        measured = true
                        val late = -transition.startErrorMs(outPosition, inPosition) / speed.base.speed
                        djStartLatencyMs = (djStartLatencyMs + late).coerceIn(0.0, 500.0)
                    }
                    Timber.tag(TAG).d("DJ transition is %.0f ms off the beat", error)
                    val nudge = if (abs(error) < DJ_GOOD_ERROR_MS) 0.0 else (error / 1_200).coerceIn(-0.05, 0.05)
                    speed.set(transition.tempoRatio * (1 - nudge))
                }
            }
            delay(DJ_TICK_MS)
        }
        incoming.volume = volume
        outgoing.volume = 0f
    }

    /** Brings the new song from the old one's tempo back to its own, too slowly to notice. */
    private suspend fun glideToNormalSpeed(songId: String?) {
        val speed = djSpeed ?: return
        val from = speed.ratio
        try {
            for (step in 1 until DJ_GLIDE_STEPS) {
                if (speed.player.currentMediaItem?.mediaId != songId) break
                delay(DJ_GLIDE_STEP_MS)
                speed.set(from + (1 - from) * step / DJ_GLIDE_STEPS)
            }
        } finally {
            speed.set(1.0)
            if (djSpeed === speed) djSpeed = null
        }
    }

    private fun cleanupCrossfade(fadingPlayerSessionId: Int = C.AUDIO_SESSION_ID_UNSET) {
        fadingPlayer?.let { previousPlayer ->
            previousPlayer.stop()
            previousPlayer.clearMediaItems()
            releaseExoPlayer(previousPlayer)
        }
        fadingPlayer = null
        crossfadeJob = null
        isCrossfading = false
        // Jumping back to the start of the song later must not take its bass out again.
        setBassCut(player, player.currentMediaItem, null)
        applyEffectiveVolume()
        sleepTimer?.notifySongTransition()

        applyCachedAudioNormalizationNow()

        if (fadingPlayerSessionId != C.AUDIO_SESSION_ID_UNSET && fadingPlayerSessionId > 0) {
            closeAudioEffectSession(sessionIdOverride = fadingPlayerSessionId, clearNormalizationCache = true)
        }
    }

    private fun releaseExoPlayer(player: ExoPlayer) {
        historyReporters.remove(player)?.close()
        playerNormalizationProcessors.remove(player)
        playerBassCutProcessors.remove(player)
        playerSilenceProcessors.remove(player)
        playerEqualizerProcessors.remove(player)?.let(equalizerService::removeAudioProcessor)
        player.release()
    }

    private data class CrossfadeSettings(
        val enabled: Boolean,
        val durationSeconds: Float,
        val skipGapless: Boolean,
    )

    /** Speeds [player] up or down for a DJ transition, on top of the speed the user chose. */
    private class DjSpeed(
        val player: ExoPlayer,
        val base: PlaybackParameters,
    ) {
        private var applied = player.playbackParameters
        val ratio: Double get() = applied.speed.toDouble() / base.speed

        /** False once the user has changed the speed. */
        val isInCharge: Boolean get() = player.playbackParameters == applied

        fun set(ratio: Double) {
            if (!isInCharge) return
            val wanted = if (ratio == 1.0) base else PlaybackParameters((base.speed * ratio).toFloat(), base.pitch)
            if (wanted == applied) return
            applied = wanted
            player.playbackParameters = wanted
        }
    }

    companion object {
        private const val DJ_BLEND_MS = 16_000.0
        private const val SONG_TEMPOS_FILE = "song_tempos.txt"
        private const val MAX_LIGHT_START_BYTES = 1_000_000L

        /** This close to the end no blend fits anymore. */
        private const val DJ_GIVE_UP_MS = 5_000L
        private const val DJ_SKIP_THROUGH_MS = 3_000L
        private const val DJ_PREPARE_LEAD_MS = 8_000L
        private const val DJ_MIN_PREPARE_MS = 1_500L
        private const val DJ_RETRY_MS = 5_000L
        private const val DJ_TRIES_BEFORE_LOADING = 2
        private const val DJ_LOAD_NOW_MS = 60_000L
        private const val DJ_MAX_LOADS = 3
        private const val DJ_TICK_MS = 40L
        private const val DJ_SETTLE_TICKS = 10
        private const val DJ_ERROR_SAMPLES = 9
        private const val DJ_GOOD_ERROR_MS = 8.0
        private const val DJ_GLIDE_STEPS = 32
        private const val DJ_GLIDE_STEP_MS = 500L

        /** A play counts (history, stats, YouTube history) after 15 seconds of listening. */
        const val HISTORY_THRESHOLD_MS = 15_000L
        const val KARAOKE_LEAD_MS = 300
        const val NORMAL_LEAD_MS = 1_000
        private const val AUDIO_OUTPUT_CHANNEL_ID = "audio_output_prompt"
        const val AUDIO_OUTPUT_NOTIFICATION_ID = 7342
        private const val AUDIO_OUTPUT_OPEN_CHECK_MS = 900L
        private const val AUDIO_OUTPUT_PROMPT_TIMEOUT_MS = 15_000L

        const val ACTION_ALARM_TRIGGER = "com.metrolist.music.action.ALARM_TRIGGER"
        const val EXTRA_ALARM_ID = "extra_alarm_id"
        const val EXTRA_ALARM_PLAYLIST_ID = "extra_alarm_playlist_id"
        const val EXTRA_ALARM_RANDOM_SONG = "extra_alarm_random_song"

        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val YOUTUBE_PLAYLIST = "youtube_playlist"
        const val SEARCH = "search"
        const val SHUFFLE_ACTION = "__shuffle__"

        const val CHANNEL_ID = "music_channel_01"
        const val NOTIFICATION_ID = 888
        private const val IDLE_FOREGROUND_CHECK_DELAY_MS = 4_000L
        const val ERROR_CODE_NO_STREAM = 1000001
        const val CHUNK_LENGTH = 512 * 1024L
        const val PERSISTENT_QUEUE_FILE = "persistent_queue.data"
        const val PERSISTENT_AUTOMIX_FILE = "persistent_automix.data"
        const val PERSISTENT_SUGGESTIONS_FILE = "persistent_suggestions.txt"
        const val PERSISTENT_PLAYER_STATE_FILE = "persistent_player_state.data"
        const val MAX_CONSECUTIVE_ERR = 5
        const val MAX_RETRY_COUNT = 12

        private const val INITIAL_BUFFER_RECOVERY_DELAY_MS = 15_000L
        private const val INITIAL_BUFFER_RECOVERY_POSITION_MS = 5_000L
        private const val TAG = "MusicService"
        private const val MIN_UPCOMING_SONGS = 10

        @Volatile
        var isRunning = false
            private set
            
        @Volatile
        var shutdownDeferred = kotlinx.coroutines.CompletableDeferred<Unit>().apply { complete(Unit) }
    }
}

internal fun normalizationGainMb(
    loudnessDb: Double?,
    perceptualLoudnessDb: Double?,
    targetLufs: Float,
): Int? {
    val measuredLufs = perceptualLoudnessDb ?: loudnessDb?.let { it + LoudnessLevel.AGGRESSIVE.targetLufs }
    return measuredLufs
        ?.let { (-(it - targetLufs) * 100.0).toInt() }
        ?.coerceIn(-1500, 300)
}
