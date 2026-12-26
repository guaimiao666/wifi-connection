package com.smarteye.wifi.internal.strategy;

import com.smarteye.wifi.callback.WifiConnectCallback;
import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiSecurityType;

/**
 * 跨版本 Wi-Fi 连接策略抽象接口。
 */
public interface WifiConnectStrategy {

    /**
     * 发起 Wi-Fi 连接请求。
     *
     * @param config            连接配置
     * @param effectiveSecurity 解析后的有效加密类型
     * @param callback          单次连接结果回调（主线程）
     */
    void connect(
            WifiConnectConfig config,
            WifiSecurityType effectiveSecurity,
            WifiConnectCallback callback);

    /** 取消当前进行中的连接请求。 */
    void cancel();

    /** 断开当前由该策略建立的 Wi-Fi 连接并清理资源。 */
    void disconnect();
}
