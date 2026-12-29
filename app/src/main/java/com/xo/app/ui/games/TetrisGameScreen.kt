package com.xo.app.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xo.app.data.PreferencesStore
import com.xo.app.ui.theme.DesignTokens
import com.xo.app.ui.theme.XoBackground
import com.xo.app.ui.theme.XoDanger
import com.xo.app.ui.theme.XoMagenta
import com.xo.app.ui.theme.XoPrimary
import com.xo.app.ui.theme.XoSuccess
import com.xo.app.ui.theme.XoSurface
import com.xo.app.ui.theme.XoTextPrimary
import com.xo.app.ui.theme.XoTextSecondary
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Lightweight Tetris adapted from MIT-licensed vitaviva/compose-tetris logic
 * (board, tetromino rotation, wall-kick offset, scoring & level speedup).
 */
private const val TETRIS_COLS = 10
private const val TETRIS_ROWS = 20
private const val SCORE_PER_PIECE = 12

private data class GridPoint(val x: Int, val y: Int)

private data class TetrisPiece(
    val shape: List<GridPoint>,
    val offset: GridPoint,
    val colorIndex: Int
) {
    val cells: List<GridPoint>
        get() = shape.map { GridPoint(it.x + offset.x, it.y + offset.y) }

    fun moveBy(dx: Int, dy: Int): TetrisPiece =
        copy(offset = GridPoint(offset.x + dx, offset.y + dy))

    fun rotate(): TetrisPiece {
        if (colorIndex == 4) return this // O-piece doesn't rotate
        return copy(shape = shape.map { GridPoint(it.y, -it.x) })
    }

    fun adjustOffset(): TetrisPiece {
        val minX = cells.minOfOrNull { it.x } ?: 0
        val maxX = cells.maxOfOrNull { it.x } ?: 0
        val dx = (if (minX < 0) minX.absoluteValue else 0) +
            (if (maxX > TETRIS_COLS - 1) TETRIS_COLS - 1 - maxX else 0)
        return moveBy(dx, 0)
    }
}

private val TETROMINO_SHAPES: List<List<GridPoint>> = listOf(
    listOf(GridPoint(1, -1), GridPoint(1, 0), GridPoint(0, 0), GridPoint(0, 1)),  // Z
    listOf(GridPoint(0, -1), GridPoint(0, 0), GridPoint(1, 0), GridPoint(1, 1)),  // S
    listOf(GridPoint(0, -1), GridPoint(0, 0), GridPoint(0, 1), GridPoint(0, 2)),  // I
    listOf(GridPoint(0, 1), GridPoint(0, 0), GridPoint(0, -1), GridPoint(1, 0)),  // T
    listOf(GridPoint(1, 0), GridPoint(0, 0), GridPoint(1, -1), GridPoint(0, -1)), // O
    listOf(GridPoint(0, -1), GridPoint(1, -1), GridPoint(0, 0), GridPoint(0, 1)), // L
    listOf(GridPoint(1, -1), GridPoint(0, -1), GridPoint(0, 0), GridPoint(0, 1))  // J
)

private val TETROMINO_COLORS: List<Color> = listOf(
    Color(0xFFF43F5E), // Z - Rose
    Color(0xFF34D399), // S - Emerald
    Color(0xFF22D3EE), // I - Cyan
    Color(0xFFE879F9), // T - Magenta
    Color(0xFFFBBF24), // O - Amber
    Color(0xFFFB923C), // L - Orange
    Color(0xFF818CF8)  // J - Indigo
)

private fun calculateLinesScore(lines: Int): Int = when (lines) {
    1 -> 100
    2 -> 300
    3 -> 700
    4 -> 1500
    else -> 0
}

private fun isValidPosition(piece: TetrisPiece, board: Map<GridPoint, Int>): Boolean {
    return piece.cells.none { pt ->
        pt.x < 0 || pt.x >= TETRIS_COLS || pt.y >= TETRIS_ROWS || board.containsKey(pt)
    }
}

private fun generateBag(): List<TetrisPiece> {
    return TETROMINO_SHAPES.mapIndexed { idx, shape ->
        TetrisPiece(
            shape = shape,
            offset = GridPoint(Random.nextInt(1, TETRIS_COLS - 2), 0),
            colorIndex = idx
        ).adjustOffset()
    }.shuffled()
}

private fun dropDistance(piece: TetrisPiece, board: Map<GridPoint, Int>): Int {
    var d = 0
    while (isValidPosition(piece.moveBy(0, d + 1), board)) {
        d++
    }
    return d
}

private fun lockAndClear(
    piece: TetrisPiece,
    board: Map<GridPoint, Int>
): Pair<Map<GridPoint, Int>, Int> {
    val merged = board.toMutableMap()
    piece.cells.forEach { pt ->
        if (pt.y >= 0) merged[pt] = piece.colorIndex
    }
    val rowCounts = mutableMapOf<Int, Int>()
    merged.keys.forEach { pt -> rowCounts[pt.y] = (rowCounts[pt.y] ?: 0) + 1 }
    val fullRows = rowCounts.filterValues { it >= TETRIS_COLS }.keys.sorted()
    if (fullRows.isEmpty()) return merged to 0

    val fullSet = fullRows.toSet()
    val cleared = mutableMapOf<GridPoint, Int>()
    merged.forEach { (pt, colorIdx) ->
        if (pt.y !in fullSet) {
            val shift = fullRows.count { it > pt.y }
            cleared[GridPoint(pt.x, pt.y + shift)] = colorIdx
        }
    }
    return cleared to fullRows.size
}

@Composable
fun TetrisGameScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onStatsChanged: () -> Unit,
    onBack: () -> Unit
) {
    val haptic = LocalHapticFeedback.current

    var board by remember { mutableStateOf<Map<GridPoint, Int>>(emptyMap()) }
    var reserve by remember { mutableStateOf(generateBag()) }
    var currentPiece by remember { mutableStateOf(reserve.first()) }
    var score by remember { mutableIntStateOf(0) }
    var lines by remember { mutableIntStateOf(0) }
    var bestScore by remember { mutableIntStateOf(prefs.getGameStats().tetrisBestScore) }
    var paused by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }

    val level = min(10, 1 + lines / 10)
    val nextPiece = reserve.getOrNull(1) ?: reserve.first()

    fun commitScore(newScore: Int) {
        score = newScore
        if (newScore > bestScore) {
            bestScore = newScore
            prefs.recordTetrisScore(newScore)
            onStatsChanged()
        }
    }

    fun resetGame() {
        val freshBag = generateBag()
        board = emptyMap()
        reserve = freshBag
        currentPiece = freshBag.first()
        score = 0
        lines = 0
        paused = false
        gameOver = false
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun spawnNextAndLock() {
        val (updatedBoard, clearedCount) = lockAndClear(currentPiece, board)
        val remaining = if (reserve.size > 2) reserve.drop(1) else reserve.drop(1) + generateBag()
        val next = remaining.first()
        board = updatedBoard
        reserve = remaining
        lines += clearedCount
        commitScore(score + calculateLinesScore(clearedCount) + SCORE_PER_PIECE)
        if (clearedCount > 0) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (!isValidPosition(next, updatedBoard)) {
            gameOver = true
            commitScore(score)
        } else {
            currentPiece = next
        }
    }

    fun stepDown() {
        if (paused || gameOver) return
        val moved = currentPiece.moveBy(0, 1)
        if (isValidPosition(moved, board)) {
            currentPiece = moved
        } else {
            spawnNextAndLock()
        }
    }

    fun moveHorizontal(dx: Int) {
        if (paused || gameOver) return
        val moved = currentPiece.moveBy(dx, 0)
        if (isValidPosition(moved, board)) {
            currentPiece = moved
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun rotatePiece() {
        if (paused || gameOver) return
        val rotated = currentPiece.rotate().adjustOffset()
        if (isValidPosition(rotated, board)) {
            currentPiece = rotated
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun hardDrop() {
        if (paused || gameOver) return
        val dist = dropDistance(currentPiece, board)
        currentPiece = currentPiece.moveBy(0, dist)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        spawnNextAndLock()
    }

    LaunchedEffect(paused, gameOver, level) {
        if (paused || gameOver) return@LaunchedEffect
        val tickMs = max(120L, 700L - (level - 1) * 60L)
        while (!paused && !gameOver) {
            delay(tickMs)
            stepDown()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = DesignTokens.SpaceMd, vertical = DesignTokens.SpaceSm),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(XoSurface)
                        .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, CircleShape)
                        .clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = XoTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = "Tetris",
                    color = XoPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(XoSurface)
                        .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, CircleShape)
                        .clickable { if (!gameOver) paused = !paused },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = XoTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(XoSurface)
                        .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, CircleShape)
                        .clickable { resetGame() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = XoPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Compact Stats Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)
        ) {
            TetrisStatPill(
                label = if (isArabic) "النقاط" else "Score",
                value = score.toString(),
                color = XoPrimary,
                modifier = Modifier.weight(1f)
            )
            TetrisStatPill(
                label = if (isArabic) "الأفضل" else "Best",
                value = bestScore.toString(),
                color = XoSuccess,
                modifier = Modifier.weight(1f)
            )
            TetrisStatPill(
                label = if (isArabic) "المستوى" else "Lv",
                value = level.toString(),
                color = XoMagenta,
                modifier = Modifier.weight(0.8f)
            )
            // Next piece mini preview
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(DesignTokens.RadiusMd))
                    .background(XoSurface)
                    .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, RoundedCornerShape(DesignTokens.RadiusMd))
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val minX = nextPiece.shape.minOfOrNull { it.x } ?: 0
                    val maxX = nextPiece.shape.maxOfOrNull { it.x } ?: 0
                    val minY = nextPiece.shape.minOfOrNull { it.y } ?: 0
                    val maxY = nextPiece.shape.maxOfOrNull { it.y } ?: 0
                    val w = (maxX - minX + 1).coerceAtLeast(1)
                    val h = (maxY - minY + 1).coerceAtLeast(1)
                    val cell = min(size.width / (w + 1f), size.height / (h + 0.6f))
                    val startX = (size.width - w * cell) / 2f
                    val startY = (size.height - h * cell) / 2f
                    val color = TETROMINO_COLORS[nextPiece.colorIndex]
                    nextPiece.shape.forEach { pt ->
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(startX + (pt.x - minX) * cell + 1f, startY + (pt.y - minY) * cell + 1f),
                            size = Size((cell - 2f).coerceAtLeast(1f), (cell - 2f).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(3f, 3f)
                        )
                    }
                }
            }
        }

        // Board
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val ghostOffset = remember(currentPiece, board) {
                if (gameOver) 0 else dropDistance(currentPiece, board)
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(TETRIS_COLS.toFloat() / TETRIS_ROWS.toFloat())
                    .clip(DesignTokens.CardShape)
                    .background(XoBackground.copy(alpha = 0.95f))
                    .border(1.dp, XoPrimary.copy(alpha = 0.28f), DesignTokens.CardShape)
                    .padding(4.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cellW = size.width / TETRIS_COLS
                    val cellH = size.height / TETRIS_ROWS
                    val inset = 1.5f

                    // Subtle grid lines
                    val gridColor = Color.White.copy(alpha = 0.05f)
                    for (c in 1 until TETRIS_COLS) {
                        drawLine(gridColor, Offset(c * cellW, 0f), Offset(c * cellW, size.height), strokeWidth = 1f)
                    }
                    for (r in 1 until TETRIS_ROWS) {
                        drawLine(gridColor, Offset(0f, r * cellH), Offset(size.width, r * cellH), strokeWidth = 1f)
                    }

                    fun drawBlock(x: Int, y: Int, color: Color, ghost: Boolean = false) {
                        if (y < 0 || y >= TETRIS_ROWS || x < 0 || x >= TETRIS_COLS) return
                        val tl = Offset(x * cellW + inset, y * cellH + inset)
                        val sz = Size((cellW - inset * 2).coerceAtLeast(1f), (cellH - inset * 2).coerceAtLeast(1f))
                        if (ghost) {
                            drawRoundRect(
                                color = color.copy(alpha = 0.25f),
                                topLeft = tl,
                                size = sz,
                                cornerRadius = CornerRadius(4f, 4f),
                                style = Stroke(width = 1.5f)
                            )
                        } else {
                            drawRoundRect(
                                color = color,
                                topLeft = tl,
                                size = sz,
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.22f),
                                topLeft = tl,
                                size = sz,
                                cornerRadius = CornerRadius(4f, 4f),
                                style = Stroke(width = 1f)
                            )
                        }
                    }

                    // Locked board blocks
                    board.forEach { (pt, colorIdx) ->
                        drawBlock(pt.x, pt.y, TETROMINO_COLORS[colorIdx])
                    }

                    // Ghost piece
                    if (!gameOver && ghostOffset > 0) {
                        val ghostColor = TETROMINO_COLORS[currentPiece.colorIndex]
                        currentPiece.moveBy(0, ghostOffset).cells.forEach { pt ->
                            drawBlock(pt.x, pt.y, ghostColor, ghost = true)
                        }
                    }

                    // Active piece
                    if (!gameOver) {
                        val activeColor = TETROMINO_COLORS[currentPiece.colorIndex]
                        currentPiece.cells.forEach { pt ->
                            drawBlock(pt.x, pt.y, activeColor)
                        }
                    }
                }

                if (paused || gameOver) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(DesignTokens.CardShape)
                            .background(Color.Black.copy(alpha = 0.68f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceMd)
                        ) {
                            Text(
                                text = when {
                                    gameOver -> if (isArabic) "انتهت اللعبة" else "Game Over"
                                    else -> if (isArabic) "متوقف مؤقتاً" else "Paused"
                                },
                                color = if (gameOver) XoDanger else XoPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center
                            )
                            Box(
                                modifier = Modifier
                                    .clip(DesignTokens.PillShape)
                                    .background(XoPrimary)
                                    .clickable {
                                        if (gameOver) resetGame() else paused = false
                                    }
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (gameOver) {
                                        if (isArabic) "إعادة اللعب" else "Play Again"
                                    } else {
                                        if (isArabic) "متابعة" else "Resume"
                                    },
                                    color = XoBackground,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Touch Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = DesignTokens.SpaceSm),
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.SpaceMd)
        ) {
            TetrisControlButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                label = if (isArabic) "يسار" else "Left",
                accent = XoPrimary,
                modifier = Modifier.weight(1f),
                onClick = { moveHorizontal(-1) }
            )
            TetrisControlButton(
                icon = Icons.Rounded.RotateRight,
                label = if (isArabic) "تدوير" else "Rotate",
                accent = XoMagenta,
                modifier = Modifier.weight(1f),
                onClick = { rotatePiece() }
            )
            TetrisControlButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                label = if (isArabic) "يمين" else "Right",
                accent = XoPrimary,
                modifier = Modifier.weight(1f),
                onClick = { moveHorizontal(1) }
            )
            TetrisControlButton(
                icon = Icons.Rounded.KeyboardDoubleArrowDown,
                label = if (isArabic) "إنزال" else "Drop",
                accent = XoSuccess,
                modifier = Modifier.weight(1f),
                onClick = { hardDrop() }
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun TetrisStatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(DesignTokens.RadiusMd))
            .background(XoSurface)
            .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, RoundedCornerShape(DesignTokens.RadiusMd)),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Text(label, color = XoTextSecondary, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun TetrisControlButton(
    icon: ImageVector,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(58.dp)
            .clip(DesignTokens.CardShape)
            .background(XoSurface)
            .border(DesignTokens.SubtleBorderWidth, accent.copy(alpha = 0.28f), DesignTokens.CardShape)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(24.dp))
        Text(text = label, color = XoTextSecondary, fontSize = 10.sp, maxLines = 1)
    }
}
