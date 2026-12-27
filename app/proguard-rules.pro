# Proguard rules for BedrockAddonManager

# Preserve generic signatures and annotations for Gson reflection
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes EnclosingMethod
-keepattributes InnerClasses

# Gson
-keep class com.google.gson.stream.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.JsonAdapter <fields>;
}
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# App data models & PackManifest
-keep class com.bedrock.addonsmanager.data.model.** { *; }
-keep class com.bedrock.addonsmanager.data.model.PackManifest { *; }
-keep class com.bedrock.addonsmanager.data.model.PackManifest$** { *; }

# CurseForge API models
-keep class com.bedrock.addonsmanager.core.curseforge.model.** { *; }

# libsu (Root Shell & privileged I/O)
-keep class com.topjohnwu.superuser.** { *; }
-keep interface com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**

# OkHttp / Okio warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn javax.annotation.**
