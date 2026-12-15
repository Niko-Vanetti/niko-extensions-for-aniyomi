package eu.kanade.tachiyomi.animeextension.es.legionanime.extractors

import android.util.Base64
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import okhttp3.Headers
import okhttp3.OkHttpClient
import org.jsoup.Jsoup

/**
 * MediaFire sirve el archivo a velocidad completa (varios MB/s). La pagina del archivo ya no
 * trae el enlace final: el boton apunta a la misma pagina con un `dkey` y es esa segunda pagina
 * la que incluye el enlace directo a download*.mediafire.com.
 */
class MediaFireExtractor(private val client: OkHttpClient, private val headers: Headers) {

    private val directRegex = Regex("""https?://download\d*\.mediafire\.com/[^"'\s<]+""")

    fun videosFromUrl(url: String, prefix: String = ""): List<Video> {
        val pageHeaders = headers.newBuilder().set("Referer", "https://www.mediafire.com/").build()
        val firstPage = client.newCall(GET(url, pageHeaders)).execute().use { it.body.string() }

        val direct = directRegex.find(firstPage)?.value
            ?: followButton(firstPage, url, pageHeaders)
            ?: return emptyList()

        return listOf(Video(direct, "${prefix}MediaFire", direct, headers))
    }

    private fun followButton(page: String, pageUrl: String, pageHeaders: Headers): String? {
        val button = Jsoup.parse(page).selectFirst("a#downloadButton") ?: return null

        // Variante antigua: enlace oculto en base64
        button.attr("data-scrambled-url").takeIf(String::isNotBlank)?.let { scrambled ->
            runCatching { String(Base64.decode(scrambled, Base64.DEFAULT)) }.getOrNull()
                ?.takeIf { it.startsWith("http") }
                ?.let { return it }
        }

        val href = button.attr("href").takeIf(String::isNotBlank) ?: return null
        val next = when {
            href.startsWith("//") -> "https:$href"
            href.startsWith("http") -> href
            else -> return null
        }
        val secondPage = client.newCall(GET(next, pageHeaders.newBuilder().set("Referer", pageUrl).build()))
            .execute().use { it.body.string() }
        return directRegex.find(secondPage)?.value
    }
}
