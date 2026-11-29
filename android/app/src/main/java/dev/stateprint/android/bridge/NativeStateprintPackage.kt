package dev.stateprint.android.bridge

import com.facebook.react.BaseReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.module.model.ReactModuleInfo
import com.facebook.react.module.model.ReactModuleInfoProvider

class NativeStateprintPackage : BaseReactPackage() {

  override fun getModule(name: String, reactContext: ReactApplicationContext): NativeModule? {
    return if (name == NativeStateprintModule.NAME) {
      NativeStateprintModule(reactContext)
    } else {
      null
    }
  }

  override fun getReactModuleInfoProvider(): ReactModuleInfoProvider {
    return ReactModuleInfoProvider {
      mapOf(
          NativeStateprintModule.NAME to
              ReactModuleInfo(
                  NativeStateprintModule.NAME,
                  NativeStateprintModule::class.java.name,
                  false,
                  false,
                  false,
                  true,
              )
      )
    }
  }
}
