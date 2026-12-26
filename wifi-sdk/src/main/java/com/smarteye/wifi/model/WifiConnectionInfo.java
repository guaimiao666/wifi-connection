package com.smarteye.wifi.model;

/**
 * 当前已连接的 Wi-Fi 信息快照。
 */
public final class WifiConnectionInfo {

    private final String ssid;
    private final String bssid;
    private final String ipAddress;
    private final int rssi;
    private final int signalLevel;
    private final int linkSpeedMbps;
    private final int frequency;
    private final int networkId;
    private final boolean boundToProcess;

    public WifiConnectionInfo(
            String ssid,
            String bssid,
            String ipAddress,
            int rssi,
            int signalLevel,
            int linkSpeedMbps,
            int frequency,
            int networkId,
            boolean boundToProcess) {
        this.ssid = ssid == null ? "" : ssid;
        this.bssid = bssid == null ? "" : bssid;
        this.ipAddress = ipAddress == null ? "0.0.0.0" : ipAddress;
        this.rssi = rssi;
        this.signalLevel = signalLevel;
        this.linkSpeedMbps = linkSpeedMbps;
        this.frequency = frequency;
        this.networkId = networkId;
        this.boundToProcess = boundToProcess;
    }

    public String getSsid() {
        return ssid;
    }

    public String getBssid() {
        return bssid;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public int getRssi() {
        return rssi;
    }

    public int getSignalLevel() {
        return signalLevel;
    }

    public int getLinkSpeedMbps() {
        return linkSpeedMbps;
    }

    public int getFrequency() {
        return frequency;
    }

    public int getNetworkId() {
        return networkId;
    }

    public boolean isBoundToProcess() {
        return boundToProcess;
    }

    @Override
    public String toString() {
        return "WifiConnectionInfo{"
                + "ssid='" + ssid + '\''
                + ", bssid='" + bssid + '\''
                + ", ipAddress='" + ipAddress + '\''
                + ", rssi=" + rssi
                + ", signalLevel=" + signalLevel
                + ", linkSpeedMbps=" + linkSpeedMbps
                + ", frequency=" + frequency
                + ", networkId=" + networkId
                + ", boundToProcess=" + boundToProcess
                + '}';
    }
}
