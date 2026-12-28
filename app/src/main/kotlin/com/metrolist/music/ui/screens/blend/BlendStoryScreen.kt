/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.blend

import com.metrolist.music.genre.localizedGenre
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.metrolist.music.R
import com.metrolist.music.blend.BlendSong
import com.metrolist.music.blend.BlendSource
import com.metrolist.music.blend.TasteBlend
import com.metrolist.music.blend.TasteBlends
import com.metrolist.music.ui.screens.wrapped.Body
import com.metrolist.music.ui.screens.wrapped.Cover
import com.metrolist.music.ui.screens.wrapped.Label
import com.metrolist.music.ui.screens.wrapped.LocalReveal
import com.metrolist.music.ui.screens.wrapped.LocalWrapActive
import com.metrolist.music.ui.screens.wrapped.Panel
import com.metrolist.music.ui.screens.wrapped.StoryCard
import com.metrolist.music.ui.screens.wrapped.StoryCards
import com.metrolist.music.ui.screens.wrapped.StoryControls
import com.metrolist.music.ui.screens.wrapped.Title
import com.metrolist.music.ui.screens.wrapped.WrapBubbles
import com.metrolist.music.ui.screens.wrapped.WrapDisplayFont
import com.metrolist.music.ui.screens.wrapped.WrapSong
import com.metrolist.music.ui.screens.wrapped.confetti
import com.metrolist.music.ui.screens.wrapped.countUp
import com.metrolist.music.ui.screens.wrapped.rememberStoryAudio
import com.metrolist.music.ui.screens.wrapped.reveal
import com.metrolist.music.ui.screens.wrapped.shareImage
import com.metrolist.music.ui.utils.resize
import kotlinx.coroutines.launch

private val BlendColors = listOf(Color(0xFFFF5F6D), Color(0xFF7B2FF7), Color(0xFF11998E))
private val FriendColor = Color(0xFFFFD166)

internal enum class BlendPage(
    vararg colors: Long,
) {
    MATCH(0xFFFF5F6D, 0xFF7B2FF7, 0xFF1B0B3A),
    SONG(0xFF1A1A2E, 0xFF3A1C71, 0xFFD76D77),
    ARTISTS(0xFF2B1055, 0xFF4B3A9E, 0xFF7597DE),
    GENRES(0xFFC31432, 0xFF5B0E3A, 0xFF240B36),
    HOURS(0xFF0B0B1E, 0xFF1E3C72, 0xFF2A5298),
    SWAP(0xFF134E5E, 0xFF3D8070, 0xFF71B280),
    SUMMARY(0xFFFF5F6D, 0xFF7B2FF7, 0xFF11998E),
    ;

    val colors = colors.map { Color(it) }
}

/** The cards that have something to show, each with a song of its own while there are enough. */
internal fun blendPages(blend: TasteBlend): List<Pair<BlendPage, BlendSong?>> {
    val pages =
        BlendPage.entries.filter { page ->
            when (page) {
                BlendPage.SONG -> blend.unitingSong != null
                BlendPage.ARTISTS -> blend.artists.isNotEmpty()
                BlendPage.GENRES -> blend.genres.isNotEmpty()
                BlendPage.HOURS -> blend.sharedDayPart != null
                BlendPage.SWAP -> blend.fromFriend.isNotEmpty() && blend.fromMe.isNotEmpty()
                else -> true
            }
        }
    val everything = blend.sharedSongs + blend.artists.mapNotNull { it.song } + blend.fromFriend + blend.fromMe
    val used = HashSet<String>()
    val songs = HashMap<BlendPage, BlendSong>()
    // The cards about a certain song choose first; the others take what is left.
    val order = listOf(BlendPage.SONG, BlendPage.SWAP, BlendPage.ARTISTS) + pages
    for (page in order.distinct().filter { it in pages }) {
        val own =
            when (page) {
                BlendPage.SONG -> listOfNotNull(blend.unitingSong)
                BlendPage.SWAP -> blend.fromFriend
                BlendPage.ARTISTS -> blend.artists.mapNotNull { it.song }
                else -> emptyList()
            }
        (own + everything).firstOrNull { used.add(it.id) }?.let { songs[page] = it }
    }
    return pages.map { it to songs[it] }
}

private fun BlendSong.toStorySong() = WrapSong(id, title, artistNames, thumbnailUrl, durationSec)

/** The match of a shared taste playlist as a Wrap-like story. */
@Composable
fun BlendStoryScreen(
    navController: NavController,
    playlistId: String,
    viewModel: BlendStoryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val blends by TasteBlends.all(context).collectAsStateWithLifecycle()
    val blend = blends[playlistId]
    val audio = rememberStoryAudio(viewModel.wrapRepository)
    if (blend == null) {
        LaunchedEffect(Unit) { navController.navigateUp() }
        return
    }
    val pages = remember(blend) { blendPages(blend) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        StoryCards(
            cards =
                remember(pages) {
                    pages.map { (page, song) ->
                        StoryCard(
                            name = page.name.lowercase(),
                            colors = page.colors,
                            seed = page.ordinal + 20,
                            song = song?.toStorySong(),
                            hasShareButton = page != BlendPage.SUMMARY,
                        )
                    }
                },
            title = "${blend.myName} + ${blend.friendName}",
            shareName = "musicard-blend",
            audio = audio,
            onClose = { navController.navigateUp() },
        ) { index, controls -> BlendPageContent(pages[index].first, blend, controls) }
    }
}

@Composable
internal fun ColumnScope.BlendPageContent(
    page: BlendPage,
    blend: TasteBlend,
    controls: StoryControls,
) {
    when (page) {
        BlendPage.MATCH -> MatchPage(blend)
        BlendPage.SONG -> SongPage(blend)
        BlendPage.ARTISTS -> ArtistsPage(blend, controls)
        BlendPage.GENRES -> GenresPage(blend)
        BlendPage.HOURS -> HoursPage(blend)
        BlendPage.SWAP -> SwapPage(blend, controls)
        BlendPage.SUMMARY -> SummaryPage(blend)
    }
}

@Composable
private fun percentText(percent: Int) = stringResource(R.string.blend_percent, percent)

private fun matchTitle(percent: Int): Int =
    when {
        percent >= 85 -> R.string.blend_match_twins
        percent >= 65 -> R.string.blend_match_close
        percent >= 40 -> R.string.blend_match_middle
        percent >= 20 -> R.string.blend_match_far
        else -> R.string.blend_match_opposite
    }

@Composable
private fun ColumnScope.MatchPage(blend: TasteBlend) {
    Spacer(Modifier.weight(0.6f))
    Label(stringResource(R.string.blend_match_label))
    Text(
        percentText(countUp(blend.percent.toLong()).toInt()),
        color = Color.White,
        fontFamily = WrapDisplayFont,
        fontSize = 96.sp,
        lineHeight = 108.sp,
        maxLines = 1,
        modifier = Modifier.reveal().confetti(delayMs = 1_600),
    )
    Title(stringResource(matchTitle(blend.percent)))
    Spacer(Modifier.height(18.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            blend.sharedSongCount to R.string.blend_shared_songs,
            blend.sharedArtistCount to R.string.blend_shared_artists,
            blend.sharedGenreCount to R.string.blend_shared_genres,
        ).forEach { (count, label) ->
            Panel(Modifier.weight(1f)) {
                Text("$count", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text(stringResource(label), color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, lineHeight = 15.sp, minLines = 2)
            }
        }
    }
    Spacer(Modifier.weight(1f))
}

@Composable
private fun SongPage(blend: TasteBlend) {
    val song = blend.unitingSong ?: return
    Spacer(Modifier.height(20.dp))
    Label(stringResource(R.string.blend_song_label))
    Spacer(Modifier.height(14.dp))
    Box(Modifier.confetti(delayMs = 500)) { Cover(song.thumbnailUrl, 230, RoundedCornerShape(22.dp)) }
    Spacer(Modifier.height(16.dp))
    Title(song.title, 30)
    Body(song.artistNames)
    Spacer(Modifier.height(18.dp))
    Panel {
        Body(stringResource(R.string.blend_song_ranks, blend.unitingSongMyRank, blend.friendName, blend.unitingSongFriendRank))
    }
}

@Composable
private fun ArtistsPage(
    blend: TasteBlend,
    controls: StoryControls,
) {
    val first = blend.artists.first()
    Spacer(Modifier.height(14.dp))
    Label(stringResource(R.string.blend_artists_label))
    Spacer(Modifier.height(14.dp))
    Cover(first.thumbnailUrl, 150, CircleShape)
    Spacer(Modifier.height(12.dp))
    Title(first.name, 28)
    Body(stringResource(R.string.blend_artist_title))
    Spacer(Modifier.height(16.dp))
    blend.artists.drop(1).forEach { artist ->
        StoryRow(
            title = artist.name,
            subtitle = stringResource(R.string.blend_ranks_short, blend.myName, artist.myRank, blend.friendName, artist.friendRank),
            thumbnailUrl = artist.thumbnailUrl,
            round = true,
            onClick = artist.song?.let { song -> { controls.pickSong(song.toStorySong()) } },
        )
    }
}

@Composable
private fun StoryRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    round: Boolean,
    onClick: (() -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .reveal()
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        CompositionLocalProvider(LocalReveal provides null) {
            Cover(thumbnailUrl, 48, if (round) CircleShape else RoundedCornerShape(10.dp))
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun GenresPage(blend: TasteBlend) {
    val max = blend.genres.maxOf { maxOf(it.mine, it.friend) }.coerceAtLeast(1)
    Spacer(Modifier.height(20.dp))
    Label(stringResource(R.string.blend_genres_label))
    Spacer(Modifier.height(8.dp))
    Title(blend.genres.first().name, 34)
    Spacer(Modifier.height(14.dp))
    blend.genres.forEach { genre ->
        Column(Modifier.reveal().fillMaxWidth().padding(vertical = 8.dp)) {
            Text(localizedGenre(genre.name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Bar(genre.mine, max, Color.White)
            Bar(genre.friend, max, FriendColor)
        }
    }
    Spacer(Modifier.height(10.dp))
    Legend(blend)
}

@Composable
private fun Bar(
    value: Int,
    max: Int,
    color: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        Box(
            Modifier
                .weight(1f)
                .height(9.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.15f)),
        ) {
            Box(Modifier.fillMaxWidth(value.toFloat() / max).fillMaxHeight().clip(CircleShape).background(color))
        }
        Text(
            percentText(value),
            color = Color.White,
            fontSize = 12.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.width(46.dp),
        )
    }
}

@Composable
private fun Legend(blend: TasteBlend) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.reveal()) {
        listOf(blend.myName to Color.White, blend.friendName to FriendColor).forEach { (name, color) ->
            Box(Modifier.size(11.dp).clip(CircleShape).background(color))
            Text(
                name,
                color = Color.White,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(start = 6.dp, end = 16.dp),
            )
        }
    }
}

private val DayPartNames =
    listOf(R.string.blend_day_night, R.string.blend_day_morning, R.string.blend_day_afternoon, R.string.blend_day_evening)

private val DayPartTitles =
    listOf(R.string.blend_hours_night, R.string.blend_hours_morning, R.string.blend_hours_afternoon, R.string.blend_hours_evening)

@Composable
private fun HoursPage(blend: TasteBlend) {
    val max = (blend.myDayParts + blend.friendDayParts).maxOrNull()?.coerceAtLeast(1) ?: 1
    Spacer(Modifier.height(20.dp))
    Label(stringResource(R.string.blend_hours_label))
    Spacer(Modifier.height(8.dp))
    Title(stringResource(DayPartTitles[blend.sharedDayPart ?: 0]), 30)
    Spacer(Modifier.height(24.dp))
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.reveal().fillMaxWidth().height(230.dp),
    ) {
        DayPartNames.forEachIndexed { index, name ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    listOf(blend.myDayParts to Color.White, blend.friendDayParts to FriendColor).forEach { (parts, color) ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight((parts.getOrElse(index) { 0 }.toFloat() / max).coerceAtLeast(0.02f))
                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                .background(color),
                        )
                    }
                }
                Text(stringResource(name), color = Color.White, fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    Legend(blend)
}

@Composable
private fun SwapPage(
    blend: TasteBlend,
    controls: StoryControls,
) {
    Spacer(Modifier.height(20.dp))
    Title(stringResource(R.string.blend_swap_title), 28)
    listOf(
        stringResource(R.string.blend_swap_from_friend, blend.friendName) to blend.fromFriend,
        stringResource(R.string.blend_swap_from_me, blend.friendName) to blend.fromMe,
    ).forEach { (label, songs) ->
        Spacer(Modifier.height(20.dp))
        Label(label)
        Spacer(Modifier.height(4.dp))
        songs.forEach { song ->
            StoryRow(song.title, song.artistNames, song.thumbnailUrl, round = false) { controls.pickSong(song.toStorySong()) }
        }
    }
}

@Composable
private fun ColumnScope.SummaryPage(blend: TasteBlend) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    SummaryContent(blend)
    // The shared picture: a full 9:16 story, drawn off screen into a layer and never shown here.
    Box(Modifier.size(0.dp)) {
        Box(
            Modifier
                .requiredSize(360.dp, 640.dp)
                .drawWithContent { layer.record { this@drawWithContent.drawContent() } },
        ) {
            CompositionLocalProvider(LocalReveal provides null, LocalWrapActive provides true) { BlendShareImage(blend) }
        }
    }
    Spacer(Modifier.weight(1f))
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White)
                .clickable { scope.launch { shareImage(context, layer.toImageBitmap().asAndroidBitmap(), "musicard-blend.png") } }
                .padding(14.dp),
    ) {
        Text(stringResource(R.string.wrap_share), color = Color(0xFF111111), fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
internal fun BlendShareImage(blend: TasteBlend) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        WrapBubbles(colors = BlendColors, seed = 5, animated = false, blurred = false)
        Column(Modifier.fillMaxSize().padding(26.dp)) {
            Spacer(Modifier.height(20.dp))
            SummaryContent(blend)
            Spacer(Modifier.weight(1f))
            Text("Musicard", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
    }
}

@Composable
private fun SummaryContent(blend: TasteBlend) {
    Label(stringResource(R.string.blend_match_label))
    Text(
        percentText(blend.percent),
        color = Color.White,
        fontFamily = WrapDisplayFont,
        fontSize = 76.sp,
        lineHeight = 86.sp,
        modifier = Modifier.reveal(),
    )
    Title("${blend.myName} + ${blend.friendName}", 22)
    Spacer(Modifier.height(14.dp))
    blend.unitingSong?.let {
        StoryRow(it.title, stringResource(R.string.blend_song_label), it.thumbnailUrl, round = false, onClick = null)
    }
    blend.artists.firstOrNull()?.let {
        StoryRow(it.name, stringResource(R.string.blend_summary_artist), it.thumbnailUrl, round = true, onClick = null)
    }
    blend.genres.firstOrNull()?.let {
        Spacer(Modifier.height(8.dp))
        Panel { Body(stringResource(R.string.blend_summary_genre, localizedGenre(it.name))) }
    }
    blend.sharedDayPart?.let {
        Spacer(Modifier.height(8.dp))
        Panel { Body(stringResource(DayPartTitles[it])) }
    }
}

/** The match at the top of a shared taste playlist; opens the story. */
@Composable
fun BlendPlaylistCard(
    blend: TasteBlend,
    onOpen: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(92.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onOpen),
        ) {
            WrapBubbles(colors = BlendColors, seed = 3, blobScale = 0.6f, animated = false, blurred = false)
            Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(percentText(blend.percent), color = Color.White, fontFamily = WrapDisplayFont, fontSize = 32.sp, maxLines = 1)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(stringResource(R.string.blend_match_label), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        blend.unitingSong?.let { stringResource(R.string.blend_card_song, it.title) }
                            ?: blend.artists.firstOrNull()?.let { stringResource(R.string.blend_card_song, it.name) }
                            ?: stringResource(matchTitle(blend.percent)),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                (blend.unitingSong?.thumbnailUrl ?: blend.artists.firstOrNull()?.thumbnailUrl)?.let {
                    AsyncImage(
                        model = it.resize(180, 180),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)),
                    )
                }
                Icon(painterResource(R.drawable.navigate_next), contentDescription = null, tint = Color.White)
            }
        }
        TextButton(onClick = onRefresh) {
            Text(stringResource(R.string.blend_refresh), color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f))
        }
    }
}

/** Whose song it is, at the end of a row of a shared taste playlist. */
@Composable
fun BlendSourceTag(
    blend: TasteBlend,
    source: BlendSource,
) {
    val both = source == BlendSource.BOTH
    Text(
        text =
            when (source) {
                BlendSource.BOTH -> stringResource(R.string.blend_source_both)
                BlendSource.ME -> blend.myName
                BlendSource.FRIEND -> blend.friendName
                BlendSource.SUGGESTED -> stringResource(R.string.blend_source_new)
            },
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        color = if (both) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .widthIn(max = 84.dp)
                .clip(CircleShape)
                .background(if (both) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                .padding(horizontal = 9.dp, vertical = 4.dp),
    )
}
