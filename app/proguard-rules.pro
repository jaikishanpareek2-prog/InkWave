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
