package com.example.dailylearn.feature.practice.domain

/** F-KT03 original offline material, available on the first launch in both build types. */
internal val sampleExam = Exam(
    id = "sample-derivatives",
    version = 1,
    title = "Đạo hàm cơ bản",
    questions = listOf(
        derivative("q1", "x³", "1", "3x²", "3x³", "x²", "3x", "d(xⁿ)/dx = nxⁿ⁻¹"),
        derivative("q2", "7", "4", "7x", "1", "7", "0", "d(c)/dx = 0"),
        derivative("q3", "2x² + 5x", "1", "4x + 5", "2x + 5", "4x", "5x", "2 · 2x + 5 = 4x + 5"),
        derivative("q4", "sin(x)", "3", "−cos(x)", "−sin(x)", "cos(x)", "sin(x)", "d(sin(x))/dx = cos(x)"),
        derivative("q5", "(x + 3)²", "2", "2x", "2x + 6", "x + 3", "2x + 3", "2(x + 3) · 1 = 2x + 6"),
    ),
)

private fun derivative(
    id: String,
    formula: String,
    answer: String,
    a: String,
    b: String,
    c: String,
    d: String,
    rule: String,
) = ExamQuestion(
    id, "f(x) = $formula.   f′(x) = ?",
    listOf(Choice("1", a), Choice("2", b), Choice("3", c), Choice("4", d)),
    answer, rule,
)
