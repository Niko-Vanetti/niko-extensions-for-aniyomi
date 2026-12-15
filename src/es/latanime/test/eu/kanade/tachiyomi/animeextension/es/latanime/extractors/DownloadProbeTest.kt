package eu.kanade.tachiyomi.animeextension.es.latanime.extractors

import okhttp3.Headers.Companion.headersOf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class DownloadProbeTest {
    @Test
    fun acceptsOneByteOfVideoAndPreservesRequiredHeaders() {
        val client = clientWithResponse(206, "video/mp4", "bytes 0-0/42000", "a")
        assertTrue(client.acceptsVideoRange(VIDEO_URL, headersOf("Referer", REFERER)))
    }

    @Test
    fun acceptsAnOctetStreamFromMediaFire() {
        val client = clientWithResponse(206, "application/octet-stream", "bytes 0-0/42000", "a")
        assertTrue(client.acceptsVideoRange(VIDEO_URL, headersOf("Referer", REFERER)))
    }

    @Test
    fun rejectsThePixelDrainMissingFileResponse() {
        val client = clientWithResponse(404, "application/json", null, """{"success":false}""")
        assertFalse(client.acceptsVideoRange(VIDEO_URL, headersOf("Referer", REFERER)))
    }

    @Test
    fun rejectsHtmlEvenWithAPartialContentStatus() {
        val client = clientWithResponse(206, "text/html", "bytes 0-0/42000", "<")
        assertFalse(client.acceptsVideoRange(VIDEO_URL, headersOf("Referer", REFERER)))
    }

    @Test
    fun rejectsIgnoredRangesAndMalformedOrEmptyPartialResponses() {
        val ignoredRange = clientWithResponse(200, "video/mp4", null, "a")
        val malformedRange = clientWithResponse(206, "video/mp4", "bytes 0-0/0", "a")
        val emptyRange = clientWithResponse(206, "video/mp4", "bytes 0-0/42000", "")
        for (client in listOf(ignoredRange, malformedRange, emptyRange)) {
            assertFalse(client.acceptsVideoRange(VIDEO_URL, headersOf("Referer", REFERER)))
        }
    }

    @Test
    fun rejectsNetworkFailure() {
        val client = OkHttpClient.Builder().addInterceptor { throw IOException("Timed out") }.build()
        assertFalse(client.acceptsVideoRange(VIDEO_URL))
    }

    private fun clientWithResponse(
        code: Int,
        contentType: String,
        contentRange: String?,
        content: String,
    ): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        assertEquals("GET", request.method)
        assertEquals("bytes=0-0", request.header("Range"))
        assertEquals(REFERER, request.header("Referer"))
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("Test response")
            .body(content.toResponseBody(contentType.toMediaType()))
            .apply { contentRange?.let { header("Content-Range", it) } }
            .build()
    }.build()

    private companion object {
        const val VIDEO_URL = "https://example.org/video"
        const val REFERER = "https://example.org/episode"
    }
}
