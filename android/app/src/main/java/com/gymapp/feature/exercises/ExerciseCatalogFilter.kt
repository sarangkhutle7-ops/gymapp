package com.gymapp.feature.exercises

import com.gymapp.data.remote.dto.ExerciseSummaryDto

/** Filters library exercises for split building and live workout pickers without hiding any catalog items by default. */
object ExerciseCatalogFilter {
    private val parentAliases: Map<String, Set<String>> = mapOf(
        "chest" to setOf("chest", "upper chest", "middle chest", "lower chest"),
        "back" to setOf("back", "latissimus dorsi", "trapezius", "rhomboids"),
        "shoulders" to setOf(
            "shoulders",
            "anterior deltoid",
            "anterior deltoids",
            "lateral deltoid",
            "lateral deltoids",
            "posterior deltoid",
            "posterior deltoids",
        ),
    )

    fun filter(
        exercises: List<ExerciseSummaryDto>,
        query: String = "",
        muscleFilterName: String? = null,
        targetMuscleNames: Set<String> = emptySet(),
        locationFilter: String? = null,
    ): List<ExerciseSummaryDto> {
        val q = query.trim().lowercase()
        val loc = locationFilter?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

        val activeTargets = buildSet {
            muscleFilterName?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let { add(it) }
            targetMuscleNames.forEach { n -> n.trim().lowercase().takeIf { it.isNotBlank() }?.let(::add) }
        }
        val expandedTargets = activeTargets.flatMap { name ->
            parentAliases[name] ?: setOf(name)
        }.toSet()

        return exercises.filter { ex ->
            val matchesLocation = loc == null ||
                ex.locationSupport.equals(loc, ignoreCase = true) ||
                ex.locationSupport.equals("both", ignoreCase = true)

            val allMuscleLower = (ex.primaryMuscles + ex.secondaryMuscles).map { it.trim().lowercase() }
            val matchesMuscle = expandedTargets.isEmpty() || allMuscleLower.any { m -> m in expandedTargets }

            val matchesQuery = q.isEmpty() ||
                ex.name.contains(q, ignoreCase = true) ||
                (ex.equipmentName?.contains(q, ignoreCase = true) == true) ||
                ex.category.contains(q, ignoreCase = true) ||
                ex.primaryMuscles.any { it.contains(q, ignoreCase = true) } ||
                ex.secondaryMuscles.any { it.contains(q, ignoreCase = true) }

            matchesLocation && matchesMuscle && matchesQuery
        }
    }
}
