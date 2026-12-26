package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.local.ProtectorType
import com.example.data.local.ProtectorWithPhones
import com.example.data.local.ScreenProtectorEntity
import com.example.data.local.SortOption
import com.example.data.local.inferBrand
import com.example.data.local.normalizeSearchText
import com.example.data.local.parseBulkPhoneModels
import com.example.data.photo.PhotoStorageManager
import com.example.data.repository.ProtectorRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object List : AppScreen
    data class Detail(val protectorId: Long) : AppScreen
    data class AddEdit(val protectorId: Long? = null) : AppScreen
}

data class InventoryStats(
    val totalGroups: Int = 0,
    val totalPhones: Int = 0,
    val lowStockCount: Int = 0,
)

data class ProtectorListUiState(
    val items: List<ProtectorWithPhones> = emptyList(),
    val allItemsCount: Int = 0,
    val stats: InventoryStats = InventoryStats(),
    val searchQuery: String = "",
    val selectedType: ProtectorType? = null,
    val onlyLowStock: Boolean = false,
    val sortOption: SortOption = SortOption.RECENT,
    val isLoading: Boolean = true,
) {
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() || selectedType != null || onlyLowStock
}

data class PhoneDraft(
    val modelName: String,
    val brand: String,
)

data class AddEditFormState(
    val editingId: Long? = null,
    val originalImagePath: String? = null,
    val imagePath: String? = null,
    val newlySavedImagePaths: List<String> = emptyList(),
    val title: String = "",
    val code: String = "",
    val shelfLocation: String = "",
    val protectorType: ProtectorType = ProtectorType.CLEAR_GLASS,
    val stockQuantity: Int = 5,
    val notes: String = "",
    val phoneInput: String = "",
    val phones: List<PhoneDraft> = emptyList(),
    val isSavingPhoto: Boolean = false,
    val isSaving: Boolean = false,
    val titleError: Int? = null,
    val phonesError: Int? = null,
)

data class UiMessage(
    val textRes: Int,
    val formatArg: Int? = null,
)

class ProtectorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: ProtectorRepository = ProtectorRepository(
        dao = AppDatabase.getInstance(application).protectorDao(),
        photoStorage = PhotoStorageManager(application),
    )

    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.List)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedDetailId = MutableStateFlow<Long?>(null)
    val selectedDetailId: StateFlow<Long?> = _selectedDetailId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    private val _selectedType = MutableStateFlow<ProtectorType?>(null)
    private val _onlyLowStock = MutableStateFlow(false)
    private val _sortOption = MutableStateFlow(SortOption.RECENT)

    private val _formState = MutableStateFlow(AddEditFormState())
    val formState: StateFlow<AddEditFormState> = _formState.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private val allProtectors: StateFlow<List<ProtectorWithPhones>> =
        repository.allProtectors.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    private val hasLoadedOnce = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            repository.allProtectors.collect {
                hasLoadedOnce.value = true
            }
        }
    }

    val listUiState: StateFlow<ProtectorListUiState> = combine(
        allProtectors,
        _searchQuery,
        _selectedType,
        _onlyLowStock,
        combine(_sortOption, hasLoadedOnce) { sort, loaded -> sort to loaded },
    ) { items, query, selectedType, onlyLowStock, (sortOption, loaded) ->
        val stats = InventoryStats(
            totalGroups = items.size,
            totalPhones = items.sumOf { it.phones.size },
            lowStockCount = items.count { it.protector.stockQuantity <= it.protector.lowStockThreshold },
        )

        val normQuery = normalizeSearchText(query)
        val filtered = items.filter { entry ->
            val matchesType = selectedType == null || entry.type == selectedType
            val matchesStock = !onlyLowStock ||
                entry.protector.stockQuantity <= entry.protector.lowStockThreshold
            val matchesSearch = if (normQuery.isBlank()) {
                true
            } else {
                normalizeSearchText(entry.protector.title).contains(normQuery) ||
                    normalizeSearchText(entry.protector.code).contains(normQuery) ||
                    normalizeSearchText(entry.protector.shelfLocation).contains(normQuery) ||
                    normalizeSearchText(entry.protector.notes).contains(normQuery) ||
                    entry.phones.any { it.normalizedName.contains(normQuery) }
            }
            matchesType && matchesStock && matchesSearch
        }

        val sorted = when (sortOption) {
            SortOption.RECENT -> filtered.sortedByDescending { it.protector.updatedAt }
            SortOption.CODE -> filtered.sortedBy { it.protector.code.ifBlank { it.protector.title }.lowercase() }
            SortOption.LOW_STOCK -> filtered.sortedWith(
                compareBy<ProtectorWithPhones> { it.protector.stockQuantity }
                    .thenByDescending { it.protector.updatedAt }
            )
            SortOption.MOST_PHONES -> filtered.sortedWith(
                compareByDescending<ProtectorWithPhones> { it.phones.size }
                    .thenByDescending { it.protector.updatedAt }
            )
        }

        ProtectorListUiState(
            items = sorted,
            allItemsCount = items.size,
            stats = stats,
            searchQuery = query,
            selectedType = selectedType,
            onlyLowStock = onlyLowStock,
            sortOption = sortOption,
            isLoading = !loaded,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProtectorListUiState(),
    )

    val selectedProtector: StateFlow<ProtectorWithPhones?> = combine(
        allProtectors,
        _selectedDetailId,
    ) { items, detailId ->
        detailId?.let { id -> items.firstOrNull { it.protector.id == id } }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null,
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onTypeSelected(type: ProtectorType?) {
        _selectedType.value = if (_selectedType.value == type) null else type
    }

    fun onToggleLowStock() {
        _onlyLowStock.value = !_onlyLowStock.value
    }

    fun onSortChange(sortOption: SortOption) {
        _sortOption.value = sortOption
    }

    fun resetFilters() {
        _searchQuery.value = ""
        _selectedType.value = null
        _onlyLowStock.value = false
    }

    fun openDetail(id: Long, navigateScreen: Boolean) {
        _selectedDetailId.value = id
        if (navigateScreen) {
            _currentScreen.value = AppScreen.Detail(id)
        }
    }

    fun openAddScreen() {
        _formState.value = AddEditFormState()
        _currentScreen.value = AppScreen.AddEdit(protectorId = null)
    }

    fun openEditScreen(protectorId: Long) {
        viewModelScope.launch {
            val existing = repository.getById(protectorId) ?: return@launch
            _formState.value = AddEditFormState(
                editingId = existing.protector.id,
                originalImagePath = existing.protector.imagePath,
                imagePath = existing.protector.imagePath,
                title = existing.protector.title,
                code = existing.protector.code,
                shelfLocation = existing.protector.shelfLocation,
                protectorType = existing.type,
                stockQuantity = existing.protector.stockQuantity,
                notes = existing.protector.notes,
                phones = existing.phones.map { PhoneDraft(it.modelName, it.brand) },
            )
            _currentScreen.value = AppScreen.AddEdit(protectorId = protectorId)
        }
    }

    fun navigateBackFromDetail() {
        _currentScreen.value = AppScreen.List
    }

    fun cancelAddEdit(returnToDetail: Boolean) {
        val current = _formState.value
        val editingId = current.editingId
        // Clean up any newly imported photo files that were never saved
        viewModelScope.launch {
            current.newlySavedImagePaths.forEach { path ->
                repository.deletePhotoFile(path)
            }
        }
        _formState.value = AddEditFormState()
        _currentScreen.value = if (returnToDetail && editingId != null) {
            AppScreen.Detail(editingId)
        } else {
            AppScreen.List
        }
    }

    fun adjustStock(protectorId: Long, delta: Int) {
        viewModelScope.launch {
            val current = repository.getById(protectorId) ?: return@launch
            repository.updateStock(protectorId, (current.protector.stockQuantity + delta).coerceAtLeast(0))
        }
    }

    fun deleteProtector(item: ProtectorWithPhones, returnToList: Boolean) {
        viewModelScope.launch {
            repository.deleteProtector(item)
            if (_selectedDetailId.value == item.protector.id) {
                _selectedDetailId.value = null
            }
            if (returnToList) {
                _currentScreen.value = AppScreen.List
            }
            _messages.tryEmit(UiMessage(R.string.msg_deleted))
        }
    }

    // region Add/Edit Form Actions

    fun updateTitle(value: String) {
        _formState.update { it.copy(title = value, titleError = null) }
    }

    fun updateCode(value: String) {
        _formState.update { it.copy(code = value, titleError = null) }
    }

    fun updateShelfLocation(value: String) {
        _formState.update { it.copy(shelfLocation = value) }
    }

    fun updateType(type: ProtectorType) {
        _formState.update { it.copy(protectorType = type) }
    }

    fun updateNotes(value: String) {
        _formState.update { it.copy(notes = value) }
    }

    fun adjustFormStock(delta: Int) {
        _formState.update { it.copy(stockQuantity = (it.stockQuantity + delta).coerceAtLeast(0)) }
    }

    fun updatePhoneInput(value: String) {
        _formState.update { it.copy(phoneInput = value, phonesError = null) }
    }

    fun appendBrandPrefix(prefix: String) {
        _formState.update { state ->
            val trimmed = state.phoneInput.trimStart()
            val next = if (trimmed.isEmpty()) prefix else "$prefix$trimmed"
            state.copy(phoneInput = next, phonesError = null)
        }
    }

    fun commitPhoneInput() {
        val raw = _formState.value.phoneInput
        val parsed = parseBulkPhoneModels(raw)
        if (parsed.isEmpty()) return

        val existingNorms = _formState.value.phones.map { normalizeSearchText(it.modelName) }.toMutableSet()
        val added = mutableListOf<PhoneDraft>()
        for (model in parsed) {
            val norm = normalizeSearchText(model)
            if (norm.isNotEmpty() && existingNorms.add(norm)) {
                added.add(PhoneDraft(modelName = model, brand = inferBrand(model)))
            }
        }

        if (added.isEmpty()) {
            _messages.tryEmit(UiMessage(R.string.msg_duplicate_skipped))
            _formState.update { it.copy(phoneInput = "") }
            return
        }

        _formState.update {
            it.copy(
                phones = it.phones + added,
                phoneInput = "",
                phonesError = null,
            )
        }
        if (added.size > 1) {
            _messages.tryEmit(UiMessage(R.string.msg_bulk_added, added.size))
        }
    }

    fun removeDraftPhone(modelName: String) {
        _formState.update { state ->
            state.copy(phones = state.phones.filterNot { it.modelName == modelName })
        }
    }

    fun createCameraUri(): Uri = repository.createCameraCaptureUri()

    fun onPhotoSelected(uri: Uri) {
        viewModelScope.launch {
            _formState.update { it.copy(isSavingPhoto = true) }
            val result = repository.savePhotoFromUri(uri)
            result.onSuccess { path ->
                _formState.update { state ->
                    state.copy(
                        imagePath = path,
                        newlySavedImagePaths = state.newlySavedImagePaths + path,
                        isSavingPhoto = false,
                    )
                }
            }.onFailure {
                _formState.update { it.copy(isSavingPhoto = false) }
                _messages.tryEmit(UiMessage(R.string.error_photo_save))
            }
        }
    }

    fun onCameraUnavailable() {
        _messages.tryEmit(UiMessage(R.string.error_camera_unavailable))
    }

    fun removeFormPhoto() {
        _formState.update { it.copy(imagePath = null) }
    }

    fun saveForm(navigateToDetailAfterSave: Boolean) {
        val current = _formState.value
        if (current.isSaving || current.isSavingPhoto) return

        // Auto-commit any un-added text sitting inside the phone input field
        val extraFromInput = parseBulkPhoneModels(current.phoneInput)
        val combinedDrafts = buildList {
            addAll(current.phones)
            val seen = current.phones.map { normalizeSearchText(it.modelName) }.toMutableSet()
            extraFromInput.forEach { model ->
                val norm = normalizeSearchText(model)
                if (norm.isNotEmpty() && seen.add(norm)) {
                    add(PhoneDraft(model, inferBrand(model)))
                }
            }
        }

        val cleanTitle = current.title.trim()
        val cleanCode = current.code.trim()
        val titleError = if (cleanTitle.isEmpty() && cleanCode.isEmpty()) {
            R.string.error_title_or_code_required
        } else {
            null
        }
        val phonesError = if (combinedDrafts.isEmpty()) {
            R.string.error_phones_required
        } else {
            null
        }

        if (titleError != null || phonesError != null) {
            _formState.update {
                it.copy(
                    phones = combinedDrafts,
                    phoneInput = if (extraFromInput.isNotEmpty()) "" else it.phoneInput,
                    titleError = titleError,
                    phonesError = phonesError,
                )
            }
            return
        }

        _formState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            runCatching {
                val entity = ScreenProtectorEntity(
                    id = current.editingId ?: 0L,
                    code = cleanCode,
                    title = cleanTitle.ifEmpty { cleanCode },
                    protectorType = current.protectorType.key,
                    imagePath = current.imagePath,
                    shelfLocation = current.shelfLocation.trim(),
                    stockQuantity = current.stockQuantity.coerceAtLeast(0),
                    notes = current.notes.trim(),
                )
                val savedId = repository.saveProtector(
                    protector = entity,
                    modelNames = combinedDrafts.map { it.modelName },
                    previousImagePath = current.originalImagePath,
                )
                // Clean up any abandoned intermediate photos from this editing session
                current.newlySavedImagePaths
                    .filter { it != current.imagePath }
                    .forEach { repository.deletePhotoFile(it) }
                savedId
            }.onSuccess { savedId ->
                _formState.value = AddEditFormState()
                _selectedDetailId.value = savedId
                _currentScreen.value = if (navigateToDetailAfterSave) {
                    AppScreen.Detail(savedId)
                } else {
                    AppScreen.List
                }
                _messages.tryEmit(UiMessage(R.string.msg_saved))
            }.onFailure {
                _formState.update { it.copy(isSaving = false) }
                _messages.tryEmit(UiMessage(R.string.error_generic_save))
            }
        }
    }

    // endregion
}
