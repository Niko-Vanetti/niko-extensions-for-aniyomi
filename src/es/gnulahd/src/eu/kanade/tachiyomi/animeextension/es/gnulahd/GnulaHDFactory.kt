package eu.kanade.tachiyomi.animeextension.es.gnulahd

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory

class GnulaHDFactory : AnimeSourceFactory {
    override fun createSources(): List<AnimeSource> = listOf(GnulaHD())
}
