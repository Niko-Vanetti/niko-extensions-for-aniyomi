package eu.kanade.tachiyomi.animeextension.es.sololatino

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

object SoloLatinoFilters {

    open class UriPartFilter(displayName: String, private val vals: Array<Pair<String, String>>) :
        AnimeFilter.Select<String>(displayName, vals.map { it.first }.toTypedArray()) {
        fun toUriPart() = vals[state].second
    }

    class SectionFilter : UriPartFilter(
        "Sección",
        arrayOf("Series" to "series", "Películas" to "peliculas", "Animes" to "animes", "Doramas" to "doramas"),
    )

    class GenreFilter : UriPartFilter(
        "Género",
        arrayOf(
            "Todos" to "",
            "Acción" to "accion",
            "Animación" to "animacion",
            "Anime" to "anime",
            "Aventura" to "aventura",
            "Bélica" to "belica",
            "Ciencia Ficción" to "ciencia-ficcion",
            "Comedia" to "comedia",
            "Crimen" to "crimen",
            "Documental" to "documental",
            "Drama" to "drama",
            "Familia" to "familia",
            "Fantasía" to "fantasia",
            "Misterio" to "misterio",
            "Romance" to "romance",
            "Suspense" to "suspense",
            "Terror" to "terror",
        ),
    )

    class YearFilter : UriPartFilter(
        "Año",
        arrayOf("Todos" to "") + (2026 downTo 2000).map { it.toString() to it.toString() }.toTypedArray(),
    )

    class SortFilter : UriPartFilter(
        "Ordenar por",
        arrayOf(
            "Más recientes" to "updated",
            "Más populares" to "popular",
            "Mejor nota" to "rating",
            "A-Z" to "az",
        ),
    )

    val FILTER_LIST get() = AnimeFilterList(
        AnimeFilter.Header("La búsqueda por texto ignora los filtros"),
        SectionFilter(),
        GenreFilter(),
        YearFilter(),
        SortFilter(),
    )
}
