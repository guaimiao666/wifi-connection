package com.smarteye.wifi.model;

/**
 * Wi-Fi 连接模式（主要用于 Android 10 / API 29 及以上版本的策略选择）。
 */
public enum WifiConnectMode {
    /**
     * 自动选择：API 21–28 使用 Legacy WifiConfiguration，API 29+ 默认使用 Specifier 直连模式。
     */
    AUTO,

    /**
     * Android 10+ 使用 {@link android.net.wifi.WifiNetworkSpecifier} 直连模式。
     * 适合连接设备热点/配网 AP 等场景，会弹出系统确认框，断开或进程退出后不会持久化保存。
     */
    SPECIFIER,

    /**
     * Android 10+ 使用 {@link android.net.wifi.WifiNetworkSuggestion} 系统建议模式。
     * 由系统决定何时自动连接并持久化管理，不会强制立即弹窗切换。
     */
    SUGGESTION
}
