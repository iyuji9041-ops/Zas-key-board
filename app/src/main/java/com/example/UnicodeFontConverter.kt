package com.example

/**
 * Built-in Unicode Stylish Font Engine:
 * 10+ Mathematical Alphanumeric Unicode Styles without requiring any external font files (0 KB overhead).
 * Supported Styles:
 * Normal, Bold, Italic, Monospace, Script, Double-Struck, Small Caps, Bubble, Strikethrough, Underline, Fraktur.
 */
object UnicodeFontConverter {

    enum class UnicodeFontMode(val displayName: String, val previewSample: String) {
        NORMAL("Normal", "Abc"),
        BOLD("Bold", "𝐁𝐨𝐥𝐝"),
        ITALIC("Italic", "𝘐𝘵𝘢𝘭"),
        MONOSPACE("Monospace", "𝙼𝚘𝚗𝚘"),
        SCRIPT("Script", "𝒮𝒸𝓇𝒾𝓅"),
        DOUBLE_STRUCK("Double-Struck", "𝔻𝕠𝕦𝕓"),
        SMALL_CAPS("Small Caps", "sᴍᴀʟʟ"),
        BUBBLE("Bubble", "Ⓑⓤⓑ"),
        STRIKETHROUGH("Strikethrough", "S̶t̶r̶"),
        UNDERLINE("Underline", "U̲n̲d̲"),
        FRAKTUR("Fraktur", "𝔉𝔯𝔞")
    }

    private val SMALL_CAPS_MAP = mapOf(
        'a' to "ᴀ", 'b' to "ʙ", 'c' to "ᴄ", 'd' to "ᴅ", 'e' to "ᴇ",
        'f' to "ꜰ", 'g' to "ɢ", 'h' to "ʜ", 'i' to "ɪ", 'j' to "ᴊ",
        'k' to "ᴋ", 'l' to "ʟ", 'm' to "ᴍ", 'n' to "ɴ", 'o' to "ᴏ",
        'p' to "ᴘ", 'q' to "ǫ", 'r' to "ʀ", 's' to "s", 't' to "ᴛ",
        'u' to "ᴜ", 'v' to "ᴠ", 'w' to "ᴡ", 'x' to "x", 'y' to "ʏ",
        'z' to "ᴢ",
        'A' to "ᴀ", 'B' to "ʙ", 'C' to "ᴄ", 'D' to "ᴅ", 'E' to "ᴇ",
        'F' to "ꜰ", 'G' to "ɢ", 'H' to "ʜ", 'I' to "ɪ", 'J' to "ᴊ",
        'K' to "ᴋ", 'L' to "ʟ", 'M' to "ᴍ", 'N' to "ɴ", 'O' to "ᴏ",
        'P' to "ᴘ", 'Q' to "ǫ", 'R' to "ʀ", 'S' to "s", 'T' to "ᴛ",
        'U' to "ᴜ", 'V' to "ᴠ", 'W' to "ᴡ", 'X' to "x", 'Y' to "ʏ",
        'Z' to "ᴢ"
    )

    fun transform(text: String, mode: UnicodeFontMode): String {
        if (mode == UnicodeFontMode.NORMAL || text.isEmpty()) return text

        val sb = StringBuilder()
        for (ch in text) {
            sb.append(transformChar(ch, mode))
        }
        return sb.toString()
    }

    fun transformChar(ch: Char, mode: UnicodeFontMode): String {
        return when (mode) {
            UnicodeFontMode.NORMAL -> ch.toString()

            UnicodeFontMode.BOLD -> {
                when (ch) {
                    in 'A'..'Z' -> String(Character.toChars(0x1D400 + (ch - 'A')))
                    in 'a'..'z' -> String(Character.toChars(0x1D41A + (ch - 'a')))
                    in '0'..'9' -> String(Character.toChars(0x1D7CE + (ch - '0')))
                    else -> ch.toString()
                }
            }

            UnicodeFontMode.ITALIC -> {
                when (ch) {
                    in 'A'..'Z' -> String(Character.toChars(0x1D434 + (ch - 'A')))
                    in 'a'..'z' -> {
                        if (ch == 'h') "\u210E" else String(Character.toChars(0x1D44E + (ch - 'a')))
                    }
                    else -> ch.toString()
                }
            }

            UnicodeFontMode.MONOSPACE -> {
                when (ch) {
                    in 'A'..'Z' -> String(Character.toChars(0x1D670 + (ch - 'A')))
                    in 'a'..'z' -> String(Character.toChars(0x1D68A + (ch - 'a')))
                    in '0'..'9' -> String(Character.toChars(0x1D7F6 + (ch - '0')))
                    else -> ch.toString()
                }
            }

            UnicodeFontMode.SCRIPT -> {
                when (ch) {
                    'B' -> "\u212C"
                    'E' -> "\u2130"
                    'F' -> "\u2131"
                    'H' -> "\u210B"
                    'I' -> "\u2110"
                    'L' -> "\u2112"
                    'M' -> "\u2133"
                    'R' -> "\u211B"
                    'e' -> "\u212F"
                    'g' -> "\u210A"
                    'o' -> "\u2134"
                    in 'A'..'Z' -> String(Character.toChars(0x1D49C + (ch - 'A')))
                    in 'a'..'z' -> String(Character.toChars(0x1D4B6 + (ch - 'a')))
                    else -> ch.toString()
                }
            }

            UnicodeFontMode.DOUBLE_STRUCK -> {
                when (ch) {
                    'C' -> "\u2102"
                    'H' -> "\u210D"
                    'N' -> "\u2115"
                    'P' -> "\u2119"
                    'Q' -> "\u211A"
                    'R' -> "\u211D"
                    'Z' -> "\u2124"
                    in 'A'..'Z' -> String(Character.toChars(0x1D538 + (ch - 'A')))
                    in 'a'..'z' -> String(Character.toChars(0x1D552 + (ch - 'a')))
                    in '0'..'9' -> String(Character.toChars(0x1D7D8 + (ch - '0')))
                    else -> ch.toString()
                }
            }

            UnicodeFontMode.SMALL_CAPS -> {
                SMALL_CAPS_MAP[ch] ?: ch.toString()
            }

            UnicodeFontMode.BUBBLE -> {
                when (ch) {
                    in 'A'..'Z' -> String(Character.toChars(0x24B6 + (ch - 'A')))
                    in 'a'..'z' -> String(Character.toChars(0x24D0 + (ch - 'a')))
                    in '1'..'9' -> String(Character.toChars(0x2460 + (ch - '1')))
                    '0' -> "\u24EA"
                    else -> ch.toString()
                }
            }

            UnicodeFontMode.STRIKETHROUGH -> {
                if (ch.isWhitespace()) ch.toString() else "$ch\u0336"
            }

            UnicodeFontMode.UNDERLINE -> {
                if (ch.isWhitespace()) ch.toString() else "$ch\u0332"
            }

            UnicodeFontMode.FRAKTUR -> {
                when (ch) {
                    'C' -> "\u212D"
                    'H' -> "\u210C"
                    'I' -> "\u2111"
                    'R' -> "\u211C"
                    'Z' -> "\u2128"
                    in 'A'..'Z' -> String(Character.toChars(0x1D504 + (ch - 'A')))
                    in 'a'..'z' -> String(Character.toChars(0x1D51E + (ch - 'a')))
                    else -> ch.toString()
                }
            }
        }
    }
}
