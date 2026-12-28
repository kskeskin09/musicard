/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.settings

import com.metrolist.music.playback.karaoke.KaraokeModel
import com.metrolist.music.constants.DEFAULT_KARAOKE_AHEAD_COUNT
import com.metrolist.music.constants.KaraokeAheadCountKey
import com.metrolist.music.constants.KaraokeAheadKey
import com.metrolist.music.constants.KaraokeMethodKey
import com.metrolist.music.constants.MAX_KARAOKE_AHEAD_COUNT
import com.metrolist.music.constants.KaraokeMethod
import com.metrolist.music.ui.component.StyledSlider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import com.metrolist.music.ui.component.ThemedSwitch as Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation.NavController
import com.metrolist.music.LocalDatabase
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.R
import com.metrolist.music.constants.AddToPlaylistPosition
import com.metrolist.music.constants.AddToPlaylistPositionKey
import com.metrolist.music.constants.AppLanguageKey
import com.metrolist.music.constants.ContentCountryKey
import com.metrolist.music.constants.ContentLanguageKey
import com.metrolist.music.constants.CountryCodeToName
import com.metrolist.music.constants.EnableBetterLyricsKey
import com.metrolist.music.constants.EnableKugouKey
import com.metrolist.music.constants.EnableLrcLibKey
import com.metrolist.music.constants.EnablePaxsenixKey
import com.metrolist.music.constants.EnableLyricsPlus
import com.metrolist.music.constants.EnableZemerKey
import com.metrolist.music.constants.HideExplicitKey
import com.metrolist.music.constants.HideVideoSongsKey
import com.metrolist.music.constants.PreferOfficialSongsKey
import com.metrolist.music.constants.HideYoutubeShortsKey
import com.metrolist.music.constants.LanguageCodeToName
import com.metrolist.music.constants.LyricsProviderOrderKey
import com.metrolist.music.constants.ProxyEnabledKey
import com.metrolist.music.constants.ProxyPasswordKey
import com.metrolist.music.constants.ProxyTypeKey
import com.metrolist.music.constants.ProxyUrlKey
import com.metrolist.music.constants.ProxyUsernameKey
import com.metrolist.music.constants.SYSTEM_DEFAULT
import com.metrolist.music.constants.ShowArtistDescriptionKey
import com.metrolist.music.constants.ShowMostStatsPlaylistsKey
import com.metrolist.music.constants.ShowArtistSubscriberCountKey
import com.metrolist.music.constants.ShowMonthlyListenersKey
import com.metrolist.music.constants.TopSize
import com.metrolist.music.ui.component.EnumDialog
import com.metrolist.music.ui.component.IconButton
import com.metrolist.music.ui.component.Material3SettingsGroup
import com.metrolist.music.ui.component.Material3SettingsItem
import com.metrolist.music.ui.component.ReorderableToggleItem
import com.metrolist.music.ui.component.ReorderableToggleList
import com.metrolist.music.lyrics.LyricsProviderRegistry
import com.metrolist.music.ui.utils.backToMain
import com.metrolist.music.utils.rememberEnumPreference
import com.metrolist.music.utils.rememberPreference
import kotlin.math.roundToInt
import java.net.Proxy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentSettings(
    navController: NavController
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    // Used only before Android 13
    val (appLanguage, onAppLanguageChange) = rememberPreference(key = AppLanguageKey, defaultValue = SYSTEM_DEFAULT)
    // "System default (Türkçe)": what "System default" currently means for content language/country.
    val effectiveLocale = remember(appLanguage) {
        appLanguage.takeUnless { it == SYSTEM_DEFAULT }?.let { java.util.Locale.forLanguageTag(it) }
            ?: com.metrolist.music.utils.SystemLanguage.locale()
    }
    val systemDefaultText = stringResource(R.string.system_default)
    val systemLanguageText = "$systemDefaultText (${com.metrolist.music.utils.SystemLanguage.languageName(effectiveLocale)})"
    val systemCountryText = "$systemDefaultText (${com.metrolist.music.utils.SystemLanguage.countryName(effectiveLocale)})"

    val (contentLanguage, onContentLanguageChange) = rememberPreference(key = ContentLanguageKey, defaultValue = "system")
    val (contentCountry, onContentCountryChange) = rememberPreference(key = ContentCountryKey, defaultValue = "system")
    val (hideExplicit, onHideExplicitChange) = rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (prefetchNextLyrics, onPrefetchNextLyricsChange) =
        rememberPreference(key = com.metrolist.music.constants.PrefetchNextLyricsKey, defaultValue = true)
    val (prefetchNextLyricsCount, onPrefetchNextLyricsCountChange) =
        rememberPreference(
            key = com.metrolist.music.constants.PrefetchNextLyricsCountKey,
            defaultValue = com.metrolist.music.constants.DEFAULT_PREFETCH_NEXT_LYRICS_COUNT,
        )
    var prefetchSliderValue by remember(prefetchNextLyricsCount) {
        mutableFloatStateOf(prefetchNextLyricsCount.toFloat())
    }
    val (reLikeProtection, onReLikeProtectionChange) =
        rememberPreference(key = com.metrolist.music.constants.ReLikeProtectionKey, defaultValue = true)
    val (hideVideoSongs, onHideVideoSongsChange) = rememberPreference(key = HideVideoSongsKey, defaultValue = false)
    val (preferOfficialSongs, onPreferOfficialSongsChange) = rememberPreference(key = PreferOfficialSongsKey, defaultValue = true)
    val (hideNonMusicalVideos, onHideNonMusicalVideosChange) =
        rememberPreference(key = com.metrolist.music.constants.HideNonMusicalVideosKey, defaultValue = false)
    val (hideYoutubeShorts, onHideYoutubeShortsChange) = rememberPreference(key = HideYoutubeShortsKey, defaultValue = false)
    val (showArtistDescription, onShowArtistDescriptionChange) = rememberPreference(key = ShowArtistDescriptionKey, defaultValue = true)
    val (showArtistSubscriberCount, onShowArtistSubscriberCountChange) = rememberPreference(key = ShowArtistSubscriberCountKey, defaultValue = true)
    val (showMonthlyListeners, onShowMonthlyListenersChange) = rememberPreference(key = ShowMonthlyListenersKey, defaultValue = true)
    val (proxyEnabled, onProxyEnabledChange) = rememberPreference(key = ProxyEnabledKey, defaultValue = false)
    val (proxyType, onProxyTypeChange) = rememberEnumPreference(key = ProxyTypeKey, defaultValue = Proxy.Type.HTTP)
    val (proxyUrl, onProxyUrlChange) = rememberPreference(key = ProxyUrlKey, defaultValue = "host:port")
    val (proxyUsername, onProxyUsernameChange) = rememberPreference(key = ProxyUsernameKey, defaultValue = "username")
    val (proxyPassword, onProxyPasswordChange) = rememberPreference(key = ProxyPasswordKey, defaultValue = "password")
    val (enableZemer, onEnableZemerChange) = rememberPreference(key = EnableZemerKey, defaultValue = com.metrolist.music.constants.lyricsProviderOnByDefault(EnableZemerKey))
    val (enableKugou, onEnableKugouChange) = rememberPreference(key = EnableKugouKey, defaultValue = com.metrolist.music.constants.lyricsProviderOnByDefault(EnableKugouKey))
    val (enableLrclib, onEnableLrclibChange) = rememberPreference(key = EnableLrcLibKey, defaultValue = com.metrolist.music.constants.lyricsProviderOnByDefault(EnableLrcLibKey))
    val (enableBetterLyrics, onEnableBetterLyricsChange) = rememberPreference(key = EnableBetterLyricsKey, defaultValue = com.metrolist.music.constants.lyricsProviderOnByDefault(EnableBetterLyricsKey))
    val (enablePaxsenix, onEnablePaxsenixChange) = rememberPreference(key = EnablePaxsenixKey, defaultValue = com.metrolist.music.constants.lyricsProviderOnByDefault(EnablePaxsenixKey))
    val (enableLyricsPlus, onEnableLyricsPlusChange) = rememberPreference(key = EnableLyricsPlus, defaultValue = com.metrolist.music.constants.lyricsProviderOnByDefault(EnableLyricsPlus))
    val (lyricsProviderOrder, onLyricsProviderOrderChange) = rememberPreference(
        key = LyricsProviderOrderKey,
        defaultValue = LyricsProviderRegistry.serializeProviderOrder(LyricsProviderRegistry.getDefaultProviderOrder())
    )
    val (lengthTop, onLengthTopChange) = rememberPreference(key = TopSize, defaultValue = "50")
    val (showMostStatsPlaylists, onShowMostStatsPlaylistsChange) =
        rememberPreference(key = ShowMostStatsPlaylistsKey, defaultValue = true)
    val (addToPlaylistPosition, onAddToPlaylistPositionChange) = rememberEnumPreference(
        AddToPlaylistPositionKey,
        AddToPlaylistPosition.BEGINNING,
    )

    LaunchedEffect(showMostStatsPlaylists) {
        if (!showMostStatsPlaylists) {
            database.withTransaction {
                clearPlaylist(com.metrolist.music.db.entities.PlaylistEntity.WEEKLY_MOST_PLAYLIST_ID)
                clearPlaylist(com.metrolist.music.db.entities.PlaylistEntity.MONTHLY_MOST_PLAYLIST_ID)
                delete(
                    com.metrolist.music.db.entities.PlaylistEntity(
                        id = com.metrolist.music.db.entities.PlaylistEntity.WEEKLY_MOST_PLAYLIST_ID,
                        name = "",
                    ),
                )
                delete(
                    com.metrolist.music.db.entities.PlaylistEntity(
                        id = com.metrolist.music.db.entities.PlaylistEntity.MONTHLY_MOST_PLAYLIST_ID,
                        name = "",
                    ),
                )
            }
        }
    }

    val providerDisplayNames =
        mapOf(
            "BetterLyrics" to "Better Lyrics",
            "Paxsenix" to "Paxsenix",
            "LrcLib" to "LrcLib",
            "KuGou" to "KuGou",
            "LyricsPlus" to "LyricsPlus",
            "Zemer" to "Zemer",
            "YouTubeSubtitle" to "YouTube Subtitles",
            "YouTube" to "YouTube",
        )

    var showProxyConfigurationDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showProxyConfigurationDialog) {
        var expandedDropdown by remember { mutableStateOf(false) }

        var tempProxyUrl by rememberSaveable { mutableStateOf(proxyUrl) }
        var tempProxyUsername by rememberSaveable { mutableStateOf(proxyUsername) }
        var tempProxyPassword by rememberSaveable { mutableStateOf(proxyPassword) }
        var authEnabled by rememberSaveable { mutableStateOf(proxyUsername.isNotBlank() || proxyPassword.isNotBlank()) }

        AlertDialog(
            onDismissRequest = { showProxyConfigurationDialog = false },
            title = {
                Text(stringResource(R.string.config_proxy))
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = expandedDropdown,
                        onExpandedChange = { expandedDropdown = !expandedDropdown },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = proxyType.name,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.proxy_type)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedDropdown)
                            },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedDropdown,
                            onDismissRequest = { expandedDropdown = false }
                        ) {
                            listOf(Proxy.Type.HTTP, Proxy.Type.SOCKS).forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(type.name) },
                                    onClick = {
                                        onProxyTypeChange(type)
                                        expandedDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = tempProxyUrl,
                        onValueChange = { tempProxyUrl = it },
                        label = { Text(stringResource(R.string.proxy_url)) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.enable_authentication))
                        Switch(
                            checked = authEnabled,
                            onCheckedChange = {
                                authEnabled = it
                                if (!it) {
                                    tempProxyUsername = ""
                                    tempProxyPassword = ""
                                }
                            }
                        )
                    }

                    AnimatedVisibility(visible = authEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = tempProxyUsername,
                                onValueChange = { tempProxyUsername = it },
                                label = { Text(stringResource(R.string.proxy_username)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = tempProxyPassword,
                                onValueChange = { tempProxyPassword = it },
                                label = { Text(stringResource(R.string.proxy_password)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onProxyUrlChange(tempProxyUrl)
                        onProxyUsernameChange(if (authEnabled) tempProxyUsername else "")
                        onProxyPasswordChange(if (authEnabled) tempProxyPassword else "")
                        showProxyConfigurationDialog = false
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showProxyConfigurationDialog = false
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    var showContentLanguageDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showContentLanguageDialog) {
        EnumDialog(
            onDismiss = { showContentLanguageDialog = false },
            onSelect = {
                onContentLanguageChange(it)
                showContentLanguageDialog = false
            },
            title = stringResource(R.string.content_language),
            current = contentLanguage,
            values = (listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList()),
            valueText = {
                LanguageCodeToName.getOrElse(it) { systemLanguageText }
            }
        )
    }

    var showKaraokeMethodDialog by rememberSaveable {
        mutableStateOf(false)
    }
    val (karaokeMethod, onKaraokeMethodChange) = rememberEnumPreference(KaraokeMethodKey, KaraokeMethod.SIMPLE)
    val (karaokeAhead, onKaraokeAheadChange) = rememberPreference(KaraokeAheadKey, defaultValue = false)
    val (karaokeAheadCount, onKaraokeAheadCountChange) =
        rememberPreference(KaraokeAheadCountKey, defaultValue = DEFAULT_KARAOKE_AHEAD_COUNT)
    var karaokeAheadSliderValue by remember(karaokeAheadCount) { mutableFloatStateOf(karaokeAheadCount.toFloat()) }
    // Without AI the voice is taken out while the song plays, so there is nothing to prepare.
    val karaokeAheadPossible = karaokeMethod.model != null
    LaunchedEffect(Unit) { KaraokeModel.entries.forEach { it.check(context) } }
    val unusedKaraokeModels =
        KaraokeModel.entries.filter {
            it.state.collectAsStateWithLifecycle().value == KaraokeModel.State.Ready && it != karaokeMethod.model
        }

    var showDeleteKaraokeModelsDialog by rememberSaveable { mutableStateOf(false) }
    if (showDeleteKaraokeModelsDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteKaraokeModelsDialog = false },
            title = { Text(stringResource(R.string.karaoke_delete_models_confirm)) },
            text = {
                Text(stringResource(R.string.karaoke_delete_models_confirm_desc, unusedKaraokeModels.sumOf { it.sizeMb }))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        unusedKaraokeModels.forEach { it.delete(context) }
                        showDeleteKaraokeModelsDialog = false
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteKaraokeModelsDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (showKaraokeMethodDialog) {
        EnumDialog(
            onDismiss = { showKaraokeMethodDialog = false },
            onSelect = { method ->
                val model = method.model
                if (model == null || model.isSupported(context)) {
                    // A download for a model that is no longer wanted stops.
                    KaraokeModel.entries
                        .filter { it != model && it.state.value is KaraokeModel.State.Downloading }
                        .forEach { it.delete(context) }
                    onKaraokeMethodChange(method)
                    model?.download(context)
                    showKaraokeMethodDialog = false
                }
            },
            title = stringResource(R.string.karaoke_method),
            current = karaokeMethod,
            values = KaraokeMethod.entries,
            valueText = { karaokeMethodName(it) },
            valueDescription = { method ->
                val model = method.model
                when {
                    model == null -> stringResource(R.string.karaoke_method_simple_desc)
                    !model.isSupported(context) -> stringResource(R.string.karaoke_method_unsupported)
                    method == KaraokeMethod.SMALL_AI -> stringResource(R.string.karaoke_method_small_desc, model.sizeMb)
                    else -> stringResource(R.string.karaoke_method_large_desc, model.sizeMb)
                }
            }
        )
    }

    var showContentCountryDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showContentCountryDialog) {
        EnumDialog(
            onDismiss = { showContentCountryDialog = false },
            onSelect = {
                onContentCountryChange(it)
                showContentCountryDialog = false
            },
            title = stringResource(R.string.content_country),
            current = contentCountry,
            values = (listOf(SYSTEM_DEFAULT) + CountryCodeToName.keys.toList()),
            valueText = {
                CountryCodeToName.getOrElse(it) { systemCountryText }
            }
        )
    }

    var showAppLanguageDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showAppLanguageDialog) {
        EnumDialog(
            onDismiss = { showAppLanguageDialog = false },
            onSelect = {
                onAppLanguageChange(it)
                showAppLanguageDialog = false
            },
            title = stringResource(R.string.app_language),
            current = appLanguage,
            values = (listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList()),
            valueText = {
                LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
            }
        )
    }

    var showAddToPlaylistPositionDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showAddToPlaylistPositionDialog) {
        EnumDialog(
            onDismiss = { showAddToPlaylistPositionDialog = false },
            onSelect = {
                onAddToPlaylistPositionChange(it)
                showAddToPlaylistPositionDialog = false
            },
            title = stringResource(R.string.add_to_playlist_position),
            current = addToPlaylistPosition,
            values = AddToPlaylistPosition.entries,
            valueText = {
                when (it) {
                    AddToPlaylistPosition.BEGINNING -> stringResource(R.string.playlist_position_beginning)
                    AddToPlaylistPosition.END -> stringResource(R.string.playlist_position_end)
                }
            },
            valueDescription = {
                when (it) {
                    AddToPlaylistPosition.BEGINNING -> stringResource(R.string.playlist_position_beginning_desc)
                    AddToPlaylistPosition.END -> stringResource(R.string.playlist_position_end_desc)
                }
            },
        )
    }

    var showTopLengthDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showTopLengthDialog) {
        var tempLength by rememberSaveable { mutableFloatStateOf(lengthTop.toFloat()) }

        AlertDialog(
            onDismissRequest = { showTopLengthDialog = false },
            title = { Text(stringResource(R.string.top_length)) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(tempLength.toInt().toString())
                    StyledSlider(
                        value = tempLength,
                        onValueChange = { tempLength = it },
                        valueRange = 1f..100f,
                        steps = 98
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onLengthTopChange(tempLength.toInt().toString())
                        showTopLengthDialog = false
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            }
        )
    }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .verticalScroll(rememberScrollState())
            // Inside the scroll, so the page runs on under the mini player.
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom))
            .padding(horizontal = 16.dp),
    ) {
        Material3SettingsGroup(
            title = stringResource(R.string.songs_and_videos),
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.music_note),
                    title = { Text(stringResource(R.string.prefer_official_songs)) },
                    description = { Text(stringResource(R.string.prefer_official_songs_playback_desc)) },
                    trailingContent = {
                        Switch(
                            checked = preferOfficialSongs,
                            onCheckedChange = onPreferOfficialSongsChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (preferOfficialSongs) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onPreferOfficialSongsChange(!preferOfficialSongs) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.videocam_off),
                    title = { Text(stringResource(R.string.hide_non_musical_videos)) },
                    description = { Text(stringResource(R.string.hide_non_musical_videos_desc)) },
                    trailingContent = {
                        Switch(
                            checked = hideNonMusicalVideos,
                            onCheckedChange = onHideNonMusicalVideosChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (hideNonMusicalVideos) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onHideNonMusicalVideosChange(!hideNonMusicalVideos) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.slow_motion_video),
                    title = { Text(stringResource(R.string.hide_video_songs)) },
                    description = { Text(stringResource(R.string.hide_video_songs_all_desc)) },
                    trailingContent = {
                        Switch(
                            checked = hideVideoSongs,
                            onCheckedChange = onHideVideoSongsChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (hideVideoSongs) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onHideVideoSongsChange(!hideVideoSongs) }
                )
            )
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.general),
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.language),
                    title = { Text(stringResource(R.string.content_language)) },
                    description = {
                        Text(
                            LanguageCodeToName.getOrElse(contentLanguage) { systemLanguageText }
                        )
                    },
                    onClick = { showContentLanguageDialog = true }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.location_on),
                    title = { Text(stringResource(R.string.content_country)) },
                    description = {
                        Text(
                            CountryCodeToName.getOrElse(contentCountry) { systemCountryText }
                        )
                    },
                    onClick = { showContentCountryDialog = true }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.heart_broken),
                    title = { Text(stringResource(R.string.relike_protection)) },
                    description = { Text(stringResource(R.string.relike_protection_desc)) },
                    trailingContent = {
                        Switch(
                            checked = reLikeProtection,
                            onCheckedChange = onReLikeProtectionChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (reLikeProtection) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onReLikeProtectionChange(!reLikeProtection) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.explicit),
                    title = { Text(stringResource(R.string.hide_explicit)) },
                    trailingContent = {
                        Switch(
                            checked = hideExplicit,
                            onCheckedChange = onHideExplicitChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (hideExplicit) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onHideExplicitChange(!hideExplicit) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.hide_image),
                    title = { Text(stringResource(R.string.hide_youtube_shorts)) },
                    trailingContent = {
                        Switch(
                            checked = hideYoutubeShorts,
                            onCheckedChange = onHideYoutubeShortsChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (hideYoutubeShorts) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onHideYoutubeShortsChange(!hideYoutubeShorts) }
                ),
                aiArtistBlockSettingsItem(),
            )
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.playlists),
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.playlist_add),
                    title = { Text(stringResource(R.string.add_to_playlist_position)) },
                    description = {
                        Text(
                            when (addToPlaylistPosition) {
                                AddToPlaylistPosition.BEGINNING -> stringResource(R.string.playlist_position_beginning)
                                AddToPlaylistPosition.END -> stringResource(R.string.playlist_position_end)
                            } + "\n" + stringResource(R.string.playlist_position_custom_only)
                        )
                    },
                    onClick = { showAddToPlaylistPositionDialog = true },
                )
            ),
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.artist_page_settings),
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.info),
                    title = { Text(stringResource(R.string.show_artist_description)) },
                    trailingContent = {
                        Switch(
                            checked = showArtistDescription,
                            onCheckedChange = onShowArtistDescriptionChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showArtistDescription) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowArtistDescriptionChange(!showArtistDescription) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.person),
                    title = { Text(stringResource(R.string.show_artist_subscriber_count)) },
                    trailingContent = {
                        Switch(
                            checked = showArtistSubscriberCount,
                            onCheckedChange = onShowArtistSubscriberCountChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showArtistSubscriberCount) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowArtistSubscriberCountChange(!showArtistSubscriberCount) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.person),
                    title = { Text(stringResource(R.string.show_artist_monthly_listeners)) },
                    trailingContent = {
                        Switch(
                            checked = showMonthlyListeners,
                            onCheckedChange = onShowMonthlyListenersChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showMonthlyListeners) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowMonthlyListenersChange(!showMonthlyListeners) }
                )
            )
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.app_language),
            items = listOf(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.language),
                        title = { Text(stringResource(R.string.app_language)) },
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APP_LOCALE_SETTINGS,
                                    "package:${context.packageName}".toUri()
                                )
                            )
                        }
                    )
                } else {
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.language),
                        title = { Text(stringResource(R.string.app_language)) },
                        description = {
                            Text(
                                LanguageCodeToName.getOrElse(appLanguage) { stringResource(R.string.system_default) }
                            )
                        },
                        onClick = { showAppLanguageDialog = true }
                    )
                }
            )
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.proxy),
            items = buildList {
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.wifi_proxy),
                        title = { Text(stringResource(R.string.enable_proxy)) },
                        trailingContent = {
                            Switch(
                                checked = proxyEnabled,
                                onCheckedChange = onProxyEnabledChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (proxyEnabled) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize)
                                    )
                                }
                            )
                        },
                        onClick = { onProxyEnabledChange(!proxyEnabled) }
                    )
                )
                if (proxyEnabled) {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.settings),
                            title = { Text(stringResource(R.string.config_proxy)) },
                            onClick = { showProxyConfigurationDialog = true }
                        )
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.lyrics),
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.lyrics),
                    title = { Text(stringResource(R.string.lyrics_provider)) },
                    description = { Text(stringResource(R.string.lyrics_provider_desc)) },
                    onClick = { navController.navigate("settings/content/lyrics_providers") }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.language_korean_latin),
                    title = { Text(stringResource(R.string.lyrics_romanization)) },
                    onClick = { navController.navigate("settings/content/romanization") }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.translate),
                    title = { Text(stringResource(R.string.ai_lyrics_translation)) },
                    onClick = { navController.navigate("settings/ai") }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.queue_music),
                    title = { Text(stringResource(R.string.prefetch_next_lyrics)) },
                    description = { Text(stringResource(R.string.prefetch_next_lyrics_desc)) },
                    trailingContent = {
                        Switch(
                            checked = prefetchNextLyrics,
                            onCheckedChange = onPrefetchNextLyricsChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (prefetchNextLyrics) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onPrefetchNextLyricsChange(!prefetchNextLyrics) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.skip_next),
                    title = {
                        Text(stringResource(R.string.prefetch_next_lyrics_count, prefetchSliderValue.roundToInt()))
                    },
                    description = {
                        Column {
                            Text(stringResource(R.string.prefetch_next_lyrics_count_desc))
                            StyledSlider(
                                value = prefetchSliderValue,
                                onValueChange = { prefetchSliderValue = it },
                                onValueChangeFinished = {
                                    onPrefetchNextLyricsCountChange(prefetchSliderValue.roundToInt())
                                },
                                valueRange = 1f..com.metrolist.music.constants.MAX_PREFETCH_NEXT_LYRICS_COUNT.toFloat(),
                                steps = com.metrolist.music.constants.MAX_PREFETCH_NEXT_LYRICS_COUNT - 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    visible = prefetchNextLyrics,
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.player_vocal),
                    title = { Text(stringResource(R.string.karaoke_method)) },
                    description = { Text(karaokeMethodStatus(karaokeMethod)) },
                    onClick = { showKaraokeMethodDialog = true }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.fast_forward),
                    title = { Text(stringResource(R.string.karaoke_ahead)) },
                    description = {
                        Text(stringResource(if (karaokeAheadPossible) R.string.karaoke_ahead_desc else R.string.karaoke_ahead_needs_ai))
                    },
                    trailingContent = {
                        Switch(
                            checked = karaokeAhead && karaokeAheadPossible,
                            onCheckedChange = onKaraokeAheadChange,
                            enabled = karaokeAheadPossible,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (karaokeAhead && karaokeAheadPossible) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    enabled = karaokeAheadPossible,
                    onClick = { onKaraokeAheadChange(!karaokeAhead) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.skip_next),
                    title = { Text(stringResource(R.string.karaoke_ahead_count, karaokeAheadSliderValue.roundToInt())) },
                    description = {
                        Column {
                            Text(stringResource(R.string.karaoke_ahead_count_desc))
                            StyledSlider(
                                value = karaokeAheadSliderValue,
                                onValueChange = { karaokeAheadSliderValue = it },
                                onValueChangeFinished = {
                                    onKaraokeAheadCountChange(karaokeAheadSliderValue.roundToInt())
                                },
                                valueRange = 1f..MAX_KARAOKE_AHEAD_COUNT.toFloat(),
                                steps = MAX_KARAOKE_AHEAD_COUNT - 2,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    },
                    visible = karaokeAhead && karaokeAheadPossible,
                ),
            ) + if (unusedKaraokeModels.isNotEmpty()) {
                listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.delete),
                        title = { Text(stringResource(R.string.karaoke_delete_models)) },
                        description = {
                            Text(stringResource(R.string.karaoke_delete_models_desc, unusedKaraokeModels.sumOf { it.sizeMb }))
                        },
                        onClick = { showDeleteKaraokeModelsDialog = true }
                    )
                )
            } else {
                emptyList()
            }
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            title = stringResource(R.string.misc),
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.trending_up),
                    title = { Text(stringResource(R.string.top_length)) },
                    description = { Text(lengthTop) },
                    onClick = { showTopLengthDialog = true }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.home_outlined),
                    title = { Text(stringResource(R.string.edit_home_screen)) },
                    description = { Text(stringResource(R.string.edit_home_screen_desc)) },
                    onClick = { navController.navigate("settings/content/home_layout") }
                )
            )
        )
        Spacer(modifier = Modifier.height(16.dp))
    }

    TopAppBar(
        title = { Text(stringResource(R.string.content)) },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        }
    )
}

@Composable
private fun karaokeMethodName(method: KaraokeMethod): String =
    stringResource(
        when (method) {
            KaraokeMethod.SIMPLE -> R.string.karaoke_method_simple
            KaraokeMethod.SMALL_AI -> R.string.karaoke_method_small
            KaraokeMethod.LARGE_AI -> R.string.karaoke_method_large
        }
    )

/** The chosen method, and how its download is going if it needs one. */
@Composable
private fun karaokeMethodStatus(method: KaraokeMethod): String {
    val name = karaokeMethodName(method)
    val model = method.model ?: return name
    return when (val state = model.state.collectAsStateWithLifecycle().value) {
        is KaraokeModel.State.Downloading ->
            stringResource(R.string.karaoke_method_downloading, name, (state.progress * 100).toInt())
        KaraokeModel.State.Missing, KaraokeModel.State.Failed ->
            stringResource(R.string.karaoke_method_failed, name)
        else -> name
    }
}
