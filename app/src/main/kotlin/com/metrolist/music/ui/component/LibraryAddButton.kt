/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.metrolist.music.R

/** The Library's + button: asks whether to make a playlist or a shared taste list with a friend. */
@Composable
fun LibraryAddButton(
    onPlaylist: () -> Unit,
    onSharedTaste: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FloatingActionButtonDefaults.shape,
    containerColor: Color = FloatingActionButtonDefaults.containerColor,
    contentColor: Color = contentColorFor(containerColor),
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        FloatingActionButton(
            onClick = { expanded = true },
            shape = shape,
            containerColor = containerColor,
            contentColor = contentColor,
        ) {
            Icon(painterResource(R.drawable.add), contentDescription = stringResource(R.string.library_add))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.library_add_playlist)) },
                leadingIcon = { Icon(painterResource(R.drawable.queue_music), contentDescription = null) },
                onClick = {
                    expanded = false
                    onPlaylist()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.blend_title)) },
                leadingIcon = { Icon(painterResource(R.drawable.group_outlined), contentDescription = null) },
                onClick = {
                    expanded = false
                    onSharedTaste()
                },
            )
        }
    }
}
