# Panduan Instalasi & Build APK

## Prasyarat
- **Android Studio** (versi terbaru yang mendukung AGP 8.7.x / Kotlin 2.0.21)
- **JDK 17**
- **Android SDK Platform 35** (`compileSdk = 35`, `minSdk = 26`)

> Catatan: Versi library pada `gradle/libs.versions.toml` disusun pada baseline kompatibel AGP 8.7.3 / Kotlin 2.0.21 / Compose BOM 2024.12.01 dan **belum disinkronkan terhadap mirror Maven live** saat paket ini dibuat. Jika Android Studio menyarankan pembaruan patch kecil saat Gradle Sync, terima pembaruan yang sesuai dengan SDK lokal Anda.

## Opsi 1 — Build Lokal via Android Studio
1. Ekstrak `UniversalMediaDownloader-Android.zip`.
2. Buka Android Studio → **Open** → pilih folder `UniversalMediaDownloader`.
3. Tunggu Gradle mengunduh dependensi dan menyelesaikan Sync (Android Studio otomatis menghasilkan `gradle-wrapper.jar` jika dibutuhkan).
4. Jalankan unit test:
   ```bash
   ./gradlew testDebugUnitTest
   ```
5. Build APK Debug:
   ```bash
   ./gradlew assembleDebug
   ```
   Output: `app/build/outputs/apk/debug/app-debug.apk`.

## Opsi 2 — Build APK Release Bertanda Tangan (Signed)
1. Buat keystore release Anda sendiri (simpan dengan aman, jangan commit ke Git):
   ```bash
   keytool -genkey -v -keystore umd-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias umd
   ```
2. Buat file `local.signing.properties` di root proyek:
   ```properties
   storeFile=../umd-release.jks
   storePassword=PASSWORD_KEYSTORE_ANDA
   keyAlias=umd
   keyPassword=PASSWORD_KEY_ANDA
   ```
3. Jalankan:
   ```bash
   ./gradlew assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`.

## Opsi 3 — Build Otomatis di Cloud (GitHub Actions)
1. Upload isi folder `UniversalMediaDownloader/` ke repositori GitHub pribadi/publik.
2. Pastikan file `.github/workflows/build-apk.yml` ikut terunggah.
3. Buka tab **Actions** → pilih workflow **Build Android APK** → klik **Run workflow** (atau lakukan push ke branch `main`).
4. Setelah selesai, unduh artifact **`UniversalMediaDownloader-debug-apk`** langsung dari browser ponsel atau PC Anda.

## Mengaktifkan FFmpeg Transcoding Opsional
Secara default aplikasi memakai **Android MediaMuxer (Copy Mode)** tanpa re-encoding. Untuk mengaktifkan konversi penuh (mis. M4A/WEBM → MP3 320 kbps, resize 4K → 1080p, transcode H.265/AV1):
1. Siapkan AAR FFmpeg Android yang terpelihara (fork aktif FFmpegKit atau build NDK FFmpeg sendiri).
2. Letakkan file `.aar` di `app/libs/` lalu aktifkan baris `implementation(fileTree(...))` di `app/build.gradle.kts`.
3. Ganti nama `app/src/main/java/com/umd/app/data/media/FfmpegKitAdapter.kt.template` menjadi `FfmpegKitAdapter.kt` dan sesuaikan nama package/import dengan AAR yang digunakan.
4. Di `di/AppContainer.kt`, ubah `val ffmpegEngine: FfmpegEngine = UnavailableFfmpegEngine()` menjadi `FfmpegKitAdapter()`.
