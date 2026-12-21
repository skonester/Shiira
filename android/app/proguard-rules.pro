# Shiira — R8 rules.
#
# Keep this file conservative: every entry here protects something that is reached through
# reflection or generated code. Adding rules costs size, so only add what actually breaks.

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,MethodParameters
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- App entry points & reflection-safe members ------------------------------
# Manifest components (Application, Activities, Services, Providers) are kept
# automatically by AAPT2. Keep ViewModel constructors and enum valueOf/values
# used by DataStore & boot cache deserialization so R8 can shrink dead code.
-keepclassmembers enum com.skonester.shiira.browser.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}

# --- GeckoView WebExtension Messaging ---------------------------------------
# Native messaging runs directly through org.mozilla.geckoview.WebExtension delegates.

# --- Room -------------------------------------------------------------------
# Entities are instantiated by generated code; DAO queries are resolved by name.
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
    @androidx.room.* <fields>;
}
-dontwarn androidx.room.paging.**

# --- Compose ----------------------------------------------------------------
# Compose ships consumer rules; these only silence the reflection warnings.
-dontwarn androidx.compose.**
-keepclassmembers class androidx.compose.runtime.** { *; }

# --- DataStore / Protobuf / SQLite ------------------------------------------
# DataStore Preferences uses bundled protobuf-lite which reflects on generated fields.
-dontwarn androidx.datastore.**
-dontwarn androidx.sqlite.**
-keep class androidx.datastore.** { *; }
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    *;
}

# --- Coroutines / Kotlin ----------------------------------------------------
-dontwarn kotlinx.coroutines.**
-dontwarn org.jetbrains.annotations.**
-keep class kotlin.Metadata { *; }

# --- Mozilla GeckoView ------------------------------------------------------
# GeckoView invokes JNI/native callbacks, Parcelables, and Binder IPC via reflection,
# and pulls in org.yaml:snakeyaml which references desktop java.beans.* classes not in android.jar.
-keep class org.mozilla.geckoview.** { *; }
-keep class org.mozilla.geckoview.**$* { *; }
-keep class org.mozilla.gecko.** { *; }
-keep class org.mozilla.gecko.**$* { *; }
-keep class org.mozilla.geckoview.** extends android.os.Parcelable { *; }
-keep class org.mozilla.geckoview.** extends android.os.Binder { *; }
-keepclasseswithmembernames class org.mozilla.** {
    native <methods>;
}
-dontwarn org.mozilla.**
-dontwarn org.yaml.snakeyaml.**
-dontwarn java.beans.**

# BoofCV (pairing QR codes) is annotated with lombok.Generated, a compile-time-only annotation.
-dontwarn lombok.**
# BoofCV creates image buffers reflectively from their class.
-keep class boofcv.struct.image.** { <init>(...); }
