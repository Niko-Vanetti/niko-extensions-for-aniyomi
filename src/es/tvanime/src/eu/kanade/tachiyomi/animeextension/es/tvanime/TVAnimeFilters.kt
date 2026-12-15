package eu.kanade.tachiyomi.animeextension.es.tvanime

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

object TVAnimeFilters {

    open class UriPartFilter(displayName: String, private val vals: Array<Pair<String, String>>) :
        AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
        fun toUriPart() = vals[state].second
    }

    class TypeFilter : UriPartFilter(
        "Tipo",
        arrayOf(
            "Todos" to "",
            "TV Anime" to "TV Anime",
            "Película" to "Película",
            "OVA" to "OVA",
            "ONA" to "ONA",
            "Especial" to "Especial",
        ),
    )

    class StatusFilter : UriPartFilter(
        "Estado",
        arrayOf(
            "Todos" to "",
            "En emisión" to "airing",
            "Finalizado" to "finished",
            "Próximamente" to "upcoming",
        ),
    )

    class SortFilter : UriPartFilter(
        "Ordenar por",
        arrayOf(
            "Mejor valorados" to "rating",
            "Más recientes" to "newest",
            "Más antiguos" to "oldest",
            "Nombre" to "title",
        ),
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
            "Deportes" to "deportes",
            "Detectives" to "detectives",
            "Drama" to "drama",
            "Ecchi" to "ecchi",
            "Escolares" to "escolares",
            "Espacial" to "espacial",
            "Fantasía" to "fantasia",
            "Gore" to "gore",
            "Gourmet" to "gourmet",
            "Harem" to "harem",
            "Histórico" to "historico",
            "Infantil" to "infantil",
            "Isekai" to "isekai",
            "Josei" to "josei",
            "Mahou Shoujo" to "mahou-shoujo",
            "Mecha" to "mecha",
            "Militar" to "militar",
            "Misterio" to "misterio",
            "Mitología" to "mitologia",
            "Música" to "musica",
            "Ninjas" to "ninjas",
            "Parodia" to "parodia",
            "Psicológico" to "psicologico",
            "Recuentos de la Vida" to "recuentos-de-la-vida",
            "Romance" to "romance",
            "Samurai" to "samurai",
            "Seinen" to "seinen",
            "Shoujo" to "shoujo",
            "Shoujo Ai" to "shoujo-ai",
            "Shounen" to "shounen",
            "Shounen Ai" to "shounen-ai",
            "Sobrenatural" to "sobrenatural",
            "Superpoderes" to "superpoderes",
            "Suspenso" to "suspenso",
            "Terror" to "terror",
            "Vampiros" to "vampiros",
            "Yaoi" to "yaoi",
            "Yuri" to "yuri",
        ),
    )

    val FILTER_LIST get() = AnimeFilterList(
        AnimeFilter.Header("La búsqueda por texto se combina con los filtros"),
        TypeFilter(),
        StatusFilter(),
        GenreFilter(),
        SortFilter(),
    )
}
