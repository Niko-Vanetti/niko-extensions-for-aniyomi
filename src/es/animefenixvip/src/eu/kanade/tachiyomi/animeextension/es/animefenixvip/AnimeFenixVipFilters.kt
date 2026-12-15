package eu.kanade.tachiyomi.animeextension.es.animefenixvip

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

object AnimeFenixVipFilters {

    open class UriPartFilter(displayName: String, private val vals: Array<Pair<String, String>>) :
        AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
        fun toUriPart() = vals[state].second
    }

    class TypeFilter : UriPartFilter(
        "Tipo",
        arrayOf("Todos" to "", "TV" to "tv", "Película" to "pelicula", "Especial" to "especial", "OVA" to "ova"),
    )

    class StatusFilter : UriPartFilter(
        "Estado",
        arrayOf("Todos" to "", "En emisión" to "emision", "Finalizado" to "finalizado", "Próximamente" to "proximamente"),
    )

    class OrderFilter : UriPartFilter(
        "Orden",
        arrayOf("Predeterminado" to "", "Ascendente" to "asc"),
    )

    class YearFilter : UriPartFilter(
        "Año",
        arrayOf("Todos" to "") + (2026 downTo 1990).map { it.toString() to it.toString() }.toTypedArray(),
    )

    class GenreFilter : UriPartFilter(
        "Género",
        arrayOf(
            "Todos" to "",
            "Acción" to "accion",
            "Artes Marciales" to "artes-marciales",
            "Aventura" to "aventura",
            "Carreras" to "carreras",
            "Ciencia Ficción" to "ciencia-ficcion",
            "Comedia" to "comedia",
            "Crimen" to "crimen",
            "Cyberpunk" to "cyberpunk",
            "Demonios" to "demonios",
            "Deportes" to "deportes",
            "Drama" to "drama",
            "Ecchi" to "ecchi",
            "Escolares" to "escolares",
            "Espacial" to "espacial",
            "Fantasía" to "fantasia",
            "Gore" to "gore",
            "Harem" to "harem",
            "Histórico" to "historico",
            "Horror" to "horror",
            "Infantil" to "infantil",
            "Isekai" to "isekai",
            "Josei" to "josei",
            "Magia" to "magia",
            "Mecha" to "mecha",
            "Militar" to "militar",
            "Misterio" to "misterio",
            "Música" to "musica",
            "Ninjas" to "ninjas",
            "Parodia" to "parodia",
            "Policía" to "policia",
            "Psicológico" to "psicologico",
            "Recuentos de la vida" to "recuentos-de-la-vida",
            "Romance" to "romance",
            "Samurai" to "samurai",
            "Seinen" to "seinen",
            "Shoujo" to "shoujo",
            "Shounen" to "shounen",
            "Slice of life" to "slice-of-life",
            "Sobrenatural" to "sobrenatural",
            "Superpoderes" to "superpoderes",
            "Suspenso" to "suspenso",
            "Terror" to "terror",
            "Thriller" to "thriller",
            "Vampiros" to "vampiros",
            "Yaoi" to "yaoi",
            "Yuri" to "yuri",
            "Zombies" to "zombies",
        ),
    )

    val FILTER_LIST get() = AnimeFilterList(
        AnimeFilter.Header("La búsqueda por texto se combina con los filtros"),
        GenreFilter(),
        TypeFilter(),
        StatusFilter(),
        YearFilter(),
        OrderFilter(),
    )
}
