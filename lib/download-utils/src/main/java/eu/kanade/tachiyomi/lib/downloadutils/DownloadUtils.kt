package eu.kanade.tachiyomi.lib.downloadutils

import eu.kanade.tachiyomi.animesource.model.Video
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val reconnectOptions = listOf(
    "rw_timeout" to "15000000",
    "reconnect" to "1",
    "reconnect_on_network_error" to "1",
    "reconnect_on_http_error" to "500,502,503,504",
    "reconnect_delay_max" to "8",
)

fun Video.withDownloadReconnect(): Video {
    if (videoUrl.toHttpUrlOrNull() == null) return this
    return try {
        val existingOptions = ffmpegStreamArgs.map { it.first }.toSet()
        copy(ffmpegStreamArgs = ffmpegStreamArgs + reconnectOptions.filterNot { it.first in existingOptions })
    } catch (_: NoSuchMethodError) {
        // Older Aniyomi versions can still play the original video.
        this
    }
}
