package com.bedrock.addonsmanager.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.bedrock.addonsmanager.R
import com.bedrock.addonsmanager.core.curseforge.CurseForgeApiException
import com.bedrock.addonsmanager.core.curseforge.CurseForgeErrorKind
import com.bedrock.addonsmanager.core.curseforge.CurseForgeRepository
import com.bedrock.addonsmanager.core.curseforge.model.Content
import com.bedrock.addonsmanager.core.curseforge.model.ContentCategory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.ceil

/** CurseForge sort-field identifiers used by both the API and the UI. */
const val SORT_POPULARITY = "2"
const val SORT_LAST_UPDATED = "3"
const val SORT_NAME = "4"
const val SORT_TOTAL_DOWNLOADS = "6"

class CurseForgeBrowseViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CurseForgeRepository.shared

    companion object {
        const val PAGE_SIZE = 20
        private const val MAX_INDEX = 10000

        internal fun indexForPage(page: Int): Int = (page * PAGE_SIZE).coerceAtMost(MAX_INDEX)

        internal fun calculateTotalPages(totalCount: Long, pageSize: Int): Int {
            if (totalCount <= 0) return 1
            val effectiveTotal = minOf(totalCount, 10000L)
            return ceil(effectiveTotal.toDouble() / pageSize.toDouble()).toInt().coerceAtLeast(1)
        }
    }

    @Immutable
    data class UiState(
        val contents: List<Content> = emptyList(),
        val isLoading: Boolean = false,
        val isRefreshing: Boolean = false,
        val error: String? = null,
        val errorKind: CurseForgeErrorKind? = null,
        val retryAfterSeconds: Int? = null,
        val currentPage: Int = 0,
        val totalPages: Int = 1,
        val query: String = "",
        val sortField: String = SORT_POPULARITY,
        val sortOrder: String = "desc",
        val classId: Int = 0,
        val categoryIds: Set<Int> = emptySet(),
        val gameVersions: Set<String> = emptySet(),
        val categories: List<ContentCategory> = emptyList(),
        val gameVersionList: List<String> = emptyList(),
        val filterDialogOpen: Boolean = false,
        val apiKeyMissing: Boolean = false,
        val scrollToTopTrigger: Int = 0
    )

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        Log.e("CurseForgeBrowseVM", "Unhandled error", throwable)
        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false,
                error = getApplication<Application>().getString(R.string.msg_cf_load_failed_generic)
            )
        }
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var activeSearchJob: Job? = null

    init {
        loadCategories()
        loadGameVersions()
        search(targetPage = 0)
    }

    private fun indexForPage(page: Int): Int = Companion.indexForPage(page)

    private fun calculateTotalPages(totalCount: Long, pageSize: Int): Int =
        Companion.calculateTotalPages(totalCount, pageSize)

    fun loadCategories() {
        viewModelScope.launch(exceptionHandler) {
            repository.getCategories().onSuccess { cats ->
                _uiState.update { it.copy(categories = cats) }
            }
        }
    }

    fun loadGameVersions() {
        viewModelScope.launch(exceptionHandler) {
            repository.getGameVersions().onSuccess { versions ->
                _uiState.update { it.copy(gameVersionList = versions) }
            }
        }
    }

    fun search(targetPage: Int = 0, isPullToRefresh: Boolean = false, forceRefresh: Boolean = false) {
        activeSearchJob?.cancel()
        activeSearchJob = viewModelScope.launch(exceptionHandler) {
            val state = _uiState.value
            _uiState.update { old ->
                old.copy(
                    isLoading = !isPullToRefresh,
                    isRefreshing = isPullToRefresh,
                    error = null,
                    errorKind = null,
                    retryAfterSeconds = null,
                    currentPage = targetPage,
                    scrollToTopTrigger = if (!isPullToRefresh) old.scrollToTopTrigger + 1 else old.scrollToTopTrigger
                )
            }

            val result = repository.searchContent(
                query = state.query,
                classId = state.classId,
                categoryIds = state.categoryIds.toList(),
                gameVersions = state.gameVersions.toList(),
                page = indexForPage(targetPage),
                pageSize = PAGE_SIZE,
                sortField = state.sortField,
                sortOrder = state.sortOrder,
                // Pull-to-refresh / retry must bypass in-memory and HTTP caches.
                forceRefresh = forceRefresh || isPullToRefresh
            )

            result.fold(
                onSuccess = { response ->
                    val distinctContents = response.dataSafe.distinctBy { it.id }
                    _uiState.update { old ->
                        var totalPages = calculateTotalPages(
                            response.pagination?.totalCount ?: 0L,
                            PAGE_SIZE
                        )
                        if (totalPages <= targetPage + 1 && distinctContents.size == PAGE_SIZE) {
                            totalPages = targetPage + 2
                        }
                        old.copy(
                            contents = distinctContents,
                            isLoading = false,
                            isRefreshing = false,
                            totalPages = totalPages,
                            apiKeyMissing = false,
                            errorKind = null,
                            retryAfterSeconds = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update { old ->
                        val apiEx = error as? CurseForgeApiException
                        val kind = apiEx?.kind ?: if (error.message?.contains("API key", ignoreCase = true) == true) {
                            CurseForgeErrorKind.API_KEY_MISSING
                        } else if (error.message?.contains("Rate limited", ignoreCase = true) == true ||
                            error.message?.contains("429") == true
                        ) {
                            CurseForgeErrorKind.RATE_LIMITED
                        } else if (error is java.net.UnknownHostException ||
                            error is java.net.SocketTimeoutException ||
                            error is java.net.ConnectException
                        ) {
                            CurseForgeErrorKind.NO_INTERNET
                        } else {
                            CurseForgeErrorKind.GENERIC
                        }
                        old.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = getApplication<Application>().getString(R.string.msg_cf_load_failed_generic),
                            errorKind = kind,
                            retryAfterSeconds = apiEx?.retryAfterSeconds,
                            apiKeyMissing = kind == CurseForgeErrorKind.API_KEY_MISSING
                        )
                    }
                }
            )
        }
    }

    fun nextPage() {
        val state = _uiState.value
        if (state.currentPage < state.totalPages - 1 && !state.isLoading) {
            search(targetPage = state.currentPage + 1)
        }
    }

    fun prevPage() {
        val state = _uiState.value
        if (state.currentPage > 0 && !state.isLoading) {
            search(targetPage = state.currentPage - 1)
        }
    }

    fun setQuery(query: String) {
        if (query == _uiState.value.query) return
        _uiState.update { it.copy(query = query) }
        search(targetPage = 0)
    }

    fun setSort(sortField: String) {
        if (sortField == _uiState.value.sortField) return
        _uiState.update { it.copy(sortField = sortField) }
        search(targetPage = 0)
    }

    fun openFilterDialog() {
        _uiState.update { it.copy(filterDialogOpen = true) }
    }

    fun closeFilterDialog() {
        _uiState.update { it.copy(filterDialogOpen = false) }
    }

    fun applyFilters(classId: Int, categoryIds: Set<Int>, gameVersions: Set<String>) {
        _uiState.update { state ->
            state.copy(
                classId = classId,
                categoryIds = categoryIds,
                gameVersions = gameVersions,
                filterDialogOpen = false
            )
        }
        search(targetPage = 0)
    }

    fun clearFilters() {
        _uiState.update { state ->
            state.copy(
                classId = 0,
                categoryIds = emptySet(),
                gameVersions = emptySet(),
                filterDialogOpen = false
            )
        }
        search(targetPage = 0)
    }

    fun retry() {
        search(targetPage = _uiState.value.currentPage, forceRefresh = true)
    }

    fun clearCacheAndRefresh() {
        // Only search results are stale on pull-to-refresh; categories and
        // game versions keep their longer TTL caches.
        repository.clearSearchCache()
        search(targetPage = _uiState.value.currentPage, isPullToRefresh = true)
    }
}
