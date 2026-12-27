# LeviMC Addon Manager for Android

A modern, high-performance Android application built from scratch with **Kotlin** and **Jetpack Compose** (Material 3) designed to manage Minecraft Bedrock mods (Resource Packs & Behavior Packs) on a per-world basis for the **LeviMC launcher**.

---

## Architecture & Tech Stack

- **UI**: Jetpack Compose, Material 3, Edge-to-Edge with custom Bedrock Obsidian & Emerald dark theme
- **Language**: Kotlin 2.0 with Kotlin Compose compiler plugin
- **Root Shell & Privileged I/O**: `com.github.topjohnwu.libsu:core` & `com.github.topjohnwu.libsu:io` (handles root execution, permission checks, elevated file streaming)
- **Image Loading & Cache**: `io.coil-kt:coil-compose` with privileged image caching to app cache for `pack_icon.png` and `world_icon.jpeg`
- **JSON Serialization**: `com.google.code.gson:gson` with resilient `VersionListDeserializer` (handles integer array versions e.g. `[0, 1, 1]` as well as string/semver formats)
- **Asynchronous Architecture**: Kotlin Coroutines & `StateFlow` reactive MVVM

---

## File System Paths Managed

The app directly manages the LeviMC launcher's internal Bedrock directory (`/data/data/org.levimc.launcher/games/com.mojang/`):

1. **Resource Packs**:
   `/data/data/org.levimc.launcher/games/com.mojang/resource_packs/`
   - Scans subfolders
   - Parses `manifest.json` for UUID, Name, Version, Modules, and Authors
   - Extracts local `pack_icon.png` to internal cache for Coil rendering

2. **Behavior Packs**:
   `/data/data/org.levimc.launcher/games/com.mojang/behavior_packs/`
   - Scans subfolders
   - Parses `manifest.json` for pack details and metadata
   - Extracts local `pack_icon.png`

3. **Worlds Directory**:
   `/data/data/org.levimc.launcher/games/com.mojang/minecraftWorlds/`
   - Scans each world folder
   - Reads `levelname.txt` for human-readable world name
   - Caches `world_icon.jpeg` for world preview
   - Reads, modifies, and atomically overwrites:
     - `world_resource_packs.json`
     - `world_behavior_packs.json`

---

## Privileged Storage Handling (Root / libsu)

Because `/data/data/org.levimc.launcher` is restricted by Android OS UID separation and SELinux policies, standard Android storage permissions cannot access other apps' private directories:
- **Root Shell (`ShellProvider`)**: Uses `libsu` to verify root status and run elevated file commands.
- **Atomic JSON Writes with Safety Backups**: When activating or deactivating mods, the app formats the JSON array, writes to an internal cache temp file, copies to the target path via root, sets appropriate read/write permissions (`chmod 666`), and keeps an automatic `.bak` backup file (`world_resource_packs.json.bak`).
- **SELinux Safe Image Caching**: Third-party image loaders like Coil cannot directly open `/data/data/org.levimc.launcher/` URIs. The repository transparently streams and copies `pack_icon.png` and `world_icon.jpeg` into the app's cache directory (`context.cacheDir`), enabling smooth hardware-accelerated image loading.
- **Customizable Paths**: Users can change or test alternative directory paths via the Settings dialog.

---

## Features

1. **Worlds Dashboard**:
   - Adaptive Grid view of all Minecraft worlds
   - Displays world thumbnails (`world_icon.jpeg`), world name (`levelname.txt`), folder hash, and last modified timestamps
   - Active Resource Pack (`RP`) and Behavior Pack (`BP`) count badges
   - Root access status indicator chip (Root OK vs No Root) with instant refresh

2. **Mod Manager Screen**:
   - Two dedicated tabs: **Resource Packs** and **Behavior Packs**
   - Active count indicators on each tab (e.g. `2 / 8`)
   - **Dynamic Search Bar**: Instant real-time filtering by mod name, author, description, or UUID
   - **Active State Badges & Instant Toggle**: Clear `ACTIVE` badge on enabled mods with a quick Switch to activate/deactivate
   - **Batch Multi-Select Mode**:
     - Checkbox selection on cards
     - "Select All" & "Clear Selection"
     - Floating bottom action bar showing selected count with **Batch Activate** and **Batch Deactivate** buttons
     - Smooth animations and snackbar feedback on changes

---

## Project Structure

```
Addon Manager/
├── app/
│   ├── build.gradle.kts
│   ├── src/
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml
│   │   │   ├── java/com/levimc/addonmanager/
│   │   │   │   ├── BedrockAddonApplication.kt
│   │   │   │   ├── MainActivity.kt
│   │   │   │   ├── data/
│   │   │   │   │   ├── model/
│   │   │   │   │   │   ├── MinecraftWorld.kt
│   │   │   │   │   │   ├── ModPack.kt
│   │   │   │   │   │   ├── PackManifest.kt
│   │   │   │   │   │   ├── PackType.kt
│   │   │   │   │   │   └── WorldPackEntry.kt
│   │   │   │   │   └── source/
│   │   │   │   │       ├── ModRepository.kt
│   │   │   │   │       ├── ShellProvider.kt
│   │   │   │   │       └── StoragePaths.kt
│   │   │   │   └── ui/
│   │   │   │       ├── screens/
│   │   │   │       │   ├── ModManagerScreen.kt
│   │   │   │       │   ├── SettingsDialog.kt
│   │   │   │       │   └── WorldsScreen.kt
│   │   │   │       ├── theme/
│   │   │   │       │   ├── Color.kt
│   │   │   │       │   └── Theme.kt
│   │   │   │       └── viewmodel/
│   │   │   │           └── MainViewModel.kt
│   │   │   └── res/
│   │   └── test/
│   │       └── java/com/levimc/addonmanager/
│   │           └── ModParsingTest.kt
├── gradle/
│   └── libs.versions.toml
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── gradlew
```

---

## How to Build

Run the Gradle wrapper:

```bash
# Build Debug APK
./gradlew assembleDebug

# Run Unit Tests
./gradlew testDebugUnitTest
```

The compiled APK will be located at:
`app/build/outputs/apk/debug/app-debug.apk`
