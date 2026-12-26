package com.smarteye.wifi.internal;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.os.Handler;

import com.smarteye.wifi.callback.WifiStateListener;
import com.smarteye.wifi.model.WifiConnectionInfo;
import com.smarteye.wifi.model.WifiState;

import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 全局 Wi-Fi 状态广播监听器管理类。
 * 按需注册/注销 BroadcastReceiver，避免空监听器造成资源浪费。
 */
public final class WifiStateMonitor {

    private final Context appContext;
    private final WifiManager wifiManager;
    private final NetworkBinder networkBinder;
    private final Handler mainHandler;
    private final Set<WifiStateListener> listeners = new CopyOnWriteArraySet<>();

    private boolean registered = false;
    private NetworkInfo.State lastNetworkState;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        @SuppressWarnings("deprecation")
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action == null) {
                return;
            }
            if (WifiManager.WIFI_STATE_CHANGED_ACTION.equals(action)) {
                int stateInt = intent.getIntExtra(
                        WifiManager.EXTRA_WIFI_STATE, WifiManager.WIFI_STATE_UNKNOWN);
                final WifiState state = WifiState.fromSystemState(stateInt);
                dispatch(new Dispatcher() {
                    @Override
                    public void call(WifiStateListener listener) {
                        listener.onWifiStateChanged(state);
                    }
                });
            } else if (WifiManager.NETWORK_STATE_CHANGED_ACTION.equals(action)) {
                NetworkInfo networkInfo = intent.getParcelableExtra(WifiManager.EXTRA_NETWORK_INFO);
                if (networkInfo == null) {
                    return;
                }
                NetworkInfo.State currentState = networkInfo.getState();
                if (currentState == lastNetworkState) {
                    return;
                }
                lastNetworkState = currentState;
                if (currentState == NetworkInfo.State.CONNECTED) {
                    final WifiConnectionInfo info = WifiInfoFactory.create(
                            wifiManager, networkBinder.isBound(), null);
                    dispatch(new Dispatcher() {
                        @Override
                        public void call(WifiStateListener listener) {
                            listener.onNetworkConnected(info);
                        }
                    });
                } else if (currentState == NetworkInfo.State.DISCONNECTED) {
                    dispatch(new Dispatcher() {
                        @Override
                        public void call(WifiStateListener listener) {
                            listener.onNetworkDisconnected();
                        }
                    });
                }
            } else if (WifiManager.RSSI_CHANGED_ACTION.equals(action)) {
                final int rssi = intent.getIntExtra(WifiManager.EXTRA_NEW_RSSI, -127);
                final int level = WifiHelper.calculateSignalLevel(rssi, 5);
                dispatch(new Dispatcher() {
                    @Override
                    public void call(WifiStateListener listener) {
                        listener.onRssiChanged(rssi, level);
                    }
                });
            }
        }
    };

    public WifiStateMonitor(
            Context appContext,
            WifiManager wifiManager,
            NetworkBinder networkBinder,
            Handler mainHandler) {
        this.appContext = appContext;
        this.wifiManager = wifiManager;
        this.networkBinder = networkBinder;
        this.mainHandler = mainHandler;
    }

    public synchronized void addListener(WifiStateListener listener) {
        if (listener == null) {
            return;
        }
        listeners.add(listener);
        if (!registered) {
            register();
        }
    }

    public synchronized void removeListener(WifiStateListener listener) {
        if (listener == null) {
            return;
        }
        listeners.remove(listener);
        if (listeners.isEmpty() && registered) {
            unregister();
        }
    }

    public synchronized void release() {
        listeners.clear();
        if (registered) {
            unregister();
        }
        lastNetworkState = null;
    }

    private void register() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.RSSI_CHANGED_ACTION);
        try {
            appContext.registerReceiver(receiver, filter);
            registered = true;
        } catch (Exception e) {
            WifiLogger.e("Failed to register WifiStateMonitor receiver", e);
        }
    }

    private void unregister() {
        try {
            appContext.unregisterReceiver(receiver);
        } catch (IllegalArgumentException ignored) {
            // 可能已注销
        }
        registered = false;
    }

    private void dispatch(final Dispatcher dispatcher) {
        if (listeners.isEmpty()) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                for (WifiStateListener listener : listeners) {
                    dispatcher.call(listener);
                }
            }
        });
    }

    private interface Dispatcher {
        void call(WifiStateListener listener);
    }
}
