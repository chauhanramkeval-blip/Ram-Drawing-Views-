package com.dwgpro.engine

import java.io.File

/** Genuine CAD backend categories supported by :dwg-engine's adapter architecture. */
enum class DwgBackendKind(
    val displayName: String,
    val licenseSummary: String
) {
    ODA_DRAWINGS_SDK(
        displayName = "ODA Drawings SDK (Open Design Alliance)",
        licenseSummary = "Commercial annual ODA membership required (60-day corporate evaluation available)"
    ),
    LIBREDWG_GPLV3(
        displayName = "LibreDWG (GNU GPLv3)",
        licenseSummary = "Free open-source C library; linking into a distributed APK requires releasing the app under GPLv3"
    ),
    UNLINKED(
        displayName = "No Native DWG SDK Linked",
        licenseSummary = "Header inspection & DXF workflows active; link ODA SDK or LibreDWG for binary DWG decode/save"
    )
}

data class DwgEngineCapabilities(
    val backendKind: DwgBackendKind,
    val isNativeBinaryLinked: Boolean,
    val supportsNativeRead: Boolean,
    val supportsNativeWrite: Boolean,
    val supportsAc1032RoundTrip: Boolean,
    val supports3DSolids: Boolean,
    val supportsProxyPreservation: Boolean,
    val supportedVersions: List<String>,
    val supportedAbis: List<String>,
    val commercialLicenseRequired: Boolean,
    val statusDetail: String
)

/**
 * Backend contract implemented by genuine native SDK adapters (ODA Drawings SDK / LibreDWG)
 * or the honest diagnostic [UnlinkedDwgBackend] when no SDK binary is bundled.
 */
interface DwgEngineBackend {
    val kind: DwgBackendKind
    val capabilities: DwgEngineCapabilities

    fun initialize(licensePayload: String): DwgResult<Unit>
    fun shutdown()
    fun openFile(localFile: File): DwgResult<DwgDocument>
    fun saveFile(document: DwgDocument, tempOutputFile: File, targetVersion: String): DwgResult<Unit>
    fun convertDwgToDxf(inputDwg: File, outputDxf: File): DwgResult<Unit>
    fun convertDxfToDwg(inputDxf: File, outputDwg: File, targetVersion: String): DwgResult<Unit>
    fun exportPdf(document: DwgDocument, outputPdf: File): DwgResult<Unit>
    fun closeDocument(document: DwgDocument)
}

/** Adapter for a locally linked, commercially licensed ODA Drawings SDK Android build. */
class OdaNativeBackend : DwgEngineBackend {
    override val kind = DwgBackendKind.ODA_DRAWINGS_SDK

    override val capabilities = DwgEngineCapabilities(
        backendKind = kind,
        isNativeBinaryLinked = DwgNativeBridge.isLibraryLoaded && DwgNativeBridge.backendId() == "oda_sdk",
        supportsNativeRead = DwgNativeBridge.isInitialized(),
        supportsNativeWrite = DwgNativeBridge.isInitialized(),
        supportsAc1032RoundTrip = DwgNativeBridge.isInitialized(),
        supports3DSolids = DwgNativeBridge.isInitialized(),
        supportsProxyPreservation = true,
        supportedVersions = DwgVersionDetector.supportedOdaVersions,
        supportedAbis = DwgNativeBridge.configuredAbis,
        commercialLicenseRequired = true,
        statusDetail = "ODA Drawings SDK adapter (requires licensed SDK binaries + activation payload)."
    )

    override fun initialize(licensePayload: String): DwgResult<Unit> {
        if (licensePayload.isBlank()) {
            return DwgResult.Failure(
                DwgEngineError.InvalidLicense(
                    "ODA Drawings SDK requires a non-empty activation/license payload supplied securely at runtime."
                )
            )
        }
        return DwgNativeBridge.initialize(licensePayload).map { Unit }
    }

    override fun shutdown() = DwgNativeBridge.shutdown()

    override fun openFile(localFile: File): DwgResult<DwgDocument> {
        val header = DwgFileReader.readHeaderFromFile(localFile, kind)
            .let { if (it is DwgResult.Failure) return it else (it as DwgResult.Success).value }
        return when (val openRes = DwgNativeBridge.openDwg(localFile.absolutePath)) {
            is DwgResult.Success -> DwgResult.Success(
                DwgDocument(
                    fileName = localFile.name,
                    nativeHandleId = openRes.value,
                    headerMetadata = header
                )
            )
            is DwgResult.Failure -> openRes
        }
    }

    override fun saveFile(document: DwgDocument, tempOutputFile: File, targetVersion: String): DwgResult<Unit> {
        val handle = document.nativeHandleId
            ?: return DwgResult.Failure(
                DwgEngineError.FailedSave("Document '${document.fileName}' has no active native ODA handle.")
            )
        return DwgNativeBridge.saveDwg(handle, tempOutputFile.absolutePath, targetVersion)
    }

    override fun convertDwgToDxf(inputDwg: File, outputDxf: File): DwgResult<Unit> =
        DwgNativeBridge.convertDwgToDxf(inputDwg.absolutePath, outputDxf.absolutePath)

    override fun convertDxfToDwg(inputDxf: File, outputDwg: File, targetVersion: String): DwgResult<Unit> =
        DwgResult.Failure(
            DwgEngineError.MissingSdk(
                "Bind release-specific ODA DXF import + writeFile call in dwg-engine-bridge.cpp for DXF→DWG ($targetVersion)."
            )
        )

    override fun exportPdf(document: DwgDocument, outputPdf: File): DwgResult<Unit> =
        DwgResult.Failure(
            DwgEngineError.MissingSdk(
                "Bind release-specific ODA PDF export module in dwg-engine-bridge.cpp."
            )
        )

    override fun closeDocument(document: DwgDocument) {
        document.nativeHandleId = null
    }
}

/** Adapter for a locally cross-compiled GPLv3 LibreDWG native library. */
class LibreDwgNativeBackend : DwgEngineBackend {
    override val kind = DwgBackendKind.LIBREDWG_GPLV3

    override val capabilities = DwgEngineCapabilities(
        backendKind = kind,
        isNativeBinaryLinked = DwgNativeBridge.isLibraryLoaded && DwgNativeBridge.backendId() == "libredwg_gplv3",
        supportsNativeRead = DwgNativeBridge.isInitialized(),
        supportsNativeWrite = false, // AC1032 write is limited/experimental in LibreDWG
        supportsAc1032RoundTrip = false,
        supports3DSolids = false,
        supportsProxyPreservation = false,
        supportedVersions = listOf("AC1012", "AC1014", "AC1015", "AC1018", "AC1021", "AC1024", "AC1027", "AC1032"),
        supportedAbis = DwgNativeBridge.configuredAbis,
        commercialLicenseRequired = false,
        statusDetail = "LibreDWG (GNU GPLv3): read-focused; AC1032 writing is experimental and requires GPLv3 compliance if bundled."
    )

    override fun initialize(licensePayload: String): DwgResult<Unit> =
        DwgNativeBridge.initialize(licensePayload).map { Unit }

    override fun shutdown() = DwgNativeBridge.shutdown()

    override fun openFile(localFile: File): DwgResult<DwgDocument> {
        val header = DwgFileReader.readHeaderFromFile(localFile, kind)
            .let { if (it is DwgResult.Failure) return it else (it as DwgResult.Success).value }
        if (!header.versionInfo.libreDwgSupportedRead) {
            return DwgResult.Failure(
                DwgEngineError.UnsupportedVersion(
                    detectedVersion = header.versionInfo.signature,
                    supportedRange = "AC1012–AC1032 (LibreDWG)"
                )
            )
        }
        return when (val openRes = DwgNativeBridge.openDwg(localFile.absolutePath)) {
            is DwgResult.Success -> DwgResult.Success(
                DwgDocument(
                    fileName = localFile.name,
                    nativeHandleId = openRes.value,
                    headerMetadata = header
                )
            )
            is DwgResult.Failure -> openRes
        }
    }

    override fun saveFile(document: DwgDocument, tempOutputFile: File, targetVersion: String): DwgResult<Unit> {
        if (!targetVersion.equals("AC1015", ignoreCase = true)) {
            return DwgResult.Failure(
                DwgEngineError.UnsupportedVersion(
                    detectedVersion = targetVersion,
                    supportedRange = "AC1015 only (experimental in LibreDWG); use ODA Drawings SDK for AC1032 round-trip saving"
                )
            )
        }
        val handle = document.nativeHandleId
            ?: return DwgResult.Failure(DwgEngineError.FailedSave("No active LibreDWG document handle."))
        return DwgNativeBridge.saveDwg(handle, tempOutputFile.absolutePath, targetVersion)
    }

    override fun convertDwgToDxf(inputDwg: File, outputDxf: File): DwgResult<Unit> =
        DwgNativeBridge.convertDwgToDxf(inputDwg.absolutePath, outputDxf.absolutePath)

    override fun convertDxfToDwg(inputDxf: File, outputDwg: File, targetVersion: String): DwgResult<Unit> =
        DwgResult.Failure(
            DwgEngineError.UnsupportedVersion(
                detectedVersion = targetVersion,
                supportedRange = "LibreDWG DXF→DWG is experimental; use ODA Drawings SDK for production DWG output"
            )
        )

    override fun exportPdf(document: DwgDocument, outputPdf: File): DwgResult<Unit> =
        DwgResult.Failure(
            DwgEngineError.MissingSdk("LibreDWG does not include a built-in PDF plotting engine.")
        )

    override fun closeDocument(document: DwgDocument) {
        document.nativeHandleId = null
    }
}

/**
 * Default backend active when neither ODA Drawings SDK nor LibreDWG binaries are linked.
 * Explicitly fails binary decode/save operations with [DwgEngineError.MissingSdk] instead of
 * fabricating fake CAD entities or renaming DXF files to `.dwg`.
 */
class UnlinkedDwgBackend : DwgEngineBackend {
    override val kind = DwgBackendKind.UNLINKED

    override val capabilities = DwgEngineCapabilities(
        backendKind = kind,
        isNativeBinaryLinked = false,
        supportsNativeRead = false,
        supportsNativeWrite = false,
        supportsAc1032RoundTrip = false,
        supports3DSolids = false,
        supportsProxyPreservation = true,
        supportedVersions = emptyList(),
        supportedAbis = DwgNativeBridge.configuredAbis,
        commercialLicenseRequired = false,
        statusDetail = "No native DWG SDK linked. Install ODA Drawings SDK (commercial) or LibreDWG (GPLv3) per dwg-engine/README_SDK_SETUP.md."
    )

    override fun initialize(licensePayload: String): DwgResult<Unit> =
        DwgResult.Failure(DwgEngineError.MissingSdk())

    override fun shutdown() = Unit

    override fun openFile(localFile: File): DwgResult<DwgDocument> =
        DwgResult.Failure(DwgEngineError.MissingSdk())

    override fun saveFile(document: DwgDocument, tempOutputFile: File, targetVersion: String): DwgResult<Unit> =
        DwgResult.Failure(
            DwgEngineError.MissingSdk(
                "Refusing to write fake DWG binary '$targetVersion': no genuine CAD SDK is linked."
            )
        )

    override fun convertDwgToDxf(inputDwg: File, outputDxf: File): DwgResult<Unit> =
        DwgResult.Failure(DwgEngineError.MissingSdk())

    override fun convertDxfToDwg(inputDxf: File, outputDwg: File, targetVersion: String): DwgResult<Unit> =
        DwgResult.Failure(DwgEngineError.MissingSdk())

    override fun exportPdf(document: DwgDocument, outputPdf: File): DwgResult<Unit> =
        DwgResult.Failure(DwgEngineError.MissingSdk())

    override fun closeDocument(document: DwgDocument) {
        document.nativeHandleId = null
    }
}
