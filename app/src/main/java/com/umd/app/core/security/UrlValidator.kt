package com.umd.app.core.security

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

sealed class UrlValidationResult {
    data class Valid(val normalizedUrl: String, val uri: URI) : UrlValidationResult()
    data class Invalid(val reason: String) : UrlValidationResult()
}

/**
 * Strict URL validator with SSRF mitigation:
 * - Allows only http/https schemes.
 * - Rejects embedded credentials (user:pass@host).
 * - Blocks loopback, private RFC1918, link-local (metadata), multicast, CGNAT, and ULA IP ranges.
 */
object UrlValidator {

    private val allowedSchemes = setOf("http", "https")

    fun validateSyntax(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("URL tidak boleh kosong.")
        }
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return UrlValidationResult.Invalid("Format URL tidak valid.")
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme == null || scheme !in allowedSchemes) {
            return UrlValidationResult.Invalid("Hanya protokol HTTP/HTTPS yang diizinkan.")
        }
        if (uri.rawUserInfo != null) {
            return UrlValidationResult.Invalid("URL dengan kredensial tertanam tidak diizinkan.")
        }
        val host = uri.host?.lowercase()
        if (host.isNullOrBlank()) {
            return UrlValidationResult.Invalid("Host URL tidak ditemukan.")
        }
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) {
            return UrlValidationResult.Invalid("Akses ke host lokal diblokir demi keamanan.")
        }
        return UrlValidationResult.Valid(uri.toASCIIString(), uri)
    }

    /**
     * Must be invoked off the main thread because DNS resolution performs network I/O.
     */
    fun validateWithDnsCheck(rawUrl: String): UrlValidationResult {
        val syntax = validateSyntax(rawUrl)
        if (syntax !is UrlValidationResult.Valid) return syntax
        val host = syntax.uri.host ?: return UrlValidationResult.Invalid("Host URL tidak valid.")

        val addresses = try {
            InetAddress.getAllByName(host)
        } catch (e: Exception) {
            return UrlValidationResult.Invalid("Host tidak dapat diresolusi: $host")
        }

        if (addresses.isEmpty()) {
            return UrlValidationResult.Invalid("Host tidak memiliki alamat IP valid.")
        }

        for (addr in addresses) {
            if (isBlockedAddress(addr)) {
                return UrlValidationResult.Invalid("Alamat tujuan diblokir (jaringan privat/internal).")
            }
        }
        return syntax
    }

    fun isBlockedAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }

        return when (address) {
            is Inet4Address -> {
                val b = address.address.map { it.toInt() and 0xFF }
                val first = b[0]
                val second = b[1]
                first == 0 ||
                    first == 10 ||
                    first == 127 ||
                    (first == 100 && second in 64..127) ||
                    (first == 169 && second == 254) ||
                    (first == 172 && second in 16..31) ||
                    (first == 192 && second == 168) ||
                    first >= 224
            }
            is Inet6Address -> {
                val bytes = address.address
                val first = bytes[0].toInt() and 0xFF
                (first and 0xFE) == 0xFC
            }
            else -> true
        }
    }

    fun extractHost(rawUrl: String): String {
        return try {
            URI(rawUrl.trim()).host?.lowercase() ?: "unknown"
        } catch (_: Exception) {
            "unknown"
        }
    }
}
