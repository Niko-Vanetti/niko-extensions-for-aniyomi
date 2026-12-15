package eu.kanade.tachiyomi.animeextension.es.mhdflix

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory

class MhdFlixFactory : AnimeSourceFactory {
    override fun createSources(): List<AnimeSource> = listOf(MhdFlix())
}
