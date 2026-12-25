package com.example.cad.io

import java.io.File

/**
 * Optional JNI bridge to open-source LibreDWG (`libdwg2dxf_jni.so`).
 *
 * When a precompiled `libdwg2dxf_jni.so` (built from `app/src/main/cpp/libredwg_jni.cpp`
 * against LibreDWG) is placed in `app/src/main/jniLibs/<abi>/`, this bridge natively
 * converts AC1000–AC1032 binary `.dwg` files directly into DXF on-device with zero
 * paid SDK license. When absent, it degrades gracefully without crashing or blocking CI.
 */
object LibreDwgNativeBridge {

    private val libraryLoaded: Boolean by lazy {
        try {
            System.loadLibrary("dwg2dxf_jni")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    val isNativeAvailable: Boolean
        get() = libraryLoaded

    val engineName: String
        get() = if (libraryLoaded) "LibreDWG Native (JNI)" else "LibreDWG Native (Not Bundled)"

    val statusDescription: String
        get() = if (libraryLoaded) {
            "Active — AC1000–AC1032 native binary decoding enabled offline."
        } else {
            "Optional native library (libdwg2dxf_jni.so) not bundled in this APK. Use Auto-DXF conversion or trace directly over the embedded preview."
        }

    /**
     * Converts [inputDwg] to an ASCII DXF written directly to [outputDxf] (streaming C++ I/O
     * to avoid JVM heap spikes on 10–25+ MB AC1032 drawings).
     */
    fun convertDwgToDxfFile(inputDwg: File, outputDxf: File): Result<Unit> {
        if (!libraryLoaded) {
            return Result.failure(
                IllegalStateException("LibreDWG native library (libdwg2dxf_jni.so) is not bundled in this build.")
            )
        }
        if (!inputDwg.exists() || inputDwg.length() == 0L) {
            return Result.failure(IllegalArgumentException("DWG file is missing or empty."))
        }
        return runCatching {
            val status = nativeConvertDwgToDxf(inputDwg.absolutePath, outputDxf.absolutePath)
            if (status != 0) {
                error("LibreDWG returned error code $status while decoding ${inputDwg.name}.")
            }
            if (!outputDxf.exists() || outputDxf.length() == 0L) {
                error("LibreDWG produced an empty DXF output file.")
            }
        }
    }

    @JvmStatic
    private external fun nativeConvertDwgToDxf(inputPath: String, outputPath: String): Int
}
