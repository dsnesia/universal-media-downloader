# Arsitektur Proyek

## Pola Desain
Proyek menerapkan **MVVM + Repository Pattern + Modular SourceProvider** dengan *manual Dependency Injection* (`di/AppContainer.kt`) agar build cepat dan bebas konflik kapt/Hilt.

```
app/src/main/java/com/umd/app/
├── core/
│   ├── security/      # UrlValidator (SSRF), SafeRedirectInterceptor, FileNameSanitizer
│   ├── storage/       # StorageInfoProvider (StatFs), MediaStoreSaver (API 26–35)
│   └── util/          # Formatters, NetworkMonitor
├── domain/
│   ├── model/         # MediaInfo, DownloadTask, PlaylistModels, LibraryItem, AppSettings
│   ├── provider/      # SourceProvider contract & SourceProviderRegistry
│   ├── media/         # MediaProcessor interface & QualityResolver (anti-upscaling)
│   └── repository/    # Interface repository (analisis, download, histori, library, settings)
├── data/
│   ├── local/         # Room UmdDatabase, DownloadDao, PlaylistHistoryDao
│   ├── preferences/   # DataStore Preferences
│   ├── provider/      # DirectMedia, PlaylistManifest (M3U/RSS/JSON), WikimediaCommons
│   ├── media/         # NativeMediaMuxerProcessor, FfmpegEngine, FfmpegKitAdapter template
│   ├── worker/        # DownloadWorker (CoroutineWorker), BatchDownloadScheduler, NotificationHelper
│   └── repository/    # Implementasi repository
├── di/                # AppContainer
└── ui/
    ├── theme/         # Material 3 Dark-first Palette (#0B0D12 / #3B82F6)
    ├── components/    # StatusBadge, SimpleDropdownSelector, InfoKeyValueRow
    ├── navigation/    # Bottom Navigation (Home, Downloads, Library, Settings)
    ├── home/          # Analyzer, Single & Playlist/Batch UI, History
    ├── downloads/     # Batch & Item Queue Monitor
    ├── library/       # MediaStore File Manager + Media3 ExoPlayer Dialog
    └── settings/      # DataStore Settings, Storage Info, Engine Status
```

## Catatan Kritis Platform Android
1. **Scoped Storage (API 29+)**: File hasil unduhan disimpan ke `MediaStore.Audio`, `MediaStore.Video`, atau `MediaStore.Downloads` dengan `IS_PENDING = 1` hingga penulisan tuntas. Untuk Android 8.0–9.0 (API 26–28), tersedia fallback `Environment.getExternalStoragePublicDirectory` + `MediaScannerConnection`.
2. **Izin Rename/Delete di MediaStore**: Pada Android 10/11+, operasi ubah nama/hapus untuk file yang dibuat aplikasi sendiri berjalan langsung; jika file berasal dari sesi/instalasi lain, sistem dapat melempar `RecoverableSecurityException` — perlu ditambahkan IntentSender consent flow (`createWriteRequest`/`createDeleteRequest`) jika ingin mendukung file lintas instalasi.
3. **Foreground Service `dataSync` (Android 14/15)**: `SystemForegroundService` dideklarasikan dengan `foregroundServiceType="dataSync"` di `AndroidManifest.xml`. Perhatikan batas timeout `dataSync` (6 jam per 24 jam pada Android 15+) untuk unduhan batch sangat besar.
4. **FFmpeg Integration**: Upstream `arthenica/ffmpeg-kit` telah diarsipkan pada 2025. Kode ini sengaja tidak menyematkan koordinat Maven yang rusak, melainkan menyediakan `FfmpegEngine` + `NativeMediaMuxerProcessor` (copy stream & remux MP4) + template `FfmpegKitAdapter.kt.template`.
5. **Proteksi SSRF**: `OkHttpClient` menonaktifkan `followRedirects`/`followSslRedirects` bawaan agar `SafeRedirectInterceptor` memvalidasi alamat DNS/IP tujuan pada setiap redirect (maksimal 5 hop).
