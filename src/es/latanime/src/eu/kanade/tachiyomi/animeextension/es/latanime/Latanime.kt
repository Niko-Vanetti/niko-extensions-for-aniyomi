package eu.kanade.tachiyomi.animeextension.es.latanime

import android.app.Application
import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import androidx.preference.ListPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.animeextension.es.latanime.extractors.MediaFireExtractor
import eu.kanade.tachiyomi.animeextension.es.latanime.extractors.acceptsVideoRange
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import eu.kanade.tachiyomi.lib.doodextractor.DoodExtractor
import eu.kanade.tachiyomi.lib.downloadutils.withDownloadReconnect
import eu.kanade.tachiyomi.lib.filemoonextractor.FilemoonExtractor
import eu.kanade.tachiyomi.lib.mp4uploadextractor.Mp4uploadExtractor
import eu.kanade.tachiyomi.lib.okruextractor.OkruExtractor
import eu.kanade.tachiyomi.lib.pixeldrainextractor.PixelDrainExtractor
import eu.kanade.tachiyomi.lib.streamwishextractor.StreamWishExtractor
import eu.kanade.tachiyomi.lib.universalextractor.UniversalExtractor
import eu.kanade.tachiyomi.lib.uqloadextractor.UqloadExtractor
import eu.kanade.tachiyomi.lib.vidguardextractor.VidGuardExtractor
import eu.kanade.tachiyomi.lib.voeextractor.VoeExtractor
import eu.kanade.tachiyomi.lib.youruploadextractor.YourUploadExtractor
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.util.asJsoup
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.Response
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class Latanime : ConfigurableAnimeSource, ParsedAnimeHttpSource() {

    override val name = "Latanime"

    override val baseUrl = "https://latanime.org"

    override val lang = "es"

    override val supportsLatest = false

    private val preferences: SharedPreferences by lazy {
        Injekt.get<Application>().getSharedPreferences("source_$id", 0x0000)
    }

    // ============================== Popular ===============================

    override fun popularAnimeSelector(): String = "a[href*=/anime/]"

    override fun popularAnimeRequest(page: Int): Request {
        return GET("$baseUrl/emision?p=$page")
    }

    override fun popularAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun popularAnimeFromElement(element: Element): SAnime =
        checkNotNull(catalogEntry(element))

    private fun catalogParse(response: Response): AnimesPage {
        val document = response.asJsoup()
        val entries = document.select(popularAnimeSelector())
            .mapNotNull(::catalogEntry)
            .groupBy(SAnime::url)
            .values.map { matches -> matches.firstOrNull { !it.thumbnail_url.isNullOrBlank() } ?: matches.first() }
        return AnimesPage(entries, document.selectFirst(popularAnimeNextPageSelector()) != null)
    }

    private fun catalogEntry(link: Element): SAnime? {
        val url = link.absUrl("href").toHttpUrlOrNull() ?: return null
        if (url.host.removePrefix("www.") != "latanime.org" || url.pathSegments.firstOrNull() != "anime") return null
        val image = link.selectFirst("img")
        val title = sequenceOf(
            link.selectFirst("h2, h3, h4")?.text(),
            link.parent()?.selectFirst("div.seriedetails > h3")?.text(),
            image?.attr("alt"),
            link.attr("title"),
            link.ownText(),
        ).firstOrNull { !it.isNullOrBlank() }?.trim() ?: return null
        return SAnime.create().apply {
            setUrlWithoutDomain(url.encodedPath)
            this.title = title
            thumbnail_url = image?.absUrl("src")?.ifBlank { image.absUrl("data-src") }?.takeIf(String::isNotBlank)
        }
    }

    override fun popularAnimeNextPageSelector(): String = "ul.pagination > li.active ~ li:has(a)"

    // =============================== Latest ===============================

    override fun latestUpdatesNextPageSelector(): String = throw UnsupportedOperationException()

    override fun latestUpdatesFromElement(element: Element): SAnime = throw UnsupportedOperationException()

    override fun latestUpdatesRequest(page: Int): Request = throw UnsupportedOperationException()

    override fun latestUpdatesSelector(): String = throw UnsupportedOperationException()

    // =============================== Search ===============================

    override fun searchAnimeSelector(): String = popularAnimeSelector()

    override fun searchAnimeParse(response: Response): AnimesPage = catalogParse(response)

    override fun searchAnimeFromElement(element: Element): SAnime = popularAnimeFromElement(element)

    override fun searchAnimeNextPageSelector(): String = popularAnimeNextPageSelector()

    override fun searchAnimeRequest(page: Int, query: String, filters: AnimeFilterList): Request {
        val url = if (query.isNotBlank()) {
            "$baseUrl/buscar".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
        } else {
            "$baseUrl/animes".toHttpUrl().newBuilder()
                .addQueryParameter("fecha", filters.filterIsInstance<YearFilter>().firstOrNull()?.toUriPart() ?: "false")
                .addQueryParameter("genero", filters.filterIsInstance<GenreFilter>().firstOrNull()?.toUriPart() ?: "false")
                .addQueryParameter("letra", filters.filterIsInstance<LetterFilter>().firstOrNull()?.toUriPart() ?: "false")
        }
        return GET(url.addQueryParameter("p", page.toString()).build().toString())
    }

    // ============================== Filters ===============================

    override fun getFilterList(): AnimeFilterList = AnimeFilterList(
        AnimeFilter.Header("La busqueda por texto ignora el filtro"),
        YearFilter(),
        GenreFilter(),
        LetterFilter(),
    )

    private class YearFilter : UriPartFilter(
        "Año",
        arrayOf(
            Pair("Seleccionar", "false"),
            Pair("2025", "2025"),
            Pair("2024", "2024"),
            Pair("2023", "2023"),
            Pair("2022", "2022"),
            Pair("2021", "2021"),
            Pair("2020", "2020"),
            Pair("2019", "2019"),
            Pair("2018", "2018"),
            Pair("2017", "2017"),
            Pair("2016", "2016"),
            Pair("2015", "2015"),
            Pair("2014", "2014"),
            Pair("2013", "2013"),
            Pair("2012", "2012"),
            Pair("2011", "2011"),
            Pair("2010", "2010"),
            Pair("2009", "2009"),
            Pair("2008", "2008"),
            Pair("2007", "2007"),
            Pair("2006", "2006"),
            Pair("2005", "2005"),
            Pair("2004", "2004"),
            Pair("2003", "2003"),
            Pair("2002", "2002"),
            Pair("2001", "2001"),
            Pair("2000", "2000"),
            Pair("1999", "1999"),
            Pair("1998", "1998"),
            Pair("1997", "1997"),
            Pair("1996", "1996"),
            Pair("1995", "1995"),
            Pair("1994", "1994"),
            Pair("1993", "1993"),
            Pair("1992", "1992"),
            Pair("1991", "1991"),
            Pair("1990", "1990"),
            Pair("1989", "1989"),
            Pair("1988", "1988"),
            Pair("1987", "1987"),
            Pair("1986", "1986"),
            Pair("1985", "1985"),
            Pair("1984", "1984"),
            Pair("1983", "1983"),
            Pair("1982", "1982"),
        ),
    )

    private class GenreFilter : UriPartFilter(
        "Genéros",
        arrayOf(
            Pair("Seleccionar", "false"),
            Pair("Acción", "accion"),
            Pair("Aventura", "aventura"),
            Pair("Carreras", "carreras"),
            Pair("Ciencia Ficción", "ciencia-ficcion"),
            Pair("Comedia", "comedia"),
            Pair("Cyberpunk", "cyberpunk"),
            Pair("Deportes", "deportes"),
            Pair("Drama", "drama"),
            Pair("Ecchi", "ecchi"),
            Pair("Escolares", "escolares"),
            Pair("Fantasía", "fantasia"),
            Pair("Gore", "gore"),
            Pair("Harem", "harem"),
            Pair("Horror", "horror"),
            Pair("Josei", "josei"),
            Pair("Lucha", "lucha"),
            Pair("Magia", "magia"),
            Pair("Mecha", "mecha"),
            Pair("Militar", "militar"),
            Pair("Misterio", "misterio"),
            Pair("Música", "musica"),
            Pair("Parodias", "parodias"),
            Pair("Psicológico", "psicologico"),
            Pair("Recuerdos de la vida", "recuerdos-de-la-vida"),
            Pair("Seinen", "seinen"),
            Pair("Shojo", "shojo"),
            Pair("Shonen", "shonen"),
            Pair("Sobrenatural", "sobrenatural"),
            Pair("Vampiros", "vampiros"),
            Pair("Yaoi", "yaoi"),
            Pair("Yuri", "yuri"),
            Pair("Latino", "latino"),
            Pair("Espacial", "espacial"),
            Pair("Histórico", "historico"),
            Pair("Samurai", "samurai"),
            Pair("Artes Marciales", "artes-marciales"),
            Pair("Demonios", "demonios"),
            Pair("Romance", "romance"),
            Pair("Dementia", "dementia"),
            Pair("Policía", "policia"),
            Pair("Castellano", "castellano"),
            Pair("Historia paralela", "historia-paralela"),
            Pair("Aenime", "aenime"),
            Pair("Donghua", "donghua"),
            Pair("Blu-ray", "blu-ray"),
            Pair("Monogatari", "monogatari"),
        ),
    )

    private class LetterFilter : UriPartFilter(
        "Letra",
        arrayOf(
            Pair("Seleccionar", "false"),
            Pair("0-9", "09"),
            Pair("A", "A"),
            Pair("B", "B"),
            Pair("C", "C"),
            Pair("D", "D"),
            Pair("E", "E"),
            Pair("F", "F"),
            Pair("G", "G"),
            Pair("H", "H"),
            Pair("I", "I"),
            Pair("J", "J"),
            Pair("K", "K"),
            Pair("L", "L"),
            Pair("M", "M"),
            Pair("N", "N"),
            Pair("O", "O"),
            Pair("P", "P"),
            Pair("Q", "Q"),
            Pair("R", "R"),
            Pair("S", "S"),
            Pair("T", "T"),
            Pair("U", "U"),
            Pair("V", "V"),
            Pair("W", "W"),
            Pair("X", "X"),
            Pair("Y", "Y"),
            Pair("Z", "Z"),
        ),
    )

    private open class UriPartFilter(displayName: String, val vals: Array<Pair<String, String>>) :
        AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
        fun toUriPart() = vals[state].second
    }

    // =========================== Anime Details ============================

    override fun animeDetailsParse(document: Document): SAnime {
        val title = (document.selectFirst("h1.h2") ?: document.selectFirst("div.row > div > h2"))
            ?.text()?.takeIf(String::isNotBlank)
            ?: throw IOException("LatAnime no devolvió una ficha válida de la serie.")
        val anime = SAnime.create()
        anime.title = title
        // A saved library entry can be missing the image from the catalog.
        val info = document.selectFirst("h1.h2, div.row > div > h2")?.closest("div.row")
        val poster = info?.selectFirst("img[src*=/portada], img[data-src*=/portada], img.img-fluid, img")
        anime.thumbnail_url = sequenceOf(
            poster?.absUrl("data-src"),
            poster?.absUrl("src"),
            document.selectFirst("meta[property=og:image]")?.absUrl("content"),
            document.selectFirst("meta[name=twitter:image]")?.absUrl("content"),
        ).filterNotNull().firstOrNull { candidate ->
            val url = candidate.toHttpUrlOrNull()
            url != null && url.isHttps && !url.encodedPath.contains("placeholder", ignoreCase = true)
        }
        anime.genre = document.select("a[href*=/genero/]:has(.btn)").eachText()
            .distinct()
            .joinToString(separator = ", ").takeIf(String::isNotBlank)
        anime.description = document.selectFirst("div.row > div > p.my-2")?.text()?.takeIf(String::isNotBlank)
            ?: document.selectFirst("h2:matchesOwn((?i)^sinopsis$) + p")?.text()?.takeIf(String::isNotBlank)
        return anime
    }

    // ============================== Episodes ==============================

    override fun episodeListParse(response: Response): List<SEpisode> {
        val document = response.asJsoup()
        val seriesSlug = response.request.url.encodedPath.trimEnd('/').substringAfterLast('/')
        val episodePrefix = "/ver/$seriesSlug-episodio-"
        return document.select(episodeListSelector())
            .filter { element ->
                val url = element.absUrl("href").toHttpUrlOrNull()
                url != null && url.host == response.request.url.host &&
                    url.encodedPath.startsWith(episodePrefix)
            }
            .map(::episodeFromElement)
            .distinctBy(SEpisode::url)
            .sortedByDescending(SEpisode::episode_number)
    }

    override fun episodeListSelector() = "a[href*=/ver/]"

    override fun episodeFromElement(element: Element): SEpisode {
        val episode = SEpisode.create()
        val path = element.absUrl("href").toHttpUrl().encodedPath
        val number = path.trimEnd('/').substringAfterLast("-episodio-")
        episode.episode_number = number.toFloatOrNull() ?: 0F
        episode.name = "Capitulo $number"
        episode.setUrlWithoutDomain(path)
        return episode
    }

    /*--------------------------------Video extractors------------------------------------*/
    private val okruExtractor by lazy { OkruExtractor(client) }
    private val mp4uploadExtractor by lazy { Mp4uploadExtractor(client) }
    private val voeExtractor by lazy { VoeExtractor(client, headers) }
    private val uqloadExtractor by lazy { UqloadExtractor(client) }
    private val doodExtractor by lazy { DoodExtractor(client) }
    private val yourUploadExtractor by lazy { YourUploadExtractor(client) }
    private val filemoonExtractor by lazy { FilemoonExtractor(client) }
    private val streamWishExtractor by lazy { StreamWishExtractor(client, headers) }
    private val vidGuardExtractor by lazy { VidGuardExtractor(client) }
    private val universalExtractor by lazy { UniversalExtractor(client) }
    private val pixelDrainExtractor by lazy { PixelDrainExtractor(client) }
    private val mediaFireExtractor by lazy { MediaFireExtractor(client, headers) }

    // ============================ Video Links =============================

    override fun videoListParse(response: Response): List<Video> {
        val document = response.asJsoup()

        // Reproductores (base64 en data-player) + enlaces de "Descargar capitulo" (MediaFire, etc.)
        val players = document.select(videoListSelector()).mapNotNull { el ->
            val url = runCatching { String(Base64.decode(el.attr("data-player"), Base64.DEFAULT)) }.getOrNull()
            url?.takeIf(String::isNotBlank)?.let { el.ownText().trim() to it }
        }
        val downloads = document.select("a.direct-link").mapNotNull { el ->
            val url = el.attr("href").trim().takeIf { it.startsWith("http") } ?: return@mapNotNull null
            "Descarga ${el.text().trim()}" to url
        }
        // El filtro de hosts descartados debe aplicar a ambas listas
        val servers = (players + downloads).filterNot { (title, url) ->
            val t = title.lowercase()
            val u = url.lowercase()
            unsupportedHosts.any { it in u || it in t }
        }
        Log.d("LatanimeFix", "videoListParse ${response.request.url} code=${response.code} servidores=${servers.size}")

        // Cada servidor corre en su propio hilo con tiempo limite global: uno colgado
        // (p. ej. esperando Cloudflare) no puede bloquear ni vaciar la lista completa.
        val executor = Executors.newFixedThreadPool(servers.size.coerceIn(1, 10))
        try {
            val tasks = servers.map { (title, url) ->
                Triple(title, url, executor.submit(Callable { extractVideos(title, url) }))
            }
            val deadline = System.currentTimeMillis() + SERVER_TIMEOUT_MS
            return tasks.flatMap { (title, url, future) ->
                try {
                    val remaining = (deadline - System.currentTimeMillis()).coerceAtLeast(1)
                    future.get(remaining, TimeUnit.MILLISECONDS)
                        // Descarta URLs rotas (p. ej. "https:MDCore.30=" de un extractor mal desofuscado)
                        .filter { it.videoUrl?.startsWith("http://") == true || it.videoUrl?.startsWith("https://") == true }
                        .map(Video::withDownloadReconnect)
                        .also { Log.d("LatanimeFix", "$title ($url) -> ${it.size} videos") }
                } catch (e: TimeoutException) {
                    future.cancel(true)
                    Log.e("LatanimeFix", "$title ($url) timeout")
                    emptyList()
                } catch (e: Exception) {
                    Log.e("LatanimeFix", "$title ($url) fallo: ${e.cause ?: e}")
                    emptyList()
                }
            }
        } finally {
            executor.shutdownNow()
        }
    }

    private fun extractVideos(serverTitle: String, url: String): List<Video> {
        val prefix = "$serverTitle - "
        val lowerUrl = url.lowercase()
        val lowerTitle = serverTitle.lowercase()
        val matched = conventions.firstOrNull { (_, names) ->
            names.any { it.lowercase() in lowerUrl || it.lowercase() in lowerTitle }
        }?.first
        return when (matched) {
            "mediafire" -> mediaFireExtractor.videosFromUrl(url, prefix)
            "pixeldrain" -> pixelDrainExtractor.videosFromUrl(url, prefix)
                .filter { it.videoUrl?.let { videoUrl -> client.acceptsVideoRange(videoUrl) } == true }
            "voe" -> voeExtractor.videosFromUrl(url, "$prefix ")
            "okru" -> okruExtractor.videosFromUrl(url, prefix)
            "filemoon" -> filemoonExtractor.videosFromUrl(url, prefix = "$prefix Filemoon:")
            "mp4upload" -> mp4uploadExtractor.videosFromUrl(url, headers, prefix = "$prefix ")
            "uqload" -> uqloadExtractor.videosFromUrl(url, prefix)
            "doodstream" -> doodExtractor.videosFromUrl(url, "$prefix DoodStream")
            "yourupload" -> yourUploadExtractor.videoFromUrl(url, headers = headers, prefix = "$prefix ")
            "streamwish" -> streamWishExtractor.videosFromUrl(url, videoNameGen = { "$prefix StreamWish:$it" })
            "vidguard" -> vidGuardExtractor.videosFromUrl(url, prefix = "$prefix ")
            else -> universalExtractor.videosFromUrl(url, headers, prefix = "$prefix ")
        }
    }

    private companion object {
        const val SERVER_TIMEOUT_MS = 25_000L
    }

    // Hosts descartados: no se pueden usar o fallan siempre.
    // - mega: archivos cifrados, Aniyomi no los reproduce sin proxy de descifrado
    // - gofile: API protegida con token generado por JS ofuscado
    // - savefiles / streamhls: la pagina del embed es una cascara sin stream
    // - byse: la API de reproduccion cambio de formato y dominio
    // - mixdrop: el extractor devuelve URLs invalidas
    // - hexload / 1cloudfile: 0 videos en todos los episodios y ~10 s de espera por intento
    private val unsupportedHosts = listOf(
        "mega.nz", "mega.io", "gofile", "savefile", "streamhls",
        "byse", "mixdrop", "mxdrop", "hexload", "1cloudfile",
    )

    private val conventions = listOf(
        "mediafire" to listOf("mediafire"),
        "pixeldrain" to listOf("pixeldrain", "pixel"),
        "voe" to listOf("voe", "tubelessceliolymph", "simpulumlamerop", "urochsunloath", "nathanfromsubject", "yip.", "metagnathtuggers", "donaldlineelse"),
        "okru" to listOf("ok.ru", "okru"),
        "filemoon" to listOf("filemoon", "moonplayer", "moviesm4u", "files.im"),
        "mp4upload" to listOf("mp4upload", "mp4"),
        "uqload" to listOf("uqload"),
        "doodstream" to listOf("doodstream", "playmogo", "dsvplay", "dood.", "ds2play", "doods.", "ds2play", "ds2video", "dooood", "d000d", "d0000d"),
        "yourupload" to listOf("yourupload", "upload"),
        "streamwish" to listOf("wishembed", "streamwish", "strwish", "wish", "Kswplayer", "Swhoi", "Multimovies", "Uqloads", "neko-stream", "swdyu", "iplayerhls", "streamgg"),
        "vidguard" to listOf("vembed", "guard", "listeamed", "bembed", "vgfplay", "bembed"),
    )

    override fun videoListSelector() = "li#play-video > a.play-video"

    override fun videoFromElement(element: Element) = throw UnsupportedOperationException()

    override fun videoUrlParse(document: Document) = throw UnsupportedOperationException()

    // ============================= Utilities ==============================

    // Velocidad medida de descarga: MediaFire ~9 MB/s, DoodStream ~1.3 MB/s, Voe MP4 limitado
    // por el servidor a ~350 kB/s. El primer video de la lista es el que usa el descargador.
    private fun speedRank(video: Video): Int {
        val q = video.quality.lowercase()
        return when {
            "mediafire" in q -> 0
            "pixeldrain" in q -> 1
            "dood" in q -> 1
            "voe" in q && "mp4" !in q -> 2
            "mp4upload" in q -> 4
            "voe" in q -> 5
            else -> 3
        }
    }

    override fun List<Video>.sort(): List<Video> {
        val quality = preferences.getString("preferred_quality", "1080")!!

        return this.sortedWith(
            compareBy<Video> { speedRank(it) }.thenByDescending { it.quality.contains(quality) },
        )
    }

    override fun setupPreferenceScreen(screen: PreferenceScreen) {
        val videoQualityPref = ListPreference(screen.context).apply {
            key = "preferred_quality"
            title = "Preferred quality"
            entries = arrayOf("1080p", "720p", "480p", "360p", "240p")
            entryValues = arrayOf("1080", "720", "480", "360", "240")
            setDefaultValue("1080")
            summary = "%s"

            setOnPreferenceChangeListener { _, newValue ->
                val selected = newValue as String
                val index = findIndexOfValue(selected)
                val entry = entryValues[index] as String
                preferences.edit().putString(key, entry).commit()
            }
        }
        screen.addPreference(videoQualityPref)
    }
}
