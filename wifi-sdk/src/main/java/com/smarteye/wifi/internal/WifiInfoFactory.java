package com.smarteye.wifi.internal;

import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import com.smarteye.wifi.model.WifiConnectionInfo;

/**
 * 构建 {@link WifiConnectionInfo} 快照的工厂类。
 */
public final class WifiInfoFactory {

    private WifiInfoFactory() {
    }

    /**
     * 读取当前系统 Wi-Fi 连接信息快照。
     *
     * @param wifiManager    {@link WifiManager}
     * @param boundToProcess 当前进程是否已绑定 Wi-Fi 网络
     * @param fallbackSsid   当系统暂返回 {@code <unknown ssid>} 时的兜底 SSID（可为 {@code null}）
     * @return {@link WifiConnectionInfo} 或 {@code null}
     */
    public static WifiConnectionInfo create(
            WifiManager wifiManager, boolean boundToProcess, String fallbackSsid) {
        if (wifiManager == null) {
            return null;
        }
        WifiInfo info;
        try {
            info = wifiManager.getConnectionInfo();
        } catch (SecurityException e) {
            WifiLogger.w("No permission to read WifiInfo: " + e.getMessage());
            info = null;
        }
        if (info == null) {
            if (WifiHelper.isValidSsid(fallbackSsid)) {
                return new WifiConnectionInfo(
                        WifiHelper.stripQuotes(fallbackSsid),
                        "",
                        "0.0.0.0",
                        -127,
                        0,
                        0,
                        0,
                        -1,
                        boundToProcess);
            }
            return null;
        }

        String rawSsid = WifiHelper.stripQuotes(info.getSSID());
        if (!WifiHelper.isValidSsid(rawSsid) && WifiHelper.isValidSsid(fallbackSsid)) {
            rawSsid = WifiHelper.stripQuotes(fallbackSsid);
        }
        String bssid = info.getBSSID() == null ? "" : info.getBSSID();
        String ip = WifiHelper.intToIp(info.getIpAddress());
        int rssi = info.getRssi();
        int level = WifiHelper.calculateSignalLevel(rssi, 5);
        int linkSpeed = info.getLinkSpeed();
        int frequency = info.getFrequency();
        int networkId = info.getNetworkId();

        return new WifiConnectionInfo(
                rawSsid, bssid, ip, rssi, level, linkSpeed, frequency, networkId, boundToProcess);
    }
}
