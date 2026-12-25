#include <string>
#include <cstdint>
#include <cstring>

namespace dwg_engine {

// Status codes synchronized with com.dwgpro.engine.DwgNativeBridge
constexpr int32_t STATUS_OK = 0;
constexpr int32_t STATUS_MISSING_SDK = 1;
constexpr int32_t STATUS_INVALID_LICENSE = 2;
constexpr int32_t STATUS_UNSUPPORTED_VERSION = 3;
constexpr int32_t STATUS_CORRUPTED_FILE = 4;
constexpr int32_t STATUS_OPEN_FAILED = 5;
constexpr int32_t STATUS_RENDER_FAILED = 6;
constexpr int32_t STATUS_SAVE_FAILED = 7;
constexpr int32_t STATUS_ABI_INCOMPATIBLE = 8;
constexpr int32_t STATUS_OUT_OF_MEMORY = 9;
constexpr int32_t STATUS_INVALID_OUTPUT = 10;

struct BridgeStatus {
    int32_t code = STATUS_OK;
    std::string message;
};

struct RuntimeState {
    bool initialized = false;
    std::string backendId = "unlinked";
    std::string versionSummary = "None (no SDK linked)";
};

static RuntimeState gState;

static std::string currentAbiName() {
#if defined(__aarch64__)
    return "arm64-v8a";
#elif defined(__arm__)
    return "armeabi-v7a";
#elif defined(__x86_64__)
    return "x86_64";
#elif defined(__i386__)
    return "x86";
#else
    return "unknown";
#endif
}

BridgeStatus initializeEngine(const std::string& licensePayload) {
#if defined(DWG_ENGINE_USE_ODA_SDK)
    if (licensePayload.empty()) {
        return {STATUS_INVALID_LICENSE,
                "ODA Drawings SDK requires a valid activation/license payload before initialization."};
    }
    // Integration boundary:
    // Call your licensed ODA Drawings SDK initialization / host-app services here using
    // the exact headers shipped with your membership package. Never hardcode license data.
    gState.initialized = false;
    gState.backendId = "oda_sdk";
    gState.versionSummary = "ODA Drawings SDK adapter compiled (wire release-specific host init)";
    return {STATUS_MISSING_SDK,
            "ODA Drawings SDK headers configured, but release-specific SDK init/link hooks are not yet bound."};

#elif defined(DWG_ENGINE_USE_LIBREDWG)
    (void)licensePayload;
    gState.initialized = true;
    gState.backendId = "libredwg_gplv3";
    gState.versionSummary = "LibreDWG (GPLv3) native bridge";
    return {STATUS_OK, "LibreDWG native bridge initialized for ABI " + currentAbiName() + "."};

#else
    (void)licensePayload;
    gState.initialized = false;
    gState.backendId = "unlinked";
    gState.versionSummary = "None (unlinked native stub)";
    return {STATUS_MISSING_SDK,
            "No genuine DWG SDK (ODA Drawings SDK or GPLv3 LibreDWG) is linked in this binary for ABI " +
                currentAbiName() + "."};
#endif
}

void shutdownEngine() {
#if defined(DWG_ENGINE_USE_ODA_SDK)
    // Release licensed ODA Drawings SDK runtime resources here.
#endif
    gState.initialized = false;
}

std::string getBackendId() {
    return gState.backendId;
}

std::string getVersionSummary() {
    return gState.versionSummary;
}

std::string getCompiledAbi() {
    return currentAbiName();
}

bool isEngineInitialized() {
    return gState.initialized;
}

BridgeStatus openDocument(const std::string& filePath, std::string& outHandleId) {
    outHandleId.clear();
    if (filePath.empty()) {
        return {STATUS_OPEN_FAILED, "Input DWG path is empty."};
    }
#if defined(DWG_ENGINE_USE_ODA_SDK)
    if (!gState.initialized) {
        return {STATUS_MISSING_SDK, "ODA Drawings SDK is not initialized."};
    }
    return {STATUS_OPEN_FAILED, "Bind release-specific ODA database read call in dwg-engine-bridge.cpp."};
#elif defined(DWG_ENGINE_USE_LIBREDWG)
    if (!gState.initialized) {
        return {STATUS_OPEN_FAILED, "LibreDWG bridge is not initialized."};
    }
    return {STATUS_OPEN_FAILED, "Bind LibreDWG dwg_read_file() decoding call in dwg-engine-bridge.cpp."};
#else
    return {STATUS_MISSING_SDK,
            "Native DWG open unavailable: link ODA Drawings SDK or LibreDWG to decode binary DWG files."};
#endif
}

BridgeStatus saveDocument(const std::string& handleId, const std::string& outputTempPath, const std::string& targetVersion) {
    (void)handleId;
    (void)outputTempPath;
    (void)targetVersion;
#if defined(DWG_ENGINE_USE_ODA_SDK)
    if (!gState.initialized) {
        return {STATUS_MISSING_SDK, "ODA Drawings SDK is not initialized."};
    }
    return {STATUS_SAVE_FAILED, "Bind release-specific ODA database writeFile call in dwg-engine-bridge.cpp."};
#elif defined(DWG_ENGINE_USE_LIBREDWG)
    return {STATUS_UNSUPPORTED_VERSION,
            "LibreDWG write support for modern AC1032 DWG files is limited/experimental; use ODA Drawings SDK for safe commercial round-trip saving."};
#else
    return {STATUS_MISSING_SDK,
            "Native DWG saving unavailable: refusing to fabricate a binary DWG without a linked CAD SDK."};
#endif
}

BridgeStatus convertDwgToDxf(const std::string& inputDwgPath, const std::string& outputDxfPath) {
    if (inputDwgPath.empty() || outputDxfPath.empty()) {
        return {STATUS_INVALID_OUTPUT, "Input or output conversion path is empty."};
    }
#if defined(DWG_ENGINE_USE_ODA_SDK)
    if (!gState.initialized) {
        return {STATUS_MISSING_SDK, "ODA Drawings SDK is not initialized."};
    }
    return {STATUS_SAVE_FAILED, "Bind release-specific ODA DXF export call in dwg-engine-bridge.cpp."};
#elif defined(DWG_ENGINE_USE_LIBREDWG)
    if (!gState.initialized) {
        return {STATUS_OPEN_FAILED, "LibreDWG bridge is not initialized."};
    }
    return {STATUS_SAVE_FAILED, "Bind LibreDWG dwg_write_dxf() export call in dwg-engine-bridge.cpp."};
#else
    return {STATUS_MISSING_SDK,
            "Native DWG-to-DXF conversion unavailable: no DWG SDK library is linked."};
#endif
}

}  // namespace dwg_engine
