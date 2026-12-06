# CyberNautiKit — regole per la build ottimizzata (R8)

-keepattributes Signature,*Annotation*,InnerClasses,EnclosingMethod,Exceptions

# PDFBox-Android: carica font e risorse per nome
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.gemalto.jp2.**

# SDK Anthropic (Claude) e Jackson: l'SDK include già le sue regole per R8 (META-INF/proguard)
-dontwarn com.fasterxml.jackson.**
-dontwarn com.anthropic.**

# OkHttp / Okio
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Classi Java presenti sul desktop ma non su Android, citate da librerie
-dontwarn java.lang.management.**
-dontwarn javax.naming.**
-dontwarn org.slf4j.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.annotation.**

# Suggerite da R8: classi della JVM desktop non presenti su Android
-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn java.lang.reflect.AnnotatedType
