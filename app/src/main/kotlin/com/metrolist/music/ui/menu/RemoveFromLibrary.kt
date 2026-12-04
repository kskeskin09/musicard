/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.menu

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.exoplayer.offline.Download
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalDownloadUtil
import com.metrolist.music.LocalSyncUtils
import com.metrolist.music.R
import com.metrolist.music.ui.component.DefaultDialog
import com.metrolist.music.ui.component.Material3MenuItemData
import com.metrolist.music.utils.LibraryRemoval

/**
 * "Remove from library" entry shown under the download entry of the song menus, with its
 * confirmation dialog. Returns null when the song is not in the library in any way.
 */
@Composable
fun removeFromLibraryMenuItem(
    songId: String,
    onRemoved: () -> Unit,
): Material3MenuItemData? {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val syncUtils = LocalSyncUtils.current
    val song by database.song(songId).collectAsStateWithLifecycle(initialValue = null)
    val download by LocalDownloadUtil.current
        .getDownload(songId)
        .collectAsStateWithLifecycle(initialValue = null)
    var showDialog by rememberSaveable(songId) { mutableStateOf(false) }

    val entity = song?.song
    if (showDialog && entity != null) {
        DefaultDialog(
            onDismiss = { showDialog = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(stringResource(R.string.remove_from_library_confirm_title)) },
            buttons = {
                TextButton(onClick = { showDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showDialog = false
                        LibraryRemoval.remove(context, database, syncUtils, songId)
                        onRemoved()
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        ) {
            Text(
                text = stringResource(R.string.remove_from_library_confirm, entity.title),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    if (entity == null || entity.isEpisode || entity.isUploaded || entity.isLocal) return null
    val inLibrary = entity.inLibrary != null || entity.liked || download?.state == Download.STATE_COMPLETED
    if (!inLibrary) return null

    return Material3MenuItemData(
        title = { Text(text = stringResource(R.string.remove_from_library)) },
        icon = {
            Icon(
                painter = painterResource(R.drawable.delete),
                contentDescription = null,
            )
        },
        onClick = { showDialog = true },
    )
}
