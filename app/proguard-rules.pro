# kotlinx.serialization : conserver les sérialiseurs générés.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class fr.hydroscope.**$$serializer { *; }
-keepclassmembers class fr.hydroscope.** { *** Companion; }
-keepclasseswithmembers class fr.hydroscope.** { kotlinx.serialization.KSerializer serializer(...); }

# OkHttp
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Journalisation : retirer les logs de débogage en release.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
