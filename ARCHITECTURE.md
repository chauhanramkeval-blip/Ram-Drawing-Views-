# Architecture — DWG Pro Editor (Ram Drawing)

This document describes the modular multi-module Android architecture and the Phase 1 DWG engine integration layer.

## Module Layout

```text
Ram Drawing/
├── :app         # Jetpack Compose + Material 3 UI, ViewModels, Room catalog, DataStore, DXF R2010 I/O
└── :dwg-engine  # Genuine DWG CAD engine integration layer (Kotlin + optional NDK/CMake/JNI bridge)
```

## Module 1 — `:dwg-engine` Components

| Component | File | Responsibility |
| --- | --- | --- |
| **Engine Lifecycle** | `DwgEngineManager.kt` | Initializes the active backend (`ODA_DRAWINGS_SDK`, `LIBREDWG_GPLV3`, or `UNLINKED`), checks ABI compatibility, and exposes live `StateFlow<DwgEngineDiagnostics>`. |
| **Backend Contract** | `DwgEngine.kt` | `DwgEngineBackend` interface plus `OdaNativeBackend`, `LibreDwgNativeBackend`, and `UnlinkedDwgBackend`. |
| **DWG Database** | `DwgDatabase.kt` | Unified façade over `DwgDocument` with bounded undo/redo snapshots (up to 60 steps), space switching, extents, and drawing summary. |
| **DWG Reader** | `DwgFileReader.kt` | Android SAF (`content://`) safe streaming reader via `ContentResolver` + header/version inspection + table readers. |
| **DWG Writer** | `DwgFileWriter.kt` | Temp-file write + strict binary `ACxxxx` validation (refuses ASCII DXF renamed as `.dwg`) + atomic file replacement. |
| **DWG Renderer** | `DwgRenderer.kt` | Viewport-culled, LOD-filtered render commands respecting layer visibility/freeze, BYLAYER color, transparency (0–90%), lineweight, linetype, and Model/Paper space. |
| **Entity Manager** | `DwgEntityManager.kt` | Queries, filtering (type/layer/space/bounds), hit testing, batch CRUD, selection, transforms (move/copy/rotate/scale/trim/extend/offset), and proxy preservation. |
| **Layer Manager** | `DwgLayerManager.kt` | Create, delete (protects `"0"` and active layer), rename (cascades entity reassignment), set current, ACI/ARGB color, lineweight, linetype, transparency, lock/unlock, freeze/thaw, show/hide, isolate/unisolate, and filters. |
| **Block Manager** | `DwgBlockManager.kt` | Create block (normalized to base point), insert with attributes, edit, delete unused, block library, XREF attach/bind/detach, and image underlay references. |
| **Version Detector** | `DwgVersionDetector.kt` | Detects `AC1004`–`AC1032` binary headers and reports active backend read/write compatibility honestly. |
| **Converter** | `DwgConverter.kt` | `DWG↔DXF`, `DWG→PDF`, embedded PNG preview extraction, and strict output signature validation. |
| **Error Handler** | `DwgErrorHandler.kt` | Typed `DwgEngineError` covering all 11 failure states (`MissingSdk`, `InvalidLicense`, `UnsupportedVersion`, `CorruptedDrawing`, `FailedOpen`, `FailedRender`, `FailedSave`, `MissingNativeLibrary`, `AbiIncompatibility`, `MemoryLimitation`, `InvalidOutput`). |
| **Native JNI Bridge** | `DwgNativeBridge.kt` + `src/main/cpp/` | Safe `libdwgengine.so` loader + CMake/C++17 boundary for optional licensed ODA Drawings SDK or GPLv3 LibreDWG builds. |

## Honesty & Licensing Contract

- No fake or simulated DWG binary engine is used.
- DXF files are **never** renamed to `.dwg`.
- Default Gradle and GitHub Actions builds succeed cleanly with `UnlinkedDwgBackend`, reporting `DwgEngineError.MissingSdk` for native binary decode/save operations until an authorized SDK binary is supplied.
- Never commit commercial SDK archives, license keys, or release signing keystores to Git.
- See [`dwg-engine/README_SDK_SETUP.md`](dwg-engine/README_SDK_SETUP.md) for ODA Drawings SDK and LibreDWG setup instructions.

## Incremental Delivery Phases

1. **Phase 1 (Current):** Real DWG Engine Integration (`:dwg-engine` module, Database/Entity/Layer/Block managers, native bridge, diagnostics, tests) — *complete at adapter/architecture level; awaits user-supplied SDK binary + license for live AC1032 round-trip*.
2. **Phase 2:** DWG Reader, Renderer & Writer native hook binding (once SDK binaries are linked).
3. **Phase 3:** DXF Support & Conversion (`DWG↔DXF` pipeline, batch conversion).
4. **Phase 4:** Complete 2D Drawing & Modify Commands (`MLINE`, `REVCLOUD`, `PEDIT`, `REVERSE`, etc.).
5. **Phase 5:** Command Line & Dynamic Length/Angle Input refinements.
6. **Phase 6:** Layers, Dimensions, Text & Blocks UI parity.
7. **Phase 7:** OSNAP, Measurement & Properties Inspector enhancements.
8. **Phase 8:** 3D CAD Modeling kernel evaluation & enhancements.
9. **Phase 9:** Printing, Export & Advanced Features.
10. **Phase 10:** Testing, Optimization & Signed Release APK.
