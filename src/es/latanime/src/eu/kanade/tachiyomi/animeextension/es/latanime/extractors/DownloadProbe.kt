package eu.kanade.tachiyomi.animeextension.es.latanime.extractors

import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

private val FIRST_BYTE_RANGE = Regex("""bytes 0-0/[1-9]\d*""")

internal fun OkHttpClient.acceptsVideoRange(url: String, headers: Headers = Headers.headersOf()): Boolean {
    val mediaUrl = url.toHttpUrlOrNull() ?: return false
    val request = Request.Builder().url(mediaUrl).headers(headers).header("Range", "bytes=0-0").build()
    val call = newCall(request)
    call.timeout().timeout(5, TimeUnit.SECONDS)
    return try {
        call.execute().use { response ->
            val mediaType = response.body.contentType()
            response.code == 206 &&
                response.header("Content-Range")?.matches(FIRST_BYTE_RANGE) == true &&
                (mediaType?.type == "video" || mediaType?.subtype == "octet-stream") &&
                !response.body.source().exhausted()
        }
    } catch (_: IOException) {
        false
    }
}
