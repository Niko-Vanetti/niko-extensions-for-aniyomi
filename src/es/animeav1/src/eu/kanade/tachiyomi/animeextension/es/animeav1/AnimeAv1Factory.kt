package eu.kanade.tachiyomi.animeextension.es.animeav1

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.AnimeSourceFactory

class AnimeAv1Factory : AnimeSourceFactory {
    override fun createSources(): List<AnimeSource> = listOf(AnimeAv1())
}
