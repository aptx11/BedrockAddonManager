# Proguard rules for BedrockAddonManager
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.bedrock.addonsmanager.data.model.** { *; }
-keep class com.bedrock.addonsmanager.core.curseforge.model.** { *; }
