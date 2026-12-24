# A-Kit Release ProGuard / R8 Rules (v1.9.2)
# Optimized for lightweight APK size with zero runtime crashes or reflection breakage.

# Preserve stack trace line numbers & source file hints for CrashLoopBreaker diagnostics
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep Application & all Activities (including Translucent Dialog & Standby Activities)
-keep class com.example.AKitApplication { *; }
-keep class com.example.MainActivity { *; }
-keep class com.example.feature.power.ChargingAodActivity { *; }
-keep class com.example.feature.deskclock.DeskClockActivity { *; }
-keep class com.example.feature.deskclock.widgets.WidgetTextEditActivity { *; }
-keep class com.example.feature.snapclean.SnapCleanCustomTimeActivity { *; }
-keep class com.example.feature.snapclean.SnapCleanTimerOverlayActivity { *; }
-keep class com.example.feature.drop.p2p.P2pShareIntentActivity { *; }
-keep public class * extends android.app.Activity

# Keep all Services (PowerMonitorService, DropServerService, SnapCleanWatcherService, AodNotificationBridgeService)
-keep public class * extends android.app.Service
-keep public class * extends android.service.notification.NotificationListenerService
-keep class com.example.feature.power.PowerMonitorService { *; }
-keep class com.example.feature.drop.DropServerService { *; }
-keep class com.example.feature.drop.p2p.P2pTransferService { *; }
-keep class com.example.feature.snapclean.SnapCleanWatcherService { *; }
-keep class com.example.feature.aod.AodNotificationBridgeService { *; }
-keep class androidx.core.content.FileProvider { *; }

# Keep all BroadcastReceivers & AppWidgetProviders (including Class.forName() widget lookup in DeskClockRepository)
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.appwidget.AppWidgetProvider
-keep class com.example.core.BootReceiver { *; }
-keep class com.example.feature.power.PowerServiceRestartReceiver { *; }
-keep class com.example.feature.snapclean.SnapCleanActionReceiver { *; }
-keep class com.example.feature.drop.p2p.SplitApkInstaller { *; }
-keep class com.example.feature.drop.p2p.InstallResultReceiver { *; }
-keep class com.example.feature.deskclock.widgets.** { *; }
-keep class com.example.feature.power.widgets.** { *; }
-keep class com.example.core.LocaleManagerHelper { *; }

# Keep all WorkManager CoroutineWorker / ListenableWorker subclasses & their (Context, WorkerParameters) constructors
-keep public class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep public class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.core.ServiceWatchdogWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.feature.snapclean.SnapCleanSweepWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.feature.snapclean.SnapCleanContentUriWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.example.feature.update.UpdateCheckWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep Kotlin enums (values(), valueOf(), entries) used for DataStore / SharedPreferences / Widget persistence
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static ** getEntries();
}

# Keep persisted data models, JSON DTOs, and reflection targets
-keep class com.example.data.** { *; }
-keep class com.example.feature.deskclock.DeskClockTheme { *; }
-keep class com.example.feature.deskclock.DeskClockStyle { *; }
-keep class com.example.feature.deskclock.DeskClockDateFormat { *; }
-keep class com.example.feature.deskclock.DeskClockSleepTimer { *; }
-keep class com.example.feature.deskclock.DeskClockPreferences { *; }
-keep class com.example.feature.snapclean.TrackedScreenshot { *; }
-keep class com.example.feature.snapclean.SnapCleanSettings { *; }
-keep class com.example.feature.snapclean.ScreenshotStatus { *; }
-keep class com.example.feature.snapclean.RetentionPolicyOption { *; }
-keep class com.example.feature.power.PowerSettings { *; }
-keep class com.example.feature.power.TelemetrySample { *; }
-keep class com.example.feature.power.ChargingSessionRecord { *; }
-keep class com.example.feature.power.TempUnit { *; }
-keep class com.example.feature.power.BatteryHealthSource { *; }
-keep class com.example.feature.drop.DropSharedFile { *; }
-keep class com.example.feature.drop.DropSharedSnippet { *; }
-keep class com.example.feature.drop.p2p.** { *; }

# Keep hidden Android PowerProfile reflection safe
-dontwarn com.android.internal.os.PowerProfile

# Keep CameraX, AndroidX Startup, WorkManager, DataStore, and ZXing internals clean
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**
-keep class androidx.startup.** { *; }
-keep class androidx.work.impl.** { *; }
-keep class androidx.datastore.preferences.protobuf.** { *; }
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-dontwarn org.bouncycastle.**
-dontwarn javax.annotation.**

# Keep custom Views / RemoteViews widget classes
-keepclassmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}
-keepclassmembers class com.example.R$font { *; }
-keepclassmembers class com.example.R$layout { *; }
-keepclassmembers class com.example.R$xml { *; }
