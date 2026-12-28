package com.example.dailylearn.feature.assessment.presentation

import androidx.compose.ui.text.style.BaselineShift
import org.junit.Assert.assertEquals
import org.junit.Test

class ExerciseMathTextTest {
    @Test
    fun rendersNestedFractionsAndRoots() {
        assertEquals(
            "(1) ∕ (√(2 + (1) ∕ (3)))",
            formatExerciseMath("""\[\frac{1}{\sqrt{2 + \frac{1}{3}}}\]""").text,
        )
    }

    @Test
    fun distinguishesSummationBoundsAndRendersSymbols() {
        val result = formatExerciseMath("""\(\sum_{i=1}^{n} x_i^2 \leq \infty\)""")
        assertEquals("∑i=1n xi2 ≤ ∞", result.text)
        assertEquals(
            listOf(BaselineShift.Subscript, BaselineShift.Superscript, BaselineShift.Subscript, BaselineShift.Superscript),
            result.spanStyles.map { it.item.baselineShift },
        )
    }

    @Test
    fun preservesUnknownCommandsAndOrdinaryText() {
        val text = """Kết quả: \unknown{a}; giá $20."""
        assertEquals(text, formatExerciseMath(text).text)
    }
}
