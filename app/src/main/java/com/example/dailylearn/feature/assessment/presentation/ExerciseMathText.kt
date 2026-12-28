package com.example.dailylearn.feature.assessment.presentation

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

private val Fraction = Regex("""\\frac\{([^{}]+)\}\{([^{}]+)\}""")
private val Root = Regex("""\\sqrt(?:\[([^\]]+)\])?\{([^{}]+)\}""")
private val Script = Regex("""(?<=[\p{L}\p{N}\p{S})\]}])([_^])(?:\{([^{}]+)\}|\(([^()]+)\)|([+-]?\d+|\p{L}))""")
private val InlineMath = Regex("""\${'$'}([^ ${'$'}\n][^${'$'}\n]*)\${'$'}""")
private val DisplayMath = Regex("""\${'$'}\${'$'}([^${'$'}]+)\${'$'}\${'$'}""")
private val Command = Regex("""\\([A-Za-z]+)""")
private val MathSymbols = mapOf(
    "cdot" to "·", "times" to "×", "div" to "÷", "pm" to "±", "mp" to "∓",
    "le" to "≤", "leq" to "≤", "ge" to "≥", "geq" to "≥", "ne" to "≠", "neq" to "≠",
    "approx" to "≈", "infty" to "∞", "to" to "→", "Rightarrow" to "⇒",
    "alpha" to "α", "beta" to "β", "gamma" to "γ", "theta" to "θ", "pi" to "π",
    "lambda" to "λ", "mu" to "μ", "sigma" to "σ", "omega" to "ω",
    "sum" to "∑", "prod" to "∏", "int" to "∫", "partial" to "∂",
    "sin" to "sin", "cos" to "cos", "tan" to "tan", "log" to "log", "ln" to "ln", "lim" to "lim",
    "left" to "", "right" to "",
)

private fun readableFormula(text: String): String {
    var current = Command.replace(InlineMath.replace(DisplayMath.replace(text) { it.groupValues[1] }) {
        it.groupValues[1]
    }.replace("\\(", "").replace("\\)", "").replace("\\[", "").replace("\\]", "")) {
        MathSymbols[it.groupValues[1]] ?: it.value
    }.replace("\\,", " ").replace("\\;", " ")
    // Resolve innermost groups first. Leave malformed or deeply nested input readable as text.
    repeat(12) {
        val next = Root.replace(Fraction.replace(current) {
            "(${it.groupValues[1]}) ∕ (${it.groupValues[2]})"
        }) {
            val order = it.groupValues[1]
            if (order.isEmpty()) "√(${it.groupValues[2]})"
            else "√[$order](${it.groupValues[2]})"
        }
        if (next == current) return current
        current = next
    }
    return current
}

@Composable
internal fun ExerciseMathText(text: String, style: TextStyle = LocalTextStyle.current) {
    Text(formatExerciseMath(text), style = style)
}

internal fun formatExerciseMath(text: String): AnnotatedString = buildAnnotatedString {
    val value = readableFormula(text)
    var offset = 0
    Script.findAll(value).forEach { script ->
        append(value.substring(offset, script.range.first))
        val shift = if (script.groupValues[1] == "^") BaselineShift.Superscript else BaselineShift.Subscript
        withStyle(SpanStyle(baselineShift = shift, fontSize = 0.8.em)) {
            append(script.groupValues.drop(2).first(String::isNotEmpty))
        }
        offset = script.range.last + 1
    }
    append(value.substring(offset))
}
