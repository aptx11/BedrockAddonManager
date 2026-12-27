# Minecraft Mod Manager Refactoring & Performance Optimization Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Eliminate freezing, crashes, and OOM errors when loading and searching 250+ Minecraft mods by optimizing file I/O with `libsu`'s `SuFile`, configuring Coil image memory caching/downsampling, debouncing search flow off the Main Thread with `StateFlow`, and marking Compose UI data models stable.

**Architecture:** 
1. **Data Layer (`ModRepository`, `ShellProvider`):** Replace sequential `Shell.cmd` calls with `SuFile` batch I/O operations and bounded coroutine parallelism on `Dispatchers.IO`.
2. **ViewModel Layer (`MainViewModel`):** Separate raw query input from search results, processing search filtering asynchronously on `Dispatchers.Default` using a debounced `StateFlow` pipeline.
3. **App & UI Layer (`BedrockAddonApplication`, `ModManagerScreen`, `WorldsScreen`, Models):** Configure Coil `ImageLoaderFactory` with strict memory cache limits and bitmap downsampling (128x128). Annotate data classes with `@Immutable` and use stable keys/lambdas in `LazyColumn`.

**Tech Stack:** Kotlin, Jetpack Compose, Kotlin Coroutines & Flow, AndroidX Lifecycle & ViewModel, `libsu` (Root I/O), Coil Compose, Gson.

**Spec:** Refactor performance, threading, image loading, and search state management for Minecraft Bedrock Mod Manager (LeviMC Launcher target paths).

## Global Constraints
- Target paths: `/data/data/org.levimc.launcher/games/com.mojang/`
- All directory operations must be off the Main Thread (`Dispatchers.IO`).
- Search filtering must execute on `Dispatchers.Default` with 300ms debounce.
- Images decoded via Coil must be constrained to prevent `OutOfMemoryError` (OOM).
- Compose UI components must avoid redundant recompositions.

## Review Focus
- **250+ directory scans:** File I/O must complete in under 1 second without ANR or thread starvation.
- **Rapid typing in search bar:** Search field typing must be smooth (60fps), debounced by 300ms, and filtering must run on `Dispatchers.Default`.
- **Image memory consumption:** Thumbnail loading for 250+ mods must use downsampled bitmaps (128x128) and Coil memory cache without crashing with OOM.
- **Batch operations:** Activating/deactivating multiple mods must update JSON manifests atomically and reflect immediately in UI state.
- **Root access fallback:** Graceful error messaging if root access is denied or `SuFile` encounters permission issues.

---

### Task 1: Add `@Immutable` annotations to domain models

**Files:**
- Modify: `app/src/main/java/com/levimc/addonmanager/data/model/ModPack.kt`
- Modify: `app/src/main/java/com/levimc/addonmanager/data/model/MinecraftWorld.kt`
- Modify: `app/src/main/java/com/levimc/addonmanager/data/model/WorldPackEntry.kt`

**Interfaces:**
- Produces: `@Immutable` annotated data classes for Compose stability.

- [ ] **Step 1: Add `@Immutable` annotation to `ModPack`, `MinecraftWorld`, and `WorldPackEntry`**

```kotlin
package com.levimc.addonmanager.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class ModPack(...)
```

- [ ] **Step 2: Verify code builds cleanly**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Commit model updates**

```bash
git add app/src/main/java/com/levimc/addonmanager/data/model/
git commit -m "refactor: mark domain model classes @Immutable for Compose performance"
```

---

### Task 2: Optimize Root File I/O with `SuFile` in `ShellProvider` & `ModRepository`

**Files:**
- Modify: `app/src/main/java/com/levimc/addonmanager/data/source/ShellProvider.kt`
- Modify: `app/src/main/java/com/levimc/addonmanager/data/source/ModRepository.kt`

**Interfaces:**
- Consumes: `com.topjohnwu.superuser.io.SuFile`
- Produces: High-performance `loadAvailablePacks()` and `loadWorlds()` using `SuFile` and `Dispatchers.IO` with bounded coroutine parallelism.

- [ ] **Step 1: Refactor `ShellProvider.kt` to use `SuFile` for file reading and image caching**

Add `readSuFileText` and `copySuImageToCache` using `SuFile` and `SuFileInputStream` instead of spawning shell `cat` and `cp` processes for each file.

```kotlin
suspend fun readSuFileText(filePath: String): String? = withContext(Dispatchers.IO) {
    try {
        val suFile = com.topjohnwu.superuser.io.SuFile(filePath)
        if (!suFile.exists() || !suFile.isFile) return@withContext null
        suFile.inputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (e: Exception) {
        Log.e(TAG, "Failed reading SuFile $filePath", e)
        null
    }
}
```

- [ ] **Step 2: Refactor `ModRepository.loadAvailablePacks` and `loadWorlds` in `ModRepository.kt`**

Use `SuFile(packsDir).listFiles()` to inspect pack directories in a single operation. Use coroutines with `async` on `Dispatchers.IO` to read `manifest.json` files concurrently.

```kotlin
val packsDirFile = com.topjohnwu.superuser.io.SuFile(packsDir)
val packFolders = packsDirFile.listFiles() ?: emptyArray()

val packs = coroutineScope {
    packFolders.map { folder ->
        async(Dispatchers.IO) {
            // Read manifest and cache icon using SuFile
        }
    }.awaitAll().filterNotNull()
}
```

- [ ] **Step 3: Verify build and test compilation**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit I/O optimization**

```bash
git add app/src/main/java/com/levimc/addonmanager/data/source/
git commit -m "perf: optimize root file I/O using SuFile and coroutine parallelism"
```

---

### Task 3: Configure Coil Image Loader with Memory Cache & Bitmap Downsampling

**Files:**
- Modify: `app/src/main/java/com/levimc/addonmanager/BedrockAddonApplication.kt`
- Modify: `app/src/main/java/com/levimc/addonmanager/ui/screens/ModManagerScreen.kt`
- Modify: `app/src/main/java/com/levimc/addonmanager/ui/screens/WorldsScreen.kt`

**Interfaces:**
- Consumes: Coil `ImageLoaderFactory`, `MemoryCache`, `DiskCache`
- Produces: Low-memory footprint thumbnail rendering with automatic downsampling to 128x128.

- [ ] **Step 1: Implement `ImageLoaderFactory` in `BedrockAddonApplication.kt`**

Configure memory cache (25% app memory), disk cache (50MB limit), and `allowRgb565(true)` to prevent `OutOfMemoryError`.

```kotlin
class BedrockAddonApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(50 * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .allowRgb565(true)
            .build()
    }
}
```

- [ ] **Step 2: Update `AsyncImage` calls in `ModManagerScreen.kt` and `WorldsScreen.kt` with explicit size constraint**

Pass `ImageRequest.Builder(LocalContext.current).data(File(path)).size(128, 128).crossfade(true).build()` to `AsyncImage` model.

- [ ] **Step 3: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit image loading optimizations**

```bash
git add app/src/main/java/com/levimc/addonmanager/
git commit -m "perf: configure Coil ImageLoader with memory cache and 128x128 downsampling"
```

---

### Task 4: Refactor `MainViewModel` for Reactive Debounced Search & Asynchronous State Flow

**Files:**
- Modify: `app/src/main/java/com/levimc/addonmanager/ui/viewmodel/MainViewModel.kt`

**Interfaces:**
- Consumes: Kotlin `StateFlow`, `combine`, `debounce(300L)`, `flowOn(Dispatchers.Default)`
- Produces: Asynchronous debounced search filtering off the Main Thread.

- [ ] **Step 1: Restructure ViewModel state flows**

Extract `searchQuery`, `selectedTab`, `resourcePacks`, `behaviorPacks` into separate internal state flows, and expose `filteredPacks` as a debounced `StateFlow` running on `Dispatchers.Default`.

```kotlin
private val _searchQuery = MutableStateFlow("")
val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

@OptIn(FlowPreview::class)
val filteredPacks: StateFlow<List<ModPack>> = combine(
    _searchQuery.debounce(300L).onStart { emit("") },
    _selectedTab,
    _resourcePacks,
    _behaviorPacks
) { query, tab, resPacks, behPacks ->
    val packs = if (tab == PackType.RESOURCE) resPacks else behPacks
    if (query.isBlank()) {
        packs
    } else {
        val q = query.trim().lowercase()
        packs.filter { pack ->
            pack.name.lowercase().contains(q) ||
            pack.description.lowercase().contains(q) ||
            pack.uuid.lowercase().contains(q) ||
            pack.authors.any { author -> author.lowercase().contains(q) }
        }
    }
}.flowOn(Dispatchers.Default)
.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
```

- [ ] **Step 2: Update UI state binding in ViewModel methods**

Ensure search input updates `_searchQuery` instantly for crisp UI feedback, while background flow performs search computations off the UI thread.

- [ ] **Step 3: Verify build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit ViewModel refactoring**

```bash
git add app/src/main/java/com/levimc/addonmanager/ui/viewmodel/
git commit -m "refactor: debounce search query and execute search filtering on Dispatchers.Default"
```

---

### Task 5: Optimize Compose UI List Rendering and Event Callbacks

**Files:**
- Modify: `app/src/main/java/com/levimc/addonmanager/ui/screens/ModManagerScreen.kt`

**Interfaces:**
- Consumes: `filteredPacks` flow from ViewModel, `remember` callbacks.
- Produces: Smooth 60fps scrolling and list updates in `ModManagerScreen`.

- [ ] **Step 1: Collect `filteredPacks` as state in `ModManagerScreen.kt`**

```kotlin
val filteredPacks by viewModel.filteredPacks.collectAsState()
```

- [ ] **Step 2: Wrap item click listeners in `remember` or method references inside `ModPackCard`**

Prevent recreating lambda instances on every recomposition.

- [ ] **Step 3: Run project build and verify everything compiles without warnings**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

- [ ] **Step 4: Commit UI performance enhancements**

```bash
git add app/src/main/java/com/levimc/addonmanager/ui/screens/
git commit -m "perf: optimize LazyColumn recompositions with stable keys and remembered callbacks"
```
