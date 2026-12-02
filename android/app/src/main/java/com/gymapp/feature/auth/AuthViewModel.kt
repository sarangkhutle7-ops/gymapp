package com.gymapp.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.BuildConfig
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.EquipmentDto
import com.gymapp.data.remote.dto.UserProfileUpdateDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val isRegisterMode: Boolean = false,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class OnboardingUiState(
    val ageText: String = "",
    val gender: String = "",
    val heightCmText: String = "",
    val weightKgText: String = "",
    val experienceLevel: String = "beginner",
    val primaryGoal: String = "muscle_gain",
    val workoutLocation: String = "gym",
    val durationMinText: String = "60",
    val weeklyFrequency: Int = 4,
    val availableEquipment: List<EquipmentDto> = emptyList(),
    val selectedEquipmentSlugs: Set<String> = emptySet(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {

    val isLoggedIn: StateFlow<Boolean?> = repo.isLoggedInFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val debugServerUrl: StateFlow<String> = repo.debugServerUrlFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuildConfig.API_BASE_URL)

    val cachedProfile = repo.cachedProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _authState = MutableStateFlow(AuthUiState())
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _onboardingState = MutableStateFlow(OnboardingUiState())
    val onboardingState: StateFlow<OnboardingUiState> = _onboardingState.asStateFlow()

    fun toggleAuthMode() {
        _authState.update { it.copy(isRegisterMode = !it.isRegisterMode, errorMessage = null) }
    }

    fun updateName(v: String) = _authState.update { it.copy(name = v, errorMessage = null) }
    fun updateEmail(v: String) = _authState.update { it.copy(email = v, errorMessage = null) }
    fun updatePassword(v: String) = _authState.update { it.copy(password = v, errorMessage = null) }

    fun setDebugServerUrl(url: String) {
        viewModelScope.launch { repo.setDebugServerUrl(url.trim()) }
    }

    fun submitAuth() {
        val state = _authState.value
        if (state.email.isBlank() || state.password.length < 8 || (state.isRegisterMode && state.name.isBlank())) {
            _authState.update {
                it.copy(errorMessage = "Please enter a valid email, password (8+ chars), and name.")
            }
            return
        }
        viewModelScope.launch {
            _authState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = runCatching {
                if (state.isRegisterMode) {
                    repo.register(state.name.trim(), state.email.trim(), state.password)
                } else {
                    repo.login(state.email.trim(), state.password)
                }
            }
            result.onFailure { err ->
                val readableMsg = ApiErrorParser.toUserMessage(err, "Authentication failed")
                _authState.update {
                    it.copy(isLoading = false, errorMessage = readableMsg)
                }
            }.onSuccess {
                _authState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun loadEquipmentOptions() {
        viewModelScope.launch {
            runCatching { repo.listEquipment() }
                .onSuccess { list ->
                    _onboardingState.update { it.copy(availableEquipment = list) }
                }
        }
    }

    fun updateOnboarding(transform: (OnboardingUiState) -> OnboardingUiState) {
        _onboardingState.update { transform(it).copy(errorMessage = null) }
    }

    fun toggleEquipment(slug: String) {
        _onboardingState.update { st ->
            val updated = if (slug in st.selectedEquipmentSlugs) {
                st.selectedEquipmentSlugs - slug
            } else {
                st.selectedEquipmentSlugs + slug
            }
            st.copy(selectedEquipmentSlugs = updated)
        }
    }

    fun saveOnboarding(onComplete: () -> Unit) {
        val st = _onboardingState.value
        val age = st.ageText.toIntOrNull()
        val height = st.heightCmText.toDoubleOrNull()
        val weight = st.weightKgText.toDoubleOrNull()
        val duration = st.durationMinText.toIntOrNull() ?: 60

        if (height == null || height !in 90.0..260.0 || weight == null || weight !in 25.0..400.0) {
            _onboardingState.update { it.copy(errorMessage = "Enter realistic height (cm) and weight (kg).") }
            return
        }

        viewModelScope.launch {
            _onboardingState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                repo.updateProfile(
                    UserProfileUpdateDto(
                        ageYears = age,
                        gender = st.gender.takeIf { it.isNotBlank() },
                        heightCm = height,
                        currentWeightKg = weight,
                        experienceLevel = st.experienceLevel,
                        primaryGoal = st.primaryGoal,
                        workoutLocation = st.workoutLocation,
                        preferredDurationMin = duration.coerceIn(10, 240),
                        weeklyFrequency = st.weeklyFrequency.coerceIn(1, 7),
                        equipmentSlugs = st.selectedEquipmentSlugs.toList(),
                        onboardingCompleted = true,
                    )
                )
            }.onSuccess {
                _onboardingState.update { it.copy(isSaving = false) }
                onComplete()
            }.onFailure { err ->
                _onboardingState.update {
                    it.copy(isSaving = false, errorMessage = ApiErrorParser.toUserMessage(err, "Failed to save profile"))
                }
            }
        }
    }
}
