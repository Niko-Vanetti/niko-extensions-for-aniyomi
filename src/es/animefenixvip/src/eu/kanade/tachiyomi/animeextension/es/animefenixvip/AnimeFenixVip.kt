package eu.kanade.tachiyomi.animeextension.es.animefenixvip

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
import eu.kanade.tachiyomi.lib.doodextractor.DoodExtractor
import eu.kanade.tachiyomi.lib.luluextractor.LuluExtractor
import eu.kanade.tachiyomi.lib.streamwishextractor.StreamWishExtractor
import eu.kanade.tachiyomi.lib.universalextractor.UniversalExtractor
import eu.kanade.tachiyomi.lib.uqloadextractor.UqloadExtractor
import eu.kanade.tachiyomi.lib.vidhideextractor.VidHideExtractor
import eu.kanade.tachiyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * AnimeFenix.vip: catalogo `/animes`, ficha `/<slug>-<codigo>`, episodio `/ver/<slug>-<n>-<codigo>`.
 * Los servidores de cada episodio se piden por POST a `/fnx` (acc=opt) y llegan con la URL en hexadecimal.
 */
class AnimeFenixVip : ConfigurableAnimeSource, AnimeHttpSource() {

    override val name = "AnimeFenix.vip"

    override val baseUrl = "https://ww1.animefenix.vip"

    override val lang = "es"

    override val supportsLatest = true

    private val preferences: SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)
    }

    override fun headersBuilder(): Headers.Builder = super.headersBuilder()
        .add("Referer", "$baseUrl/")

    // ============================== Catalogo ==============================

    override fun popularAnimeRequest(page: Int): Request = GET("$baseUrl/animes?pag=$page", headers)

    override fun popularAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun latestUpdatesRequest(page: Int): Request = GET("$baseUrl/animes?estado=emision&pag=$page", headers)

    override fun latestUpdatesParse(response: Response): AnimesPage = catalogParse(response)

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val url = "$baseUrl/animes".toHttpUrl().newBuilder().apply {
            if (query.isNotBlank()) addQueryParameter("buscar", query.trim())
            filters.filterIsInstance<AnimeFenixVipFilters.UriPartFilter>().forEach { filter ->
                val value = filter.toUriPart()
                if (value.isBlank()) return@forEach
                val key = when (filter) {
                    is AnimeFenixVipFilters.GenreFilter -> "genero"
                    is AnimeFenixVipFilters.TypeFilter -> "tipo"
                    is AnimeFenixVipFilters.StatusFilter -> "estado"
                    is AnimeFenixVipFilters.YearFilter -> "anio"
                    is AnimeFenixVipFilters.OrderFilter -> "orden"
                    else -> return@forEach
                }
                addQueryParameter(key, value)
            }
            addQueryParameter("pag", page.toString())
        }.build()
        return GET(url, headers)
    }

    override fun searchAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun getFilterList(): AnimeFilterList = AnimeFenixVipFilters.FILTER_LIST

    private fun catalogParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val animes = document.select("article.li").mapNotNull { card ->
            val link = card.selectFirst("h3.h a") ?: card.selectFirst("figure a") ?: return@mapNotNull null
            SAnime.create().apply {
                setUrlWithoutDomain(link.attr("abs:href"))
                title = link.text().trim().ifBlank { card.selectFirst("img")?.attr("alt").orEmpty() }
                thumbnail_url = card.selectFirst("img")?.attr("abs:data-src")?.ifBlank { null }
            }
        }
        val current = response.request.url.queryParameter("pag")?.toIntOrNull() ?: 1
        val hasNext = document.select("a[href*=pag=]").any { a ->
            a.attr("href").substringAfter("pag=").substringBefore("&").toIntOrNull() == current + 1
        }
        return AnimesPage(animes, hasNext)
    }

    // ============================== Detalles ==============================

    override fun animeDetailsParse(response: Response): SAnime {
        val document = response.asJsoup()
        return SAnime.create().apply {
            title = document.selectFirst(".info h1")?.text()?.trim().orEmpty()
            description = document.selectFirst(".info .tx")?.text()?.trim()?.ifBlank { null }
            genre = document.select(".info ul.gn a").joinToString { it.text().trim() }.ifBlank { null }
            thumbnail_url = document.selectFirst(".inf-a img")?.attr("abs:data-src")?.ifBlank { null }
            status = when {
                document.selectFirst(".info .ef")?.text()?.contains("emisi", true) == true -> SAnime.ONGOING
                document.selectFirst(".info .ef")?.text()?.contains("finaliz", true) == true -> SAnime.COMPLETED
                else -> SAnime.UNKNOWN
            }
        }
    }

    // ============================== Episodios ==============================

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val slug = document.selectFirst("[data-sl]")?.attr("data-sl").orEmpty()
        val scriptData = document.select("script").joinToString("\n") { it.data() }
        val eps = EPS_REGEX.find(scriptData)?.groupValues?.get(1).orEmpty()
        return EP_ITEM_REGEX.findAll(eps).map { match ->
            val number = match.groupValues[1]
            val code = match.groupValues[2]
            SEpisode.create().apply {
                url = "/ver/$slug-$number" + if (code.isNotEmpty()) "-$code" else ""
                episode_number = number.toFloatOrNull() ?: 0f
                name = "Episodio $number"
            }
        }.distinctBy { it.url }.sortedByDescending { it.episode_number }.toList()
    }

    // ============================== Videos ==============================

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()
        val referer = response.request.url.toString()
        val id = document.selectFirst("ul.opt[data-encrypt]")?.attr("data-encrypt").orEmpty()
        if (id.isBlank()) return emptyList()

        val body = FormBody.Builder().add("acc", "opt").add("i", id).build()
        val ajaxHeaders = headers.newBuilder()
            .set("Referer", referer)
            .set("Origin", baseUrl)
            .set("X-Requested-With", "XMLHttpRequest")
            .build()
        val options = client.newCall(POST("$baseUrl/fnx", ajaxHeaders, body)).execute().use { it.asJsoup() }

        val servers = options.select("li[encrypt]")
            .map { li ->
                val name = li.selectFirst("b")?.text()?.trim().orEmpty().ifBlank { li.attr("title") }
                name to hexToString(li.attr("encrypt"))
            }
            .filter { (_, url) -> url.startsWith("http") }
            .distinctBy { it.second }
            .filterNot { (name, url) ->
                // Byse/Filemoon cambio su API y MixDrop devuelve enlaces invalidos.
                url.contains("bysesukior") || url.contains("byse", true) || name.contains("mixdrop", true) || url.contains("mixdrop") || url.contains("mxdrop")
            }
        Log.d("AnimeFenixFix", "videoListParse servidores=${servers.size}")

        val pool = Executors.newFixedThreadPool(servers.size.coerceIn(1, 8))
        val futures = servers.map { (name, url) -> pool.submit<List<Video>> { videosFrom(name, url) } }
        val deadline = System.currentTimeMillis() + SERVER_TIMEOUT_MS
        val videos = futures.flatMapIndexed { index, future ->
            try {
                future.get((deadline - System.currentTimeMillis()).coerceAtLeast(1L), TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                future.cancel(true)
                Log.e("AnimeFenixFix", "${servers[index].second} timeout")
                emptyList()
            } catch (e: Exception) {
                Log.e("AnimeFenixFix", "${servers[index].second} fallo: ${e.cause ?: e}")
                emptyList()
            }
        }
        pool.shutdownNow()
        return videos.filter { it.videoUrl?.startsWith("http") == true }
    }

    private fun videosFrom(serverName: String, url: String): List<Video> {
        val label = serverName.trim().replaceFirstChar { it.uppercase() }
        val videos = try {
            when {
                url.contains("voe.", true) -> VoeExtractor(client, headers).videosFromUrl(url, prefix = "$label - ")
                url.contains("streamwish", true) || url.contains("wish", true) ->
                    StreamWishExtractor(client, headers).videosFromUrl(url) { "$label - $it" }
                url.contains("filelions", true) || url.contains("vidhide", true) || url.contains("movearnpre", true) ->
                    VidHideExtractor(client, headers).videosFromUrl(url) { "$label - $it" }
                url.contains("luluvdo", true) || url.contains("lulustream", true) ->
                    LuluExtractor(client, headers).videosFromUrl(url, "$label - ")
                url.contains("uqload", true) -> UqloadExtractor(client).videosFromUrl(url, prefix = "$label - ")
                url.contains("dood", true) || url.contains("ds2play", true) || url.contains("playmogo", true) ->
                    DoodExtractor(client).videosFromUrl(url, quality = label)
                else -> emptyList()
            }
        } catch (e: Exception) {
            Log.e("AnimeFenixFix", "$url extractor fallo: $e")
            emptyList()
        }.ifEmpty {
            runCatching { UniversalExtractor(client).videosFromUrl(url, headers, prefix = "$label - ") }
                .getOrDefault(emptyList())
        }
        Log.d("AnimeFenixFix", "$label ($url) -> ${videos.size} videos")
        return videos
    }

    private fun hexToString(hex: String): String = buildString {
        var i = 0
        while (i + 1 < hex.length) {
            hex.substring(i, i + 2).toIntOrNull(16)?.let { append(it.toChar()) }
            i += 2
        }
    }

    override fun List<Video>.sort(): List<Video> {
        val quality = preferences.getString(PREF_QUALITY_KEY, PREF_QUALITY_DEFAULT)!!
        val server = preferences.getString(PREF_SERVER_KEY, PREF_SERVER_DEFAULT)!!
        return sortedWith(
            compareBy<Video>(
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
        private val SERVER_LIST = arrayOf("Voe", "Streamwish", "Vidhide", "Lulustream", "Uqload", "Doodstream")

        private const val PREF_QUALITY_KEY = "preferred_quality"
        private const val PREF_QUALITY_DEFAULT = "1080"
        private val QUALITY_LIST = arrayOf("1080", "720", "480", "360")

        private val QUALITY_REGEX = Regex("""(\d+)p""")
        private val EPS_REGEX = Regex("""var\s+eps\s*=\s*(\[.*?\]\s*)\s*;""", RegexOption.DOT_MATCHES_ALL)
        private val EP_ITEM_REGEX = Regex("""\[\s*"([^"]*)"\s*,\s*"([^"]*)"\s*]""")
    }
}
