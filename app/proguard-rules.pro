# Keep kotlinx.serialization DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class ir.muse.app.** {
    *** Companion;
}
-keepclasseswithmembers class ir.muse.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class ir.muse.app.data.** { *; }
-keepclassmembers class ir.muse.app.core.network.** { *; }
-keepclassmembers enum ir.muse.app.domain.model.** { *; }

# Media3
-keep class androidx.media3.** { *; }
