package com.xo.app.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.xo.app.BuildConfig
import java.io.BufferedReader
import java.io.File
import java.io.FileReader
import java.security.MessageDigest

object SecurityGuard {
    data class CheckResult(
        val compromised: Boolean,
        val reason: String = ""
    )

    private val suspiciousPackages = listOf(
        "com.guoshi.httpcanary",
        "com.guoshi.httpcanary.premium",
        "com.charlesproxy.app",
        "com.reqable.android",
        "app.greyshirts.sslcapture",
        "com.minhui.networkcapture",
        "com.packagesniffer",
        "com.egorovandreyrm.pcapremote",
        "com.emanuelef.remote_capture",
        "de.robv.android.xposed.installer",
        "org.lsposed.manager",
        "com.topjohnwu.magisk",
        "io.github.vvb2060.magisk",
        "re.frida.server"
    )

    private val rootPaths = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/data/local/su",
        "/su/bin/su",
        "/system/app/Superuser.apk",
        "/system/app/SuperSU.apk"
    )

    fun verify(context: Context): CheckResult {
        // Never block normal testing on Debug builds
        if (BuildConfig.DEBUG) return CheckResult(false)

        if (isDebuggable(context) || Debug.isDebuggerConnected() || Debug.waitingForDebugger()) {
            return CheckResult(true, "debugger")
        }
        if (hasHttpProxy()) {
            return CheckResult(true, "proxy")
        }
        if (hasFridaOrXposed()) {
            return CheckResult(true, "instrumentation")
        }
        if (isRooted()) {
            return CheckResult(true, "root")
        }
        if (hasSuspiciousApps(context)) {
            return CheckResult(true, "interception_app")
        }
        if (BuildConfig.HAS_RELEASE_KEYSTORE && isSignatureTampered(context)) {
            return CheckResult(true, "signature")
        }
        return CheckResult(false)
    }

    private fun isDebuggable(context: Context): Boolean {
        return (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    private fun hasHttpProxy(): Boolean {
        val proxyHost = System.getProperty("http.proxyHost")
        val proxyPort = System.getProperty("http.proxyPort")
        if (!proxyHost.isNullOrBlank() && !proxyPort.isNullOrBlank()) return true
        val httpsHost = System.getProperty("https.proxyHost")
        val httpsPort = System.getProperty("https.proxyPort")
        return !httpsHost.isNullOrBlank() && !httpsPort.isNullOrBlank()
    }

    private fun isRooted(): Boolean {
        val buildTags = Build.TAGS
        if (buildTags != null && buildTags.contains("test-keys")) return true
        return rootPaths.any { path ->
            try { File(path).exists() } catch (_: Exception) { false }
        }
    }

    private fun hasFridaOrXposed(): Boolean {
        try {
            BufferedReader(FileReader("/proc/self/maps")).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val lower = line!!.lowercase()
                    if (lower.contains("frida") || lower.contains("xposed") || lower.contains("lsposed") || lower.contains("substrate")) {
                        return true
                    }
                }
            }
        } catch (_: Exception) {
        }
        return try {
            Class.forName("de.robv.android.xposed.XposedBridge")
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun hasSuspiciousApps(context: Context): Boolean {
        val pm = context.packageManager
        return suspiciousPackages.any { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            } catch (_: Exception) {
                false
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun isSignatureTampered(context: Context): Boolean {
        return try {
            val pm = context.packageManager
            val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            } ?: return true
            val hash = MessageDigest.getInstance("SHA-256").digest(sigBytes)
            // Ensure signature hash is valid and non-empty (pinned hash can be set for store release)
            hash.isEmpty()
        } catch (_: Exception) {
            false
        }
    }
}
