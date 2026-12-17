package com.umd.app.di

import android.content.Context
import com.umd.app.core.security.SafeRedirectInterceptor
import com.umd.app.core.storage.MediaStoreSaver
import com.umd.app.core.storage.StorageInfoProvider
import com.umd.app.core.util.NetworkMonitor
import com.umd.app.data.local.UmdDatabase
import com.umd.app.data.media.FfmpegEngine
import com.umd.app.data.media.NativeMediaMuxerProcessor
import com.umd.app.data.media.UnavailableFfmpegEngine
import com.umd.app.data.preferences.SettingsDataStore
import com.umd.app.data.provider.DirectMediaSourceProvider
import com.umd.app.data.provider.PlaylistManifestSourceProvider
import com.umd.app.data.provider.WikimediaCommonsSourceProvider
import com.umd.app.data.repository.DownloadRepositoryImpl
import com.umd.app.data.repository.LibraryRepositoryImpl
import com.umd.app.data.repository.MediaAnalysisRepositoryImpl
import com.umd.app.data.repository.PlaylistHistoryRepositoryImpl
import com.umd.app.data.worker.BatchDownloadScheduler
import com.umd.app.domain.media.MediaProcessor
import com.umd.app.domain.provider.SourceProviderRegistry
import com.umd.app.domain.repository.DownloadRepository
import com.umd.app.domain.repository.LibraryRepository
import com.umd.app.domain.repository.MediaAnalysisRepository
import com.umd.app.domain.repository.PlaylistHistoryRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(SafeRedirectInterceptor(maxRedirects = 5))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val database: UmdDatabase = UmdDatabase.getInstance(context)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(context)
    val storageInfoProvider: StorageInfoProvider = StorageInfoProvider(context)
    val mediaStoreSaver: MediaStoreSaver = MediaStoreSaver(context)
    val networkMonitor: NetworkMonitor = NetworkMonitor(context)

    val ffmpegEngine: FfmpegEngine = UnavailableFfmpegEngine()
    val mediaProcessor: MediaProcessor = NativeMediaMuxerProcessor(ffmpegEngine)

    private val directProvider = DirectMediaSourceProvider(okHttpClient)
    private val playlistProvider = PlaylistManifestSourceProvider(okHttpClient, directProvider)
    private val wikimediaProvider = WikimediaCommonsSourceProvider(okHttpClient)

    val sourceProviderRegistry: SourceProviderRegistry = SourceProviderRegistry(
        providers = listOf(playlistProvider, wikimediaProvider, directProvider)
    )

    val batchDownloadScheduler: BatchDownloadScheduler = BatchDownloadScheduler(
        context = context,
        downloadDao = database.downloadDao(),
        settingsStore = settingsDataStore
    )

    val mediaAnalysisRepository: MediaAnalysisRepository = MediaAnalysisRepositoryImpl(sourceProviderRegistry)
    val playlistHistoryRepository: PlaylistHistoryRepository = PlaylistHistoryRepositoryImpl(
        historyDao = database.playlistHistoryDao(),
        downloadDao = database.downloadDao()
    )
    val downloadRepository: DownloadRepository = DownloadRepositoryImpl(
        downloadDao = database.downloadDao(),
        historyDao = database.playlistHistoryDao(),
        scheduler = batchDownloadScheduler
    )
    val libraryRepository: LibraryRepository = LibraryRepositoryImpl(context)
}
