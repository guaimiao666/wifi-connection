package com.smarteye.wifi.callback;

import android.net.Network;

import com.smarteye.wifi.model.WifiConnectionInfo;

/**
 * Wi-Fi 连接结果回调（统一在主线程派发，且单次请求仅回调一次）。
 */
public interface WifiConnectCallback {

    /**
     * 连接成功。
     *
     * @param info    当前连接信息快照
     * @param network 已连接的 {@link Network} 对象（可能为 {@code null}，取决于系统版本）
     */
    void onConnectSuccess(WifiConnectionInfo info, Network network);

    /**
     * 连接失败。
     *
     * @param errorCode 错误码（见 {@link com.smarteye.wifi.model.WifiErrorCode}）
     * @param message   错误说明
     */
    void onConnectFailure(int errorCode, String message);
}
