package com.smarteye.wifi.model;

import android.net.wifi.WifiManager;

/**
 * Wi-Fi 硬件开关状态枚举。
 */
public enum WifiState {
    DISABLED,
    DISABLING,
    ENABLED,
    ENABLING,
    UNKNOWN;

    /**
     * 将系统 {@link WifiManager#WIFI_STATE_ENABLED} 等整型状态映射为枚举。
     *
     * @param wifiState 系统 Wi-Fi 状态值
     * @return 对应的 {@link WifiState}
     */
    public static WifiState fromSystemState(int wifiState) {
        switch (wifiState) {
            case WifiManager.WIFI_STATE_DISABLED:
                return DISABLED;
            case WifiManager.WIFI_STATE_DISABLING:
                return DISABLING;
            case WifiManager.WIFI_STATE_ENABLED:
                return ENABLED;
            case WifiManager.WIFI_STATE_ENABLING:
                return ENABLING;
            default:
                return UNKNOWN;
        }
    }
}
