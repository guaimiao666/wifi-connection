package com.smarteye.wifi.callback;

import com.smarteye.wifi.model.WifiScanResult;

import java.util.List;

/**
 * Wi-Fi 扫描结果回调（统一在主线程派发）。
 */
public interface WifiScanCallback {

    /**
     * 扫描成功。
     *
     * @param results 已去重并按连接状态与信号强度排序的扫描列表
     */
    void onScanSuccess(List<WifiScanResult> results);

    /**
     * 扫描失败。
     *
     * @param errorCode 错误码（见 {@link com.smarteye.wifi.model.WifiErrorCode}）
     * @param message   错误说明
     */
    void onScanFailure(int errorCode, String message);
}
