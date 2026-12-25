# DWG Pro Editor (Ram Drawing)

An offline-first native Android CAD viewer & editor (`com.dwgpro.editor`) built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Room**, **DataStore**, and **Storage Access Framework (SAF)**.

> **Note:** The Android package / `applicationId` is `com.dwgpro.editor`. The current launcher label in `strings.xml` / `metadata.json` is **Ram Drawing** (update both if you prefer **DWG Pro Editor** on the home screen).

---

## Features

- **Home Dashboard & File Browser** — New drawing creation, SAF file picker for DXF/DWG import, search & format filters (`ALL` / `DXF` / `DWG`), pinned files, rename, duplicate, delete, and generated CAD thumbnails.
- **Full-Screen 2D CAD Editor** — Dark `#05070A` drafting canvas with adaptive grid, UCS origin triad, multi-touch pinch-zoom & pan, stylus support, crosshair cursor with dynamic coordinate readout, OSNAP glyphs, selection grips, rubberband live previews, long-press context menu, and hardware keyboard shortcuts (`Ctrl+Z`, `Ctrl+Y`, `Ctrl+S`, `Del`, `Esc`, `Enter`).
- **Command Line Interface** — AutoCAD-style command aliases (`L`, `PL`, `C`, `A`, `REC`, `POL`, `EL`, `SPL`, `H`, `M`, `CO`, `RO`, `MI`, `SC`, `TR`, `EX`, `O`, `F`, `CHA`, `J`, `X`, `E`, `DIM`, `T`, `DI`, `Z`, etc.) plus absolute (`100,50`), relative (`@50,25`), and polar (`@100<45`) coordinate input.
- **14 Draw Commands** — Line, Polyline, Circle, Arc, Rectangle, Polygon, Ellipse, Spline, Point, Ray, XLine, Donut, Hatch, Boundary.
- **18 Modify Commands** — Move, Copy, Rotate, Mirror, Scale, Stretch, Trim, Extend, Offset, Fillet, Chamfer, Break, Join, Explode, Array (Rectangular & Polar), Align, Lengthen, Erase.
- **Annotations & Dimensions** — Linear, Aligned, Angular, Radius, Diameter, Arc Length, Ordinate, Baseline, Continue, Text, MText, Leader, MLeader.
- **Layer Manager & Properties Inspector** — Create, rename, delete, set active, ACI color picker, linetypes, lineweights, transparency/opacity slider, freeze/thaw, lock/unlock, show/hide, and entity property overrides.
- **Precision Snapping & Measurements** — OSNAP (Endpoint, Midpoint, Center, Intersection, Perpendicular, Tangent, Nearest), Grid Snap, Ortho Mode, Polar Tracking, Distance/Area/Angle/Coordinates readout, and live unit conversion (`mm`, `cm`, `m`, `in`, `ft`).
- **Blocks & Quick Select** — Insert built-in architectural/mechanical blocks (`DOOR_90`, `WINDOW_120`, `HEX_BOLT`, `NORTH_ARROW`), create custom blocks from selection, Hatch pattern manager, and selection filters.
- **3D CAD Workspace** — Interactive depth-sorted 3D viewport with orbit/pan/zoom, view presets (`SW/SE/NE/NW Iso`, `Top`, `Front`, `Right`), Extrude, Revolve, Sweep, Loft, PressPull, Union/Subtract/Intersect tags, 3D rotate/move, and wireframe toggle.
- **Export & Print** — Save/Export standards-compliant **DXF R2010 (`AC1024`)**, vector **PDF** (`A4`–`A1` / `Letter`, monochrome or dark blueprint, optional title block), high-res **PNG** (`1920×1080`), share via `FileProvider`, and print via Android `PrintManager`.
- **Theming & Adaptive UI** — Dark, Light, and System theme modes persisted in DataStore, plus responsive tablet layouts (`BoxWithConstraints` 2-column grid on wide screens).
- **Offline Reliability** — Room metadata catalog, local `.dxf` files in `filesDir`, periodic autosave recovery snapshots, and undo/redo history (up to 60 steps).

---

## Project Structure

```text
app/src/main/java/com/example/
├── CadApplication.kt           # Manual AppContainer DI (Room + Repositories)
├── MainActivity.kt             # Edge-to-edge Compose Navigation & ACTION_VIEW intents
├── cad/
│   ├── model/                  # Primitives, CadEntity sealed hierarchy, CadDocument, CadTool
│   ├── engine/                 # CadGeometry, OsnapEngine, CadModifyOps, CadCommandParser, Cad3DEngine
│   └── io/                     # DxfParser, DxfWriter, DwgEngine (+ DwgSdkAdapter), CadExportEngine, CadSampleDrawings
├── data/                       # Room DrawingRecord/CadDao/CadDatabase, DrawingRepository, SettingsRepository
└── ui/
    ├── theme/                  # Color.kt, Type.kt (Space Grotesk, Inter, JetBrains Mono), Theme.kt (Dark/Light/System)
    ├── viewmodel/              # HomeViewModel, CadEditorViewModel, SettingsViewModel
    ├── canvas/                 # CadViewportCanvas (2D), Cad3DViewportCanvas (3D)
    ├── components/             # DrawingCard, CadPanels (Layer Manager, Properties, Measure, Tools, Help)
    └── screens/                # Splash, Home, FileBrowser, CadEditor, Workspace3D, ExportPrint, Settings
app/src/test/java/com/example/
└── CadEngineUnitTest.kt        # DXF roundtrip, DWG header parser, geometry, modify ops, OSNAP, CLI & units tests
```

---

## Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3 + Navigation Compose
- **Architecture:** MVVM with `StateFlow` & `collectAsStateWithLifecycle`
- **Persistence:** Room (SQLite) + Preferences DataStore + Local DXF files + Android SAF
- **Imaging & Export:** Coil, Android `PdfDocument`, `PrintManager`, `FileProvider`
- **Build System:** Gradle Kotlin DSL (`.gradle.kts`) with Version Catalog (`gradle/libs.versions.toml`)

---

## DWG Engine & Native `.dwg` Editing (`DwgSdkAdapter`)

- **DXF (ASCII R2010 / `AC1024`):** Fully native offline read & write preserving layers, ACI colors, linetypes, lineweights, blocks, dimensions, text, hatches, and coordinates.
- **DWG (Proprietary AutoCAD Binary Format):** Built-in authentic binary header inspection (`AC1009`–`AC1032`) and embedded PNG preview thumbnail extraction.
- **Full Native Binary `.dwg` R/W:** Requires linking a licensed native SDK (such as the **ODA Drawings SDK** via C++/JNI) and implementing the `DwgSdkAdapter` interface in:
  ```text
  app/src/main/java/com/example/cad/io/DwgEngine.kt
  ```

---

## Building Locally

### In Android Studio
1. Open the repository root in a recent **Android Studio** version supporting JDK 17 and Gradle 9.x.
2. Let Gradle sync automatically.
3. Select a physical device or emulator (`minSdk 24`) and click **Run**.

### Via Gradle CLI
```bash
chmod +x gradlew

# Run unit tests
./gradlew testDebugUnitTest

# Build Debug APK
./gradlew assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build Release APK (signed with your upload keystore)
KEYSTORE_PATH=/path/to/my-upload-key.jks \
STORE_PASSWORD=your_store_password \
KEY_PASSWORD=your_key_password \
./gradlew assembleRelease
```

---

## Downloading APKs from GitHub Actions

1. Push to `main`/`master`, open a Pull Request, or trigger **Android CI/CD** manually from the **Actions** tab (`workflow_dispatch`).
2. Wait for the **Test & Build APKs** job to finish with a green checkmark.
3. Open the workflow run and scroll to the **Artifacts** section:
   - `dwg-pro-editor-debug-apk` — Installable Debug APK (`app-debug.apk`).
   - `dwg-pro-editor-release-signed-apk` — Signed Release APK (when GitHub Secrets below are configured), or `dwg-pro-editor-release-ci-apk` (CI-only temporary signing key if secrets are omitted).
4. If unit tests fail, check the `unit-test-reports` artifact for detailed HTML/XML test results.

### Optional GitHub Secrets for Production Release Signing
In your repository **Settings → Secrets and variables → Actions**, add:
- `RELEASE_KEYSTORE_BASE64` — Base64-encoded `.jks` upload keystore (`base64 -w 0 my-upload-key.jks`)
- `RELEASE_STORE_PASSWORD` — Keystore password
- `RELEASE_KEY_PASSWORD` — Key password for alias `upload`
