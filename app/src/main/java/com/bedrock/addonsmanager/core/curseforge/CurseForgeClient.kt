package com.bedrock.addonsmanager.core.curseforge

import com.bedrock.addonsmanager.BuildConfig
import com.bedrock.addonsmanager.core.curseforge.model.CategoryListResponse
import com.bedrock.addonsmanager.core.curseforge.model.Content
import com.bedrock.addonsmanager.core.curseforge.model.ContentCategory
import com.bedrock.addonsmanager.core.curseforge.model.ContentSearchResponse
import com.bedrock.addonsmanager.core.curseforge.model.ModFilesResponse
import com.bedrock.addonsmanager.core.curseforge.model.ModResponse
import com.bedrock.addonsmanager.core.curseforge.model.Pagination
import com.bedrock.addonsmanager.core.curseforge.model.StringResponse
import com.bedrock.addonsmanager.core.curseforge.model.VersionListResponse
import com.google.gson.GsonBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class CurseForgeErrorKind {
    API_KEY_MISSING,
    AUTH_REJECTED,
    RATE_LIMITED,
    NO_INTERNET,
    GENERIC
}

class CurseForgeApiException(
    val kind: CurseForgeErrorKind,
    message: String,
    val retryAfterSeconds: Int? = null,
    cause: Throwable? = null
) : IOException(message, cause)

object CurseForgeClient {
    private const val BASE_URL = "https://api.curseforge.com"
    const val GAME_ID_MINECRAFT = 78022

    const val SORT_POPULARITY = "2"
    const val SORT_LAST_UPDATED = "3"
    const val SORT_NAME = "4"
    const val SORT_TOTAL_DOWNLOADS = "6"

    private const val HTTP_CACHE_SIZE_BYTES = 15L * 1024L * 1024L // 15 MB
    private const val METADATA_MAX_AGE_SECONDS = 10 * 60 // 10 minutes
    private const val DEFAULT_MAX_AGE_SECONDS = 2 * 60 // 2 minutes
    private const val MAX_PARALLEL_FILTER_REQUESTS = 4

    private val cacheHeaderInterceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)
        if (request.method == "GET" && response.isSuccessful) {
            val serverCacheControl = response.header("Cache-Control")
            val maxAge = cacheMaxAgeSeconds(request.url.encodedPath, serverCacheControl)
            if (maxAge != null) {
                response.newBuilder()
                    .removeHeader("Pragma")
                    .header("Cache-Control", "public, max-age=$maxAge")
                    .build()
            } else {
                response
            }
        } else {
            response
        }
    }

    /**
     * Max-age to stamp on a successful GET response, or null to keep the
     * server's own Cache-Control. Responses the server marks no-store /
     * no-cache / private (or leaves unmarked) get a short client-side TTL so
     * the disk cache is actually usable; explicit public caching is kept.
     */
    internal fun cacheMaxAgeSeconds(path: String, serverCacheControl: String?): Int? {
        val rewrite = serverCacheControl.isNullOrBlank() ||
            serverCacheControl.contains("no-store", ignoreCase = true) ||
            serverCacheControl.contains("no-cache", ignoreCase = true) ||
            serverCacheControl.contains("private", ignoreCase = true)
        if (!rewrite) return null
        return if (path.contains("/categories") || path.endsWith("/versions")) {
            METADATA_MAX_AGE_SECONDS
        } else {
            DEFAULT_MAX_AGE_SECONDS
        }
    }

    @Volatile
    private var client: OkHttpClient = buildClient(cache = null)

    private fun buildClient(cache: Cache?): OkHttpClient = OkHttpClient.Builder()
        .apply {
            if (cache != null) {
                cache(cache)
                addNetworkInterceptor(cacheHeaderInterceptor)
            }
        }
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Initializes the shared OkHttp disk cache (15 MB) using the application cache directory.
     * Safe to call once from [android.app.Application.onCreate].
     */
    @Synchronized
    fun initCache(cacheDir: File) {
        if (client.cache != null) return
        val httpCacheDir = File(cacheDir, "curseforge_http_cache")
        val cache = runCatching { Cache(httpCacheDir, HTTP_CACHE_SIZE_BYTES) }.getOrNull()
        client = buildClient(cache)
    }

    private val gson = GsonBuilder().create()

    private val apiKey: String = BuildConfig.CURSEFORGE_API_KEY

    fun isConfigured(): Boolean = apiKey.isNotBlank()

    private fun parseRetryAfter(headers: okhttp3.Headers): Int =
        parseRetryAfterValue(headers["Retry-After"], System.currentTimeMillis())

    internal fun parseRetryAfterValue(value: String?, nowMs: Long): Int {
        val retryAfter = value?.trim() ?: return 60
        retryAfter.toIntOrNull()?.let { seconds ->
            return seconds.coerceAtLeast(1)
        }
        return try {
            val targetInstant = ZonedDateTime.parse(retryAfter, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()
            val diffSeconds = (targetInstant.toEpochMilli() - nowMs) / 1000L
            if (diffSeconds > 0) diffSeconds.toInt() else 60
        } catch (_: DateTimeParseException) {
            60
        }
    }

    private fun apiRequest(url: HttpUrl, forceNetwork: Boolean = false): Request =
        Request.Builder()
            .url(url)
            .addHeader("x-api-key", apiKey)
            .addHeader("Accept", "application/json")
            .apply { if (forceNetwork) cacheControl(CacheControl.FORCE_NETWORK) }
            .build()

    private fun checkHttpError(response: Response): IOException? {
        val code = response.code
        if (code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN) {
            return if (apiKey.isBlank()) {
                CurseForgeApiException(
                    kind = CurseForgeErrorKind.API_KEY_MISSING,
                    message = "No CurseForge API key in this build (set curseforge.api_key in local.properties)"
                )
            } else {
                CurseForgeApiException(
                    kind = CurseForgeErrorKind.AUTH_REJECTED,
                    message = "CurseForge rejected the API key or blocked third-party access (HTTP $code)"
                )
            }
        }
        if (code == 429) {
            val retryAfter = parseRetryAfter(response.headers)
            return CurseForgeApiException(
                kind = CurseForgeErrorKind.RATE_LIMITED,
                message = "Rate limited — retry after ${retryAfter}s",
                retryAfterSeconds = retryAfter
            )
        }
        if (!response.isSuccessful) {
            return CurseForgeApiException(
                kind = CurseForgeErrorKind.GENERIC,
                message = "Unexpected HTTP $code"
            )
        }
        return null
    }

    private suspend fun <T> executeRequest(request: Request, clazz: Class<T>): T {
        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation {
                call.cancel()
            }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        val mapped = if (
                            e is java.net.UnknownHostException ||
                            e is java.net.ConnectException ||
                            e is java.net.SocketTimeoutException ||
                            e is java.net.NoRouteToHostException
                        ) {
                            CurseForgeApiException(
                                kind = CurseForgeErrorKind.NO_INTERNET,
                                message = e.localizedMessage ?: "No internet connection",
                                cause = e
                            )
                        } else {
                            e
                        }
                        continuation.resumeWithException(mapped)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        val error = checkHttpError(it)
                        if (error != null) {
                            if (continuation.isActive) continuation.resumeWithException(error)
                            return@use
                        }
                        try {
                            val json = it.body?.string() ?: ""
                            val result = gson.fromJson(json, clazz)
                            if (result == null) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(IOException("Empty response from CurseForge"))
                                }
                            } else if (continuation.isActive) {
                                continuation.resume(result)
                            }
                        } catch (e: Exception) {
                            if (continuation.isActive) {
                                continuation.resumeWithException(IOException("Parse error: ${e.message}", e))
                            }
                        }
                    }
                }
            })
        }
    }

    private fun buildBaseUrl(path: String): HttpUrl = "$BASE_URL$path".toHttpUrl()

    suspend fun searchContent(
        query: String?,
        classId: Int,
        categoryIds: List<Int>,
        gameVersions: List<String>,
        index: Int,
        pageSize: Int,
        sortField: String,
        sortOrder: String,
        forceNetwork: Boolean = false
    ): ContentSearchResponse {
        val cats = categoryIds.ifEmpty { listOf(0) }
        val versions = gameVersions.ifEmpty { listOf(null) }

        if (cats.size == 1 && versions.size == 1) {
            return requestSearch(query, classId, cats[0], versions[0], index, pageSize, sortField, sortOrder, forceNetwork)
        }

        val fetchSize = (index + pageSize).coerceAtMost(10000)
        val fetchIndex = 0

        return coroutineScope {
            // Bound fan-out so many selected filters cannot fire dozens of
            // parallel requests (and trip the rate limiter) at once.
            val semaphore = Semaphore(MAX_PARALLEL_FILTER_REQUESTS)
            val deferred = cats.flatMap { cat ->
                versions.map { ver ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            requestSearch(query, classId, cat, ver, fetchIndex, fetchSize, sortField, sortOrder, forceNetwork)
                        }
                    }
                }
            }

            val results = deferred.awaitAll()

            val allContent = mutableListOf<Content>()
            var maxTotalCount = 0L
            val seenIds = mutableSetOf<Int>()

            for (r in results) {
                for (c in r.dataSafe) {
                    if (seenIds.add(c.id)) {
                        allContent.add(c)
                    }
                }
                if (r.pagination != null) {
                    maxTotalCount = maxTotalCount.coerceAtLeast(r.pagination.totalCount)
                }
            }

            val sorted = when (sortField) {
                SORT_LAST_UPDATED -> allContent.sortedByDescending { it.dateModified ?: "" }
                SORT_NAME -> allContent.sortedBy { it.name?.lowercase(Locale.ROOT) ?: "" }
                SORT_TOTAL_DOWNLOADS -> allContent.sortedByDescending { it.downloadCount }
                else -> allContent.sortedByDescending { it.downloadCount }
            }

            val pagedData = sorted.drop(index).take(pageSize)

            ContentSearchResponse(
                data = pagedData,
                Pagination(index = index, totalCount = if (maxTotalCount > 0) maxTotalCount else sorted.size.toLong())
            )
        }
    }

    private suspend fun requestSearch(
        query: String?,
        classId: Int,
        categoryId: Int,
        gameVersion: String?,
        index: Int,
        pageSize: Int,
        sortField: String,
        sortOrder: String,
        forceNetwork: Boolean = false
    ): ContentSearchResponse {
        val url = buildBaseUrl("/v1/mods/search").newBuilder()
            .addQueryParameter("gameId", GAME_ID_MINECRAFT.toString())
            .addQueryParameter("sortField", sortField)
            .addQueryParameter("sortOrder", sortOrder)
            .addQueryParameter("index", index.toString())
            .addQueryParameter("pageSize", pageSize.toString())
            .apply {
                query?.let { addQueryParameter("searchFilter", it) }
                if (classId > 0) addQueryParameter("classId", classId.toString())
                if (categoryId > 0) addQueryParameter("categoryId", categoryId.toString())
                gameVersion?.let { addQueryParameter("gameVersion", it) }
            }
            .build()

        return executeRequest(apiRequest(url, forceNetwork), ContentSearchResponse::class.java)
    }

    suspend fun getCategories(forceNetwork: Boolean = false): List<ContentCategory> {
        val url = buildBaseUrl("/v1/categories").newBuilder()
            .addQueryParameter("gameId", GAME_ID_MINECRAFT.toString())
            .build()

        val response = executeRequest(apiRequest(url, forceNetwork), CategoryListResponse::class.java)
        return response.dataSafe
    }

    suspend fun getGameVersions(forceNetwork: Boolean = false): List<String> {
        val url = buildBaseUrl("/v1/games/$GAME_ID_MINECRAFT/versions")

        val response = executeRequest(apiRequest(url, forceNetwork), VersionListResponse::class.java)
        val versions = response.dataSafe.firstOrNull()?.versions ?: emptyList()
        return versions.sortedWith(SemVerComparator())
    }

    /** Custom comparator for Semantic Version sorting (descending). */
    internal class SemVerComparator : Comparator<String> {
        override fun compare(a: String, b: String): Int {
            val partsA = parseSemVer(a)
            val partsB = parseSemVer(b)

            for (i in 0 until maxOf(partsA.size, partsB.size)) {
                val segA = partsA.getOrElse(i) { 0 }
                val segB = partsB.getOrElse(i) { 0 }
                if (segA != segB) {
                    return segB.compareTo(segA)
                }
            }
            return 0
        }

        private fun parseSemVer(version: String): List<Int> {
            return version.split('.').map { segment ->
                val numericPart = segment.takeWhile { it.isDigit() }
                numericPart.toIntOrNull() ?: 0
            }
        }
    }

    suspend fun getContentDescription(contentId: Int, forceNetwork: Boolean = false): String {
        val url = buildBaseUrl("/v1/mods/$contentId/description")

        val response = executeRequest(apiRequest(url, forceNetwork), StringResponse::class.java)
        return response.data ?: ""
    }

    suspend fun getModFiles(modId: Int, index: Int, pageSize: Int, forceNetwork: Boolean = false): ModFilesResponse {
        val url = buildBaseUrl("/v1/mods/$modId/files").newBuilder()
            .addQueryParameter("index", index.toString())
            .addQueryParameter("pageSize", pageSize.toString())
            .build()

        return executeRequest(apiRequest(url, forceNetwork), ModFilesResponse::class.java)
    }

    suspend fun getModDetails(modId: Int, forceNetwork: Boolean = false): Content {
        val url = buildBaseUrl("/v1/mods/$modId")

        val response = executeRequest<ModResponse>(apiRequest(url, forceNetwork), ModResponse::class.java)
        return response.data ?: throw IOException("Mod $modId not found")
    }

    suspend fun getFileDownloadUrl(modId: Int, fileId: Int): String? {
        // Download URLs can expire; never serve one from the HTTP cache.
        val url = buildBaseUrl("/v1/mods/$modId/files/$fileId/download-url")

        val response = executeRequest(apiRequest(url, forceNetwork = true), StringResponse::class.java)
        return response.data
    }
}
