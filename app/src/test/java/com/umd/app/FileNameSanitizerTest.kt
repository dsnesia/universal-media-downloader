package com.umd.app

import com.umd.app.core.security.FileNameSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FileNameSanitizerTest {

    @Test
    fun removesPathTraversalAndReservedChars() {
        val result = FileNameSanitizer.sanitizeBaseName("../../secret:video*?.mp4")
        assertFalse(result.contains(".."))
        assertFalse(result.contains("/"))
        assertFalse(result.contains(":"))
        assertFalse(result.contains("*"))
        assertFalse(result.contains("?"))
    }

    @Test
    fun formatsIndexedPlaylistFileName() {
        val name = FileNameSanitizer.buildFileName("{index} - {title}", 3, "Episode Tiga", "mp3")
        assertEquals("03 - Episode Tiga.mp3", name)
    }

    @Test
    fun resolvesDuplicateSuffixes() {
        val existing = setOf("01 - Track.mp3", "01 - Track (1).mp3")
        assertEquals("01 - Track (2).mp3", FileNameSanitizer.resolveUniqueName("01 - Track.mp3", existing))
    }
}
