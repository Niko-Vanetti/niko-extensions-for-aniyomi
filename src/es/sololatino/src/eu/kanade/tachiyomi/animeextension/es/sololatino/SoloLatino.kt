package eu.kanade.tachiyomi.animeextension.es.sololatino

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
import eu.kanade.tachiyomi.lib.universalextractor.UniversalExtractor
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import org.jsoup.nodes.Document
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * SoloLatino (sitio propio, ya no usa DooPlay). Cada pagina de episodio/pelicula trae botones
 * `data-player-token`; el token se canjea por la URL del reproductor en `POST /api/player-url`.
 */
class SoloLatino : ConfigurableAnimeSource, AnimeHttpSource() {

    override val name = "SoloLatino"

    override val baseUrl = "https://sololatino.net"

    override val lang = "es"

    override val supportsLatest = true

    init {
        Log.d("SoloLatinoFix", "init OK")
    }

    private val preferences: SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)
    }

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")

    // ============================== Catalogo ==============================

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/series?sort=popular&page=$page", headers)

    override fun popularAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/peliculas?sort=updated&page=$page", headers)

    override fun latestUpdatesParse(response: Response): AnimesPage = catalogParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        if (query.isNotBlank()) {
            val url = "$baseUrl/buscar".toHttpUrl().newBuilder()
                .addQueryParameter("q", query.trim())
                .addQueryParameter("page", page.toString())
                .build()
            return GET(url, headers)
        }
        val section = filters.filterIsInstance<SoloLatinoFilters.SectionFilter>().firstOrNull()?.toUriPart() ?: "series"
        val url = "$baseUrl/$section".toHttpUrl().newBuilder().apply {
            filters.filterIsInstance<SoloLatinoFilters.UriPartFilter>().forEach { filter ->
                val value = filter.toUriPart()
                if (value.isBlank()) return@forEach
                when (filter) {
                    is SoloLatinoFilters.GenreFilter -> addQueryParameter("genero", value)
                    is SoloLatinoFilters.YearFilter -> addQueryParameter("año", value)
                    is SoloLatinoFilters.SortFilter -> addQueryParameter("sort", value)
                    else -> Unit
                }
            }
            addQueryParameter("page", page.toString())
        }.build()
        return GET(url, headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun getFilterList(): AnimeFilterList = SoloLatinoFilters.FILTER_LIST

    private fun catalogParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select(".movies-grid .card, .card").mapNotNull { card ->
            val link = card.selectFirst("a[href]") ?: return@mapNotNull null
            val href = link.attr("abs:href")
            if (!MEDIA_URL_REGEX.containsMatchIn(href)) return@mapNotNull null
            SAnime.create().apply {
                setUrlWithoutDomain(href)
                title = card.selectFirst("img")?.attr("alt")?.trim().orEmpty()
                    .ifBlank { card.selectFirst(".card__title")?.text()?.trim().orEmpty() }
                thumbnail_url = card.selectFirst("img")?.attr("abs:src")?.takeIf { it.isNotBlank() }
            }
        }.filter { it.title.isNotBlank() }.distinctBy { it.url }
        val current = response.request.url.queryParameter("page")?.toIntOrNull() ?: 1
        val hasNext = document.select("nav.pagination a[href]").any { a ->
            a.attr("href").substringAfter("page=", "").substringBefore("&").toIntOrNull() == current + 1
        }
        return AnimesPage(animes, hasNext)
    }

    // ============================== Detalles ==============================

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()
        return SAnime.create().apply {
            title = document.selectFirst("h1")?.text()?.trim().orEmpty()
            description = document.selectFirst("p.leading-relaxed")?.text()?.trim()?.ifBlank { null }
            genre = document.select("a[href*=/genero/]").map { it.text().trim() }.distinct().joinToString().ifBlank { null }
            thumbnail_url = document.selectFirst("meta[property=og:image]")?.attr("content")?.takeIf { it.isNotBlank() }
                ?: document.selectFirst("img[src*=image.tmdb.org]")?.attr("abs:src")
            status = if (response.request.url.encodedPath.startsWith("/pelicula")) SAnime.COMPLETED else SAnime.UNKNOWN
        }
    }

    // ============================== Episodios ==============================

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val pageUrl = response.request.url
        if (pageUrl.encodedPath.startsWith("/pelicula")) {
            return listOf(
                SEpisode.create().apply {
                    setUrlWithoutDomain(pageUrl.toString())
                    name = "Película"
                    episode_number = 1f
                },
            )
        }
        return document.select("[data-season-panel]").flatMap { panel ->
            val season = panel.attr("data-season-panel").toIntOrNull() ?: 1
            panel.select("a.ep-item[href]").map { a ->
                val number = a.selectFirst(".ep-num")?.text()?.filter { it.isDigit() || it == '.' }?.toFloatOrNull()
                    ?: EPISODE_URL_REGEX.find(a.attr("href"))?.groupValues?.get(2)?.toFloatOrNull()
                    ?: 0f
                val epTitle = a.selectFirst("p.font-semibold")?.text()?.trim().orEmpty()
                EpisodeRow(season, number, a.attr("abs:href"), epTitle)
            }
        }.sortedWith(compareByDescending<EpisodeRow> { it.season }.thenByDescending { it.number })
            .map { row ->
                SEpisode.create().apply {
                    setUrlWithoutDomain(row.url)
                    episode_number = row.number
                    val numberText = if (row.number % 1f == 0f) row.number.toInt().toString() else row.number.toString()
                    name = "T${row.season} - Episodio $numberText" + if (row.title.isNotBlank()) ": ${row.title}" else ""
                }
            }
    }

    private class EpisodeRow(val season: Int, val number: Float, val url: String, val title: String)

    // ============================== Videos ==============================

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val pageUrl = response.request.url.toString()
        val players = playerButtons(document)
        Log.d("SoloLatinoFix", "videoListParse reproductores=${players.size}")

        val pool = Executors.newFixedThreadPool(players.size.coerceIn(1, 6))
        val futures = players.map { (prefix, label, token) -> pool.submit<List<Video>> { videosFrom(prefix, label, token, pageUrl) } }
        val deadline = System.currentTimeMillis() + SERVER_TIMEOUT_MS
        val videos = futures.flatMapIndexed { index, future ->
            try {
                future.get((deadline - System.currentTimeMillis()).coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                future.cancel(true)
                Log.e("SoloLatinoFix", "${players[index].second} timeout")
                emptyList()
            } catch (e: Exception) {
                Log.e("SoloLatinoFix", "${players[index].second} fallo: ${e.cause ?: e}")
                emptyList()
            }
        }
        pool.shutdownNow()
        val direct = videos.filter { it.videoUrl?.startsWith("http") == true }
        if (direct.isNotEmpty()) return direct

        // Los reproductores solo abren dentro de sololatino.net: se carga la pagina del episodio en el
        // navegador interno (abre el primer servidor por si sola) y se capturan sus videos.
        val viaPage = runCatching {
            UniversalExtractor(client).videosFromUrl(pageUrl, headers, prefix = "[LAT] Web - ")
        }.onFailure { Log.e("SoloLatinoFix", "pagina completa fallo: $it") }.getOrDefault(emptyList())
        Log.d("SoloLatinoFix", "pagina completa $pageUrl -> ${viaPage.size} videos")
        return viaPage.filter { it.videoUrl?.startsWith("http") == true }
    }

    /** (etiqueta de idioma, nombre del boton, token) */
    private fun playerButtons(document: Document): List<Triple<String, String, String>> {
        return document.select("[data-lang-group]").flatMap { group ->
            val tag = languageTag(group.attr("data-lang-group"))
            group.select("[data-server-btn][data-player-token]").map { button ->
                Triple(tag, button.text().replace(Regex("[^\\p{L}\\p{N} ]"), "").trim().ifBlank { "Servidor" }, button.attr("data-player-token"))
            }
        }
    }

    private fun languageTag(group: String): String = when (group.lowercase()) {
        "mx", "lat", "latino" -> "[LAT]"
        "es", "cast", "castellano" -> "[CAST]"
        "sub", "subtitulado", "en" -> "[SUB]"
        else -> "[${group.uppercase()}]"
    }

    private fun videosFrom(prefix: String, label: String, token: String, referer: String): List<Video> {
        val body = JSONObject().put("t", token).toString().toRequestBody("application/json".toMediaType())
        val apiHeaders = headers.newBuilder()
            .set("Referer", referer)
            .set("Origin", baseUrl)
            .set("Accept", "application/json")
            .set("X-Requested-With", "XMLHttpRequest")
            .build()
        val text = client.newCall(POST("$baseUrl/api/player-url", apiHeaders, body)).execute().use { it.body.string() }
        val playerUrl = runCatching { JSONObject(text).optString("url") }.getOrNull().orEmpty()
        if (!playerUrl.startsWith("http")) {
            Log.d("SoloLatinoFix", "$prefix $label -> sin url")
            return emptyList()
        }
        Log.d("SoloLatinoFix", "$prefix $label -> $playerUrl")
        val playerHeaders = headers.newBuilder().set("Referer", "$baseUrl/").build()
        val videos = runCatching {
            UniversalExtractor(client).videosFromUrl(playerUrl, playerHeaders, prefix = "$prefix $label - ")
        }.onFailure { Log.e("SoloLatinoFix", "$playerUrl extractor fallo: $it") }.getOrDefault(emptyList())
        Log.d("SoloLatinoFix", "$prefix $label ($playerUrl) -> ${videos.size} videos")
        return videos
    }

    override fun List<Video>.sort(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        return sortedWith(
            compareBy<Video>(
                { it.quality.contains("[LAT]") },
                { it.quality.contains(quality) },
                { QUALITY_REGEX.find(it.quality)?.groupValues?.get(1)?.toIntOrNull() ?: 0 },
            ),
        ).reversed()
    }

    // ============================== Ajustes ==============================

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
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
        private const val SERVER_TIMEOUT_MS = 45_000L

        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private val QUALITY_REGEX = Regex("""(\d+)p""")
        private val MEDIA_URL_REGEX = Regex("""/(serie|pelicula|anime|dorama)/[^/]+/?$""")
        private val EPISODE_URL_REGEX = Regex("""temporada-(\d+)/episodio-(\d+)""")
    }
}
