package com.umd.app

import com.umd.app.core.security.UrlValidationResult
import com.umd.app.core.security.UrlValidator
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class UrlValidatorTest {

    @Test
    fun acceptsValidHttpsUrl() {
        val res = UrlValidator.validateSyntax("https://example.com/audio/sample.mp3")
        assertTrue(res is UrlValidationResult.Valid)
    }

    @Test
    fun rejectsNonHttpSchemes() {
        assertTrue(UrlValidator.validateSyntax("file:///etc/passwd") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateSyntax("ftp://example.com/a.mp4") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateSyntax("javascript:alert(1)") is UrlValidationResult.Invalid)
    }

    @Test
    fun rejectsEmbeddedCredentialsAndLocalhost() {
        assertTrue(UrlValidator.validateSyntax("https://user:pass@example.com/a.mp3") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateSyntax("http://localhost:8080/a.mp4") is UrlValidationResult.Invalid)
        assertTrue(UrlValidator.validateSyntax("http://service.local/a.mp4") is UrlValidationResult.Invalid)
    }

    @Test
    fun blocksPrivateAndMetadataIps() {
        assertTrue(UrlValidator.isBlockedAddress(InetAddress.getByName("127.0.0.1")))
        assertTrue(UrlValidator.isBlockedAddress(InetAddress.getByName("10.0.0.5")))
        assertTrue(UrlValidator.isBlockedAddress(InetAddress.getByName("172.16.10.2")))
        assertTrue(UrlValidator.isBlockedAddress(InetAddress.getByName("192.168.1.1")))
        assertTrue(UrlValidator.isBlockedAddress(InetAddress.getByName("169.254.169.254")))
        assertTrue(UrlValidator.isBlockedAddress(InetAddress.getByName("100.64.0.1")))
    }

    @Test
    fun allowsPublicIp() {
        assertTrue(!UrlValidator.isBlockedAddress(InetAddress.getByName("93.184.216.34")))
    }
}
