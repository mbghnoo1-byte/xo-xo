package com.xo.app.ui.games

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.exyte.animatednavbar.AnimatedNavigationBar
import com.exyte.animatednavbar.animation.balltrajectory.Parabolic
import com.exyte.animatednavbar.animation.indendshape.Height
import com.exyte.animatednavbar.animation.indendshape.ShapeCornerRadius
import com.exyte.animatednavbar.utils.noRippleClickable
import com.xo.app.data.GameStats
import com.xo.app.data.PreferencesStore
import com.xo.app.notifications.NotificationHelper
import com.xo.app.notifications.XoAlertService
import com.xo.app.ui.components.AppleEmoji
import com.xo.app.ui.theme.*
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GamesHomeScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    onLanguageChanged: (String) -> Unit,
    onUnlockSecretChat: () -> Unit,
    onUnlockAdminPanel: () -> Unit = {}
) {
    var tab by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf(prefs.getGameStats()) }
    val hazeState = remember { HazeState() }
    val haptic = LocalHapticFeedback.current

    fun refreshStats() {
        stats = prefs.getGameStats()
    }

    val navItems = remember(isArabic) {
        listOf(
            Icons.Rounded.SportsEsports to (if (isArabic) "الألعاب" else "Games"),
            Icons.Rounded.Settings to (if (isArabic) "الإعدادات" else "Settings")
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(XoBackground, XoBackgroundEnd)))
    ) {
        // Subtle ambient neon orbs in background so Haze glassmorphism has depth
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .haze(state = hazeState)
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(XoPrimary.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.18f, size.height * 0.16f),
                    radius = size.width * 0.55f
                ),
                center = Offset(size.width * 0.18f, size.height * 0.16f),
                radius = size.width * 0.55f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(XoMagenta.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.78f),
                    radius = size.width * 0.55f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.78f),
                radius = size.width * 0.55f
            )
        }

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = DesignTokens.SpaceLg, vertical = DesignTokens.SpaceSm)
                ) {
                    AnimatedNavigationBar(
                        selectedIndex = tab,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, RoundedCornerShape(26.dp)),
                        cornerRadius = ShapeCornerRadius(
                            topLeft = 26f,
                            topRight = 26f,
                            bottomRight = 26f,
                            bottomLeft = 26f
                        ),
                        ballAnimation = Parabolic(tween(320, easing = FastOutSlowInEasing)),
                        indentAnimation = Height(tween(320, easing = FastOutSlowInEasing)),
                        barColor = XoSurface.copy(alpha = 0.90f),
                        ballColor = XoPrimary
                    ) {
                        navItems.forEachIndexed { idx, (icon, label) ->
                            val selected = tab == idx
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .noRippleClickable {
                                        if (tab != idx) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            tab = idx
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = label,
                                    tint = if (selected) XoPrimary else XoTextSecondary,
                                    modifier = Modifier.size(if (selected) 23.dp else 21.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = label,
                                    color = if (selected) XoPrimary else XoTextSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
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
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        val direction = if (targetState > initialState) 1 else -1
                        (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                            slideInHorizontally(
                                initialOffsetX = { it / 8 * direction },
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )) togetherWith
                            (fadeOut(tween(180)) +
                                slideOutHorizontally(
                                    targetOffsetX = { -it / 8 * direction },
                                    animationSpec = tween(180)
                                ))
                    },
                    label = "tabTransition"
                ) { currentTab ->
                    when (currentTab) {
                        0 -> ArcadeHubScreen(
                            prefs = prefs,
                            isArabic = isArabic,
                            stats = stats,
                            hazeState = hazeState,
                            onStatsChanged = { refreshStats() }
                        )
                        else -> SettingsScreen(
                            prefs = prefs,
                            isArabic = isArabic,
                            stats = stats,
                            hazeState = hazeState,
                            onLanguageChanged = onLanguageChanged,
                            onResetStats = {
                                prefs.resetGameStats()
                                refreshStats()
                            },
                            onUnlockSecretChat = onUnlockSecretChat,
                            onUnlockAdminPanel = onUnlockAdminPanel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArcadeHubScreen(
    prefs: PreferencesStore,
    isArabic: Boolean,
    stats: GameStats,
    hazeState: HazeState,
    onStatsChanged: () -> Unit
) {
    var selectedGame by remember { mutableStateOf<String?>(null) }

    when (selectedGame) {
        "xo" -> {
            ArcadeSubGameHost(
                title = "XO",
                onBack = { selectedGame = null }
            ) {
                XoBoardGame(isArabic, stats, hazeState) { res ->
                    prefs.recordXoResult(res)
                    onStatsChanged()
                }
            }
            return
        }
        "rps" -> {
            ArcadeSubGameHost(
                title = if (isArabic) "حجر ورقة مقص" else "Rock Paper Scissors",
                onBack = { selectedGame = null }
            ) {
                RpsGame(isArabic, stats, hazeState) { res ->
                    prefs.recordRpsResult(res)
                    onStatsChanged()
                }
            }
            return
        }
        "memory" -> {
            ArcadeSubGameHost(
                title = if (isArabic) "الذاكرة" else "Memory",
                onBack = { selectedGame = null }
            ) {
                MemoryGame(isArabic, stats, hazeState) { moves ->
                    prefs.recordMemoryMoves(moves)
                    onStatsChanged()
                }
            }
            return
        }
        "sound_jump" -> {
            SoundJumpGameScreen(
                prefs = prefs,
                isArabic = isArabic,
                onStatsChanged = onStatsChanged,
                onBack = { selectedGame = null }
            )
            return
        }
        "2048" -> {
            Game2048Screen(
                prefs = prefs,
                isArabic = isArabic,
                onStatsChanged = onStatsChanged,
                onBack = { selectedGame = null }
            )
            return
        }
        "snake" -> {
            SnakeGameScreen(
                prefs = prefs,
                isArabic = isArabic,
                onStatsChanged = onStatsChanged,
                onBack = { selectedGame = null }
            )
            return
        }
        "minesweeper" -> {
            MinesweeperGameScreen(
                prefs = prefs,
                isArabic = isArabic,
                onStatsChanged = onStatsChanged,
                onBack = { selectedGame = null }
            )
            return
        }
        "tetris" -> {
            TetrisGameScreen(
                prefs = prefs,
                isArabic = isArabic,
                onStatsChanged = onStatsChanged,
                onBack = { selectedGame = null }
            )
            return
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = DesignTokens.SpaceLg, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.SpaceMd)
    ) {
        Text(
            text = if (isArabic) "صالة الألعاب" else "Arcade Games",
            color = XoTextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            text = if (isArabic) "ألعاب نيون سريعة وممتعة" else "Fast neon mini-games",
            color = XoTextSecondary,
            fontSize = 13.sp
        )

        ArcadeGameCard(
            title = "XO",
            subtitle = if (isArabic) "فوز: ${stats.xoWins} • تعادل: ${stats.xoDraws} • خسارة: ${stats.xoLosses}" else "W: ${stats.xoWins} • D: ${stats.xoDraws} • L: ${stats.xoLosses}",
            icon = Icons.Rounded.GridView,
            accent = XoPrimary,
            hazeState = hazeState,
            onClick = { selectedGame = "xo" }
        )

        ArcadeGameCard(
            title = if (isArabic) "حجر ورقة مقص" else "Rock Paper Scissors",
            subtitle = if (isArabic) "فوز: ${stats.rpsWins} • خسارة: ${stats.rpsLosses}" else "Wins: ${stats.rpsWins} • Losses: ${stats.rpsLosses}",
            icon = Icons.Rounded.SportsEsports,
            accent = XoSuccess,
            hazeState = hazeState,
            onClick = { selectedGame = "rps" }
        )

        ArcadeGameCard(
            title = if (isArabic) "الذاكرة" else "Memory",
            subtitle = if (isArabic) "أفضل عدد حركات: ${if (stats.memoryBestMoves == 0) "-" else stats.memoryBestMoves}" else "Best moves: ${if (stats.memoryBestMoves == 0) "-" else stats.memoryBestMoves}",
            icon = Icons.Rounded.Psychology,
            accent = XoSecondary,
            hazeState = hazeState,
            onClick = { selectedGame = "memory" }
        )

        ArcadeGameCard(
            title = if (isArabic) "طائر الصوت" else "Sound Jump",
            subtitle = if (isArabic) "اقفز بصوتك عبر المايكروفون • الأفضل: ${stats.soundJumpBest}" else "Jump with your voice • Best: ${stats.soundJumpBest}",
            icon = Icons.Rounded.Mic,
            accent = XoPrimary,
            hazeState = hazeState,
            onClick = { selectedGame = "sound_jump" }
        )

        ArcadeGameCard(
            title = "2048",
            subtitle = if (isArabic) "ادمج الأرقام للوصول إلى 2048 • الأفضل: ${stats.best2048}" else "Merge tiles to 2048 • Best: ${stats.best2048}",
            icon = Icons.Rounded.Grid4x4,
            accent = Color(0xFFFBBF24),
            hazeState = hazeState,
            onClick = { selectedGame = "2048" }
        )

        ArcadeGameCard(
            title = if (isArabic) "الثعبان النيون" else "Neon Snake",
            subtitle = if (isArabic) "اجمع النقاط وتجنب الجدران • الأفضل: ${stats.snakeHighScore}" else "Collect orbs & avoid walls • Best: ${stats.snakeHighScore}",
            icon = Icons.Rounded.Timeline,
            accent = Color(0xFF34D399),
            hazeState = hazeState,
            onClick = { selectedGame = "snake" }
        )

        ArcadeGameCard(
            title = if (isArabic) "كاسحة الألغام" else "Minesweeper",
            subtitle = if (isArabic) "اكشف المربعات الآمنة • الفوز: ${stats.minesweeperWins}" else "Uncover safe tiles • Wins: ${stats.minesweeperWins}",
            icon = Icons.Rounded.Flag,
            accent = XoMagenta,
            hazeState = hazeState,
            onClick = { selectedGame = "minesweeper" }
        )

        ArcadeGameCard(
            title = "Tetris",
            subtitle = if (isArabic) "رتّب القطع وامسح الصفوف • الأفضل: ${stats.tetrisBestScore}" else "Stack blocks & clear lines • Best: ${stats.tetrisBestScore}",
            icon = Icons.Rounded.Extension,
            accent = Color(0xFF818CF8),
            hazeState = hazeState,
            onClick = { selectedGame = "tetris" }
        )
    }
}

@Composable
private fun ArcadeSubGameHost(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = DesignTokens.SpaceLg, vertical = DesignTokens.SpaceSm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignTokens.SpaceSm)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(XoSurface)
                    .border(DesignTokens.SubtleBorderWidth, DesignTokens.SubtleBorderColor, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = rememberRipple(bounded = true)
                    ) { onBack() },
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
                text = title,
                color = XoPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun ArcadeGameCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    hazeState: HazeState,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .hazeChild(
                state = hazeState,
                style = HazeStyle(tint = XoSurface.copy(alpha = 0.78f), blurRadius = 18.dp)
            )
            .background(XoSurface.copy(alpha = 0.75f))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(28.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = XoTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = XoTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    hazeState: HazeState,
    onResult: (String) -> Unit
) {
    var board by remember { mutableStateOf(List(9) { "" }) }
    var turn by remember { mutableStateOf("X") }
    var mode by remember { mutableIntStateOf(2) } // 0 easy, 1 medium, 2 hard, 3 2P
    var winner by remember { mutableStateOf<String?>(null) }
    var winLine by remember { mutableStateOf<List<Int>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    fun reset() {
        board = List(9) { "" }
        turn = "X"
        winner = null
        winLine = emptyList()
    }

    fun play(index: Int) {
        if (winner != null || board[index].isNotEmpty()) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val next = board.toMutableList()
        next[index] = turn
        board = next
        val (w, line) = checkWinner(next)
        if (w != null) {
            winner = w
            winLine = line
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
        animationSpec = tween(420, easing = FastOutSlowInEasing),
        label = "winline"
    )

    val winPulse by rememberInfiniteTransition(label = "winPulse").animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "winPulseVal"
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("X", fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = XoPrimary)
            Text("O", fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = XoMagenta)
        }

        // Glassmorphic Segmented Control
        val modeLabels = if (isArabic) listOf("سهل", "متوسط", "صعب", "لاعبين") else listOf("Easy", "Med", "Hard", "2P")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .hazeChild(
                    state = hazeState,
                    style = HazeStyle(tint = XoSurface.copy(alpha = 0.72f), blurRadius = 18.dp)
                )
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            modeLabels.forEachIndexed { idx, lbl ->
                val active = mode == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (active) Brush.horizontalGradient(listOf(XoPrimary.copy(0.32f), XoMagenta.copy(0.32f)))
                            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clip(RoundedCornerShape(14.dp))
                .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            mode = idx
                            reset()
                        }
                        .padding(vertical = 9.dp),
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

        // Glassmorphic Capsule Score Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScorePill(if (isArabic) "فوز" else "Wins", stats.xoWins, XoPrimary, hazeState, Modifier.weight(1f))
            ScorePill(if (isArabic) "تعادل" else "Draws", stats.xoDraws, XoTextSecondary, hazeState, Modifier.weight(1f))
            ScorePill(if (isArabic) "خسارة" else "Losses", stats.xoLosses, XoMagenta, hazeState, Modifier.weight(1f))
        }

        val statusText = when (winner) {
            "X" -> if (isArabic) "فاز X!" else "X Wins!"
            "O" -> if (isArabic) "فاز O!" else "O Wins!"
            "D" -> if (isArabic) "تعادل!" else "Draw!"
            else -> if (isArabic) "الدور الآن: $turn" else "Turn: $turn"
        }
        val statusColor by animateColorAsState(
            targetValue = when (winner) {
                "X" -> XoPrimary
                "O" -> XoMagenta
                else -> if (turn == "X") XoPrimary else XoMagenta
            },
            label = "statusColor"
        )
        Text(statusText, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = statusColor)

        // Glowing 3x3 Neon Board with animated X/O & Win Line
        Box(
            modifier = Modifier
                .size(296.dp)
                .clip(RoundedCornerShape(26.dp))
                .hazeChild(
                    state = hazeState,
                    style = HazeStyle(tint = XoSurface.copy(alpha = 0.72f), blurRadius = 22.dp)
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(XoPrimary.copy(0.55f), XoMagenta.copy(0.55f))),
                    shape = RoundedCornerShape(26.dp)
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
                                targetValue = when {
                                    isWinCell -> winPulse
                                    sym.isNotEmpty() -> 1f
                                    else -> 0.96f
                                },
                                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                                label = "symScale"
                            )
                            val borderColor = when {
                                isWinCell && sym == "X" -> XoPrimary
                                isWinCell && sym == "O" -> XoMagenta
                                sym == "X" -> XoPrimary.copy(alpha = 0.45f)
                                sym == "O" -> XoMagenta.copy(alpha = 0.45f)
                                else -> Color.White.copy(alpha = 0.08f)
                            }
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .scale(scale)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        when {
                                            isWinCell && sym == "X" -> XoPrimary.copy(alpha = 0.16f)
                                            isWinCell && sym == "O" -> XoMagenta.copy(alpha = 0.16f)
                                            else -> XoBackground.copy(alpha = 0.85f)
                                        }
                                    )
                                    .border(if (isWinCell) 2.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { play(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = sym,
                                    transitionSpec = {
                                        (scaleIn(initialScale = 0.4f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith fadeOut()
                                    },
                                    label = "cellMark"
                                ) { s ->
                                    if (s.isNotEmpty()) {
                                        NeonXoGlyph(symbol = s, modifier = Modifier.size(44.dp))
                                    }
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
                    drawLine(lineColor.copy(alpha = 0.42f), start, currentEnd, strokeWidth = 24f, cap = StrokeCap.Round)
                    drawLine(Color.White, start, currentEnd, strokeWidth = 7f, cap = StrokeCap.Round)
                }
            }
        }

        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                reset()
            },
            colors = ButtonDefaults.buttonColors(containerColor = XoPrimary, contentColor = XoBackground),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isArabic) "جولة جديدة" else "New Round", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NeonXoGlyph(symbol: String, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pad = size.minDimension * 0.16f
        val glowStroke = 14f
        val coreStroke = 6.5f
        if (symbol == "X") {
            val tl = Offset(pad, pad)
            val br = Offset(size.width - pad, size.height - pad)
            val tr = Offset(size.width - pad, pad)
            val bl = Offset(pad, size.height - pad)
            drawLine(XoPrimary.copy(alpha = 0.35f), tl, br, strokeWidth = glowStroke, cap = StrokeCap.Round)
            drawLine(XoPrimary.copy(alpha = 0.35f), tr, bl, strokeWidth = glowStroke, cap = StrokeCap.Round)
            drawLine(XoPrimary, tl, br, strokeWidth = coreStroke, cap = StrokeCap.Round)
            drawLine(XoPrimary, tr, bl, strokeWidth = coreStroke, cap = StrokeCap.Round)
        } else {
            val radius = (size.minDimension - pad * 2f) / 2f
            drawCircle(
                color = XoMagenta.copy(alpha = 0.35f),
                radius = radius,
                style = Stroke(width = glowStroke)
            )
            drawCircle(
                color = XoMagenta,
                radius = radius,
                style = Stroke(width = coreStroke)
            )
        }
    }
}

@Composable
private fun ScorePill(
    label: String,
    value: Int,
    color: Color,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .hazeChild(
                state = hazeState,
                style = HazeStyle(tint = XoSurface.copy(alpha = 0.72f), blurRadius = 16.dp)
            )
            .border(1.dp, color.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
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
    hazeState: HazeState,
    onResult: (String) -> Unit
) {
    val choices = listOf("✊", "✋", "✌️")
    val names = if (isArabic) listOf("حجر", "ورقة", "مقص") else listOf("Rock", "Paper", "Scissors")
    var playerPick by remember { mutableStateOf<Int?>(null) }
    var aiPick by remember { mutableStateOf<Int?>(null) }
    var roundTick by remember { mutableIntStateOf(0) }
    var lastOutcome by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf(if (isArabic) "اختر حركتك" else "Pick your move") }
    val haptic = LocalHapticFeedback.current

    fun play(p: Int) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val a = (0..2).random()
        playerPick = p
        aiPick = a
        roundTick++
        val res = when {
            p == a -> "draw"
            (p == 0 && a == 2) || (p == 1 && a == 0) || (p == 2 && a == 1) -> "win"
            else -> "loss"
        }
        lastOutcome = res
        onResult(res)
        message = when (res) {
            "win" -> if (isArabic) "فزت بالجولة!" else "You Won!"
            "loss" -> if (isArabic) "خسرت الجولة!" else "You Lost!"
            else -> if (isArabic) "تعادل!" else "Draw!"
        }
    }

    val arenaBorder by animateColorAsState(
        targetValue = when (lastOutcome) {
            "win" -> XoSuccess.copy(alpha = 0.6f)
            "loss" -> XoMagenta.copy(alpha = 0.6f)
            "draw" -> XoPrimary.copy(alpha = 0.5f)
            else -> Color.White.copy(alpha = 0.10f)
        },
        label = "arenaBorder"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
            ScorePill(if (isArabic) "فوز" else "Wins", stats.rpsWins, XoSuccess, hazeState, Modifier.weight(1f))
            ScorePill(if (isArabic) "تعادل" else "Draws", stats.rpsDraws, XoTextSecondary, hazeState, Modifier.weight(1f))
            ScorePill(if (isArabic) "خسارة" else "Losses", stats.rpsLosses, XoMagenta, hazeState, Modifier.weight(1f))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .hazeChild(
                    state = hazeState,
                    style = HazeStyle(tint = XoSurface.copy(alpha = 0.72f), blurRadius = 20.dp)
                )
                .border(1.5.dp, arenaBorder, RoundedCornerShape(24.dp))
                .padding(vertical = 26.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isArabic) "أنت" else "You", color = XoPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                AnimatedContent(
                    targetState = roundTick to playerPick,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.5f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith fadeOut()
                    },
                    label = "playerMove"
                ) { (_, pick) ->
                    if (pick != null) AppleEmoji(choices[pick], size = 58.dp)
                    else Text("?", fontSize = 42.sp, color = XoTextSecondary)
                }
            }
            Text("VS", color = XoMagenta, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (isArabic) "الذكاء" else "AI", color = XoMagenta, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                AnimatedContent(
                    targetState = roundTick to aiPick,
                    transitionSpec = {
                        (scaleIn(initialScale = 0.5f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith fadeOut()
                    },
                    label = "aiMove"
                ) { (_, pick) ->
                    if (pick != null) AppleEmoji(choices[pick], size = 58.dp)
                    else Text("?", fontSize = 42.sp, color = XoTextSecondary)
                }
            }
        }

        Text(message, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = XoTextPrimary)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            choices.forEachIndexed { idx, emoji ->
                val selected = playerPick == idx
                Column(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .hazeChild(
                            state = hazeState,
                            style = HazeStyle(tint = XoSurface.copy(alpha = 0.78f), blurRadius = 16.dp)
                        )
                        .border(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) XoPrimary else XoPrimary.copy(alpha = 0.25f),
                            RoundedCornerShape(22.dp)
                        )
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
    hazeState: HazeState,
    onFinish: (Int) -> Unit
) {
    val icons = listOf("🔥", "⚡", "🌙", "💎", "🎯", "🎲", "🚀", "🌟")
    var cards by remember { mutableStateOf((icons + icons).shuffled()) }
    var flipped by remember { mutableStateOf<List<Int>>(emptyList()) }
    var matched by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var moves by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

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
            ScorePill(if (isArabic) "الحركات" else "Moves", moves, XoPrimary, hazeState, Modifier.weight(1f))
            ScorePill(if (isArabic) "أفضل رقم" else "Best", stats.memoryBestMoves, XoSuccess, hazeState, Modifier.weight(1f))
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            items(cards.size) { idx ->
                val isMatched = idx in matched
                val revealed = idx in flipped || isMatched
                val rotation by animateFloatAsState(
                    targetValue = if (revealed) 180f else 0f,
                    animationSpec = tween(380, easing = FastOutSlowInEasing),
                    label = "flip"
                )
                val matchScale by animateFloatAsState(
                    targetValue = if (isMatched) 1.03f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    label = "matchScale"
                )
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .scale(matchScale)
                        .graphicsLayer {
                            rotationY = rotation
                            cameraDistance = 12f * density
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            when {
                                isMatched -> XoSuccess.copy(alpha = 0.22f)
                                rotation > 90f -> XoPrimary.copy(alpha = 0.14f)
                                else -> XoSurface.copy(alpha = 0.85f)
                            }
                        )
                        .border(
                            1.5.dp,
                            when {
                                isMatched -> XoSuccess
                                revealed -> XoPrimary
                                else -> Color.White.copy(alpha = 0.10f)
                            },
                            RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            if (revealed || flipped.size == 2) return@clickable
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = flipped + idx
                            flipped = next
                            if (next.size == 2) {
                                moves++
                                if (cards[next[0]] == cards[next[1]]) {
                                    val m = matched + next[0] + next[1]
                                    matched = m
                                    flipped = emptyList()
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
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
                            AppleEmoji(cards[idx], size = 34.dp)
                        }
                    } else {
                        Text("?", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = XoTextSecondary.copy(alpha = 0.7f))
                    }
                }
            }
        }

        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                reset()
            },
            colors = ButtonDefaults.buttonColors(containerColor = XoPrimary, contentColor = XoBackground),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null)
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
    hazeState: HazeState,
    onLanguageChanged: (String) -> Unit,
    onResetStats: () -> Unit,
    onUnlockSecretChat: () -> Unit,
    onUnlockAdminPanel: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var alertsEnabled by remember { mutableStateOf(prefs.alertsEnabled) }
    var fgEnabled by remember { mutableStateOf(prefs.fgServiceEnabled) }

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
        GlassCard(hazeState = hazeState) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Translate, contentDescription = null, tint = XoPrimary, modifier = Modifier.size(20.dp))
                    Text(if (isArabic) "اللغة" else "Language", color = XoTextPrimary, fontWeight = FontWeight.SemiBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isArabic,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onLanguageChanged("ar")
                        },
                        label = { Text("العربية") }
                    )
                    FilterChip(
                        selected = !isArabic,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onLanguageChanged("en")
                        },
                        label = { Text("English") }
                    )
                }
            }
        }

        // Game Alerts Card
        GlassCard(hazeState = hazeState) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Notifications, contentDescription = null, tint = XoPrimary, modifier = Modifier.size(20.dp))
                    Text(if (isArabic) "تنبيهات اللعبة" else "Game Alerts", color = XoPrimary, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isArabic) "تفعيل تنبيهات الخلفية" else "Background alerts",
                        color = XoTextPrimary,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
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

        // 100% RTL/LTR Consistent Statistics Card
        GlassCard(hazeState = hazeState) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isArabic) "الإحصائيات" else "Statistics",
                        color = XoPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(XoDanger.copy(alpha = 0.14f))
                            .border(1.dp, XoDanger.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onResetStats()
                            }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isArabic) "تصفير" else "Reset",
                            color = XoDanger,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatGridBox(if (isArabic) "فوز XO" else "XO Wins", stats.xoWins.toString(), XoPrimary, Modifier.weight(1f).fillMaxHeight())
                    StatGridBox(if (isArabic) "تعادل XO" else "XO Draws", stats.xoDraws.toString(), XoTextSecondary, Modifier.weight(1f).fillMaxHeight())
                    StatGridBox(if (isArabic) "خسارة XO" else "XO Loss", stats.xoLosses.toString(), XoMagenta, Modifier.weight(1f).fillMaxHeight())
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatGridBox(if (isArabic) "فوز حجر" else "RPS Wins", stats.rpsWins.toString(), XoSuccess, Modifier.weight(1f).fillMaxHeight())
                    StatGridBox(if (isArabic) "خسارة حجر" else "RPS Loss", stats.rpsLosses.toString(), XoDanger, Modifier.weight(1f).fillMaxHeight())
                    StatGridBox(
                        if (isArabic) "أفضل ذاكرة" else "Best Mem",
                        if (stats.memoryBestMoves == 0) "-" else stats.memoryBestMoves.toString(),
                        XoSecondary,
                        Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatGridBox("Tetris", stats.tetrisBestScore.toString(), XoSecondary, Modifier.weight(1f).fillMaxHeight())
                    StatGridBox("2048", stats.best2048.toString(), Color(0xFFFBBF24), Modifier.weight(1f).fillMaxHeight())
                    StatGridBox(if (isArabic) "الثعبان" else "Snake", stats.snakeHighScore.toString(), XoSuccess, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        // Secret Multi-Room Gate: 5 consecutive taps on "XO v5.0" within 3 seconds (no hint)
        var tapCount by remember { mutableStateOf(0) }
        var firstTapWindowMs by remember { mutableStateOf(0L) }
        Text(
            text = "XO v5.0",
            color = XoTextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    indication = null,
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                ) {
                    val now = System.currentTimeMillis()
                    if (firstTapWindowMs == 0L || now - firstTapWindowMs > 3000L) {
                        firstTapWindowMs = now
                        tapCount = 1
                    } else {
                        tapCount += 1
                    }
                    if (tapCount >= 5) {
                        tapCount = 0
                        firstTapWindowMs = 0L
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onUnlockSecretChat()
                    }
                }
                .padding(vertical = 12.dp)
        )
    }
}

@Composable
private fun GlassCard(hazeState: HazeState, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .hazeChild(
                state = hazeState,
                style = HazeStyle(tint = XoSurface.copy(alpha = 0.74f), blurRadius = 18.dp)
            )
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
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
            .background(XoBackground.copy(alpha = 0.75f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = color, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = XoTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
