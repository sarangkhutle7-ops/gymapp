package com.gymapp.feature.exercises

import com.gymapp.data.remote.dto.ExerciseSummaryDto
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseCatalogFilterTest {
    private val sampleExercises = listOf(
        ExerciseSummaryDto(
            id = "1",
            slug = "incline-dumbbell-press",
            name = "Incline Dumbbell Press",
            category = "compound",
            modality = "weighted",
            difficulty = "beginner",
            locationSupport = "both",
            equipmentSlug = "dumbbell",
            equipmentName = "Dumbbells",
            primaryMuscles = listOf("Upper Chest"),
            secondaryMuscles = listOf("Middle Chest", "Anterior Deltoids"),
            suggestedSets = "3-4",
            suggestedReps = "8-12",
        ),
        ExerciseSummaryDto(
            id = "2",
            slug = "lat-pulldown",
            name = "Lat Pulldown",
            category = "compound",
            modality = "weighted",
            difficulty = "beginner",
            locationSupport = "gym",
            equipmentSlug = "lat_pulldown",
            equipmentName = "Lat Pulldown Station",
            primaryMuscles = listOf("Latissimus Dorsi"),
            secondaryMuscles = listOf("Rhomboids", "Biceps"),
            suggestedSets = "3-4",
            suggestedReps = "8-12",
        ),
        ExerciseSummaryDto(
            id = "3",
            slug = "push-up",
            name = "Push-Up",
            category = "compound",
            modality = "bodyweight",
            difficulty = "beginner",
            locationSupport = "home",
            equipmentSlug = "bodyweight",
            equipmentName = "Bodyweight Only",
            primaryMuscles = listOf("Middle Chest"),
            secondaryMuscles = listOf("Triceps"),
            suggestedSets = "3-4",
            suggestedReps = "10-20",
        ),
    )

    @Test
    fun `default filter exposes all library exercises`() {
        val all = ExerciseCatalogFilter.filter(sampleExercises)
        assertEquals(3, all.size)
    }

    @Test
    fun `parent muscle alias matches leaf chest subdivisions`() {
        val chest = ExerciseCatalogFilter.filter(sampleExercises, muscleFilterName = "Chest")
        assertEquals(listOf("incline-dumbbell-press", "push-up"), chest.map { it.slug })
    }

    @Test
    fun `search query and location filter include both-location items`() {
        val homeResults = ExerciseCatalogFilter.filter(sampleExercises, locationFilter = "home")
        assertEquals(listOf("incline-dumbbell-press", "push-up"), homeResults.map { it.slug })

        val eqMatch = ExerciseCatalogFilter.filter(sampleExercises, query = "pulldown")
        assertEquals(listOf("lat-pulldown"), eqMatch.map { it.slug })
    }
}
