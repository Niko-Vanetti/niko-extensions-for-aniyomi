# Extensiones de manga (parches sobre keiyoushi/extensions-source)

Base: https://github.com/keiyoushi/extensions-source (lib 1.6). Parches para que carguen en Aniyomi (lib 1.5):
- ExtensionPlugin.kt: versionName 1.5.x.
- KeiSource.kt: sin comprobaciones de cliente, sin CompressionInterceptor, sin Zstd, puente getMangaDetails/getChapterList.
- core/.../SMangaUpdate.kt: clase de la API 1.6 incluida.
- Json.kt: decodificador permisivo.
- MangaDex: busqueda filtra por idioma, valores por defecto incluyen erotico.
- ZonaTMO: sin SManga.memo.
