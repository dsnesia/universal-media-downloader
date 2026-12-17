package com.umd.app.domain.provider

class SourceProviderRegistry(
    private val providers: List<SourceProvider>
) {
    fun listProviders(): List<SourceProvider> = providers

    fun findProvider(url: String): SourceProvider? =
        providers.firstOrNull { it.canHandle(url) }

    fun findPlaylistProvider(url: String): SourceProvider? =
        providers.firstOrNull { it.supportsPlaylists && it.canHandle(url) }
}
