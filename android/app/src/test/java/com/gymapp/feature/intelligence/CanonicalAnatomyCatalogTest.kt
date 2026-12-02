package com.gymapp.feature.intelligence

import com.gymapp.data.remote.dto.MuscleMapNodeDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanonicalAnatomyCatalogTest {

    @Test
    fun parentGroupsExpandToExactSubMuscles() {
        assertEquals(
            listOf("upper_chest", "middle_chest", "lower_chest"),
            CanonicalAnatomyCatalog.resolveLeafSlugs("chest"),
        )
        assertEquals(
            listOf("latissimus_dorsi", "trapezius", "rhomboids"),
            CanonicalAnatomyCatalog.resolveLeafSlugs("back"),
        )
        assertEquals(
            listOf("anterior_deltoid", "lateral_deltoid", "posterior_deltoid"),
            CanonicalAnatomyCatalog.resolveLeafSlugs("shoulders"),
        )
    }

    @Test
    fun all21LeafTargetsCoveredBetweenFrontAndBackViews() {
        val leafOnly = (CanonicalAnatomyCatalog.frontPrimarySlugs + CanonicalAnatomyCatalog.backPrimarySlugs)
            .filterNot { CanonicalAnatomyCatalog.parentChildren.containsKey(it) }
            .toSet()
        assertEquals(21, leafOnly.size)
    }

    @Test
    fun bilateralFilteringKeepsLeftRightIndependent() {
        val sample = listOf(
            sampleNode("upper_chest_left", "upper_chest", "left"),
            sampleNode("upper_chest_right", "upper_chest", "right"),
            sampleNode("middle_chest_left", "middle_chest", "left"),
            sampleNode("middle_chest_right", "middle_chest", "right"),
            sampleNode("abdominals", "abdominals", "bilateral"),
        )

        val leftChest = CanonicalAnatomyCatalog.filterNodesForSelection(
            sample,
            groupSlug = "chest",
            sideFilter = BilateralSideFilter.LEFT,
        )
        assertEquals(listOf("upper_chest_left", "middle_chest_left"), leftChest.map { it.muscleSlug })

        val rightUpper = CanonicalAnatomyCatalog.filterNodesForSelection(
            sample,
            groupSlug = "upper_chest",
            sideFilter = BilateralSideFilter.RIGHT,
        )
        assertEquals(listOf("upper_chest_right"), rightUpper.map { it.muscleSlug })

        val bothAbs = CanonicalAnatomyCatalog.filterNodesForSelection(
            sample,
            groupSlug = "abdominals",
            sideFilter = BilateralSideFilter.LEFT,
        )
        assertTrue(bothAbs.any { it.muscleSlug == "abdominals" })
    }

    private fun sampleNode(slug: String, groupSlug: String, side: String) = MuscleMapNodeDto(
        individualMuscleId = "id-$slug",
        muscleSlug = slug,
        anatomicalName = slug,
        muscleGroupSlug = groupSlug,
        muscleGroupName = groupSlug,
        side = side,
        meshNodeName = null,
        visualState = "not_recently_trained",
        stimulusScore = 0.0,
        normalizedStimulus = 0.0,
        effectiveSets = 0.0,
        volumeKg = 0.0,
        estimatedRecoveryHours = null,
        remainingRecoveryHours = 0.0,
        recoveryProgressPct = 100.0,
    )
}
