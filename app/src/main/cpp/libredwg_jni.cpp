#include <jni.h>
#include <android/log.h>
#include <cstdio>
#include <cstring>
#include <string>

// LibreDWG public C API headers (available when cross-compiled into third_party/libredwg)
extern "C" {
#include <dwg.h>
#include <dwg_api.h>
}

#define LOG_TAG "LibreDwgJNI"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

/**
 * Converts an AutoCAD AC1000–AC1032 binary DWG file directly to ASCII DXF on disk
 * using LibreDWG's streaming writer, keeping JVM heap usage minimal on 10–25+ MB files.
 *
 * Returns 0 on success, non-zero LibreDWG/IO error code on failure.
 */
extern "C" JNIEXPORT jint JNICALL
Java_com_example_cad_io_LibreDwgNativeBridge_nativeConvertDwgToDxf(
        JNIEnv* env,
        jclass /* clazz */,
        jstring inputPathJ,
        jstring outputPathJ
) {
    if (inputPathJ == nullptr || outputPathJ == nullptr) {
        return -1;
    }

    const char* inputPath = env->GetStringUTFChars(inputPathJ, nullptr);
    const char* outputPath = env->GetStringUTFChars(outputPathJ, nullptr);
    if (inputPath == nullptr || outputPath == nullptr) {
        if (inputPath) env->ReleaseStringUTFChars(inputPathJ, inputPath);
        if (outputPath) env->ReleaseStringUTFChars(outputPathJ, outputPath);
        return -2;
    }

    LOGI("Reading DWG: %s", inputPath);
    Dwg_Data dwg;
    std::memset(&dwg, 0, sizeof(Dwg_Data));

    int error = dwg_read_file(inputPath, &dwg);
    if (error >= DWG_ERR_CRITICAL) {
        LOGE("LibreDWG failed to parse %s (code %d)", inputPath, error);
        dwg_free(&dwg);
        env->ReleaseStringUTFChars(inputPathJ, inputPath);
        env->ReleaseStringUTFChars(outputPathJ, outputPath);
        return error;
    }

    Bit_Chain dat = {nullptr};
    dat.version = dwg.header.version;
    dat.from_version = dwg.header.from_version;
    dat.fh = std::fopen(outputPath, "wb");
    if (dat.fh == nullptr) {
        LOGE("Unable to open output DXF for writing: %s", outputPath);
        dwg_free(&dwg);
        env->ReleaseStringUTFChars(inputPathJ, inputPath);
        env->ReleaseStringUTFChars(outputPathJ, outputPath);
        return -3;
    }

    int writeErr = dwg_write_dxf(&dat, &dwg);
    std::fclose(dat.fh);
    dwg_free(&dwg);

    env->ReleaseStringUTFChars(inputPathJ, inputPath);
    env->ReleaseStringUTFChars(outputPathJ, outputPath);

    if (writeErr != 0) {
        LOGE("LibreDWG DXF write failed (code %d)", writeErr);
        return writeErr;
    }
    LOGI("Successfully converted DWG to DXF: %s", outputPath);
    return 0;
}
