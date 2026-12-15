# libXray / gobind
-keep class go.** { *; }
-keep class libXray.** { *; }
-keep class hev.htproxy.** { *; }

# Kotlinx serialization
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.zenvyra.app.**$$serializer { *; }
-keepclassmembers class com.zenvyra.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.zenvyra.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# JNI / reflection entry points that must survive R8
-keep class com.tencent.mmkv.** { *; }
-keep class com.zenvyra.app.service.** { *; }
-keep class com.zenvyra.app.tile.** { *; }
-keep class com.zenvyra.app.work.** { *; }
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }
-dontwarn go.**
-dontwarn libXray.**

# AIDL interfaces (UI process ↔ :vpn process). Stripping these breaks multi-process IPC.
-keep class com.zenvyra.app.service.IVpnService { *; }
-keep class com.zenvyra.app.service.IVpnService$Stub { *; }
-keep class com.zenvyra.app.service.IVpnService$Stub$Proxy { *; }
-keep class com.zenvyra.app.service.IVpnStateListener { *; }
-keep class com.zenvyra.app.service.IVpnStateListener$Stub { *; }
-keep class com.zenvyra.app.service.IVpnStateListener$Stub$Proxy { *; }
-keepclassmembers class * implements android.os.IInterface {
    public static *** asInterface(android.os.IBinder);
}

# Compose / lifecycle used from notification / WorkManager entry points
-keep class * extends android.app.Service { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class * extends androidx.work.Worker { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# ML Kit barcode (QR import)
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-keep class com.google.android.gms.internal.mlkit_vision_barcode.** { *; }
