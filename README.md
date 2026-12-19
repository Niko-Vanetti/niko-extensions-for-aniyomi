# Niko Extensions for Aniyomi — Código fuente (Manga)

Rama con los parches de código fuente de las extensiones de manga para Aniyomi, basadas en [`keiyoushi/extensions-source`](https://github.com/keiyoushi/extensions-source) (lib `1.6`) y adaptadas para cargar en Aniyomi (lib `1.5`).

## Instalar las extensiones compiladas

Los APKs compilados e índices viven en la rama `main`. En Aniyomi ve a **Más → Ajustes → Navegar → Repositorios de extensiones de manga → Añadir** y pega:

```text
https://raw.githubusercontent.com/Niko-Vanetti/niko-extensions-for-aniyomi/main/manga/index.min.json
```

## Parches aplicados

- `ExtensionPlugin.kt`: `versionName` ajustado a `1.5.x`.
- `KeiSource.kt`: sin comprobaciones de cliente, sin `CompressionInterceptor`, sin Zstd, puente `getMangaDetails`/`getChapterList`.
- `core/.../SMangaUpdate.kt`: clase de la API `1.6` incluida para compatibilidad.
- `Json.kt`: decodificador permisivo.
- **MangaDex**: la búsqueda filtra por idioma y los valores por defecto incluyen contenido erótico.
- **ZonaTMO**: sin `SManga.memo`.
