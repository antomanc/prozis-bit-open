# Keep protocol names out of the obfuscation surface for easier field debugging.
-keep class com.antomanc.bit.data.ScaleProtocol { *; }
-keep class com.antomanc.bit.data.ModelsKt { *; }

# DataStore / coroutines are already consumer-proguard compliant.
-dontwarn org.jetbrains.annotations.**
