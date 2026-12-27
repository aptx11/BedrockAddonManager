package com.bedrock.addonsmanager.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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
        val downloadingFileId: Int? = null,
        val downloadProgress: Int = 0,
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
                error = if (it.content == null) throwable.localizedMessage else it.error,
                installError = if (it.installInProgress) throwable.localizedMessage else it.installError
            )
        }
    }

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private var loadedContentId: Int? = null
    private var activeCancellationToken: CancellationToken? = null
    private var activeDownloadJob: Job? = null

    fun loadContent(contentId: Int, forceRefresh: Boolean = false) {
        if (!forceRefresh && loadedContentId == contentId && _uiState.value.content != null) return
        if (forceRefresh) {
            repository.invalidateModDetails(contentId)
        }
        val isNewContent = loadedContentId != contentId
        loadedContentId = contentId

        viewModelScope.launch(exceptionHandler) {
            _uiState.update {
                if (isNewContent) {
                    UiState(isLoading = true)
                } else {
                    it.copy(isLoading = true, error = null)
                }
            }

            var content: Content? = null
            var description: String? = null
            var files: List<ContentFile> = emptyList()
            var errorMsg: String? = null

            coroutineScope {
                val contentDeferred = async { repository.getModDetails(contentId) }
                val descriptionDeferred = async { repository.getContentDescription(contentId) }
                val filesDeferred = async { repository.getModFiles(contentId, 0, 50) }

                contentDeferred.await().fold(
                    onSuccess = { content = it },
                    onFailure = { errorMsg = it.localizedMessage }
                )
                descriptionDeferred.await().fold(
                    onSuccess = { description = it },
                    onFailure = { /* Non-critical */ }
                )
                filesDeferred.await().fold(
                    onSuccess = { files = it.dataSafe.distinctBy { file -> file.id } },
                    onFailure = { /* Non-critical */ }
                )
            }

            val videoIds = extractYouTubeIds(description ?: "")

            _uiState.update {
                it.copy(
                    content = content,
                    descriptionHtml = description,
                    files = files,
                    isLoading = false,
                    error = if (content == null) errorMsg ?: "Failed to load mod" else null,
                    videoIds = videoIds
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
            _uiState.update {
                it.copy(
                    downloadingFileId = file.id,
                    downloadProgress = 0,
                    installResult = null,
                    installError = null,
                    thirdPartyDownloadDisabled = false,
                    installInProgress = true
                )
            }

            val result = installer.downloadAndInstall(
                file = file,
                progress = { progress ->
                    _uiState.update { it.copy(downloadProgress = progress) }
                },
                cancellationToken = cancellationToken
            )

            result.fold(
                onSuccess = { installResult ->
                    _uiState.update {
                        it.copy(
                            downloadingFileId = null,
                            downloadProgress = 100,
                            installResult = installResult,
                            installInProgress = false
                        )
                    }
                },
                onFailure = { error ->
                    val isCancelled = error is CancellationException
                    val isDisabled = error is ThirdPartyDownloadDisabledException
                    _uiState.update {
                        it.copy(
                            downloadingFileId = null,
                            downloadProgress = 0,
                            installInProgress = false,
                            thirdPartyDownloadDisabled = isDisabled,
                            installError = when {
                                isCancelled -> "Download cancelled"
                                isDisabled -> null
                                else -> error.localizedMessage ?: "Install failed"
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
        _uiState.update {
            it.copy(
                downloadingFileId = null,
                downloadProgress = 0,
                installInProgress = false,
                installError = "Download cancelled"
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

    private fun extractYouTubeIds(html: String): List<String> {
        if (html.isBlank()) return emptyList()
        val ids = mutableListOf<String>()
        val patterns = listOf(
            Regex("""youtube(?:-nocookie)?\.com/embed/([a-zA-Z0-9_-]{11})"""),
            Regex("""youtube\.com/watch\?v=([a-zA-Z0-9_-]{11})"""),
            Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""")
        )
        for (pattern in patterns) {
            pattern.findAll(html).forEach { match ->
                val id = match.groupValues[1]
                if (id.isNotBlank() && id !in ids) ids.add(id)
            }
        }
        return ids
    }

    override fun onCleared() {
        activeCancellationToken?.cancel()
        super.onCleared()
    }
}
