package com.umd.app

import com.umd.app.data.provider.PlaylistManifestParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistManifestParserTest {

    @Test
    fun parsesUnencryptedM3uPlaylistWithRelativeUrls() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:Podcast Belajar
            #EXTINF:125,Episode Satu
            ep1.mp3
            #EXTINF:300,Episode Dua
            https://cdn.example.com/ep2.mp3
        """.trimIndent()

        val parsed = PlaylistManifestParser.parseM3u(m3u, "https://example.com/feeds/list.m3u")
        assertEquals("Podcast Belajar", parsed.title)
        assertFalseEncrypted(parsed.isEncryptedDrm)
        assertEquals(2, parsed.entries.size)
        assertEquals("https://example.com/feeds/ep1.mp3", parsed.entries[0].url)
        assertEquals(125_000L, parsed.entries[0].durationMs)
    }

    @Test
    fun rejectsEncryptedDrmM3u8() {
        val encrypted = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://example.com/key"
            #EXTINF:10,Segment 1
            seg1.ts
        """.trimIndent()

        val parsed = PlaylistManifestParser.parseM3u(encrypted, "https://example.com/stream.m3u8")
        assertTrue(parsed.isEncryptedDrm)
        assertTrue(parsed.entries.isEmpty())
    }

    private fun assertFalseEncrypted(flag: Boolean) {
        assertTrue(!flag)
    }
}
