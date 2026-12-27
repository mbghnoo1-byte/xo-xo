package com.xo.app.ui.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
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

    Scaffold(
        containerColor = XoBackground,
        bottomBar = {
            NavigationBar(containerColor = XoSurface) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.GridView, contentDescription = null) },
                    label = { Text("XO") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.SportsEsports, contentDescription = null) },
                    label = { Text(if (isArabic) "حجر ورقة" else "RPS") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Default.Psychology, contentDescription = null) },
                    label = { Text(if (isArabic) "الذاكرة" else "Memory") }
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(if (isArabic) "الإعدادات" else "Settings") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(XoBackground)
        ) {
            when (tab) {
                0 -> XoBoardGame(
                    isArabic = isArabic,
                    stats = stats,
                    onResult = { res ->
                        prefs.recordXoResult(res)
                        refreshStats()
                    }
                )
                1 -> RpsGame(
                    isArabic = isArabic,
                    stats = stats,
                    onResult = { res ->
                        prefs.recordRpsResult(res)
                        refreshStats()
                    }
                )
                2 -> MemoryGame(
                    isArabic = isArabic,
                    stats = stats,
                    onFinish = { moves ->
                        prefs.recordMemoryMoves(moves)
                        refreshStats()
                    }
                )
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
    if (level == 0) return empties.random() // Easy
    if (level == 1) {
        // Medium: try to win, else block, else random
        for (sym in listOf("O", "X")) {
            for (i in empties) {
                val copy = board.toMutableList()
                copy[i] = sym
                if (checkWinner(copy).first == sym) return i
            }
        }
        return empties.random()
    }
    // Hard: Minimax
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
    var vsAi by remember { mutableStateOf(true) }
    var aiLevel by remember { mutableIntStateOf(2) } // 0 easy, 1 medium, 2 hard (minimax)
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
        if (vsAi && turn == "O") {
            scope.launch {
                delay(280)
                val aiIdx = pickAiMove(board, aiLevel)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "XO",
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            color = XoPrimary
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = vsAi,
                onClick = { vsAi = true; reset() },
                label = { Text(if (isArabic) "ضد الذكاء" else "vs AI") }
            )
            FilterChip(
                selected = !vsAi,
                onClick = { vsAi = false; reset() },
                label = { Text(if (isArabic) "لاعبين" else "2 Players") }
            )
        }

        if (vsAi) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val labels = if (isArabic) listOf("سهل", "متوسط", "صعب") else listOf("Easy", "Medium", "Hard")
                labels.forEachIndexed { i, lbl ->
                    FilterChip(
                        selected = aiLevel == i,
                        onClick = { aiLevel = i; reset() },
                        label = { Text(lbl) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(XoSurface)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatBadge(if (isArabic) "فوز" else "Wins", stats.xoWins, XoSuccess)
            StatBadge(if (isArabic) "تعادل" else "Draws", stats.xoDraws, XoTextSecondary)
            StatBadge(if (isArabic) "خسارة" else "Losses", stats.xoLosses, XoDanger)
        }

        val statusText = when (winner) {
            "X" -> if (isArabic) "فاز X!" else "X Wins!"
            "O" -> if (isArabic) "فاز O!" else "O Wins!"
            "D" -> if (isArabic) "تعادل!" else "Draw!"
            else -> if (isArabic) "الدور: $turn" else "Turn: $turn"
        }
        Text(statusText, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = XoTextPrimary)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (r in 0..2) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (c in 0..2) {
                        val idx = r * 3 + c
                        val isWinCell = idx in winLine
                        val bg by animateColorAsState(
                            if (isWinCell) XoPrimary.copy(alpha = 0.25f) else XoSurface,
                            label = "cell"
                        )
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(bg)
                                .border(
                                    width = if (isWinCell) 2.dp else 1.dp,
                                    color = if (isWinCell) XoPrimary else XoSurfaceVariant,
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable { play(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = board[idx],
                                fontSize = 42.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (board[idx] == "X") XoPrimary else XoDanger
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = { reset() },
            colors = ButtonDefaults.buttonColors(containerColor = XoPrimary, contentColor = XoBackground),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isArabic) "جولة جديدة" else "New Round", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatBadge(label: String, value: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, fontSize = 12.sp, color = XoTextSecondary)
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
            "win" -> if (isArabic) "فزت!" else "You Won!"
            "loss" -> if (isArabic) "خسرت!" else "You Lost!"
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(XoSurface)
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatBadge(if (isArabic) "فوز" else "Wins", stats.rpsWins, XoSuccess)
            StatBadge(if (isArabic) "تعادل" else "Draws", stats.rpsDraws, XoTextSecondary)
            StatBadge(if (isArabic) "خسارة" else "Losses", stats.rpsLosses, XoDanger)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (isArabic) "أنت" else "You", color = XoTextSecondary)
                Text(playerPick?.let { choices[it] } ?: "❓", fontSize = 52.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("VS", color = XoSecondary, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (isArabic) "الذكاء" else "AI", color = XoTextSecondary)
                Text(aiPick?.let { choices[it] } ?: "❓", fontSize = 52.sp)
            }
        }

        Text(message, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = XoTextPrimary)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            choices.forEachIndexed { idx, emoji ->
                Column(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(XoSurface)
                        .border(1.dp, XoSurfaceVariant, RoundedCornerShape(18.dp))
                        .clickable { play(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(emoji, fontSize = 32.sp)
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
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(
                if (isArabic) "الحركات: $moves" else "Moves: $moves",
                color = XoTextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (isArabic) "أفضل رقم: ${if (stats.memoryBestMoves == 0) "-" else stats.memoryBestMoves}"
                else "Best: ${if (stats.memoryBestMoves == 0) "-" else stats.memoryBestMoves}",
                color = XoSuccess,
                fontWeight = FontWeight.Bold
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            items(cards.size) { idx ->
                val revealed = idx in flipped || idx in matched
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (idx in matched) XoSuccess.copy(alpha = 0.2f) else XoSurface)
                        .border(1.dp, if (revealed) XoPrimary else XoSurfaceVariant, RoundedCornerShape(14.dp))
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
                    Text(if (revealed) cards[idx] else "?", fontSize = 26.sp)
                }
            }
        }

        Button(
            onClick = { reset() },
            colors = ButtonDefaults.buttonColors(containerColor = XoPrimary, contentColor = XoBackground),
            shape = RoundedCornerShape(14.dp)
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
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            if (isArabic) "الإعدادات" else "Settings",
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = XoPrimary
        )

        Card(colors = CardDefaults.cardColors(containerColor = XoSurface), shape = RoundedCornerShape(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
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

        Card(colors = CardDefaults.cardColors(containerColor = XoSurface), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (isArabic) "تنبيهات اللعبة" else "Game Alerts",
                    color = XoPrimary,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "تفعيل تنبيهات الخلفية" else "Background alerts",
                        color = XoTextPrimary
                    )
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (isArabic) "تنبيهات فورية (خدمة خلفية)" else "Instant alerts (Foreground)",
                            color = XoTextPrimary
                        )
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

        Card(colors = CardDefaults.cardColors(containerColor = XoSurface), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isArabic) "الإحصائيات" else "Statistics", color = XoPrimary, fontWeight = FontWeight.Bold)
                Text(
                    "XO: ${stats.xoWins}W / ${stats.xoDraws}D / ${stats.xoLosses}L  •  RPS: ${stats.rpsWins}W / ${stats.rpsLosses}L",
                    color = XoTextSecondary,
                    fontSize = 13.sp
                )
                TextButton(onClick = onResetStats) {
                    Text(if (isArabic) "تصفير الإحصائيات" else "Reset Stats", color = XoDanger)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Secret gate: double-tap "XO v5.0"
        Text(
            text = "XO v5.0",
            color = XoTextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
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
                        onValueChange = { if (it.length <= 8) pinInput = it },
                        label = { Text(if (isArabic) "أدخل الرمز" else "Enter PIN") },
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
                    if (prefs.verifyPin(pinInput)) {
                        showPinDialog = false
                        onUnlockSecretChat()
                    } else {
                        pinInput = ""
                        errorMsg = if (isArabic) "رمز غير صحيح" else "Invalid PIN"
                    }
                }) {
                    Text(if (isArabic) "دخول" else "Unlock", color = XoPrimary)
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
