# Retrofit + kotlinx.serialization DTOs
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.budgetpulse.app.**$$serializer { *; }
-keepclassmembers class com.budgetpulse.app.** { *** Companion; }
-keepclasseswithmembers class com.budgetpulse.app.** { kotlinx.serialization.KSerializer serializer(...); }
