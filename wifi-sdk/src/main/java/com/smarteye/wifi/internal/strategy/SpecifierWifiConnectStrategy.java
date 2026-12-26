package com.smarteye.wifi.internal.strategy;

import android.annotation.TargetApi;
import android.net.ConnectivityManager;
import android.net.MacAddress;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSpecifier;
import android.os.Build;
import android.os.Handler;

import com.smarteye.wifi.callback.WifiConnectCallback;
import com.smarteye.wifi.internal.NetworkBinder;
import com.smarteye.wifi.internal.WifiInfoFactory;
import com.smarteye.wifi.internal.WifiLogger;
import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiConnectionInfo;
import com.smarteye.wifi.model.WifiErrorCode;
import com.smarteye.wifi.model.WifiSecurityType;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Android 10+（API 29+）直连策略，基于 {@link WifiNetworkSpecifier} 与 {@link ConnectivityManager#requestNetwork}。
 *
 * <p>关键设计点：
 * <ol>
 *   <li>移除 {@link NetworkCapabilities#NET_CAPABILITY_INTERNET}，避免无外网的设备热点/摄像头 AP 无法建连。</li>
 *   <li>在 {@code onAvailable} 回调后<strong>必须保持 NetworkCallback 注册状态</strong>，否则系统会立刻断开连接；
 *       仅在 {@link #disconnect()} 或下一次 {@link #connect} 时注销。</li>
 * </ol>
 */
@TargetApi(Build.VERSION_CODES.Q)
public final class SpecifierWifiConnectStrategy implements WifiConnectStrategy {

    private final WifiManager wifiManager;
    private final ConnectivityManager connectivityManager;
    private final NetworkBinder networkBinder;
    private final Handler mainHandler;

    private ConnectivityManager.NetworkCallback activeCallback;
    private AtomicBoolean finishedFlag = new AtomicBoolean(true);
    private WifiConnectCallback pendingCallback;

    public SpecifierWifiConnectStrategy(
            WifiManager wifiManager,
            ConnectivityManager connectivityManager,
            NetworkBinder networkBinder,
            Handler mainHandler) {
        this.wifiManager = wifiManager;
        this.connectivityManager = connectivityManager;
        this.networkBinder = networkBinder;
        this.mainHandler = mainHandler;
    }

    @Override
    public synchronized void connect(
            final WifiConnectConfig config,
            final WifiSecurityType effectiveSecurity,
            final WifiConnectCallback callback) {
        // 先取消并释放上一次的 NetworkCallback
        disconnect();

        final AtomicBoolean finished = new AtomicBoolean(false);
        this.finishedFlag = finished;
        this.pendingCallback = callback;

        WifiNetworkSpecifier.Builder specifierBuilder = new WifiNetworkSpecifier.Builder()
                .setSsid(config.getSsid());

        if (config.getBssid() != null && !config.getBssid().isEmpty()) {
            try {
                specifierBuilder.setBssid(MacAddress.fromString(config.getBssid()));
            } catch (IllegalArgumentException e) {
                finishFailure(finished, callback, WifiErrorCode.ERR_INVALID_PARAM,
                        "BSSID 格式非法: " + config.getBssid());
                return;
            }
        }
        if (config.isHiddenSsid()) {
            specifierBuilder.setIsHiddenSsid(true);
        }

        String password = config.getPassword();
        if (effectiveSecurity == WifiSecurityType.WPA3) {
            specifierBuilder.setWpa3Passphrase(password);
        } else if (effectiveSecurity != WifiSecurityType.OPEN) {
            // WPA / WPA2 / WPA_WPA2
            specifierBuilder.setWpa2Passphrase(password);
        }

        WifiNetworkSpecifier specifier = specifierBuilder.build();
        NetworkRequest request = new NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(specifier)
                .build();

        final ConnectivityManager.NetworkCallback networkCallback =
                new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        super.onAvailable(network);
                        WifiLogger.i("Specifier onAvailable: " + network);
                        if (finished.compareAndSet(false, true)) {
                            pendingCallback = null;
                            if (config.isBindProcessToNetwork()) {
                                networkBinder.bindProcessToNetwork(connectivityManager, network);
                            }
                            final WifiConnectionInfo info = WifiInfoFactory.create(
                                    wifiManager, networkBinder.isBound(), config.getSsid());
                            final Network connectedNetwork = network;
                            mainHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (callback != null) {
                                        callback.onConnectSuccess(info, connectedNetwork);
                                    }
                                }
                            });
                        } else if (pendingCallback == null) {
                            // 若之前已因 cancel() 结束，避免残留未释放连接
                            WifiLogger.d("Specifier onAvailable arrived after cancel/finish");
                        }
                    }

                    @Override
                    public void onUnavailable() {
                        super.onUnavailable();
                        WifiLogger.w("Specifier onUnavailable (rejected or timeout)");
                        unregisterCallbackSafe(this);
                        finishFailure(finished, callback,
                                WifiErrorCode.ERR_USER_REJECTED_OR_UNAVAILABLE,
                                WifiErrorCode.getMessage(WifiErrorCode.ERR_USER_REJECTED_OR_UNAVAILABLE));
                    }

                    @Override
                    public void onLost(Network network) {
                        super.onLost(network);
                        WifiLogger.i("Specifier onLost: " + network);
                        networkBinder.unbindIfMatches(connectivityManager, network);
                    }
                };

        this.activeCallback = networkCallback;
        int timeoutMs = (int) Math.min(config.getTimeoutMs(), Integer.MAX_VALUE);
        WifiLogger.i("Requesting WifiNetworkSpecifier SSID=" + config.getSsid()
                + ", security=" + effectiveSecurity + ", timeoutMs=" + timeoutMs);
        try {
            connectivityManager.requestNetwork(request, networkCallback, timeoutMs);
        } catch (SecurityException e) {
            unregisterCallbackSafe(networkCallback);
            finishFailure(finished, callback, WifiErrorCode.ERR_PERMISSION_DENIED,
                    "缺少 CHANGE_NETWORK_STATE 或定位权限: " + e.getMessage());
        } catch (Exception e) {
            unregisterCallbackSafe(networkCallback);
            finishFailure(finished, callback, WifiErrorCode.ERR_INTERNAL,
                    "requestNetwork 失败: " + e.getMessage());
        }
    }

    @Override
    public synchronized void cancel() {
        WifiConnectCallback callback = pendingCallback;
        pendingCallback = null;
        if (finishedFlag.compareAndSet(false, true)) {
            unregisterActiveCallback();
            networkBinder.unbindProcessNetwork(connectivityManager);
            if (callback != null) {
                dispatchFailure(callback, WifiErrorCode.ERR_CANCELLED,
                        WifiErrorCode.getMessage(WifiErrorCode.ERR_CANCELLED));
            }
        }
    }

    @Override
    public synchronized void disconnect() {
        cancel();
        unregisterActiveCallback();
        networkBinder.unbindProcessNetwork(connectivityManager);
    }

    private void finishFailure(
            final AtomicBoolean flag,
            final WifiConnectCallback callback,
            final int errorCode,
            final String message) {
        if (!flag.compareAndSet(false, true)) {
            return;
        }
        pendingCallback = null;
        if (callback != null) {
            dispatchFailure(callback, errorCode, message);
        }
    }

    private void dispatchFailure(
            final WifiConnectCallback callback, final int errorCode, final String message) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onConnectFailure(errorCode, message);
            }
        });
    }

    private void unregisterActiveCallback() {
        ConnectivityManager.NetworkCallback cb = this.activeCallback;
        this.activeCallback = null;
        if (cb != null) {
            unregisterCallbackSafe(cb);
        }
    }

    private void unregisterCallbackSafe(ConnectivityManager.NetworkCallback cb) {
        try {
            connectivityManager.unregisterNetworkCallback(cb);
        } catch (IllegalArgumentException ignored) {
            // 可能已被系统或此前调用注销
        } catch (Exception e) {
            WifiLogger.e("unregisterNetworkCallback failed", e);
        }
        if (this.activeCallback == cb) {
            this.activeCallback = null;
        }
    }
}
