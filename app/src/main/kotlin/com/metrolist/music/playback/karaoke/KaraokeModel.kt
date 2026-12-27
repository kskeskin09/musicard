/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.core.content.getSystemService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * The AI models for karaoke. Each is a file that is downloaded once, when the user picks it. The
 * addresses name one exact version, and a file is only used if its checksum is right.
 */
enum class KaraokeModel(
    private val url: String,
    private val sha256: String,
    private val bytes: Long,
    val shape: MdxShape,
    /** Memory the phone must have in total. Phones report a little less than they are sold with. */
    private val minMemory: Long,
    /** Memory that must be free to run it without the graphics chip. */
    val freeMemory: Long,
) {
    /** Voc_FT_5x by KTibow (MIT): a slimmed down version of the large one, about five times as fast. */
    SMALL(
        url =
            "https://huggingface.co/KTibow/Voc_FT_5x/resolve/" +
                "427596cf1c306b8392d114261000117c641dc798/model.tflite",
        sha256 = "fb3072db2c4a475e966f62f9bea8ae6b5b9f4ec7d199be587a0e5c4be6adee78",
        bytes = 16_756_184,
        shape = MdxShape(window = 7680, bins = 1536, moments = 512, valuesLast = true, silentBins = 0),
        minMemory = 3_400_000_000,
        freeMemory = 1_300_000_000,
    ),

    /** UVR-MDX-NET-Voc_FT by Ultimate Vocal Remover (MIT), converted for phones by skytrix. */
    LARGE(
        url =
            "https://huggingface.co/skytrix/kirexa-mdx-tflite/resolve/" +
                "4eae6425da792a6b046a1ee46b5ab52504af3fc2/uvr_mdx_voc_ft_fp32.tflite",
        sha256 = "218e299ee7f6f7a07031bcc5c965808653d1bf625a8b13f056ab2cb6f370293b",
        bytes = 66_844_096,
        shape = MdxShape(window = 6144, bins = 3072, moments = 256, valuesLast = false, silentBins = 3),
        minMemory = 5_200_000_000,
        freeMemory = 2_000_000_000,
    ),
    ;

    sealed interface State {
        data object Missing : State

        data class Downloading(
            val progress: Float,
        ) : State

        data object Failed : State

        data object Ready : State
    }

    val sizeMb = (bytes / 1_000_000f).roundToInt()

    private var download: Job? = null
    private val _state = MutableStateFlow<State?>(null)

    /** Null until [check] has looked for the file. */
    val state: StateFlow<State?> = _state.asStateFlow()

    fun file(context: Context) = File(context.filesDir, "karaoke/${name.lowercase(Locale.ROOT)}.tflite")

    fun isSupported(context: Context): Boolean {
        if (Build.SUPPORTED_ABIS.firstOrNull() != "arm64-v8a") return false
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService<ActivityManager>()?.getMemoryInfo(memory) ?: return false
        return memory.totalMem >= minMemory
    }

    @Synchronized
    fun check(context: Context) {
        if (download?.isActive == true) return
        val isThere = file(context).length() == bytes
        if (isThere) {
            _state.value = State.Ready
        } else if (_state.value != State.Failed) {
            _state.value = State.Missing
        }
    }

    @Synchronized
    fun download(context: Context) {
        check(context)
        if (_state.value == State.Ready || download?.isActive == true) return
        val target = file(context)
        _state.value = State.Downloading(0f)
        download =
            scope.launch {
                val part = File(target.path + ".part")
                try {
                    target.parentFile?.mkdirs()
                    fetch(part)
                    if (!part.renameTo(target)) throw IOException("Could not store the model")
                    _state.value = State.Ready
                } catch (e: CancellationException) {
                    part.delete()
                    throw e
                } catch (e: Exception) {
                    Timber.tag("KaraokeModel").w(e, "Download failed")
                    part.delete()
                    _state.value = State.Failed
                }
            }
    }

    /** Stops a download that is going on and removes the file. */
    @Synchronized
    fun delete(context: Context) {
        download?.cancel()
        download = null
        file(context).delete()
        _state.value = State.Missing
    }

    private suspend fun fetch(part: File) {
        val digest = MessageDigest.getInstance("SHA-256")
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val input = response.body.byteStream()
            part.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    coroutineContext.ensureActive()
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    done += count
                    if (done > bytes) throw IOException("The model is too large")
                    _state.value = State.Downloading(done.toFloat() / bytes)
                }
            }
        }
        val sum = digest.digest().joinToString("") { "%02x".format(it) }
        if (sum != sha256) throw IOException("The model's checksum is wrong")
    }

    private companion object {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val client by lazy { OkHttpClient() }
    }
}
