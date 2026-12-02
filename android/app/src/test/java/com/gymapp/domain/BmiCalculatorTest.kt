package com.gymapp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BmiCalculatorTest {
    @Test
    fun `calculates normal bmi accurately`() {
        val res = BmiCalculator.calculate(weightKg = 70.0, heightCm = 175.0)
        assertNotNull(res)
        assertEquals(22.86, res!!.bmi, 0.001)
        assertEquals("Normal weight", res.category)
    }

    @Test
    fun `returns null for invalid inputs`() {
        assertNull(BmiCalculator.calculate(0.0, 175.0))
        assertNull(BmiCalculator.calculate(70.0, -5.0))
    }
}
