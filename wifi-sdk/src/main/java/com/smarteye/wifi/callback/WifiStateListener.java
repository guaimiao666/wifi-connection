package com.smarteye.wifi.callback;

import com.smarteye.wifi.model.WifiConnectionInfo;
import com.smarteye.wifi.model.WifiState;

/**
 * Wi-Fi 全局状态监听器（所有回调统一在主线程派发）。
 */
public interface WifiStateListener {

    /** Wi-Fi 硬件开关状态变化。 */
    void onWifiStateChanged(WifiState state);

    /** 已连接到某个 Wi-Fi 网络。 */
    void onNetworkConnected(WifiConnectionInfo info);

    /** 当前 Wi-Fi 网络已断开。 */
    void onNetworkDisconnected();

    /** 当前已连接 Wi-Fi 的信号强度发生变化。 */
    void onRssiChanged(int rssi, int signalLevel);
}
