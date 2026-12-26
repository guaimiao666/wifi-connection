package com.smarteye.wifi.model;

/**
 * Wi-Fi 连接配置参数（不可变对象，通过 {@link Builder} 构建）。
 */
public final class WifiConnectConfig {

    /** 默认连接超时时间（毫秒）。 */
    public static final long DEFAULT_TIMEOUT_MS = 30_000L;

    /** 最小允许的超时时间（毫秒）。 */
    public static final long MIN_TIMEOUT_MS = 5_000L;

    private final String ssid;
    private final String password;
    private final String bssid;
    private final WifiSecurityType securityType;
    private final boolean hiddenSsid;
    private final long timeoutMs;
    private final WifiConnectMode connectMode;
    private final boolean bindProcessToNetwork;
    private final boolean removePreviousSuggestion;
    private final boolean appInteractionRequired;

    private WifiConnectConfig(Builder builder) {
        this.ssid = stripQuotes(builder.ssid);
        this.password = builder.password;
        this.bssid = builder.bssid == null ? null : builder.bssid.trim();
        this.securityType = builder.securityType;
        this.hiddenSsid = builder.hiddenSsid;
        this.timeoutMs = Math.max(MIN_TIMEOUT_MS, builder.timeoutMs);
        this.connectMode = builder.connectMode == null ? WifiConnectMode.AUTO : builder.connectMode;
        this.bindProcessToNetwork = builder.bindProcessToNetwork;
        this.removePreviousSuggestion = builder.removePreviousSuggestion;
        this.appInteractionRequired = builder.appInteractionRequired;
    }

    private static String stripQuotes(String value) {
        if (value == null) {
            return "";
        }
        String result = value;
        if (result.length() >= 2 && result.startsWith("\"") && result.endsWith("\"")) {
            result = result.substring(1, result.length() - 1);
        }
        return result;
    }

    public String getSsid() {
        return ssid;
    }

    public String getPassword() {
        return password;
    }

    public String getBssid() {
        return bssid;
    }

    public WifiSecurityType getSecurityType() {
        return securityType;
    }

    public boolean isHiddenSsid() {
        return hiddenSsid;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public WifiConnectMode getConnectMode() {
        return connectMode;
    }

    public boolean isBindProcessToNetwork() {
        return bindProcessToNetwork;
    }

    public boolean isRemovePreviousSuggestion() {
        return removePreviousSuggestion;
    }

    public boolean isAppInteractionRequired() {
        return appInteractionRequired;
    }

    @Override
    public String toString() {
        String maskedPassword = (password == null || password.isEmpty()) ? "<empty>" : "******";
        return "WifiConnectConfig{"
                + "ssid='" + ssid + '\''
                + ", password='" + maskedPassword + '\''
                + ", bssid='" + bssid + '\''
                + ", securityType=" + securityType
                + ", hiddenSsid=" + hiddenSsid
                + ", timeoutMs=" + timeoutMs
                + ", connectMode=" + connectMode
                + ", bindProcessToNetwork=" + bindProcessToNetwork
                + ", removePreviousSuggestion=" + removePreviousSuggestion
                + ", appInteractionRequired=" + appInteractionRequired
                + '}';
    }

    /**
     * {@link WifiConnectConfig} 构建器。
     */
    public static final class Builder {
        private final String ssid;
        private String password;
        private String bssid;
        private WifiSecurityType securityType;
        private boolean hiddenSsid = false;
        private long timeoutMs = DEFAULT_TIMEOUT_MS;
        private WifiConnectMode connectMode = WifiConnectMode.AUTO;
        private boolean bindProcessToNetwork = true;
        private boolean removePreviousSuggestion = true;
        private boolean appInteractionRequired = false;

        /**
         * 创建构建器。
         *
         * @param ssid 目标 Wi-Fi 名称（会自动去除首尾双引号）
         */
        public Builder(String ssid) {
            this.ssid = ssid;
        }

        /** 设置 Wi-Fi 密码（开放网络可传 {@code null} 或空串）。 */
        public Builder password(String password) {
            this.password = password;
            return this;
        }

        /** 设置目标 AP 的 BSSID（格式如 {@code AA:BB:CC:DD:EE:FF}，可选）。 */
        public Builder bssid(String bssid) {
            this.bssid = bssid;
            return this;
        }

        /** 显式指定加密类型；不设置时 SDK 会根据扫描缓存或是否填写密码自动推断。 */
        public Builder securityType(WifiSecurityType securityType) {
            this.securityType = securityType;
            return this;
        }

        /** 目标是否为隐藏 SSID（默认 {@code false}）。 */
        public Builder hiddenSsid(boolean hiddenSsid) {
            this.hiddenSsid = hiddenSsid;
            return this;
        }

        /** 连接超时时间（毫秒，默认 30000，最小 5000）。 */
        public Builder timeoutMs(long timeoutMs) {
            this.timeoutMs = timeoutMs;
            return this;
        }

        /** 设置连接模式（默认 {@link WifiConnectMode#AUTO}）。 */
        public Builder connectMode(WifiConnectMode connectMode) {
            this.connectMode = connectMode;
            return this;
        }

        /** 连接成功后是否自动将当前进程绑定到该 Wi-Fi 网络（默认 {@code true}）。 */
        public Builder bindProcessToNetwork(boolean bindProcessToNetwork) {
            this.bindProcessToNetwork = bindProcessToNetwork;
            return this;
        }

        /** 在 SUGGESTION 模式下添加前是否先移除同 SSID 的历史建议（默认 {@code true}）。 */
        public Builder removePreviousSuggestion(boolean removePreviousSuggestion) {
            this.removePreviousSuggestion = removePreviousSuggestion;
            return this;
        }

        /** 在 SUGGESTION 模式下是否标记需要应用交互确认（默认 {@code false}）。 */
        public Builder appInteractionRequired(boolean appInteractionRequired) {
            this.appInteractionRequired = appInteractionRequired;
            return this;
        }

        public WifiConnectConfig build() {
            return new WifiConnectConfig(this);
        }
    }
}
