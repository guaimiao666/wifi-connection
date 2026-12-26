package com.smarteye.wifi.model;

import java.util.Locale;

/**
 * Wi-Fi 加密类型枚举。
 */
public enum WifiSecurityType {
    OPEN,
    WEP,
    WPA,
    WPA2,
    WPA3,
    WPA_WPA2,
    EAP,
    UNKNOWN;

    /**
     * 根据系统 {@link android.net.wifi.ScanResult#capabilities} 字符串解析加密类型。
     *
     * @param capabilities 系统扫描结果中的能力描述字符串
     * @return 解析出的 {@link WifiSecurityType}
     */
    public static WifiSecurityType fromCapabilities(String capabilities) {
        if (capabilities == null) {
            return OPEN;
        }
        String upper = capabilities.trim().toUpperCase(Locale.US);
        if (upper.isEmpty()) {
            return OPEN;
        }
        if (upper.contains("SAE") || upper.contains("WPA3")) {
            return WPA3;
        }
        if (upper.contains("EAP")) {
            return EAP;
        }
        boolean hasWpa2 = upper.contains("WPA2") || upper.contains("RSN");
        boolean hasWpa1 = upper.contains("WPA-") || upper.contains("[WPA]");
        if (hasWpa2 && hasWpa1) {
            return WPA_WPA2;
        }
        if (hasWpa2) {
            return WPA2;
        }
        if (hasWpa1 || upper.contains("WPA")) {
            return WPA;
        }
        if (upper.contains("WEP")) {
            return WEP;
        }
        return OPEN;
    }

    /**
     * 当前加密类型是否需要密码。
     *
     * @return 非开放网络返回 {@code true}，{@link #OPEN} 返回 {@code false}
     */
    public boolean isPasswordRequired() {
        return this != OPEN;
    }
}
