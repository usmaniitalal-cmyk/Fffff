package com.example.diagnostics

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.example.render.GraphicsQualityManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticSeverity {
  INFO,
  WARNING,
  ERROR,
}

data class DiagnosticEntry(
  val timestampMs: Long,
  val severity: DiagnosticSeverity,
  val tag: String,
  val message: String,
  val detail: String? = null,
)

/**
 * Centralized crash reporter, ring-buffered runtime diagnostics log, and persistent Safe Mode
 * controller. Survives process crashes so the next launch can automatically offer recovery.
 */
object AppErrorReporter {
  private const val TAG = "SolsticeDiag"
  private const val PREFS_NAME = "solstice_diagnostics"
  private const val KEY_LAST_CRASH = "last_crash"
  private const val KEY_LAST_CRASH_TIME = "last_crash_time"
  private const val KEY_SAFE_MODE = "safe_mode_enabled"
  private const val KEY_CLEAN_EXIT_FLAG = "launch_in_progress"
  private const val MAX_ENTRIES = 60

  @Volatile private var prefs: SharedPreferences? = null
  @Volatile private var defaultHandler: Thread.UncaughtExceptionHandler? = null
  @Volatile private var installed = false
  @Volatile private var cachedAppContext: Context? = null

  private val lock = Any()
  private val buffer = ArrayDeque<DiagnosticEntry>(MAX_ENTRIES)

  private val _entries = MutableStateFlow<List<DiagnosticEntry>>(emptyList())
  val entries: StateFlow<List<DiagnosticEntry>> = _entries.asStateFlow()

  private val _previousCrash = MutableStateFlow<String?>(null)
  val previousCrash: StateFlow<String?> = _previousCrash.asStateFlow()

  private val _safeModeEnabled = MutableStateFlow(false)
  val safeModeEnabled: StateFlow<Boolean> = _safeModeEnabled.asStateFlow()

  fun init(context: Context) {
    val appCtx = context.applicationContext
    cachedAppContext = appCtx
    val p = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs = p

    val lastCrash = p.getString(KEY_LAST_CRASH, null)
    val lastCrashAt = p.getLong(KEY_LAST_CRASH_TIME, 0L)
    val dirtyPreviousLaunch = p.getBoolean(KEY_CLEAN_EXIT_FLAG, false)
    val savedSafeMode = p.getBoolean(KEY_SAFE_MODE, false)

    if (!lastCrash.isNullOrBlank()) {
      val dateStr = if (lastCrashAt > 0L) formatTime(lastCrashAt) else "previous session"
      _previousCrash.value = "Crash recorded at $dateStr:\n$lastCrash"
      // Auto-enable safe mode once after a recorded crash so the user gets a working screen
      _safeModeEnabled.value = true
      record(
        severity = DiagnosticSeverity.WARNING,
        tag = "CrashGuard",
        message = "Recovered from previous crash — Safe Mode enabled",
        detail = lastCrash,
      )
    } else if (dirtyPreviousLaunch) {
      // Likely native SIGABRT/SIGSEGV/ANR killed the process during previous startup
      _previousCrash.value =
        "The previous launch did not finish cleanly (possible GPU driver abort or timeout). Safe Mode is recommended."
      _safeModeEnabled.value = true
      record(
        severity = DiagnosticSeverity.WARNING,
        tag = "CrashGuard",
        message = "Previous launch exited unexpectedly — Safe Mode enabled",
      )
    } else {
      _safeModeEnabled.value = savedSafeMode
    }

    // Mark startup in progress; cleared once the first frame succeeds or activity pauses cleanly
    p.edit().putBoolean(KEY_CLEAN_EXIT_FLAG, true).apply()
    installUncaughtHandler()
    record(DiagnosticSeverity.INFO, "Startup", "Diagnostics initialized (${shortDeviceInfo()})")
  }

  private fun installUncaughtHandler() {
    if (installed) return
    installed = true
    defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
      runCatching {
        val stack = stackTraceString(throwable)
        val summary = "Thread=${thread.name}: ${throwable::class.java.simpleName}: ${throwable.message}\n$stack"
        prefs?.edit()
          ?.putString(KEY_LAST_CRASH, summary.take(3000))
          ?.putLong(KEY_LAST_CRASH_TIME, System.currentTimeMillis())
          ?.putBoolean(KEY_SAFE_MODE, true)
          ?.putBoolean(KEY_CLEAN_EXIT_FLAG, false)
          ?.commit()
        Log.e(TAG, "UNCAUGHT EXCEPTION on ${thread.name}", throwable)
      }
      defaultHandler?.uncaughtException(thread, throwable)
    }
  }

  fun markLaunchHealthy() {
    prefs?.edit()?.putBoolean(KEY_CLEAN_EXIT_FLAG, false)?.apply()
  }

  fun dismissPreviousCrash() {
    _previousCrash.value = null
    prefs?.edit()
      ?.remove(KEY_LAST_CRASH)
      ?.remove(KEY_LAST_CRASH_TIME)
      ?.apply()
  }

  fun setSafeMode(enabled: Boolean) {
    _safeModeEnabled.value = enabled
    prefs?.edit()?.putBoolean(KEY_SAFE_MODE, enabled)?.apply()
    record(
      DiagnosticSeverity.INFO,
      "RenderMode",
      if (enabled) "Safe Mode enabled" else "Standard 3D Mode enabled",
    )
  }

  fun record(
    severity: DiagnosticSeverity,
    tag: String,
    message: String,
    throwable: Throwable? = null,
    detail: String? = null,
  ) {
    val fullDetail = when {
      throwable != null -> "${throwable::class.java.simpleName}: ${throwable.message}\n${stackTraceString(throwable)}"
      else -> detail
    }
    when (severity) {
      DiagnosticSeverity.INFO -> Log.i(TAG, "[$tag] $message")
      DiagnosticSeverity.WARNING -> {
        if (throwable != null) Log.w(TAG, "[$tag] $message", throwable)
        else Log.w(TAG, "[$tag] $message")
      }
      DiagnosticSeverity.ERROR -> {
        if (throwable != null) Log.e(TAG, "[$tag] $message", throwable)
        else Log.e(TAG, "[$tag] $message")
      }
    }
    val entry = DiagnosticEntry(
      timestampMs = System.currentTimeMillis(),
      severity = severity,
      tag = tag,
      message = message,
      detail = fullDetail?.take(2000),
    )
    synchronized(lock) {
      if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
      buffer.addLast(entry)
      _entries.value = buffer.toList()
    }
  }

  fun buildReportText(): String {
    val sb = StringBuilder()
    sb.appendLine("Solstice Motors Diagnostics Report")
    sb.appendLine("Device: ${shortDeviceInfo()}")
    sb.appendLine("ABIs: ${Build.SUPPORTED_ABIS.joinToString()}")
    sb.appendLine("Emulator detected: ${GraphicsQualityManager.isEmulator()}")
    sb.appendLine("Safe Mode: ${_safeModeEnabled.value}")
    cachedAppContext?.let { ctx ->
      sb.appendLine("Auto Preset: ${GraphicsQualityManager.detectDevicePreset(ctx).label}")
    }
    _previousCrash.value?.let {
      sb.appendLine("\n--- Previous Crash ---")
      sb.appendLine(it)
    }
    sb.appendLine("\n--- Runtime Log ---")
    val snapshot = synchronized(lock) { buffer.toList() }
    snapshot.takeLast(25).forEach { e ->
      sb.appendLine("[${formatTime(e.timestampMs)}] ${e.severity} ${e.tag}: ${e.message}")
      if (!e.detail.isNullOrBlank()) {
        sb.appendLine("  ${e.detail.lineSequence().take(4).joinToString(" | ")}")
      }
    }
    return sb.toString().trim()
  }

  private fun shortDeviceInfo(): String =
    "${Build.MANUFACTURER} ${Build.MODEL} (hw=${Build.HARDWARE}, API ${Build.VERSION.SDK_INT})"

  private fun stackTraceString(t: Throwable): String {
    val sw = StringWriter()
    PrintWriter(sw).use { pw -> t.printStackTrace(pw) }
    return sw.toString()
  }

  private fun formatTime(ms: Long): String =
    runCatching { SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ms)) }.getOrDefault("--:--:--")
}
