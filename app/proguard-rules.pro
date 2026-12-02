# Règles ProGuard / R8 de SafeTrack
-keepattributes *Annotation*
-keepattributes SourceFile,LineNumberTable
-keep public class * extends java.lang.Exception

# SQLCipher (bibliothèque native appelée par JNI)
-keep class net.zetetic.database.** { *; }
-keep class net.zetetic.database.sqlcipher.** { *; }
-dontwarn net.zetetic.database.**

# Carte (MapLibre)
-dontwarn org.maplibre.**

# Security crypto / Tink
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
