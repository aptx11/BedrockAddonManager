package com.bedrock.addonsmanager.core.curseforge.model

import androidx.compose.runtime.Immutable
import com.google.gson.annotations.SerializedName

@Immutable
data class Content(
    @SerializedName("id") val id: Int = 0,
    @SerializedName("name") val name: String? = null,
    @SerializedName("links") val links: ContentLinks? = null,
    @SerializedName("summary") val summary: String? = null,
    @SerializedName("status") val status: Int = 0,
    @SerializedName("downloadCount") val downloadCount: Long = 0L,
    @SerializedName("thumbsUpCount") val thumbsUpCount: Long = 0L,
    @SerializedName("categories") val categories: List<ContentCategory>? = null,
    @SerializedName("authors") val authors: List<ContentAuthor>? = null,
    @SerializedName("logo") val logo: ContentAsset? = null,
    @SerializedName("screenshots") val screenshots: List<ContentScreenshot>? = null,
    @SerializedName("latestFiles") val latestFiles: List<ContentFile>? = null,
    @SerializedName("dateModified") val dateModified: String? = null,
    @SerializedName("isAvailable") val isAvailable: Boolean = true,
    @SerializedName("slug") val slug: String? = null
) {
    val categoriesSafe: List<ContentCategory>
        get() = categories.orEmpty()
    val authorsSafe: List<ContentAuthor>
        get() = authors.orEmpty()
    val screenshotsSafe: List<ContentScreenshot>
        get() = screenshots.orEmpty()
    val latestFilesSafe: List<ContentFile>
        get() = latestFiles.orEmpty()
}
