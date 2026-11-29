package dev.stateprint.android.privileged

import dev.stateprint.android.domain.model.StateprintErrorCode
import org.json.JSONObject

data class OperationResultJson(
    val schemaVersion: Int = 1,
    val success: Boolean,
    val operationId: String,
    val observedValue: String? = null,
    val errorCode: StateprintErrorCode? = null,
    val message: String,
) {
  fun toJsonString(): String =
      JSONObject()
          .apply {
            put("schemaVersion", schemaVersion)
            put("success", success)
            put("operationId", operationId)
            put("observedValue", observedValue ?: JSONObject.NULL)
            put("errorCode", errorCode?.name ?: JSONObject.NULL)
            put("message", message)
          }
          .toString()
}
