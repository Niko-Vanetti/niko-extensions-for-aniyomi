package eu.kanade.tachiyomi.animeextension.es.tvanime

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory

class TVAnimeFactory : AnimeSourceFactory {
    override fun createSources(): List<AnimeSource> = listOf(TVAnime())
}
