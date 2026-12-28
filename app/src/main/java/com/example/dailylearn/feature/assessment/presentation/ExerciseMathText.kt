package com.example.dailylearn.feature.assessment.presentation

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em

private val Fraction = Regex("""\\frac\{([^{}]+)}\{([^{}]+)}""")
private val Exponent = Regex("""(?<=[\p{L}\p{N})\]])\^(?:\{([^{}]+)}|\(([^()]+)\)|([+-]?\d+|[\p{L}]))""")
private val InlineMath = Regex("""\${'$'}([^ ${'$'}\n][^${'$'}\n]*)\${'$'}""")

@Composable
internal fun ExerciseMathText(text: String, style: TextStyle = LocalTextStyle.current) {
    val value = Fraction.replace(InlineMath.replace(text) { it.groupValues[1] }.replace("\\(", "").replace("\\)", "")
        .replace("\\[", "").replace("\\]", "")
        .replace("\\cdot", "·").replace("\\times", "×").replace("\\div", "÷")) {
        "(${it.groupValues[1]}) ∕ (${it.groupValues[2]})"
    }
    val formatted = buildAnnotatedString {
        var offset = 0
        Exponent.findAll(value).forEach { exponent ->
            append(value.substring(offset, exponent.range.first))
            withStyle(SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.8.em)) {
                append(exponent.groupValues.drop(1).first(String::isNotEmpty))
            }
            offset = exponent.range.last + 1
        }
        append(value.substring(offset))
    }
    Text(formatted, style = style)
}
