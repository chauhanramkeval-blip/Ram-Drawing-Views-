# `:dwg-engine` — Native DWG SDK Setup & Licensing Guide

This module provides the clean-architecture Kotlin + Android NDK/CMake/JNI engine layer for **DWG Pro Editor / Ram Drawing**.

By default, the project builds cleanly **without** any proprietary SDK binaries or native toolchain requirements. When no authorized native SDK binary is linked, `:dwg-engine` uses `UnlinkedDwgBackend` and explicitly returns `DwgEngineError.MissingSdk` rather than faking binary DWG parsing or renaming DXF files to `.dwg`.

---

## 1. Engine Comparison & Licensing

| Engine | Android NDK & ABIs | DWG Versions | Read / Write | License Requirement |
| --- | --- | --- | --- | --- |
| **ODA Drawings SDK** *(Primary)* | Official Android NDK (Clang/CMake). `arm64-v8a` (default), `armeabi-v7a`, `x86`, `x86_64` | `AC1004` (R9) through `AC1032` (AutoCAD 2018–2024+) | Full round-trip Read + Write, 2D + 3D Solids/Surfaces/Meshes, Proxy Preservation | **Paid annual commercial ODA membership** (corporate evaluation available directly from Open Design Alliance; no public Maven artifact) |
| **LibreDWG** *(Secondary)* | Cross-compile from C source via Android NDK | `AC1012`–`AC1032` | Good reading; AC1032 writing is limited / experimental | **GNU GPLv3** — distributing a linked APK requires releasing the full application under GPLv3 |

---

## 2. Missing External Requirements (Required to Enable Native AC1032 Round-Trip)

No proprietary SDK binaries, licenses, or precompiled `.so` libraries are included in this repository. To activate real native binary DWG reading/editing/saving, obtain **one** of the following directly from the official vendor/project:

1. **Primary (Recommended for commercial/Play Store apps): ODA Drawings SDK**
   - Obtain an official Android NDK SDK package and activation license directly through Open Design Alliance membership.
   - Do **not** commit licensed SDK archives, headers, `.so` files, or license keys into a public Git repository.
2. **Secondary (Open-source GPLv3 apps only): LibreDWG**
   - Cross-compile `libredwg.so` for Android `arm64-v8a` using the Android NDK toolchain and confirm your app complies with GNU GPLv3 terms.

---

## 3. Enabling Native Compilation via Gradle

The default ABI filter is `arm64-v8a` to keep APK size reasonable. You can override it with `-PdwgAbiFilters=...`.

### Option A — ODA Drawings SDK
1. Extract your licensed ODA Drawings SDK Android package locally (outside git).
2. Bind your exact release-specific ODA host-services initialization, read, write, DXF export, and PDF export calls inside:
   - `dwg-engine/src/main/cpp/dwg-engine-bridge.cpp`
   - `dwg-engine/src/main/cpp/CMakeLists.txt` (link the exact `.so`/`.a` library names from your ODA package)
3. Pass your runtime activation payload securely from app secrets/configuration into `DwgEngineManager.initialize(context, odaLicensePayload)` — never hardcode license keys in source files.
4. Build with:
   ```bash
   ./gradlew :app:assembleDebug \
     -PenableOdaNative=true \
     -PodaSdkDir=/absolute/path/to/oda-sdk \
     -PdwgAbiFilters=arm64-v8a
   ```

### Option B — LibreDWG (GNU GPLv3)
1. Place headers under `<LIBREDWG_DIR>/include/` and `libredwg.so` under `<LIBREDWG_DIR>/lib/arm64-v8a/libredwg.so`.
2. Bind LibreDWG's C calls (`dwg_read_file` / `dwg_write_dxf`) inside `dwg-engine/src/main/cpp/dwg-engine-bridge.cpp`.
3. Build with:
   ```bash
   ./gradlew :app:assembleDebug \
     -PenableLibreDwgNative=true \
     -PlibreDwgDir=/absolute/path/to/libredwg-android \
     -PdwgAbiFilters=arm64-v8a
   ```

---

## 4. Architecture Overview

- `DwgEngineManager.kt` — Singleton lifecycle manager & live diagnostics (`StateFlow<DwgEngineDiagnostics>`)
- `DwgEngine.kt` — `DwgEngineBackend` contract + `OdaNativeBackend`, `LibreDwgNativeBackend`, `UnlinkedDwgBackend`
- `DwgFileReader.kt` — Android `ContentResolver` (`content://`) streaming reader + table accessors
- `DwgFileWriter.kt` — Temp-file + strict DWG validation + atomic replacement (refuses DXF-as-DWG)
- `DwgDocument.kt` — Editable CAD database (CRUD, selection, move/copy/rotate/scale/trim/extend/offset, layers, spaces)
- `DwgEntity.kt` — 2D (`LINE`..`BLOCK_REF`), 3D (`SOLID_3D`..`REGION`), and `UnsupportedProxyEntity` round-trip preservation
- `DwgLayer.kt` / `DwgBlock.kt` — Layers, linetypes, text styles, dimension styles, layouts, blocks & attributes
- `DwgRenderer.kt` — Viewport culling, LOD filtering, BYLAYER styling, Model/Paper Space render commands
- `DwgConverter.kt` — `DWG↔DXF`, `DWG→PDF`, embedded preview export & strict output signature checks
- `DwgVersionDetector.kt` — `AC1004`–`AC1032` detection & active-backend read/write matrix
- `DwgErrorHandler.kt` — All 11 typed `DwgEngineError` failure classes
- `DwgNativeBridge.kt` — Safe `libdwgengine.so` JNI loader with ABI mismatch detection

---

## 5. CI / GitHub Actions Verification

Run unit tests for both modules without requiring proprietary SDKs:
```bash
./gradlew :dwg-engine:testDebugUnitTest :app:testDebugUnitTest
```
