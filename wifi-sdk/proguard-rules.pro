# Proguard rules for :wifi-sdk release build
-keep class com.smarteye.wifi.WifiConnector { *; }
-keep class com.smarteye.wifi.model.** { *; }
-keep class com.smarteye.wifi.callback.** { *; }
-keepclassmembers enum com.smarteye.wifi.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepattributes Signature,InnerClasses,EnclosingMethod
