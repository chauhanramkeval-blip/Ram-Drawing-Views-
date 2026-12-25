package com.dwgpro.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DwgEngineDiagnostics(
    val initialized: Boolean = false,
    val activeBackendKind: DwgBackendKind = DwgBackendKind.UNLINKED,
    val capabilities: DwgEngineCapabilities = UnlinkedDwgBackend().capabilities,
    val lastError: DwgEngineError? = null,
    val configuredAbis: List<String> = DwgNativeBridge.configuredAbis,
    val deviceAbis: List<String> = DwgNativeBridge.deviceAbis,
    val nativeLibraryLoaded: Boolean = false,
    val nativeVersionSummary: String = ""
)

/**
 * Central lifecycle manager for the `:dwg-engine` module.
 * Safely initializes the highest-priority genuine backend linked in this build and
 * publishes live diagnostics so the UI can report exact capabilities and missing SDKs.
 */
object DwgEngineManager {

    private var appContext: Context? = null
    private var activeBackend: DwgEngineBackend = UnlinkedDwgBackend()

    private val _diagnostics = MutableStateFlow(DwgEngineDiagnostics())
    val diagnostics: StateFlow<DwgEngineDiagnostics> = _diagnostics.asStateFlow()

    val backend: DwgEngineBackend
        get() = activeBackend

    fun initialize(
        context: Context,
        odaLicensePayload: String = "",
        preferredBackend: DwgBackendKind? = null
    ): DwgResult<DwgEngineDiagnostics> {
        appContext = context.applicationContext

        val selected = selectBackend(preferredBackend)
        activeBackend = selected

        val abiError = DwgNativeBridge.checkAbiCompatibility()
        if (abiError != null && selected.kind != DwgBackendKind.UNLINKED) {
            updateDiagnostics(initialized = false, error = abiError)
            return DwgResult.Failure(abiError)
        }

        val initResult = selected.initialize(odaLicensePayload)
        return when (initResult) {
            is DwgResult.Success -> {
                val diag = updateDiagnostics(initialized = true, error = null)
                DwgResult.Success(diag)
            }
            is DwgResult.Failure -> {
                updateDiagnostics(initialized = false, error = initResult.error)
                DwgResult.Failure(initResult.error)
            }
        }
    }

    /** Allows unit tests or custom DI containers to attach an explicit backend implementation. */
    fun installBackendForTesting(backend: DwgEngineBackend) {
        activeBackend = backend
        updateDiagnostics(initialized = backend.capabilities.isNativeBinaryLinked, error = null)
    }

    fun shutdown() {
        activeBackend.shutdown()
        updateDiagnostics(initialized = false, error = null)
    }

    fun currentDiagnostics(): DwgEngineDiagnostics = _diagnostics.value

    fun requireContext(): Context? = appContext

    private fun selectBackend(preferred: DwgBackendKind?): DwgEngineBackend = when (preferred) {
        DwgBackendKind.ODA_DRAWINGS_SDK -> OdaNativeBackend()
        DwgBackendKind.LIBREDWG_GPLV3 -> LibreDwgNativeBackend()
        DwgBackendKind.UNLINKED -> UnlinkedDwgBackend()
        null -> when {
            BuildConfig.ODA_NATIVE_ENABLED -> OdaNativeBackend()
            BuildConfig.LIBREDWG_NATIVE_ENABLED -> LibreDwgNativeBackend()
            else -> UnlinkedDwgBackend()
        }
    }

    private fun updateDiagnostics(initialized: Boolean, error: DwgEngineError?): DwgEngineDiagnostics {
        val snap = DwgEngineDiagnostics(
            initialized = initialized,
            activeBackendKind = activeBackend.kind,
            capabilities = activeBackend.capabilities,
            lastError = error,
            configuredAbis = DwgNativeBridge.configuredAbis,
            deviceAbis = DwgNativeBridge.deviceAbis,
            nativeLibraryLoaded = DwgNativeBridge.isLibraryLoaded,
            nativeVersionSummary = DwgNativeBridge.versionSummary()
        )
        _diagnostics.value = snap
        return snap
    }
}
