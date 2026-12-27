<<<<<<< Updated upstream
# Addon Manager for Android
=======
# Bedrock Addons Manager for Android
>>>>>>> Stashed changes

A modern Android application built with **Kotlin** and **Jetpack Compose** (Material 3) for managing Minecraft Bedrock Resource Packs, Behavior Packs, and Skin Packs on a per-world basis, with built-in **CurseForge** browsing and installation.

## Architecture & Tech Stack

- **UI**: Jetpack Compose, Material 3, Edge-to-Edge, Navigation Compose bottom bar, and customizable theming (including AMOLED black mode persisted with DataStore)
- **Language**: Kotlin 2.0.21 with Compose compiler plugin (minSdk 26, targetSdk/compileSdk 35)
- **Root Shell & Privileged I/O**: `com.github.topjohnwu.libsu:core` & `com.github.topjohnwu.libsu:io` (6.0.0) for elevated filesystem access when targeting protected launcher directories, with standard `File` fallback for shared storage
- **Networking**: OkHttp (4.12.0) & Okio (3.9.0) for CurseForge API requests and downloads
- **Image Loading & Cache**: Coil Compose (2.7.0) with internal cache copying (`context.cacheDir`) for `pack_icon.png` and `world_icon.jpeg`
- **Serialization**: Gson (2.11.0)
- **Concurrency & State**: Kotlin Coroutines (1.9.0) & `StateFlow` reactive MVVM

## File System Paths Managed

The app operates on a configurable Minecraft Bedrock `games/com.mojang/` directory (configurable from **Settings**), supporting both root-protected launcher data directories and shared storage:

1. **Resource Packs** (`resource_packs/`): scans subfolders, parses `manifest.json` (UUID, name, version, modules, authors), resolves `.lang` localization strings, and caches `pack_icon.png`.
2. **Behavior Packs** (`behavior_packs/`): scans subfolders, parses `manifest.json` metadata, and caches `pack_icon.png`.
3. **Skin Packs** (`skin_packs/`): exposes the skin packs directory path.
4. **Worlds** (`minecraftWorlds/`): reads `levelname.txt`, caches `world_icon.jpeg`, and reads/updates `world_resource_packs.json` and `world_behavior_packs.json`.

## Storage & Permissions Handling

- **Root Shell (`ShellProvider`)**: Uses `libsu` to verify root status and run elevated operations with separate argument entries (`argv`) when accessing protected `/data/` directories.
- **Shared Storage Fallback**: Uses `MANAGE_EXTERNAL_STORAGE` / legacy read-write permissions when the configured base path lives in shared storage.
- **Safety Backups**: When updating world pack JSON files, `ShellProvider.writeFileText` creates a `.bak` copy (`<file>.bak`) before overwriting and applies readable/writable permissions so the launcher can load changes.
- **SELinux-Safe Image Caching**: Copies `pack_icon.png` and `world_icon.jpeg` into the app's cache directory before passing them to Coil.

## Features

- **Worlds Dashboard**: Grid/list view of local Minecraft worlds with thumbnails, names, folder IDs, active RP/BP counts, and storage/root status feedback.
- **Addons Manager**: Manage Resource Packs and Behavior Packs per world with active counters, search, sorting, instant toggles, and batch multi-select activate/deactivate actions.
- **CurseForge Browser & Installer**: Browse, search, filter by category/game version, view mod details/files, and download & install archives directly into the target Bedrock directory.
- **Settings & Theming**: Configure and validate the target `com.mojang` base path, reset to the default path, check root/storage access status, and customize the app theme.

## CurseForge API Configuration

The app reads `CURSEFORGE_API_KEY` from the environment (e.g., CI/GitHub Actions) or `curseforge.api_key` in `local.properties` (never commit secrets to Git):

```properties
curseforge.api_key=YOUR_CURSEFORGE_API_KEY
```

Without a key configured, local world and addon management still work, while CurseForge requests display an inline configuration prompt.

## Project Structure

```text
Addon Manager/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/bedrock/addonsmanager/
│       │   │   ├── BedrockAddonApplication.kt
│       │   │   ├── MainActivity.kt
│       │   │   ├── core/curseforge/
│       │   │   │   ├── CurseForgeClient.kt
│       │   │   │   ├── CurseForgeRepository.kt
│       │   │   │   └── model/
│       │   │   ├── data/
│       │   │   │   ├── model/
│       │   │   │   └── source/
│       │   │   │       ├── ConcurrentMap.kt
│       │   │   │       ├── ContentArchive.kt
│       │   │   │       ├── ContentFiles.kt
│       │   │   │       ├── CurseForgeInstaller.kt
│       │   │   │       ├── ModRepository.kt
│       │   │   │       ├── ShellProvider.kt
│       │   │   │       └── StoragePaths.kt
│       │   │   └── ui/
│       │   │       ├── components/CommonUi.kt
│       │   │       ├── screens/
│       │   │       │   ├── CurseForgeBrowseScreen.kt
│       │   │       │   ├── CurseForgeDetailScreen.kt
│       │   │       │   ├── ModManagerScreen.kt
│       │   │       │   ├── SettingsScreen.kt
│       │   │       │   └── WorldsScreen.kt
│       │   │       ├── theme/
│       │   │       └── viewmodel/
│       │   └── res/
│       └── test/java/com/bedrock/addonsmanager/
│           ├── ConcurrentMapTest.kt
│           ├── ModManagerLoadingTest.kt
│           ├── ModPackSortingTest.kt
│           └── ModParsingTest.kt
├── gradle/libs.versions.toml
├── build.gradle.kts
├── settings.gradle.kts
└── gradlew
```

## How to Build

```bash
# Build Debug APK
./gradlew assembleDebug

# Run Unit Tests
./gradlew testDebugUnitTest
```

The compiled debug APK is written to:
`app/build/outputs/apk/debug/app-debug.apk`
