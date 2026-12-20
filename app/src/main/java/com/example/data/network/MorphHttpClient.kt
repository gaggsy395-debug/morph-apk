package com.example.data.network

import com.example.core.security.UrlValidator
import com.example.domain.models.NetworkErrorKind
import com.example.domain.models.ProviderFailure
import com.example.domain.models.UserFacingErrorMapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.random.Random

/**
 * Shared OkHttp client with bounded timeouts, exponential backoff for transient 429/5xx errors,
 * HTTPS downgrade protection, and zero credential logging.
 */
class MorphHttpClient {

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    sealed interface HttpResult {
        data class Success(val body: String, val finalUrl: String) : HttpResult
        data class Failure(val failure: ProviderFailure) : HttpResult
    }

    suspend fun getString(
        url: String,
        providerLabel: String,
        allowHttp: Boolean = false,
        maxRetries: Int = 2,
        headers: Map<String, String> = emptyMap()
    ): HttpResult = withContext(Dispatchers.IO) {
        if (allowHttp) {
            if (!UrlValidator.isValidRemoteArtworkUrl(url, allowHttp = true)) {
                return@withContext HttpResult.Failure(
                    ProviderFailure(
                        NetworkErrorKind.INVALID_URL,
                        UserFacingErrorMapper.messageFor(NetworkErrorKind.INVALID_URL, providerLabel)
                    )
                )
            }
        } else if (!UrlValidator.isValidPublicHttpsUrl(url)) {
            return@withContext HttpResult.Failure(
                ProviderFailure(
                    NetworkErrorKind.INVALID_URL,
                    UserFacingErrorMapper.messageFor(NetworkErrorKind.INVALID_URL, providerLabel)
                )
            )
        }

        var attempt = 0
        while (attempt <= maxRetries) {
            try {
                val result = executeWithSafeRedirects(url, allowHttp, headers, providerLabel)
                if (result is HttpResult.Failure && attempt < maxRetries && isRetryable(result.failure.kind)) {
                    attempt++
                    val backoffMs = (350L * (1L shl attempt)) + Random.nextLong(50L, 220L)
                    delay(backoffMs)
                    continue
                }
                return@withContext result
            } catch (e: SocketTimeoutException) {
                if (attempt < maxRetries) {
                    attempt++
                    delay(400L * attempt)
                    continue
                }
                return@withContext HttpResult.Failure(
                    ProviderFailure(
                        NetworkErrorKind.TIMEOUT,
                        UserFacingErrorMapper.messageFor(NetworkErrorKind.TIMEOUT, providerLabel)
                    )
                )
            } catch (e: UnknownHostException) {
                return@withContext HttpResult.Failure(
                    ProviderFailure(
                        NetworkErrorKind.OFFLINE,
                        UserFacingErrorMapper.messageFor(NetworkErrorKind.OFFLINE, providerLabel)
                    )
                )
            } catch (e: IOException) {
                if (attempt < maxRetries) {
                    attempt++
                    delay(400L * attempt)
                    continue
                }
                return@withContext HttpResult.Failure(
                    ProviderFailure(
                        NetworkErrorKind.UNKNOWN,
                        UserFacingErrorMapper.messageFor(NetworkErrorKind.UNKNOWN, providerLabel)
                    )
                )
            }
        }
        HttpResult.Failure(
            ProviderFailure(
                NetworkErrorKind.UNKNOWN,
                UserFacingErrorMapper.messageFor(NetworkErrorKind.UNKNOWN, providerLabel)
            )
        )
    }

    suspend fun getBytes(
        url: String,
        allowHttp: Boolean = false,
        maxBytes: Int = 2 * 1024 * 1024
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (!UrlValidator.isValidRemoteArtworkUrl(url, allowHttp = allowHttp)) return@withContext null
        try {
            var currentUrl = url
            repeat(MAX_REDIRECTS) {
                val request = Request.Builder()
                    .url(currentUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (response.isRedirect) {
                        val location = response.header("Location") ?: return@withContext null
                        val resolved = response.request.url.resolve(location)?.toString() ?: return@withContext null
                        if (!UrlValidator.isSafeRedirect(currentUrl, resolved, allowHttp = allowHttp)) {
                            return@withContext null
                        }
                        currentUrl = resolved
                    } else if (response.isSuccessful) {
                        val body = response.body ?: return@withContext null
                        val contentLength = body.contentLength()
                        if (contentLength > maxBytes) return@withContext null
                        val bytes = body.bytes()
                        return@withContext if (bytes.size <= maxBytes) bytes else null
                    } else {
                        return@withContext null
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun executeWithSafeRedirects(
        startUrl: String,
        allowHttp: Boolean,
        headers: Map<String, String>,
        providerLabel: String
    ): HttpResult {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            val builder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
            headers.forEach { (key, value) -> builder.header(key, value) }

            okHttpClient.newCall(builder.build()).execute().use { response ->
                if (response.isRedirect) {
                    val location = response.header("Location")
                        ?: return HttpResult.Failure(
                            ProviderFailure(
                                NetworkErrorKind.INVALID_URL,
                                UserFacingErrorMapper.messageFor(NetworkErrorKind.INVALID_URL, providerLabel)
                            )
                        )
                    val resolved = response.request.url.resolve(location)?.toString()
                        ?: return HttpResult.Failure(
                            ProviderFailure(
                                NetworkErrorKind.INVALID_URL,
                                UserFacingErrorMapper.messageFor(NetworkErrorKind.INVALID_URL, providerLabel)
                            )
                        )
                    if (!UrlValidator.isSafeRedirect(currentUrl, resolved, allowHttp = allowHttp)) {
                        return HttpResult.Failure(
                            ProviderFailure(
                                NetworkErrorKind.INVALID_URL,
                                UserFacingErrorMapper.messageFor(NetworkErrorKind.INVALID_URL, providerLabel)
                            )
                        )
                    }
                    currentUrl = resolved
                } else {
                    return mapResponse(response, currentUrl, providerLabel)
                }
            }
        }
        return HttpResult.Failure(
            ProviderFailure(
                NetworkErrorKind.SERVER_ERROR,
                UserFacingErrorMapper.messageFor(NetworkErrorKind.SERVER_ERROR, providerLabel)
            )
        )
    }

    private fun mapResponse(response: Response, finalUrl: String, providerLabel: String): HttpResult {
        if (response.isSuccessful) {
            val body = response.body?.string().orEmpty()
            return HttpResult.Success(body, finalUrl)
        }
        val kind = when (response.code) {
            401, 403 -> NetworkErrorKind.UNAUTHORIZED
            404 -> NetworkErrorKind.NOT_FOUND
            429 -> NetworkErrorKind.RATE_LIMITED
            in 500..599 -> NetworkErrorKind.SERVER_ERROR
            else -> NetworkErrorKind.UNKNOWN
        }
        return HttpResult.Failure(
            ProviderFailure(kind, UserFacingErrorMapper.messageFor(kind, providerLabel))
        )
    }

    private fun isRetryable(kind: NetworkErrorKind): Boolean {
        return kind == NetworkErrorKind.RATE_LIMITED ||
            kind == NetworkErrorKind.SERVER_ERROR ||
            kind == NetworkErrorKind.TIMEOUT
    }

    companion object {
        const val USER_AGENT = "MORPH/2.0 (Android)"
        private const val MAX_REDIRECTS = 5
    }
}
