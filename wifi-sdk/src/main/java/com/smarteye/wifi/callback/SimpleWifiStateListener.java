package com.smarteye.wifi.callback;

import com.smarteye.wifi.model.WifiConnectionInfo;
import com.smarteye.wifi.model.WifiState;

/**
 * {@link WifiStateListener} 的空实现适配器，方便按需重写单个方法。
 */
public abstract class SimpleWifiStateListener implements WifiStateListener {

    @Override
    public void onWifiStateChanged(WifiState state) {
        // 默认空实现
    }

    @Override
    public void onNetworkConnected(WifiConnectionInfo info) {
        // 默认空实现
    }

    @Override
    public void onNetworkDisconnected() {
        // 默认空实现
    }

    @Override
    public void onRssiChanged(int rssi, int signalLevel) {
        // 默认空实现
    }
}
