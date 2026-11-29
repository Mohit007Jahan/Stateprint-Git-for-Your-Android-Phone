package dev.stateprint.android

import android.app.Application
import com.facebook.react.PackageList
import com.facebook.react.ReactApplication
import com.facebook.react.ReactHost
import com.facebook.react.ReactNativeApplicationEntryPoint.loadReactNative
import com.facebook.react.defaults.DefaultReactHost.getDefaultReactHost
import dev.stateprint.android.bridge.NativeDiagnosticsLog
import dev.stateprint.android.bridge.NativeStateprintPackage

class MainApplication : Application(), ReactApplication {

  override val reactHost: ReactHost by lazy {
    getDefaultReactHost(
      context = applicationContext,
      packageList =
        PackageList(this).packages.apply {
          add(NativeStateprintPackage())
        },
    )
  }

  override fun onCreate() {
    super.onCreate()
    NativeDiagnosticsLog.init(this)
    loadReactNative(this)
  }
}
