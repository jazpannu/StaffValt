# Rules for the shrunk release build, on top of proguard-android-optimize.txt.
# The libraries the app uses (Room, SQLCipher, WorkManager, ML Kit, OkHttp) ship their own.

# Keep line numbers so crash reports in Play Console point at the right line. The mapping file in
# the bundle restores the original file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# OkHttp can use these other TLS providers when an app adds them. This app uses Android's own.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**

# ML Kit (the document scanner) creates these classes by name through their empty constructor.
# Its own rules keep only the class, so without this the scan button crashes the app.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
