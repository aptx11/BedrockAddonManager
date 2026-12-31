package com.bedrock.addonsmanager.core.curseforge

import com.bedrock.addonsmanager.core.curseforge.model.Content
import com.bedrock.addonsmanager.core.curseforge.model.ContentCategory
import com.bedrock.addonsmanager.core.curseforge.model.ContentSearchResponse
import com.bedrock.addonsmanager.core.curseforge.model.ModFilesResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Simple in-memory cache entry with TTL.
 */
private data class CacheEntry<T>(
    val value: T,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun isExpired(ttlMs: Long): Boolean = System.currentTimeMillis() - timestamp > ttlMs
}

class CurseForgeRepository(private val client: CurseForgeClient = CurseForgeClient) {

    companion object {
        private const val CATEGORIES_TTL_MS = 10 * 60 * 1000L // 10 minutes
        private const val GAME_VERSIONS_TTL_MS = 10 * 60 * 1000L // 10 minutes
        private const val MOD_DETAILS_TTL_MS = 5 * 60 * 1000L // 5 minutes
        private const val SEARCH_TTL_MS = 3 * 60 * 1000L // 3 minutes
        private const val MAX_SEARCH_CACHE_ENTRIES = 24
        private const val MAX_DETAIL_CACHE_ENTRIES = 32
        private val WHITESPACE_REGEX = Regex("\\s+")

        /** Shared repository instance so Browse & Detail screens share caches seamlessly. */
        val shared: CurseForgeRepository by lazy { CurseForgeRepository() }
    }

    private val categoriesCache = AtomicReference<CacheEntry<List<ContentCategory>>?>(null)
    private val gameVersionsCache = AtomicReference<CacheEntry<List<String>>?>(null)
    private val modDetailsCache = boundedLruCache<Int, Content>(MAX_DETAIL_CACHE_ENTRIES)
    private val descriptionCache = boundedLruCache<Int, String>(MAX_DETAIL_CACHE_ENTRIES)
    // Keyed by (modId, pageSize) so a different page size never reuses a
    // truncated first page.
    private val modFilesCache = boundedLruCache<Pair<Int, Int>, ModFilesResponse>(MAX_DETAIL_CACHE_ENTRIES)
    private val searchCache = boundedLruCache<String, ContentSearchResponse>(MAX_SEARCH_CACHE_ENTRIES)

    private fun <K, V> boundedLruCache(maxEntries: Int): MutableMap<K, CacheEntry<V>> =
        Collections.synchronizedMap(
            object : LinkedHashMap<K, CacheEntry<V>>(maxEntries + 1, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, CacheEntry<V>>?): Boolean =
                    size > maxEntries
            }
        )

    /** Clear only search results — pull-to-refresh keeps categories/versions. */
    fun clearSearchCache() {
        searchCache.clear()
    }

    /** Clear all caches. */
    fun clearCache() {
        categoriesCache.set(null)
        gameVersionsCache.set(null)
        modDetailsCache.clear()
        descriptionCache.clear()
        modFilesCache.clear()
        searchCache.clear()
    }

    fun invalidateModDetails(modId: Int) {
        modDetailsCache.remove(modId)
        descriptionCache.remove(modId)
        synchronized(modFilesCache) {
            modFilesCache.keys.removeAll { it.first == modId }
        }
    }

    internal fun buildSearchKey(
        query: String,
        classId: Int,
        categoryIds: List<Int>,
        gameVersions: List<String>,
        page: Int,
        pageSize: Int,
        sortField: String,
        sortOrder: String
    ): String {
        val sortedCats = categoryIds.sorted().joinToString(",")
        val sortedVers = gameVersions.sorted().joinToString(",")
        val normalizedQuery = query.trim().lowercase(Locale.ROOT).replace(WHITESPACE_REGEX, " ")
        return "$normalizedQuery|$classId|$sortedCats|$sortedVers|$page|$pageSize|$sortField|$sortOrder"
    }

    suspend fun searchContent(
        query: String,
        classId: Int,
        categoryIds: List<Int>,
        gameVersions: List<String>,
        page: Int,
        pageSize: Int,
        sortField: String,
        sortOrder: String,
        forceRefresh: Boolean = false
    ): Result<ContentSearchResponse> {
        val key = buildSearchKey(query, classId, categoryIds, gameVersions, page, pageSize, sortField, sortOrder)

        val cached = searchCache[key]
        if (!forceRefresh && cached != null && !cached.isExpired(SEARCH_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.searchContent(
                    query = query.ifBlank { null },
                    classId = classId,
                    categoryIds = categoryIds,
                    gameVersions = gameVersions,
                    index = page,
                    pageSize = pageSize,
                    sortField = sortField,
                    sortOrder = sortOrder,
                    forceNetwork = forceRefresh
                )
                searchCache[key] = CacheEntry(response)
                // Warm mod details cache for instant detail screen transitions
                for (item in response.dataSafe) {
                    if (item.id > 0) {
                        modDetailsCache[item.id] = CacheEntry(item)
                    }
                }
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stale-while-error: keep previous data instead of blanking.
                if (cached != null) Result.success(cached.value) else Result.failure(e)
            }
        }
    }

    suspend fun getCategories(forceRefresh: Boolean = false): Result<List<ContentCategory>> {
        val cached = categoriesCache.get()
        if (!forceRefresh && cached != null && !cached.isExpired(CATEGORIES_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getCategories(forceNetwork = forceRefresh)
                categoriesCache.set(CacheEntry(response))
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stale-while-error: keep previous data instead of blanking.
                if (cached != null) Result.success(cached.value) else Result.failure(e)
            }
        }
    }

    suspend fun getGameVersions(forceRefresh: Boolean = false): Result<List<String>> {
        val cached = gameVersionsCache.get()
        if (!forceRefresh && cached != null && !cached.isExpired(GAME_VERSIONS_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getGameVersions(forceNetwork = forceRefresh)
                gameVersionsCache.set(CacheEntry(response))
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stale-while-error: keep previous data instead of blanking.
                if (cached != null) Result.success(cached.value) else Result.failure(e)
            }
        }
    }

    suspend fun getContentDescription(contentId: Int, forceRefresh: Boolean = false): Result<String> {
        val cached = descriptionCache[contentId]
        if (!forceRefresh && cached != null && !cached.isExpired(MOD_DETAILS_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getContentDescription(contentId, forceNetwork = forceRefresh)
                descriptionCache[contentId] = CacheEntry(response)
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stale-while-error: keep previous data instead of blanking.
                if (cached != null) Result.success(cached.value) else Result.failure(e)
            }
        }
    }

    suspend fun getModFiles(modId: Int, index: Int, pageSize: Int, forceRefresh: Boolean = false): Result<ModFilesResponse> {
        val cached = if (index == 0) modFilesCache[modId to pageSize] else null
        if (!forceRefresh && cached != null && !cached.isExpired(MOD_DETAILS_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getModFiles(modId, index, pageSize, forceNetwork = forceRefresh)
                if (index == 0) {
                    modFilesCache[modId to pageSize] = CacheEntry(response)
                }
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stale-while-error: keep previous data instead of blanking.
                if (cached != null) Result.success(cached.value) else Result.failure(e)
            }
        }
    }

    suspend fun getModDetails(modId: Int, forceRefresh: Boolean = false): Result<Content> {
        val cached = modDetailsCache[modId]
        if (!forceRefresh && cached != null && !cached.isExpired(MOD_DETAILS_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getModDetails(modId, forceNetwork = forceRefresh)
                modDetailsCache[modId] = CacheEntry(response)
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Stale-while-error: keep previous data instead of blanking.
                if (cached != null) Result.success(cached.value) else Result.failure(e)
            }
        }
    }

    suspend fun getFileDownloadUrl(modId: Int, fileId: Int): Result<String?> {
        return withContext(Dispatchers.IO) {
            try {
                val response = client.getFileDownloadUrl(modId, fileId)
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}
