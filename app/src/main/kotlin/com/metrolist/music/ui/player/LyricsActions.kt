/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.player

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalPlayerConnection
import com.metrolist.music.R
import com.metrolist.music.constants.AiProviderKey
import com.metrolist.music.constants.DeeplApiKey
import com.metrolist.music.constants.KaraokeMethod
import com.metrolist.music.constants.KaraokeMethodKey
import com.metrolist.music.constants.KaraokeVocalLevelKey
import com.metrolist.music.constants.OpenRouterApiKey
import com.metrolist.music.lyrics.LyricsTranslationHelper
import com.metrolist.music.playback.karaoke.Karaoke
import com.metrolist.music.playback.karaoke.KaraokeModel
import com.metrolist.music.ui.component.StyledSlider
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import kotlin.math.roundToInt

/**
 * Buttons over the lyrics: voice, translation, romanization and the menu. There are as many as over
 * Up next, so each one takes the place of another when the page changes.
 */
@Composable
internal fun LyricsActions(
    contentColor: Color,
    onMoreClick: () -> Unit,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val context = LocalContext.current

    val isKaraokeOn by Karaoke.isOn.collectAsStateWithLifecycle()
    // A Cast device plays the song itself, so the voice can't be changed there.
    val isCasting =
        playerConnection.service.castConnectionHandler
            ?.isCasting
            ?.collectAsStateWithLifecycle()
            ?.value == true

    val aiProvider by rememberPreference(AiProviderKey, "OpenRouter")
    val deeplApiKey by rememberPreference(DeeplApiKey, "")
    val openRouterApiKey by rememberPreference(OpenRouterApiKey, "")
    val canTranslate = (if (aiProvider == "DeepL") deeplApiKey else openRouterApiKey).isNotBlank()
    val hasTranslations by LyricsTranslationHelper.hasActiveTranslations.collectAsStateWithLifecycle()
    val translationStatus by LyricsTranslationHelper.status.collectAsStateWithLifecycle()

    val song = playerConnection.currentSong.collectAsStateWithLifecycle(null).value?.song

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerPillButton(
            icon = R.drawable.player_vocal,
            contentDescription = stringResource(R.string.karaoke),
            active = isKaraokeOn,
            enabled = !isCasting,
            contentColor = contentColor,
            onClick = { Karaoke.setOn(!isKaraokeOn) },
        )
        PlayerPillButton(
            icon = R.drawable.translate,
            contentDescription = stringResource(R.string.ai_lyrics_translation),
            active = hasTranslations || translationStatus is LyricsTranslationHelper.TranslationStatus.Translating,
            enabled = true,
            contentColor = contentColor,
            onClick = {
                if (canTranslate) {
                    LyricsTranslationHelper.toggleTranslation(database, playerConnection.currentLyrics.value)
                } else {
                    Toast.makeText(context, R.string.lyrics_translation_needs_key, Toast.LENGTH_LONG).show()
                }
            },
        )
        PlayerPillButton(
            icon = R.drawable.language_korean_latin,
            contentDescription = stringResource(R.string.romanize_current_track),
            active = song?.romanizeLyrics == true,
            enabled = song != null,
            contentColor = contentColor,
            onClick = {
                song?.let { database.query { upsert(it.copy(romanizeLyrics = !it.romanizeLyrics)) } }
            },
        )
        PlayerPillButton(
            icon = R.drawable.player_more,
            contentDescription = stringResource(R.string.more_options),
            active = false,
            enabled = true,
            contentColor = contentColor,
            onClick = onMoreClick,
        )
    }
}

/**
 * Slider for how much of the voice stays, and what the AI model is doing. Grows and shrinks as it
 * comes and goes, and tells how much height it takes each time.
 */
@Composable
internal fun KaraokePanel(
    visible: Boolean,
    songId: String?,
    contentColor: Color,
    onHeightChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown by animateFloatAsState(if (visible) 1f else 0f, label = "karaokePanel")
    val isShown by remember { derivedStateOf { shown > 0f } }
    if (!isShown && !visible) {
        SideEffect { onHeightChange(0f) }
        return
    }
    // Only this slider changes the level, so a level stored a moment ago can't pull it back.
    var level by remember { mutableFloatStateOf(Karaoke.vocalLevel) }
    val (_, onSavedLevelChange) = rememberPreference(KaraokeVocalLevelKey, 0f)

    Column(
        modifier
            .clipToBounds()
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val height = (placeable.height * shown).roundToInt()
                onHeightChange(height.toFloat())
                layout(placeable.width, height) { placeable.place(0, 0) }
            }.graphicsLayer { alpha = shown }
            .padding(top = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.karaoke_vocals),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
            )
            StyledSlider(
                value = level,
                onValueChange = {
                    level = it
                    // Heard while dragging; stored once the finger is lifted.
                    Karaoke.vocalLevel = it
                },
                onValueChangeFinished = { onSavedLevelChange(level) },
                colors =
                    SliderDefaults.colors(
                        thumbColor = contentColor,
                        activeTrackColor = contentColor,
                        inactiveTrackColor = contentColor.copy(alpha = 0.25f),
                    ),
                modifier = Modifier.weight(1f).height(32.dp),
            )
            Text(
                text = stringResource(R.string.karaoke_percent, (level * 100).roundToInt()),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(min = 38.dp),
            )
        }
        karaokeStatus(songId)?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Why the AI model isn't used for the whole song yet, if one is chosen. */
@Composable
private fun karaokeStatus(songId: String?): String? {
    val method by rememberEnumPreference(KaraokeMethodKey, KaraokeMethod.SIMPLE)
    val preparation by Karaoke.preparation.collectAsStateWithLifecycle()
    val model = method.model ?: return null
    return when (val state = model.state.collectAsStateWithLifecycle().value) {
        is KaraokeModel.State.Downloading ->
            stringResource(R.string.karaoke_downloading, (state.progress * 100).toInt())
        KaraokeModel.State.Missing, KaraokeModel.State.Failed ->
            stringResource(R.string.karaoke_model_missing)
        else ->
            preparation
                ?.takeIf { it.songId == songId && it.progress < 1f }
                ?.let { stringResource(R.string.karaoke_preparing, (it.progress * 100).toInt()) }
    }
}
