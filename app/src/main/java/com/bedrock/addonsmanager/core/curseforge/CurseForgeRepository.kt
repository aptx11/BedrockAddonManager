package com.bedrock.addonsmanager.core.curseforge

import com.bedrock.addonsmanager.core.curseforge.model.Content
import com.bedrock.addonsmanager.core.curseforge.model.ContentCategory
import com.bedrock.addonsmanager.core.curseforge.model.ContentSearchResponse
import com.bedrock.addonsmanager.core.curseforge.model.ModFilesResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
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

        /** Shared repository instance so Browse & Detail screens share caches seamlessly. */
        val shared: CurseForgeRepository by lazy { CurseForgeRepository() }
    }

    private val categoriesCache = AtomicReference<CacheEntry<List<ContentCategory>>?>(null)
    private val gameVersionsCache = AtomicReference<CacheEntry<List<String>>?>(null)
    private val modDetailsCache = ConcurrentHashMap<Int, CacheEntry<Content>>()
    private val descriptionCache = ConcurrentHashMap<Int, CacheEntry<String>>()
    private val modFilesCache = ConcurrentHashMap<Int, CacheEntry<ModFilesResponse>>()

    private val searchCache: MutableMap<String, CacheEntry<ContentSearchResponse>> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, CacheEntry<ContentSearchResponse>>(MAX_SEARCH_CACHE_ENTRIES + 1, 0.75f, true) {
                override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry<ContentSearchResponse>>?): Boolean {
                    return size > MAX_SEARCH_CACHE_ENTRIES
                }
            }
        )

    /** Clear all caches — call on pull-to-refresh. */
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
        modFilesCache.remove(modId)
    }

    private fun buildSearchKey(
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
        return "$query|$classId|$sortedCats|$sortedVers|$page|$pageSize|$sortField|$sortOrder"
    }

    suspend fun searchContent(
        query: String,
        classId: Int,
        categoryIds: List<Int>,
        gameVersions: List<String>,
        page: Int,
        pageSize: Int,
        sortField: String,
        sortOrder: String
    ): Result<ContentSearchResponse> {
        val key = buildSearchKey(query, classId, categoryIds, gameVersions, page, pageSize, sortField, sortOrder)

        val cached = searchCache[key]
        if (cached != null && !cached.isExpired(SEARCH_TTL_MS)) {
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
                    sortOrder = sortOrder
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
                Result.failure(e)
            }
        }
    }

    suspend fun getCategories(): Result<List<ContentCategory>> {
        val cached = categoriesCache.get()
        if (cached != null && !cached.isExpired(CATEGORIES_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getCategories()
                categoriesCache.set(CacheEntry(response))
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getGameVersions(): Result<List<String>> {
        val cached = gameVersionsCache.get()
        if (cached != null && !cached.isExpired(GAME_VERSIONS_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getGameVersions()
                gameVersionsCache.set(CacheEntry(response))
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getContentDescription(contentId: Int): Result<String> {
        val cached = descriptionCache[contentId]
        if (cached != null && !cached.isExpired(MOD_DETAILS_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getContentDescription(contentId)
                descriptionCache[contentId] = CacheEntry(response)
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getModFiles(modId: Int, index: Int, pageSize: Int): Result<ModFilesResponse> {
        if (index == 0) {
            val cached = modFilesCache[modId]
            if (cached != null && !cached.isExpired(MOD_DETAILS_TTL_MS)) {
                return Result.success(cached.value)
            }
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getModFiles(modId, index, pageSize)
                if (index == 0) {
                    modFilesCache[modId] = CacheEntry(response)
                }
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    suspend fun getModDetails(modId: Int): Result<Content> {
        val cached = modDetailsCache[modId]
        if (cached != null && !cached.isExpired(MOD_DETAILS_TTL_MS)) {
            return Result.success(cached.value)
        }

        return withContext(Dispatchers.IO) {
            try {
                val response = client.getModDetails(modId)
                modDetailsCache[modId] = CacheEntry(response)
                Result.success(response)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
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
