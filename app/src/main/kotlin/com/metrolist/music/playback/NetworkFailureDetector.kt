package com.metrolist.music.playback

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.HttpDataSource
import com.metrolist.innertubex.extraction.StreamResolveException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.UnknownHostException


/**
 * Tells a weak or missing connection apart from a problem on YouTube's side.
 *
 * A song that fails because the connection timed out, dropped or could not be opened should be
 * retried once the connection is usable again, not skipped. Only an answer from the server
 * (an HTTP status, a removed or unplayable video, a broken stream) means the song itself failed.
 */
object NetworkFailureDetector {
    private const val MAX_CAUSE_DEPTH = 12

    private val NETWORK_ERROR_CODES =
        setOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )

    private val NETWORK_MESSAGE_HINTS =
        listOf(
            "timeout",
            "timed out",
            "unexpected end of stream",
            "connection reset",
            "connection abort",
            "connection closed",
            "connection refused",
            "broken pipe",
            "network is unreachable",
            "failed to connect",
            "unable to resolve host",
            "stream was reset",
            "software caused connection abort",
        )

    /** True when [error] (or anything that caused it) is a connection problem rather than a server answer. */
    fun isNetworkFailure(error: Throwable): Boolean {
        val chain = causeChain(error)
        // The server answered with an HTTP status (403, 404, 410, ...): that's YouTube, not the connection.
        if (chain.any { it is HttpDataSource.InvalidResponseCodeException }) return false
        return chain.any(::isNetworkCause)
    }

    /** True when the failure looks like a slow connection (rather than none at all). */
    fun isTimeout(error: Throwable): Boolean =
        causeChain(error).any {
            (it is PlaybackException && it.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) ||
                (it is DataSourceException && it.reason == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT) ||
                it is InterruptedIOException ||
                it::class.java.simpleName.contains("Timeout", ignoreCase = true)
        }

    private fun isNetworkCause(error: Throwable): Boolean =
        when {
            error is PlaybackException -> error.errorCode in NETWORK_ERROR_CODES
            error is DataSourceException && error.reason in NETWORK_ERROR_CODES -> true
            error is StreamResolveException -> error.reason == StreamResolveException.Reason.NETWORK
            error is UnknownHostException ||
                error is ConnectException ||
                error is NoRouteToHostException ||
                error is SocketException ||
                error is InterruptedIOException -> true
            // Covers Ktor's HttpRequestTimeoutException / ConnectTimeoutException and similar.
            error::class.java.simpleName.contains("Timeout", ignoreCase = true) -> true
            error is IOException -> hasNetworkMessage(error)
            else -> false
        }

    private fun hasNetworkMessage(error: Throwable): Boolean {
        val message = error.message?.lowercase() ?: return false
        return NETWORK_MESSAGE_HINTS.any { message.contains(it) }
    }

    private fun causeChain(error: Throwable): List<Throwable> {
        val chain = ArrayList<Throwable>()
        var current: Throwable? = error
        while (current != null && chain.size < MAX_CAUSE_DEPTH && chain.none { it === current }) {
            chain += current
            current = current.cause
        }
        return chain
    }
}
