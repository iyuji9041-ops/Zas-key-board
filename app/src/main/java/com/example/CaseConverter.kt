package com.example

import java.util.Locale

/**
 * 1-Tap Sequential Case Converter:
 * Sequentially converts text: lowercase ➔ UPPERCASE ➔ Title Case ➔ camelCase ➔ snake_case.
 */
object CaseConverter {

    enum class TextCase {
        LOWER,
        UPPER,
        TITLE,
        CAMEL,
        SNAKE
    }

    /**
     * Inspects the input text and returns the next case in the cycle.
     */
    fun cycleCase(text: String): String {
        if (text.isEmpty()) return text

        val currentCase = detectCurrentCase(text)
        return when (currentCase) {
            TextCase.LOWER -> toUpperCase(text)
            TextCase.UPPER -> toTitleCase(text)
            TextCase.TITLE -> toCamelCase(text)
            TextCase.CAMEL -> toSnakeCase(text)
            TextCase.SNAKE -> toLowerCase(text)
        }
    }

    private fun detectCurrentCase(text: String): TextCase {
        val hasUnderscore = text.contains("_")
        val isAllUpper = text.all { !it.isLetter() || it.isUpperCase() }
        val isAllLower = text.all { !it.isLetter() || it.isLowerCase() }

        return when {
            hasUnderscore && text.none { it.isUpperCase() } -> TextCase.SNAKE
            isAllUpper -> TextCase.UPPER
            isAllLower -> TextCase.LOWER
            text.contains(" ") && isTitleCase(text) -> TextCase.TITLE
            !text.contains(" ") && text.first().isLowerCase() && text.any { it.isUpperCase() } -> TextCase.CAMEL
            else -> TextCase.LOWER
        }
    }

    private fun isTitleCase(text: String): Boolean {
        val words = text.split(" ").filter { it.isNotEmpty() }
        return words.isNotEmpty() && words.all { it.first().isUpperCase() }
    }

    fun toLowerCase(text: String): String {
        return text.replace("_", " ").lowercase(Locale.getDefault())
    }

    fun toUpperCase(text: String): String {
        return text.replace("_", " ").uppercase(Locale.getDefault())
    }

    fun toTitleCase(text: String): String {
        val words = text.replace("_", " ").split(Regex("\\s+"))
        return words.joinToString(" ") { word ->
            if (word.isNotEmpty()) {
                word.first().uppercase(Locale.getDefault()) + word.substring(1).lowercase(Locale.getDefault())
            } else ""
        }
    }

    fun toCamelCase(text: String): String {
        val words = text.replace("_", " ").split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val first = words.first().lowercase(Locale.getDefault())
        val rest = words.drop(1).joinToString("") { word ->
            word.first().uppercase(Locale.getDefault()) + word.substring(1).lowercase(Locale.getDefault())
        }
        return first + rest
    }

    fun toSnakeCase(text: String): String {
        // Convert camelCase or spaced words to snake_case
        val spaced = text.replace(Regex("(?<=[a-z])(?=[A-Z])"), " ")
            .replace(Regex("\\s+"), "_")
        return spaced.lowercase(Locale.getDefault())
    }
}
