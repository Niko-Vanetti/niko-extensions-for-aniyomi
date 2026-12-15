package eu.kanade.tachiyomi.animeextension.es.gnulahd

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList

object GnulaHDFilters {

    class SectionFilter : AnimeFilter.Select<String>("Sección", SECTIONS.map { it.first }.toTypedArray()) {
        fun toUriPart() = SECTIONS[state].second
    }

    val FILTER_LIST get() = AnimeFilterList(
        AnimeFilter.Header("La búsqueda por texto ignora la sección"),
        SectionFilter(),
    )

    private val SECTIONS = arrayOf(
        "Películas" to "peliculas",
        "Series" to "series",
        "Acción" to "accion",
        "Animación" to "animacion",
        "Artes Marciales" to "artes-marciales",
        "Aventura" to "aventura",
        "Biografía" to "biografia",
        "Ciencia Ficción" to "ciencia-ficcion",
        "Comedia" to "comedia",
        "Crimen" to "crimen",
        "Documental" to "documental",
        "Doramas" to "doramas",
        "Deporte" to "deporte",
        "Drama" to "drama",
        "Familia" to "familia",
        "Fantasía" to "fantasia",
        "Guerra" to "guerra",
        "Histórico" to "historico",
        "Kids" to "kids",
        "Misterio" to "misterio",
        "Musical" to "musical",
        "Romántico" to "romantico",
        "Suspense" to "suspense",
        "Terror" to "terror",
        "Próximos estrenos" to "proximos-estrenos",
    )
}
