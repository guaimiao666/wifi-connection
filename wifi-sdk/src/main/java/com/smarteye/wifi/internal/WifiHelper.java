package com.smarteye.wifi.internal;

import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiConnectMode;
import com.smarteye.wifi.model.WifiErrorCode;
import com.smarteye.wifi.model.WifiSecurityType;

import java.util.regex.Pattern;

/**
 * 纯 Java 工具类，负责 SSID/BSSID 处理、信号等级计算、密码校验与安全类型推导。
 * 不依赖 Android Runtime，便于在 JVM 单元测试中直接验证。
 */
public final class WifiHelper {

    public static final String UNKNOWN_SSID = "<unknown ssid>";
    private static final Pattern BSSID_PATTERN =
            Pattern.compile("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$");
    private static final Pattern HEX_PATTERN = Pattern.compile("^[0-9A-Fa-f]+$");
    private static final int MIN_RSSI = -100;
    private static final int MAX_RSSI = -55;

    private WifiHelper() {
    }

    /** 去除 SSID 首尾成对的双引号。 */
    public static String stripQuotes(String ssid) {
        if (ssid == null) {
            return "";
        }
        String result = ssid;
        if (result.length() >= 2 && result.startsWith("\"") && result.endsWith("\"")) {
            result = result.substring(1, result.length() - 1);
        }
        return result;
    }

    /** 为 SSID 添加双引号（Legacy WifiConfiguration 使用）。 */
    public static String quoteSsid(String ssid) {
        String clean = stripQuotes(ssid);
        return "\"" + clean + "\"";
    }

    /** 判断 SSID 是否有效（非空且不是系统占位符）。 */
    public static boolean isValidSsid(String ssid) {
        String clean = stripQuotes(ssid).trim();
        return !clean.isEmpty() && !UNKNOWN_SSID.equalsIgnoreCase(clean);
    }

    /** 判断 BSSID 格式是否合法（AA:BB:CC:DD:EE:FF）。 */
    public static boolean isValidBssid(String bssid) {
        return bssid != null && BSSID_PATTERN.matcher(bssid.trim()).matches();
    }

    /** 判断是否为十六进制 WEP 密钥（10 / 26 / 58 位）。 */
    public static boolean isHexWepKey(String key) {
        if (key == null) {
            return false;
        }
        int len = key.length();
        return (len == 10 || len == 26 || len == 58) && HEX_PATTERN.matcher(key).matches();
    }

    /** 判断 WEP 密钥是否合法（ASCII 5/13/29 位 或 Hex 10/26/58 位）。 */
    public static boolean isValidWepKey(String key) {
        if (key == null) {
            return false;
        }
        int len = key.length();
        if (len == 5 || len == 13 || len == 29) {
            return true;
        }
        return isHexWepKey(key);
    }

    /** 判断是否为 64 位十六进制 WPA PSK。 */
    public static boolean isHexPsk(String password) {
        return password != null && password.length() == 64 && HEX_PATTERN.matcher(password).matches();
    }

    /** 将 {@link android.net.wifi.WifiInfo#getIpAddress()} 的小端整型 IP 转为点分十进制字符串。 */
    public static String intToIp(int ipAddress) {
        return (ipAddress & 0xFF) + "."
                + ((ipAddress >> 8) & 0xFF) + "."
                + ((ipAddress >> 16) & 0xFF) + "."
                + ((ipAddress >> 24) & 0xFF);
    }

    /**
     * 计算信号强度等级（与 Android 原生 {@code WifiManager.calculateSignalLevel(rssi, numLevels)} 算法一致）。
     * 使用纯 Java 实现以兼容 API 21–30 且可直接在 JVM 上单测。
     */
    public static int calculateSignalLevel(int rssi, int numLevels) {
        if (numLevels <= 1) {
            return 0;
        }
        if (rssi <= MIN_RSSI) {
            return 0;
        } else if (rssi >= MAX_RSSI) {
            return numLevels - 1;
        } else {
            float inputRange = (MAX_RSSI - MIN_RSSI);
            float outputRange = (numLevels - 1);
            return (int) ((float) (rssi - MIN_RSSI) * outputRange / inputRange);
        }
    }

    /**
     * 解析最终生效的加密类型。
     * 优先级：显式指定 &gt; 扫描结果推断 &gt; 根据是否提供密码兜底推断（无密码 OPEN，有密码 WPA2）。
     */
    public static WifiSecurityType resolveEffectiveSecurityType(
            WifiConnectConfig config, WifiSecurityType scannedType) {
        if (config != null && config.getSecurityType() != null
                && config.getSecurityType() != WifiSecurityType.UNKNOWN) {
            return config.getSecurityType();
        }
        if (scannedType != null && scannedType != WifiSecurityType.UNKNOWN) {
            return scannedType;
        }
        String password = config == null ? null : config.getPassword();
        return (password == null || password.isEmpty())
                ? WifiSecurityType.OPEN
                : WifiSecurityType.WPA2;
    }

    /**
     * 校验连接配置参数及与目标系统版本/模式的兼容性。
     */
    public static ValidationResult validateConfig(
            WifiConnectConfig config, WifiSecurityType effectiveType, int sdkInt) {
        if (config == null) {
            return ValidationResult.fail(WifiErrorCode.ERR_INVALID_PARAM, "连接配置不能为空");
        }
        if (!isValidSsid(config.getSsid())) {
            return ValidationResult.fail(WifiErrorCode.ERR_INVALID_PARAM, "SSID 不能为空或无效");
        }
        if (config.getBssid() != null && !config.getBssid().isEmpty()
                && !isValidBssid(config.getBssid())) {
            return ValidationResult.fail(WifiErrorCode.ERR_INVALID_PARAM,
                    "BSSID 格式错误，应为 AA:BB:CC:DD:EE:FF");
        }
        if (effectiveType == WifiSecurityType.EAP) {
            return ValidationResult.fail(WifiErrorCode.ERR_UNSUPPORTED_SECURITY,
                    "暂不支持 EAP 企业级加密网络直连");
        }
        if (effectiveType == WifiSecurityType.WPA3 && sdkInt < 29) {
            return ValidationResult.fail(WifiErrorCode.ERR_UNSUPPORTED_SECURITY,
                    "Android 9 及以下系统不支持 WPA3 加密连接");
        }
        boolean usesModernApi = sdkInt >= 29
                && (config.getConnectMode() == WifiConnectMode.AUTO
                || config.getConnectMode() == WifiConnectMode.SPECIFIER
                || config.getConnectMode() == WifiConnectMode.SUGGESTION);
        if (effectiveType == WifiSecurityType.WEP && usesModernApi) {
            return ValidationResult.fail(WifiErrorCode.ERR_UNSUPPORTED_SECURITY,
                    "Android 10+ 的 Specifier/Suggestion API 不支持 WEP 加密网络");
        }

        String password = config.getPassword();
        if (effectiveType.isPasswordRequired()) {
            if (password == null || password.isEmpty()) {
                return ValidationResult.fail(WifiErrorCode.ERR_INVALID_PARAM,
                        "加密网络 (" + effectiveType.name() + ") 必须提供密码");
            }
            if (effectiveType == WifiSecurityType.WEP) {
                if (!isValidWepKey(password)) {
                    return ValidationResult.fail(WifiErrorCode.ERR_INVALID_PARAM,
                            "WEP 密钥长度非法（需 5/13/29 位字符或 10/26/58 位十六进制）");
                }
            } else if (effectiveType == WifiSecurityType.WPA3) {
                if (password.length() < 8 || password.length() > 63) {
                    return ValidationResult.fail(WifiErrorCode.ERR_INVALID_PARAM,
                            "WPA3 密码长度须在 8~63 个字符之间");
                }
            } else {
                // WPA / WPA2 / WPA_WPA2
                if (!isHexPsk(password) && (password.length() < 8 || password.length() > 63)) {
                    return ValidationResult.fail(WifiErrorCode.ERR_INVALID_PARAM,
                            "WPA/WPA2 密码长度须在 8~63 个字符之间（或 64 位十六进制 PSK）");
                }
            }
        }
        return ValidationResult.ok();
    }

    /** 参数校验结果对象。 */
    public static final class ValidationResult {
        private final boolean valid;
        private final int errorCode;
        private final String message;

        private ValidationResult(boolean valid, int errorCode, String message) {
            this.valid = valid;
            this.errorCode = errorCode;
            this.message = message;
        }

        public static ValidationResult ok() {
            return new ValidationResult(true, 0, "");
        }

        public static ValidationResult fail(int errorCode, String message) {
            return new ValidationResult(false, errorCode, message);
        }

        public boolean isValid() {
            return valid;
        }

        public int getErrorCode() {
            return errorCode;
        }

        public String getMessage() {
            return message;
        }
    }
}
