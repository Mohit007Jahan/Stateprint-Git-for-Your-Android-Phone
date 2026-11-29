# Stateprint ProGuard / R8 Rules
-keep class dev.stateprint.android.privileged.StateprintUserService { *; }
-keep class dev.stateprint.android.privileged.IStateprintUserService** { *; }
-keep class dev.stateprint.android.bridge.** { *; }
-keep class rikka.shizuku.** { *; }
-keep class rikka.sui.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }
-dontwarn java.lang.invoke.StringConcatFactory
