# Daftar Sumber Media & Status Pengujian Jujur

## Status Verifikasi End-to-End
**Penting:** Paket source code ini dibuat di lingkungan tanpa Android SDK/emulator dan tanpa akses pengujian jaringan eksternal. Oleh karena itu:
- **Unit Test tertulis (belum dieksekusi Gradle):** `UrlValidatorTest`, `FileNameSanitizerTest`, `QualityResolverTest`, `PlaylistManifestParserTest`.
- **Pengujian end-to-end di perangkat Android:** **Belum dilakukan** (harus diuji setelah build APK pertama).

## Sumber yang Diimplementasikan dalam Kode

| SourceProvider | Format / URL | Playlist / Batch | Catatan & Batasan |
|---|---|---|---|
| `DirectMediaSourceProvider` | File langsung HTTP/HTTPS (`.mp4`, `.m4v`, `.mov`, `.webm`, `.mkv`, `.mp3`, `.m4a`, `.aac`, `.ogg`, `.opus`, `.wav`, `.flac`) | Tidak (bisa lewat multi-line batch) | Memakai probe `HEAD` / `Range`. Menolak HTML, DASH, HTTP 401/403/451. |
| `PlaylistManifestSourceProvider` | Manifest `.m3u` / `.m3u8` (non-terenkripsi), feed `.rss` / `.xml` (`<enclosure>`), manifest `.json` (`{ "title": "...", "items": [{ "title": "...", "url": "..." }] }`) | Ya (maks. 100 item/analisis) | Menolak stream ber-tag `#EXT-X-KEY` (DRM/enkripsi) dengan status `Access Restricted`. |
| `WikimediaCommonsSourceProvider` | Halaman `https://commons.wikimedia.org/wiki/File:...` (API MediaWiki resmi) | Tidak | Mengambil URL langsung audio/video berlisensi terbuka. Memerlukan pengujian jaringan perangkat nyata. |
| Batch Input Multi-Baris | Beberapa URL dipisahkan baris baru (`\n`) | Ya (maks. 100 URL) | Setiap URL divalidasi terpisah melalui registry provider. |

## Sumber yang **TIDAK Didukung**
Aplikasi ini **tidak** mengklaim atau menyertakan extractor/bypass untuk:
- YouTube, Instagram, TikTok, Facebook, X/Twitter, Spotify, Netflix, Disney+, atau platform komersial lain tanpa API resmi yang diizinkan.
- Konten yang dilindungi DRM (Widevine, PlayReady, FairPlay, AES-128 `#EXT-X-KEY`).
- Konten yang memerlukan login, cookie sesi, paywall, atau pembatasan geografis/akses.
