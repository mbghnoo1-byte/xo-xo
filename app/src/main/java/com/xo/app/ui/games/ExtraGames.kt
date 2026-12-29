package com.xo.app.ui.games

import android.Manifest
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.xo.app.data.PreferencesStore
import com.xo.app.ui.theme.XoMagenta
import com.xo.app.ui.theme.XoPrimary
import com.xo.app.ui.theme.XoSecondary
import com.xo.app.ui.theme.XoSurface
import com.xo.app.ui.theme.XoTextPrimary
import com.xo.app.ui.theme.XoTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

private val XoAccent = XoPrimary
private val XoCard = XoSurface
private val XoGold = Color(0xFFFBBF24)
private val XoTextDim = XoTextSecondary
private val XoTextMain = XoTextPrimary

// ─────────────────────────────────────────────────────────────────────────────
// 1) 2048 Game (inspired by gghez/game-2048)
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun Game2048Screen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onStatsChanged: () -> Unit,
    onBack: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var board by remember { mutableStateOf(new2048Board()) }
    var score by remember { mutableStateOf(0) }
    var best by remember { mutableStateOf(prefs.getGameStats().best2048) }
    var gameOver by remember { mutableStateOf(false) }

    fun applyMove(dir: String) {
        if (gameOver) return
        val (next, gained, moved) = move2048(board, dir)
        if (!moved) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val withNew = spawn2048Tile(next)
        board = withNew
        score += gained
        if (score > best) {
            best = score
            prefs.record2048Score(best)
            onStatsChanged()
        }
        if (!canMove2048(withNew)) gameOver = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = XoTextMain)
            }
            Text("2048", color = XoTextMain, fontSize = 24.sp, fontWeight = FontWeight.Black)
            IconButton(onClick = {
                board = new2048Board()
                score = 0
                gameOver = false
            }) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = XoAccent)
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ScoreBadge(
                label = if (isArabic) "النتيجة" else "SCORE",
                value = score.toString(),
                modifier = Modifier.weight(1f)
            )
            ScoreBadge(
                label = if (isArabic) "الأفضل" else "BEST",
                value = best.toString(),
                accent = XoGold,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F172A).copy(alpha = 0.85f))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(22.dp))
                .pointerInput(gameOver) {
                    var dx = 0f
                    var dy = 0f
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f },
                        onDrag = { _, dragAmount -> dx += dragAmount.x; dy += dragAmount.y },
                        onDragEnd = {
                            if (abs(dx) > abs(dy) && abs(dx) > 28f) {
                                applyMove(if (dx > 0) "R" else "L")
                            } else if (abs(dy) > 28f) {
                                applyMove(if (dy > 0) "D" else "U")
                            }
                        }
                    )
                }
                .padding(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (r in 0 until 4) {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (c in 0 until 4) {
                            val v = board[r][c]
                            val bg by animateColorAsState(tileColor(v), label = "tileBg")
                            val sc by animateFloatAsState(
                                targetValue = if (v > 0) 1f else 0.96f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "tileSc"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .scale(sc)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(bg),
                                contentAlignment = Alignment.Center
                            ) {
                                if (v > 0) {
                                    Text(
                                        text = v.toString(),
                                        color = if (v <= 4) Color(0xFF0F172A) else Color.White,
                                        fontWeight = FontWeight.Black,
                                        fontSize = when {
                                            v >= 1024 -> 20.sp
                                            v >= 128 -> 24.sp
                                            else -> 28.sp
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (gameOver) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (isArabic) "انتهت اللعبة!" else "Game Over!",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = {
                            board = new2048Board()
                            score = 0
                            gameOver = false
                        }) {
                            Text(if (isArabic) "إعادة اللعب" else "Play Again")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            if (isArabic) "اسحب في أي اتجاه لدمج الأرقام" else "Swipe in any direction to merge tiles",
            color = XoTextDim,
            fontSize = 13.sp
        )
    }
}

private fun tileColor(v: Int): Color = when (v) {
    0 -> Color(0xFF1E293B).copy(alpha = 0.55f)
    2 -> Color(0xFFE2E8F0)
    4 -> Color(0xFFCBD5E1)
    8 -> Color(0xFFF59E0B)
    16 -> Color(0xFFEA580C)
    32 -> Color(0xFFEF4444)
    64 -> Color(0xFFDC2626)
    128 -> Color(0xFF8B5CF6)
    256 -> Color(0xFF7C3AED)
    512 -> Color(0xFF2563EB)
    1024 -> Color(0xFF0284C7)
    else -> Color(0xFF10B981)
}

private fun new2048Board(): List<List<Int>> {
    val empty = List(4) { List(4) { 0 } }
    return spawn2048Tile(spawn2048Tile(empty))
}

private fun spawn2048Tile(board: List<List<Int>>): List<List<Int>> {
    val empties = mutableListOf<Pair<Int, Int>>()
    for (r in 0 until 4) for (c in 0 until 4) if (board[r][c] == 0) empties.add(r to c)
    if (empties.isEmpty()) return board
    val (r, c) = empties.random()
    val value = if (Random.nextFloat() < 0.9f) 2 else 4
    return board.mapIndexed { ri, row ->
        if (ri != r) row else row.mapIndexed { ci, v -> if (ci == c) value else v }
    }
}

private fun slideRowLeft(row: List<Int>): Pair<List<Int>, Int> {
    val nonZero = row.filter { it != 0 }.toMutableList()
    val out = mutableListOf<Int>()
    var gained = 0
    var i = 0
    while (i < nonZero.size) {
        if (i + 1 < nonZero.size && nonZero[i] == nonZero[i + 1]) {
            val merged = nonZero[i] * 2
            out.add(merged)
            gained += merged
            i += 2
        } else {
            out.add(nonZero[i])
            i++
        }
    }
    while (out.size < 4) out.add(0)
    return out to gained
}

private fun move2048(board: List<List<Int>>, dir: String): Triple<List<List<Int>>, Int, Boolean> {
    var totalGain = 0
    val next = when (dir) {
        "L" -> board.map { row ->
            val (r, g) = slideRowLeft(row); totalGain += g; r
        }
        "R" -> board.map { row ->
            val (r, g) = slideRowLeft(row.reversed()); totalGain += g; r.reversed()
        }
        "U" -> {
            val cols = List(4) { c ->
                val col = List(4) { r -> board[r][c] }
                val (r, g) = slideRowLeft(col); totalGain += g; r
            }
            List(4) { r -> List(4) { c -> cols[c][r] } }
        }
        else -> {
            val cols = List(4) { c ->
                val col = List(4) { r -> board[r][c] }.reversed()
                val (r, g) = slideRowLeft(col); totalGain += g; r.reversed()
            }
            List(4) { r -> List(4) { c -> cols[c][r] } }
        }
    }
    return Triple(next, totalGain, next != board)
}

private fun canMove2048(board: List<List<Int>>): Boolean {
    for (r in 0 until 4) for (c in 0 until 4) {
        if (board[r][c] == 0) return true
        if (c + 1 < 4 && board[r][c] == board[r][c + 1]) return true
        if (r + 1 < 4 && board[r][c] == board[r + 1][c]) return true
    }
    return false
}

// ─────────────────────────────────────────────────────────────────────────────
// 2) Snake Game (inspired by abhishek-maurya576/Snake-Game)
// ─────────────────────────────────────────────────────────────────────────────
private enum class SnakeDir { UP, DOWN, LEFT, RIGHT }

@Composable
fun SnakeGameScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onStatsChanged: () -> Unit,
    onBack: () -> Unit
) {
    val gridSize = 14
    var snake by remember { mutableStateOf(listOf(7 to 7, 7 to 6, 7 to 5)) }
    var dir by remember { mutableStateOf(SnakeDir.RIGHT) }
    var food by remember { mutableStateOf(3 to 10) }
    var score by remember { mutableStateOf(0) }
    var high by remember { mutableStateOf(prefs.getGameStats().snakeHighScore) }
    var running by remember { mutableStateOf(true) }
    var gameOver by remember { mutableStateOf(false) }

    fun reset() {
        snake = listOf(7 to 7, 7 to 6, 7 to 5)
        dir = SnakeDir.RIGHT
        food = randomFood(gridSize, snake)
        score = 0
        running = true
        gameOver = false
    }

    fun changeDir(next: SnakeDir) {
        val opposite = (dir == SnakeDir.UP && next == SnakeDir.DOWN) ||
            (dir == SnakeDir.DOWN && next == SnakeDir.UP) ||
            (dir == SnakeDir.LEFT && next == SnakeDir.RIGHT) ||
            (dir == SnakeDir.RIGHT && next == SnakeDir.LEFT)
        if (!opposite) dir = next
    }

    LaunchedEffect(running, gameOver, score) {
        while (running && !gameOver) {
            val tickMs = (190L - (score * 4L)).coerceAtLeast(85L)
            delay(tickMs)
            val head = snake.first()
            val newHead = when (dir) {
                SnakeDir.UP -> (head.first - 1) to head.second
                SnakeDir.DOWN -> (head.first + 1) to head.second
                SnakeDir.LEFT -> head.first to (head.second - 1)
                SnakeDir.RIGHT -> head.first to (head.second + 1)
            }
            val hitWall = newHead.first !in 0 until gridSize || newHead.second !in 0 until gridSize
            val hitSelf = snake.contains(newHead)
            if (hitWall || hitSelf) {
                gameOver = true
                running = false
            } else if (newHead == food) {
                val grown = listOf(newHead) + snake
                snake = grown
                score += 1
                if (score > high) {
                    high = score
                    prefs.recordSnakeScore(high)
                    onStatsChanged()
                }
                food = randomFood(gridSize, grown)
            } else {
                snake = listOf(newHead) + snake.dropLast(1)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = XoTextMain)
            }
            Text(
                if (isArabic) "الثعبان" else "Snake",
                color = XoTextMain, fontSize = 22.sp, fontWeight = FontWeight.Black
            )
            Row {
                IconButton(onClick = { if (!gameOver) running = !running }) {
                    Icon(
                        if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null, tint = XoAccent
                    )
                }
                IconButton(onClick = { reset() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = XoAccent)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ScoreBadge(if (isArabic) "السكور" else "SCORE", score.toString(), modifier = Modifier.weight(1f))
            ScoreBadge(if (isArabic) "الأعلى" else "BEST", high.toString(), XoGold, Modifier.weight(1f))
        }

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0B141A))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
                .pointerInput(Unit) {
                    var dx = 0f; var dy = 0f
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f },
                        onDrag = { _, d -> dx += d.x; dy += d.y },
                        onDragEnd = {
                            if (abs(dx) > abs(dy) && abs(dx) > 20f) {
                                changeDir(if (dx > 0) SnakeDir.RIGHT else SnakeDir.LEFT)
                            } else if (abs(dy) > 20f) {
                                changeDir(if (dy > 0) SnakeDir.DOWN else SnakeDir.UP)
                            }
                        }
                    )
                }
                .padding(8.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (r in 0 until gridSize) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (c in 0 until gridSize) {
                            val pos = r to c
                            val color = when {
                                pos == snake.first() -> Color(0xFF34D399)
                                snake.contains(pos) -> Color(0xFF059669)
                                pos == food -> Color(0xFFF43F5E)
                                else -> Color(0xFF17212B).copy(alpha = 0.6f)
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(color)
                            )
                        }
                    }
                }
            }

            if (gameOver) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (isArabic) "خسرت!" else "Game Over",
                            color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { reset() }) {
                            Text(if (isArabic) "إعادة" else "Retry")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        // On-screen D-Pad
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            FilledTonalIconButton(onClick = { changeDir(SnakeDir.UP) }) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                FilledTonalIconButton(onClick = { changeDir(SnakeDir.LEFT) }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                }
                FilledTonalIconButton(onClick = { changeDir(SnakeDir.RIGHT) }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }
            }
            FilledTonalIconButton(onClick = { changeDir(SnakeDir.DOWN) }) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null)
            }
        }
    }
}

private fun randomFood(size: Int, snake: List<Pair<Int, Int>>): Pair<Int, Int> {
    val empties = mutableListOf<Pair<Int, Int>>()
    for (r in 0 until size) for (c in 0 until size) {
        val p = r to c
        if (!snake.contains(p)) empties.add(p)
    }
    return if (empties.isNotEmpty()) empties.random() else 0 to 0
}

// ─────────────────────────────────────────────────────────────────────────────
// 3) Minesweeper (inspired by jayasuryat/minesweeper-j-compose)
// ─────────────────────────────────────────────────────────────────────────────
private data class MineCell(
    val isMine: Boolean = false,
    val revealed: Boolean = false,
    val flagged: Boolean = false,
    val adjacent: Int = 0
)

@Composable
fun MinesweeperGameScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onStatsChanged: () -> Unit,
    onBack: () -> Unit
) {
    val size = 8
    val mineCount = 10
    val haptic = LocalHapticFeedback.current
    var grid by remember { mutableStateOf(createMineGrid(size, mineCount)) }
    var flagMode by remember { mutableStateOf(false) }
    var lost by remember { mutableStateOf(false) }
    var won by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableStateOf(0) }

    LaunchedEffect(lost, won) {
        while (!lost && !won) {
            delay(1000L)
            elapsedSec += 1
        }
    }

    fun reset() {
        grid = createMineGrid(size, mineCount)
        lost = false
        won = false
        elapsedSec = 0
    }

    fun onCellTap(r: Int, c: Int) {
        if (lost || won) return
        val cell = grid[r][c]
        if (cell.revealed) return
        if (flagMode) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            grid = grid.mapIndexed { ri, row ->
                if (ri != r) row else row.mapIndexed { ci, mc ->
                    if (ci == c) mc.copy(flagged = !mc.flagged) else mc
                }
            }
            return
        }
        if (cell.flagged) return
        if (cell.isMine) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            lost = true
            grid = grid.map { row -> row.map { if (it.isMine) it.copy(revealed = true) else it } }
            return
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val revealed = floodReveal(grid, r, c)
        grid = revealed
        val unrevealedSafe = revealed.flatten().count { !it.isMine && !it.revealed }
        if (unrevealedSafe == 0) {
            won = true
            prefs.recordMinesweeperWin(elapsedSec.coerceAtLeast(1))
            onStatsChanged()
        }
    }

    val flagsUsed = grid.flatten().count { it.flagged }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = XoTextMain)
            }
            Text(
                if (isArabic) "كاسحة الألغام" else "Minesweeper",
                color = XoTextMain, fontSize = 20.sp, fontWeight = FontWeight.Black
            )
            IconButton(onClick = { reset() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = XoAccent)
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScoreBadge(if (isArabic) "الألغام" else "MINES", (mineCount - flagsUsed).toString(), Color(0xFFF43F5E), Modifier.weight(1f))
            ScoreBadge(if (isArabic) "الوقت" else "TIME", "${elapsedSec}s", XoAccent, Modifier.weight(1f))
        }

        Spacer(Modifier.height(14.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0F172A))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                .padding(8.dp)
        ) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (r in 0 until size) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (c in 0 until size) {
                            val cell = grid[r][c]
                            val bg = when {
                                !cell.revealed -> Color(0xFF1E293B)
                                cell.isMine -> Color(0xFFDC2626)
                                else -> Color(0xFF0B141A)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(bg)
                                    .border(
                                        0.5.dp,
                                        Color.White.copy(alpha = if (cell.revealed) 0.06f else 0.16f),
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clip(RoundedCornerShape(8.dp))
                        .clickable { onCellTap(r, c) },
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    cell.flagged && !cell.revealed -> Text("🚩", fontSize = 15.sp)
                                    cell.revealed && cell.isMine -> Text("💣", fontSize = 15.sp)
                                    cell.revealed && cell.adjacent > 0 -> Text(
                                        cell.adjacent.toString(),
                                        color = adjColor(cell.adjacent),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilterChip(
                selected = !flagMode,
                onClick = { flagMode = false },
                label = { Text(if (isArabic) "كشف" else "Reveal") },
                leadingIcon = { Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(18.dp)) }
            )
            FilterChip(
                selected = flagMode,
                onClick = { flagMode = true },
                label = { Text(if (isArabic) "علم 🚩" else "Flag 🚩") }
            )
        }

        if (won || lost) {
            Spacer(Modifier.height(12.dp))
            Text(
                if (won) (if (isArabic) "🎉 فزت في $elapsedSec ثانية!" else "🎉 You won in ${elapsedSec}s!")
                else (if (isArabic) "💥 اصطدمت بلغم!" else "💥 Boom! Try again."),
                color = if (won) Color(0xFF34D399) else Color(0xFFF43F5E),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun adjColor(n: Int): Color = when (n) {
    1 -> Color(0xFF38BDF8)
    2 -> Color(0xFF34D399)
    3 -> Color(0xFFF87171)
    4 -> Color(0xFFA78BFA)
    else -> Color(0xFFFBBF24)
}

private fun createMineGrid(size: Int, mines: Int): List<List<MineCell>> {
    val g = MutableList(size) { MutableList(size) { MineCell() } }
    var placed = 0
    while (placed < mines) {
        val r = Random.nextInt(size)
        val c = Random.nextInt(size)
        if (!g[r][c].isMine) {
            g[r][c] = g[r][c].copy(isMine = true)
            placed++
        }
    }
    for (r in 0 until size) for (c in 0 until size) {
        if (g[r][c].isMine) continue
        var count = 0
        for (dr in -1..1) for (dc in -1..1) {
            val nr = r + dr; val nc = c + dc
            if (nr in 0 until size && nc in 0 until size && g[nr][nc].isMine) count++
        }
        g[r][c] = g[r][c].copy(adjacent = count)
    }
    return g
}

private fun floodReveal(grid: List<List<MineCell>>, sr: Int, sc: Int): List<List<MineCell>> {
    val size = grid.size
    val m = grid.map { it.toMutableList() }.toMutableList()
    val queue = ArrayDeque<Pair<Int, Int>>()
    queue.add(sr to sc)
    while (queue.isNotEmpty()) {
        val (r, c) = queue.removeFirst()
        if (r !in 0 until size || c !in 0 until size) continue
        val cell = m[r][c]
        if (cell.revealed || cell.flagged || cell.isMine) continue
        m[r][c] = cell.copy(revealed = true)
        if (cell.adjacent == 0) {
            for (dr in -1..1) for (dc in -1..1) {
                if (dr != 0 || dc != 0) queue.add((r + dr) to (c + dc))
            }
        }
    }
    return m
}

@Composable
private fun ScoreBadge(
    label: String,
    value: String,
    accent: Color = XoAccent,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(XoCard)
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = XoTextDim, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = accent, fontSize = 20.sp, fontWeight = FontWeight.Black)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// 4) Sound Jump (طائر الصوت) — In-Memory AudioRecord + Tap-to-Jump Fallback
// ─────────────────────────────────────────────────────────────────────────────
private data class SoundPillar(
    val x: Float,      // 0f..1f normalized horizontal position
    val gapY: Float,   // 0.22f..0.78f normalized vertical center of gap
    val passed: Boolean = false
)

@Composable
fun SoundJumpGameScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onStatsChanged: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasMicPermission && !permissionRequested) {
            permissionRequested = true
            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    var isPaused by remember { mutableStateOf(false) }
    var tapOnlyMode by remember { mutableStateOf(false) }
    // Sensitivity levels: 0 = Low (threshold 0.34), 1 = Medium (0.20), 2 = High (0.10)
    var sensitivityLevel by remember { mutableIntStateOf(1) }
    val voiceThreshold = when (sensitivityLevel) {
        0 -> 0.34f
        2 -> 0.10f
        else -> 0.20f
    }

    var micLevel by remember { mutableFloatStateOf(0f) }
    var score by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(prefs.getGameStats().soundJumpBest) }
    var gameOver by remember { mutableStateOf(false) }
    var birdY by remember { mutableFloatStateOf(0.5f) }
    var birdVel by remember { mutableFloatStateOf(0f) }
    var pillars by remember {
        mutableStateOf(
            listOf(
                SoundPillar(x = 0.85f, gapY = 0.45f),
                SoundPillar(x = 1.40f, gapY = 0.60f)
            )
        )
    }

    val audioRecordRef = remember { AtomicReference<AudioRecord?>(null) }

    fun releaseAudioRecord() {
        val rec = audioRecordRef.getAndSet(null) ?: return
        try {
            if (rec.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                rec.stop()
            }
        } catch (_: Exception) {
        }
        try {
            rec.release()
        } catch (_: Exception) {
        }
        micLevel = 0f
    }

    fun resetGame() {
        birdY = 0.5f
        birdVel = 0f
        score = 0
        gameOver = false
        pillars = listOf(
            SoundPillar(x = 0.85f, gapY = 0.45f),
            SoundPillar(x = 1.40f, gapY = 0.60f)
        )
    }

    fun triggerJump(strength: Float = -0.022f) {
        if (gameOver) return
        birdVel = strength
    }

    // Strict lifecycle release on ON_PAUSE and onDispose
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    isPaused = true
                    releaseAudioRecord()
                }
                Lifecycle.Event.ON_RESUME -> {
                    isPaused = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            releaseAudioRecord()
        }
    }

    // In-memory AudioRecord RMS amplitude reader (16000Hz, mono, PCM_16BIT, no file saved)
    LaunchedEffect(hasMicPermission, isPaused, tapOnlyMode) {
        if (!hasMicPermission || isPaused || tapOnlyMode) {
            releaseAudioRecord()
            return@LaunchedEffect
        }
        withContext(Dispatchers.IO) {
            val sampleRate = 16_000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)
            var record: AudioRecord? = null
            try {
                record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    return@withContext
                }
                audioRecordRef.set(record)
                record.startRecording()
                val buf = ShortArray(minBuf / 2)
                while (isActive && !isPaused && !tapOnlyMode && hasMicPermission) {
                    val readCount = record.read(buf, 0, buf.size)
                    if (readCount > 0) {
                        var sumSq = 0.0
                        for (i in 0 until readCount) {
                            val s = buf[i].toDouble()
                            sumSq += s * s
                        }
                        val rms = sqrt(sumSq / readCount)
                        val normalized = (rms / 5500.0).toFloat().coerceIn(0f, 1f)
                        withContext(Dispatchers.Main) {
                            micLevel = normalized
                        }
                    }
                }
            } catch (_: SecurityException) {
                withContext(Dispatchers.Main) { hasMicPermission = false }
            } catch (_: Exception) {
            } finally {
                releaseAudioRecord()
            }
        }
    }

    // Physics & game loop (~60 FPS)
    LaunchedEffect(gameOver, isPaused) {
        if (gameOver || isPaused) return@LaunchedEffect
        val gapHalf = 0.145f
        val birdX = 0.24f
        val birdRadius = 0.038f
        val pillarWidth = 0.10f
        while (isActive && !gameOver && !isPaused) {
            if (!tapOnlyMode && hasMicPermission && micLevel >= voiceThreshold) {
                val boost = -0.015f - ((micLevel - voiceThreshold) * 0.025f).coerceAtMost(0.018f)
                birdVel = boost
            } else {
                birdVel = (birdVel + 0.00145f).coerceAtMost(0.028f)
            }
            birdY += birdVel

            if (birdY < 0.04f) {
                birdY = 0.04f
                birdVel = 0f
            } else if (birdY > 0.95f) {
                birdY = 0.95f
                gameOver = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                break
            }

            var scoredThisTick = false
            val updated = pillars.map { p ->
                var nx = p.x - 0.0075f
                var nGap = p.gapY
                var nPassed = p.passed
                if (nx < -0.15f) {
                    nx = 1.15f
                    nGap = 0.26f + Random.nextFloat() * 0.48f
                    nPassed = false
                }
                if (!nPassed && nx + pillarWidth / 2f < birdX) {
                    nPassed = true
                    scoredThisTick = true
                }
                SoundPillar(nx, nGap, nPassed)
            }
            pillars = updated

            if (scoredThisTick) {
                score += 1
                if (score > best) {
                    best = score
                    prefs.recordSoundJumpScore(best)
                    onStatsChanged()
                }
            }

            val hit = updated.any { p ->
                val inX = (birdX + birdRadius) > p.x && (birdX - birdRadius) < (p.x + pillarWidth)
                val outOfGap = (birdY - birdRadius) < (p.gapY - gapHalf) || (birdY + birdRadius) > (p.gapY + gapHalf)
                inX && outOfGap
            }
            if (hit) {
                gameOver = true
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                break
            }
            delay(16L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = {
                releaseAudioRecord()
                onBack()
            }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = XoTextMain)
            }
            Text(
                if (isArabic) "طائر الصوت" else "Sound Jump",
                color = XoTextMain,
                fontSize = 21.sp,
                fontWeight = FontWeight.Black
            )
            IconButton(onClick = { resetGame() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = XoAccent)
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScoreBadge(
                label = if (isArabic) "النقاط" else "SCORE",
                value = score.toString(),
                modifier = Modifier.weight(1f)
            )
            ScoreBadge(
                label = if (isArabic) "أعلى نتيجة" else "BEST",
                value = best.toString(),
                accent = XoGold,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(8.dp))

        // Live voice meter + Sensitivity button + Mode toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(XoCard)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                if (hasMicPermission && !tapOnlyMode) Icons.Rounded.Mic else Icons.Rounded.TouchApp,
                contentDescription = null,
                tint = if (micLevel >= voiceThreshold && !tapOnlyMode) Color(0xFF34D399) else XoAccent,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (!hasMicPermission || tapOnlyMode) {
                        if (isArabic) "وضع اللمس: اضغط على الشاشة للقفز" else "Tap to Jump mode"
                    } else {
                        if (isArabic) "مستوى الصوت الحي" else "Live Mic Level"
                    },
                    color = XoTextDim,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (hasMicPermission && !tapOnlyMode) micLevel else 0f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(XoAccent, if (micLevel >= voiceThreshold) Color(0xFF34D399) else XoMagenta)
                                )
                            )
                    )
                }
            }
            // Sensitivity button
            val sensLabel = when (sensitivityLevel) {
                0 -> if (isArabic) "منخفض" else "Low"
                2 -> if (isArabic) "عالي" else "High"
                else -> if (isArabic) "متوسط" else "Med"
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = XoAccent.copy(alpha = 0.16f),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        if (!hasMicPermission) {
                            tapOnlyMode = false
                            permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            sensitivityLevel = (sensitivityLevel + 1) % 3
                        }
                    }
            ) {
                Text(
                    text = if (!hasMicPermission) (if (isArabic) "إذن المايك" else "Mic Perm")
                    else (if (isArabic) "حساسية: $sensLabel" else "Sens: $sensLabel"),
                    color = XoAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Game Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF070B16), Color(0xFF0F172A))))
                .border(1.5.dp, XoAccent.copy(alpha = 0.30f), RoundedCornerShape(22.dp))
                .pointerInput(gameOver) {
                    detectTapGestures {
                        if (gameOver) resetGame() else triggerJump(-0.022f)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val gapHalfPx = 0.145f * h
                val pillarWPx = 0.10f * w

                // Subtle neon grid lines
                for (i in 1..4) {
                    val y = h * (i / 5f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.04f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f
                    )
                }

                // Obstacles
                pillars.forEach { p ->
                    val px = p.x * w
                    val gapCenter = p.gapY * h
                    val topH = (gapCenter - gapHalfPx).coerceAtLeast(0f)
                    val bottomY = (gapCenter + gapHalfPx).coerceAtMost(h)
                    val bottomH = (h - bottomY).coerceAtLeast(0f)

                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(XoMagenta, Color(0xFF7C3AED))),
                        topLeft = Offset(px, 0f),
                        size = Size(pillarWPx, topH),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(listOf(Color(0xFF7C3AED), XoMagenta)),
                        topLeft = Offset(px, bottomY),
                        size = Size(pillarWPx, bottomH),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                }

                // Neon Bird
                val bx = 0.24f * w
                val by = birdY * h
                val br = 0.038f * w
                drawCircle(
                    color = XoAccent.copy(alpha = 0.28f),
                    radius = br * 1.45f,
                    center = Offset(bx, by)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color.White, XoAccent)),
                    radius = br,
                    center = Offset(bx, by)
                )
                drawCircle(
                    color = Color.White,
                    radius = br,
                    center = Offset(bx, by),
                    style = Stroke(width = 2.5f)
                )
            }

            if (gameOver) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.68f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            if (isArabic) "انتهت اللعبة!" else "Game Over!",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            if (isArabic) "النتيجة: $score  •  الأفضل: $best" else "Score: $score  •  Best: $best",
                            color = XoGold,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = { resetGame() },
                            colors = ButtonDefaults.buttonColors(containerColor = XoAccent)
                        ) {
                            Text(
                                if (isArabic) "العب مجدداً" else "Play Again",
                                color = Color(0xFF061018),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

