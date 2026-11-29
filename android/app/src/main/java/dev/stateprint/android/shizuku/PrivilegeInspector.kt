package dev.stateprint.android.shizuku

import dev.stateprint.android.domain.model.ExecutionIdentity

object PrivilegeInspector {
  const val UID_ROOT = 0
  const val UID_SHELL = 2000

  fun classifyUid(uid: Int): ExecutionIdentity =
      when (uid) {
        UID_ROOT -> ExecutionIdentity.ROOT
        UID_SHELL -> ExecutionIdentity.SHELL
        else -> ExecutionIdentity.NORMAL_APP
      }
}
