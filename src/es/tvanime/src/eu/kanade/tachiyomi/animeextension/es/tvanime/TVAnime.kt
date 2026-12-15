package eu.kanade.tachiyomi.animeextension.es.tvanime

import android.app.Application
import android.content.SharedPreferences
import android.util.Log
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import eu.kanade.tachiyomi.lib.streamwishextractor.StreamWishExtractor
import eu.kanade.tachiyomi.lib.universalextractor.UniversalExtractor
import eu.kanade.tachiyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * TVAnime publica cada episodio con servidores en doblaje (DUB) y subtitulado (SUB).
 * Una sola fuente: los videos salen etiquetados [Doblado] / [Subtitulado] y el doblado va primero.
 */
class TVAnime : AnimeHttpSource(), ConfigurableAnimeSource {

    override val name = "TVAnime"

    override val baseUrl = "https://tvanime.tv"

    override val lang = "es"

    override val supportsLatest = true

    private val preferences: SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)
    }

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")

    // ============================== Catalogo ==============================

    override fun popularAnimeRequest(page: Int): Request =
        GET("$baseUrl/directorio?sort=rating&page=$page", headers)

    override fun popularAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun latestUpdatesRequest(page: Int): Request =
        GET("$baseUrl/directorio?sort=newest&page=$page", headers)

    override fun latestUpdatesParse(response: Response): AnimesPage = catalogParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val url = "$baseUrl/directorio".toHttpUrl().newBuilder().apply {
            if (query.isNotBlank()) addQueryParameter("q", query.trim())
            filters.filterIsInstance<TVAnimeFilters.UriPartFilter>().forEach { filter ->
                val value = filter.toUriPart()
                if (value.isBlank()) return@forEach
                val key = when (filter) {
                    is TVAnimeFilters.TypeFilter -> "type"
                    is TVAnimeFilters.StatusFilter -> "status"
                    is TVAnimeFilters.GenreFilter -> "genre"
                    is TVAnimeFilters.SortFilter -> "sort"
                    else -> return@forEach
                }
                addQueryParameter(key, value)
            }
            addQueryParameter("page", page.toString())
        }.build()
        return GET(url, headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun getFilterList(): AnimeFilterList = TVAnimeFilters.FILTER_LIST

    private fun catalogParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select("article.anime-card").mapNotNull { card ->
            val link = card.selectFirst("a.anime-card-image") ?: card.selectFirst(".anime-card-title a") ?: return@mapNotNull null
            SAnime.create().apply {
                setUrlWithoutDomain(link.attr("abs:href"))
                title = card.selectFirst(".anime-card-title")?.text()?.trim()
                    ?: card.selectFirst("img")?.attr("alt").orEmpty()
                thumbnail_url = card.selectFirst("img")?.let { it.attr("abs:src").ifBlank { it.attr("abs:data-src") } }
            }
        }
        val current = response.request.url.queryParameter("page")?.toIntOrNull() ?: 1
        val hasNext = document.select(".catalog-pagination a").any { a ->
            a.attr("href").substringAfter("page=", "").substringBefore("&").toIntOrNull() == current + 1
        }
        return AnimesPage(animes, hasNext)
    }

    // ============================== Detalles ==============================

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()
        return SAnime.create().apply {
            title = document.selectFirst("h1.anime-title")?.text()?.trim().orEmpty()
            description = buildString {
                document.selectFirst(".anime-synopsis")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let(::append)
                document.selectFirst(".anime-title-japanese")?.text()?.trim()?.takeIf { it.isNotBlank() }?.let {
                    if (isNotEmpty()) append("\n\n")
                    append("Título original: $it")
                }
            }.ifBlank { null }
            genre = document.select(".anime-genres a").joinToString { it.text().trim() }.ifBlank { null }
            thumbnail_url = document.selectFirst(".anime-poster img")?.attr("abs:src")
            status = when {
                document.selectFirst(".anime-status")?.text()?.contains("emisión", true) == true -> SAnime.ONGOING
                document.selectFirst(".anime-status")?.text()?.contains("finaliz", true) == true -> SAnime.COMPLETED
                else -> SAnime.UNKNOWN
            }
        }
    }

    // ============================== Episodios ==============================

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val animeUrl = response.request.url.toString().substringBefore("/episodes/").trimEnd('/')
        val lastPage = document.select("[data-episode-page]")
            .mapNotNull { it.attr("data-episode-page").toIntOrNull() }
            .maxOrNull() ?: 1

        val episodes = parseEpisodes(document).toMutableList()
        if (lastPage > 1) {
            val pool = Executors.newFixedThreadPool(minOf(lastPage - 1, 6))
            try {
                val futures = (2..lastPage).map { page ->
                    pool.submit<List<SEpisode>> {
                        client.newCall(GET("$animeUrl/episodes/$page", headers)).execute().use {
                            parseEpisodes(it.asJsoup())
                        }
                    }
                }
                futures.forEachIndexed { index, future ->
                    try {
                        episodes += future.get(30, TimeUnit.SECONDS)
                    } catch (e: Exception) {
                        Log.e("TVAnimeFix", "pagina de episodios ${index + 2} fallo: $e")
                    }
                }
            } finally {
                pool.shutdownNow()
            }
        }
        return episodes.distinctBy { it.url }.sortedByDescending { it.episode_number }
    }

    private fun parseEpisodes(document: Document): List<SEpisode> =
        document.select("a.episode-card").map { card ->
            val number = card.selectFirst(".episode-number")?.text()
                ?.filter { it.isDigit() || it == '.' }?.toFloatOrNull()
                ?: card.attr("href").substringAfterLast("episodio-").toFloatOrNull()
                ?: 0f
            SEpisode.create().apply {
                setUrlWithoutDomain(card.attr("abs:href"))
                episode_number = number
                name = "Episodio ${if (number % 1f == 0f) number.toInt() else number}"
            }
        }

    // ============================== Videos ==============================

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val servers = document.select("button.watch-server[data-server-url]")
            .map { Triple(it.attr("data-server-language").uppercase(), it.attr("data-server-name"), it.attr("data-server-url").trim()) }
            .filter { (_, _, url) -> url.startsWith("http") && !url.contains("embed-undef") }
            .filterNot { (_, name, url) ->
                // Mega va cifrado y Byse cambio su API: no se pueden descargar desde una extension.
                name.contains("mega", true) || url.contains("mega.nz") || name.contains("byse", true)
            }
        Log.d("TVAnimeFix", "videoListParse servidores=${servers.size}")

        val pool = Executors.newFixedThreadPool(servers.size.coerceIn(1, 8))
        val futures = servers.map { (language, name, url) -> pool.submit<List<Video>> { videosFrom(language, name, url) } }
        val deadline = System.currentTimeMillis() + SERVER_TIMEOUT_MS
        val videos = futures.flatMapIndexed { index, future ->
            try {
                future.get((deadline - System.currentTimeMillis()).coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                future.cancel(true)
                Log.e("TVAnimeFix", "${servers[index].third} timeout")
                emptyList()
            } catch (e: Exception) {
                Log.e("TVAnimeFix", "${servers[index].third} fallo: ${e.cause ?: e}")
                emptyList()
            }
        }
        pool.shutdownNow()
        return videos.filter { it.videoUrl?.startsWith("http") == true }
    }

    private fun videosFrom(language: String, serverName: String, url: String): List<Video> {
        val tag = if (language == "DUB") "[Doblado]" else "[Subtitulado]"
        val label = "$tag ${serverName.trim()}"
        val videos = try {
            when {
                url.contains("voe.", true) || serverName.equals("voe", true) ->
                    VoeExtractor(client, headers).videosFromUrl(url, prefix = "$label - ")
                url.contains("mp4upload", true) ->
                    Mp4uploadExtractor(client).videosFromUrl(url, headers, prefix = "$label - ")
                url.contains("uns.bio", true) || url.contains("wish", true) ->
                    StreamWishExtractor(client, headers).videosFromUrl(url) { "$label - $it" }
                else -> emptyList()
            }
        } catch (e: Exception) {
            Log.e("TVAnimeFix", "$url extractor fallo: $e")
            emptyList()
        }.ifEmpty {
            runCatching { UniversalExtractor(client).videosFromUrl(url, headers, prefix = "$label - ") }
                .getOrDefault(emptyList())
        }
        Log.d("TVAnimeFix", "$label ($url) -> ${videos.size} videos")
        return videos
    }

    override fun List<Video>.sort(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareBy<Video>(
                { it.quality.contains("[Doblado]") },
                { it.quality.contains(server, true) },
                { it.quality.contains(quality) },
                { QUALITY_REGEX.find(it.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            ),
        ).reversed()
    }

    // ============================== Ajustes ==============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        ListPreference(screen.context).apply {
            key = PREF_SERVER_KEY
            title = "Servidor preferido"
            entries = SERVER_LIST
            entryValues = SERVER_LIST
            setDefaultValue(PREF_SERVER_DEFAULT)
            summary = "%s"
            setOnPreferenceChangeListener { _, newValue ->
                preferences.edit().putString(key, newValue as String).commit()
            }
        }.also(screen::addPreference)

        ListPreference(screen.context).apply {
            key = PREF_QUALITY_KEY
            title = "Calidad preferida"
            entries = QUALITY_LIST
            entryValues = QUALITY_LIST
            setDefaultValue(PREF_QUALITY_DEFAULT)
            summary = "%s"
            setOnPreferenceChangeListener { _, newValue ->
                preferences.edit().putString(key, newValue as String).commit()
            }
        }.also(screen::addPreference)
    }

    companion object {
        private const val SERVER_TIMEOUT_MS = 30_000L

        private const val PREF_SERVER_KEY = "preferred_server"
        private const val PREF_SERVER_DEFAULT = "Voe"
        private val SERVER_LIST = arrayOf("Voe", "MP4Upload", "UPNShare")

        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private val QUALITY_REGEX = Regex("""(\d+)p""")
    }
}
