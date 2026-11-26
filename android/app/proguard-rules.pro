# Keep Retrofit & Gson models
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.specialoccasion.reminder.data.remote.dto.** { *; }

# Keep Room entities
-keep class com.specialoccasion.reminder.data.local.entity.** { *; }

# OkHttp / Retrofit
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
