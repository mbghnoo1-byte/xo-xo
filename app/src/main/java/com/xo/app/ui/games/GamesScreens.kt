package com.xo.app.ui.games

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xo.app.data.GameStats
import com.xo.app.data.PreferencesStore
import com.xo.app.notifications.NotificationHelper
import com.xo.app.notifications.XoAlertService
import com.xo.app.ui.components.AppleEmoji
import com.xo.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GamesHomeScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onLanguageChanged: (String) -> Unit,
    onUnlockSecretChat: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf(prefs.getGameStats()) }

    fun refreshStats() {
        stats = prefs.getGameStats()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(XoBackground, XoBackgroundEnd)))
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(XoSurface.copy(alpha = 0.92f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(26.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BottomNavItem(tab == 0, Icons.Default.GridView, "XO") { tab = 0 }
                        BottomNavItem(tab == 1, Icons.Default.SportsEsports, if (isArabic) "حجر" else "RPS") { tab = 1 }
                        BottomNavItem(tab == 2, Icons.Default.Psychology, if (isArabic) "الذاكرة" else "Memory") { tab = 2 }
                        BottomNavItem(tab == 3, Icons.Default.Settings, if (isArabic) "إعدادات" else "Settings") { tab = 3 }
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(padding)
            ) {
                when (tab) {
                    0 -> XoBoardGame(isArabic, stats) { res ->
                        prefs.recordXoResult(res)
                        refreshStats()
                    }
                    1 -> RpsGame(isArabic, stats) { res ->
                        prefs.recordRpsResult(res)
                        refreshStats()
                    }
                    2 -> MemoryGame(isArabic, stats) { moves ->
                        prefs.recordMemoryMoves(moves)
                        refreshStats()
                    }
                    3 -> SettingsScreen(
                        prefs = prefs,
                        isArabic = isArabic,
                        stats = stats,
                        onLanguageChanged = onLanguageChanged,
                        onResetStats = {
                            prefs.resetGameStats()
                            refreshStats()
                        },
                        onUnlockSecretChat = onUnlockSecretChat
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val bg = if (selected) XoPrimary.copy(alpha = 0.16f) else Color.Transparent
    val tint = if (selected) XoPrimary else XoTextSecondary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        if (selected) {
            Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

private val WIN_LINES = listOf(
    listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
    listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
    listOf(0, 4, 8), listOf(2, 4, 6)
)

private fun checkWinner(board: List<String>): Pair<String?, List<Int>> {
    for (line in WIN_LINES) {
        val (a, b, c) = line
        if (board[a].isNotEmpty() && board[a] == board[b] && board[b] == board[c]) {
            return board[a] to line
        }
    }
    return if (board.all { it.isNotEmpty() }) "D" to emptyList() else null to emptyList()
}

private fun minimax(board: MutableList<String>, isMax: Boolean): Int {
    val (winner, _) = checkWinner(board)
    when (winner) {
        "O" -> return 10
        "X" -> return -10
        "D" -> return 0
    }
    if (isMax) {
        var best = -1000
        for (i in 0..8) {
            if (board[i].isEmpty()) {
                board[i] = "O"
                best = maxOf(best, minimax(board, false))
                board[i] = ""
            }
        }
        return best
    } else {
        var best = 1000
        for (i in 0..8) {
            if (board[i].isEmpty()) {
                board[i] = "X"
                best = minOf(best, minimax(board, true))
                board[i] = ""
            }
        }
        return best
    }
}

private fun pickAiMove(board: List<String>, level: Int): Int {
    val empties = board.indices.filter { board[it].isEmpty() }
    if (empties.isEmpty()) return -1
    if (level == 0) return empties.random()
    if (level == 1) {
        for (sym in listOf("O", "X")) {
            for (i in empties) {
                val copy = board.toMutableList()
                copy[i] = sym
                if (checkWinner(copy).first == sym) return i
            }
        }
        return empties.random()
    }
    var bestScore = -1000
    var bestMove = empties.first()
    val copy = board.toMutableList()
    for (i in empties) {
        copy[i] = "O"
        val score = minimax(copy, false)
        copy[i] = ""
        if (score > bestScore) {
            bestScore = score
            bestMove = i
        }
    }
    return bestMove
}

@Composable
private fun XoBoardGame(
    isArabic: Boolean,
    stats: GameStats,
    onResult: (String) -> Unit
) {
    var board by remember { mutableStateOf(List(9) { "" }) }
    var turn by remember { mutableStateOf("X") }
    var mode by remember { mutableIntStateOf(2) } // 0 easy, 1 medium, 2 hard, 3 2P
    var winner by remember { mutableStateOf<String?>(null) }
    var winLine by remember { mutableStateOf<List<Int>>(emptyList()) }
    val scope = rememberCoroutineScope()

    fun reset() {
        board = List(9) { "" }
        turn = "X"
        winner = null
        winLine = emptyList()
    }

    fun play(index: Int) {
        if (winner != null || board[index].isNotEmpty()) return
        val next = board.toMutableList()
        next[index] = turn
        board = next
        val (w, line) = checkWinner(next)
        if (w != null) {
            winner = w
            winLine = line
            onResult(if (w == "X") "win" else if (w == "O") "loss" else "draw")
            return
        }
        turn = if (turn == "X") "O" else "X"
        if (mode != 3 && turn == "O") {
            scope.launch {
                delay(280)
                val aiIdx = pickAiMove(board, mode)
                if (aiIdx in 0..8 && winner == null) {
                    val afterAi = board.toMutableList()
                    afterAi[aiIdx] = "O"
                    board = afterAi
                    val (aw, aline) = checkWinner(afterAi)
                    if (aw != null) {
                        winner = aw
                        winLine = aline
                        onResult(if (aw == "X") "win" else if (aw == "O") "loss" else "draw")
                    } else {
                        turn = "X"
                    }
                }
            }
        }
    }

    val winLineProgress by animateFloatAsState(
        targetValue = if (winLine.size == 3) 1f else 0f,
        animationSpec = tween(380),
        label = "winline"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("X", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = XoPrimary)
            Text("O", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = XoMagenta)
        }

        // Modern Segmented Control
        val modeLabels = if (isArabic) listOf("سهل", "متوسط", "صعب", "لاعبين") else listOf("Easy", "Med", "Hard", "2P")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(XoSurface)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            modeLabels.forEachIndexed { idx, lbl ->
                val active = mode == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) Brush.horizontalGradient(listOf(XoPrimary.copy(0.28f), XoMagenta.copy(0.28f))) else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable { mode = idx; reset() }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        lbl,
                        color = if (active) Color.White else XoTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // Capsule score bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScorePill(if (isArabic) "فوز" else "Wins", stats.xoWins, XoPrimary, Modifier.weight(1f))
            ScorePill(if (isArabic) "تعادل" else "Draws", stats.xoDraws, XoTextSecondary, Modifier.weight(1f))
            ScorePill(if (isArabic) "خسارة" else "Losses", stats.xoLosses, XoMagenta, Modifier.weight(1f))
        }

        val statusText = when (winner) {
            "X" -> if (isArabic) "فاز X!" else "X Wins!"
            "O" -> if (isArabic) "فاز O!" else "O Wins!"
            "D" -> if (isArabic) "تعادل!" else "Draw!"
            else -> if (isArabic) "الدور الآن: $turn" else "Turn: $turn"
        }
        val statusColor = when (winner) {
            "X" -> XoPrimary
            "O" -> XoMagenta
            else -> XoTextPrimary
        }
        Text(statusText, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = statusColor)

        // Glowing 3x3 Neon Board with animated Win Line
        Box(
            modifier = Modifier
                .size(296.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(XoSurface.copy(alpha = 0.72f))
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(XoPrimary.copy(0.45f), XoMagenta.copy(0.45f))),
                    shape = RoundedCornerShape(24.dp)
                )
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (r in 0..2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (c in 0..2) {
                            val idx = r * 3 + c
                            val sym = board[idx]
                            val isWinCell = idx in winLine
                            val scale by animateFloatAsState(
                                targetValue = if (sym.isNotEmpty()) 1f else 0.96f,
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "symScale"
                            )
                            val borderColor = when {
                                isWinCell && sym == "X" -> XoPrimary
                                isWinCell && sym == "O" -> XoMagenta
                                sym == "X" -> XoPrimary.copy(alpha = 0.4f)
                                sym == "O" -> XoMagenta.copy(alpha = 0.4f)
                                else -> Color.White.copy(alpha = 0.07f)
                            }
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .scale(scale)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(XoBackground.copy(alpha = 0.85f))
                                    .border(if (isWinCell) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
                                    .clickable { play(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (sym.isNotEmpty()) {
                                    Text(
                                        text = sym,
                                        fontSize = 40.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (sym == "X") XoPrimary else XoMagenta
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (winLine.size == 3 && winLineProgress > 0f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val startIdx = winLine.first()
                    val endIdx = winLine.last()
                    val cellStep = size.width / 3f
                    val start = Offset((startIdx % 3 + 0.5f) * cellStep, (startIdx / 3 + 0.5f) * cellStep)
                    val end = Offset((endIdx % 3 + 0.5f) * cellStep, (endIdx / 3 + 0.5f) * cellStep)
                    val currentEnd = Offset(
                        start.x + (end.x - start.x) * winLineProgress,
                        start.y + (end.y - start.y) * winLineProgress
                    )
                    val lineColor = if (winner == "O") XoMagenta else XoPrimary
                    drawLine(lineColor.copy(alpha = 0.35f), start, currentEnd, strokeWidth = 22f, cap = StrokeCap.Round)
                    drawLine(Color.White, start, currentEnd, strokeWidth = 7f, cap = StrokeCap.Round)
                }
            }
        }

        Button(
            onClick = { reset() },
            colors = ButtonDefaults.buttonColors(containerColor = XoPrimary, contentColor = XoBackground),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isArabic) "جولة جديدة" else "New Round", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ScorePill(label: String, value: Int, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(XoSurface.copy(alpha = 0.85f))
            .border(1.dp, color.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value.toString(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, fontSize = 11.sp, color = XoTextSecondary, maxLines = 1)
    }
}

@Composable
private fun RpsGame(
    isArabic: Boolean,
    stats: GameStats,
    onResult: (String) -> Unit
) {
    val choices = listOf("✊", "✋", "✌️")
    val names = if (isArabic) listOf("حجر", "ورقة", "مقص") else listOf("Rock", "Paper", "Scissors")
    var playerPick by remember { mutableStateOf<Int?>(null) }
    var aiPick by remember { mutableStateOf<Int?>(null) }
    var message by remember { mutableStateOf(if (isArabic) "اختر حركتك" else "Pick your move") }

    fun play(p: Int) {
        val a = (0..2).random()
        playerPick = p
        aiPick = a
        val res = when {
            p == a -> "draw"
            (p == 0 && a == 2) || (p == 1 && a == 0) || (p == 2 && a == 1) -> "win"
            else -> "loss"
        }
        onResult(res)
        message = when (res) {
            "win" -> if (isArabic) "فزت بالجولة!" else "You Won!"
            "loss" -> if (isArabic) "خسرت الجولة!" else "You Lost!"
            else -> if (isArabic) "تعادل!" else "Draw!"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            if (isArabic) "حجر ورقة مقص" else "Rock Paper Scissors",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = XoPrimary
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScorePill(if (isArabic) "فوز" else "Wins", stats.rpsWins, XoSuccess, Modifier.weight(1f))
            ScorePill(if (isArabic) "تعادل" else "Draws", stats.rpsDraws, XoTextSecondary, Modifier.weight(1f))
            ScorePill(if (isArabic) "خسارة" else "Losses", stats.rpsLosses, XoMagenta, Modifier.weight(1f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(XoSurface.copy(alpha = 0.8f))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                .padding(vertical = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isArabic) "أنت" else "You", color = XoPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (playerPick != null) AppleEmoji(choices[playerPick!!], size = 56.dp)
                else Text("?", fontSize = 42.sp, color = XoTextSecondary)
            }
            Text("VS", color = XoMagenta, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isArabic) "الذكاء" else "AI", color = XoMagenta, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (aiPick != null) AppleEmoji(choices[aiPick!!], size = 56.dp)
                else Text("?", fontSize = 42.sp, color = XoTextSecondary)
            }
        }

        Text(message, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = XoTextPrimary)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            choices.forEachIndexed { idx, emoji ->
                Column(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(XoSurface)
                        .border(1.dp, XoPrimary.copy(alpha = 0.25f), RoundedCornerShape(20.dp))
                        .clickable { play(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    AppleEmoji(emoji, size = 38.dp)
                    Spacer(Modifier.height(4.dp))
                    Text(names[idx], fontSize = 12.sp, color = XoTextSecondary)
                }
            }
        }
    }
}

@Composable
private fun MemoryGame(
    isArabic: Boolean,
    stats: GameStats,
    onFinish: (Int) -> Unit
) {
    val icons = listOf("🔥", "⚡", "🌙", "💎", "🎯", "🎲", "🚀", "🌟")
    var cards by remember { mutableStateOf((icons + icons).shuffled()) }
    var flipped by remember { mutableStateOf<List<Int>>(emptyList()) }
    var matched by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var moves by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun reset() {
        cards = (icons + icons).shuffled()
        flipped = emptyList()
        matched = emptySet()
        moves = 0
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (isArabic) "اختبار الذاكرة" else "Memory Test",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = XoPrimary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScorePill(if (isArabic) "الحركات" else "Moves", moves, XoPrimary, Modifier.weight(1f))
            ScorePill(if (isArabic) "أفضل رقم" else "Best", stats.memoryBestMoves, XoSuccess, Modifier.weight(1f))
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            items(cards.size) { idx ->
                val revealed = idx in flipped || idx in matched
                val rotation by animateFloatAsState(
                    targetValue = if (revealed) 180f else 0f,
                    animationSpec = tween(320),
                    label = "flip"
                )
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .graphicsLayer {
                            rotationY = rotation
                            cameraDistance = 12f * density
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (idx in matched) XoSuccess.copy(alpha = 0.22f) else XoSurface)
                        .border(
                            1.5.dp,
                            if (revealed) (if (idx in matched) XoSuccess else XoPrimary) else Color.White.copy(alpha = 0.08f),
                            RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            if (revealed || flipped.size == 2) return@clickable
                            val next = flipped + idx
                            flipped = next
                            if (next.size == 2) {
                                moves++
                                if (cards[next[0]] == cards[next[1]]) {
                                    val m = matched + next[0] + next[1]
                                    matched = m
                                    flipped = emptyList()
                                    if (m.size == cards.size) onFinish(moves)
                                } else {
                                    scope.launch {
                                        delay(550)
                                        flipped = emptyList()
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (rotation > 90f) {
                        Box(modifier = Modifier.graphicsLayer { rotationY = 180f }) {
                            AppleEmoji(cards[idx], size = 32.dp)
                        }
                    } else {
                        Text("?", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = XoTextSecondary)
                    }
                }
            }
        }

        Button(
            onClick = { reset() },
            colors = ButtonDefaults.buttonColors(containerColor = XoPrimary, contentColor = XoBackground),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isArabic) "إعادة الترتيب" else "Shuffle", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SettingsScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    stats: GameStats,
    onLanguageChanged: (String) -> Unit,
    onResetStats: () -> Unit,
    onUnlockSecretChat: () -> Unit
) {
    val context = LocalContext.current
    var alertsEnabled by remember { mutableStateOf(prefs.alertsEnabled) }
    var fgEnabled by remember { mutableStateOf(prefs.fgServiceEnabled) }
    var showPinDialog by remember { mutableStateOf(false) }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (isArabic) "الإعدادات" else "Settings",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = XoPrimary
        )

        // Language Card
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isArabic) "اللغة" else "Language", color = XoTextPrimary, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isArabic, onClick = { onLanguageChanged("ar") }, label = { Text("العربية") })
                    FilterChip(selected = !isArabic, onClick = { onLanguageChanged("en") }, label = { Text("English") })
                }
            }
        }

        // Game Alerts Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isArabic) "تنبيهات اللعبة" else "Game Alerts", color = XoPrimary, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isArabic) "تفعيل تنبيهات الخلفية" else "Background alerts", color = XoTextPrimary, modifier = Modifier.weight(1f))
                    Switch(
                        checked = alertsEnabled,
                        onCheckedChange = {
                            alertsEnabled = it
                            prefs.alertsEnabled = it
                            NotificationHelper.schedulePeriodicCheck(context)
                            if (!it && fgEnabled) {
                                fgEnabled = false
                                prefs.fgServiceEnabled = false
                                XoAlertService.stop(context)
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(if (isArabic) "تنبيهات فورية (خلفية)" else "Instant alerts (Foreground)", color = XoTextPrimary)
                        Text(
                            if (isArabic) "فحص سريع كل 12 ثانية" else "Fast check every 12 seconds",
                            color = XoTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = fgEnabled,
                        enabled = alertsEnabled,
                        onCheckedChange = {
                            fgEnabled = it
                            prefs.fgServiceEnabled = it
                            if (it) XoAlertService.start(context) else XoAlertService.stop(context)
                        }
                    )
                }
            }
        }

        // Clean RTL/LTR Aligned Statistics Card
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isArabic) "الإحصائيات" else "Statistics", color = XoPrimary, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onResetStats, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(if (isArabic) "تصفير" else "Reset", color = XoDanger, fontSize = 12.sp)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatGridBox(if (isArabic) "XO فوز" else "XO Wins", stats.xoWins.toString(), XoPrimary, Modifier.weight(1f))
                    StatGridBox(if (isArabic) "XO تعادل" else "XO Draws", stats.xoDraws.toString(), XoTextSecondary, Modifier.weight(1f))
                    StatGridBox(if (isArabic) "XO خسارة" else "XO Loss", stats.xoLosses.toString(), XoMagenta, Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatGridBox(if (isArabic) "حجر فوز" else "RPS Wins", stats.rpsWins.toString(), XoSuccess, Modifier.weight(1f))
                    StatGridBox(if (isArabic) "حجر خسارة" else "RPS Loss", stats.rpsLosses.toString(), XoDanger, Modifier.weight(1f))
                    StatGridBox(
                        if (isArabic) "أفضل ذاكرة" else "Best Mem",
                        if (stats.memoryBestMoves == 0) "-" else stats.memoryBestMoves.toString(),
                        XoSecondary,
                        Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // Secret Multi-Room Gate: double-tap "XO v5.0"
        Text(
            text = "XO v5.0",
            color = XoTextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable {
                    val now = System.currentTimeMillis()
                    if (now - lastTapTime < 450L) {
                        showPinDialog = true
                        lastTapTime = 0L
                    } else {
                        lastTapTime = now
                    }
                }
                .padding(vertical = 12.dp)
        )
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf("") }
        val lockRem = prefs.getPinLockRemainingMs()

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = XoSurface,
            title = { Text("XO", color = XoTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 12) pinInput = it },
                        label = { Text(if (isArabic) "أدخل الرمز (4 أرقام أو أكثر)" else "Enter PIN (4+ digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        enabled = lockRem == 0L
                    )
                    if (lockRem > 0L) {
                        Text(
                            if (isArabic) "مقفل مؤقتاً (${lockRem / 1000} ث)" else "Locked (${lockRem / 1000}s)",
                            color = XoDanger,
                            fontSize = 12.sp
                        )
                    } else if (errorMsg.isNotEmpty()) {
                        Text(errorMsg, color = XoDanger, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (prefs.unlockRoomWithPin(pinInput)) {
                        showPinDialog = false
                        onUnlockSecretChat()
                    } else {
                        pinInput = ""
                        errorMsg = if (isArabic) "أدخل 4 أرقام على الأقل" else "Enter at least 4 digits"
                    }
                }) {
                    Text(if (isArabic) "دخول" else "Open", color = XoPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text(if (isArabic) "إلغاء" else "Cancel", color = XoTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun GlassCard(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(XoSurface.copy(alpha = 0.85f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun StatGridBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(XoBackground.copy(alpha = 0.7f))
            .border(1.dp, color.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        Text(label, fontSize = 11.sp, color = XoTextSecondary, maxLines = 1, textAlign = TextAlign.Center)
    }
}
