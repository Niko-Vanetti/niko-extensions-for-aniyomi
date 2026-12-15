package eu.kanade.tachiyomi.animeextension.es.latanime.extractors

import android.util.Base64
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import okhttp3.Headers
import okhttp3.OkHttpClient
import org.jsoup.Jsoup

/**
 * MediaFire sirve el archivo a velocidad completa (varios MB/s), muy por encima de los
 * servidores de streaming. La pagina del archivo ahora no trae el enlace final: el boton
 * apunta a la misma pagina con un `dkey` y es esa segunda pagina la que incluye el enlace
 * directo a download*.mediafire.com.
 */
class MediaFireExtractor(private val client: OkHttpClient, private val headers: Headers) {

    private val directRegex = Regex("""https?://download\d*\.mediafire\.com/[^"'\s<]+""")

    fun videosFromUrl(url: String, prefix: String = ""): List<Video> {
        val pageHeaders = headers.newBuilder().set("Referer", "https://www.mediafire.com/").build()
        val firstPage = client.newCall(GET(url, pageHeaders)).execute().use { it.body.string() }

        val direct = directRegex.find(firstPage)?.value?.takeIf { client.acceptsVideoRange(it, pageHeaders) }
            ?: followButton(firstPage, url, pageHeaders)?.takeIf { client.acceptsVideoRange(it, pageHeaders) }
            ?: return emptyList()

        return listOf(Video(direct, "${prefix}MediaFire", direct, pageHeaders))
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
        if (next.contains("download") && next.contains("mediafire.com/") && !next.contains("/file/")) return next

        val secondPage = client.newCall(GET(next, pageHeaders.newBuilder().set("Referer", pageUrl).build()))
            .execute().use { it.body.string() }
        return directRegex.find(secondPage)?.value
    }
}
