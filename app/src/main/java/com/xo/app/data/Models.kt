package com.xo.app.data

import androidx.compose.ui.graphics.Color

data class ChatMessage(
    val fbKey: String,
    val from: String,
    val senderName: String = "",
    val text: String = "",
    val time: Long = 0L,
    val type: String = "text", // text, image, audio
    val mediaData: String? = null,
    val replyToKey: String? = null,
    val replyToText: String? = null,
    val edited: Boolean = false,
    val expiresAt: Long = 0L,
    val reactions: Map<String, String> = emptyMap(),
    val audioDurationMs: Long = 0L
)

data class ChatUser(
    val uid: String,
    val name: String,
    val bio: String = "",
    val lastSeen: Long = 0L
)

data class PinnedMessage(
    val fbKey: String,
    val text: String,
    val from: String = ""
)

data class GameStats(
    val xoWins: Int = 0,
    val xoLosses: Int = 0,
    val xoDraws: Int = 0,
    val rpsWins: Int = 0,
    val rpsLosses: Int = 0,
    val rpsDraws: Int = 0,
    val memoryBestMoves: Int = 0
)

enum class ChatThemePalette(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val bg: Color,
    val surface: Color,
    val myBubble: Color,
    val otherBubble: Color,
    val accent: Color
) {
    MIDNIGHT(
        "midnight", "منتصف الليل", "Midnight",
        Color(0xFF060913), Color(0xFF0F172A), Color(0xFF2563EB), Color(0xFF1E293B), Color(0xFF38BDF8)
    ),
    EMERALD(
        "emerald", "زمردي", "Emerald",
        Color(0xFF04110D), Color(0xFF0B221B), Color(0xFF059669), Color(0xFF133329), Color(0xFF34D399)
    ),
    VIOLET(
        "violet", "بنفسجي", "Violet",
        Color(0xFF0B0716), Color(0xFF17102B), Color(0xFF7C3AED), Color(0xFF23183F), Color(0xFFA78BFA)
    ),
    ROSE(
        "rose", "وردي داكن", "Dark Rose",
        Color(0xFF14070D), Color(0xFF240F1A), Color(0xFFE11D48), Color(0xFF331525), Color(0xFFFB7185)
    );

    companion object {
        fun fromId(id: String): ChatThemePalette =
            entries.firstOrNull { it.id == id } ?: MIDNIGHT
    }
}
