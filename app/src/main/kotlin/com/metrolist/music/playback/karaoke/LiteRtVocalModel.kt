/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.File
import java.nio.FloatBuffer

/** The downloaded model, run on the graphics chip or on the processor. Use it on one thread only. */
class LiteRtVocalModel(
    file: File,
    override val shape: MdxShape,
    onGpu: Boolean,
) : VocalModel {
    private val gpu = if (onGpu) createGpuDelegate() else null
    private val interpreter: Interpreter

    init {
        try {
            val options = Interpreter.Options()
            if (gpu != null) options.addDelegate(gpu) else options.setNumThreads(CPU_THREADS)
            interpreter = Interpreter(file, options)
        } catch (e: Exception) {
            gpu?.close()
            throw e
        }
    }

    override fun run(
        input: FloatBuffer,
        output: FloatBuffer,
    ) = interpreter.run(input, output)

    override fun close() {
        interpreter.close()
        gpu?.close()
    }

    private companion object {
        const val CPU_THREADS = 4

        /** Phones without the needed graphics libraries only show it when they are loaded. */
        fun createGpuDelegate(): GpuDelegate =
            try {
                GpuDelegate()
            } catch (e: LinkageError) {
                throw IllegalStateException(e)
            }
    }
}
