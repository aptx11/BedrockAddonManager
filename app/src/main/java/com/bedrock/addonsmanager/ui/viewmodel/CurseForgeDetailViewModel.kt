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
import com.bedrock.addonsmanager.core.curseforge.model.ContentFile
import com.bedrock.addonsmanager.data.source.CancellationToken
import com.bedrock.addonsmanager.data.source.CurseForgeInstaller
import com.bedrock.addonsmanager.data.source.InstallResult
import com.bedrock.addonsmanager.data.source.StoragePaths
import com.bedrock.addonsmanager.data.source.ThirdPartyDownloadDisabledException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CurseForgeDetailViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = CurseForgeRepository.shared
    private val installer = CurseForgeInstaller(
        context = application,
        storagePaths = StoragePaths(application)
    )

    @Immutable
    data class UiState(
        val content: Content? = null,
        val descriptionHtml: String? = null,
        val files: List<ContentFile> = emptyList(),
        val isLoading: Boolean = false,
        val error: String? = null,
        val errorKind: CurseForgeErrorKind? = null,
        val retryAfterSeconds: Int? = null,
        val downloadingFileId: Int? = null,
        val installResult: InstallResult? = null,
        val installError: String? = null,
        val thirdPartyDownloadDisabled: Boolean = false,
        val installInProgress: Boolean = false,
        val videoIds: List<String> = emptyList()
    )

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        Log.e("CurseForgeDetailVM", "Unhandled error", throwable)
        _uiState.update {
            it.copy(
                isLoading = false,
                downloadingFileId = null,
                installInProgress = false,
                error = if (it.content == null) {
                    getApplication<Application>().getString(R.string.msg_cf_detail_failed_generic)
                } else it.error,
                installError = if (it.installInProgress) {
                    getApplication<Application>().getString(
                        R.string.msg_cf_install_failed,
                        throwable.localizedMessage ?: ""
                    )
                } else it.installError
            )
        }
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    // Separate flow so per-tick progress updates only recompose the download
    // bar / downloading file row, not the whole detail screen.
    private val _downloadProgress = MutableStateFlow(0)
    val downloadProgress: StateFlow<Int> = _downloadProgress.asStateFlow()

    private var loadedContentId: Int? = null
    private var activeCancellationToken: CancellationToken? = null
    private var activeDownloadJob: Job? = null
    private var loadJob: Job? = null

    fun loadContent(contentId: Int, forceRefresh: Boolean = false) {
        if (!forceRefresh && loadedContentId == contentId && _uiState.value.content != null) return
        val isNewContent = loadedContentId != contentId
        loadedContentId = contentId
        if (isNewContent) {
            // A download for the previous content must not land in this state.
            activeCancellationToken?.cancel()
            activeDownloadJob?.cancel()
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch(exceptionHandler) {
            _uiState.update {
                if (isNewContent) {
                    UiState(isLoading = true)
                } else {
                    it.copy(isLoading = true, error = null, errorKind = null, retryAfterSeconds = null)
                }
            }

            var content: Content? = null
            var description: String? = null
            var files: List<ContentFile>? = null
            var loadError: Throwable? = null

            coroutineScope {
                val contentDeferred = async { repository.getModDetails(contentId, forceRefresh) }
                val descriptionDeferred = async { repository.getContentDescription(contentId, forceRefresh) }
                val filesDeferred = async { repository.getModFiles(contentId, 0, 50, forceRefresh) }

                contentDeferred.await().fold(
                    onSuccess = { content = it },
                    onFailure = { loadError = it }
                )
                descriptionDeferred.await().fold(
                    onSuccess = { description = it },
                    onFailure = { /* Keep stale description on refresh failure */ }
                )
                filesDeferred.await().fold(
                    onSuccess = { files = it.dataSafe.distinctBy { file -> file.id } },
                    onFailure = { /* Keep stale files on refresh failure */ }
                )
            }

            _uiState.update { state ->
                val effectiveContent = content ?: state.content
                val effectiveDescription = description ?: state.descriptionHtml
                val apiEx = loadError as? CurseForgeApiException
                state.copy(
                    content = effectiveContent,
                    descriptionHtml = effectiveDescription,
                    files = files ?: state.files,
                    isLoading = false,
                    error = if (effectiveContent == null && loadError != null) {
                        getApplication<Application>().getString(R.string.msg_cf_detail_failed_generic)
                    } else null,
                    errorKind = if (effectiveContent == null) apiEx?.kind else null,
                    retryAfterSeconds = if (effectiveContent == null) apiEx?.retryAfterSeconds else null,
                    videoIds = extractYouTubeIds(effectiveDescription ?: "")
                )
            }
        }
    }

    fun downloadAndInstall(file: ContentFile) {
        activeCancellationToken?.cancel()
        activeDownloadJob?.cancel()

        val cancellationToken = CancellationToken()
        activeCancellationToken = cancellationToken

        activeDownloadJob = viewModelScope.launch(exceptionHandler) {
            _downloadProgress.value = 0
            _uiState.update {
                it.copy(
                    downloadingFileId = file.id,
                    installResult = null,
                    installError = null,
                    thirdPartyDownloadDisabled = false,
                    installInProgress = true
                )
            }

            val result = installer.downloadAndInstall(
                file = file,
                progress = { progress ->
                    _downloadProgress.value = progress
                },
                cancellationToken = cancellationToken
            )

            result.fold(
                onSuccess = { installResult ->
                    _downloadProgress.value = 100
                    _uiState.update {
                        it.copy(
                            downloadingFileId = null,
                            installResult = installResult,
                            installInProgress = false
                        )
                    }
                },
                onFailure = { error ->
                    _downloadProgress.value = 0
                    val isCancelled = error is CancellationException
                    val isDisabled = error is ThirdPartyDownloadDisabledException
                    _uiState.update {
                        it.copy(
                            downloadingFileId = null,
                                    installInProgress = false,
                            thirdPartyDownloadDisabled = isDisabled,
                            installError = when {
                                isCancelled -> getApplication<Application>()
                                    .getString(R.string.msg_cf_download_cancelled)
                                isDisabled -> null
                                else -> getApplication<Application>().getString(
                                    R.string.msg_cf_install_failed,
                                    error.localizedMessage ?: ""
                                )
                            }
                        )
                    }
                }
            )
        }
    }

    fun cancelDownload() {
        activeCancellationToken?.cancel()
        activeDownloadJob?.cancel()
        _downloadProgress.value = 0
        _uiState.update {
            it.copy(
                downloadingFileId = null,
                installInProgress = false,
                installError = getApplication<Application>().getString(R.string.msg_cf_download_cancelled)
            )
        }
    }

    fun clearInstallState() {
        _uiState.update {
            it.copy(
                installResult = null,
                installError = null,
                thirdPartyDownloadDisabled = false
            )
        }
    }

    fun retry() {
        loadedContentId?.let { loadContent(it, forceRefresh = true) }
    }

    private fun extractYouTubeIds(html: String): List<String> = Companion.extractYouTubeIds(html)

    companion object {
        private val YOUTUBE_PATTERNS = listOf(
            Regex("""youtube(?:-nocookie)?\.com/embed/([a-zA-Z0-9_-]{11})"""),
            Regex("""youtube\.com/watch\?v=([a-zA-Z0-9_-]{11})"""),
            Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""")
        )

        internal fun extractYouTubeIds(html: String): List<String> {
            if (html.isBlank()) return emptyList()
            val ids = mutableListOf<String>()
            for (pattern in YOUTUBE_PATTERNS) {
                pattern.findAll(html).forEach { match ->
                    val id = match.groupValues[1]
                    if (id.isNotBlank() && id !in ids) ids.add(id)
                }
            }
            return ids
        }
    }

    override fun onCleared() {
        activeCancellationToken?.cancel()
        super.onCleared()
    }
}
