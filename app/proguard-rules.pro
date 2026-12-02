# ==============================================================================
# ShareFlow Production R8 Full Mode / ProGuard Configuration
# Aggressive code shrinking, DEX compaction, and resource optimization while
# strictly preserving all essential Android components, Room, DataStore, FCM,
# Coroutines, Lifecycle, CameraX, Media3, Biometric, Coil, and OkHttp.
# ==============================================================================

-allowaccessmodification
-mergeinterfacesaggressively
-repackageclasses 'sf'

# Preserve compact stack-trace locations + runtime annotations required by Compose & Room
-keepattributes SourceFile,LineNumberTable,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,RuntimeVisibleTypeAnnotations,AnnotationDefault,Exceptions
-renamesourcefileattribute SourceFile

# ------------------------------------------------------------------------------
# 1. Essential Android Framework & Manifest-Referenced Entrypoints
# Keep only instantiation constructors so R8 Full Mode can inline/shrink helpers.
# ------------------------------------------------------------------------------
-keep public class * extends android.app.Application {
    public <init>();
}
-keep public class * extends android.app.Activity {
    public <init>();
}
-keep public class * extends android.app.Service {
    public <init>();
}
-keep public class * extends android.content.BroadcastReceiver {
    public <init>();
}
-keep public class * extends android.content.ContentProvider {
    public <init>();
}

-keepclasseswithmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Explicit ShareFlow Manifest Entry Points (constructors + required service hooks only)
-keep class com.example.ShareFlowApplication { public <init>(); }
-keep class com.example.MainActivity { public <init>(); }
-keep class com.example.shareflow.ui.viewer.ApkInstallIntentActivity { public <init>(); }
-keep class com.example.shareflow.data.update.fcm.ShareFlowFirebaseMessagingService {
    public <init>();
    public void onNewToken(java.lang.String);
    public void onMessageReceived(com.google.firebase.messaging.RemoteMessage);
}
-keep class com.example.shareflow.network.transfer.TransferForegroundService { public <init>(); }
-keep class com.example.shareflow.media.music.ShareFlowMediaSessionService { public <init>(); }
-keep class com.example.shareflow.network.nfc.ShareFlowNfcHceService { public <init>(); }
-keep class com.example.shareflow.data.apps.PackageInstallStatusReceiver { public <init>(); }
-keep class androidx.core.content.FileProvider { public <init>(); }
-keep class androidx.core.splashscreen.** { *; }

# Keep @Keep annotated symbols, Parcelable CREATORs, and Enum reflection methods
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep <fields>;
    @androidx.annotation.Keep <methods>;
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# ------------------------------------------------------------------------------
# 2. Room Database Integrity (let R8 strip unused DAO methods & inline queries)
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase {
    void <init>();
}
-keep class com.example.shareflow.data.local.database.*_Impl {
    void <init>();
}
-keep class * extends androidx.room.migration.Migration {
    void migrate(androidx.sqlite.db.SupportSQLiteDatabase);
}
-dontwarn androidx.room.paging.**

# ------------------------------------------------------------------------------
# 3. Firebase Cloud Messaging & Play Services (uses AAR consumer rules + precision)
# ------------------------------------------------------------------------------
-keep class com.google.firebase.provider.FirebaseInitProvider {
    public <init>();
}
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    java.util.List getComponents();
}
-keep class com.google.firebase.messaging.FirebaseMessagingService {
    public <init>();
}
-keep class * extends com.google.firebase.messaging.FirebaseMessagingService {
    public <init>();
}
-keep class com.google.android.gms.common.annotation.KeepName
-keep @com.google.android.gms.common.annotation.KeepName class * { *; }
-keepclassmembers class * {
    @com.google.android.gms.common.annotation.KeepName <fields>;
    @com.google.android.gms.common.annotation.KeepName <methods>;
}
-keepclassmembers class * extends com.google.android.gms.common.internal.safeparcel.AbstractSafeParcelable {
    public static final *** CREATOR;
}
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# ------------------------------------------------------------------------------
# 4. AndroidX Startup, Lifecycle, ViewModel, SavedState & DataStore Protobuf
# Keep only DataStore GeneratedMessageLite <fields> (matches official AAR rule)
# so R8 can strip unused Protobuf builders, getters, and reflection stubs.
# ------------------------------------------------------------------------------
-keep class * implements androidx.startup.Initializer {
    public <init>();
}
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>();
    <init>(android.app.Application);
    <init>(androidx.lifecycle.SavedStateHandle);
}
-keep class * implements androidx.lifecycle.DefaultLifecycleObserver { *; }
-keep class * implements androidx.lifecycle.LifecycleEventObserver { *; }
-keep class * implements androidx.savedstate.SavedStateRegistry$AutoRecreated {
    public <init>();
}
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# ------------------------------------------------------------------------------
# 5. Kotlin Coroutines & ServiceLoader Reflection Metadata
# ------------------------------------------------------------------------------
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory {
    public <init>();
}

# ------------------------------------------------------------------------------
# 6. Media3, CameraX, Biometric, Coil & OkHttp
# Library AARs supply their own exact consumer ProGuard rules; keep only runtime
# providers/components without wildcard { *; } rules that block R8 shrinking.
# ------------------------------------------------------------------------------
-keep class * extends androidx.media3.session.MediaSessionService {
    public <init>();
}
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider {
    public <init>();
}
-keep class * implements androidx.camera.core.CameraXConfig$Provider {
    public <init>();
}
-dontwarn androidx.media3.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# ------------------------------------------------------------------------------
# 7. Release Performance & Binary Size: Strip Debug Logs & Kotlin Intrinsics Strings
# Preserves Log.w and Log.e for genuine runtime error diagnostics.
# ------------------------------------------------------------------------------
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void checkNotNullParameter(java.lang.Object, java.lang.String);
    public static void checkParameterIsNotNull(java.lang.Object, java.lang.String);
    public static void checkNotNullExpressionValue(java.lang.Object, java.lang.String);
    public static void checkExpressionValueIsNotNull(java.lang.Object, java.lang.String);
    public static void checkReturnedValueIsNotNull(java.lang.Object, java.lang.String);
    public static void checkFieldIsNotNull(java.lang.Object, java.lang.String);
    public static void checkNotNull(java.lang.Object, java.lang.String);
}
