package com.example

import java.text.DecimalFormat
import kotlin.math.pow

/**
 * High-performance, zero-dependency in-bar live math calculator.
 * Evaluates expressions like "1250*18=", "450+120=", "(15+5)*3=", "100/4=", etc.
 */
object MathCalculatorEngine {

    data class MathDetectionResult(
        val fullMatch: String,
        val expression: String,
        val resultString: String,
        val charsToDelete: Int
    )

    private val decimalFormat = DecimalFormat("#,###.######").apply {
        isGroupingUsed = false
    }

    /**
     * Inspects text before the cursor to detect if a math expression ending in "=" is present.
     * E.g. "Total cost is 1250*18=" -> expression: "1250*18", resultString: "22500", charsToDelete: 8.
     */
    fun detectMathExpression(textBeforeCursor: String): MathDetectionResult? {
        if (textBeforeCursor.isEmpty()) return null

        val trimmed = textBeforeCursor.trimEnd()
        if (!trimmed.endsWith("=")) return null

        // Look backwards from '=' to find the start of the mathematical formula
        var startIdx = trimmed.length - 2
        var parenDepth = 0
        var foundValidChar = false

        while (startIdx >= 0) {
            val c = trimmed[startIdx]
            when {
                c == ')' -> parenDepth++
                c == '(' -> {
                    if (parenDepth > 0) parenDepth-- else break
                }
                c.isDigit() || c == '.' || c == '+' || c == '-' || c == '*' || c == '/' || c == '%' || c == '^' || c.isWhitespace() -> {
                    foundValidChar = true
                }
                else -> {
                    // Non-math character marks the boundary of the expression
                    break
                }
            }
            startIdx--
        }

        if (!foundValidChar) return null

        val exprStart = startIdx + 1
        val formula = trimmed.substring(exprStart, trimmed.length - 1).trim()
        if (formula.isEmpty()) return null

        // Ensure the formula contains at least one operator or digit
        val hasOperator = formula.any { it in "+-*/%^" }
        if (!hasOperator) return null

        return try {
            val evaluated = evaluate(formula)
            if (evaluated.isInfinite() || evaluated.isNaN()) return null

            val resultStr = if (evaluated == evaluated.toLong().toDouble()) {
                evaluated.toLong().toString()
            } else {
                decimalFormat.format(evaluated)
            }

            val fullMatch = trimmed.substring(exprStart)
            MathDetectionResult(
                fullMatch = fullMatch,
                expression = formula,
                resultString = resultStr,
                charsToDelete = fullMatch.length
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Recursive descent parser for evaluating standard arithmetic expressions.
     */
    fun evaluate(expression: String): Double {
        return ExpressionParser(expression).parse()
    }

    private class ExpressionParser(expression: String) {
        private val sanitized = expression.replace(" ", "")
        private var pos = 0

        private fun peek(): Char = if (pos < sanitized.length) sanitized[pos] else '\u0000'
        private fun get(): Char = if (pos < sanitized.length) sanitized[pos++] else '\u0000'

        fun parse(): Double {
            val result = parseExpression()
            if (pos < sanitized.length) {
                throw IllegalArgumentException("Unexpected trailing character: " + peek())
            }
            return result
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> { get(); x += parseTerm() }
                    '-' -> { get(); x -= parseTerm() }
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when (peek()) {
                    '*' -> { get(); x *= parseFactor() }
                    '/' -> {
                        get()
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("Division by zero")
                        x /= divisor
                    }
                    '%' -> { get(); x %= parseFactor() }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (peek() == '+') { get(); return parseFactor() }
            if (peek() == '-') { get(); return -parseFactor() }

            var x: Double
            val startPos = pos
            if (peek() == '(') {
                get() // consume '('
                x = parseExpression()
                if (peek() == ')') get() // consume ')'
            } else if (peek().isDigit() || peek() == '.') {
                while (peek().isDigit() || peek() == '.') get()
                x = sanitized.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected character: " + peek())
            }

            if (peek() == '^') {
                get()
                x = x.pow(parseFactor())
            }

            return x
        }
    }
}
