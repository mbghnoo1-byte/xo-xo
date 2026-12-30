package com.xo.app.data

import android.content.Context
import com.xo.app.crypto.BondCrypto
import java.util.UUID

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("xo_native_prefs", Context.MODE_PRIVATE)

    companion object {
        const val DEFAULT_PIN = "1201"
        private const val MAX_ATTEMPTS = 5
        private const val LOCK_DURATION_MS = 60_000L
        private const val AUTH_LOCK_DURATION_MS = 30_000L
    }

    var loggedInUsername: String
        get() = prefs.getString("logged_in_username", "") ?: ""
        set(value) = prefs.edit().putString("logged_in_username", value.trim().lowercase()).apply()

    var isStealthAdminMode: Boolean
        get() = prefs.getBoolean("stealth_admin_mode", false)
        set(value) = prefs.edit().putBoolean("stealth_admin_mode", value).apply()

    fun getAuthLockRemainingMs(): Long {
        val lockUntil = prefs.getLong("auth_lock_until", 0L)
        val rem = lockUntil - System.currentTimeMillis()
        return if (rem > 0L) rem else 0L
    }

    fun recordAuthFailure(): Long {
        val fails = prefs.getInt("auth_fails", 0) + 1
        val lockUntil = if (fails >= MAX_ATTEMPTS) System.currentTimeMillis() + AUTH_LOCK_DURATION_MS else 0L
        prefs.edit()
            .putInt("auth_fails", if (fails >= MAX_ATTEMPTS) 0 else fails)
            .putLong("auth_lock_until", lockUntil)
            .apply()
        return if (lockUntil > 0L) AUTH_LOCK_DURATION_MS else 0L
    }

    fun resetAuthFailures() {
        prefs.edit().putInt("auth_fails", 0).putLong("auth_lock_until", 0L).apply()
    }

    fun clearAccountSession() {
        prefs.edit()
            .remove("logged_in_username")
            .remove("username")
            .remove("bio")
            .remove("avatar")
            .remove("room_id")
            .remove("room_pin")
            .remove("auth_fails")
            .remove("auth_lock_until")
            .putBoolean("stealth_admin_mode", false)
            .apply()
    }

    var language: String
        get() = prefs.getString("lang", "ar") ?: "ar"
        set(value) = prefs.edit().putString("lang", value).apply()

    val isArabic: Boolean get() = language == "ar"

    var uid: String
        get() {
            var existing = prefs.getString("uid", null)
            if (existing.isNullOrBlank()) {
                existing = "u_" + UUID.randomUUID().toString().replace("-", "").take(12)
                prefs.edit().putString("uid", existing).apply()
            }
            return existing
        }
        set(value) = prefs.edit().putString("uid", value).apply()

    var username: String
        get() = prefs.getString("username", if (isArabic) "لاعب XO" else "XO Player") ?: "XO Player"
        set(value) = prefs.edit().putString("username", value.trim().take(40)).apply()

    var bio: String
        get() = prefs.getString("bio", "") ?: ""
        set(value) = prefs.edit().putString("bio", value.trim().take(120)).apply()

    var avatar: String?
        get() = prefs.getString("avatar", null)?.ifBlank { null }
        set(value) = prefs.edit().putString("avatar", value).apply()

    var currentRoomPin: String
        get() = prefs.getString("room_pin", DEFAULT_PIN) ?: DEFAULT_PIN
        set(value) {
            val clean = value.trim()
            if (clean.length >= 4) {
                prefs.edit()
                    .putString("room_pin", clean)
                    .putString("room_id", BondCrypto.sha256RoomId(clean))
                    .apply()
            }
        }

    val currentRoomId: String
        get() = prefs.getString("room_id", null)?.ifBlank { null }
            ?: BondCrypto.sha256RoomId(currentRoomPin)

    val hasEnteredRoom: Boolean
        get() = prefs.contains("room_id")

    var chatThemeId: String
        get() = prefs.getString("chat_theme", ChatThemePalette.TELEGRAM.id) ?: ChatThemePalette.TELEGRAM.id
        set(value) = prefs.edit().putString("chat_theme", value).apply()

    var alertsEnabled: Boolean
        get() = prefs.getBoolean("alerts_enabled", true)
        set(value) = prefs.edit().putBoolean("alerts_enabled", value).apply()

    var fgServiceEnabled: Boolean
        get() = prefs.getBoolean("fg_service_enabled", false)
        set(value) = prefs.edit().putBoolean("fg_service_enabled", value).apply()

    var disappearSeconds: Long
        get() = prefs.getLong("disappear_sec", 0L)
        set(value) = prefs.edit().putLong("disappear_sec", value).apply()

    var lastNotifiedActivity: Long
        get() = prefs.getLong("last_notified_activity", 0L)
        set(value) = prefs.edit().putLong("last_notified_activity", value).apply()

    fun unlockRoomWithPin(pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length < 4 || !clean.all { it.isDigit() }) {
            val fails = prefs.getInt("pin_fails", 0) + 1
            val lockUntil = if (fails >= MAX_ATTEMPTS) System.currentTimeMillis() + LOCK_DURATION_MS else 0L
            prefs.edit()
                .putInt("pin_fails", if (fails >= MAX_ATTEMPTS) 0 else fails)
                .putLong("pin_lock_until", lockUntil)
                .apply()
            return false
        }
        prefs.edit().putInt("pin_fails", 0).putLong("pin_lock_until", 0L).apply()
        currentRoomPin = clean
        return true
    }

    fun getPinLockRemainingMs(): Long {
        val lockUntil = prefs.getLong("pin_lock_until", 0L)
        val rem = lockUntil - System.currentTimeMillis()
        return if (rem > 0L) rem else 0L
    }

    fun getGameStats(): GameStats = GameStats(
        xoWins = prefs.getInt("xo_wins", 0),
        xoLosses = prefs.getInt("xo_losses", 0),
        xoDraws = prefs.getInt("xo_draws", 0),
        rpsWins = prefs.getInt("rps_wins", 0),
        rpsLosses = prefs.getInt("rps_losses", 0),
        rpsDraws = prefs.getInt("rps_draws", 0),
        memoryBestMoves = prefs.getInt("mem_best", 0),
        best2048 = prefs.getInt("best_2048", 0),
        snakeHighScore = prefs.getInt("snake_high", 0),
        minesweeperWins = prefs.getInt("ms_wins", 0),
        minesweeperBestSec = prefs.getInt("ms_best_sec", 0),
        soundJumpBest = prefs.getInt("sound_jump_best", 0),
        tetrisBestScore = prefs.getInt("tetris_best", 0)
    )

    fun recordXoResult(result: String) {
        val key = when (result) {
            "win" -> "xo_wins"
            "loss" -> "xo_losses"
            else -> "xo_draws"
        }
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    fun recordRpsResult(result: String) {
        val key = when (result) {
            "win" -> "rps_wins"
            "loss" -> "rps_losses"
            else -> "rps_draws"
        }
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
    }

    fun recordMemoryMoves(moves: Int) {
        val best = prefs.getInt("mem_best", 0)
        if (best == 0 || moves < best) {
            prefs.edit().putInt("mem_best", moves).apply()
        }
    }

    fun record2048Score(score: Int) {
        if (score > prefs.getInt("best_2048", 0)) {
            prefs.edit().putInt("best_2048", score).apply()
        }
    }

    fun recordSnakeScore(score: Int) {
        if (score > prefs.getInt("snake_high", 0)) {
            prefs.edit().putInt("snake_high", score).apply()
        }
    }

    fun recordSoundJumpScore(score: Int) {
        if (score > prefs.getInt("sound_jump_best", 0)) {
            prefs.edit().putInt("sound_jump_best", score).apply()
        }
    }

    fun recordTetrisScore(score: Int) {
        if (score > prefs.getInt("tetris_best", 0)) {
            prefs.edit().putInt("tetris_best", score).apply()
        }
    }

    fun recordMinesweeperWin(seconds: Int) {
        val wins = prefs.getInt("ms_wins", 0) + 1
        val best = prefs.getInt("ms_best_sec", 0)
        prefs.edit()
            .putInt("ms_wins", wins)
            .apply {
                if (best == 0 || seconds < best) putInt("ms_best_sec", seconds)
            }
            .apply()
    }

    fun resetGameStats() {
        prefs.edit()
            .remove("xo_wins").remove("xo_losses").remove("xo_draws")
            .remove("rps_wins").remove("rps_losses").remove("rps_draws")
            .remove("mem_best")
            .remove("best_2048").remove("snake_high")
            .remove("ms_wins").remove("ms_best_sec")
            .remove("sound_jump_best")
            .remove("tetris_best")
            .apply()
    }
}
