# Shrink and optimise, but keep class and method names: the size win comes from dropping unused
# AndroidX code, not from renaming, and readable stack traces matter more in a sideloaded app
# where crash reports arrive as screenshots.
-dontobfuscate

# libvlc calls these classes by name from native code.
-keep class org.videolan.libvlc.** { *; }
-keep class org.videolan.** { *; }

# TV cleanup's ADB client (vendor/libadb-android): conscrypt-android is called from native code and looks up its own
# classes by name; BouncyCastle's provider registers its algorithms by class name.
-keep class org.conscrypt.** { *; }
-keep class org.bouncycastle.jcajce.provider.** { *; }
-keep class org.bouncycastle.jce.provider.** { *; }
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn com.android.org.conscrypt.**
-dontwarn org.apache.harmony.xnet.provider.jsse.**
