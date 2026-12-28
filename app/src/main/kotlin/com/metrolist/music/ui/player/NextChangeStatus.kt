/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.playback.ShuffleMode
import com.metrolist.music.playback.dj.NextChange
import com.metrolist.music.utils.makeTimeString

/** While tempo shuffle is on: whether the next song will be blended in, or why it won't be. */
@Composable
fun NextChangeStatus(
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val shuffleMode by playerConnection.shuffleMode.collectAsStateWithLifecycle(ShuffleMode.OFF)
    val next by playerConnection.service.nextChange.collectAsStateWithLifecycle()
    val missed by playerConnection.service.missedBlend.collectAsStateWithLifecycle()
    if (shuffleMode != ShuffleMode.TEMPO) return

    val lines =
        listOfNotNull(
            next?.let { change ->
                when (change) {
                    is NextChange.Checking -> stringResource(R.string.next_change_checking)
                    is NextChange.Blend -> stringResource(R.string.next_change_blend, makeTimeString(change.atMs))
                    is NextChange.Normal -> stringResource(R.string.next_change_normal, change.reason.text())
                }
            },
            missed?.let { stringResource(R.string.last_change_normal, it.text()) },
        )
    if (lines.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        lines.forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NextChange.Reason.text(): String =
    when (this) {
        is NextChange.Reason.TemposApart -> stringResource(R.string.no_blend_tempos_apart, playingBpm, nextBpm)
        is NextChange.Reason.NoBeatAtEnd -> stringResource(R.string.no_blend_no_beat_at_end)
        is NextChange.Reason.NoBeatAtStart -> stringResource(R.string.no_blend_no_beat_at_start)
        is NextChange.Reason.NoRoom -> stringResource(R.string.no_blend_no_room)
        is NextChange.Reason.MomentOver -> stringResource(R.string.no_blend_moment_over)
        is NextChange.Reason.NotLoaded -> stringResource(R.string.no_blend_not_loaded)
        is NextChange.Reason.EndNotLoaded -> stringResource(R.string.no_blend_end_not_loaded)
        is NextChange.Reason.StartNotLoaded -> stringResource(R.string.no_blend_start_not_loaded)
        is NextChange.Reason.Unreadable -> stringResource(R.string.no_blend_unreadable, error)
        is NextChange.Reason.NotReady -> stringResource(R.string.no_blend_not_ready)
        is NextChange.Reason.Interrupted -> stringResource(R.string.no_blend_interrupted)
    }
