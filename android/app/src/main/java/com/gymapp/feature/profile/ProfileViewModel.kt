package com.gymapp.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.BuildConfig
import com.gymapp.core.designsystem.AppThemeMode
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.BodyMeasurementCreateDto
import com.gymapp.data.remote.dto.BodyMeasurementDto
import com.gymapp.data.remote.dto.UserMeResponseDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileUiState(
    val isLoading: Boolean = true,
    val profile: UserMeResponseDto? = null,
    val measurements: List<BodyMeasurementDto> = emptyList(),
    val weightInput: String = "",
    val bodyFatInput: String = "",
    val bodyFatMethodInput: String = "bioelectrical_impedance",
    val waistInput: String = "",
    val isSavingMeasurement: Boolean = false,
    val showLicensesDialog: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {

    val themeMode: StateFlow<AppThemeMode> = repo.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppThemeMode.DARK)

    val debugServerUrl: StateFlow<String> = repo.debugServerUrlFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuildConfig.API_BASE_URL)

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val me = repo.fetchAndCacheMe()
                val history = repo.fetchAndCacheMeasurements()
                me to history
            }.onSuccess { (me, history) ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        profile = me,
                        measurements = history,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = ApiErrorParser.toUserMessage(err, "Unable to load profile"))
                }
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repo.setThemeMode(mode) }
    }

    fun setDebugServerUrl(url: String) {
        viewModelScope.launch { repo.setDebugServerUrl(url.trim()) }
    }

    fun updateWeightInput(v: String) = _uiState.update { it.copy(weightInput = v, errorMessage = null) }
    fun updateBodyFatInput(v: String) = _uiState.update { it.copy(bodyFatInput = v, errorMessage = null) }
    fun updateBodyFatMethod(v: String) = _uiState.update { it.copy(bodyFatMethodInput = v, errorMessage = null) }
    fun updateWaistInput(v: String) = _uiState.update { it.copy(waistInput = v, errorMessage = null) }
    fun toggleLicensesDialog(show: Boolean) = _uiState.update { it.copy(showLicensesDialog = show) }

    fun logMeasurement() {
        val st = _uiState.value
        val weight = st.weightInput.toDoubleOrNull()
        val bf = st.bodyFatInput.toDoubleOrNull()
        val waist = st.waistInput.toDoubleOrNull()
        if (weight == null || weight !in 25.0..400.0) {
            _uiState.update { it.copy(errorMessage = "Enter a valid weight in kg (25–400).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingMeasurement = true, errorMessage = null) }
            runCatching {
                repo.addMeasurement(
                    BodyMeasurementCreateDto(
                        weightKg = weight,
                        bodyFatPct = bf,
                        bodyFatMethod = if (bf != null) st.bodyFatMethodInput else null,
                        waistCm = waist,
                    )
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isSavingMeasurement = false,
                        weightInput = "",
                        bodyFatInput = "",
                        waistInput = "",
                    )
                }
                refresh()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSavingMeasurement = false, errorMessage = ApiErrorParser.toUserMessage(err, "Save failed"))
                }
            }
        }
    }

    fun logout() {
        viewModelScope.launch { repo.logout() }
    }
}
