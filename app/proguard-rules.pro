# Add project specific ProGuard rules here.

# Keep OpenCV native methods
-keep class org.opencv.** { *; }
-keepclassmembers class org.opencv.** { *; }

# Keep Kotlin coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# Keep Compose
-keep class androidx.compose.** { *; }

# Keep Billing
-keep class com.android.vending.billing.** { *; }

# Keep exception info for debugging
-keepattributes SourceFile,LineNumberTable
-keep public class * extends java.lang.Exception

# iText and SpongyCastle Rules
-dontwarn com.itextpdf.**
-dontwarn org.spongycastle.**
-keep class com.itextpdf.** { *; }
-keep class org.spongycastle.** { *; }
