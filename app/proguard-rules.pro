# Proguard rules for BedrockAddonManager
-keepattributes *Annotation*
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.levimc.addonmanager.data.model.** { *; }
