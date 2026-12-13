package com.gymapp.feature.exercises

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomExercisePreviewTest {
    @Test
    fun `buildPreviewMuscleNodes highlights primary red and secondary amber including parent expansion`() {
        val nodes = buildPreviewMuscleNodes(
            primarySlugs = setOf("chest"),
            secondarySlugs = setOf("triceps", "upper_chest"),
        )

        val upperChestStates = nodes.filter { it.muscleGroupSlug == "upper_chest" }.map { it.visualState }
        val middleChestStates = nodes.filter { it.muscleGroupSlug == "middle_chest" }.map { it.visualState }
        val lowerChestStates = nodes.filter { it.muscleGroupSlug == "lower_chest" }.map { it.visualState }
        val tricepsStates = nodes.filter { it.muscleGroupSlug == "triceps" }.map { it.visualState }
        val calvesStates = nodes.filter { it.muscleGroupSlug == "calves" }.map { it.visualState }

        // Primary chest overrides secondary upper_chest so primary stays red
        assertTrue(upperChestStates.isNotEmpty() && upperChestStates.all { it == "recently_trained" })
        assertTrue(middleChestStates.isNotEmpty() && middleChestStates.all { it == "recently_trained" })
        assertTrue(lowerChestStates.isNotEmpty() && lowerChestStates.all { it == "recently_trained" })
        // Secondary triceps highlights amber
        assertTrue(tricepsStates.isNotEmpty() && tricepsStates.all { it == "recovering" })
        // Unselected muscles stay not_recently_trained
        assertEquals(listOf("not_recently_trained", "not_recently_trained"), calvesStates)
    }
}
