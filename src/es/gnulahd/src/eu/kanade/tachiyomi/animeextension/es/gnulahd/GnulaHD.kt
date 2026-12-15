package eu.kanade.tachiyomi.animeextension.es.gnulahd

import android.util.Log
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.lib.downloadutils.withDownloadReconnect
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import org.jsoup.nodes.Document
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * GnulaHD (DataLife Engine). Cada titulo ofrece Latino, Castellano y Subtitulado en una sola fuente:
 * los videos salen etiquetados [LAT], [CAST] o [SUB] (Latino primero).
 * Los videos salen del reproductor UFOLOAD (iframe.andromedans.live), que expone MP4 directos.
 */
class GnulaHD : AnimeHttpSource() {

    override val name = "GnulaHD"

    override val baseUrl = "https://gnulahd.cam"

    override val lang = "es"

    override val supportsLatest = true

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")

    // ============================== Catalogo ==============================

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/peliculas/page/$page/", headers)

    override fun popularAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/page/$page/", headers)

    override fun latestUpdatesParse(response: Response): AnimesPage = catalogParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        if (query.isNotBlank()) {
            val url = "$baseUrl/index.php".toHttpUrl().newBuilder()
                .addQueryParameter("do", "search")
                .addQueryParameter("subaction", "search")
                .addQueryParameter("story", query.trim())
                .addQueryParameter("search_start", page.toString())
                .addQueryParameter("result_from", ((page - 1) * SEARCH_PAGE_SIZE + 1).toString())
                .build()
            return GET(url, headers)
        }
        val section = filters.filterIsInstance<GnulaHDFilters.SectionFilter>().firstOrNull()?.toUriPart() ?: "peliculas"
        return GET("$baseUrl/$section/page/$page/", headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun getFilterList(): AnimeFilterList = GnulaHDFilters.FILTER_LIST

    private fun catalogParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select("article").mapNotNull { card ->
            val link = card.selectFirst("a[href]") ?: return@mapNotNull null
            val href = link.attr("href")
            if (href.isBlank() || href.startsWith("#")) return@mapNotNull null
            SAnime.create().apply {
                setUrlWithoutDomain(link.attr("abs:href").substringBefore("#"))
                title = card.selectFirst("h2")?.text()?.trim().orEmpty()
                thumbnail_url = card.selectFirst("img")?.attr("abs:src")?.takeIf { it.isNotBlank() }
            }
        }.filter { it.title.isNotBlank() }.distinctBy { it.url }
        return AnimesPage(animes, animes.size >= MIN_FULL_PAGE)
    }

    // ============================== Detalles ==============================

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()
        return SAnime.create().apply {
            title = document.select(".gnu3a_movieInfo_extra__bP44U-f90").firstOrNull()?.text()?.trim()
                ?: document.selectFirst("h1")?.text().orEmpty()
            description = document.selectFirst(".gnu3a_movieInfo_data__HL5zl-f90 p")?.text()?.trim()?.ifBlank { null }
            genre = document.select("td:containsOwn(Géneros) + td a")
                .map { it.text().trim() }
                .filterNot { it.equals("Series", true) || it.equals("Top", true) }
                .joinToString()
                .ifBlank { null }
            thumbnail_url = document.selectFirst(".gnu3a_movieInfo_image__LJrqk-f90 img")?.attr("abs:src")
            status = SAnime.UNKNOWN
        }
    }

    // ============================== Episodios ==============================

    private fun isSeries(url: String) = SERIES_URL_REGEX.containsMatchIn(url)

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val pageUrl = response.request.url.toString()
        if (!isSeries(pageUrl)) {
            return listOf(
                SEpisode.create().apply {
                    setUrlWithoutDomain(pageUrl)
                    name = "Película"
                    episode_number = 1f
                },
            )
        }

        val seasonUrls = document.select(".gnu3a_series_player-top-f90 select option[value]")
            .map { it.attr("value").substringBefore("#") }
            .filter { it.isNotBlank() }
            .map { if (it.startsWith("http")) it else baseUrl + it }

        val episodes = parseSeason(document, pageUrl).toMutableList()
        if (seasonUrls.isNotEmpty()) {
            val pool = Executors.newFixedThreadPool(seasonUrls.size.coerceIn(1, 6))
            try {
                val futures = seasonUrls.map { url ->
                    pool.submit<List<SEpisode>> {
                        client.newCall(GET(url, headers)).execute().use { parseSeason(it.asJsoup(), url) }
                    }
                }
                futures.forEachIndexed { index, future ->
                    try {
                        episodes += future.get(30, TimeUnit.SECONDS)
                    } catch (e: Exception) {
                        Log.e("GnulaHDFix", "temporada ${seasonUrls[index]} fallo: $e")
                    }
                }
            } finally {
                pool.shutdownNow()
            }
        }
        return episodes.distinctBy { it.url }.sortedWith(
            compareByDescending<SEpisode> { EPISODE_NAME_REGEX.find(it.name)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }
                .thenByDescending { EPISODE_NAME_REGEX.find(it.name)?.groupValues?.get(2)?.toIntOrNull() ?: 0 },
        )
    }

    private fun parseSeason(document: Document, pageUrl: String): List<SEpisode> {
        val season = SERIES_URL_REGEX.find(pageUrl)?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val available = playlistLang(document)
        val availableNumbers = listOf("latino", "espanola", "subtitle").flatMap { key ->
            val array = available?.optJSONArray(key)
            (0 until (array?.length() ?: 0)).map { array!!.optInt(it) }
        }.toSet()

        return document.select("#playlist li").mapNotNull { li ->
            val epName = li.selectFirst(".gnu3a_epname-f90")?.text()?.trim().orEmpty()
            val number = epName.filter { it.isDigit() }.toIntOrNull() ?: return@mapNotNull null
            if (available != null && number !in availableNumbers) return@mapNotNull null
            val link = li.selectFirst("a[href]")?.attr("abs:href")?.substringBefore("#") ?: pageUrl
            SEpisode.create().apply {
                setUrlWithoutDomain(link)
                episode_number = number.toFloat()
                name = "T$season - Episodio $number"
            }
        }
    }

    // ============================== Videos ==============================

    private fun playlistLang(document: Document): JSONObject? {
        val script = document.select("script").joinToString("\n") { it.data() }
        val json = PLAYLIST_REGEX.find(script)?.groupValues?.get(1) ?: return null
        return runCatching { JSONObject(json) }.getOrNull()
    }

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()

        // (idioma, url del reproductor)
        val embeds = mutableListOf<Pair<String, String>>()
        playlistLang(document)?.optJSONObject("links")?.let { links ->
            links.keys().forEach { key ->
                val id = links.optString(key)
                if (id.isNotBlank()) embeds += key to "$PLAYER_ORIGIN/e/$id"
            }
        }
        if (embeds.isEmpty()) {
            // Peliculas: un desplegable por idioma con los reproductores disponibles.
            document.select(".gnu3a_drpdn-f90").forEach { dropdown ->
                val language = dropdown.selectFirst("button > span")?.ownText()?.trim().orEmpty().lowercase()
                if (language.isBlank()) return@forEach
                dropdown.select("ul.trsrcbx [data-url]").forEach { item ->
                    val url = item.attr("data-url").trim()
                    if (url.startsWith("http")) embeds += language to url
                }
            }
        }

        val wanted = embeds
        Log.d("GnulaHDFix", "videoListParse reproductores=${wanted.size} de ${embeds.size}")

        val pool = Executors.newFixedThreadPool(wanted.size.coerceIn(1, 6))
        val futures = wanted.map { (language, url) -> pool.submit<List<Video>> { videosFrom(language, url) } }
        val deadline = System.currentTimeMillis() + SERVER_TIMEOUT_MS
        val videos = futures.flatMapIndexed { index, future ->
            try {
                future.get((deadline - System.currentTimeMillis()).coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                future.cancel(true)
                Log.e("GnulaHDFix", "${wanted[index].second} timeout")
                emptyList()
            } catch (e: Exception) {
                Log.e("GnulaHDFix", "${wanted[index].second} fallo: ${e.cause ?: e}")
                emptyList()
            }
        }
        pool.shutdownNow()
        return videos.sortedWith(
            compareByDescending<Video> { it.quality.contains("[LAT]") }
                .thenByDescending { QUALITY_REGEX.find(it.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
        )
    }

    private fun isSubtitleLanguage(language: String): Boolean =
        language.contains("sub", true) || language.contains("vose", true)

    private fun languageTag(language: String): String = when {
        language.contains("lat", true) -> "[LAT]"
        language.contains("esp", true) || language.contains("cast", true) -> "[CAST]"
        isSubtitleLanguage(language) -> "[SUB]"
        else -> "[${language.uppercase()}]"
    }

    private fun videosFrom(language: String, embedUrl: String): List<Video> {
        val tag = languageTag(language)
        val videoHeaders = headers.newBuilder()
            .set("Referer", "$PLAYER_ORIGIN/")
            .build()
        val html = client.newCall(GET(embedUrl, videoHeaders)).execute().use { it.body.string() }
        val unescaped = html.replace("\\u002F", "/")
        val videos = MP4_REGEX.findAll(unescaped)
            .map { it.value }
            .distinct()
            .map { url ->
                val quality = MP4_REGEX.find(url)?.groupValues?.get(1).orEmpty()
                Video(url, "$tag UFOLOAD ${quality}p", url, headers = videoHeaders).withDownloadReconnect()
            }
            .toList()
        Log.d("GnulaHDFix", "$tag $embedUrl -> ${videos.size} videos")
        return videos
    }

    companion object {
        private const val PLAYER_ORIGIN = "https://iframe.andromedans.live"
        private const val SERVER_TIMEOUT_MS = 30_000L
        private const val SEARCH_PAGE_SIZE = 24
        private const val MIN_FULL_PAGE = 20

        private val SERIES_URL_REGEX = Regex("""-(\d+)-temporada-(\d+)-episodio""")
        private val PLAYLIST_REGEX = Regex("""var\s+playlist_lang\s*=\s*(\{.*?\})\s*;""", RegexOption.DOT_MATCHES_ALL)
        private val MP4_REGEX = Regex("""https://stream\.andromedans\.live/[^"'\s\\<>]*?/(\d+)\.mp4""")
        private val QUALITY_REGEX = Regex("""(\d+)p""")
        private val EPISODE_NAME_REGEX = Regex("""T(\d+) - Episodio (\d+)""")
    }
}
