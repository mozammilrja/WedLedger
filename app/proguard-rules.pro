# Navigation routes and stored JSON are read back through generated serializers.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers class **$$serializer { *; }
-keepclasseswithmembers class com.wedledger.** { kotlinx.serialization.KSerializer serializer(...); }
# SQLCipher is called from native code.
-keep class net.zetetic.database.** { *; }
# ML Kit creates these by name when the app starts; R8 would remove their constructors and the release would crash before its first screen.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.mlkit.vision.text.** { *; }
