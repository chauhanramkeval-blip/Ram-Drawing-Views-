package com.dwgpro.engine

import android.os.Build

/**
 * Low-level JNI bridge to `libdwgengine.so` (built conditionally from `dwg-engine/src/main/cpp/`).
 *
 * Gracefully detects missing native binaries, ABI mismatches, and unlinked SDK stubs without
 * crashing the app or faking binary DWG parsing.
 */
object DwgNativeBridge {

    const val STATUS_OK = 0
    const val STATUS_MISSING_SDK = 1
    const val STATUS_INVALID_LICENSE = 2
    const val STATUS_UNSUPPORTED_VERSION = 3
    const val STATUS_CORRUPTED_FILE = 4
    const val STATUS_OPEN_FAILED = 5
    const val STATUS_RENDER_FAILED = 6
    const val STATUS_SAVE_FAILED = 7
    const val STATUS_ABI_INCOMPATIBLE = 8
    const val STATUS_OUT_OF_MEMORY = 9
    const val STATUS_INVALID_OUTPUT = 10

    data class NativeResult(
        val code: Int,
        val message: String,
        val payload: String = ""
    )

    private var loadError: Throwable? = null

    private val loaded: Boolean by lazy {
        try {
            System.loadLibrary("dwgengine")
            true
        } catch (t: UnsatisfiedLinkError) {
            loadError = t
            false
        } catch (t: SecurityException) {
            loadError = t
            false
        }
    }

    val isLibraryLoaded: Boolean
        get() = loaded

    val configuredAbis: List<String>
        get() = BuildConfig.CONFIGURED_ABIS.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    val deviceAbis: List<String>
        get() = Build.SUPPORTED_ABIS?.toList().orEmpty()

    fun checkAbiCompatibility(): DwgEngineError.AbiIncompatibility? {
        val device = deviceAbis
        val configured = configuredAbis
        if (device.isNotEmpty() && configured.isNotEmpty() && device.none { it in configured }) {
            return DwgEngineError.AbiIncompatibility(deviceAbis = device, bundledAbis = configured)
        }
        return null
    }

    fun initialize(licensePayload: String): DwgResult<String> {
        checkAbiCompatibility()?.let { return DwgResult.Failure(it) }
        if (!loaded) {
            return DwgResult.Failure(
                if (BuildConfig.ODA_NATIVE_ENABLED || BuildConfig.LIBREDWG_NATIVE_ENABLED) {
                    DwgEngineError.MissingNativeLibrary(
                        libraryName = "libdwgengine.so",
                        cause = loadError
                    )
                } else {
                    DwgEngineError.MissingSdk()
                }
            )
        }
        return try {
            val res = nativeInitialize(licensePayload)
            if (res.code == STATUS_OK) {
                DwgResult.Success(res.payload)
            } else {
                DwgResult.Failure(DwgErrorHandler.fromNativeCode(res.code, res.message))
            }
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "native initialize"))
        }
    }

    fun shutdown() {
        if (!loaded) return
        runCatching { nativeShutdown() }
    }

    fun backendId(): String = if (loaded) {
        runCatching { nativeGetBackendId() }.getOrDefault("unlinked")
    } else "unlinked"

    fun compiledAbi(): String = if (loaded) {
        runCatching { nativeGetCompiledAbi() }.getOrDefault("none")
    } else "none"

    fun versionSummary(): String = if (loaded) {
        runCatching { nativeGetVersionSummary() }.getOrDefault("Unavailable")
    } else {
        "Native library not compiled (pass -PenableOdaNative=true or -PenableLibreDwgNative=true)"
    }

    fun isInitialized(): Boolean = loaded && runCatching { nativeIsInitialized() }.getOrDefault(false)

    fun openDwg(filePath: String): DwgResult<String> {
        if (!loaded) return DwgResult.Failure(DwgEngineError.MissingSdk())
        return try {
            val res = nativeOpenDwg(filePath)
            if (res.code == STATUS_OK) DwgResult.Success(res.payload)
            else DwgResult.Failure(DwgErrorHandler.fromNativeCode(res.code, res.message))
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "native openDwg"))
        }
    }

    fun saveDwg(handleId: String, outputTempPath: String, targetVersion: String): DwgResult<Unit> {
        if (!loaded) return DwgResult.Failure(DwgEngineError.MissingSdk())
        return try {
            val res = nativeSaveDwg(handleId, outputTempPath, targetVersion)
            if (res.code == STATUS_OK) DwgResult.Success(Unit)
            else DwgResult.Failure(DwgErrorHandler.fromNativeCode(res.code, res.message, targetVersion))
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "native saveDwg"))
        }
    }

    fun convertDwgToDxf(inputDwgPath: String, outputDxfPath: String): DwgResult<Unit> {
        if (!loaded) return DwgResult.Failure(DwgEngineError.MissingSdk())
        return try {
            val res = nativeConvertDwgToDxf(inputDwgPath, outputDxfPath)
            if (res.code == STATUS_OK) DwgResult.Success(Unit)
            else DwgResult.Failure(DwgErrorHandler.fromNativeCode(res.code, res.message))
        } catch (t: Throwable) {
            DwgResult.Failure(DwgErrorHandler.fromThrowable(t, "native convertDwgToDxf"))
        }
    }

    @JvmStatic
    private external fun nativeInitialize(licensePayload: String): NativeResult

    @JvmStatic
    private external fun nativeShutdown()

    @JvmStatic
    private external fun nativeGetBackendId(): String

    @JvmStatic
    private external fun nativeGetCompiledAbi(): String

    @JvmStatic
    private external fun nativeGetVersionSummary(): String

    @JvmStatic
    private external fun nativeIsInitialized(): Boolean

    @JvmStatic
    private external fun nativeOpenDwg(filePath: String): NativeResult

    @JvmStatic
    private external fun nativeSaveDwg(handleId: String, outputTempPath: String, targetVersion: String): NativeResult

    @JvmStatic
    private external fun nativeConvertDwgToDxf(inputDwgPath: String, outputDxfPath: String): NativeResult
}
