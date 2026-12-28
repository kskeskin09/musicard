/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.metrolist.music.R
import com.metrolist.music.ui.utils.resize

private val HomeCardColors = listOf(Color(0xFFFF5F6D), Color(0xFF7B2FF7), Color(0xFF11998E))

private val FullCardHeight = 196.dp

/**
 * The Home card that opens Wrap, about as tall as three Quick picks rows. Shown from December 1
 * to December 31. Once Wrap is ready it shows the year's top covers. After Wrap was opened it
 * shrinks to a third of its height until the next December. People who played nothing from January 1
 * to November 30 don't get the card at all.
 */
@Composable
fun WrapHomeCard(
    onClick: () -> Unit,
    viewModel: WrapViewModel = hiltViewModel(),
) {
    val year = WrapAvailability.year()
    // Nothing to look back at: no card without a play in the months Wrap covers.
    if (viewModel.hasPlays.collectAsState().value != true) return
    // Known a moment after the app starts; drawing nothing until then keeps the size from jumping.
    val openedYear = viewModel.openedYear.collectAsState().value ?: return
    if (WrapAvailability.isCardSlim(openedYear)) {
        SlimWrapCard(year, onClick)
    } else {
        val state by viewModel.state.collectAsState()
        FullWrapCard(year, state, onClick)
    }
}

@Composable
internal fun FullWrapCard(
    year: Int,
    state: WrapUiState,
    onClick: () -> Unit,
) {
    // Front to back: top song, top album, top artist (Kerem's order).
    val covers =
        (state as? WrapUiState.Ready)?.stats?.let { stats ->
            val topArtist = stats.topArtists.firstOrNull()
            listOfNotNull(
                stats.topSongs.firstOrNull()?.song?.thumbnailUrl,
                stats.topAlbums.firstOrNull()?.thumbnailUrl,
                topArtist?.let { it.artist.thumbnailUrl ?: it.songs.firstOrNull()?.song?.thumbnailUrl },
            )
        }.orEmpty()

    Box(
        modifier =
            Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(FullCardHeight)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick),
    ) {
        // No live blur here: re-blurring the moving field every frame made Home stutter. The soft
        // gradients look nearly the same at this size.
        WrapBubbles(colors = HomeCardColors, seed = 3, blobScale = 0.6f, blurred = false)
        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(20.dp)) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Text(
                    text = year.toString(),
                    color = Color.White,
                    fontFamily = WrapDisplayFont,
                    fontSize = 50.sp,
                    lineHeight = 56.sp,
                )
                Text(
                    text = stringResource(R.string.wrap_home_title, year),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 19.sp,
                )
                Text(
                    text = stringResource(R.string.wrap_home_subtitle),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                )
                Spacer(Modifier.weight(1f))
                StartPill()
            }
            if (covers.isNotEmpty()) {
                Box(modifier = Modifier.width(118.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    covers.reversed().forEachIndexed { reverseIndex, url ->
                        val index = covers.lastIndex - reverseIndex
                        AsyncImage(
                            model = url?.resize(300, 300),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier =
                                Modifier
                                    .offset(x = (index * 14 - 14).dp, y = (index * 16 - 16).dp)
                                    .rotate(listOf(-8f, 4f, 12f)[index])
                                    .size(92.dp - (index * 8).dp)
                                    .shadow(10.dp, RoundedCornerShape(14.dp))
                                    .clip(RoundedCornerShape(14.dp))
                                    .blur(7.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.2f)),
                        )
                    }
                }
            }
        }
    }
}

/** Only the colours, the bubbles, the title and the Start button. */
@Composable
internal fun SlimWrapCard(
    year: Int,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .height(FullCardHeight / 3)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick),
    ) {
        WrapBubbles(colors = HomeCardColors, seed = 3, blobScale = 0.6f, blurred = false)
        Row(
            modifier = Modifier.fillMaxSize().padding(start = 20.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.wrap_home_slim_title, year),
                color = Color.White,
                fontFamily = WrapDisplayFont,
                fontSize = 21.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 12.dp),
            )
            StartPill()
        }
    }
}

@Composable
private fun StartPill() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White)
                .padding(start = 16.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
    ) {
        Text(
            text = stringResource(R.string.wrap_start),
            color = Color(0xFF3A1C71),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
        Icon(
            painterResource(R.drawable.navigate_next),
            contentDescription = null,
            tint = Color(0xFF3A1C71),
            modifier = Modifier.size(20.dp),
        )
    }
}
