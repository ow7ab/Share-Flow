# ==============================================================================
# ShareFlow Production R8 Full Mode / ProGuard Configuration
# Aggressive code shrinking, DEX compaction, and resource optimization while
# strictly preserving all essential Android components, Room, DataStore, FCM,
# Coroutines, Lifecycle, CameraX, Media3, Biometric, Coil, Lottie, and OkHttp.
# ==============================================================================

# Aggressive R8 Full Mode optimization passes & DEX size compaction
-optimizationpasses 5
-allowaccessmodification
-mergeinterfacesaggressively
-repackageclasses 'sf'

# Preserve stack-trace line numbers & generic/annotation metadata required by R8 Full Mode
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*,Exceptions
-renamesourcefileattribute SourceFile

# ------------------------------------------------------------------------------
# 1. Essential Android Framework & Manifest-Referenced Components (R8 Full Mode Safe)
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

# Preserve XML-inflated View constructors (Media3 PlayerView, CameraX PreviewView, Splash)
-keepclasseswithmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Explicit ShareFlow Manifest Entry Points
-keep public class com.example.ShareFlowApplication { *; }
-keep public class com.example.MainActivity { *; }
-keep public class com.example.shareflow.ui.viewer.ApkInstallIntentActivity { *; }
-keep public class com.example.shareflow.data.update.fcm.ShareFlowFirebaseMessagingService { *; }
-keep public class com.example.shareflow.network.transfer.TransferForegroundService { *; }
-keep public class com.example.shareflow.media.music.ShareFlowMediaSessionService { *; }
-keep public class com.example.shareflow.network.nfc.ShareFlowNfcHceService { *; }
-keep public class com.example.shareflow.data.apps.PackageInstallStatusReceiver { *; }
-keep public class androidx.core.content.FileProvider { *; }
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
# 2. Room Database Integrity (Database, Generated *_Impl, DAOs, Entities, Converters)
# ------------------------------------------------------------------------------
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class * extends androidx.room.RoomDatabase$Callback { *; }
-keep class * extends androidx.room.migration.Migration { *; }
-keep class **.*_Impl extends androidx.room.RoomDatabase { *; }
-keep class com.example.shareflow.data.local.database.**_Impl { *; }
-keep @androidx.room.Database class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep @androidx.room.Dao abstract class * { *; }
-keep @androidx.room.Entity class * {
    <fields>;
    <init>(...);
}
-keepclassmembers class * {
    @androidx.room.TypeConverter <methods>;
    @androidx.room.Embedded <fields>;
    @androidx.room.Relation <fields>;
    @androidx.room.ColumnInfo <fields>;
    @androidx.room.PrimaryKey <fields>;
}
-keep class androidx.room.RoomMasterTable { *; }
-keep interface androidx.sqlite.db.SupportSQLiteOpenHelper$Factory { *; }
-dontwarn androidx.room.paging.**

# ------------------------------------------------------------------------------
# 3. Firebase Cloud Messaging & Play Services Integrity
# Precision rules preserve registrars & messaging without blocking R8 tree-shaking.
# ------------------------------------------------------------------------------
-keep class com.google.firebase.provider.FirebaseInitProvider { *; }
-keep class * implements com.google.firebase.components.ComponentRegistrar {
    <init>();
    java.util.List getComponents();
}
-keep class com.google.firebase.messaging.FirebaseMessaging { *; }
-keep class com.google.firebase.messaging.FirebaseMessagingService { *; }
-keep class * extends com.google.firebase.messaging.FirebaseMessagingService { *; }
-keep class com.google.firebase.messaging.RemoteMessage { *; }
-keep class com.google.firebase.messaging.RemoteMessage$* { *; }
-keep class com.google.firebase.messaging.FirebaseMessagingRegistrar { *; }
-keep class com.google.firebase.installations.FirebaseInstallationsRegistrar { *; }
-keep class com.google.firebase.datatransport.TransportRegistrar { *; }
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
# ------------------------------------------------------------------------------
-keep class * implements androidx.startup.Initializer {
    <init>();
}
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>();
    <init>(android.app.Application);
    <init>(androidx.lifecycle.SavedStateHandle);
}
-keep class * implements androidx.lifecycle.DefaultLifecycleObserver { *; }
-keep class * implements androidx.lifecycle.LifecycleEventObserver { *; }
-keep class * implements androidx.savedstate.SavedStateRegistry$AutoRecreated {
    <init>();
}
-keep class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# ------------------------------------------------------------------------------
# 5. Kotlin Coroutines & ServiceLoader Reflection Metadata (R8 Full Mode Safe)
# ------------------------------------------------------------------------------
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keep class kotlinx.coroutines.android.AndroidDispatcherFactory {
    <init>();
}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# ------------------------------------------------------------------------------
# 6. Precision Keep Rules for Media3, CameraX, Biometric, Coil, Lottie & OkHttp
# ------------------------------------------------------------------------------
-keep class androidx.media3.session.MediaSessionService { *; }
-keep class * extends androidx.media3.session.MediaSessionService { *; }
-keep class androidx.media3.exoplayer.DefaultRenderersFactory { *; }
-keep class androidx.media3.ui.PlayerView { *; }
-keep class androidx.camera.camera2.Camera2Config$DefaultProvider { *; }
-keep class * implements androidx.camera.core.CameraXConfig$Provider {
    <init>();
}
-keep class androidx.camera.view.PreviewView { *; }
-keep class androidx.biometric.BiometricPrompt { *; }
-keep class androidx.biometric.BiometricPrompt$* { *; }
-keep class coil.fetch.Fetcher$Factory { *; }
-keep class coil.decode.Decoder$Factory { *; }
-keep class com.airbnb.lottie.value.** { *; }
-keep class com.airbnb.lottie.model.** { *; }
-keep class okhttp3.internal.publicsuffix.PublicSuffixDatabase { *; }
-dontwarn com.airbnb.lottie.**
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
