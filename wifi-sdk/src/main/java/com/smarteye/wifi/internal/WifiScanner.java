package com.smarteye.wifi.internal;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;

import com.smarteye.wifi.callback.WifiScanCallback;
import com.smarteye.wifi.model.WifiErrorCode;
import com.smarteye.wifi.model.WifiScanResult;
import com.smarteye.wifi.model.WifiSecurityType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 负责 Wi-Fi 周边扫描、限流兜底、结果去重与排序。
 */
public final class WifiScanner {

    private static final long SCAN_TIMEOUT_MS = 10_000L;

    private final Context appContext;
    private final WifiManager wifiManager;
    private final Handler mainHandler;

    private BroadcastReceiver scanReceiver;
    private Runnable timeoutRunnable;
    private AtomicBoolean activeFlag = new AtomicBoolean(false);
    private WifiScanCallback currentCallback;

    public WifiScanner(Context appContext, WifiManager wifiManager, Handler mainHandler) {
        this.appContext = appContext;
        this.wifiManager = wifiManager;
        this.mainHandler = mainHandler;
    }

    /**
     * 启动一次 Wi-Fi 扫描。
     *
     * @param allowCachedOnThrottle 当系统因 Android 9+ 限流导致 {@code startScan()} 返回 false 时，
     *                              是否允许直接返回上次缓存结果
     * @param callback              扫描结果回调（主线程）
     */
    @SuppressWarnings("deprecation")
    public void startScan(final boolean allowCachedOnThrottle, final WifiScanCallback callback) {
        cancel();

        final AtomicBoolean finished = new AtomicBoolean(false);
        this.activeFlag = finished;
        this.currentCallback = callback;

        scanReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (!WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(intent.getAction())) {
                    return;
                }
                boolean updated = true;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, true);
                }
                WifiLogger.d("Scan results received, updated=" + updated);
                if (!updated && !allowCachedOnThrottle) {
                    finishFailure(finished, callback, WifiErrorCode.ERR_SCAN_FAILED,
                            "系统未返回最新扫描结果（可能触发 Android 扫描频率限制）");
                    return;
                }
                List<WifiScanResult> parsed = getCachedScanResults();
                finishSuccess(finished, callback, parsed);
            }
        };

        try {
            appContext.registerReceiver(scanReceiver,
                    new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION));
        } catch (Exception e) {
            finishFailure(finished, callback, WifiErrorCode.ERR_INTERNAL,
                    "注册扫描广播失败: " + e.getMessage());
            return;
        }

        timeoutRunnable = new Runnable() {
            @Override
            public void run() {
                List<WifiScanResult> cached = getCachedScanResults();
                if (allowCachedOnThrottle && !cached.isEmpty()) {
                    WifiLogger.w("Scan timed out, falling back to cached results (" + cached.size() + ")");
                    finishSuccess(finished, callback, cached);
                } else {
                    finishFailure(finished, callback, WifiErrorCode.ERR_SCAN_FAILED,
                            "Wi-Fi 扫描超时");
                }
            }
        };
        mainHandler.postDelayed(timeoutRunnable, SCAN_TIMEOUT_MS);

        boolean started;
        try {
            started = wifiManager.startScan();
        } catch (SecurityException e) {
            finishFailure(finished, callback, WifiErrorCode.ERR_PERMISSION_DENIED,
                    "缺少扫描所需权限: " + e.getMessage());
            return;
        } catch (Exception e) {
            finishFailure(finished, callback, WifiErrorCode.ERR_INTERNAL,
                    "调用 startScan 异常: " + e.getMessage());
            return;
        }

        if (!started) {
            List<WifiScanResult> cached = getCachedScanResults();
            if (allowCachedOnThrottle && !cached.isEmpty()) {
                WifiLogger.w("startScan() throttled, returning cached results (" + cached.size() + ")");
                finishSuccess(finished, callback, cached);
            } else {
                finishFailure(finished, callback, WifiErrorCode.ERR_SCAN_FAILED,
                        "startScan() 返回 false，可能触发系统扫描限流（Android 9+ 前台每 2 分钟最多 4 次）");
            }
        }
    }

    /** 读取系统缓存的扫描结果，并完成去重、当前连接标记与排序。 */
    public List<WifiScanResult> getCachedScanResults() {
        List<ScanResult> rawList;
        try {
            rawList = wifiManager.getScanResults();
        } catch (SecurityException e) {
            WifiLogger.w("No permission to read scan results: " + e.getMessage());
            return Collections.emptyList();
        } catch (Exception e) {
            WifiLogger.e("getScanResults failed", e);
            return Collections.emptyList();
        }
        if (rawList == null || rawList.isEmpty()) {
            return Collections.emptyList();
        }

        String connectedSsid = "";
        try {
            WifiInfo info = wifiManager.getConnectionInfo();
            if (info != null) {
                connectedSsid = WifiHelper.stripQuotes(info.getSSID());
            }
        } catch (Exception ignored) {
            // 忽略获取当前连接信息异常
        }

        Map<String, WifiScanResult> dedupMap = new LinkedHashMap<>();
        for (ScanResult raw : rawList) {
            if (raw == null || !WifiHelper.isValidSsid(raw.SSID)) {
                continue;
            }
            String ssid = raw.SSID;
            int level = WifiHelper.calculateSignalLevel(raw.level, 5);
            WifiSecurityType securityType = WifiSecurityType.fromCapabilities(raw.capabilities);
            boolean isConnected = WifiHelper.isValidSsid(connectedSsid) && connectedSsid.equals(ssid);
            WifiScanResult item = new WifiScanResult(
                    ssid,
                    raw.BSSID,
                    raw.level,
                    level,
                    raw.frequency,
                    raw.capabilities,
                    securityType,
                    isConnected,
                    raw.timestamp);

            WifiScanResult existing = dedupMap.get(ssid);
            if (existing == null || item.getRssi() > existing.getRssi()) {
                dedupMap.put(ssid, item);
            }
        }

        List<WifiScanResult> sorted = new ArrayList<>(dedupMap.values());
        Collections.sort(sorted, new Comparator<WifiScanResult>() {
            @Override
            public int compare(WifiScanResult a, WifiScanResult b) {
                if (a.isConnected() != b.isConnected()) {
                    return a.isConnected() ? -1 : 1;
                }
                return Integer.compare(b.getRssi(), a.getRssi());
            }
        });
        return sorted;
    }

    /** 在缓存扫描结果中查找指定 SSID 的加密类型。 */
    public WifiSecurityType findSecurityTypeInCache(String ssid) {
        if (!WifiHelper.isValidSsid(ssid)) {
            return WifiSecurityType.UNKNOWN;
        }
        String target = WifiHelper.stripQuotes(ssid);
        List<WifiScanResult> cached = getCachedScanResults();
        for (WifiScanResult item : cached) {
            if (target.equals(item.getSsid())) {
                return item.getSecurityType();
            }
        }
        return WifiSecurityType.UNKNOWN;
    }

    /** 取消当前扫描并释放广播接收器。 */
    public void cancel() {
        activeFlag.set(true);
        cleanup();
        currentCallback = null;
    }

    public void release() {
        cancel();
    }

    private void finishSuccess(
            final AtomicBoolean flag,
            final WifiScanCallback callback,
            final List<WifiScanResult> results) {
        if (!flag.compareAndSet(false, true)) {
            return;
        }
        cleanup();
        if (callback != null) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onScanSuccess(results);
                }
            });
        }
    }

    private void finishFailure(
            final AtomicBoolean flag,
            final WifiScanCallback callback,
            final int errorCode,
            final String message) {
        if (!flag.compareAndSet(false, true)) {
            return;
        }
        cleanup();
        if (callback != null) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    callback.onScanFailure(errorCode, message);
                }
            });
        }
    }

    private void cleanup() {
        if (timeoutRunnable != null) {
            mainHandler.removeCallbacks(timeoutRunnable);
            timeoutRunnable = null;
        }
        if (scanReceiver != null) {
            try {
                appContext.unregisterReceiver(scanReceiver);
            } catch (IllegalArgumentException ignored) {
                // 可能已注销
            }
            scanReceiver = null;
        }
    }
}
