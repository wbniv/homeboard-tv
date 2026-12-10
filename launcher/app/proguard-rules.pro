# Shrink and optimise, but keep class and method names: the size win comes from dropping unused
# AndroidX code, not from renaming, and readable stack traces matter more in a sideloaded app
# where crash reports arrive as screenshots.
-dontobfuscate

# libvlc calls these classes by name from native code.
-keep class org.videolan.libvlc.** { *; }
-keep class org.videolan.** { *; }
