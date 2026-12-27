package com.xo.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap

object AppleEmojiMap {
    private val cache = ConcurrentHashMap<String, Bitmap>()

    val unicodeToHex = mapOf(
        "✊" to "270a", "✋" to "270b", "✌️" to "270c-fe0f",
        "🔥" to "1f525", "⚡" to "26a1", "🌙" to "1f319", "💎" to "1f48e",
        "🎯" to "1f3af", "🎲" to "1f3b2", "🚀" to "1f680", "🌟" to "1f31f",
        "❤️" to "2764-fe0f", "😂" to "1f602", "👍" to "1f44d", "😮" to "1f62e",
        "😢" to "1f622", "🥰" to "1f970", "😍" to "1f60d", "😎" to "1f60e",
        "🤩" to "1f929", "🥺" to "1f97a", "😭" to "1f62d", "😡" to "1f621",
        "🎉" to "1f389", "💯" to "1f4af", "🙏" to "1f64f", "✨" to "2728",
        "💀" to "1f480", "🤝" to "1f91d", "👏" to "1f44f", "🤔" to "1f914",
        "😴" to "1f634", "😅" to "1f605", "😊" to "1f60a", "😘" to "1f618",
        "💕" to "1f495", "💔" to "1f494", "🏆" to "1f3c6", "🎮" to "1f3ae",
        "📷" to "1f4f7", "🎤" to "1f3a4"
    )

    val quickReactions = listOf("❤️", "😂", "👍", "🔥", "😮", "😢")

    val pickerEmojis = listOf(
        "😂", "🥰", "😍", "😎", "🤩", "🥺",
        "😭", "😡", "😅", "😊", "😘", "🤔",
        "😴", "❤️", "💕", "💔", "🔥", "✨",
        "💯", "👍", "👏", "🤝", "🙏", "🎉",
        "🏆", "🎮", "💎", "🎯", "🎲", "🚀",
        "🌟", "🌙", "⚡", "💀", "😮", "😢"
    )

    fun loadBitmap(context: android.content.Context, hex: String): Bitmap? {
        cache[hex]?.let { return it }
        return try {
            context.assets.open("emojis/$hex.png").use { stream ->
                BitmapFactory.decodeStream(stream)?.also { cache[hex] = it }
            }
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
fun AppleEmoji(
    emoji: String,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hex = AppleEmojiMap.unicodeToHex[emoji]
    val bmp = remember(hex) {
        if (hex != null) AppleEmojiMap.loadBitmap(context, hex) else null
    }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = emoji,
            modifier = modifier.size(size)
        )
    } else {
        Text(
            text = emoji,
            fontSize = (size.value * 0.85f).sp,
            modifier = modifier
        )
    }
}
