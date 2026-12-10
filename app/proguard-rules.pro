# Keep rules for release builds.

# kotlinx.serialization for the JSON export/import DTOs.
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.elvisgastelum.einkpomodoro.data.portability.**$$serializer { *; }
-keepclassmembers class com.elvisgastelum.einkpomodoro.data.portability.** { *** Companion; }
-keepclasseswithmembers class com.elvisgastelum.einkpomodoro.data.portability.** {
    kotlinx.serialization.KSerializer serializer(...);
}
