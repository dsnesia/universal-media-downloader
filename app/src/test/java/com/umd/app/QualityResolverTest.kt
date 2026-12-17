package com.umd.app

import com.umd.app.domain.media.QualityResolver
import com.umd.app.domain.model.AudioQualityOption
import com.umd.app.domain.model.MediaInfo
import com.umd.app.domain.model.VideoFpsOption
import com.umd.app.domain.model.VideoQualityOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class QualityResolverTest {

    @Test
    fun preventsAudioUpscalingAboveSourceBitrate() {
        val info = MediaInfo(
            url = "https://example.com/a.mp3",
            title = "Audio",
            sourceName = "Direct",
            originalFormat = "MP3",
            mimeType = "audio/mpeg",
            audioBitrateKbps = 128
        )
        val resolved = QualityResolver.resolveAudio(AudioQualityOption.K320, info)
        assertEquals(128, resolved.effectiveBitrateKbps)
        assertNotNull(resolved.fallbackNotice)
        assertFalse(resolved.requiresTranscode)
    }

    @Test
    fun preventsVideoUpscalingAboveSourceResolution() {
        val info = MediaInfo(
            url = "https://example.com/v.mp4",
            title = "Video",
            sourceName = "Direct",
            originalFormat = "MP4",
            originalHeightPx = 720,
            frameRate = 30
        )
        val resolved = QualityResolver.resolveVideo(VideoQualityOption.P2160, VideoFpsOption.FPS_60, info)
        assertEquals(720, resolved.effectiveHeightPx)
        assertEquals(30, resolved.effectiveFps)
        assertNotNull(resolved.fallbackNotice)
    }

    @Test
    fun filtersAvailableOptionsOnlyUpToSource() {
        val info = MediaInfo(
            url = "https://example.com/v.mp4",
            title = "Video",
            sourceName = "Direct",
            originalHeightPx = 1080
        )
        val options = QualityResolver.availableVideoQualities(info)
        assertFalse(options.contains(VideoQualityOption.P2160))
        assertFalse(options.contains(VideoQualityOption.P4320))
    }
}
