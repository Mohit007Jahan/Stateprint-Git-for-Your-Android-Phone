package dev.stateprint.android.export

import dev.stateprint.android.domain.model.ActivityRecord
import dev.stateprint.android.domain.model.ActivityType
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.CategoryCoverage
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.ParentLineageStatus
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy
import dev.stateprint.android.domain.repository.HistoryRepository
import dev.stateprint.android.domain.repository.SnapshotRepository
import dev.stateprint.android.domain.validation.DomainValidators
import dev.stateprint.android.security.ExportCipher
import dev.stateprint.android.security.SensitiveDataFilter
import dev.stateprint.android.snapshot.SnapshotHasher
import dev.stateprint.android.snapshot.SnapshotSerializer
import dev.stateprint.android.snapshot.SnapshotValidator
import java.nio.charset.StandardCharsets
import java.util.UUID

class ImportManager(
    private val snapshotRepository: SnapshotRepository,
    private val historyRepository: HistoryRepository,
    private val currentProfileProvider: () -> DeviceProfile,
    private val exportCipher: ExportCipher = ExportCipher(),
) {

  suspend fun validateArchive(archiveBytes: ByteArray): ImportValidationSummary {
    return try {
      val parsed = ArchiveValidator.parseAndVerifyStructure(archiveBytes)
      val m = parsed.manifestJson
      val snapshotId = m.optString("snapshotId", "")
      val snapshotName = m.optString("snapshotName", "")
      val schemaVersion = m.optInt("snapshotSchemaVersion", 0)
      if (snapshotId.isBlank() || snapshotName.isBlank() || schemaVersion < 1) {
        return ImportValidationSummary(
            valid = false,
            archiveFormatVersion = parsed.archiveFormatVersion,
            snapshotId = null,
            snapshotName = null,
            sourceDeviceLabel = null,
            categories = emptyList(),
            duplicateSnapshotExists = false,
            deviceCompatible = false,
            warnings = emptyList(),
            errorMessage = "Manifest missing required snapshot metadata or schema version.",
        )
      }

      val dpObj = m.optJSONObject("deviceProfile")
      val sourceLabel =
          if (dpObj != null) {
            "${dpObj.optString("manufacturer")} ${dpObj.optString("model")} (API ${dpObj.optInt("sdkLevel")})"
          } else {
            "Unknown device"
          }
      val sourceSig = dpObj?.optString("compatibilitySignature", "") ?: ""
      val currentProfile = currentProfileProvider()
      val compatible = sourceSig == currentProfile.compatibilitySignature

      val catArr = m.optJSONArray("categories")
      val cats = mutableListOf<SnapshotCategory>()
      if (catArr != null) {
        for (i in 0 until catArr.length()) {
          val catName = catArr.getJSONObject(i).optString("category")
          runCatching { SnapshotCategory.valueOf(catName) }.getOrNull()?.let { cats.add(it) }
        }
      }

      val existing = snapshotRepository.getSnapshot(snapshotId) != null
      val warnings = mutableListOf<String>()
      if (existing) {
        warnings.add("A snapshot with ID $snapshotId already exists locally; import will assign a new local ID.")
      }
      if (!compatible) {
        warnings.add("Archive originated from $sourceLabel; review restore compatibility carefully.")
      }
      warnings.add("Importing never modifies device settings automatically.")

      ImportValidationSummary(
          valid = true,
          archiveFormatVersion = parsed.archiveFormatVersion,
          snapshotId = snapshotId,
          snapshotName = snapshotName,
          sourceDeviceLabel = sourceLabel,
          categories = cats,
          duplicateSnapshotExists = existing,
          deviceCompatible = compatible,
          warnings = warnings,
      )
    } catch (t: Throwable) {
      ImportValidationSummary(
          valid = false,
          archiveFormatVersion = 0,
          snapshotId = null,
          snapshotName = null,
          sourceDeviceLabel = null,
          categories = emptyList(),
          duplicateSnapshotExists = false,
          deviceCompatible = false,
          warnings = emptyList(),
          errorMessage = t.message ?: "Invalid archive",
      )
    }
  }

  /**
   * Decrypts, validates every setting against allowlist, and saves snapshot locally.
   * Never modifies device settings.
   */
  suspend fun importArchive(archiveBytes: ByteArray, password: String): Snapshot {
    if (password.isEmpty()) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Password is required to decrypt import archive.",
      )
    }
    val parsed = ArchiveValidator.parseAndVerifyStructure(archiveBytes)
    val m = parsed.manifestJson

    val schemaVersion = m.optInt("snapshotSchemaVersion", 0)
    if (schemaVersion != 1) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Incompatible snapshot schema version: $schemaVersion",
      )
    }

    val enc =
        m.optJSONObject("encryption")
            ?: throw StateprintException(
                StateprintErrorCode.IMPORT_INVALID,
                "Missing encryption metadata in manifest.",
            )

    val plainBytes =
        exportCipher.decrypt(
            ciphertext = parsed.encryptedPayloadBytes,
            password = password,
            kdfAlgorithm = enc.optString("kdfAlgorithm", ""),
            iterations = enc.optInt("iterations", 0),
            saltBase64 = enc.optString("saltBase64", ""),
            ivBase64 = enc.optString("ivBase64", ""),
            cipherAlgorithm = enc.optString("cipherAlgorithm", ""),
        )
    val plainJson = String(plainBytes, StandardCharsets.UTF_8)
    val expectedPlainSha = m.optString("plaintextPayloadSha256", "")
    if (!SnapshotHasher.sha256Hex(plainJson).equals(expectedPlainSha, ignoreCase = true)) {
      throw StateprintException(
          StateprintErrorCode.IMPORT_INVALID,
          "Decrypted payload SHA-256 mismatch.",
      )
    }

    val payload =
        try {
          SnapshotSerializer.deserializePayload(plainJson)
        } catch (t: Throwable) {
          throw StateprintException(
              StateprintErrorCode.IMPORT_INVALID,
              "Malformed snapshot payload JSON inside archive.",
              t,
          )
        }
    SnapshotValidator.validateParsedPayload(payload)

    // Strictly reject invalid setting identifiers or forbidden data
    for (setting in payload.settings) {
      val spec = RestoreAllowlistPolicy.findById(setting.id)
      if (spec == null ||
          spec.namespace != setting.namespace ||
          spec.key != setting.key ||
          SensitiveDataFilter.containsForbiddenToken(setting.rawValue) ||
          SensitiveDataFilter.containsForbiddenToken(setting.normalizedValue)
      ) {
        throw StateprintException(
            StateprintErrorCode.IMPORT_INVALID,
            "Archive contains disallowed or malformed setting identifier: ${setting.id}",
        )
      }
    }

    val cleanPayload = SensitiveDataFilter.filterPayload(payload)
    val sourceSnapshotId = m.optString("snapshotId", "")
    val snapshotName = DomainValidators.validateSnapshotName(m.optString("snapshotName", "Imported"))
    val duplicate =
        sourceSnapshotId.isNotBlank() && snapshotRepository.getSnapshot(sourceSnapshotId) != null
    val localId =
        if (duplicate || sourceSnapshotId.isBlank()) "snap-${UUID.randomUUID()}"
        else DomainValidators.validateSnapshotId(sourceSnapshotId)

    val dpObj = m.optJSONObject("deviceProfile")
    val sourceProfile =
        SensitiveDataFilter.validateDeviceProfile(
            DeviceProfile(
                manufacturer = dpObj?.optString("manufacturer", "Unknown") ?: "Unknown",
                model = dpObj?.optString("model", "Unknown") ?: "Unknown",
                deviceProduct = dpObj?.optString("deviceProduct", "Unknown") ?: "Unknown",
                androidRelease = dpObj?.optString("androidRelease", "Unknown") ?: "Unknown",
                sdkLevel = dpObj?.optInt("sdkLevel", 0) ?: 0,
                compatibilitySignature =
                    dpObj?.optString("compatibilitySignature", "imported") ?: "imported",
            )
        )

    val catArr = m.optJSONArray("categories")
    val coverage = mutableListOf<CategoryCoverage>()
    if (catArr != null) {
      for (i in 0 until catArr.length()) {
        val c = catArr.getJSONObject(i)
        coverage.add(
            CategoryCoverage(
                category = SnapshotCategory.valueOf(c.getString("category")),
                captureStatus = CaptureStatus.valueOf(c.getString("captureStatus")),
                recordCount = c.getInt("recordCount"),
                categoryHash = c.getString("categoryHash"),
            )
        )
      }
    }

    val snapshot =
        Snapshot(
            id = localId,
            name = if (duplicate) "$snapshotName (Imported)" else snapshotName,
            description = m.optString("description", "").take(500),
            createdAt = m.optLong("createdAt", System.currentTimeMillis()),
            parentSnapshotId = null,
            parentStatus = ParentLineageStatus.ROOT,
            deviceProfile = sourceProfile,
            schemaVersion = schemaVersion,
            applicationVersion = m.optString("applicationVersion", "1.0"),
            complete = m.optBoolean("complete", true),
            snapshotHash = expectedPlainSha,
            categoryCoverage = coverage,
            tags = listOf("imported"),
            payload = cleanPayload,
        )

    val saved = snapshotRepository.saveSnapshot(snapshot, cleanPayload)
    historyRepository.recordActivity(
        ActivityRecord(
            id = "act-${UUID.randomUUID()}",
            timestamp = System.currentTimeMillis(),
            type = ActivityType.IMPORT_COMPLETED,
            title = "Imported encrypted snapshot '${saved.name}'",
            status = "COMPLETED",
            relatedSnapshotId = saved.id,
            relatedSessionId = null,
            details = "Imported without modifying device configuration",
        )
    )
    return saved
  }
}
