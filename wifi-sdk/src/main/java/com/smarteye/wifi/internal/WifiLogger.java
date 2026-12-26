package com.smarteye.wifi.internal;

import android.util.Log;

/**
 * SDK 内部日志工具（可通过 {@link com.smarteye.wifi.WifiConnector#setLogEnabled(boolean)} 开关）。
 */
public final class WifiLogger {

    private static final String TAG = "SmartEyeWifi";
    private static volatile boolean enabled = true;

    private WifiLogger() {
    }

    public static void setEnabled(boolean isEnabled) {
        enabled = isEnabled;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static void d(String message) {
        if (enabled) {
            Log.d(TAG, message);
        }
    }

    public static void i(String message) {
        if (enabled) {
            Log.i(TAG, message);
        }
    }

    public static void w(String message) {
        if (enabled) {
            Log.w(TAG, message);
        }
    }

    public static void e(String message, Throwable throwable) {
        if (enabled) {
            if (throwable != null) {
                Log.e(TAG, message, throwable);
            } else {
                Log.e(TAG, message);
            }
        }
    }
}
