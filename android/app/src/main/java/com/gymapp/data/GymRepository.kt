package com.gymapp.data

import com.gymapp.core.database.CachedBodyMeasurementEntity
import com.gymapp.core.database.CachedCurrentPlanEntity
import com.gymapp.core.database.CachedExerciseEntity
import com.gymapp.core.database.CachedUserProfileEntity
import com.gymapp.core.database.OfflineWorkoutDraftEntity
import com.gymapp.core.database.PlanningCacheDao
import com.gymapp.core.database.ProfileCacheDao
import com.gymapp.core.database.WorkoutDraftDao
import com.gymapp.core.datastore.AppPreferencesStorage
import com.gymapp.core.datastore.SecureTokenStorage
import com.gymapp.core.designsystem.AppThemeMode
import com.gymapp.core.network.ApiErrorParser
import com.gymapp.data.remote.GymApiService
import com.gymapp.data.remote.dto.AiChatRequestDto
import com.gymapp.data.remote.dto.AiChatResponseDto
import com.gymapp.data.remote.dto.AiRecommendationReadDto
import com.gymapp.data.remote.dto.AiRecommendationRequestDto
import com.gymapp.data.remote.dto.BodyMeasurementCreateDto
import com.gymapp.data.remote.dto.BodyMeasurementDto
import com.gymapp.data.remote.dto.ConflictDetailPayload
import com.gymapp.data.remote.dto.ConflictEnvelopeDto
import com.gymapp.data.remote.dto.CurrentWorkoutPlanDto
import com.gymapp.data.remote.dto.CustomExerciseCreateDto
import com.gymapp.data.remote.dto.DashboardSummaryDto
import com.gymapp.data.remote.dto.EquipmentDto
import com.gymapp.data.remote.dto.ExerciseAlternativesResponseDto
import com.gymapp.data.remote.dto.ExerciseDetailDto
import com.gymapp.data.remote.dto.ExerciseProgressionResponseDto
import com.gymapp.data.remote.dto.ExerciseSummaryDto
import com.gymapp.data.remote.dto.LoginRequestDto
import com.gymapp.data.remote.dto.LogoutRequestDto
import com.gymapp.data.remote.dto.MonthlyReportDto
import com.gymapp.data.remote.dto.MuscleBalanceResponseDto
import com.gymapp.data.remote.dto.MuscleGroupDto
import com.gymapp.data.remote.dto.MuscleMapResponseDto
import com.gymapp.data.remote.dto.MuscleReadinessCreateDto
import com.gymapp.data.remote.dto.MuscleReadinessResponseDto
import com.gymapp.data.remote.dto.MuscleRecoveryResponseDto
import com.gymapp.data.remote.dto.PersonalRecordDto
import com.gymapp.data.remote.dto.RegisterRequestDto
import com.gymapp.data.remote.dto.SessionExerciseInputDto
import com.gymapp.data.remote.dto.TrainingLoadResponseDto
import com.gymapp.data.remote.dto.UserMeResponseDto
import com.gymapp.data.remote.dto.UserProfileUpdateDto
import com.gymapp.data.remote.dto.WeeklyReportDto
import com.gymapp.data.remote.dto.WorkoutCompleteRequestDto
import com.gymapp.data.remote.dto.WorkoutSessionCreateDto
import com.gymapp.data.remote.dto.WorkoutSessionDto
import com.gymapp.data.remote.dto.WorkoutSessionUpdateDto
import com.gymapp.data.remote.dto.WorkoutSplitCreateDto
import com.gymapp.data.remote.dto.WorkoutSplitDto
import com.gymapp.data.remote.dto.WorkoutSplitUpdateDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class LocalWorkoutDraftPayload(
    val clientSessionId: String,
    val serverSessionId: String? = null,
    val splitId: String? = null,
    val splitDayId: String? = null,
    val workoutDayName: String,
    val durationSec: Int = 0,
    val sleepHoursPrior: Double? = null,
    val sessionNotes: String? = null,
    val exercises: List<SessionExerciseInputDto> = emptyList(),
)

sealed interface WorkoutSyncResult {
    data class Synced(val session: WorkoutSessionDto) : WorkoutSyncResult
    data class Conflict(val detail: ConflictDetailPayload) : WorkoutSyncResult
    data class QueuedOffline(val clientSessionId: String, val message: String) : WorkoutSyncResult
}

@Singleton
class GymRepository @Inject constructor(
    private val api: GymApiService,
    private val tokenStorage: SecureTokenStorage,
    private val appPrefs: AppPreferencesStorage,
    private val profileDao: ProfileCacheDao,
    private val planningDao: PlanningCacheDao,
    private val workoutDraftDao: WorkoutDraftDao,
    private val json: Json,
) {
    val isLoggedInFlow: Flow<Boolean> = tokenStorage.isLoggedInFlow
    val themeModeFlow: Flow<AppThemeMode> = appPrefs.themeModeFlow
    val debugServerUrlFlow: Flow<String> = appPrefs.debugServerUrlFlow
    val cachedProfileFlow: Flow<CachedUserProfileEntity?> = profileDao.observeProfile()
    val cachedMeasurementsFlow: Flow<List<CachedBodyMeasurementEntity>> = profileDao.observeMeasurements()
    val cachedExercisesFlow: Flow<List<CachedExerciseEntity>> = planningDao.observeExercises()
    val cachedCurrentPlanFlow: Flow<CachedCurrentPlanEntity?> = planningDao.observeCurrentPlan()
    val offlineDraftsFlow: Flow<List<OfflineWorkoutDraftEntity>> = workoutDraftDao.observeDrafts()

    suspend fun setThemeMode(mode: AppThemeMode) = appPrefs.setThemeMode(mode)

    suspend fun setDebugServerUrl(url: String) = appPrefs.setDebugServerUrl(url)

    suspend fun register(name: String, email: String, password: String) {
        val tokens = api.register(RegisterRequestDto(name = name, email = email, password = password))
        tokenStorage.saveTokens(tokens.accessToken, tokens.refreshToken)
        fetchAndCacheMe()
    }

    suspend fun login(email: String, password: String) {
        val tokens = api.login(LoginRequestDto(email = email, password = password))
        tokenStorage.saveTokens(tokens.accessToken, tokens.refreshToken)
        fetchAndCacheMe()
    }

    suspend fun logout() {
        val tokens = tokenStorage.getTokens()
        if (tokens != null) {
            runCatching { api.logout(LogoutRequestDto(tokens.refreshToken)) }
        }
        tokenStorage.clearTokens()
        profileDao.clearProfile()
        profileDao.clearMeasurements()
        planningDao.clearCurrentPlan()
        workoutDraftDao.clearAll()
    }

    suspend fun fetchAndCacheMe(): UserMeResponseDto {
        val me = api.getMe()
        cacheProfile(me)
        return me
    }

    suspend fun updateProfile(update: UserProfileUpdateDto): UserMeResponseDto {
        val me = api.updateMe(update)
        cacheProfile(me)
        return me
    }

    suspend fun listEquipment(location: String? = null): List<EquipmentDto> = api.listEquipment(location)

    suspend fun addMeasurement(payload: BodyMeasurementCreateDto): BodyMeasurementDto {
        val created = api.addBodyMeasurement(payload)
        fetchAndCacheMeasurements()
        fetchAndCacheMe()
        return created
    }

    suspend fun fetchAndCacheMeasurements(): List<BodyMeasurementDto> {
        val list = api.listBodyMeasurements()
        profileDao.upsertMeasurements(
            list.map {
                CachedBodyMeasurementEntity(
                    id = it.id,
                    recordedAt = it.recordedAt,
                    weightKg = it.weightKg,
                    heightCmSnapshot = it.heightCmSnapshot,
                    bmi = it.bmi,
                    bmiCategory = it.bmiCategory,
                    bodyFatPct = it.bodyFatPct,
                    bodyFatMethod = it.bodyFatMethod,
                    waistCm = it.waistCm,
                    notes = it.notes,
                )
            }
        )
        return list
    }

    suspend fun getDashboardSummary(): DashboardSummaryDto = api.getDashboardSummary()

    suspend fun listMuscles(): List<MuscleGroupDto> = api.listMuscles()

    suspend fun searchExercises(
        query: String? = null,
        muscleGroup: String? = null,
        primaryMuscle: String? = null,
        equipment: String? = null,
        difficulty: String? = null,
        location: String? = null,
        category: String? = null,
    ): List<ExerciseSummaryDto> {
        val collected = mutableListOf<ExerciseSummaryDto>()
        var offset = 0
        val pageSize = 1000
        while (true) {
            val response = api.listExercises(
                q = query?.takeIf { it.isNotBlank() },
                muscleGroup = muscleGroup,
                primaryMuscle = primaryMuscle,
                equipment = equipment,
                difficulty = difficulty,
                location = location,
                category = category,
                limit = pageSize,
                offset = offset,
            )
            collected += response.items
            if (collected.size >= response.total || response.items.isEmpty()) break
            offset += response.items.size
        }
        if (query.isNullOrBlank() && muscleGroup == null && primaryMuscle == null && equipment == null && difficulty == null && location == null && category == null) {
            planningDao.upsertExercises(
                collected.map {
                    CachedExerciseEntity(
                        id = it.id,
                        slug = it.slug,
                        name = it.name,
                        category = it.category,
                        modality = it.modality,
                        difficulty = it.difficulty,
                        locationSupport = it.locationSupport,
                        equipmentSlug = it.equipmentSlug,
                        equipmentName = it.equipmentName,
                        primaryMusclesJson = json.encodeToString(it.primaryMuscles),
                        secondaryMusclesJson = json.encodeToString(it.secondaryMuscles),
                        thumbnailUrl = it.thumbnailUrl,
                        suggestedSets = it.suggestedSets,
                        suggestedReps = it.suggestedReps,
                    )
                }
            )
        }
        return collected
    }

    suspend fun getCachedExercisesSnapshot(): List<ExerciseSummaryDto> {
        return planningDao.observeExercises().firstOrNull().orEmpty().map { ce ->
            ExerciseSummaryDto(
                id = ce.id,
                slug = ce.slug,
                name = ce.name,
                category = ce.category,
                modality = ce.modality,
                difficulty = ce.difficulty,
                locationSupport = ce.locationSupport,
                equipmentSlug = ce.equipmentSlug,
                equipmentName = ce.equipmentName,
                primaryMuscles = runCatching { json.decodeFromString<List<String>>(ce.primaryMusclesJson) }.getOrDefault(emptyList()),
                secondaryMuscles = runCatching { json.decodeFromString<List<String>>(ce.secondaryMusclesJson) }.getOrDefault(emptyList()),
                thumbnailUrl = ce.thumbnailUrl,
                suggestedSets = ce.suggestedSets,
                suggestedReps = ce.suggestedReps,
            )
        }
    }

    suspend fun getExerciseDetail(idOrSlug: String): ExerciseDetailDto = api.getExerciseDetail(idOrSlug)

    suspend fun createCustomExercise(payload: CustomExerciseCreateDto): ExerciseDetailDto {
        val created = api.createCustomExercise(payload)
        runCatching { searchExercises() }
        return created
    }

    suspend fun deleteCustomExercise(exerciseId: String) {
        val res = api.deleteCustomExercise(exerciseId)
        if (!res.isSuccessful) {
            throw retrofit2.HttpException(res)
        }
        planningDao.deleteExerciseById(exerciseId)
        runCatching { searchExercises() }
    }

    suspend fun listWorkoutSplits(): List<WorkoutSplitDto> = api.listWorkoutSplits()

    suspend fun createWorkoutSplit(payload: WorkoutSplitCreateDto): WorkoutSplitDto =
        api.createWorkoutSplit(payload)

    suspend fun updateWorkoutSplit(splitId: String, payload: WorkoutSplitUpdateDto): WorkoutSplitDto =
        api.updateWorkoutSplit(splitId, payload)

    suspend fun deleteWorkoutSplit(splitId: String) {
        api.deleteWorkoutSplit(splitId)
    }

    suspend fun activateWorkoutSplit(splitId: String): WorkoutSplitDto =
        api.activateWorkoutSplit(splitId)

    suspend fun getCurrentWorkoutPlan(): CurrentWorkoutPlanDto {
        val plan = api.getCurrentWorkoutPlan()
        planningDao.upsertCurrentPlan(CachedCurrentPlanEntity(planJson = json.encodeToString(plan)))
        return plan
    }

    suspend fun saveLocalWorkoutDraft(
        draft: LocalWorkoutDraftPayload,
        expectedRevision: Int = 1,
        syncState: String = "DRAFT",
    ) {
        workoutDraftDao.upsertDraft(
            OfflineWorkoutDraftEntity(
                clientSessionId = draft.clientSessionId,
                serverSessionId = draft.serverSessionId,
                expectedRevision = expectedRevision,
                syncState = syncState,
                payloadJson = json.encodeToString(draft),
                updatedAtMillis = System.currentTimeMillis(),
            )
        )
    }

    suspend fun syncAndCompleteWorkout(
        draft: LocalWorkoutDraftPayload,
        expectedRevision: Int = 1,
    ): WorkoutSyncResult {
        var resolvedDraft = draft
        return try {
            val serverSessionId = draft.serverSessionId ?: run {
                val created = api.createWorkout(
                    body = WorkoutSessionCreateDto(
                        clientSessionId = draft.clientSessionId,
                        splitId = draft.splitId,
                        splitDayId = draft.splitDayId,
                        workoutDayName = draft.workoutDayName,
                        sleepHoursPrior = draft.sleepHoursPrior,
                        sessionNotes = draft.sessionNotes,
                        exercises = draft.exercises,
                    ),
                    idempotencyKey = "create-${draft.clientSessionId}",
                )
                created.id
            }
            if (resolvedDraft.serverSessionId == null) {
                resolvedDraft = draft.copy(serverSessionId = serverSessionId)
                saveLocalWorkoutDraft(resolvedDraft, expectedRevision, "PENDING_COMPLETE")
            }

            val completeResp = api.completeWorkout(
                sessionId = serverSessionId,
                body = WorkoutCompleteRequestDto(
                    expectedRevision = if (draft.serverSessionId != null) expectedRevision else null,
                    durationSec = resolvedDraft.durationSec,
                    sleepHoursPrior = resolvedDraft.sleepHoursPrior,
                    sessionNotes = resolvedDraft.sessionNotes,
                    exercises = resolvedDraft.exercises,
                ),
                idempotencyKey = "complete-${resolvedDraft.clientSessionId}-r$expectedRevision",
            )

            if (completeResp.isSuccessful) {
                val body = completeResp.body()!!
                workoutDraftDao.deleteDraft(resolvedDraft.clientSessionId)
                WorkoutSyncResult.Synced(body)
            } else if (completeResp.code() == 409) {
                val errBody = completeResp.errorBody()?.string()
                val conflict = errBody?.let {
                    runCatching { json.decodeFromString<ConflictEnvelopeDto>(it).detail }.getOrNull()
                }
                if (conflict != null) {
                    saveLocalWorkoutDraft(
                        draft = resolvedDraft,
                        expectedRevision = expectedRevision,
                        syncState = "CONFLICT",
                    )
                    WorkoutSyncResult.Conflict(conflict)
                } else {
                    saveLocalWorkoutDraft(resolvedDraft, expectedRevision, "PENDING_COMPLETE")
                    WorkoutSyncResult.QueuedOffline(resolvedDraft.clientSessionId, "Server conflict (409)")
                }
            } else {
                saveLocalWorkoutDraft(resolvedDraft, expectedRevision, "PENDING_COMPLETE")
                WorkoutSyncResult.QueuedOffline(resolvedDraft.clientSessionId, "Sync deferred (HTTP ${completeResp.code()})")
            }
        } catch (err: Exception) {
            saveLocalWorkoutDraft(resolvedDraft, expectedRevision, "PENDING_COMPLETE")
            val reason = ApiErrorParser.toUserMessage(err, "Network unavailable")
            WorkoutSyncResult.QueuedOffline(
                resolvedDraft.clientSessionId,
                "Saved offline on device; syncs automatically when online ($reason).",
            )
        }
    }

    /** Flush all offline-queued completed workouts idempotently when cloud API is reachable. */
    suspend fun syncPendingWorkouts(): Int {
        val pending = workoutDraftDao.getPendingSyncQueue()
        if (pending.isEmpty()) return 0
        var syncedCount = 0
        for (entity in pending) {
            val payload = runCatching {
                json.decodeFromString<LocalWorkoutDraftPayload>(entity.payloadJson)
            }.getOrNull() ?: continue
            val withServer = if (payload.serverSessionId == null && entity.serverSessionId != null) {
                payload.copy(serverSessionId = entity.serverSessionId)
            } else {
                payload
            }
            if (syncAndCompleteWorkout(withServer, entity.expectedRevision) is WorkoutSyncResult.Synced) {
                syncedCount++
            }
        }
        return syncedCount
    }

    suspend fun getLatestActiveDraft(): Pair<LocalWorkoutDraftPayload, Int>? {
        val entity = workoutDraftDao.getLatestActiveDraft() ?: return null
        val payload = runCatching {
            json.decodeFromString<LocalWorkoutDraftPayload>(entity.payloadJson)
        }.getOrNull() ?: return null
        return payload to entity.expectedRevision
    }

    suspend fun updateCompletedWorkout(
        sessionId: String,
        expectedRevision: Int,
        forceOverwrite: Boolean,
        payload: WorkoutSessionUpdateDto,
    ): WorkoutSyncResult {
        val resp = api.updateWorkout(
            sessionId = sessionId,
            body = payload.copy(expectedRevision = expectedRevision, forceOverwrite = forceOverwrite),
        )
        return if (resp.isSuccessful) {
            WorkoutSyncResult.Synced(resp.body()!!)
        } else if (resp.code() == 409) {
            val errBody = resp.errorBody()?.string()
            val conflict = errBody?.let {
                runCatching { json.decodeFromString<ConflictEnvelopeDto>(it).detail }.getOrNull()
            }
            if (conflict != null) WorkoutSyncResult.Conflict(conflict)
            else WorkoutSyncResult.QueuedOffline(sessionId, "Revision conflict (409)")
        } else {
            WorkoutSyncResult.QueuedOffline(sessionId, "Update failed (HTTP ${resp.code()})")
        }
    }

    suspend fun resolveDiscardConflict(clientSessionId: String) {
        workoutDraftDao.deleteDraft(clientSessionId)
    }

    suspend fun getWorkoutHistory(): List<WorkoutSessionDto> = api.getWorkoutHistory().items

    suspend fun listPersonalRecords(): List<PersonalRecordDto> = api.listPersonalRecords()

    suspend fun getMuscleMap(period: String = "7d"): MuscleMapResponseDto = api.getMuscleMap(period)

    suspend fun getMuscleRecovery(): MuscleRecoveryResponseDto = api.getMuscleRecovery()

    suspend fun submitMuscleReadiness(payload: MuscleReadinessCreateDto): MuscleReadinessResponseDto =
        api.submitMuscleReadiness(payload)

    suspend fun getExerciseProgression(exerciseId: String): ExerciseProgressionResponseDto =
        api.getExerciseProgression(exerciseId)

    suspend fun getMuscleBalance(days: Int = 7): MuscleBalanceResponseDto =
        api.getMuscleBalance(days)

    suspend fun getExerciseAlternatives(
        exerciseId: String,
        useMyEquipment: Boolean = true,
    ): ExerciseAlternativesResponseDto = api.getExerciseAlternatives(exerciseId, useMyEquipment)

    suspend fun getTrainingLoad(): TrainingLoadResponseDto = api.getTrainingLoad()

    suspend fun generateAiRecommendations(type: String = "next_session"): AiRecommendationReadDto =
        api.generateAiRecommendations(AiRecommendationRequestDto(recommendationType = type))

    suspend fun getAiRecommendationsHistory(): List<AiRecommendationReadDto> =
        api.getAiRecommendationsHistory()

    suspend fun chatWithAiCoach(message: String, conversationId: String?): AiChatResponseDto =
        api.chatWithAiCoach(AiChatRequestDto(message = message, conversationId = conversationId))

    suspend fun getWeeklyReport(days: Int = 7): WeeklyReportDto = api.getWeeklyReport(days)

    suspend fun getMonthlyReport(days: Int = 30): MonthlyReportDto = api.getMonthlyReport(days)

    private suspend fun cacheProfile(me: UserMeResponseDto) {
        profileDao.upsertProfile(
            CachedUserProfileEntity(
                userId = me.id,
                email = me.email,
                name = me.name,
                ageYears = me.ageYears,
                gender = me.gender,
                heightCm = me.heightCm,
                currentWeightKg = me.currentWeightKg,
                bmi = me.bmi,
                bmiCategory = me.bmiCategory,
                bmiDisclaimer = me.bmiDisclaimer,
                experienceLevel = me.experienceLevel,
                primaryGoal = me.primaryGoal,
                targetWeightKg = me.targetWeightKg,
                workoutLocation = me.workoutLocation,
                preferredDurationMin = me.preferredDurationMin,
                weeklyFrequency = me.weeklyFrequency,
                onboardingCompleted = me.onboardingCompleted,
                equipmentJson = json.encodeToString(me.equipment),
            )
        )
    }
}
