package com.xo.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap

object AppleEmojiMap {
    private val cache = ConcurrentHashMap<String, Bitmap>()

    val unicodeToHex = mapOf(
        "✊" to "270a", "✋" to "270b", "✌️" to "270c-fe0f", "✌" to "270c-fe0f",
        "🔥" to "1f525", "⚡" to "26a1", "🌙" to "1f319", "💎" to "1f48e",
        "🎯" to "1f3af", "🎲" to "1f3b2", "🚀" to "1f680", "🌟" to "1f31f",
        "❤️" to "2764-fe0f", "❤" to "2764-fe0f",
        "😂" to "1f602", "👍" to "1f44d", "😮" to "1f62e",
        "😢" to "1f622", "🥰" to "1f970", "😍" to "1f60d", "😎" to "1f60e",
        "🤩" to "1f929", "🥺" to "1f97a", "😭" to "1f62d", "😡" to "1f621",
        "🎉" to "1f389", "💯" to "1f4af", "🙏" to "1f64f", "✨" to "2728",
        "💀" to "1f480", "🤝" to "1f91d", "👏" to "1f44f", "🤔" to "1f914",
        "😴" to "1f634", "😅" to "1f605", "😊" to "1f60a", "😘" to "1f618",
        "💕" to "1f495", "💔" to "1f494", "🏆" to "1f3c6", "🎮" to "1f3ae",
        "📷" to "1f4f7", "🎤" to "1f3a4",
        "👋" to "1f44b", "🎁" to "1f381", "🎵" to "1f3b5", "💙" to "1f499",
        "💜" to "1f49c", "🤍" to "1f90d", "💥" to "1f4a5", "🌈" to "1f308",
        "🦋" to "1f98b", "🌸" to "1f338", "👑" to "1f451", "🔒" to "1f512",
        "🔑" to "1f511", "💬" to "1f4ac", "🤗" to "1f917", "🤭" to "1f92d",
        "😏" to "1f60f", "🙄" to "1f644", "🤣" to "1f923", "🥳" to "1f973",
        "👀" to "1f440", "💫" to "1f4ab"
    )

    val sortedKeys: List<String> = unicodeToHex.keys.sortedByDescending { it.length }

    val quickReactions = listOf("❤️", "😂", "👍", "🔥", "😮", "🥳")

    val pickerEmojis = listOf(
        "😂", "🤣", "🥰", "😍", "😎", "🤩",
        "🥳", "🥺", "😭", "😡", "😅", "😊",
        "😘", "😏", "🤭", "🤗", "🤔", "🙄",
        "😴", "❤️", "💙", "💜", "🤍", "💕",
        "💔", "🔥", "✨", "💫", "💯", "👍",
        "👋", "👏", "🤝", "🙏", "🎉", "🎁",
        "🏆", "👑", "🎮", "💎", "🎯", "🎲",
        "🚀", "🌟", "🌙", "⚡", "💥", "🌈",
        "🦋", "🌸", "🎵", "💬", "👀", "💀",
        "😮", "😢", "🔒", "🔑"
    )

    fun loadBitmap(context: Context, hex: String): Bitmap? {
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

/**
 * Renders text with inline Apple iOS emoji PNGs wherever a supported Unicode emoji appears.
 */
@Composable
fun AppleEmojiText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    val effectiveSize = if (fontSize != TextUnit.Unspecified) fontSize else style.fontSize
    val emojiSp = if (effectiveSize != TextUnit.Unspecified) effectiveSize * 1.15f else 18.sp

    val (annotated, inlineMap) = remember(text, emojiSp) {
        val used = linkedSetOf<String>()
        val builder = buildAnnotatedString {
            var i = 0
            while (i < text.length) {
                var matched: String? = null
                for (key in AppleEmojiMap.sortedKeys) {
                    if (text.startsWith(key, startIndex = i)) {
                        matched = key
                        break
                    }
                }
                if (matched != null) {
                    val hex = AppleEmojiMap.unicodeToHex[matched]!!
                    used.add(matched)
                    appendInlineContent("emoji_$hex", matched)
                    i += matched.length
                } else {
                    append(text[i])
                    i++
                }
            }
        }
        val contentMap = used.associate { em ->
            val hex = AppleEmojiMap.unicodeToHex[em]!!
            "emoji_$hex" to InlineTextContent(
                Placeholder(
                    width = emojiSp,
                    height = emojiSp,
                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                )
            ) {
                AppleEmoji(emoji = em, size = 20.dp, modifier = Modifier.fillMaxSize())
            }
        }
        builder to contentMap
    }

    Text(
        text = annotated,
        inlineContent = inlineMap,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        style = style,
        maxLines = maxLines,
        overflow = overflow
    )
}
