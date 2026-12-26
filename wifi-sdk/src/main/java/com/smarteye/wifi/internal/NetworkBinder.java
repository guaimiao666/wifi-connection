package com.smarteye.wifi.internal;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;

/**
 * 进程网络绑定管理工具。
 * 解决 Android 10+ 连接无外网设备热点时，Socket/HTTP 请求默认仍走蜂窝移动数据的问题。
 */
public final class NetworkBinder {

    private volatile Network boundNetwork;

    /**
     * 将当前应用进程的所有默认网络流量绑定到指定 {@link Network}。
     *
     * @param cm      {@link ConnectivityManager}
     * @param network 目标 Wi-Fi {@link Network}（传 {@code null} 表示解绑）
     * @return 是否绑定成功
     */
    @SuppressWarnings("deprecation")
    public boolean bindProcessToNetwork(ConnectivityManager cm, Network network) {
        if (cm == null) {
            return false;
        }
        boolean success;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            success = cm.bindProcessToNetwork(network);
        } else {
            success = ConnectivityManager.setProcessDefaultNetwork(network);
        }
        if (success) {
            this.boundNetwork = network;
            WifiLogger.i(network == null
                    ? "Process network unbound"
                    : "Process bound to network: " + network);
        } else {
            WifiLogger.w("Failed to bind process to network: " + network);
        }
        return success;
    }

    /** 解除当前进程的指定网络绑定。 */
    public void unbindProcessNetwork(ConnectivityManager cm) {
        if (boundNetwork != null && cm != null) {
            bindProcessToNetwork(cm, null);
        } else {
            boundNetwork = null;
        }
    }

    /** 仅当当前绑定的网络等于 {@code network} 时执行解绑。 */
    public void unbindIfMatches(ConnectivityManager cm, Network network) {
        if (network != null && network.equals(boundNetwork)) {
            unbindProcessNetwork(cm);
        }
    }

    public boolean isBound() {
        return boundNetwork != null;
    }

    public Network getBoundNetwork() {
        return boundNetwork;
    }

    /** 查找当前系统中活跃的 Wi-Fi {@link Network} 对象。 */
    public Network findActiveWifiNetwork(ConnectivityManager cm) {
        if (cm == null) {
            return null;
        }
        Network[] networks = cm.getAllNetworks();
        if (networks == null) {
            return null;
        }
        for (Network network : networks) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(network);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                return network;
            }
        }
        return null;
    }
}
