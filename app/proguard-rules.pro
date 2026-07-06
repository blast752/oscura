# --- ML Kit text recognition (bundled model, partly accessed via JNI) ---
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Everything else is plain Kotlin with no reflection; R8 handles it with the
# consumer rules shipped by AndroidX, Compose, and ML Kit.
