package com.mathgenius.math.model

import org.junit.Assert.assertEquals
import org.junit.Test

class MathCategoryAndModeTest {

    @Test
    fun allEightInitialCategoriesAreDefinedAndRoundTripByStorageKey() {
        val expectedNames = listOf(
            "Arithmetic",
            "Algebra",
            "Geometry",
            "Trigonometry",
            "Fractions",
            "Calculus",
            "Statistics",
            "Probability"
        )
        assertEquals(expectedNames, MathCategory.entries.map { it.displayName })

        MathCategory.entries.forEach { category ->
            assertEquals(category, MathCategory.fromStorageKey(category.storageKey))
        }
        assertEquals(MathCategory.ARITHMETIC, MathCategory.fromStorageKey("unknown_topic"))
    }

    @Test
    fun solvingModeRoundTripsByStorageKey() {
        SolvingMode.entries.forEach { mode ->
            assertEquals(mode, SolvingMode.fromStorageKey(mode.storageKey))
        }
        assertEquals(SolvingMode.OFFLINE_ENGINE, SolvingMode.fromStorageKey(null))
    }
}
