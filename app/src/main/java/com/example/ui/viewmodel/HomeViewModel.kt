package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cad.model.CadDocument
import com.example.cad.model.CadUnit
import com.example.data.DrawingRecord
import com.example.data.DrawingRepository
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class HomeUiState(
    val recentDrawings: List<DrawingRecord> = emptyList(),
    val allDrawings: List<DrawingRecord> = emptyList(),
    val searchQuery: String = "",
    val formatFilter: String = "ALL", // ALL, DXF, DWG
    val defaultUnit: CadUnit = CadUnit.MM,
    val statusMessage: String? = null,
    val isLoading: Boolean = false
)

class HomeViewModel(
    private val drawingRepo: DrawingRepository,
    private val settingsRepo: SettingsRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _formatFilter = MutableStateFlow("ALL")
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _isLoading = MutableStateFlow(false)

    val uiState: StateFlow<HomeUiState> = combine(
        drawingRepo.recentDrawings,
        drawingRepo.allDrawings,
        _searchQuery,
        _formatFilter,
        settingsRepo.settingsFlow,
        _statusMessage,
        _isLoading
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val recent = values[0] as List<DrawingRecord>
        @Suppress("UNCHECKED_CAST")
        val all = values[1] as List<DrawingRecord>
        val query = values[2] as String
        val filter = values[3] as String
        val settings = values[4] as com.example.data.CadSettings
        val msg = values[5] as String?
        val loading = values[6] as Boolean

        HomeUiState(
            recentDrawings = recent,
            allDrawings = all,
            searchQuery = query,
            formatFilter = filter,
            defaultUnit = settings.defaultUnit,
            statusMessage = msg,
            isLoading = loading
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    init {
        viewModelScope.launch {
            drawingRepo.ensureSampleDrawingsSeeded()
        }
    }

    fun setSearchQuery(q: String) { _searchQuery.value = q }
    fun setFormatFilter(f: String) { _formatFilter.value = f }
    fun clearMessage() { _statusMessage.value = null }

    fun createNewDrawing(name: String, unit: CadUnit, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val doc = drawingRepo.createNewDrawing(name, unit)
            _isLoading.value = false
            onCreated(doc.id)
        }
    }

    fun importFile(uri: Uri, onImported: (CadDocument) -> Unit) {
        viewModelScope.launch {
            _isLoading.value = true
            val res = drawingRepo.importFromUri(uri)
            _isLoading.value = false
            res.onSuccess { doc ->
                _statusMessage.value = when {
                    doc.fileFormat.equals("DWG", true) && doc.entities.isEmpty() ->
                        "Opened ${doc.name}.dwg (${doc.dwgHeaderInfo?.signature ?: "DWG"}) — Auto-DXF ready"
                    else ->
                        "Opened ${doc.name} (${doc.entities.size} entities)"
                }
                onImported(doc)
            }.onFailure { err ->
                _statusMessage.value = "Import failed: ${err.message}"
            }
        }
    }

    fun deleteDrawing(id: String) {
        viewModelScope.launch {
            drawingRepo.deleteDrawing(id)
            _statusMessage.value = "Drawing deleted"
        }
    }

    fun renameDrawing(id: String, name: String) {
        viewModelScope.launch {
            drawingRepo.renameDrawing(id, name)
            _statusMessage.value = "Renamed to $name"
        }
    }

    fun duplicateDrawing(id: String, onDone: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            val copy = drawingRepo.duplicateDrawing(id)
            if (copy != null) {
                _statusMessage.value = "Duplicated as ${copy.name}"
                onDone?.invoke(copy.id)
            }
        }
    }

    fun togglePin(id: String, current: Boolean) {
        viewModelScope.launch { drawingRepo.togglePin(id, current) }
    }
}
