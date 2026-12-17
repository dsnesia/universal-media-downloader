# Universal Media Downloader (Android)

Proyek Android Studio berbasis **Kotlin + Jetpack Compose (Material 3)** dengan arsitektur **MVVM + Clean Architecture (Domain / Data / Core / UI)** untuk menganalisis, mengunduh, mengelola antrean batch/playlist, dan memutar file media dari sumber terbuka/langsung yang sah (tanpa melewati DRM, login, atau paywall).

> **Catatan Kejujuran Teknis:** Repositori ini adalah **source code proyek Android Studio siap build**, bukan binary `.apk` hasil kompilasi. Untuk menghasilkan `.apk` secara lokal maupun di cloud (tanpa perlu PC berspesifikasi tinggi), ikuti `docs/INSTALLATION.md` atau gunakan workflow GitHub Actions di `.github/workflows/build-apk.yml`.

## Ringkasan Fitur yang Diimplementasikan
- **Single & Playlist/Batch Mode**: Input satu URL media langsung, URL manifest playlist (`.m3u`, `.m3u8` non-DRM, `.rss`/`.xml` enclosure, `.json`), halaman `File:` Wikimedia Commons, atau daftar multi-baris URL.
- **Anti-Upscaling & Transparansi Kualitas**: `QualityResolver` memfilter pilihan resolusi/bitrate hanya sampai batas sumber dan menampilkan notifikasi fallback jujur.
- **Download Engine Real (`WorkManager` + `OkHttp` + `Room`)**: Streaming chunk 64 KB ke file sementara `.part`, resume via HTTP `Range` (`206 Partial Content`), batas unduhan bersamaan (1–4) berbasis slot aktif Room, kecepatan & ETA real-time, retry gagal, isolasi error item playlist, pause/resume/cancel/skip, dan notifikasi progres Foreground Service (`dataSync`).
- **Riwayat Playlist & Pengelolaan Folder**: Persistensi Room untuk histori playlist (`Download Again`), penomoran file otomatis (`01 - Judul.mp3`), pencegah duplikat, dan penyimpanan MediaStore (`Music/`, `Movies/`, atau `Downloads/`) yang mendukung Android 8.0–15+ (`minSdk 26`, `targetSdk 35`).
- **Media Processing Jujur**: Penggabungan/copy lossless via Android `MediaExtractor` + `MediaMuxer` dan kontrak pluggable `FfmpegEngine` (tanpa bergantung pada artifact Maven FFmpegKit yang sudah diarsipkan upstream).
- **Library & Pemutar Media3**: Pencarian, kategori (`All Files`, `Videos`, `Music`, `Downloads`), sortir, pemutar built-in Media3 ExoPlayer, Share, Rename, Delete, dan Open Folder.
- **Keamanan SSRF & File**: `UrlValidator` + `SafeRedirectInterceptor` memblokir skema non-HTTP/HTTPS, kredensial URL tertanam, localhost, dan seluruh rentang IP privat/internal/metadata di setiap hop redirect; `FileNameSanitizer` mencegah path traversal.

## Dokumentasi
- `docs/ARCHITECTURE.md` — Struktur modul, alur data, dan catatan teknis Android 14/15.
- `docs/INSTALLATION.md` — Cara build APK (Android Studio, CLI, GitHub Actions) dan cara menautkan FFmpeg Android.
- `docs/SUPPORTED_SOURCES.md` — Daftar sumber yang diimplementasikan vs tidak didukung (dan status pengujian).
- `docs/ADDING_PROVIDER.md` — Panduan menambah `SourceProvider` baru untuk API resmi.
