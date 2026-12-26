package com.smarteye.wifi.internal.strategy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkInfo;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;

import com.smarteye.wifi.callback.WifiConnectCallback;
import com.smarteye.wifi.internal.NetworkBinder;
import com.smarteye.wifi.internal.WifiHelper;
import com.smarteye.wifi.internal.WifiInfoFactory;
import com.smarteye.wifi.internal.WifiLogger;
import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiConnectionInfo;
import com.smarteye.wifi.model.WifiErrorCode;
import com.smarteye.wifi.model.WifiSecurityType;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Android 5.0–9（API 21–28）传统连接策略，基于 {@link WifiConfiguration} 与 {@link WifiManager}。
 */
@SuppressWarnings("deprecation")
public final class LegacyWifiConnectStrategy implements WifiConnectStrategy {

    private final Context appContext;
    private final WifiManager wifiManager;
    private final ConnectivityManager connectivityManager;
    private final NetworkBinder networkBinder;
    private final Handler mainHandler;

    private BroadcastReceiver connectReceiver;
    private Runnable timeoutRunnable;
    private AtomicBoolean finishedFlag = new AtomicBoolean(true);
    private WifiConnectCallback pendingCallback;
    private int lastConnectedNetworkId = -1;

    public LegacyWifiConnectStrategy(
            Context appContext,
            WifiManager wifiManager,
            ConnectivityManager connectivityManager,
            NetworkBinder networkBinder,
            Handler mainHandler) {
        this.appContext = appContext;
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
        cancel();

        final AtomicBoolean finished = new AtomicBoolean(false);
        this.finishedFlag = finished;
        this.pendingCallback = callback;

        final String targetSsid = config.getSsid();
        final WifiConfiguration wifiConfig = buildWifiConfiguration(config, effectiveSecurity);

        int netId = findExistingNetworkId(targetSsid);
        if (netId != -1) {
            wifiConfig.networkId = netId;
            int updatedId = wifiManager.updateNetwork(wifiConfig);
            if (updatedId != -1) {
                netId = updatedId;
            } else {
                // 部分 ROM 对非本应用创建的配置禁止 updateNetwork，尝试先移除再新增或直接复用
                WifiLogger.w("updateNetwork returned -1 for existing netId=" + netId + ", attempting addNetwork");
                int addedId = wifiManager.addNetwork(wifiConfig);
                if (addedId != -1) {
                    netId = addedId;
                }
            }
        } else {
            netId = wifiManager.addNetwork(wifiConfig);
        }

        if (netId == -1) {
            finishFailure(finished, callback, WifiErrorCode.ERR_ADD_NETWORK_FAILED,
                    WifiErrorCode.getMessage(WifiErrorCode.ERR_ADD_NETWORK_FAILED));
            return;
        }

        final int targetNetworkId = netId;
        this.lastConnectedNetworkId = targetNetworkId;
        WifiLogger.i("Legacy connecting to SSID=" + targetSsid + ", netId=" + targetNetworkId
                + ", security=" + effectiveSecurity);

        connectReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (WifiManager.SUPPLICANT_STATE_CHANGED_ACTION.equals(action)) {
                    int error = intent.getIntExtra(WifiManager.EXTRA_SUPPLICANT_ERROR, -1);
                    if (error == WifiManager.ERROR_AUTHENTICATING) {
                        WifiLogger.w("Legacy auth failed (ERROR_AUTHENTICATING)");
                        finishFailure(finished, callback, WifiErrorCode.ERR_AUTH_FAILED,
                                WifiErrorCode.getMessage(WifiErrorCode.ERR_AUTH_FAILED));
                    }
                } else if (WifiManager.NETWORK_STATE_CHANGED_ACTION.equals(action)) {
                    NetworkInfo networkInfo = intent.getParcelableExtra(WifiManager.EXTRA_NETWORK_INFO);
                    if (networkInfo == null || networkInfo.getState() != NetworkInfo.State.CONNECTED) {
                        return;
                    }
                    WifiInfo wifiInfo = wifiManager.getConnectionInfo();
                    String currentSsid = wifiInfo == null ? "" : WifiHelper.stripQuotes(wifiInfo.getSSID());
                    if (targetSsid.equals(currentSsid)) {
                        Network network = networkBinder.findActiveWifiNetwork(connectivityManager);
                        if (config.isBindProcessToNetwork() && network != null) {
                            networkBinder.bindProcessToNetwork(connectivityManager, network);
                        }
                        WifiConnectionInfo snapshot = WifiInfoFactory.create(
                                wifiManager, networkBinder.isBound(), targetSsid);
                        finishSuccess(finished, callback, snapshot, network);
                    }
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.SUPPLICANT_STATE_CHANGED_ACTION);
        try {
            appContext.registerReceiver(connectReceiver, filter);
        } catch (Exception e) {
            finishFailure(finished, callback, WifiErrorCode.ERR_INTERNAL,
                    "注册连接广播失败: " + e.getMessage());
            return;
        }

        timeoutRunnable = new Runnable() {
            @Override
            public void run() {
                finishFailure(finished, callback, WifiErrorCode.ERR_TIMEOUT,
                        WifiErrorCode.getMessage(WifiErrorCode.ERR_TIMEOUT));
            }
        };
        mainHandler.postDelayed(timeoutRunnable, config.getTimeoutMs());

        wifiManager.disconnect();
        boolean enabled = wifiManager.enableNetwork(targetNetworkId, true);
        if (!enabled) {
            finishFailure(finished, callback, WifiErrorCode.ERR_ENABLE_NETWORK_FAILED,
                    WifiErrorCode.getMessage(WifiErrorCode.ERR_ENABLE_NETWORK_FAILED));
            return;
        }
        wifiManager.reconnect();
    }

    @Override
    public synchronized void cancel() {
        WifiConnectCallback callback = pendingCallback;
        pendingCallback = null;
        if (finishedFlag.compareAndSet(false, true)) {
            cleanup();
            if (callback != null) {
                dispatchFailure(callback, WifiErrorCode.ERR_CANCELLED,
                        WifiErrorCode.getMessage(WifiErrorCode.ERR_CANCELLED));
            }
        } else {
            cleanup();
        }
    }

    @Override
    public synchronized void disconnect() {
        cancel();
        networkBinder.unbindProcessNetwork(connectivityManager);
        try {
            wifiManager.disconnect();
            if (lastConnectedNetworkId != -1) {
                wifiManager.disableNetwork(lastConnectedNetworkId);
                lastConnectedNetworkId = -1;
            }
        } catch (Exception e) {
            WifiLogger.e("Legacy disconnect failed", e);
        }
    }

    /** 在 Legacy 系统下移除已保存的指定 SSID 配置。 */
    public boolean removeNetworkBySsid(String ssid) {
        int netId = findExistingNetworkId(ssid);
        if (netId == -1) {
            return false;
        }
        try {
            boolean removed = wifiManager.removeNetwork(netId);
            wifiManager.saveConfiguration();
            if (netId == lastConnectedNetworkId) {
                lastConnectedNetworkId = -1;
            }
            return removed;
        } catch (Exception e) {
            WifiLogger.e("removeNetworkBySsid failed", e);
            return false;
        }
    }

    private int findExistingNetworkId(String ssid) {
        String quoted = WifiHelper.quoteSsid(ssid);
        try {
            List<WifiConfiguration> list = wifiManager.getConfiguredNetworks();
            if (list != null) {
                for (WifiConfiguration existing : list) {
                    if (existing != null && quoted.equals(existing.SSID)) {
                        return existing.networkId;
                    }
                }
            }
        } catch (SecurityException e) {
            WifiLogger.w("No permission to read configured networks: " + e.getMessage());
        }
        return -1;
    }

    private WifiConfiguration buildWifiConfiguration(
            WifiConnectConfig config, WifiSecurityType securityType) {
        WifiConfiguration wc = new WifiConfiguration();
        wc.SSID = WifiHelper.quoteSsid(config.getSsid());
        wc.hiddenSSID = config.isHiddenSsid();
        if (config.getBssid() != null && !config.getBssid().isEmpty()) {
            wc.BSSID = config.getBssid();
        }
        wc.status = WifiConfiguration.Status.ENABLED;

        String password = config.getPassword();
        switch (securityType) {
            case OPEN:
                wc.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
                break;
            case WEP:
                wc.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
                wc.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.OPEN);
                wc.allowedAuthAlgorithms.set(WifiConfiguration.AuthAlgorithm.SHARED);
                if (WifiHelper.isHexWepKey(password)) {
                    wc.wepKeys[0] = password;
                } else {
                    wc.wepKeys[0] = "\"" + password + "\"";
                }
                wc.wepTxKeyIndex = 0;
                break;
            case WPA:
            case WPA2:
            case WPA_WPA2:
            default:
                wc.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK);
                wc.allowedProtocols.set(WifiConfiguration.Protocol.RSN);
                wc.allowedProtocols.set(WifiConfiguration.Protocol.WPA);
                wc.allowedPairwiseCiphers.set(WifiConfiguration.PairwiseCipher.CCMP);
                wc.allowedPairwiseCiphers.set(WifiConfiguration.PairwiseCipher.TKIP);
                wc.allowedGroupCiphers.set(WifiConfiguration.GroupCipher.CCMP);
                wc.allowedGroupCiphers.set(WifiConfiguration.GroupCipher.TKIP);
                if (WifiHelper.isHexPsk(password)) {
                    wc.preSharedKey = password;
                } else {
                    wc.preSharedKey = "\"" + password + "\"";
                }
                break;
        }
        return wc;
    }

    private void finishSuccess(
            final AtomicBoolean flag,
            final WifiConnectCallback callback,
            final WifiConnectionInfo info,
            final Network network) {
        if (!flag.compareAndSet(false, true)) {
            return;
        }
        pendingCallback = null;
        cleanup();
        if (callback != null) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onConnectSuccess(info, network);
                }
            });
        }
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
        cleanup();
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

    private void cleanup() {
        if (timeoutRunnable != null) {
            mainHandler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }
        if (connectReceiver != null) {
            try {
                appContext.unregisterReceiver(connectReceiver);
            } catch (IllegalArgumentException ignored) {
                // 可能已注销
            }
            connectReceiver = null;
        }
    }
}
