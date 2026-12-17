package com.umd.app.core.security

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Prevents SSRF via HTTP 3xx redirects by validating every resolved target URL and IP.
 */
class SafeRedirectInterceptor(
    private val maxRedirects: Int = 5
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        var request = chain.request()
        var redirectCount = 0

        val initialCheck = UrlValidator.validateWithDnsCheck(request.url.toString())
        if (initialCheck is UrlValidationResult.Invalid) {
            throw IOException("Blocked request: ${initialCheck.reason}")
        }

        while (true) {
            val response = chain.proceed(request)
            val code = response.code
            if (code in 300..308 && code != 304) {
                val location = response.header("Location") ?: return response
                if (++redirectCount > maxRedirects) {
                    response.close()
                    throw IOException("Terlalu banyak pengalihan URL (redirect).")
                }
                val nextUrl = request.url.resolve(location)
                    ?: run {
                        response.close()
                        throw IOException("Lokasi redirect tidak valid.")
                    }
                val check = UrlValidator.validateWithDnsCheck(nextUrl.toString())
                if (check is UrlValidationResult.Invalid) {
                    response.close()
                    throw IOException("Redirect diblokir demi keamanan: ${check.reason}")
                }
                response.close()
                request = request.newBuilder()
                    .url(nextUrl)
                    .build()
            } else {
                return response
            }
        }
    }
}
