package dev.stateprint.android.privileged

import java.util.concurrent.TimeUnit

data class CommandExecutionResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean,
)

/**
 * Executes strictly allowlisted ProcessBuilder argument arrays with timeouts.
 * Never executes a shell interpreter.
 */
object SafeCommandExecutor {
  private const val DEFAULT_TIMEOUT_MS = 5_000L
  private const val MAX_OUTPUT_CHARS = 262_144

  fun execute(args: List<String>, timeoutMs: Long = DEFAULT_TIMEOUT_MS): CommandExecutionResult {
    require(args.isNotEmpty()) { "Command args must not be empty" }
    val process =
        ProcessBuilder(args)
            .redirectErrorStream(false)
            .start()

    var stdout = ""
    var stderr = ""
    val outThread =
        Thread {
              stdout =
                  process.inputStream.bufferedReader().use { reader ->
                    reader.readText().take(MAX_OUTPUT_CHARS)
                  }
            }
            .apply { start() }
    val errThread =
        Thread {
              stderr =
                  process.errorStream.bufferedReader().use { reader ->
                    reader.readText().take(MAX_OUTPUT_CHARS)
                  }
            }
            .apply { start() }

    val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
    if (!finished) {
      process.destroyForcibly()
      outThread.join(500)
      errThread.join(500)
      return CommandExecutionResult(
          exitCode = -1,
          stdout = stdout.trim(),
          stderr = "Command timed out after ${timeoutMs}ms",
          timedOut = true,
      )
    }
    outThread.join(1000)
    errThread.join(1000)
    return CommandExecutionResult(
        exitCode = process.exitValue(),
        stdout = stdout.trim(),
        stderr = stderr.trim(),
        timedOut = false,
    )
  }
}
