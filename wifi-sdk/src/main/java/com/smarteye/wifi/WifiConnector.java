package com.smarteye.wifi;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import com.smarteye.wifi.callback.WifiConnectCallback;
import com.smarteye.wifi.callback.WifiScanCallback;
import com.smarteye.wifi.callback.WifiStateListener;
import com.smarteye.wifi.internal.NetworkBinder;
import com.smarteye.wifi.internal.WifiHelper;
import com.smarteye.wifi.internal.WifiInfoFactory;
import com.smarteye.wifi.internal.WifiLogger;
import com.smarteye.wifi.internal.WifiScanner;
import com.smarteye.wifi.internal.WifiStateMonitor;
import com.smarteye.wifi.internal.strategy.LegacyWifiConnectStrategy;
import com.smarteye.wifi.internal.strategy.SpecifierWifiConnectStrategy;
import com.smarteye.wifi.internal.strategy.SuggestionWifiConnectStrategy;
import com.smarteye.wifi.internal.strategy.WifiConnectStrategy;
import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiConnectMode;
import com.smarteye.wifi.model.WifiConnectionInfo;
import com.smarteye.wifi.model.WifiErrorCode;
import com.smarteye.wifi.model.WifiScanResult;
import com.smarteye.wifi.model.WifiSecurityType;
import com.smarteye.wifi.model.WifiState;

import java.util.ArrayList;
import java.util.List;

/**
 * SmartEye Android Wi-Fi 连接 SDK 对外统一门面类（线程安全单例，零三方依赖）。
 *
 * <p>支持 Android 5.0–11（API 21–30）：
 * <ul>
 *   <li>API 21–28：使用 {@code WifiConfiguration} + {@code WifiManager} 静默连接。</li>
 *   <li>API 29–30：默认使用 {@code WifiNetworkSpecifier} 直连并支持进程网络绑定；
 *       同时支持 {@code WifiNetworkSuggestion} 建议模式与 API 30 系统保存面板。</li>
 * </ul>
 */
public final class WifiConnector {

    private static volatile WifiConnector instance;

    private final Context appContext;
    private final WifiManager wifiManager;
    private final ConnectivityManager connectivityManager;
    private final LocationManager locationManager;
    private final Handler mainHandler;
    private final NetworkBinder networkBinder;
    private final WifiScanner wifiScanner;
    private final WifiStateMonitor stateMonitor;

    private final LegacyWifiConnectStrategy legacyStrategy;
    private final SpecifierWifiConnectStrategy specifierStrategy;
    private final SuggestionWifiConnectStrategy suggestionStrategy;

    private WifiConnectStrategy activeStrategy;

    private WifiConnector(Context context) {
        this.appContext = context.getApplicationContext();
        this.wifiManager = (WifiManager) appContext.getSystemService(Context.WIFI_SERVICE);
        this.connectivityManager =
                (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        this.locationManager =
                (LocationManager) appContext.getSystemService(Context.LOCATION_SERVICE);
        this.mainHandler = new Handler(Looper.getMainLooper());
        this.networkBinder = new NetworkBinder();
        this.wifiScanner = new WifiScanner(appContext, wifiManager, mainHandler);
        this.stateMonitor = new WifiStateMonitor(appContext, wifiManager, networkBinder, mainHandler);

        this.legacyStrategy = new LegacyWifiConnectStrategy(
                appContext, wifiManager, connectivityManager, networkBinder, mainHandler);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            this.specifierStrategy = new SpecifierWifiConnectStrategy(
                    wifiManager, connectivityManager, networkBinder, mainHandler);
            this.suggestionStrategy = new SuggestionWifiConnectStrategy(
                    appContext, wifiManager, connectivityManager, networkBinder, mainHandler);
        } else {
            this.specifierStrategy = null;
            this.suggestionStrategy = null;
        }
    }

    /**
     * 获取 {@link WifiConnector} 全局单例。
     *
     * @param context 任意 Context（内部自动持有 ApplicationContext 避免内存泄漏）
     */
    public static WifiConnector getInstance(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("context must not be null");
        }
        if (instance == null) {
            synchronized (WifiConnector.class) {
                if (instance == null) {
                    instance = new WifiConnector(context);
                }
            }
        }
        return instance;
    }

    /** 开启或关闭 SDK 日志（默认开启，Tag: {@code SmartEyeWifi}）。 */
    public static void setLogEnabled(boolean enabled) {
        WifiLogger.setEnabled(enabled);
    }

    // =========================================================================
    // 状态与环境检查
    // =========================================================================

    /** 判断系统 Wi-Fi 是否已开启。 */
    public boolean isWifiEnabled() {
        return wifiManager != null && wifiManager.isWifiEnabled();
    }

    /** 获取当前 Wi-Fi 开关状态枚举。 */
    public WifiState getWifiState() {
        if (wifiManager == null) {
            return WifiState.UNKNOWN;
        }
        return WifiState.fromSystemState(wifiManager.getWifiState());
    }

    /** 判断是否已授予扫描/读取 SSID 所需的定位权限（API 23+ 校验 {@code ACCESS_FINE_LOCATION}）。 */
    public boolean hasLocationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true;
        }
        return appContext.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** 判断系统定位服务开关是否已开启（API 23+ 必需）。 */
    public boolean isLocationEnabled() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true;
        }
        if (locationManager == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return locationManager.isLocationEnabled();
        }
        try {
            return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 开启或关闭 Wi-Fi。
     *
     * <p>注意：Android 10（API 29）起系统禁止普通应用静默切换 Wi-Fi 开关，
     * 返回 {@code false} 时建议调用 {@link #openWifiSettingsPanel(Context)} 引导用户操作。
     */
    @SuppressWarnings("deprecation")
    public boolean setWifiEnabled(boolean enabled) {
        if (wifiManager == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiLogger.w("Android 10+ forbids programmatic setWifiEnabled(); use openWifiSettingsPanel()");
            return false;
        }
        try {
            return wifiManager.setWifiEnabled(enabled);
        } catch (Exception e) {
            WifiLogger.e("setWifiEnabled failed", e);
            return false;
        }
    }

    /** 打开系统 Wi-Fi 设置面板（Android 10+ 使用悬浮面板，低版本跳转 Wi-Fi 设置页）。 */
    public void openWifiSettingsPanel(Context context) {
        Context ctx = context != null ? context : appContext;
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            intent = new Intent(Settings.Panel.ACTION_WIFI);
        } else {
            intent = new Intent(Settings.ACTION_WIFI_SETTINGS);
        }
        if (!(ctx instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        ctx.startActivity(intent);
    }

    /** 打开系统定位设置页。 */
    public void openLocationSettings(Context context) {
        Context ctx = context != null ? context : appContext;
        Intent intent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        if (!(ctx instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        ctx.startActivity(intent);
    }

    /**
     * Android 11（API 30+）引导系统弹窗将网络永久保存到系统“已保存网络”列表。
     *
     * @param activity    当前 Activity
     * @param config      连接配置
     * @param requestCode {@code startActivityForResult} 请求码
     * @return 若系统支持并成功拉起面板返回 {@code true}，否则返回 {@code false}
     */
    @TargetApi(Build.VERSION_CODES.R)
    public boolean openAddNetworkSettings(
            Activity activity, WifiConnectConfig config, int requestCode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || activity == null || config == null) {
            return false;
        }
        WifiSecurityType scanned = wifiScanner.findSecurityTypeInCache(config.getSsid());
        WifiSecurityType effective = WifiHelper.resolveEffectiveSecurityType(config, scanned);
        WifiHelper.ValidationResult validation =
                WifiHelper.validateConfig(config, effective, Build.VERSION.SDK_INT);
        if (!validation.isValid()) {
            WifiLogger.w("openAddNetworkSettings validation failed: " + validation.getMessage());
            return false;
        }
        WifiNetworkSuggestion suggestion =
                SuggestionWifiConnectStrategy.buildSuggestion(config, effective);
        ArrayList<WifiNetworkSuggestion> list = new ArrayList<>();
        list.add(suggestion);
        Intent intent = new Intent(Settings.ACTION_WIFI_ADD_NETWORKS);
        intent.putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, list);
        activity.startActivityForResult(intent, requestCode);
        return true;
    }

    /** 获取当前已连接的 Wi-Fi 信息快照。 */
    public WifiConnectionInfo getCurrentConnectionInfo() {
        return WifiInfoFactory.create(wifiManager, networkBinder.isBound(), null);
    }

    /** 判断当前进程是否已绑定到指定 Wi-Fi 网络。 */
    public boolean isProcessBoundToNetwork() {
        return networkBinder.isBound();
    }

    // =========================================================================
    // 扫描
    // =========================================================================

    /**
     * 启动周边 Wi-Fi 扫描（当触发 Android 9+ 扫描限流时默认回退返回缓存结果）。
     */
    public void startScan(WifiScanCallback callback) {
        startScan(true, callback);
    }

    /**
     * 启动周边 Wi-Fi 扫描。
     *
     * @param allowCachedOnThrottle 触发系统限流或超时时是否允许返回缓存列表
     * @param callback              扫描结果回调（主线程）
     */
    public void startScan(boolean allowCachedOnThrottle, WifiScanCallback callback) {
        if (wifiManager == null) {
            postScanFailure(callback, WifiErrorCode.ERR_INTERNAL, "WifiManager 不可用");
            return;
        }
        if (!isWifiEnabled()) {
            postScanFailure(callback, WifiErrorCode.ERR_WIFI_DISABLED,
                    WifiErrorCode.getMessage(WifiErrorCode.ERR_WIFI_DISABLED));
            return;
        }
        if (!hasLocationPermission()) {
            postScanFailure(callback, WifiErrorCode.ERR_PERMISSION_DENIED,
                    WifiErrorCode.getMessage(WifiErrorCode.ERR_PERMISSION_DENIED));
            return;
        }
        if (!isLocationEnabled()) {
            postScanFailure(callback, WifiErrorCode.ERR_LOCATION_DISABLED,
                    WifiErrorCode.getMessage(WifiErrorCode.ERR_LOCATION_DISABLED));
            return;
        }
        wifiScanner.startScan(allowCachedOnThrottle, callback);
    }

    /** 立即读取系统缓存的扫描列表（去重并排序，不触发新扫描）。 */
    public List<WifiScanResult> getCachedScanResults() {
        if (wifiManager == null) {
            return new ArrayList<>();
        }
        return wifiScanner.getCachedScanResults();
    }

    /** 取消正在进行的扫描。 */
    public void cancelScan() {
        wifiScanner.cancel();
    }

    // =========================================================================
    // 连接 / 断开 / 绑定
    // =========================================================================

    /**
     * 快捷连接（自动识别模式与加密类型，默认绑定进程网络）。
     */
    public void connect(String ssid, String password, WifiConnectCallback callback) {
        WifiConnectConfig config = new WifiConnectConfig.Builder(ssid)
                .password(password)
                .build();
        connect(config, callback);
    }

    /**
     * 使用完整配置发起 Wi-Fi 连接。
     *
     * <p>若已有进行中的连接请求，会自动取消/释放前一次连接策略，避免多个 {@code NetworkCallback} 冲突。
     */
    public synchronized void connect(WifiConnectConfig config, WifiConnectCallback callback) {
        if (wifiManager == null || connectivityManager == null) {
            postConnectFailure(callback, WifiErrorCode.ERR_INTERNAL, "系统网络服务不可用");
            return;
        }
        if (config == null) {
            postConnectFailure(callback, WifiErrorCode.ERR_INVALID_PARAM, "连接配置不能为空");
            return;
        }
        if (!isWifiEnabled()) {
            postConnectFailure(callback, WifiErrorCode.ERR_WIFI_DISABLED,
                    WifiErrorCode.getMessage(WifiErrorCode.ERR_WIFI_DISABLED));
            return;
        }

        WifiSecurityType scannedType = hasLocationPermission()
                ? wifiScanner.findSecurityTypeInCache(config.getSsid())
                : WifiSecurityType.UNKNOWN;
        WifiSecurityType effectiveSecurity =
                WifiHelper.resolveEffectiveSecurityType(config, scannedType);

        WifiHelper.ValidationResult validation =
                WifiHelper.validateConfig(config, effectiveSecurity, Build.VERSION.SDK_INT);
        if (!validation.isValid()) {
            postConnectFailure(callback, validation.getErrorCode(), validation.getMessage());
            return;
        }

        // 选择目标策略
        WifiConnectStrategy targetStrategy = selectStrategy(config.getConnectMode());
        if (activeStrategy != null && activeStrategy != targetStrategy) {
            activeStrategy.disconnect();
        }
        activeStrategy = targetStrategy;
        targetStrategy.connect(config, effectiveSecurity, callback);
    }

    /** 取消当前进行中的连接请求（不会解除已完成连接上的 Specifier，如需断开请调用 {@link #disconnect()}）。 */
    public synchronized void cancelConnect() {
        if (activeStrategy != null) {
            activeStrategy.cancel();
        }
    }

    /** 断开当前由 SDK 建立的 Wi-Fi 连接并解除进程网络绑定。 */
    public synchronized void disconnect() {
        if (activeStrategy != null) {
            activeStrategy.disconnect();
            activeStrategy = null;
        } else {
            networkBinder.unbindProcessNetwork(connectivityManager);
        }
    }

    /**
     * 移除已保存的网络配置或系统建议。
     * <ul>
     *   <li>API 21–28：移除 Legacy {@code WifiConfiguration}</li>
     *   <li>API 29+：移除通过本 SDK 添加的 {@code WifiNetworkSuggestion}</li>
     * </ul>
     */
    public synchronized boolean removeNetwork(String ssid) {
        if (!WifiHelper.isValidSsid(ssid)) {
            return false;
        }
        String cleanSsid = WifiHelper.stripQuotes(ssid);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return suggestionStrategy != null && suggestionStrategy.removeSuggestionBySsid(cleanSsid);
        }
        return legacyStrategy.removeNetworkBySsid(cleanSsid);
    }

    /** 手动将当前进程绑定到指定 {@link Network}。 */
    public boolean bindProcessToNetwork(Network network) {
        return networkBinder.bindProcessToNetwork(connectivityManager, network);
    }

    /** 手动解除当前进程的网络绑定。 */
    public void unbindProcessNetwork() {
        networkBinder.unbindProcessNetwork(connectivityManager);
    }

    // =========================================================================
    // 状态监听与生命周期
    // =========================================================================

    /** 注册全局 Wi-Fi 状态监听器（回调在主线程）。 */
    public void addStateListener(WifiStateListener listener) {
        stateMonitor.addListener(listener);
    }

    /** 注销全局 Wi-Fi 状态监听器。 */
    public void removeStateListener(WifiStateListener listener) {
        stateMonitor.removeListener(listener);
    }

    /**
     * 释放所有广播接收器、取消待执行扫描与连接回调，并解除进程网络绑定。
     * 建议在页面退出或不再使用 SDK 时调用。
     */
    public synchronized void release() {
        wifiScanner.release();
        if (activeStrategy != null) {
            activeStrategy.disconnect();
            activeStrategy = null;
        }
        networkBinder.unbindProcessNetwork(connectivityManager);
        stateMonitor.release();
    }

    private WifiConnectStrategy selectStrategy(WifiConnectMode mode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return legacyStrategy;
        }
        if (mode == WifiConnectMode.SUGGESTION) {
            return suggestionStrategy;
        }
        return specifierStrategy;
    }

    private void postScanFailure(
            final WifiScanCallback callback, final int errorCode, final String message) {
        if (callback == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onScanFailure(errorCode, message);
            }
        });
    }

    private void postConnectFailure(
            final WifiConnectCallback callback, final int errorCode, final String message) {
        if (callback == null) {
            return;
        }
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                callback.onConnectFailure(errorCode, message);
            }
        });
    }
}
