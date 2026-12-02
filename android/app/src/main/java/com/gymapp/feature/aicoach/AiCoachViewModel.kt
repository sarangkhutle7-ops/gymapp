package com.gymapp.feature.aicoach

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.GymRepository
import com.gymapp.data.remote.dto.AiMessageDto
import com.gymapp.data.remote.dto.AiRecommendationReadDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AiCoachUiState(
    val conversationId: String? = null,
    val messages: List<AiMessageDto> = emptyList(),
    val suggestedQuestions: List<String> = listOf(
        "What should I train today?",
        "Which muscles have I neglected this week?",
        "Is my chest potentially ready for another session?",
        "Analyze my last seven days of workouts.",
        "Am I increasing my weekly training volume too quickly?",
    ),
    val inputMessage: String = "",
    val recommendations: List<AiRecommendationReadDto> = emptyList(),
    val isSending: Boolean = false,
    val isGeneratingRec: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class AiCoachViewModel @Inject constructor(
    private val repo: GymRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiCoachUiState())
    val uiState: StateFlow<AiCoachUiState> = _uiState.asStateFlow()

    init {
        loadRecommendationsHistory()
    }

    fun updateInput(text: String) = _uiState.update { it.copy(inputMessage = text, errorMessage = null) }

    fun sendMessage(overrideText: String? = null) {
        val text = (overrideText ?: _uiState.value.inputMessage).trim()
        if (text.isEmpty() || _uiState.value.isSending) return

        val optimisticUserMsg = AiMessageDto(
            id = "local-${System.currentTimeMillis()}",
            role = "user",
            content = text,
            createdAt = "",
        )
        _uiState.update {
            it.copy(
                messages = it.messages + optimisticUserMsg,
                inputMessage = if (overrideText == null) "" else it.inputMessage,
                isSending = true,
                errorMessage = null,
            )
        }

        viewModelScope.launch {
            runCatching {
                repo.chatWithAiCoach(text, _uiState.value.conversationId)
            }.onSuccess { resp ->
                _uiState.update {
                    it.copy(
                        conversationId = resp.conversationId,
                        messages = it.messages + resp.assistantMessage,
                        suggestedQuestions = resp.suggestedFollowups.ifEmpty { it.suggestedQuestions },
                        isSending = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSending = false, errorMessage = ApiErrorParser.toUserMessage(err, "AI Coach request failed"))
                }
            }
        }
    }

    fun generateRecommendation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingRec = true, errorMessage = null) }
            runCatching { repo.generateAiRecommendations("next_session") }
                .onSuccess { rec ->
                    _uiState.update {
                        it.copy(
                            isGeneratingRec = false,
                            recommendations = listOf(rec) + it.recommendations,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isGeneratingRec = false, errorMessage = ApiErrorParser.toUserMessage(err, "Unable to generate recommendation"))
                    }
                }
        }
    }

    private fun loadRecommendationsHistory() {
        viewModelScope.launch {
            runCatching { repo.getAiRecommendationsHistory() }
                .onSuccess { list -> _uiState.update { it.copy(recommendations = list) } }
        }
    }
}
