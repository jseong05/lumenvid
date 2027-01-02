# lumenvid R8 / ProGuard rules (Phase 8 release readiness).
# AGP + androidx consumer rules cover most libraries; these are the additions
# this app actually needs. Keep the file commented — every rule has a reason.

# ---- WebView JavaScript bridge ----
# The IFrame-API bridge methods are invoked reflectively from JS; without this
# R8 renames/removes them and the player loses play/pause/seek/state events.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# ---- kotlinx.serialization (backup codec, local queue persistence) ----
# Official upstream rules: keep serializers + Companion serializer() factories.
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class com.lumenvid.**$$serializer { *; }
-keepclassmembers class com.lumenvid.** {
    *** Companion;
}
-keepclasseswithmembers class com.lumenvid.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---- Room ----
# Room's generated implementations are kept by its consumer rules; the database
# subclass is constructed reflectively by the builder.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-dontwarn androidx.room.paging.**

# ---- Hilt / Dagger ----
# Ships with consumer rules; component metadata attributes are enough.
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*

# ---- Coil ----
-dontwarn coil.**

# ---- Media3 / ExoPlayer ----
-dontwarn androidx.media3.**

# ---- Kotlin coroutines ----
-dontwarn kotlinx.coroutines.**
