package com.smarteye.wifi.internal.strategy;

import android.annotation.TargetApi;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.MacAddress;
import android.net.Network;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Android 10+（API 29+）系统建议策略，基于 {@link WifiNetworkSuggestion}。
 *
 * <p>说明：系统会将建议的 Wi-Fi 纳入后台自动连接候选列表，不会强制弹出连接确认框；
 * 若当前信号更好或系统策略允许，Android 会自动切换并发送连接完成广播。
 */
@TargetApi(Build.VERSION_CODES.Q)
public final class SuggestionWifiConnectStrategy implements WifiConnectStrategy {

    private final Context appContext;
    private final WifiManager wifiManager;
    private final ConnectivityManager connectivityManager;
    private final NetworkBinder networkBinder;
    private final Handler mainHandler;

    private final Map<String, WifiNetworkSuggestion> suggestionMap = new HashMap<>();
    private BroadcastReceiver suggestionReceiver;
    private Runnable timeoutRunnable;
    private AtomicBoolean finishedFlag = new AtomicBoolean(true);
    private WifiConnectCallback pendingCallback;

    public SuggestionWifiConnectStrategy(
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

    /** 构建单个 {@link WifiNetworkSuggestion}（同时供 API 30 {@code ACTION_WIFI_ADD_NETWORKS} 复用）。 */
    public static WifiNetworkSuggestion buildSuggestion(
            WifiConnectConfig config, WifiSecurityType effectiveSecurity) {
        WifiNetworkSuggestion.Builder builder = new WifiNetworkSuggestion.Builder()
                .setSsid(config.getSsid());

        if (config.getBssid() != null && !config.getBssid().isEmpty()) {
            builder.setBssid(MacAddress.fromString(config.getBssid()));
        }
        if (config.isHiddenSsid()) {
            builder.setIsHiddenSsid(true);
        }
        builder.setIsAppInteractionRequired(config.isAppInteractionRequired());

        String password = config.getPassword();
        if (effectiveSecurity == WifiSecurityType.WPA3) {
            builder.setWpa3Passphrase(password);
        } else if (effectiveSecurity != WifiSecurityType.OPEN) {
            builder.setWpa2Passphrase(password);
        }
        return builder.build();
    }

    @Override
    @SuppressWarnings("deprecation")
    public synchronized void connect(
            final WifiConnectConfig config,
            final WifiSecurityType effectiveSecurity,
            final WifiConnectCallback callback) {
        cancel();

        final AtomicBoolean finished = new AtomicBoolean(false);
        this.finishedFlag = finished;
        this.pendingCallback = callback;

        final String targetSsid = config.getSsid();
        WifiNetworkSuggestion suggestion;
        try {
            suggestion = buildSuggestion(config, effectiveSecurity);
        } catch (IllegalArgumentException e) {
            finishFailure(finished, callback, WifiErrorCode.ERR_INVALID_PARAM,
                    "构建网络建议失败: " + e.getMessage());
            return;
        }

        if (config.isRemovePreviousSuggestion()) {
            removeSuggestionBySsid(targetSsid);
        }

        List<WifiNetworkSuggestion> list = Collections.singletonList(suggestion);
        int status;
        try {
            status = wifiManager.addNetworkSuggestions(list);
        } catch (SecurityException e) {
            finishFailure(finished, callback, WifiErrorCode.ERR_PERMISSION_DENIED,
                    "缺少权限添加网络建议: " + e.getMessage());
            return;
        }

        WifiLogger.i("addNetworkSuggestions SSID=" + targetSsid + ", status=" + status);
        if (status != WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS
                && status != WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE) {
            finishFailure(finished, callback, WifiErrorCode.ERR_SUGGESTION_FAILED,
                    "addNetworkSuggestions 失败: " + describeSuggestionStatus(status));
            return;
        }
        suggestionMap.put(targetSsid, suggestion);

        // 若系统当前已连接目标 SSID，直接返回成功
        WifiInfo current = getSafeConnectionInfo();
        if (current != null && targetSsid.equals(WifiHelper.stripQuotes(current.getSSID()))) {
            Network network = networkBinder.findActiveWifiNetwork(connectivityManager);
            if (config.isBindProcessToNetwork() && network != null) {
                networkBinder.bindProcessToNetwork(connectivityManager, network);
            }
            WifiConnectionInfo info = WifiInfoFactory.create(
                    wifiManager, networkBinder.isBound(), targetSsid);
            finishSuccess(finished, callback, info, network);
            return;
        }

        suggestionReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (WifiManager.ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION.equals(action)) {
                    WifiNetworkSuggestion connected = intent.getParcelableExtra(
                            WifiManager.EXTRA_NETWORK_SUGGESTION);
                    if (connected != null && isMatchingSsid(connected, targetSsid)) {
                        handleConnected(finished, callback, config, targetSsid);
                    }
                } else if (WifiManager.NETWORK_STATE_CHANGED_ACTION.equals(action)) {
                    NetworkInfo info = intent.getParcelableExtra(WifiManager.EXTRA_NETWORK_INFO);
                    if (info != null && info.getState() == NetworkInfo.State.CONNECTED) {
                        WifiInfo wifiInfo = getSafeConnectionInfo();
                        String currentSsid = wifiInfo == null ? "" : WifiHelper.stripQuotes(wifiInfo.getSSID());
                        if (targetSsid.equals(currentSsid)) {
                            handleConnected(finished, callback, config, targetSsid);
                        }
                    }
                }
            }
        };

        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.ACTION_WIFI_NETWORK_SUGGESTION_POST_CONNECTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        try {
            appContext.registerReceiver(suggestionReceiver, filter);
        } catch (Exception e) {
            finishFailure(finished, callback, WifiErrorCode.ERR_INTERNAL,
                    "注册建议网络广播失败: " + e.getMessage());
            return;
        }

        timeoutRunnable = new Runnable() {
            @Override
            public void run() {
                finishFailure(finished, callback, WifiErrorCode.ERR_TIMEOUT,
                        "等待系统自动连接超时（网络建议已成功添加，系统将在合适时机自动连接）");
            }
        };
        mainHandler.postDelayed(timeoutRunnable, config.getTimeoutMs());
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
        if (!suggestionMap.isEmpty()) {
            List<WifiNetworkSuggestion> all = new ArrayList<>(suggestionMap.values());
            try {
                wifiManager.removeNetworkSuggestions(all);
            } catch (Exception e) {
                WifiLogger.e("removeNetworkSuggestions failed", e);
            }
            suggestionMap.clear();
        }
    }

    /** 移除指定 SSID 的建议网络。 */
    public synchronized boolean removeSuggestionBySsid(String ssid) {
        WifiNetworkSuggestion existing = suggestionMap.remove(ssid);
        if (existing == null) {
            return false;
        }
        try {
            int status = wifiManager.removeNetworkSuggestions(Collections.singletonList(existing));
            return status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS;
        } catch (Exception e) {
            WifiLogger.e("removeSuggestionBySsid failed", e);
            return false;
        }
    }

    private void handleConnected(
            AtomicBoolean finished,
            WifiConnectCallback callback,
            WifiConnectConfig config,
            String targetSsid) {
        Network network = networkBinder.findActiveWifiNetwork(connectivityManager);
        if (config.isBindProcessToNetwork() && network != null) {
            networkBinder.bindProcessToNetwork(connectivityManager, network);
        }
        WifiConnectionInfo info = WifiInfoFactory.create(
                wifiManager, networkBinder.isBound(), targetSsid);
        finishSuccess(finished, callback, info, network);
    }

    private boolean isMatchingSsid(WifiNetworkSuggestion suggestion, String targetSsid) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return targetSsid.equals(suggestion.getSsid());
        }
        return true;
    }

    private WifiInfo getSafeConnectionInfo() {
        try {
            return wifiManager.getConnectionInfo();
        } catch (SecurityException e) {
            return null;
        }
    }

    private String describeSuggestionStatus(int status) {
        switch (status) {
            case WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_INTERNAL:
                return "系统内部错误 (INTERNAL)";
            case WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED:
                return "应用被系统禁止添加建议 (APP_DISALLOWED)";
            case WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE:
                return "重复添加 (ADD_DUPLICATE)";
            case WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_EXCEEDS_MAX_PER_APP:
                return "超出单应用最大建议数量 (EXCEEDS_MAX_PER_APP)";
            case WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_REMOVE_INVALID:
                return "无效移除 (REMOVE_INVALID)";
            default:
                return "未知状态码 (" + status + ")";
        }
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
        if (suggestionReceiver != null) {
            try {
                appContext.unregisterReceiver(suggestionReceiver);
            } catch (IllegalArgumentException ignored) {
                // 可能已注销
            }
            suggestionReceiver = null;
        }
    }
}
