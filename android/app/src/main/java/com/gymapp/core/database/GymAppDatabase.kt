package com.gymapp.core.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_user_profile")
data class CachedUserProfileEntity(
    @PrimaryKey val userId: String,
    val email: String,
    val name: String,
    val ageYears: Int?,
    val gender: String?,
    val heightCm: Double?,
    val currentWeightKg: Double?,
    val bmi: Double?,
    val bmiCategory: String?,
    val bmiDisclaimer: String?,
    val experienceLevel: String,
    val primaryGoal: String?,
    val targetWeightKg: Double?,
    val workoutLocation: String,
    val preferredDurationMin: Int,
    val weeklyFrequency: Int,
    val onboardingCompleted: Boolean,
    val equipmentJson: String,
)

@Entity(tableName = "cached_body_measurements")
data class CachedBodyMeasurementEntity(
    @PrimaryKey val id: String,
    val recordedAt: String,
    val weightKg: Double,
    val heightCmSnapshot: Double?,
    val bmi: Double?,
    val bmiCategory: String?,
    val bodyFatPct: Double?,
    val bodyFatMethod: String?,
    val waistCm: Double?,
    val notes: String?,
)

@Entity(tableName = "cached_exercises")
data class CachedExerciseEntity(
    @PrimaryKey val id: String,
    val slug: String,
    val name: String,
    val category: String,
    val modality: String,
    val difficulty: String,
    val locationSupport: String,
    val equipmentSlug: String?,
    val equipmentName: String?,
    val primaryMusclesJson: String,
    val secondaryMusclesJson: String,
    val thumbnailUrl: String?,
    val suggestedSets: String,
    val suggestedReps: String,
)

@Entity(tableName = "cached_current_plan")
data class CachedCurrentPlanEntity(
    @PrimaryKey val id: String = "current",
    val planJson: String,
)

@Entity(tableName = "offline_workout_drafts")
data class OfflineWorkoutDraftEntity(
    @PrimaryKey val clientSessionId: String,
    val serverSessionId: String? = null,
    val expectedRevision: Int = 1,
    val syncState: String = "DRAFT", // DRAFT | PENDING_COMPLETE | SYNCED | CONFLICT
    val payloadJson: String,
    val updatedAtMillis: Long,
)

@Dao
interface ProfileCacheDao {
    @Query("SELECT * FROM cached_user_profile LIMIT 1")
    fun observeProfile(): Flow<CachedUserProfileEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: CachedUserProfileEntity)

    @Query("SELECT * FROM cached_body_measurements ORDER BY recordedAt DESC")
    fun observeMeasurements(): Flow<List<CachedBodyMeasurementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeasurements(items: List<CachedBodyMeasurementEntity>)

    @Query("DELETE FROM cached_user_profile")
    suspend fun clearProfile()

    @Query("DELETE FROM cached_body_measurements")
    suspend fun clearMeasurements()
}

@Dao
interface PlanningCacheDao {
    @Query("SELECT * FROM cached_exercises ORDER BY name ASC")
    fun observeExercises(): Flow<List<CachedExerciseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExercises(items: List<CachedExerciseEntity>)

    @Query("DELETE FROM cached_exercises WHERE id = :id")
    suspend fun deleteExerciseById(id: String)

    @Query("SELECT * FROM cached_current_plan WHERE id = 'current' LIMIT 1")
    fun observeCurrentPlan(): Flow<CachedCurrentPlanEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrentPlan(plan: CachedCurrentPlanEntity)

    @Query("DELETE FROM cached_current_plan")
    suspend fun clearCurrentPlan()
}

@Dao
interface WorkoutDraftDao {
    @Query("SELECT * FROM offline_workout_drafts ORDER BY updatedAtMillis DESC")
    fun observeDrafts(): Flow<List<OfflineWorkoutDraftEntity>>

    @Query("SELECT * FROM offline_workout_drafts WHERE syncState IN ('PENDING_COMPLETE', 'CONFLICT')")
    suspend fun getPendingOrConflicted(): List<OfflineWorkoutDraftEntity>

    @Query("SELECT * FROM offline_workout_drafts WHERE syncState = 'PENDING_COMPLETE' ORDER BY updatedAtMillis ASC")
    suspend fun getPendingSyncQueue(): List<OfflineWorkoutDraftEntity>

    @Query("SELECT * FROM offline_workout_drafts WHERE syncState = 'DRAFT' ORDER BY updatedAtMillis DESC LIMIT 1")
    suspend fun getLatestActiveDraft(): OfflineWorkoutDraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: OfflineWorkoutDraftEntity)

    @Query("DELETE FROM offline_workout_drafts WHERE clientSessionId = :clientSessionId")
    suspend fun deleteDraft(clientSessionId: String)

    @Query("DELETE FROM offline_workout_drafts")
    suspend fun clearAll()
}

@Database(
    entities = [
        CachedUserProfileEntity::class,
        CachedBodyMeasurementEntity::class,
        CachedExerciseEntity::class,
        CachedCurrentPlanEntity::class,
        OfflineWorkoutDraftEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class GymAppDatabase : RoomDatabase() {
    abstract fun profileCacheDao(): ProfileCacheDao
    abstract fun planningCacheDao(): PlanningCacheDao
    abstract fun workoutDraftDao(): WorkoutDraftDao
}
