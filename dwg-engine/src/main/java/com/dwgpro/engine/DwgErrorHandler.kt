package com.dwgpro.engine

/**
 * Structured error taxonomy for genuine DWG CAD engine operations.
 * Covers all 11 runtime failure classes without concealing missing SDKs or licenses.
 */
sealed class DwgEngineError(
    open val message: String,
    open val recoverable: Boolean = true,
    open val cause: Throwable? = null
) {
    /** Neither an authorized ODA Drawings SDK nor a LibreDWG binary is linked. */
    data class MissingSdk(
        override val message: String =
            "No genuine DWG SDK (ODA Drawings SDK or GPLv3 LibreDWG) is linked in this build.",
        val missingRequirements: List<String> = listOf(
            "ODA Drawings SDK Android package (commercial membership required) + activation license",
            "OR cross-compiled LibreDWG Android library (GPLv3 obligations apply)"
        )
    ) : DwgEngineError(message, recoverable = false)

    /** License key/file is missing, expired, malformed, or rejected by the SDK. */
    data class InvalidLicense(
        override val message: String = "DWG SDK license is missing, expired, or invalid.",
        override val cause: Throwable? = null
    ) : DwgEngineError(message, recoverable = false, cause = cause)

    /** Drawing binary signature is outside the active backend's supported version matrix. */
    data class UnsupportedVersion(
        val detectedVersion: String,
        val supportedRange: String,
        override val message: String =
            "DWG version '$detectedVersion' is not supported by the active engine ($supportedRange)."
    ) : DwgEngineError(message, recoverable = true)

    /** Header, sentinel, CRC, or section directory is malformed or truncated. */
    data class CorruptedDrawing(
        override val message: String = "Drawing header or binary payload appears corrupted or truncated.",
        override val cause: Throwable? = null
    ) : DwgEngineError(message, recoverable = false, cause = cause)

    /** Opening the drawing via ContentResolver or native SDK failed. */
    data class FailedOpen(
        override val message: String,
        override val cause: Throwable? = null
    ) : DwgEngineError(message, recoverable = true, cause = cause)

    /** Viewport tessellation or draw-command generation failed. */
    data class FailedRender(
        override val message: String,
        override val cause: Throwable? = null
    ) : DwgEngineError(message, recoverable = true, cause = cause)

    /** Writing, temp-file flushing, validation, or atomic replacement failed. */
    data class FailedSave(
        override val message: String,
        override val cause: Throwable? = null
    ) : DwgEngineError(message, recoverable = true, cause = cause)

    /** Expected native shared library (e.g. libdwgengine.so) is absent from APK jniLibs. */
    data class MissingNativeLibrary(
        val libraryName: String = "libdwgengine.so",
        override val message: String = "Native library '$libraryName' is not bundled in this APK.",
        override val cause: Throwable? = null
    ) : DwgEngineError(message, recoverable = false, cause = cause)

    /** Native binary does not match the device CPU ABI (e.g. arm64-v8a vs armeabi-v7a/x86_64). */
    data class AbiIncompatibility(
        val deviceAbis: List<String>,
        val bundledAbis: List<String>,
        override val message: String =
            "ABI mismatch: device supports ${deviceAbis.joinToString()}, build configured for ${bundledAbis.joinToString()}."
    ) : DwgEngineError(message, recoverable = false)

    /** Drawing size or entity count exceeded safe memory thresholds. */
    data class MemoryLimitation(
        val requiredEstimateBytes: Long? = null,
        override val message: String = "Insufficient memory to load or process this drawing safely.",
        override val cause: Throwable? = null
    ) : DwgEngineError(message, recoverable = true, cause = cause)

    /** Conversion or save produced empty, truncated, or mismatched-format output. */
    data class InvalidOutput(
        val expectedFormat: String,
        override val message: String = "Output validation failed: expected genuine $expectedFormat content."
    ) : DwgEngineError(message, recoverable = true)

    fun toException(): DwgEngineException = DwgEngineException(this)
}

class DwgEngineException(val error: DwgEngineError) : Exception(error.message, error.cause)

/** Explicit typed outcome wrapper used across all :dwg-engine APIs. */
sealed interface DwgResult<out T> {
    data class Success<T>(val value: T) : DwgResult<T>
    data class Failure(val error: DwgEngineError) : DwgResult<Nothing>

    val isSuccess: Boolean get() = this is Success
    val isFailure: Boolean get() = this is Failure

    fun getOrNull(): T? = (this as? Success)?.value
    fun errorOrNull(): DwgEngineError? = (this as? Failure)?.error
}

inline fun <T, R> DwgResult<T>.map(transform: (T) -> R): DwgResult<R> = when (this) {
    is DwgResult.Success -> DwgResult.Success(transform(value))
    is DwgResult.Failure -> this
}

inline fun <T> DwgResult<T>.onSuccess(action: (T) -> Unit): DwgResult<T> = apply {
    if (this is DwgResult.Success) action(value)
}

inline fun <T> DwgResult<T>.onFailure(action: (DwgEngineError) -> Unit): DwgResult<T> = apply {
    if (this is DwgResult.Failure) action(error)
}

object DwgErrorHandler {
    fun fromNativeCode(code: Int, message: String, fallbackVersion: String = ""): DwgEngineError =
        when (code) {
            DwgNativeBridge.STATUS_MISSING_SDK -> DwgEngineError.MissingSdk(message = message)
            DwgNativeBridge.STATUS_INVALID_LICENSE -> DwgEngineError.InvalidLicense(message = message)
            DwgNativeBridge.STATUS_UNSUPPORTED_VERSION -> DwgEngineError.UnsupportedVersion(
                detectedVersion = fallbackVersion.ifBlank { "unknown" },
                supportedRange = "AC1004–AC1032 (ODA Drawings SDK)",
                message = message
            )
            DwgNativeBridge.STATUS_CORRUPTED_FILE -> DwgEngineError.CorruptedDrawing(message = message)
            DwgNativeBridge.STATUS_OPEN_FAILED -> DwgEngineError.FailedOpen(message = message)
            DwgNativeBridge.STATUS_RENDER_FAILED -> DwgEngineError.FailedRender(message = message)
            DwgNativeBridge.STATUS_SAVE_FAILED -> DwgEngineError.FailedSave(message = message)
            DwgNativeBridge.STATUS_ABI_INCOMPATIBLE -> DwgEngineError.AbiIncompatibility(
                deviceAbis = emptyList(),
                bundledAbis = emptyList(),
                message = message
            )
            DwgNativeBridge.STATUS_OUT_OF_MEMORY -> DwgEngineError.MemoryLimitation(message = message)
            DwgNativeBridge.STATUS_INVALID_OUTPUT -> DwgEngineError.InvalidOutput(
                expectedFormat = "DWG/DXF",
                message = message
            )
            else -> DwgEngineError.FailedOpen(message = message.ifBlank { "Native engine error ($code)" })
        }

    fun userFriendlyMessage(error: DwgEngineError): String = when (error) {
        is DwgEngineError.MissingSdk ->
            "Native DWG engine is not linked yet. Supply ODA Drawings SDK + license (or GPLv3 LibreDWG) or use Auto-DXF conversion."
        is DwgEngineError.InvalidLicense ->
            "DWG SDK license rejected: ${error.message}"
        is DwgEngineError.UnsupportedVersion ->
            "Version ${error.detectedVersion} is unsupported (${error.supportedRange}). Convert to a supported DXF/DWG version."
        is DwgEngineError.CorruptedDrawing ->
            "This file appears damaged or incomplete and cannot be opened safely."
        is DwgEngineError.FailedOpen ->
            "Unable to open drawing: ${error.message}"
        is DwgEngineError.FailedRender ->
            "Viewport rendering error: ${error.message}"
        is DwgEngineError.FailedSave ->
            "Could not save drawing safely (original file preserved): ${error.message}"
        is DwgEngineError.MissingNativeLibrary ->
            "Native library ${error.libraryName} is missing from this APK build."
        is DwgEngineError.AbiIncompatibility ->
            "This APK does not include native DWG binaries for your device CPU architecture."
        is DwgEngineError.MemoryLimitation ->
            "Drawing is too large for available device memory. Close other drawings and retry."
        is DwgEngineError.InvalidOutput ->
            "Output rejected because it is not a valid ${error.expectedFormat} file."
    }

    fun fromThrowable(t: Throwable, operation: String = "operation"): DwgEngineError = when (t) {
        is DwgEngineException -> t.error
        is OutOfMemoryError -> DwgEngineError.MemoryLimitation(
            message = "Out of memory during $operation.",
            cause = t
        )
        is UnsatisfiedLinkError -> DwgEngineError.MissingNativeLibrary(
            message = "Native symbol or library missing during $operation: ${t.message}",
            cause = t
        )
        else -> DwgEngineError.FailedOpen(
            message = "Unexpected error during $operation: ${t.message ?: t::class.java.simpleName}",
            cause = t
        )
    }
}
