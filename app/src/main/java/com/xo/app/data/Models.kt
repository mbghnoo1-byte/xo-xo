package com.xo.app.data

import androidx.compose.ui.graphics.Color
import org.json.JSONObject

enum class SendStatus { SENT, PENDING, FAILED }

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
    val audioDurationMs: Long = 0L,
    val viewOnce: Boolean = false,
    val viewOnceSeconds: Int = 0, // 0 = until closed, 5/15/30 = timed
    val viewOnceOpened: Boolean = false,
    val localId: String = "",
    val sendStatus: SendStatus = SendStatus.SENT
)

data class ChatUser(
    val uid: String,
    val name: String,
    val bio: String = "",
    val avatar: String? = null,
    val lastSeen: Long = 0L
)

data class PinnedMessage(
    val fbKey: String,
    val text: String,
    val from: String = ""
)

data class RoomMeta(
    val ownerId: String = "",
    val salt: String = "",
    val adminKey: JSONObject? = null,
    val nameEnc: JSONObject? = null,
    val createdAt: Long = 0L
)

data class SavedRoom(
    val roomId: String,
    val name: String,
    val ownerId: String = "",
    val lastMessage: String = "",
    val lastTimestamp: Long = 0L,
    val isOwner: Boolean = false,
    val secretPinOrKey: String = "",
    val avatar: String? = null
)

data class MessagesFetchResult(
    val messages: List<ChatMessage> = emptyList(),
    val error: String? = null,
    val decryptFailCount: Int = 0,
    val lastDecryptError: String? = null
)

data class AdminRoomSummary(
    val roomId: String,
    val messageCount: Int = 0,
    val imageCount: Int = 0,
    val audioCount: Int = 0,
    val memberCount: Int = 0,
    val lastActivity: Long = 0L,
    val createdAt: Long = 0L,
    val ownerId: String = "",
    val ownerName: String = "",
    val activeNow: Boolean = false,
    val adminKey: JSONObject? = null
)

data class AdminAccountSummary(
    val username: String,
    val uid: String = "",
    val createdAt: Long = 0L,
    val lastLoginAt: Long = 0L
)

data class GameStats(
    val xoWins: Int = 0,
    val xoLosses: Int = 0,
    val xoDraws: Int = 0,
    val rpsWins: Int = 0,
    val rpsLosses: Int = 0,
    val rpsDraws: Int = 0,
    val memoryBestMoves: Int = 0,
    val best2048: Int = 0,
    val snakeHighScore: Int = 0,
    val minesweeperWins: Int = 0,
    val minesweeperBestSec: Int = 0,
    val soundJumpBest: Int = 0,
    val tetrisBestScore: Int = 0
)

enum class ChatThemePalette(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val bg: Color,
    val surface: Color,
    val myBubble: Color,
    val myBubbleEnd: Color,
    val otherBubble: Color,
    val accent: Color
) {
    TELEGRAM(
        "telegram", "تلكرام داكن", "Telegram Dark",
        Color(0xFF0B141A), Color(0xFF17212B), Color(0xFF2B5278), Color(0xFF1D4E89), Color(0xFF182533), Color(0xFF38BDF8)
    ),
    MIDNIGHT(
        "midnight", "منتصف الليل", "Midnight",
        Color(0xFF060913), Color(0xFF0F172A), Color(0xFF2563EB), Color(0xFF4F46E5), Color(0xFF1E293B), Color(0xFF38BDF8)
    ),
    EMERALD(
        "emerald", "زمردي", "Emerald",
        Color(0xFF04110D), Color(0xFF0B221B), Color(0xFF059669), Color(0xFF0D9488), Color(0xFF133329), Color(0xFF34D399)
    ),
    VIOLET(
        "violet", "بنفسجي", "Violet",
        Color(0xFF0B0716), Color(0xFF17102B), Color(0xFF7C3AED), Color(0xFFC026D3), Color(0xFF23183F), Color(0xFFA78BFA)
    );

    companion object {
        fun fromId(id: String): ChatThemePalette =
            entries.firstOrNull { it.id == id } ?: TELEGRAM
    }
}
