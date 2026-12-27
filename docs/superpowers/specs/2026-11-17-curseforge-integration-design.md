# CurseForge Integration Design — Addon Manager

**Date:** 2026-11-17
**Status:** Approved for implementation

---

## 1. Intent & Why

Add a full CurseForge browsing + install experience to the Addon Manager, matching LeviDroid's CurseForge page. Users should be able to search addons/maps/texture packs/scripts/skins, filter by category and game version, view details (stats, screenshots, description), pick a file, download it, and have it installed into the launcher's `resource_packs/` or `behavior_packs/` so it appears in the existing Mod Manager and can be activated per-world.

This reuses the app's existing pack-management layer (root I/O, per-world activation, delete/cleanup) — the new code only handles *discovery* and *download*.

---

## 2. Goals / Non-Goals / Anti-Goals

| Goals | Non-Goals | Anti-Goals |
|-------|-----------|------------|
| Search, filter, paginate CurseForge content | Modrinth / other marketplace support | Re-implementing pack activation logic |
| Detail page: stats, WebView description, gallery, file list | Account login / my projects | Supporting non-Bedrock content |
| One-tap download → install into launcher dirs | Background auto-update of installed packs | Running without internet permission |
| Works on rooted + unrooted (install uses root for launcher dirs) | Offline-first caching | Storing API key in repo |

---

## 3. Constraints

- **API Key** lives in `local.properties` as `curseforge.api_key`, injected via `BuildConfig` (same as LeviDroid). No UI for key entry.
- **Internet permission** required in manifest.
- **Root I/O** already handled by `ShellProvider` / `ModRepository` — downloads write to cache, then `ContentArchive.importUri()` (ported/adapted) unpacks into the launcher's `resource_packs/` or `behavior_packs/`.
- **Compose navigation** — new "CurseForge" destination reachable from WorldsScreen (FAB or tab).
- **Min SDK 26, target 35, Kotlin 2.0, Compose BOM 2024.11.00**.
- **Dependencies to add:** OkHttp + Gson (already have Gson), Coil (already have), no new image loader.

---

## 4. Approaches Considered

| Approach | Description | Trade-off | Verdict |
|----------|-------------|-----------|---------|
| **A — Full port (chosen)** | Browse + Detail + Download + Install, all in Compose, wired to existing repo | ~15 new files, largest diff | ✅ Matches "implement its features" |
| B — Focused download only | Search → pick file → download → install | Smaller, loses gallery/filters/detail | ❌ Incomplete |
| C — Shared module | Extract LeviDroid CurseForge into library used by both | Clean long-term, heavy scaffolding now | ❌ Separate repo, over-engineering |

---

## 5. Architecture / Components

```
app/
├── core/curseforge/
│   ├── CurseForgeClient.kt           # OkHttp wrapper, BuildConfig.CURSEFORGE_API_KEY
│   ├── model/
│   │   ├── Content.kt
│   │   ├── ContentFile.kt
│   │   ├── ContentCategory.kt
│   │   ├── ContentScreenshot.kt
│   │   ├── ContentAuthor.kt
│   │   ├── ContentLinks.kt
│   │   ├── ContentAsset.kt
│   │   ├── ContentSearchResponse.kt
│   │   ├── ContentGameVersion.kt
│   │   ├── ModFilesResponse.kt
│   │   ├── Pagination.kt
│   │   └── StringResponse.kt
│   └── CurseForgeRepository.kt       # suspend wrappers + Flow for UI
├── data/source/
│   └── CurseForgeInstaller.kt        # download + ContentArchive.importUri() → launcher dirs
├── ui/screens/
│   ├── CurseForgeBrowseScreen.kt     # search, sort, filter dialog, paginated grid
│   ├── CurseForgeDetailScreen.kt     # stats, WebView (AndroidView), gallery, file picker
│   └── CurseForgeFilePickerDialog.kt # file list → download+install
├── ui/viewmodel/
│   ├── CurseForgeBrowseViewModel.kt
│   └── CurseForgeDetailViewModel.kt
└── navigation/
    └── AppNavHost.kt                 # add route: "curseforge", "curseforge/detail/{contentId}"
```

---

## 6. Data Flow (Key Sequences)

### Browse
```
User query/sort/filter → CurseForgeBrowseViewModel.search()
  → CurseForgeRepository.searchContent() → CurseForgeClient.searchContent()
  → okhttp → api.curseforge.com/v1/mods/search
  → CurseForgeSearchResponse → Flow<List<Content>> → UI (LazyVerticalGrid)
```

### Detail
```
User taps Content → NavController.navigate("curseforge/detail/$id")
  → CurseForgeDetailViewModel.loadContent(id) → getContentDescription() + getModFiles()
  → UI: stats, WebView (HTML from description), screenshot gallery, file list
```

### Install
```
User picks ContentFile → CurseForgeInstaller.downloadAndInstall(file)
  1. Download to cache (OkHttp, progress callback)
  2. ContentArchive.importUri(context, cacheFileUri, worldsDir, resourcePacksDir, behaviorPacksDir, skinsDir, false, progress)
  3. On success → snackbar "Installed X resource packs, Y behavior packs"
  4. Refresh ModRepository.loadAvailablePacks() so new pack appears in ModManagerScreen
```

---

## 7. UI/UX Details

- **Browse:** Search bar + sort dropdown (Popular / Downloads / Updated / Name) + filter button (class radio, category checkboxes, game-version checkboxes with show-more). Paginated grid (20/page) with prev/next footer. Empty/retry states.
- **Detail:** Toolbar with back + browser link. Hero icon. Stats row (downloads, likes, updated). Categories chips. Tab row: Description (WebView) / Gallery (screenshots + extracted YouTube). File list dialog: version, game versions, file size, dependencies. Download progress indicator.
- **Theme:** Existing `ObsidianBackground`, `EmeraldPrimary`, `BedrockGold`, `BedrockRedstone`, `TextPrimary/Secondary/Muted`. Reuse `AsyncImage` + Coil for icons/screenshots.

---

## 8. What's Left to the Builder

- Port the 10 model classes (straightforward `@Serializable` data classes + Gson annotations).
- `CurseForgeClient`: suspend/flow API over OkHttp, error handling for 401/403/rate-limit.
- `CurseForgeRepository`: exposes `searchContent`, `getCategories`, `getGameVersions`, `getContentDescription`, `getModFiles` as `suspend` + `Flow`.
- `CurseForgeInstaller`: wraps download + `ContentArchive.importUri()` (port from LeviDroid or call via JNI-style if kept in Java). The key hook: after import, call `ModRepository.loadAvailablePacks()` to refresh the Mod Manager.
- Two Compose screens + two ViewModels + navigation wiring.
- Add `INTERNET` permission to manifest.
- `local.properties` entry for `curseforge.api_key` (user provides value).
- `build.gradle.kts` deps: `okhttp`, `okio`, `androidx.lifecycle:lifecycle-viewmodel-compose` (already), `androidx.activity:activity-compose` (already).

---

## 9. Approval

Approved by user on 2026-11-17. Proceed to implementation plan.