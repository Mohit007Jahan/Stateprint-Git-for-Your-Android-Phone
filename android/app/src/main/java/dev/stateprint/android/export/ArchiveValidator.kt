package dev.stateprint.android.export

import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.snapshot.SnapshotHasher
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

data class ParsedExportArchive(
    val archiveFormatVersion: Int,
    val manifestBytes: ByteArray,
    val manifestJson: JSONObject,
    val encryptedPayloadBytes: ByteArray,
    val integrityJson: JSONObject,
)

data class ImportValidationSummary(
    val valid: Boolean,
    val archiveFormatVersion: Int,
    val snapshotId: String?,
    val snapshotName: String?,
    val sourceDeviceLabel: String?,
    val categories: List<SnapshotCategory>,
    val duplicateSnapshotExists: Boolean,
    val deviceCompatible: Boolean,
    val warnings: List<String>,
    val errorMessage: String? = null,
)

object ArchiveValidator {
  const val MAX_ARCHIVE_BYTES = 25 * 1024 * 1024
  const val MAX_ENTRY_BYTES = 15 * 1024 * 1024
  const val MAX_ENTRIES = 6
  const val SUPPORTED_ARCHIVE_VERSION = 1

  private val ALLOWED_ENTRIES =
      setOf("manifest.json", "encrypted-payload.bin", "integrity.json")

  fun readBoundedStream(input: InputStream, maxBytes: Int = MAX_ARCHIVE_BYTES): ByteArray {
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
      val read = input.read(buffer)
      if (read == -1) break
      total += read
      if (total > maxBytes) {
        throw StateprintException(
            StateprintErrorCode.IMPORT_INVALID,
            "Archive exceeds maximum allowed size of ${maxBytes / (1024 * 1024)} MB.",
        )
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }

  fun parseAndVerifyStructure(archiveBytes: ByteArray): ParsedExportArchive {
    if (archiveBytes.isEmpty() || archiveBytes.size > MAX_ARCHIVE_BYTES) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Archive size is invalid or exceeds limit.",
      )
    }

    val entries = mutableMapOf<String, ByteArray>()
    ZipInputStream(ByteArrayInputStream(archiveBytes)).use { zis ->
      var count = 0
      while (true) {
        val entry = zis.nextEntry ?: break
        count++
        if (count > MAX_ENTRIES) {
          throw StateprintException(
              StateprintErrorCode.IMPORT_INVALID,
              "Archive contains too many entries.",
          )
        }
        val name = entry.name
        if (entry.isDirectory ||
            name.contains("..") ||
            name.contains("/") ||
            name.contains("\\") ||
            name !in ALLOWED_ENTRIES
        ) {
          throw StateprintException(
              StateprintErrorCode.IMPORT_INVALID,
              "Rejected unexpected or unsafe archive entry: $name",
          )
        }
        if (name in entries) {
          throw StateprintException(
              StateprintErrorCode.IMPORT_INVALID,
              "Duplicate archive entry: $name",
          )
        }
        entries[name] = readBoundedEntry(zis)
        zis.closeEntry()
      }
    }

    val manifestBytes =
        entries["manifest.json"]
            ?: throw StateprintException(
                StateprintErrorCode.IMPORT_INVALID,
                "Missing manifest.json in archive.",
            )
    val payloadBytes =
        entries["encrypted-payload.bin"]
            ?: throw StateprintException(
                StateprintErrorCode.IMPORT_INVALID,
                "Missing encrypted-payload.bin in archive.",
            )
    val integrityBytes =
        entries["integrity.json"]
            ?: throw StateprintException(
                StateprintErrorCode.IMPORT_INVALID,
                "Missing integrity.json in archive.",
            )

    val manifestJson =
        try {
          JSONObject(String(manifestBytes, StandardCharsets.UTF_8))
        } catch (t: Throwable) {
          throw StateprintException(
              StateprintErrorCode.IMPORT_INVALID,
              "Malformed manifest.json",
              t,
          )
        }
    val integrityJson =
        try {
          JSONObject(String(integrityBytes, StandardCharsets.UTF_8))
        } catch (t: Throwable) {
          throw StateprintException(
              StateprintErrorCode.IMPORT_INVALID,
              "Malformed integrity.json",
              t,
          )
        }

    val formatVersion = manifestJson.optInt("archiveFormatVersion", -1)
    if (formatVersion != SUPPORTED_ARCHIVE_VERSION) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Unsupported archive format version: $formatVersion",
      )
    }

    val expectedManifestSha = integrityJson.optString("manifestSha256", "")
    val expectedPayloadSha = integrityJson.optString("encryptedPayloadSha256", "")
    val actualManifestSha = SnapshotHasher.sha256Hex(manifestBytes)
    val actualPayloadSha = SnapshotHasher.sha256Hex(payloadBytes)

    if (!actualManifestSha.equals(expectedManifestSha, ignoreCase = true) ||
        !actualPayloadSha.equals(expectedPayloadSha, ignoreCase = true)
    ) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Archive integrity checksum mismatch. The archive may be modified or corrupted.",
      )
    }

    return ParsedExportArchive(
        archiveFormatVersion = formatVersion,
        manifestBytes = manifestBytes,
        manifestJson = manifestJson,
        encryptedPayloadBytes = payloadBytes,
        integrityJson = integrityJson,
    )
  }

  private fun readBoundedEntry(zis: ZipInputStream): ByteArray {
    val buffer = ByteArray(8192)
    val out = ByteArrayOutputStream()
    var total = 0
    while (true) {
      val read = zis.read(buffer)
      if (read == -1) break
      total += read
      if (total > MAX_ENTRY_BYTES) {
        throw StateprintException(
            StateprintErrorCode.IMPORT_INVALID,
            "Archive entry exceeds maximum uncompressed size.",
        )
      }
      out.write(buffer, 0, read)
    }
    return out.toByteArray()
  }
}
