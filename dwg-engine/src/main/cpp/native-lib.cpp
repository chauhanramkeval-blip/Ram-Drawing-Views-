#include <jni.h>
#include <string>
#include <cstdint>

namespace dwg_engine {
struct BridgeStatus {
    int32_t code;
    std::string message;
};
BridgeStatus initializeEngine(const std::string& licensePayload);
void shutdownEngine();
std::string getBackendId();
std::string getVersionSummary();
std::string getCompiledAbi();
bool isEngineInitialized();
BridgeStatus openDocument(const std::string& filePath, std::string& outHandleId);
BridgeStatus saveDocument(const std::string& handleId, const std::string& outputTempPath, const std::string& targetVersion);
BridgeStatus convertDwgToDxf(const std::string& inputDwgPath, const std::string& outputDxfPath);
}

namespace {

std::string jstringToStd(JNIEnv* env, jstring value) {
    if (value == nullptr) return "";
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return "";
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

jobject makeNativeResult(JNIEnv* env, int32_t code, const std::string& message, const std::string& payload = "") {
    jclass cls = env->FindClass("com/dwgpro/engine/DwgNativeBridge$NativeResult");
    if (cls == nullptr) return nullptr;
    jmethodID ctor = env->GetMethodID(cls, "<init>", "(ILjava/lang/String;Ljava/lang/String;)V");
    if (ctor == nullptr) return nullptr;
    jstring jMsg = env->NewStringUTF(message.c_str());
    jstring jPayload = env->NewStringUTF(payload.c_str());
    return env->NewObject(cls, ctor, static_cast<jint>(code), jMsg, jPayload);
}

}  // namespace

extern "C" {

JNIEXPORT jobject JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeInitialize(
    JNIEnv* env,
    jclass /* clazz */,
    jstring licensePayload
) {
    const auto status = dwg_engine::initializeEngine(jstringToStd(env, licensePayload));
    return makeNativeResult(env, status.code, status.message, dwg_engine::getBackendId());
}

JNIEXPORT void JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeShutdown(
    JNIEnv* /* env */,
    jclass /* clazz */
) {
    dwg_engine::shutdownEngine();
}

JNIEXPORT jstring JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeGetBackendId(
    JNIEnv* env,
    jclass /* clazz */
) {
    return env->NewStringUTF(dwg_engine::getBackendId().c_str());
}

JNIEXPORT jstring JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeGetCompiledAbi(
    JNIEnv* env,
    jclass /* clazz */
) {
    return env->NewStringUTF(dwg_engine::getCompiledAbi().c_str());
}

JNIEXPORT jstring JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeGetVersionSummary(
    JNIEnv* env,
    jclass /* clazz */
) {
    return env->NewStringUTF(dwg_engine::getVersionSummary().c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeIsInitialized(
    JNIEnv* /* env */,
    jclass /* clazz */
) {
    return dwg_engine::isEngineInitialized() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jobject JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeOpenDwg(
    JNIEnv* env,
    jclass /* clazz */,
    jstring filePath
) {
    std::string handleId;
    const auto status = dwg_engine::openDocument(jstringToStd(env, filePath), handleId);
    return makeNativeResult(env, status.code, status.message, handleId);
}

JNIEXPORT jobject JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeSaveDwg(
    JNIEnv* env,
    jclass /* clazz */,
    jstring handleId,
    jstring outputTempPath,
    jstring targetVersion
) {
    const auto status = dwg_engine::saveDocument(
        jstringToStd(env, handleId),
        jstringToStd(env, outputTempPath),
        jstringToStd(env, targetVersion)
    );
    return makeNativeResult(env, status.code, status.message, "");
}

JNIEXPORT jobject JNICALL
Java_com_dwgpro_engine_DwgNativeBridge_nativeConvertDwgToDxf(
    JNIEnv* env,
    jclass /* clazz */,
    jstring inputDwgPath,
    jstring outputDxfPath
) {
    const auto status = dwg_engine::convertDwgToDxf(
        jstringToStd(env, inputDwgPath),
        jstringToStd(env, outputDxfPath)
    );
    return makeNativeResult(env, status.code, status.message, "");
}

}  // extern "C"
