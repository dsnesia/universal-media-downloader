# Panduan Menambahkan SourceProvider Baru

1. Buat kelas baru di `app/src/main/java/com/umd/app/data/provider/` yang mengimplementasikan `com.umd.app.domain.provider.SourceProvider`:
   ```kotlin
   class MyOfficialApiProvider(private val httpClient: OkHttpClient) : SourceProvider {
       override val providerId = "my_api"
       override val displayName = "My Official API"
       override val supportsPlaylists = false
       override fun canHandle(url: String): Boolean = ...
       override fun validateUrl(url: String): Boolean = ...
       override suspend fun analyzeMedia(url: String): MediaInfo = ...
   }
   ```
2. Pastikan setiap request HTTP menggunakan `httpClient` dari `AppContainer` agar proteksi SSRF (`SafeRedirectInterceptor`) tetap berlaku.
3. Jangan melewati DRM, autentikasi, atau ketentuan layanan platform. Kembalikan `AnalysisStatus.ACCESS_RESTRICTED` atau `AnalysisStatus.UNSUPPORTED` jika akses ditolak.
4. Daftarkan instance provider di `AppContainer.sourceProviderRegistry` (`di/AppContainer.kt`) **sebelum** `DirectMediaSourceProvider` jika menggunakan pola URL khusus.
5. Tambahkan unit test untuk parser/matcher URL di `app/src/test/java/com/umd/app/`.
