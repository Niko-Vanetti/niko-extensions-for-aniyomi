# Niko Extensions (Aniyomi + Mangayomi)

Repositorio unificado de extensiones de **anime** y **manga** en español para **[Aniyomi](https://aniyomi.org/)** (Android, `.apk`) y **[Mangayomi](https://github.com/kodjodevf/mangayomi)** (PC / Android / iOS, `.js`).

---

## 1. Aniyomi (Android — APKs)

En Aniyomi: **Más → Ajustes → Navegar → Repositorios de extensiones** y pega cada enlace en su sección:

- **Anime** (`anime/` — 11 extensiones):
  ```text
  https://raw.githubusercontent.com/Niko-Vanetti/niko-extensions-for-aniyomi/main/anime/index.min.json
  ```
- **Manga** (`manga/` — 5 extensiones):
  ```text
  https://raw.githubusercontent.com/Niko-Vanetti/niko-extensions-for-aniyomi/main/manga/index.min.json
  ```

---

## 2. Mangayomi (PC / Android / iOS — JavaScript)

> ⚠️ Los enlaces de Aniyomi (`.apk`) **no** funcionan en Mangayomi. Usa estos enlaces específicos:

En Mangayomi: **Más → Ajustes → Explorar → Gestionar URLs del repositorio** y pega cada enlace en su sección:

- **Anime** (`mangayomi/anime_index.json` — 11 extensiones):
  ```text
  https://raw.githubusercontent.com/Niko-Vanetti/niko-extensions-for-aniyomi/main/mangayomi/anime_index.json
  ```
- **Manga** (`mangayomi/index.json` — 5 extensiones):
  ```text
  https://raw.githubusercontent.com/Niko-Vanetti/niko-extensions-for-aniyomi/main/mangayomi/index.json
  ```

Después de añadir los enlaces:
1. Ve a **Explorar** (icono de brújula, **no** `Biblioteca`).
2. Entra a **Extensiones** (Anime o Manga), borra el texto del buscador, filtra por **Español** e **instala** las fuentes.
3. Cambia a la pestaña **Fuentes** para buscar anime o manga.

---

## Extensiones incluidas

### Aniyomi — Anime (`anime/`, 11 APKs)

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

### Aniyomi — Manga (`manga/`, 5 APKs)

| Extensión | Versión | Idioma |
| --- | --- | --- |
| MangaDex | `1.5.4` | `all` |
| HeavenManga | `1.5.2` | `es` |
| InManga | `1.5.2` | `es` |
| MangaOni | `1.5.1` | `es` |
| ZonaTMO.org (unoriginal) | `1.5.5` | `es` |

### Mangayomi — Anime (`mangayomi/anime_index.json`, 11 fuentes JS)

| Extensión | Versión | Idioma | Sitio |
| --- | --- | --- | --- |
| Latanime | `0.1.0` | `es` | `latanime.org` |
| AnimeAV1 | `0.1.0` | `es` | `animeav1.com` |
| AnimeFenix.vip | `0.1.0` | `es` | `ww1.animefenix.vip` |
| TVAnime | `0.1.0` | `es` | `tvanime.tv` |
| GnulaHD | `0.1.0` | `es` | `gnulahd.cam` |
| HomeCine | `0.1.0` | `es` | `www3.homecine.to` |
| MetroSeries | `0.1.0` | `es` | `www3.seriesmetro.net` |
| LocoPelis | `0.1.0` | `es` | `www.locopelis.com` |
| MhdFlix | `0.1.0` | `es` | `ww2.mhdflix.com` |
| LaMovie | `0.1.0` | `es` | `lamovie.org` |
| LegionAnime | `0.1.0` | `es` | `legionanime.club` |

### Mangayomi — Manga (`mangayomi/index.json`, 5 fuentes JS)

| Extensión | Versión | Idioma | Sitio |
| --- | --- | --- | --- |
| MangaDex | `0.1.4` | `es` | `mangadex.org` |
| HeavenManga | `0.1.0` | `es` | `heavenmanga.com` |
| InManga | `0.1.0` | `es` | `inmanga.com` |
| MangaOni | `0.1.0` | `es` | `manga-oni.com` |
| ZonaTMO.org (unoriginal) | `0.1.0` | `es` | `zonatmo.org` |

---

## Estructura del repositorio

- **Rama `main`**:
  - `anime/` — APKs e índice de anime para **Aniyomi**.
  - `manga/` — APKs e índice de manga para **Aniyomi**.
  - `mangayomi/` — índices JSON y scripts JavaScript para **Mangayomi** (anime y manga).
- **Rama `source-anime`**: código fuente Kotlin/Gradle de las extensiones de anime de Aniyomi (basado en `Kohi-den/extensions-source`).
- **Rama `source-manga`**: parches de código fuente de las extensiones de manga de Aniyomi lib `1.5` (basado en `keiyoushi/extensions-source`).

## Notas

- Los APK de Aniyomi están firmados con una clave de depuración; la huella SHA-256 está en `anime/repo.json` y `manga/repo.json`.
- Proyecto personal sin afiliación con Aniyomi, Mangayomi ni los sitios consultados.
