package eu.kanade.tachiyomi.animeextension.es.homecine

import android.app.Application
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.lib.burstcloudextractor.BurstCloudExtractor
import eu.kanade.tachiyomi.lib.fastreamextractor.FastreamExtractor
import eu.kanade.tachiyomi.lib.filemoonextractor.FilemoonExtractor
import eu.kanade.tachiyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import eu.kanade.tachiyomi.lib.streamwishextractor.StreamWishExtractor
import eu.kanade.tachiyomi.lib.upstreamextractor.UpstreamExtractor
import eu.kanade.tachiyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class HomeCine : ConfigurableAnimeSource, AnimeHttpSource() {

    override val name = "HomeCine"

    override val baseUrl = "https://www3.homecine.to"

    override val lang = "es"

    override val supportsLatest = true

    private val preferences: SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)
    }

    // ============================== Catalogo ==============================

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/series/page/$page", headers)

    override fun popularAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/peliculas-nuevas/page/$page", headers)

    override fun latestUpdatesParse(response: Response): AnimesPage = catalogParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        if (query.isNotBlank()) {
            val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
            return GET("$baseUrl/page/$page/?s=$encoded", headers)
        }
        val section = filters.filterIsInstance<SectionFilter>().firstOrNull()?.toUriPart().orEmpty()
        return GET("$baseUrl/$section/page/$page", headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun getFilterList(): AnimeFilterList = AnimeFilterList(
        AnimeFilter.Header("La búsqueda por texto ignora la sección"),
        SectionFilter(),
    )

    private class SectionFilter : AnimeFilter.Select<String>("Sección", SECTIONS.map { it.first }.toTypedArray()) {
        fun toUriPart() = SECTIONS[state].second
    }

    private fun catalogParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select(".ml-item").mapNotNull { item ->
            val link = item.selectFirst("a.ml-mask") ?: item.selectFirst("a[href]") ?: return@mapNotNull null
            SAnime.create().apply {
                setUrlWithoutDomain(link.attr("abs:href"))
                title = item.selectFirst("h2")?.text()?.trim()
                    ?: link.attr("oldtitle").ifBlank { item.selectFirst("img")?.attr("alt").orEmpty() }
                thumbnail_url = item.selectFirst("img")?.let { img ->
                    img.attr("abs:data-original").ifBlank { img.attr("abs:src") }
                }?.takeIf { it.isNotBlank() }
            }
        }.filter { it.title.isNotBlank() }.distinctBy { it.url }
        val hasNext = document.select("ul.pagination a, #pagination a, a.next, a[rel=next]").any { a ->
            a.text().contains("Next", true) || a.text().contains("Siguiente", true) || a.text().contains("»") || a.attr("rel") == "next"
        } || animes.size >= FULL_PAGE
        return AnimesPage(animes, hasNext)
    }

    // ============================== Detalles ==============================

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()
        return SAnime.create().apply {
            title = document.selectFirst(".mvic-desc h3")?.text()?.trim().orEmpty()
            description = document.selectFirst(".mvic-desc .desc")?.text()?.trim()?.ifBlank { null }
            genre = document.select(".mvici-left p:has(strong:containsOwn(Genre)) a").joinToString { it.text().trim() }
                .ifBlank { null }
            author = document.select(".mvici-left p:has(strong:containsOwn(Studio)) a").firstOrNull()?.text()
            thumbnail_url = document.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { it.isNotBlank() }
                ?: document.selectFirst(".thumb img")?.attr("abs:src")
            val statusText = document.selectFirst(".mvici-right p:contains(TV Status) span")?.text().orEmpty()
            status = when {
                statusText.contains("Returning", true) -> SAnime.ONGOING
                statusText.contains("Ended", true) || !response.request.url.encodedPath.startsWith("/series") -> SAnime.COMPLETED
                else -> SAnime.UNKNOWN
            }
        }
    }

    // ============================== Episodios ==============================

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val pageUrl = response.request.url.toString()
        val seasons = document.select("#seasons .tvseason")
        if (seasons.isEmpty()) {
            return listOf(
                SEpisode.create().apply {
                    setUrlWithoutDomain(pageUrl)
                    name = "Película"
                    episode_number = 1f
                },
            )
        }
        return seasons.flatMap { season ->
            val seasonNumber = season.selectFirst(".les-title strong")?.text()?.filter { it.isDigit() }?.toIntOrNull() ?: 1
            season.select(".les-content a[href]").map { a ->
                val number = a.text().filter { it.isDigit() || it == '.' }.toFloatOrNull() ?: 0f
                Triple(seasonNumber, number, a.attr("abs:href"))
            }
        }.sortedWith(compareByDescending<Triple<Int, Float, String>> { it.first }.thenByDescending { it.second })
            .map { (seasonNumber, number, href) ->
                SEpisode.create().apply {
                    setUrlWithoutDomain(href)
                    episode_number = number
                    name = "T$seasonNumber - Episodio ${if (number % 1f == 0f) number.toInt() else number}"
                }
            }
    }

    // ============================== Videos ==============================

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val players = playerTabs(document)
        Log.d("HomeCineFix", "videoListParse pestanas=${players.size}")

        val pool = Executors.newFixedThreadPool(players.size.coerceIn(1, 8))
        val futures = players.map { (prefix, src) -> pool.submit<List<Video>> { videosFrom(src, prefix) } }
        val deadline = System.currentTimeMillis() + SERVER_TIMEOUT_MS
        val videos = futures.flatMapIndexed { index, future ->
            try {
                future.get((deadline - System.currentTimeMillis()).coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                future.cancel(true)
                Log.e("HomeCineFix", "${players[index].second} timeout")
                emptyList()
            } catch (e: Exception) {
                Log.e("HomeCineFix", "${players[index].second} fallo: ${e.cause ?: e}")
                emptyList()
            }
        }
        pool.shutdownNow()
        return videos.filter { it.videoUrl?.startsWith("http") == true }
    }

    /** (etiqueta de idioma, url del iframe) por cada pestana del reproductor. */
    private fun playerTabs(document: Document): List<Pair<String, String>> {
        val labels = document.select(".player_nav .idTabs a[href^=#tab]").associate { a ->
            a.attr("href").removePrefix("#") to languageTag(a.text())
        }
        return document.select("#player2 > div[id^=tab]").mapNotNull { tab ->
            val src = tab.selectFirst("iframe")?.attr("src")?.trim().orEmpty()
            if (!src.startsWith("http")) return@mapNotNull null
            (labels[tab.id()] ?: "") to src
        }
    }

    private fun languageTag(text: String): String = when {
        text.contains("latino", true) -> "[LAT]"
        text.contains("castellano", true) || text.contains("espa", true) -> "[CAST]"
        text.contains("sub", true) || text.contains("vose", true) -> "[SUB]"
        else -> ""
    }

    private fun videosFrom(src: String, prefix: String): List<Video> {
        val videos = try {
            when {
                src.contains("fastream") -> {
                    val url = if (src.contains("emb.html")) "https://fastream.to/embed-${src.split("/").last()}.html" else src
                    FastreamExtractor(client, headers).videosFromUrl(url, needsSleep = false, prefix = "$prefix Fastream:")
                }
                src.contains("upstream") -> UpstreamExtractor(client).videosFromUrl(src, prefix = "$prefix ")
                src.contains("yourupload") -> YourUploadExtractor(client).videoFromUrl(src, headers, prefix = "$prefix ")
                src.contains("voe") -> VoeExtractor(client, headers).videosFromUrl(src, prefix = "$prefix ")
                src.contains("wish") -> StreamWishExtractor(client, headers).videosFromUrl(src) { "$prefix StreamWish:$it" }
                src.contains("mp4upload") -> Mp4uploadExtractor(client).videosFromUrl(src, headers, prefix = "$prefix ")
                src.contains("burst") -> BurstCloudExtractor(client).videoFromUrl(src, headers = headers, prefix = "$prefix ")
                src.contains("filemoon") || src.contains("moonplayer") ->
                    FilemoonExtractor(client).videosFromUrl(src, headers = headers, prefix = "$prefix Filemoon:")
                else -> emptyList()
            }
        } catch (e: Exception) {
            Log.e("HomeCineFix", "$src extractor fallo: $e")
            emptyList()
        }
        Log.d("HomeCineFix", "$prefix $src -> ${videos.size} videos")
        return videos
    }

    override fun List<Video>.sort(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        val lang = preferences.getString(PREF_LANGUAGE_KEY, PREF_LANGUAGE_DEFAULT)!!
        return sortedWith(
            compareBy<Video>(
                { it.quality.contains(lang) },
                { it.quality.contains(server, true) },
                { it.quality.contains(quality) },
                { QUALITY_REGEX.find(it.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            ),
        ).reversed()
    }

    // ============================== Ajustes ==============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        listOf(
            Triple(PREF_LANGUAGE_KEY, "Idioma preferido", LANGUAGE_LIST to PREF_LANGUAGE_DEFAULT),
            Triple(PREF_QUALITY_KEY, "Calidad preferida", QUALITY_LIST to PREF_QUALITY_DEFAULT),
            Triple(PREF_SERVER_KEY, "Servidor preferido", SERVER_LIST to PREF_SERVER_DEFAULT),
        ).forEach { (prefKey, prefTitle, pair) ->
            ListPreference(screen.context).apply {
                key = prefKey
                title = prefTitle
                entries = pair.first
                entryValues = pair.first
                setDefaultValue(pair.second)
                summary = "%s"
                setOnPreferenceChangeListener { _, newValue ->
                    preferences.edit().putString(key, newValue as String).commit()
                }
            }.also(screen::addPreference)
        }
    }

    companion object {
        private const val SERVER_TIMEOUT_MS = 30_000L
        private const val FULL_PAGE = 20

        private val SECTIONS = arrayOf(
            "Series" to "series",
            "Películas" to "peliculas-nuevas",
            "Estrenos 2026" to "release-year/2026",
            "Acción" to "genre/accion",
            "Animación" to "genre/animacion",
            "Aventura" to "genre/aventura",
            "Ciencia ficción" to "genre/ciencia-ficcion",
            "Comedia" to "genre/peliculas-de-comedia",
            "Crimen" to "genre/crimen",
            "Drama" to "genre/drama",
            "Familia" to "genre/familia",
            "Fantasía" to "genre/fantasia",
            "Misterio" to "genre/misterio",
            "Romance" to "genre/romance",
            "Suspense" to "genre/suspense",
            "Terror" to "genre/terror",
        )

        private const val PREF_LANGUAGE_KEY = "preferred_language"
        private const val PREF_LANGUAGE_DEFAULT = "[LAT]"
        private val LANGUAGE_LIST = arrayOf("[LAT]", "[SUB]", "[CAST]")

        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Fastream"
        private val SERVER_LIST = arrayOf("Fastream", "Voe", "StreamWish", "Mp4Upload", "YourUpload", "Upstream", "Filemoon", "BurstCloud")

        private val QUALITY_REGEX = Regex("""(\d+)p""")
    }
}
