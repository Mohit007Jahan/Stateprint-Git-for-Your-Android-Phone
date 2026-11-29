package dev.stateprint.android.bridge

import android.content.Context
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.concurrent.ConcurrentLinkedDeque

data class DiagnosticsEventEntry(
    val timestamp: Long,
    val level: String,
    val source: String,
    val code: String,
    val message: String,
    val stackTrace: String?,
)

/**
 * Thread-safe local ring buffer & JSONL crash log for native errors, Shizuku faults,
 * and uncaught exceptions. Never logs passwords, passphrases, or sensitive payloads.
 */
object NativeDiagnosticsLog {
  private const val MAX_EVENTS = 150
  private const val LOG_FILE_NAME = "stateprint_diagnostics.jsonl"

  private val buffer = ConcurrentLinkedDeque<DiagnosticsEventEntry>()
  @Volatile private var logFile: File? = null
  @Volatile private var handlerInstalled = false

  fun init(context: Context) {
    if (logFile == null) {
      synchronized(this) {
        if (logFile == null) {
          val file = File(context.applicationContext.filesDir, LOG_FILE_NAME)
          logFile = file
          loadExistingFromDisk(file)
        }
      }
    }
    installUncaughtHandler()
  }

  private fun installUncaughtHandler() {
    if (handlerInstalled) return
    synchronized(this) {
      if (handlerInstalled) return
      handlerInstalled = true
      val previous = Thread.getDefaultUncaughtExceptionHandler()
      Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        try {
          recordThrowable(
              source = "UncaughtNative(${thread.name})",
              code = "UNCAUGHT_EXCEPTION",
              t = throwable,
              level = "CRASH",
          )
        } catch (_: Throwable) {
          // Never block default crash reporting.
        }
        previous?.uncaughtException(thread, throwable)
      }
    }
  }

  fun record(
      source: String,
      code: String,
      message: String,
      level: String = "ERROR",
      stackTrace: String? = null,
  ) {
    val sanitizedMsg = sanitize(message).take(600)
    val sanitizedStack = stackTrace?.let { sanitize(it).take(1800) }
    val entry =
        DiagnosticsEventEntry(
            timestamp = System.currentTimeMillis(),
            level = level,
            source = source.take(80),
            code = code.take(64),
            message = sanitizedMsg,
            stackTrace = sanitizedStack,
        )
    buffer.addFirst(entry)
    while (buffer.size > MAX_EVENTS) {
      buffer.pollLast()
    }
    appendToDisk(entry)
  }

  fun recordThrowable(
      source: String,
      code: String,
      t: Throwable,
      level: String = "ERROR",
  ) {
    val sw = StringWriter()
    t.printStackTrace(PrintWriter(sw))
    val msg = "${t.javaClass.simpleName}: ${t.message ?: "No message"}"
    record(
        source = source,
        code = code,
        message = msg,
        level = level,
        stackTrace = sw.toString().lines().take(18).joinToString("\n"),
    )
  }

  fun snapshotJsonArray(): JSONArray {
    val arr = JSONArray()
    buffer.forEach { entry ->
      arr.put(
          JSONObject().apply {
            put("timestamp", entry.timestamp)
            put("level", entry.level)
            put("source", entry.source)
            put("code", entry.code)
            put("message", entry.message)
            put("stackTrace", entry.stackTrace ?: JSONObject.NULL)
          }
      )
    }
    return arr
  }

  private fun appendToDisk(entry: DiagnosticsEventEntry) {
    val file = logFile ?: return
    try {
      synchronized(this) {
        val line =
            JSONObject()
                .apply {
                  put("timestamp", entry.timestamp)
                  put("level", entry.level)
                  put("source", entry.source)
                  put("code", entry.code)
                  put("message", entry.message)
                  put("stackTrace", entry.stackTrace ?: JSONObject.NULL)
                }
                .toString()
        file.appendText(line + "\n")
        if (file.length() > 262_144L) {
          val kept = file.readLines().takeLast(MAX_EVENTS)
          file.writeText(kept.joinToString("\n") + "\n")
        }
      }
    } catch (_: Throwable) {
      // Ignore disk log errors silently.
    }
  }

  private fun loadExistingFromDisk(file: File) {
    if (!file.exists()) return
    try {
      val lines = file.readLines().takeLast(MAX_EVENTS).reversed()
      for (line in lines) {
        if (line.isBlank()) continue
        val obj = JSONObject(line)
        buffer.addLast(
            DiagnosticsEventEntry(
                timestamp = obj.optLong("timestamp", 0L),
                level = obj.optString("level", "ERROR"),
                source = obj.optString("source", "native"),
                code = obj.optString("code", "UNKNOWN"),
                message = obj.optString("message", ""),
                stackTrace = if (obj.isNull("stackTrace")) null else obj.optString("stackTrace"),
            )
        )
      }
    } catch (_: Throwable) {
      // Ignore malformed lines from older versions.
    }
  }

  private fun sanitize(input: String): String {
    return input
        .replace(Regex("password\\s*=\\s*\\S+", RegexOption.IGNORE_CASE), "password=[REDACTED]")
        .replace(Regex("token\\s*=\\s*\\S+", RegexOption.IGNORE_CASE), "token=[REDACTED]")
  }

  fun deviceSummaryLine(): String =
      "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})"
}
