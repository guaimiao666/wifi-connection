package com.smarteye.wifi.model;

/**
 * SDK 统一错误码定义。
 */
public final class WifiErrorCode {

    /** 参数非法（如 SSID 为空、密码长度不符合规范、BSSID 格式错误等）。 */
    public static final int ERR_INVALID_PARAM = 1001;

    /** Wi-Fi 开关未开启。 */
    public static final int ERR_WIFI_DISABLED = 1002;

    /** 缺少必要的运行时权限（如 ACCESS_FINE_LOCATION）。 */
    public static final int ERR_PERMISSION_DENIED = 1003;

    /** 系统定位服务未开启（Android 6.0+ 扫描 Wi-Fi 与读取 SSID 必需）。 */
    public static final int ERR_LOCATION_DISABLED = 1004;

    /** Wi-Fi 扫描启动失败或超时（可能受 Android 9+ 扫描频率限制）。 */
    public static final int ERR_SCAN_FAILED = 1005;

    /** 添加 Wi-Fi 网络配置失败（Legacy API addNetwork 返回 -1）。 */
    public static final int ERR_ADD_NETWORK_FAILED = 2001;

    /** 启用 Wi-Fi 网络失败（Legacy API enableNetwork 返回 false）。 */
    public static final int ERR_ENABLE_NETWORK_FAILED = 2002;

    /** 认证失败（通常是密码错误）。 */
    public static final int ERR_AUTH_FAILED = 2003;

    /** 连接超时。 */
    public static final int ERR_TIMEOUT = 2004;

    /** 用户取消/拒绝连接，或目标网络不可用（Android 10+ onUnavailable）。 */
    public static final int ERR_USER_REJECTED_OR_UNAVAILABLE = 2005;

    /** 添加系统建议网络失败（WifiNetworkSuggestion）。 */
    public static final int ERR_SUGGESTION_FAILED = 2006;

    /** 连接请求已被主动取消或被新请求抢占。 */
    public static final int ERR_CANCELLED = 2007;

    /** 当前系统版本或连接模式不支持该加密类型。 */
    public static final int ERR_UNSUPPORTED_SECURITY = 2008;

    /** 内部未知异常。 */
    public static final int ERR_INTERNAL = 2999;

    private WifiErrorCode() {
        // 工具类禁止实例化
    }

    /**
     * 获取错误码对应的默认说明文案。
     *
     * @param errorCode 错误码常量
     * @return 说明文案
     */
    public static String getMessage(int errorCode) {
        switch (errorCode) {
            case ERR_INVALID_PARAM:
                return "参数非法 (Invalid parameter)";
            case ERR_WIFI_DISABLED:
                return "Wi-Fi 未开启 (Wi-Fi is disabled)";
            case ERR_PERMISSION_DENIED:
                return "缺少定位或 Wi-Fi 权限 (Permission denied)";
            case ERR_LOCATION_DISABLED:
                return "系统定位服务未开启 (Location service disabled)";
            case ERR_SCAN_FAILED:
                return "Wi-Fi 扫描失败或超时 (Scan failed)";
            case ERR_ADD_NETWORK_FAILED:
                return "添加网络配置失败 (Failed to add network)";
            case ERR_ENABLE_NETWORK_FAILED:
                return "启用网络配置失败 (Failed to enable network)";
            case ERR_AUTH_FAILED:
                return "Wi-Fi 认证失败，请检查密码 (Authentication failed)";
            case ERR_TIMEOUT:
                return "连接超时 (Connection timed out)";
            case ERR_USER_REJECTED_OR_UNAVAILABLE:
                return "用户拒绝连接或目标网络不可用 (User rejected or network unavailable)";
            case ERR_SUGGESTION_FAILED:
                return "添加系统建议网络失败 (Network suggestion failed)";
            case ERR_CANCELLED:
                return "连接操作已取消 (Connection cancelled)";
            case ERR_UNSUPPORTED_SECURITY:
                return "当前系统或模式不支持该加密类型 (Unsupported security type)";
            case ERR_INTERNAL:
            default:
                return "内部错误 (Internal error: " + errorCode + ")";
        }
    }
}
