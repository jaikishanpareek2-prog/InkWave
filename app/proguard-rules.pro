# InkWave release shrinking rules (R8). Keep everything that is loaded by name or from native code.
-keep class com.inkwave.app.** { *; }

# PDF engine
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn com.gemalto.jp2.**

# OCR engine (native code)
-keep class com.googlecode.tesseract.android.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

# Encryption and signing (loaded by name)
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, RuntimeVisibleAnnotations
-dontwarn javax.**
-dontwarn java.awt.**
-dontwarn org.apache.**
-dontwarn org.slf4j.**
-ignorewarnings

# Readable crash notes while we test the shrinker
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# WorkManager and Room: the database class is created by name when the app starts
-keep class androidx.work.** { *; }
-keep class androidx.room.** { *; }
-keep class androidx.room3.** { *; }
-keep class androidx.sqlite.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class **_Impl { *; }
-keep class androidx.startup.** { *; }
-keep class * extends androidx.startup.Initializer { *; }

# Google sign in and Drive
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**
-keep class com.google.api.** { *; }
-dontwarn com.google.api.**

# On device person segmentation (TensorFlow Lite, native code)
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.ai.edge.litert.**

# Page finding (native code)
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**
