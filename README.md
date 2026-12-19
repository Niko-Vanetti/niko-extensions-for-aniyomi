# Niko Extensions for Aniyomi

Repositorio unificado de extensiones de **anime** y **manga** en español para [Aniyomi](https://aniyomi.org/).

## Cómo añadirlo en Aniyomi

Aniyomi separa los repositorios de anime y manga, así que debes añadir cada enlace en su sección correspondiente:

### Extensiones de Anime

En Aniyomi: **Más → Ajustes → Navegar → Repositorios de extensiones de anime → Añadir** y pega:

```text
https://raw.githubusercontent.com/Niko-Vanetti/niko-extensions-for-aniyomi/main/anime/index.min.json
```

### Extensiones de Manga

En Aniyomi: **Más → Ajustes → Navegar → Repositorios de extensiones de manga → Añadir** y pega:

```text
https://raw.githubusercontent.com/Niko-Vanetti/niko-extensions-for-aniyomi/main/manga/index.min.json
```

Después abre la pestaña **Extensiones** (Anime o Manga) e instala las que quieras. La primera vez, Aniyomi te pedirá confiar en la firma del autor.

---

## Extensiones incluidas

### Anime (`anime/`) — 11 extensiones

| Extensión | Versión | Idioma | Sitio |
| --- | --- | --- | --- |
| AnimeAV1 | `14.102` | `es` | `animeav1.com` |
| AnimeFenix.vip | `14.1` | `es` | `ww1.animefenix.vip` |
| GnulaHD | `14.3` | `es` | `gnulahd.cam` |
| HomeCine | `14.101` | `es` | `www3.homecine.to` |
| LaMovie | `14.121` | `es` | `lamovie.org` |
| Latanime | `14.100` | `es` | `latanime.org` |
| LegionAnime | `14.101` | `es` | `legionanime.club` |
| LocoPelis | `14.100` | `es` | `www.locopelis.com` |
| MetroSeries | `14.100` | `es` | `www3.seriesmetro.net` |
| MhdFlix | `14.103` | `es` | `ww2.mhdflix.com` |
| TVAnime | `14.3` | `es` | `tvanime.tv` |

### Manga (`manga/`) — 5 extensiones

| Extensión | Versión | Idioma |
| --- | --- | --- |
| MangaDex | `1.5.4` | `all` |
| HeavenManga | `1.5.2` | `es` |
| InManga | `1.5.2` | `es` |
| MangaOni | `1.5.1` | `es` |
| ZonaTMO.org (unoriginal) | `1.5.5` | `es` |

---

## Estructura del repositorio

- **Rama `main`**: APKs compilados e índices listos para Aniyomi (`anime/` y `manga/`).
- **Rama `source-anime`**: código fuente Kotlin/Gradle de las extensiones de anime reparadas (basado en `Kohi-den/extensions-source`).
- **Rama `source-manga`**: parches de código fuente de las extensiones de manga adaptadas a Aniyomi lib `1.5` (basado en `keiyoushi/extensions-source`).

## Notas

- Los APK están firmados con una clave de depuración; la huella SHA-256 está declarada en `anime/repo.json` y `manga/repo.json`.
- Proyecto personal sin afiliación con Aniyomi ni con los sitios consultados por las extensiones.
