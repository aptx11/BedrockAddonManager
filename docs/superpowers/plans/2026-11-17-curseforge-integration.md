# CurseForge Integration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add full CurseForge browsing, detail viewing, and one-tap install to Addon Manager, matching LeviDroid's CurseForge page functionality.

**Architecture:** Layered — OkHttp/Gson client → Repository (suspend + Flow) → ViewModels → Compose screens → Installer (download + ContentArchive.importUri → launcher dirs). Reuses existing `ModRepository` for post-install refresh. Navigation via Compose NavHost.

**Tech Stack:** Kotlin 2.0, Jetpack Compose Material 3, OkHttp 4.12, Gson 2.11, Coil 2.7, libsu 6.0, Coroutines/Flow, AndroidX Navigation Compose.

**Spec:** `docs/superpowers/specs/2026-11-17-curseforge-integration-design.md`

---

## Global Constraints

- Min SDK 26, Target SDK 35, Compile SDK 35
- Kotlin 2.0.21, Compose Compiler 1.5.14, Compose BOM 2024.11.00
- Dependencies in `gradle/libs.versions.toml` — do not add versions inline
- API key from `local.properties` → `curseforge.api_key` → `BuildConfig.CURSEFORGE_API_KEY` (same pattern as LeviDroid)
- All network on IO dispatcher; UI state via `StateFlow`/`MutableStateFlow`
- Root I/O via existing `ShellProvider` / `ModRepository` — do not duplicate
- Theme tokens: `ObsidianBackground`, `ObsidianSurface`, `ObsidianSurfaceVariant`, `EmeraldPrimary`, `EmeraldDark`, `EmeraldLight`, `BedrockGold`, `BedrockRedstone`, `TextPrimary`, `TextSecondary`, `TextMuted`
- Internet permission required in manifest
- Package: `com.bedrock.addonsmanager`

---

## Review Focus

| Input / Condition | Expected Behavior | Owner Task |
|-------------------|-------------------|------------|
| API key missing / invalid (401/403) | Snackbar "CurseForge API key missing or invalid — check local.properties" on browse screen; no crash | Task 3 |
| Empty search + no filters → page 1 | Loads first 20 results sorted by popularity desc | Task 4 |
| Multi-category + multi-version filter | Client merges sub-requests, deduplicates by content ID, sorts client-side | Task 3 |
| Content with no screenshots | Gallery tab hidden; Description tab full-width | Task 6 |
| Downloaded .mcpack/.mcaddon nested inside zip | `ContentArchive.importUri` unpacks recursively; all packs installed | Task 8 |
| Install succeeds | New pack appears in Mod Manager immediately; `ModRepository.loadAvailablePacks()` refreshed | Task 8 |
| WebView description with YouTube iframe | Iframe extracted → video item in gallery; WebView loads sanitized HTML | Task 6 |
| No internet / timeout | Snackbar "Network error — check connection"; retry button on browse | Task 4 |
| **Rate limit (HTTP 429) with `Retry-After` header** | Client parses header, throws with retry seconds; UI shows "Rate limited — retry after Xs" with retry button | Task 3 |
| **`downloadUrl == null` (third-party disabled)** | Falls back to `/files/{fileId}/download-url`; if still null, dialog shows "Third-party download disabled by author" + "Open in Browser" button | Task 5, Task 7 |
| **WebView `javaScriptEnabled = false`** | Description HTML renders without JS execution; no XSS from untrusted CurseForge HTML | Task 7 |
| **WebView destroyed in `onRelease`** | No memory leak; WebView properly cleaned up on recompose/navigate away | Task 7 |
| **Filename path traversal in `file.fileName`** | `File(name).name` strips directory components before writing to cache | Task 5 |

---

## File Map (Created / Modified)

| File | Role |
|------|------|
| `app/src/main/AndroidManifest.xml` | Add `INTERNET` permission |
| `gradle/libs.versions.toml` | Add `okhttp`, `okio` versions |
| `app/build.gradle.kts` | Add OkHttp deps |
| `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/CurseForgeClient.kt` | OkHttp API client |
| `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/*.kt` | 10 model classes |
| `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/CurseForgeRepository.kt` | Suspend/Flow wrapper |
| `app/src/main/java/com/bedrock/addonsmanager/data/source/CurseForgeInstaller.kt` | Download + import |
| `app/src/main/java/com/bedrock/addonsmanager/ui/viewmodel/CurseForgeBrowseViewModel.kt` | Browse screen state |
| `app/src/main/java/com/bedrock/addonsmanager/ui/viewmodel/CurseForgeDetailViewModel.kt` | Detail screen state |
| `app/src/main/java/com/bedrock/addonsmanager/ui/screens/CurseForgeBrowseScreen.kt` | Browse UI |
| `app/src/main/java/com/bedrock/addonsmanager/ui/screens/CurseForgeDetailScreen.kt` | Detail UI |
| `app/src/main/java/com/bedrock/addonsmanager/ui/screens/CurseForgeFilePickerDialog.kt` | File picker dialog |
| `app/src/main/java/com/bedrock/addonsmanager/ui/navigation/AppNavHost.kt` | Add routes |
| `app/src/main/java/com/bedrock/addonsmanager/MainActivity.kt` | Wire NavHost |
| `app/src/main/java/com/bedrock/addonsmanager/ui/screens/WorldsScreen.kt` | Add CurseForge entry point |

---

### Task 1: Gradle Deps + Manifest + BuildConfig

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Produces: `libs.okhttp`, `libs.okio` available; `INTERNET` permission; `BuildConfig.CURSEFORGE_API_KEY` string

- [ ] **Step 1.1: Add versions to libs.versions.toml**

```toml
okhttp = "4.12.0"
okio = "3.9.0"
```

- [ ] **Step 1.2: Add deps to app/build.gradle.kts**

```kotlin
implementation(libs.okhttp)
implementation(libs.okio)
```

- [ ] **Step 1.3: Add BuildConfig field for API key in app/build.gradle.kts**

```kotlin
android {
    defaultConfig {
        buildConfigField("String", "CURSEFORGE_API_KEY", "\"\"")
    }
}
```

And in `buildTypes.debug` and `.release`:
```kotlin
buildConfigField("String", "CURSEFORGE_API_KEY", "\"${curseForgeApiKey}\"")
```
where `curseForgeApiKey` is read from `local.properties` (`curseforge.api_key`, default `""`).

- [ ] **Step 1.4: Add INTERNET permission to AndroidManifest.xml**

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

- [ ] **Step 1.5: Verify compile**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 2: CurseForge Model Classes (10 files)

**Files:**
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/Content.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentFile.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentCategory.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentScreenshot.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentAuthor.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentLinks.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentAsset.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentSearchResponse.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ContentGameVersion.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/ModFilesResponse.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/Pagination.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/model/StringResponse.kt`

**Interfaces:**
- Produces: Plain data classes with `@SerializedName` (Gson) matching LeviDroid's JSON field names. **No `@Serializable` (Kotlinx)**, **no `: Parcelable`** — navigation passes `contentId: Int` only, full `Content` is fetched on detail screen.

- [ ] **Step 2.1: Write `Content.kt`**

```kotlin
data class Content(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String?,
    @SerializedName("links") val links: ContentLinks?,
    @SerializedName("summary") val summary: String?,
    @SerializedName("status") val status: Int,
    @SerializedName("downloadCount") val downloadCount: Long,
    @SerializedName("thumbsUpCount") val thumbsUpCount: Long,
    @SerializedName("categories") val categories: List<ContentCategory> = emptyList(),
    @SerializedName("authors") val authors: List<ContentAuthor> = emptyList(),
    @SerializedName("logo") val logo: ContentAsset?,
    @SerializedName("screenshots") val screenshots: List<ContentScreenshot> = emptyList(),
    @SerializedName("latestFiles") val latestFiles: List<ContentFile> = emptyList(),
    @SerializedName("dateModified") val dateModified: String?
)
```

- [ ] **Step 2.2: Write `ContentFile.kt`**

```kotlin
data class ContentFile(
    @SerializedName("id") val id: Int,
    @SerializedName("modId") val modId: Int,
    @SerializedName("displayName") val displayName: String?,
    @SerializedName("fileName") val fileName: String?,
    @SerializedName("hashes") val hashes: List<FileHash> = emptyList(),
    @SerializedName("fileDate") val fileDate: String?,
    @SerializedName("downloadUrl") val downloadUrl: String?,
    @SerializedName("gameVersions") val gameVersions: List<String> = emptyList(),
    @SerializedName("dependencies") val dependencies: List<FileDependency> = emptyList(),
    @SerializedName("modules") val modules: List<FileModule> = emptyList()
)

data class FileHash(@SerializedName("value") val value: String, @SerializedName("algo") val algo: Int)
data class FileDependency(@SerializedName("modId") val modId: Int)
data class FileModule(@SerializedName("name") val name: String?, @SerializedName("fingerprint") val fingerprint: Long)
```

- [ ] **Step 2.3: Write remaining 8 model files** (same pattern — `ContentCategory`, `ContentScreenshot`, `ContentAuthor`, `ContentLinks`, `ContentAsset`, `ContentSearchResponse`, `ContentGameVersion`, `ModFilesResponse`, `Pagination`, `StringResponse`)

- [ ] **Step 2.4: Verify compile**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 3: CurseForgeClient (OkHttp wrapper)

**Files:**
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/CurseForgeClient.kt`

**Interfaces:**
- Consumes: `BuildConfig.CURSEFORGE_API_KEY`, model classes
- Produces:
  - `suspend fun searchContent(...) : ContentSearchResponse`
  - `suspend fun getCategories() : List<ContentCategory>`
  - `suspend fun getGameVersions() : List<ContentGameVersion>`
  - `suspend fun getContentDescription(contentId: Int) : String`
  - `suspend fun getModFiles(modId: Int, index: Int, pageSize: Int) : ModFilesResponse`
  - `suspend fun getModDetails(modId: Int) : Content` (GET `/v1/mods/{modId}`)
  - `suspend fun getFileDownloadUrl(modId: Int, fileId: Int) : String?` (GET `/v1/mods/{modId}/files/{fileId}/download-url`)
- Throws: `IOException` on network/HTTP error; 401/403 wrapped with clear message; **429 (rate limit) → `IOException("Rate limited — retry after $retryAfterSeconds s")`** with `Retry-After` header parsing

- [ ] **Step 3.1: Write failing test for searchContent** (unit test with MockWebServer)

```kotlin
@Test
fun searchContent_returnsParsedResponse() {
    // MockWebServer enqueue JSON -> call client.searchContent -> assert fields
}
```

- [ ] **Step 3.2: Implement `CurseForgeClient`**

Key points:
- Singleton via `object CurseForgeClient`
- `private val client = OkHttpClient.Builder().connectTimeout(30s).readTimeout(30s).build()`
- `private val gson = GsonBuilder().setLenient().create()`
- `BASE_URL = "https://api.curseforge.com"`
- `GAME_ID_MINECRAFT = 78022`
- Sort constants: `SORT_POPULARITY = "2"`, `SORT_LAST_UPDATED = "3"`, `SORT_NAME = "4"`, `SORT_TOTAL_DOWNLOADS = "6"`
- `searchContent`: builds query with `gameId`, `sortField`, `sortOrder`, `index`, `pageSize`, optional `searchFilter`, `classId`, `categoryId`, `gameVersion`; header `x-api-key` = `BuildConfig.CURSEFORGE_API_KEY`; header `Accept: application/json`
- Multi-filter merge: if >1 category or >1 version, fan out sub-requests (same as LeviDroid), merge + dedupe by `id`, client-side sort per `sortField`
- `getCategories`: GET `/v1/categories?gameId=78022`
- `getGameVersions`: GET `/v1/games/78022/versions` → extract `versions` list from first item
- `getContentDescription`: GET `/v1/mods/{id}/description` → parse `StringResponse.data`
- `getModFiles`: GET `/v1/mods/{id}/files?index={index}&pageSize={pageSize}`
- **`getModDetails(modId)`: GET `/v1/mods/{modId}` → parse `Content` (used by detail screen since nav only passes `contentId`)**
- **`getFileDownloadUrl(modId, fileId)`: GET `/v1/mods/{modId}/files/{fileId}/download-url` → parse `StringResponse.data` (fallback when `ContentFile.downloadUrl == null`)**
- Error handling:
  - 401/403 → `IOException("CurseForge API key missing or invalid (HTTP $code)")`
  - **429 → parse `Retry-After` header (seconds or HTTP-date), throw `IOException("Rate limited — retry after ${retryAfterSeconds}s")`**
  - other non-2xx → `IOException("Unexpected HTTP $code")`

- [ ] **Step 3.3: Run test**

Run: `./gradlew testDebugUnitTest --tests "*CurseForgeClientTest*"`
Expected: PASS

- [ ] **Step 3.4: Verify compile**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 4: CurseForgeRepository (suspend + Flow)

**Files:**
- Create: `app/src/main/java/com/bedrock/addonsmanager/core/curseforge/CurseForgeRepository.kt`

**Interfaces:**
- Consumes: `CurseForgeClient`
- Produces:
  - `suspend fun searchContent(query: String, classId: Int, categoryIds: List<Int>, gameVersions: List<String>, page: Int, pageSize: Int, sortField: String, sortOrder: String): Result<ContentSearchResponse>`
  - `suspend fun getCategories(): Result<List<ContentCategory>>`
  - `suspend fun getGameVersions(): Result<List<String>>` (flattened versions list, sorted desc)
  - `suspend fun getContentDescription(contentId: Int): Result<String>`
  - `suspend fun getModFiles(modId: Int, index: Int, pageSize: Int): Result<ModFilesResponse>`
  - `suspend fun getModDetails(modId: Int): Result<Content>` (for detail screen)
  - `suspend fun getFileDownloadUrl(modId: Int, fileId: Int): Result<String?>` (fallback for null downloadUrl)
  - `fun searchContentFlow(...): Flow<Result<ContentSearchResponse>>` (for UI pagination)

- [ ] **Step 4.1: Write `CurseForgeRepository`**

Wrap each client call in `withContext(Dispatchers.IO)` and `Result` catching. `getGameVersions` flattens `ContentGameVersion.versions`, sorts descending (semver-aware). `searchContentFlow` emits each page as user scrolls (simple wrapper around suspend fn).

- [ ] **Step 4.2: Verify compile**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 5: CurseForgeInstaller (download + import)

**Files:**
- Create: `app/src/main/java/com/bedrock/addonsmanager/data/source/CurseForgeInstaller.kt`

**Interfaces:**
- Consumes: `Context`, `ShellProvider`, `StoragePaths`, `CurseForgeClient` (for fallback download URL), `ContentArchive` logic (ported or delegated)
- Produces:
  - `suspend fun downloadAndInstall(context: Context, file: ContentFile, progress: (Int) -> Unit): Result<InstallResult>`
  - `data class InstallResult(val resourcePacks: Int, val behaviorPacks: Int, val skinPacks: Int, val worlds: Int, val warnings: List<String>)`

- [ ] **Step 5.1: Port `ContentArchive.importUri` logic to Kotlin**

Create `ContentArchive.kt` (or inline in installer) with:
- `importUri(context, uri, worldsDir, resourcePacksDir, behaviorPacksDir, skinPacksDir, worldOnly, progress)`
- Handles `.mcpack`, `.mcaddon`, `.zip`, nested archives
- Uses `ShellProvider` for root dirs (worlds, resource_packs, behavior_packs, skin_packs from `StoragePaths`)
- Returns `InstallResult` with counts + warnings

- [ ] **Step 5.2: Implement `CurseForgeInstaller.downloadAndInstall`**

1. **Resolve download URL:** if `file.downloadUrl` is null/blank, call `CurseForgeClient.getFileDownloadUrl(file.modId, file.id)`; if still null, return `Result.failure(IOException("Third-party download disabled by author"))`
2. **Sanitize filename:** `val safeName = File(file.fileName ?: "content.zip").name` — strip path traversal
3. Download to cache dir (`context.cacheDir/curseforge_downloads/$safeName`) via OkHttp with progress callback
4. On success, `ContentArchive.importUri(context, cacheFile.toUri(), worldsDir, resourcePacksDir, behaviorPacksDir, skinPacksDir, false, progress)`
5. Delete cache file
6. Return `InstallResult`

- [ ] **Step 5.3: Verify compile**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 6: CurseForgeBrowseViewModel + Browse Screen

**Files:**
- Create: `app/src/main/java/com/bedrock/addonsmanager/ui/viewmodel/CurseForgeBrowseViewModel.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/ui/screens/CurseForgeBrowseScreen.kt`

**Interfaces:**
- Consumes: `CurseForgeRepository`, `CurseForgeInstaller` (for later nav), `NavController`
- Produces: `UiState` (data class with `contents`, `isLoading`, `error`, `currentPage`, `totalPages`, `query`, `sort`, `classId`, `categoryIds`, `gameVersions`, `filterDialogOpen`)

- [ ] **Step 6.1: Write `CurseForgeBrowseViewModel`**

State:
- `query: String`, `sort: SortOption`, `classId: Int`, `categoryIds: Set<Int>`, `gameVersions: Set<String>`
- `contents: List<Content>`, `currentPage: Int`, `totalPages: Int`
- `isLoading: Boolean`, `error: String?`
- `categories: List<ContentCategory>`, `gameVersionList: List<String>`
- `loadCategories()`, `loadGameVersions()` on init
- `search(resetPage: Boolean)` → calls repository, updates state
- `nextPage()`, `prevPage()`
- `openFilterDialog()`, `applyFilters(classId, categoryIds, gameVersions)`, `clearFilters()`

- [ ] **Step 6.2: Write `CurseForgeBrowseScreen` (Compose)**

Layout:
- TopAppBar: title "CurseForge", search field (debounced 300ms → `viewModel.search(true)`), sort dropdown (Popular/Downloads/Updated/Name), filter button (shows badge count)
- Body: `LazyVerticalGrid` (adaptive min 180dp) of `ContentCard` (icon, name, author, category tag, downloads, updated date)
- Footer: `Prev` / `Page X of Y` / `Next` buttons (disabled when at bounds)
- Empty state: "No content found" + retry
- Error state: inline banner with retry
- Filter dialog (full-screen): radio group for class (Addons/Maps/Texture Packs/Scripts/Skins/All), checkbox list for sub-categories (filtered by class), checkbox list for game versions (show 12 + "Show All" toggle), Apply/Clear buttons

- [ ] **Step 6.3: Verify compile + visual check**

Run: `./gradlew assembleDebug`
Manual: launch, navigate to CurseForge, verify search/filter/pagination

---

### Task 7: CurseForgeDetailViewModel + Detail Screen + File Picker

**Files:**
- Create: `app/src/main/java/com/bedrock/addonsmanager/ui/viewmodel/CurseForgeDetailViewModel.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/ui/screens/CurseForgeDetailScreen.kt`
- Create: `app/src/main/java/com/bedrock/addonsmanager/ui/screens/CurseForgeFilePickerDialog.kt`

**Interfaces:**
- Consumes: `CurseForgeRepository`, `CurseForgeInstaller`, `NavController`, `contentId: Int`
- Produces: `UiState` with `content: Content?`, `descriptionHtml: String?`, `files: List<ContentFile>`, `isLoading`, `downloadingFileId: Int?`, `downloadProgress: Int`

- [ ] **Step 7.1: Write `CurseForgeDetailViewModel`**

- `loadContent(contentId)` → **triple parallel**: `getModDetails(contentId)` + `getContentDescription(contentId)` + `getModFiles(contentId, 0, 50)`
- `descriptionHtml` stored raw; WebView renders it
- `extractYouTubeIds(html)` → list of video items for gallery
- `downloadAndInstall(file)` → sets `downloadingFileId`, calls `CurseForgeInstaller`, on success → snackbar + pop back to browse (or refresh browse)

- [ ] **Step 7.2: Write `CurseForgeDetailScreen` (Compose)**

Layout:
- TopAppBar: back, title (content.name), browser button (opens `content.links?.websiteUrl`)
- Hero: icon (AsyncImage), stats row (downloads, likes, updated), category chips
- TabRow: Description / Gallery (gallery hidden if no screenshots/videos)
- Description: `AndroidView(WebView)` — **`javaScriptEnabled = false`**; load `descriptionHtml` with CSS styling (dark theme, max-width images). **Proper lifecycle: create WebView in factory, destroy in `onRelease` callback.**
- Gallery: `LazyHorizontalGrid` of screenshots; click → fullscreen pager (reuse LeviDroid's viewer pattern or simple dialog with pager)
- Install button (FAB or bottom): opens `CurseForgeFilePickerDialog`

- [ ] **Step 7.3: Write `CurseForgeFilePickerDialog` (Compose Dialog)**

List of `ContentFile` with: displayName, fileDate, gameVersions badges, fileSize (from downloadUrl HEAD or estimate), dependencies count.
- **If `file.downloadUrl` is null and fallback also unavailable → show "Third-party download disabled by author" + "Open in Browser" button (opens `content.links?.websiteUrl`)**
- Click → `viewModel.downloadAndInstall(file)` → progress indicator on row → dismiss on success.

- [ ] **Step 7.4: Verify compile + visual check**

Run: `./gradlew assembleDebug`
Manual: tap content → detail loads → gallery works → pick file → downloads → installs → appears in Mod Manager

---

### Task 8: Navigation Wiring + WorldsScreen Entry Point

**Files:**
- Modify: `app/src/main/java/com/bedrock/addonsmanager/ui/navigation/AppNavHost.kt` (create if not exists, or modify `MainActivity.kt` inline)
- Modify: `app/src/main/java/com/bedrock/addonsmanager/MainActivity.kt`
- Modify: `app/src/main/java/com/bedrock/addonsmanager/ui/screens/WorldsScreen.kt`

**Interfaces:**
- Produces: NavGraph with routes:
  - `"worlds"` (start)
  - `"mod_manager/{worldPath}"`
  - `"curseforge"`
  - `"curseforge/detail/{contentId}"`

- [ ] **Step 8.1: Add Compose Navigation dependency** (already in libs via `activityCompose`/`lifecycleViewModelCompose` — verify `androidx.navigation:navigation-compose` is present; if not, add to `libs.versions.toml` and `app/build.gradle.kts`)

- [ ] **Step 8.2: Create `AppNavHost.kt` or extend `MainActivity.setContent`**

```kotlin
val navController = rememberNavController()
NavHost(navController, "worlds") {
    composable("worlds") { WorldsScreen(...) }
    composable(
        route = "mod_manager/{worldPath}",
        arguments = listOf(navArgument("worldPath") { type = NavType.StringType })
    ) { backStackEntry -> ModManagerScreen(...) }
    composable("curseforge") { CurseForgeBrowseScreen(...) }
    composable(
        route = "curseforge/detail/{contentId}",
        arguments = listOf(navArgument("contentId") { type = NavType.IntType })
    ) { backStackEntry -> CurseForgeDetailScreen(...) }
}
```

- [ ] **Step 8.3: Add CurseForge entry to `WorldsScreen`**

Add FAB or third tab (or bottom bar item) "CurseForge" → `navController.navigate("curseforge")`

- [ ] **Step 8.4: Wire ViewModels via `hiltViewModel()` or `viewModel()`** (use existing pattern: `viewModels()` factory)

- [ ] **Step 8.5: Verify full flow**

Run: `./gradlew assembleDebug`
Manual: Worlds → CurseForge → search → tap → detail → install → back → Mod Manager shows new pack

---

### Task 9: Polish, Edge Cases, Cleanup

**Files:**
- Any created/modified above

**Interfaces:** N/A

- [ ] **Step 9.1: API key missing handling** — on browse load, if `BuildConfig.CURSEFORGE_API_KEY.isBlank()`, show inline banner "Add `curseforge.api_key` to local.properties" instead of empty list
- [ ] **Step 9.2: Network error retry** — all error states show "Retry" button calling the same load fn
- [ ] **Step 9.3: Download progress** — `CurseForgeInstaller` reports bytes → VM updates `downloadProgress` → dialog shows circular progress
- [ ] **Step 9.4: Post-install refresh** — on install success, `ModRepository.loadAvailablePacks()` called (via callback or event bus) so Mod Manager updates without manual refresh
- [ ] **Step 9.5: Remove debug logs** — ensure no `Log.d` with API key
- [ ] **Step 9.6: Run full test suite**

Run: `./gradlew testDebugUnitTest assembleDebug`
Expected: All pass, APK builds

---

## Execution Order

1. Task 1 (deps/manifest) → 2 (models) → 3 (client) → 4 (repo) → 5 (installer) → 6 (browse) → 7 (detail) → 8 (nav) → 9 (polish)

Each task's verify step must pass before the next starts. Tasks 6–8 can be developed in parallel after 5 but must integrate in 8.

---

Plan saved to `docs/superpowers/plans/2026-11-17-curseforge-integration.md`. Please review — does it capture what you want?