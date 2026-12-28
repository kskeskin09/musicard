/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.blend

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.metrolist.music.LocalPlayerAwareWindowInsets
import com.metrolist.music.R
import com.metrolist.music.blend.TasteBlendRepository
import com.metrolist.music.blend.TasteCode
import com.metrolist.music.ui.component.IconButton
import com.metrolist.music.ui.utils.backToMain

/**
 * "Shared taste": shows my code and reads a friend's (camera or link), which makes the shared
 * playlist. [receivedCode] is the code of a link the app was opened with.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
fun TasteBlendScreen(
    navController: NavController,
    receivedCode: String?,
    viewModel: TasteBlendViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val myCode by viewModel.myCode.collectAsStateWithLifecycle()
    val working by viewModel.working.collectAsStateWithLifecycle()
    val result by viewModel.result.collectAsStateWithLifecycle()
    val scanPrompt = stringResource(R.string.blend_scan_prompt)
    val shareText = stringResource(R.string.blend_share_text)
    val receivedName = remember(receivedCode) { receivedCode?.let(viewModel::friendNameOf) }

    val scanner =
        rememberLauncherForActivityResult(ScanContract()) { scan -> scan.contents?.let(viewModel::blend) }

    LaunchedEffect(result) {
        val done = result as? TasteBlendRepository.Result.Done ?: return@LaunchedEffect
        viewModel.clearResult()
        navController.navigate("local_playlist/${done.playlistId}") {
            // Back from the new playlist goes to where this page was opened from.
            popUpTo("blend?code={code}") { inclusive = true }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
                .padding(horizontal = 20.dp),
    ) {
        if (receivedName != null) {
            ReceivedCard(
                name = receivedName,
                enabled = !working && myCode is MyCodeState.Ready,
                onAccept = { viewModel.blend(receivedCode.orEmpty()) },
            )
            Spacer(Modifier.height(16.dp))
        }

        when (val state = myCode) {
            MyCodeState.Loading ->
                Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

            MyCodeState.NeedsName -> NameField(viewModel::setName)

            MyCodeState.NoHistory ->
                Text(
                    stringResource(R.string.blend_no_history),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 64.dp),
                )

            is MyCodeState.Ready -> {
                val link = remember(state.profile) { TasteCode.link(state.profile) }
                Text(
                    stringResource(R.string.blend_how),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .padding(12.dp),
                ) {
                    QrCode(remember(state.profile) { TasteCode.qrTexts(state.profile) }, Modifier.fillMaxSize())
                }
                Spacer(Modifier.height(12.dp))
                Text(state.profile.name, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Button(
                    enabled = !working,
                    onClick = {
                        scanner.launch(
                            ScanOptions()
                                .setCaptureActivity(TasteScannerActivity::class.java)
                                .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                .setOrientationLocked(false)
                                .setBeepEnabled(false)
                                .addExtra("TRY_HARDER", true)
                                .setPrompt(scanPrompt),
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    if (working) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(10.dp))
                        Text(stringResource(R.string.blend_working))
                    } else {
                        Text(stringResource(R.string.blend_scan))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = {
                            val send =
                                Intent(Intent.ACTION_SEND)
                                    .setType("text/plain")
                                    .putExtra(Intent.EXTRA_TEXT, "$shareText\n$link")
                            context.startActivity(Intent.createChooser(send, null))
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.blend_send_link), textAlign = TextAlign.Center) }
                    FilledTonalButton(
                        enabled = !working,
                        onClick = { viewModel.blend(clipboard.getText()?.text.orEmpty()) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.blend_paste_link), textAlign = TextAlign.Center) }
                }
                errorText(result)?.let { error ->
                    Text(
                        stringResource(error),
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                }
                Text(
                    stringResource(R.string.blend_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            }
        }
    }

    TopAppBar(
        title = { Text(stringResource(R.string.blend_title)) },
        navigationIcon = {
            IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
    )
}

private fun errorText(result: TasteBlendRepository.Result?): Int? =
    when (result) {
        TasteBlendRepository.Result.NotACode -> R.string.blend_error_code
        TasteBlendRepository.Result.OwnCode -> R.string.blend_error_own
        TasteBlendRepository.Result.NoHistory -> R.string.blend_no_history
        TasteBlendRepository.Result.Offline -> R.string.blend_error_offline
        is TasteBlendRepository.Result.Done, null -> null
    }

@Composable
private fun ReceivedCard(
    name: String,
    enabled: Boolean,
    onAccept: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(stringResource(R.string.blend_received, name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onAccept, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.blend_make))
            }
        }
    }
}

@Composable
private fun NameField(onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp)) {
        Text(stringResource(R.string.blend_name_title), color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSave(name) }),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onSave(name) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.blend_name_save))
        }
    }
}
