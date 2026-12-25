package com.dwgpro.engine

import java.nio.charset.StandardCharsets

/** Compatibility classification for a detected binary DWG header signature. */
enum class DwgCompatibilityStatus {
    SUPPORTED_READ_WRITE,
    SUPPORTED_READ_ONLY,
    REQUIRES_CONVERSION,
    UNSUPPORTED_OR_CORRUPT
}

/**
 * Full version matrix entry for a DWG drawing header.
 * Separates detected binary signature from active SDK capabilities so users never see
 * misleading "supported" claims when no native SDK binary is linked.
 */
data class DwgVersionInfo(
    val signature: String,
    val autoCadRelease: String,
    val isKnownDwgSignature: Boolean,
    val odaSupportedRead: Boolean,
    val odaSupportedWrite: Boolean,
    val libreDwgSupportedRead: Boolean,
    val libreDwgSupportedWrite: Boolean,
    val activeBackendReadSupported: Boolean,
    val activeBackendWriteSupported: Boolean,
    val requiresConversion: Boolean,
    val status: DwgCompatibilityStatus,
    val notes: String
)

data class DwgHeaderMetadata(
    val versionInfo: DwgVersionInfo,
    val maintenanceVersion: Int,
    val codePage: Int,
    val fileSizeBytes: Long,
    val hasPreviewSentinel: Boolean,
    val previewOffset: Long,
    val rawHeaderHex: String
)

object DwgVersionDetector {

    private data class ReleaseSpec(
        val release: String,
        val odaRead: Boolean,
        val odaWrite: Boolean,
        val libreRead: Boolean,
        val libreWrite: Boolean
    )

    private val KNOWN_RELEASES: Map<String, ReleaseSpec> = linkedMapOf(
        "AC1004" to ReleaseSpec("AutoCAD R9", odaRead = true, odaWrite = true, libreRead = false, libreWrite = false),
        "AC1006" to ReleaseSpec("AutoCAD R10", odaRead = true, odaWrite = true, libreRead = false, libreWrite = false),
        "AC1009" to ReleaseSpec("AutoCAD R11/R12", odaRead = true, odaWrite = true, libreRead = false, libreWrite = false),
        "AC1012" to ReleaseSpec("AutoCAD R13", odaRead = true, odaWrite = true, libreRead = true, libreWrite = false),
        "AC1014" to ReleaseSpec("AutoCAD R14", odaRead = true, odaWrite = true, libreRead = true, libreWrite = false),
        "AC1015" to ReleaseSpec("AutoCAD 2000–2002", odaRead = true, odaWrite = true, libreRead = true, libreWrite = true),
        "AC1018" to ReleaseSpec("AutoCAD 2004–2006", odaRead = true, odaWrite = true, libreRead = true, libreWrite = false),
        "AC1021" to ReleaseSpec("AutoCAD 2007–2009", odaRead = true, odaWrite = true, libreRead = true, libreWrite = false),
        "AC1024" to ReleaseSpec("AutoCAD 2010–2012", odaRead = true, odaWrite = true, libreRead = true, libreWrite = false),
        "AC1027" to ReleaseSpec("AutoCAD 2013–2017", odaRead = true, odaWrite = true, libreRead = true, libreWrite = false),
        "AC1032" to ReleaseSpec("AutoCAD 2018–2024+", odaRead = true, odaWrite = true, libreRead = true, libreWrite = false)
    )

    val supportedOdaVersions: List<String> = KNOWN_RELEASES.keys.toList()

    /** AutoCAD DWG embedded thumbnail preview sentinel (16 bytes). */
    val PREVIEW_SENTINEL: ByteArray = byteArrayOf(
        0x1F, 0x25, 0x6D, 0x07,
        0xD4.toByte(), 0x36, 0x28, 0x28,
        0x9D.toByte(), 0x57, 0xCA.toByte(), 0x3F,
        0x9D.toByte(), 0x44, 0x10, 0x2B
    )

    fun detectFromBytes(
        headerBytes: ByteArray,
        fileSizeBytes: Long = headerBytes.size.toLong(),
        backendKind: DwgBackendKind = DwgBackendKind.UNLINKED
    ): DwgResult<DwgHeaderMetadata> {
        if (headerBytes.size < 6) {
            return DwgResult.Failure(
                DwgEngineError.CorruptedDrawing(
                    "File is too small (${headerBytes.size} bytes) to contain a valid 6-byte DWG version signature."
                )
            )
        }
        val sig = String(headerBytes, 0, 6, StandardCharsets.US_ASCII)
        if (!sig.startsWith("AC") || sig.drop(2).any { !it.isDigit() }) {
            return DwgResult.Failure(
                DwgEngineError.CorruptedDrawing(
                    "Invalid DWG header signature '${sig.replace(Regex("[^\\x20-\\x7E]"), "?")}' (expected ACxxxx)."
                )
            )
        }

        val info = evaluateSignature(sig, backendKind)
        val maintenance = if (headerBytes.size > 11) headerBytes[11].toInt() and 0xFF else 0
        val codePage = if (headerBytes.size > 20) {
            (headerBytes[19].toInt() and 0xFF) or ((headerBytes[20].toInt() and 0xFF) shl 8)
        } else 0
        val previewOffset = if (headerBytes.size >= 17 && sig >= "AC1012") {
            (headerBytes[13].toLong() and 0xFFL) or
                ((headerBytes[14].toLong() and 0xFFL) shl 8) or
                ((headerBytes[15].toLong() and 0xFFL) shl 16) or
                ((headerBytes[16].toLong() and 0xFFL) shl 24)
        } else 0L
        val rawHex = headerBytes.take(16).joinToString(" ") { "%02X".format(it) }

        return DwgResult.Success(
            DwgHeaderMetadata(
                versionInfo = info,
                maintenanceVersion = maintenance,
                codePage = codePage,
                fileSizeBytes = fileSizeBytes,
                hasPreviewSentinel = previewOffset in 17L until fileSizeBytes,
                previewOffset = previewOffset,
                rawHeaderHex = rawHex
            )
        )
    }

    fun evaluateSignature(
        signature: String,
        backendKind: DwgBackendKind = DwgBackendKind.UNLINKED
    ): DwgVersionInfo {
        val normalized = signature.trim().uppercase()
        val spec = KNOWN_RELEASES[normalized]
        if (spec == null) {
            return DwgVersionInfo(
                signature = normalized,
                autoCadRelease = "Unknown / Newer DWG Format",
                isKnownDwgSignature = false,
                odaSupportedRead = false,
                odaSupportedWrite = false,
                libreDwgSupportedRead = false,
                libreDwgSupportedWrite = false,
                activeBackendReadSupported = false,
                activeBackendWriteSupported = false,
                requiresConversion = true,
                status = DwgCompatibilityStatus.UNSUPPORTED_OR_CORRUPT,
                notes = "Signature '$normalized' is not in the known AC1004–AC1032 matrix."
            )
        }

        val activeRead = when (backendKind) {
            DwgBackendKind.ODA_DRAWINGS_SDK -> spec.odaRead
            DwgBackendKind.LIBREDWG_GPLV3 -> spec.libreRead
            DwgBackendKind.UNLINKED -> false
        }
        val activeWrite = when (backendKind) {
            DwgBackendKind.ODA_DRAWINGS_SDK -> spec.odaWrite
            DwgBackendKind.LIBREDWG_GPLV3 -> spec.libreWrite
            DwgBackendKind.UNLINKED -> false
        }

        val status = when {
            activeRead && activeWrite -> DwgCompatibilityStatus.SUPPORTED_READ_WRITE
            activeRead && !activeWrite -> DwgCompatibilityStatus.SUPPORTED_READ_ONLY
            backendKind == DwgBackendKind.UNLINKED -> DwgCompatibilityStatus.REQUIRES_CONVERSION
            else -> DwgCompatibilityStatus.REQUIRES_CONVERSION
        }

        val notes = when (backendKind) {
            DwgBackendKind.ODA_DRAWINGS_SDK ->
                "${spec.release}: full ODA round-trip read/write supported (requires active commercial license)."
            DwgBackendKind.LIBREDWG_GPLV3 ->
                if (spec.libreRead && !spec.libreWrite) {
                    "${spec.release}: LibreDWG reads natively; writing is limited/experimental — convert or use ODA SDK for safe AC1032 round-trip saves."
                } else if (spec.libreRead) {
                    "${spec.release}: LibreDWG read/write supported (GPLv3 obligations apply)."
                } else {
                    "${spec.release}: not supported by LibreDWG — requires ODA SDK or DXF conversion."
                }
            DwgBackendKind.UNLINKED ->
                "${spec.release}: valid DWG header detected, but no native SDK binary is linked. Link ODA Drawings SDK (commercial) or LibreDWG (GPLv3), or convert to DXF."
        }

        return DwgVersionInfo(
            signature = normalized,
            autoCadRelease = spec.release,
            isKnownDwgSignature = true,
            odaSupportedRead = spec.odaRead,
            odaSupportedWrite = spec.odaWrite,
            libreDwgSupportedRead = spec.libreRead,
            libreDwgSupportedWrite = spec.libreWrite,
            activeBackendReadSupported = activeRead,
            activeBackendWriteSupported = activeWrite,
            requiresConversion = !activeRead,
            status = status,
            notes = notes
        )
    }

    fun isValidDwgSignature(bytes: ByteArray): Boolean {
        if (bytes.size < 6) return false
        val sig = String(bytes, 0, 6, StandardCharsets.US_ASCII)
        return KNOWN_RELEASES.containsKey(sig)
    }

    fun isAsciiDxfPayload(sample: ByteArray): Boolean {
        val text = String(sample, 0, minOf(sample.size, 4096), StandardCharsets.UTF_8)
        val hasSection = text.contains("SECTION") && text.contains("HEADER")
        val hasAcadVer = text.contains("\$ACADVER")
        val hasEntities = text.contains("ENTITIES")
        val startsWithGroupCode = text.trimStart().startsWith("0") || text.trimStart().startsWith("999")
        return startsWithGroupCode && (hasSection || hasAcadVer || hasEntities)
    }

    fun isPdfPayload(sample: ByteArray): Boolean {
        if (sample.size < 5) return false
        return String(sample, 0, 5, StandardCharsets.US_ASCII) == "%PDF-"
    }
}
