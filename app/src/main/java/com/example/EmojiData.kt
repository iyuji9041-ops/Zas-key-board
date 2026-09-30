package com.example

import android.content.Context
import android.content.SharedPreferences

/**
 * Built-in Native System Emoji Engine Data:
 * 8 Rich Categories rendered directly via phone's Android System Emoji Font.
 * Zero external font files, zero heavy libraries (<10 KB overhead).
 */
object EmojiData {

    private const val PREFS_NAME = "system_emoji_preferences"
    private const val KEY_RECENTS = "recent_emojis_csv"
    private const val MAX_RECENTS = 40

    data class EmojiCategory(
        val icon: String,
        val title: String,
        val emojis: List<String>
    )

    fun getRecentEmojis(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val csv = prefs.getString(KEY_RECENTS, "") ?: ""
        if (csv.isEmpty()) return DEFAULT_RECENTS
        return csv.split(",").filter { it.isNotBlank() }
    }

    fun addRecentEmoji(context: Context, emoji: String) {
        val current = getRecentEmojis(context).toMutableList()
        current.remove(emoji)
        current.add(0, emoji)
        val trimmed = current.take(MAX_RECENTS)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_RECENTS, trimmed.joinToString(",")).apply()
    }

    private val DEFAULT_RECENTS = listOf(
        "😀", "😂", "🥰", "🔥", "👍", "❤️", "🙏", "🎉", "🇮🇳", "🚀", "✨", "💯"
    )

    val SMILEYS = listOf(
        "😀", "😃", "😄", "😁", "😆", "😅", "😂", "🤣", "🥲", "🥹",
        "😊", "😇", "🙂", "🙃", "😉", "😌", "😍", "🥰", "😘", "😗",
        "😙", "😚", "😋", "😛", "😝", "😜", "🤪", "🤨", "🧐", "🤓",
        "😎", "🥸", "🤩", "🥳", "😏", "😒", "😞", "😔", "😟", "😕",
        "🙁", "☹️", "😣", "😖", "😫", "😩", "🥺", "😢", "😭", "😮‍💨",
        "😤", "😠", "😡", "🤬", "🤯", "😳", "🥵", "🥶", "😱", "😨",
        "😰", "😥", "😓", "🫣", "🤗", "🫡", "🤔", "🫢", "🤫", "🤥",
        "😶", "😶‍🌫️", "😐", "😑", "😬", "🫨", "🫠", "🙄", "😯", "😦",
        "😧", "😮", "😲", "🥱", "😴", "🤤", "😪", "😵", "😵‍💫", "🤐",
        "🥴", "🤢", "🤮", "🤧", "😷", "🤒", "🤕", "🤑", "🤠", "😈",
        "👿", "👹", "👺", "🤡", "💩", "👻", "💀", "☠️", "👽", "👾"
    )

    val GESTURES = listOf(
        "👋", "🤚", "🖐️", "✋", "🖖", "🫱", "🫲", "🫳", "🫴", "🫷",
        "🫸", "👌", "🤌", "🤏", "✌️", "🤞", "🫰", "🤟", "🤘", "🤙",
        "👈", "👉", "👆", "🖕", "👇", "☝️", "🫵", "👍", "👎", "✊",
        "👊", "🤛", "🤜", "👏", "🙌", "🫶", "👐", "🤲", "🤝", "🙏",
        "✍️", "💅", "🤳", "💪", "🦾", "🦿", "🦵", "🦶", "👂", "🦻",
        "👃", "🫀", "🫁", "🧠", "👀", "👁️", "👅", "👄", "🫦", "👶",
        "🧒", "👦", "👧", "🧑", "👱", "👨", "🧔", "👩", "🧓", "👴"
    )

    val HEARTS_AND_SYMBOLS = listOf(
        "❤️", "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "🤎", "💔",
        "❤️‍🔥", "❤️‍🩹", "❣️", "💕", "💞", "💓", "💗", "💖", "💘", "💝",
        "💟", "☮️", "✝️", "☪️", "🕉️", "☸️", "✡️", "🔯", "🕎", "☯️",
        "☦️", "🛐", "⛎", "♈", "♉", "♊", "♋", "♌", "♍", "♎",
        "♏", "♐", "♑", "♒", "♓", "🆔", "⚛️", "🉑", "📴", "📳",
        "✴️", "❇️", "‼️", "⁉️", "❓", "❔", "❕", "❗️", "〰️", "💱",
        "💲", "🔟", "💯", "🔠", "🔡", "🔢", "🔣", "🔤", "🅰️", "🆎",
        "🅱️", "🆑", "🆒", "🆓", "ℹ️", "🆔", "Ⓜ️", "🆕", "🆖", "🅾️",
        "🆗", "🅿️", "🆘", "🆙", "🆚", "🈁", "🈂️", "✅", "☑️", "✔️"
    )

    val ANIMALS_AND_NATURE = listOf(
        "🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼", "🐻‍❄️", "🐨",
        "🐯", "🦁", "🐮", "🐷", "🐸", "🐵", "🙈", "🙉", "🙊", "🐒",
        "🐔", "🐧", "🐦", "🐤", "🐣", "🐥", "🦆", "🦅", "🦉", "🦇",
        "🐺", "🐗", "🐴", "🦄", "🐝", "🪱", "🐛", "🦋", "🐌", "🐞",
        "🐜", "🪰", "🪲", "🪳", "🦟", "🦗", "🕷️", "🕸️", "🦂", "🐢",
        "🐍", "🦎", "🦖", "🦕", "🐙", "🦑", "🦐", "🦞", "🦀", "🐡",
        "🐠", "🐟", "🐬", "🐳", "🐋", "🦈", "🦭", "🐊", "🐅", "🐆",
        "🦓", "🦍", "🦧", "🐘", "🦛", "🦏", "🐪", "🐫", "🦒", "🦘",
        "🌸", "💮", "🪷", "🏵️", "🌹", "🥀", "🌺", "🌻", "🌼", "🌷",
        "🌱", "🪴", "🌲", "🌳", "🌴", "🌵", "🌾", "🌿", "☘️", "🍀"
    )

    val FOOD = listOf(
        "🍏", "🍎", "🍐", "🍊", "🍋", "🍌", "🍉", "🍇", "🍓", "🫐",
        "🍈", "🍒", "🍑", "🥭", "🍍", "🥥", "🥝", "🍅", "🥑", "🍆",
        "🥔", "🥕", "🌽", "🌶️", "🫑", "🥒", "🥬", "🥦", "🧄", "🧅",
        "🥜", "🫘", "🌰", "🍞", "🥐", "🥖", "🫓", "🥨", "🥯", "🥞",
        "🧇", "🧀", "🍖", "🍗", "🥩", "🥓", "🍔", "🍟", "🍕", "🌭",
        "🥪", "🌮", "🌯", "🫔", "🥙", "🧆", "🥚", "🍳", "🥘", "🍲",
        "🫕", "🥣", "🥗", "🍿", "🧈", "🧂", "🥫", "🍱", "🍘", "🍙",
        "🍚", "🍛", "🍜", "🍝", "🍠", "🍢", "🍣", "🍤", "🍥", "🥮",
        "🍦", "🍧", "🍨", "🍩", "🍪", "🎂", "🍰", "🧁", "🥧", "🍫",
        "🍬", "🍭", "🍮", "🍯", "🍼", "🥛", "☕", "🫖", "🍵", "🥤"
    )

    val TRAVEL_AND_OBJECTS = listOf(
        "🚗", "🚕", "🚙", "🚌", "🚎", "🏎️", "🚓", "🚑", "🚒", "🚐",
        "🛻", "🚚", "🚛", "🚜", "🦯", "🦽", "🦼", "🛴", "🚲", "🛵",
        "🏍️", "🛺", "🚨", "🚔", "🚍", "🚘", "🚖", "🚡", "🚠", "🚟",
        "🚀", "🛸", "🚁", "🛶", "⛵", "🚤", "🛳️", "⛴️", "🚢", "✈️",
        "🛩️", "🛫", "🛬", "🪂", "⌛", "⏳", "⌚", "⏰", "⏱️", "⏲️",
        "💻", "🖥️", "🖨️", "⌨️", "🖱️", "💽", "💾", "💿", "📀", "📱",
        "☎️", "📞", "📟", "📠", "📺", "📻", "🎙️", "🎚️", "🎛️", "🧭",
        "💡", "🔦", "🕯️", "🧯", "💸", "💵", "💴", "💶", "💷", "💰",
        "💳", "💎", "⚖️", "🪜", "🧰", "🪛", "🔧", "🔨", "⚒️", "🛠️",
        "⛏️", "🪚", "🔩", "⚙️", "🪤", "🧱", "⛓️", "🧲", "🔫", "💣"
    )

    val FLAGS = listOf(
        "🇮🇳", "🇺🇸", "🇬🇧", "🇨🇦", "🇦🇺", "🇩🇪", "🇫🇷", "🇯🇵", "🇰🇷", "🇨🇳",
        "🇧🇷", "🇷🇺", "🇿🇦", "🇲🇽", "🇮🇹", "🇪🇸", "🇳🇱", "🇸🇪", "🇨🇭", "🇦🇪",
        "🇸🇦", "🇳🇵", "🇧🇩", "🇱🇰", "🇵🇰", "🇮🇩", "🇲🇾", "🇸🇬", "🇹🇭", "🇻🇳",
        "🇵🇭", "🇳🇿", "🇪🇬", "🇹🇷", "🇮🇷", "🇮🇱", "🇺🇦", "🇵🇱", "🇦🇷", "🇨🇱",
        "🏁", "🚩", "🎌", "🏴", "🏳️", "🏳️‍🌈", "🏳️‍⚧️", "🏴‍☠️"
    )

    fun getAllCategories(context: Context): List<EmojiCategory> {
        return listOf(
            EmojiCategory(icon = "🕒", title = "Recent", emojis = getRecentEmojis(context)),
            EmojiCategory(icon = "😀", title = "Smileys", emojis = SMILEYS),
            EmojiCategory(icon = "👋", title = "Gestures", emojis = GESTURES),
            EmojiCategory(icon = "❤️", title = "Hearts", emojis = HEARTS_AND_SYMBOLS),
            EmojiCategory(icon = "🐱", title = "Animals", emojis = ANIMALS_AND_NATURE),
            EmojiCategory(icon = "🍕", title = "Food", emojis = FOOD),
            EmojiCategory(icon = "🚀", title = "Objects", emojis = TRAVEL_AND_OBJECTS),
            EmojiCategory(icon = "🇮🇳", title = "Flags", emojis = FLAGS)
        )
    }
}
