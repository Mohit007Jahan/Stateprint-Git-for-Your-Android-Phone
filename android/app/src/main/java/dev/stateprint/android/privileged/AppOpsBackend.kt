package dev.stateprint.android.privileged

import android.os.Process
import dev.stateprint.android.domain.model.AppOpMode
import dev.stateprint.android.domain.model.AppOpRecord
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.validation.DomainValidators
import java.util.Locale

class AppOpsBackend {

  fun inspectAppOps(packageName: String): List<AppOpRecord> {
    val validPackage = DomainValidators.validatePackageName(packageName)
    val now = System.currentTimeMillis()
    val uid = Process.myUid()
    if (uid != 0 && uid != 2000) {
      return listOf(
          AppOpRecord(
              packageName = validPackage,
              operationId = "APPOPS_BRIDGE",
              mode = AppOpMode.UNAVAILABLE,
              rawMode = "unavailable",
              captureStatus = CaptureStatus.UNAVAILABLE,
              observedAt = now,
              source = "AppOpsBackend(UID=$uid)",
              compatibilityNote = "Read-only AppOps inspection requires Shizuku shell (UID 2000) or root (UID 0).",
          )
      )
    }

    val args = SafeOperationRegistry.buildAppOpsGetArgs(validPackage)
    val exec = SafeCommandExecutor.execute(args)
    if (exec.timedOut || exec.exitCode != 0) {
      return listOf(
          AppOpRecord(
              packageName = validPackage,
              operationId = "APPOPS_QUERY",
              mode = AppOpMode.UNAVAILABLE,
              rawMode = exec.stderr.ifEmpty { "error" },
              captureStatus = CaptureStatus.FAILED,
              observedAt = now,
              source = "cmd appops get",
              compatibilityNote = exec.stderr.ifEmpty { "Exit code ${exec.exitCode}" },
          )
      )
    }

    return parseAppOpsOutput(validPackage, exec.stdout, now)
  }

  companion object {
    internal fun parseAppOpsOutput(
        packageName: String,
        stdout: String,
        observedAt: Long,
    ): List<AppOpRecord> {
      val lines = stdout.lines().map { it.trim() }.filter { it.isNotEmpty() }
      if (lines.isEmpty() || lines.all { it.equals("No operations.", ignoreCase = true) }) {
        return emptyList()
      }
      val results = mutableListOf<AppOpRecord>()
      for (line in lines) {
        if (line.startsWith("Uid mode:", ignoreCase = true) ||
            line.startsWith("Package ", ignoreCase = true)
        ) {
          continue
        }
        val colonIdx = line.indexOf(':')
        if (colonIdx <= 0) continue
        val opName = line.substring(0, colonIdx).trim()
        val remainder = line.substring(colonIdx + 1).trim()
        val rawMode = remainder.substringBefore(';').trim().lowercase(Locale.US)
        val normalizedMode = normalizeMode(rawMode)
        results.add(
            AppOpRecord(
                packageName = packageName,
                operationId = opName,
                mode = normalizedMode,
                rawMode = rawMode,
                captureStatus = CaptureStatus.CAPTURED,
                observedAt = observedAt,
                source = "cmd appops get",
                compatibilityNote = "Read-only observation; AppOps modes are distinct from Android runtime permissions.",
            )
        )
      }
      return results
    }

    internal fun normalizeMode(rawMode: String): AppOpMode =
        when (rawMode.trim().lowercase(Locale.US)) {
          "allow" -> AppOpMode.ALLOWED
          "ignore" -> AppOpMode.IGNORED
          "deny" -> AppOpMode.DENIED
          "default" -> AppOpMode.DEFAULT
          "foreground" -> AppOpMode.FOREGROUND
          else -> AppOpMode.UNKNOWN
        }
  }
}
