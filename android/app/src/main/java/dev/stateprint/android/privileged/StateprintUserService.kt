package dev.stateprint.android.privileged

import android.content.Context
import androidx.annotation.Keep
import kotlin.system.exitProcess

/**
 * Privileged Shizuku UserService running in a separate :privileged process (UID 2000 or UID 0).
 * Must never contain database, Keystore, or UI logic.
 */
@Keep
class StateprintUserService : IStateprintUserService.Stub {
  private val controller: PrivilegedServiceController

  @Keep
  constructor() {
    controller = PrivilegedServiceController(null)
  }

  @Keep
  constructor(context: Context) {
    controller = PrivilegedServiceController(context)
  }

  override fun getRuntimeInfo(): String = controller.getRuntimeInfoJson()

  override fun getCapabilities(): String = controller.getCapabilitiesJson()

  override fun inspectSystemSettings(category: String?, cursor: String?): String =
      controller.inspectSystemSettingsJson(category, cursor)

  override fun inspectPackages(cursor: String?, pageSize: Int): String =
      controller.inspectPackagesJson(cursor, pageSize)

  override fun inspectAppOps(packageName: String?): String =
      controller.inspectAppOpsJson(packageName)

  override fun applyAllowedSetting(
      operationId: String?,
      value: String?,
      expectedCurrentValue: String?,
  ): String = controller.applyAllowedSettingJson(operationId, value, expectedCurrentValue)

  override fun verifyOperation(operationId: String?, expectedValue: String?): String =
      controller.verifyOperationJson(operationId, expectedValue)

  override fun cancelOperation(operationId: String?): String =
      controller.cancelOperationJson(operationId)

  override fun destroy() {
    exitProcess(0)
  }
}
