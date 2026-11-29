package dev.stateprint.android.export

import dev.stateprint.android.domain.model.ActivityRecord
import dev.stateprint.android.domain.model.ActivityType
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.repository.HistoryRepository
import dev.stateprint.android.domain.repository.SnapshotRepository
import dev.stateprint.android.security.ExportCipher
import dev.stateprint.android.snapshot.SnapshotHasher
import dev.stateprint.android.snapshot.SnapshotSerializer
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportResult(
    val exportedBytes: Int,
    val fileName: String,
)

class ExportManager(
    private val snapshotRepository: SnapshotRepository,
    private val historyRepository: HistoryRepository,
    private val exportCipher: ExportCipher = ExportCipher(),
) {

  suspend fun buildEncryptedArchiveBytes(snapshotId: String, password: String): ByteArray {
    val snapshot =
        snapshotRepository.getSnapshot(snapshotId)
            ?: throw StateprintException(
                StateprintErrorCode.DATABASE_ERROR,
                "Snapshot '$snapshotId' not found.",
            )
    val payload =
        snapshot.payload
            ?: throw StateprintException(
                StateprintErrorCode.ENCRYPTION_ERROR,
                snapshot.decryptionError ?: "Cannot export snapshot whose payload cannot be decrypted.",
            )

    val canonicalJson = SnapshotSerializer.serializePayload(payload)
    val plaintextSha = SnapshotHasher.sha256Hex(canonicalJson)
    val encrypted = exportCipher.encrypt(canonicalJson.toByteArray(StandardCharsets.UTF_8), password)

    val categoriesArr = JSONArray()
    snapshot.categoryCoverage.forEach { cov ->
      categoriesArr.put(
          JSONObject().apply {
            put("category", cov.category.name)
            put("captureStatus", cov.captureStatus.name)
            put("recordCount", cov.recordCount)
            put("categoryHash", cov.categoryHash)
          }
      )
    }

    val manifestJson =
        JSONObject().apply {
          put("archiveFormatVersion", ArchiveValidator.SUPPORTED_ARCHIVE_VERSION)
          put("snapshotId", snapshot.id)
          put("snapshotName", snapshot.name)
          put("description", snapshot.description)
          put("createdAt", snapshot.createdAt)
          put("snapshotSchemaVersion", snapshot.schemaVersion)
          put("applicationVersion", snapshot.applicationVersion)
          put("complete", snapshot.complete)
          put("plaintextPayloadSha256", plaintextSha)
          put(
              "deviceProfile",
              JSONObject().apply {
                put("manufacturer", snapshot.deviceProfile.manufacturer)
                put("model", snapshot.deviceProfile.model)
                put("deviceProduct", snapshot.deviceProfile.deviceProduct)
                put("androidRelease", snapshot.deviceProfile.androidRelease)
                put("sdkLevel", snapshot.deviceProfile.sdkLevel)
                put("compatibilitySignature", snapshot.deviceProfile.compatibilitySignature)
              },
          )
          put("categories", categoriesArr)
          put(
              "encryption",
              JSONObject().apply {
                put("kdfAlgorithm", encrypted.kdfAlgorithm)
                put("iterations", encrypted.iterations)
                put("saltBase64", encrypted.saltBase64)
                put("ivBase64", encrypted.ivBase64)
                put("cipherAlgorithm", encrypted.cipherAlgorithm)
              },
          )
        }
    val manifestBytes = manifestJson.toString(2).toByteArray(StandardCharsets.UTF_8)

    val integrityJson =
        JSONObject().apply {
          put("integrityVersion", 1)
          put("manifestSha256", SnapshotHasher.sha256Hex(manifestBytes))
          put("encryptedPayloadSha256", SnapshotHasher.sha256Hex(encrypted.ciphertext))
        }
    val integrityBytes = integrityJson.toString(2).toByteArray(StandardCharsets.UTF_8)

    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      zos.putNextEntry(ZipEntry("manifest.json"))
      zos.write(manifestBytes)
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("encrypted-payload.bin"))
      zos.write(encrypted.ciphertext)
      zos.closeEntry()

      zos.putNextEntry(ZipEntry("integrity.json"))
      zos.write(integrityBytes)
      zos.closeEntry()
    }
    return baos.toByteArray()
  }

  suspend fun exportToStream(
      snapshotId: String,
      password: String,
      fileName: String,
      outputStream: OutputStream,
  ): ExportResult {
    val archiveBytes = buildEncryptedArchiveBytes(snapshotId, password)
    outputStream.use { it.write(archiveBytes) }
    historyRepository.recordActivity(
        ActivityRecord(
            id = "act-${UUID.randomUUID()}",
            timestamp = System.currentTimeMillis(),
            type = ActivityType.EXPORT_CREATED,
            title = "Exported encrypted snapshot '$fileName'",
            status = "COMPLETED",
            relatedSnapshotId = snapshotId,
            relatedSessionId = null,
            details = "${archiveBytes.size} bytes encrypted with PBKDF2 + AES-256-GCM",
        )
    )
    return ExportResult(exportedBytes = archiveBytes.size, fileName = fileName)
  }
}
