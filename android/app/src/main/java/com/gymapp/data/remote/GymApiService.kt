package com.gymapp.data.remote

import com.gymapp.data.remote.dto.AiChatRequestDto
import com.gymapp.data.remote.dto.AiChatResponseDto
import com.gymapp.data.remote.dto.AiRecommendationReadDto
import com.gymapp.data.remote.dto.AiRecommendationRequestDto
import com.gymapp.data.remote.dto.BodyMeasurementCreateDto
import com.gymapp.data.remote.dto.BodyMeasurementDto
import com.gymapp.data.remote.dto.CurrentWorkoutPlanDto
import com.gymapp.data.remote.dto.CustomExerciseCreateDto
import com.gymapp.data.remote.dto.DashboardSummaryDto
import com.gymapp.data.remote.dto.EquipmentDto
import com.gymapp.data.remote.dto.ExerciseAlternativesResponseDto
import com.gymapp.data.remote.dto.ExerciseDetailDto
import com.gymapp.data.remote.dto.ExerciseListResponseDto
import com.gymapp.data.remote.dto.ExerciseProgressionResponseDto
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
import com.gymapp.data.remote.dto.RefreshRequestDto
import com.gymapp.data.remote.dto.RegisterRequestDto
import com.gymapp.data.remote.dto.TokenResponseDto
import com.gymapp.data.remote.dto.TrainingLoadResponseDto
import com.gymapp.data.remote.dto.UserMeResponseDto
import com.gymapp.data.remote.dto.UserProfileUpdateDto
import com.gymapp.data.remote.dto.WeeklyReportDto
import com.gymapp.data.remote.dto.WorkoutCompleteRequestDto
import com.gymapp.data.remote.dto.WorkoutHistoryResponseDto
import com.gymapp.data.remote.dto.WorkoutSessionCreateDto
import com.gymapp.data.remote.dto.WorkoutSessionDto
import com.gymapp.data.remote.dto.WorkoutSessionUpdateDto
import com.gymapp.data.remote.dto.WorkoutSplitCreateDto
import com.gymapp.data.remote.dto.WorkoutSplitDto
import com.gymapp.data.remote.dto.WorkoutSplitUpdateDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface GymApiService {
    @POST("api/v1/auth/register")
    suspend fun register(@Body body: RegisterRequestDto): TokenResponseDto

    @POST("api/v1/auth/login")
    suspend fun login(@Body body: LoginRequestDto): TokenResponseDto

    @POST("api/v1/auth/refresh")
    suspend fun refresh(@Body body: RefreshRequestDto): Response<TokenResponseDto>

    @POST("api/v1/auth/logout")
    suspend fun logout(@Body body: LogoutRequestDto): Response<Unit>

    @GET("api/v1/users/me")
    suspend fun getMe(): UserMeResponseDto

    @PUT("api/v1/users/me")
    suspend fun updateMe(@Body body: UserProfileUpdateDto): UserMeResponseDto

    @GET("api/v1/equipment")
    suspend fun listEquipment(@Query("location") location: String? = null): List<EquipmentDto>

    @POST("api/v1/users/body-measurements")
    suspend fun addBodyMeasurement(@Body body: BodyMeasurementCreateDto): BodyMeasurementDto

    @GET("api/v1/users/body-measurements")
    suspend fun listBodyMeasurements(@Query("limit") limit: Int = 50): List<BodyMeasurementDto>

    @GET("api/v1/dashboard/summary")
    suspend fun getDashboardSummary(): DashboardSummaryDto

    @GET("api/v1/muscles")
    suspend fun listMuscles(): List<MuscleGroupDto>

    @GET("api/v1/exercises")
    suspend fun listExercises(
        @Query("q") q: String? = null,
        @Query("muscle_group") muscleGroup: String? = null,
        @Query("primary_muscle") primaryMuscle: String? = null,
        @Query("equipment") equipment: String? = null,
        @Query("difficulty") difficulty: String? = null,
        @Query("location") location: String? = null,
        @Query("category") category: String? = null,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
    ): ExerciseListResponseDto

    @GET("api/v1/exercises/{id}")
    suspend fun getExerciseDetail(@Path("id") idOrSlug: String): ExerciseDetailDto

    @POST("api/v1/exercises")
    suspend fun createCustomExercise(@Body body: CustomExerciseCreateDto): ExerciseDetailDto

    @DELETE("api/v1/exercises/{id}")
    suspend fun deleteCustomExercise(@Path("id") exerciseId: String): Response<Unit>

    @GET("api/v1/workout-splits")
    suspend fun listWorkoutSplits(): List<WorkoutSplitDto>

    @POST("api/v1/workout-splits")
    suspend fun createWorkoutSplit(@Body body: WorkoutSplitCreateDto): WorkoutSplitDto

    @PUT("api/v1/workout-splits/{id}")
    suspend fun updateWorkoutSplit(
        @Path("id") splitId: String,
        @Body body: WorkoutSplitUpdateDto,
    ): WorkoutSplitDto

    @DELETE("api/v1/workout-splits/{id}")
    suspend fun deleteWorkoutSplit(@Path("id") splitId: String): Response<Unit>

    @POST("api/v1/workout-splits/{id}/activate")
    suspend fun activateWorkoutSplit(@Path("id") splitId: String): WorkoutSplitDto

    @GET("api/v1/workout-plans/current")
    suspend fun getCurrentWorkoutPlan(): CurrentWorkoutPlanDto

    @POST("api/v1/workouts")
    suspend fun createWorkout(
        @Body body: WorkoutSessionCreateDto,
        @Header("Idempotency-Key") idempotencyKey: String? = null,
    ): WorkoutSessionDto

    @GET("api/v1/workouts/history")
    suspend fun getWorkoutHistory(
        @Query("status") status: String? = null,
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
    ): WorkoutHistoryResponseDto

    @GET("api/v1/workouts/{id}")
    suspend fun getWorkoutDetail(@Path("id") sessionId: String): WorkoutSessionDto

    @PUT("api/v1/workouts/{id}")
    suspend fun updateWorkout(
        @Path("id") sessionId: String,
        @Body body: WorkoutSessionUpdateDto,
    ): Response<WorkoutSessionDto>

    @POST("api/v1/workouts/{id}/complete")
    suspend fun completeWorkout(
        @Path("id") sessionId: String,
        @Body body: WorkoutCompleteRequestDto,
        @Header("Idempotency-Key") idempotencyKey: String? = null,
    ): Response<WorkoutSessionDto>

    @GET("api/v1/personal-records")
    suspend fun listPersonalRecords(
        @Query("exercise_id") exerciseId: String? = null,
    ): List<PersonalRecordDto>

    @GET("api/v1/muscle-map")
    suspend fun getMuscleMap(
        @Query("period") period: String = "7d",
    ): MuscleMapResponseDto

    @GET("api/v1/muscle-recovery")
    suspend fun getMuscleRecovery(): MuscleRecoveryResponseDto

    @POST("api/v1/muscle-readiness")
    suspend fun submitMuscleReadiness(
        @Body body: MuscleReadinessCreateDto,
    ): MuscleReadinessResponseDto

    @GET("api/v1/progression/{exerciseId}")
    suspend fun getExerciseProgression(@Path("exerciseId") exerciseId: String): ExerciseProgressionResponseDto

    @GET("api/v1/muscle-balance")
    suspend fun getMuscleBalance(@Query("days") days: Int = 7): MuscleBalanceResponseDto

    @GET("api/v1/exercises/{exerciseId}/alternatives")
    suspend fun getExerciseAlternatives(
        @Path("exerciseId") exerciseId: String,
        @Query("use_my_equipment") useMyEquipment: Boolean = true,
    ): ExerciseAlternativesResponseDto

    @GET("api/v1/training-load")
    suspend fun getTrainingLoad(): TrainingLoadResponseDto

    @POST("api/v1/ai/recommendations")
    suspend fun generateAiRecommendations(
        @Body body: AiRecommendationRequestDto,
    ): AiRecommendationReadDto

    @GET("api/v1/ai/recommendations/history")
    suspend fun getAiRecommendationsHistory(): List<AiRecommendationReadDto>

    @POST("api/v1/ai/chat")
    suspend fun chatWithAiCoach(@Body body: AiChatRequestDto): AiChatResponseDto

    @GET("api/v1/reports/weekly")
    suspend fun getWeeklyReport(@Query("days") days: Int = 7): WeeklyReportDto

    @GET("api/v1/reports/monthly")
    suspend fun getMonthlyReport(@Query("days") days: Int = 30): MonthlyReportDto
}
