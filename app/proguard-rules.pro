# KN Explorer — R8 rules (more added in later phases)
-keepattributes *Annotation*

# Archive libraries (optional codecs they reference but we don't use)
-dontwarn org.brotli.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.objectweb.asm.**
-dontwarn org.slf4j.**
-dontwarn javax.**
-dontwarn java.awt.**
-keep class org.apache.commons.compress.** { *; }
-keep class net.lingala.zip4j.** { *; }
-keep class com.github.junrar.** { *; }
-keep class javax.jmdns.** { *; }

# SMB
-keep class com.hierynomus.** { *; }
-keep class com.rapid7.client.** { *; }
-keep class net.engio.mbassy.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn com.hierynomus.**
-dontwarn net.engio.mbassy.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.el.**
-dontwarn java.rmi.**
-dontwarn com.rapid7.**

# Network layer (OkHttp / Okio / NanoHTTPD / WorkManager)
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.openjsse.**
-keep class fi.iki.elonen.** { *; }
-keep class com.kn.explorer.data.transfer.SyncWorker { *; }
