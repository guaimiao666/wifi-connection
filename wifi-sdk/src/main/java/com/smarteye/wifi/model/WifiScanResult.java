package com.smarteye.wifi.model;

/**
 * 封装后的 Wi-Fi 扫描结果模型。
 */
public final class WifiScanResult {

    private final String ssid;
    private final String bssid;
    private final int rssi;
    private final int signalLevel;
    private final int frequency;
    private final String capabilities;
    private final WifiSecurityType securityType;
    private final boolean connected;
    private final long timestamp;

    public WifiScanResult(
            String ssid,
            String bssid,
            int rssi,
            int signalLevel,
            int frequency,
            String capabilities,
            WifiSecurityType securityType,
            boolean connected,
            long timestamp) {
        this.ssid = ssid == null ? "" : ssid;
        this.bssid = bssid == null ? "" : bssid;
        this.rssi = rssi;
        this.signalLevel = signalLevel;
        this.frequency = frequency;
        this.capabilities = capabilities == null ? "" : capabilities;
        this.securityType = securityType == null ? WifiSecurityType.UNKNOWN : securityType;
        this.connected = connected;
        this.timestamp = timestamp;
    }

    public String getSsid() {
        return ssid;
    }

    public String getBssid() {
        return bssid;
    }

    public int getRssi() {
        return rssi;
    }

    /** 信号强度等级（0–4，4 最强）。 */
    public int getSignalLevel() {
        return signalLevel;
    }

    /** 频率（MHz）。 */
    public int getFrequency() {
        return frequency;
    }

    public String getCapabilities() {
        return capabilities;
    }

    public WifiSecurityType getSecurityType() {
        return securityType;
    }

    public boolean isConnected() {
        return connected;
    }

    public long getTimestamp() {
        return timestamp;
    }

    /** 是否为 5GHz 频段。 */
    public boolean is5GHz() {
        return frequency >= 4900 && frequency < 5900;
    }

    /** 是否为 2.4GHz 频段。 */
    public boolean is24GHz() {
        return frequency >= 2400 && frequency < 2500;
    }

    @Override
    public String toString() {
        return "WifiScanResult{"
                + "ssid='" + ssid + '\''
                + ", bssid='" + bssid + '\''
                + ", rssi=" + rssi
                + ", signalLevel=" + signalLevel
                + ", frequency=" + frequency
                + ", securityType=" + securityType
                + ", connected=" + connected
                + '}';
    }
}
