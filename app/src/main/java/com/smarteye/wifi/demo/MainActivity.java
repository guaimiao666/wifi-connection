package com.smarteye.wifi.demo;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Network;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import com.smarteye.wifi.WifiConnector;
import com.smarteye.wifi.callback.WifiConnectCallback;
import com.smarteye.wifi.callback.WifiScanCallback;
import com.smarteye.wifi.callback.WifiStateListener;
import com.smarteye.wifi.model.WifiConnectConfig;
import com.smarteye.wifi.model.WifiConnectMode;
import com.smarteye.wifi.model.WifiConnectionInfo;
import com.smarteye.wifi.model.WifiScanResult;
import com.smarteye.wifi.model.WifiSecurityType;
import com.smarteye.wifi.model.WifiState;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * SmartEye Wi-Fi SDK Demo 主界面，演示扫描、连接、断开、状态监听与系统面板引导。
 */
public class MainActivity extends Activity {

    private static final int REQ_LOCATION_PERM = 1001;
    private static final int REQ_ADD_WIFI_NETWORK = 1002;

    private WifiConnector wifiConnector;
    private WifiScanAdapter scanAdapter;

    private TextView tvWifiState;
    private TextView tvCurrentInfo;
    private TextView tvEnvStatus;
    private TextView tvListHeader;
    private TextView tvLog;
    private ScrollView svLog;
    private RadioGroup rgConnectMode;
    private CheckBox cbBindProcess;

    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    private final WifiStateListener stateListener = new WifiStateListener() {
        @Override
        public void onWifiStateChanged(WifiState state) {
            appendLog("状态变化: Wi-Fi = " + state.name());
            refreshStatus();
        }

        @Override
        public void onNetworkConnected(WifiConnectionInfo info) {
            appendLog("网络已连接: " + (info == null ? "null" : info.getSsid() + " (" + info.getIpAddress() + ")"));
            refreshStatus();
        }

        @Override
        public void onNetworkDisconnected() {
            appendLog("网络已断开");
            refreshStatus();
        }

        @Override
        public void onRssiChanged(int rssi, int signalLevel) {
            refreshStatus();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        wifiConnector = WifiConnector.getInstance(this);
        WifiConnector.setLogEnabled(true);

        initViews();
        wifiConnector.addStateListener(stateListener);
        appendLog("SDK 初始化完成 (Android API " + Build.VERSION.SDK_INT + ")");
        refreshStatus();

        if (!wifiConnector.hasLocationPermission()) {
            requestLocationPermission();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    @Override
    protected void onDestroy() {
        wifiConnector.removeStateListener(stateListener);
        wifiConnector.release();
        super.onDestroy();
    }

    private void initViews() {
        tvWifiState = findViewById(R.id.tvWifiState);
        tvCurrentInfo = findViewById(R.id.tvCurrentInfo);
        tvEnvStatus = findViewById(R.id.tvEnvStatus);
        tvListHeader = findViewById(R.id.tvListHeader);
        tvLog = findViewById(R.id.tvLog);
        svLog = findViewById(R.id.svLog);
        rgConnectMode = findViewById(R.id.rgConnectMode);
        cbBindProcess = findViewById(R.id.cbBindProcess);

        ListView lvScanResults = findViewById(R.id.lvScanResults);
        scanAdapter = new WifiScanAdapter(this);
        lvScanResults.setAdapter(scanAdapter);
        lvScanResults.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                WifiScanResult item = scanAdapter.getItem(position);
                showConnectDialog(item.getSsid(), item.getSecurityType(), item.getBssid(), false);
            }
        });

        findViewById(R.id.btnOpenWifiPanel).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                wifiConnector.openWifiSettingsPanel(MainActivity.this);
            }
        });
        findViewById(R.id.btnOpenLocation).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                wifiConnector.openLocationSettings(MainActivity.this);
            }
        });
        findViewById(R.id.btnRequestPerm).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestLocationPermission();
            }
        });
        findViewById(R.id.btnScan).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                doScan();
            }
        });
        findViewById(R.id.btnManualConnect).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showConnectDialog("", WifiSecurityType.UNKNOWN, "", false);
            }
        });
        findViewById(R.id.btnDisconnect).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                wifiConnector.disconnect();
                appendLog("已调用 disconnect() 断开并解绑进程网络");
                refreshStatus();
            }
        });
        findViewById(R.id.btnAddSystem).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    Toast.makeText(MainActivity.this, "需要 Android 11 (API 30+)", Toast.LENGTH_SHORT).show();
                    appendLog("当前系统 API " + Build.VERSION.SDK_INT + " 不支持 ACTION_WIFI_ADD_NETWORKS");
                    return;
                }
                showConnectDialog("", WifiSecurityType.WPA2, "", true);
            }
        });
        findViewById(R.id.btnClearLog).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tvLog.setText("");
            }
        });
    }

    private void requestLocationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            requestPermissions(
                    new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    },
                    REQ_LOCATION_PERM);
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION_PERM) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            appendLog("定位权限申请结果: " + (granted ? "已授予" : "已拒绝"));
            refreshStatus();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_ADD_WIFI_NETWORK) {
            appendLog("系统保存网络面板返回 resultCode=" + resultCode);
            refreshStatus();
        }
    }

    private void doScan() {
        appendLog("开始扫描周边 Wi-Fi...");
        wifiConnector.startScan(true, new WifiScanCallback() {
            @Override
            public void onScanSuccess(List<WifiScanResult> results) {
                scanAdapter.setItems(results);
                tvListHeader.setText("附近 Wi-Fi 列表（共 " + results.size() + " 个，点击连接）");
                appendLog("扫描完成，共发现 " + results.size() + " 个 Wi-Fi");
            }

            @Override
            public void onScanFailure(int errorCode, String message) {
                appendLog("扫描失败 [" + errorCode + "]: " + message);
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showConnectDialog(
            String presetSsid,
            WifiSecurityType presetSecurity,
            String presetBssid,
            final boolean saveToSystemOnly) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_connect_wifi, null);
        final EditText etSsid = dialogView.findViewById(R.id.etSsid);
        final EditText etPassword = dialogView.findViewById(R.id.etPassword);
        final CheckBox cbShowPassword = dialogView.findViewById(R.id.cbShowPassword);
        final Spinner spSecurity = dialogView.findViewById(R.id.spSecurity);
        final EditText etBssid = dialogView.findViewById(R.id.etBssid);
        final EditText etTimeout = dialogView.findViewById(R.id.etTimeout);
        final CheckBox cbHiddenSsid = dialogView.findViewById(R.id.cbHiddenSsid);

        final String[] secLabels = {"自动识别", "OPEN", "WPA2", "WPA3", "WEP"};
        final WifiSecurityType[] secValues = {
                WifiSecurityType.UNKNOWN,
                WifiSecurityType.OPEN,
                WifiSecurityType.WPA2,
                WifiSecurityType.WPA3,
                WifiSecurityType.WEP
        };
        spSecurity.setAdapter(new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_dropdown_item, secLabels));

        etSsid.setText(presetSsid);
        etBssid.setText(presetBssid);
        for (int i = 0; i < secValues.length; i++) {
            if (secValues[i] == presetSecurity) {
                spSecurity.setSelection(i);
                break;
            }
        }

        cbShowPassword.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                etPassword.setInputType(isChecked
                        ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                        : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                etPassword.setSelection(etPassword.getText().length());
            }
        });

        String title = saveToSystemOnly ? "保存到系统网络 (API 30+)" : "连接 Wi-Fi";
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(dialogView)
                .setPositiveButton(saveToSystemOnly ? "拉起保存面板" : "连接",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                String ssid = etSsid.getText().toString().trim();
                                String password = etPassword.getText().toString();
                                String bssid = etBssid.getText().toString().trim();
                                WifiSecurityType security = secValues[spSecurity.getSelectedItemPosition()];
                                long timeoutMs = 30_000L;
                                try {
                                    timeoutMs = Long.parseLong(etTimeout.getText().toString().trim()) * 1000L;
                                } catch (NumberFormatException ignored) {
                                    // 使用默认超时
                                }

                                WifiConnectMode mode = rgConnectMode.getCheckedRadioButtonId() == R.id.rbSuggestion
                                        ? WifiConnectMode.SUGGESTION
                                        : WifiConnectMode.SPECIFIER;

                                WifiConnectConfig.Builder builder = new WifiConnectConfig.Builder(ssid)
                                        .password(password)
                                        .hiddenSsid(cbHiddenSsid.isChecked())
                                        .timeoutMs(timeoutMs)
                                        .connectMode(mode)
                                        .bindProcessToNetwork(cbBindProcess.isChecked());
                                if (!bssid.isEmpty()) {
                                    builder.bssid(bssid);
                                }
                                if (security != WifiSecurityType.UNKNOWN) {
                                    builder.securityType(security);
                                }
                                WifiConnectConfig config = builder.build();

                                if (saveToSystemOnly) {
                                    boolean ok = wifiConnector.openAddNetworkSettings(
                                            MainActivity.this, config, REQ_ADD_WIFI_NETWORK);
                                    appendLog("拉起系统保存面板: " + (ok ? "成功" : "失败（请检查参数）"));
                                } else {
                                    doConnect(config);
                                }
                            }
                        })
                .setNegativeButton("取消", null)
                .show();
    }

    private void doConnect(WifiConnectConfig config) {
        appendLog("发起连接: " + config.toString());
        wifiConnector.connect(config, new WifiConnectCallback() {
            @Override
            public void onConnectSuccess(WifiConnectionInfo info, Network network) {
                String msg = "连接成功: " + (info == null ? "" : info.getSsid()
                        + ", IP=" + info.getIpAddress()
                        + ", 绑定进程=" + info.isBoundToProcess());
                appendLog(msg);
                Toast.makeText(MainActivity.this, "连接成功", Toast.LENGTH_SHORT).show();
                refreshStatus();
            }

            @Override
            public void onConnectFailure(int errorCode, String message) {
                appendLog("连接失败 [" + errorCode + "]: " + message);
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                refreshStatus();
            }
        });
    }

    private void refreshStatus() {
        WifiState state = wifiConnector.getWifiState();
        tvWifiState.setText("Wi-Fi 状态: " + state.name() + "  (SDK API " + Build.VERSION.SDK_INT + ")");
        tvWifiState.setTextColor(getResources().getColor(
                state == WifiState.ENABLED ? R.color.statusGreen : R.color.statusRed));

        WifiConnectionInfo info = wifiConnector.getCurrentConnectionInfo();
        if (info != null && !info.getSsid().isEmpty() && !"<unknown ssid>".equalsIgnoreCase(info.getSsid())) {
            tvCurrentInfo.setText("当前连接: " + info.getSsid()
                    + " | IP: " + info.getIpAddress()
                    + " | RSSI: " + info.getRssi() + " dBm"
                    + " | 进程绑定: " + (info.isBoundToProcess() ? "是" : "否"));
        } else {
            tvCurrentInfo.setText("当前连接: 未连接或无定位权限读取 SSID | 进程绑定: "
                    + (wifiConnector.isProcessBoundToNetwork() ? "是" : "否"));
        }

        boolean hasPerm = wifiConnector.hasLocationPermission();
        boolean locOn = wifiConnector.isLocationEnabled();
        tvEnvStatus.setText("定位权限: " + (hasPerm ? "已授予" : "未授予")
                + "  |  定位服务: " + (locOn ? "已开启" : "未开启"));
    }

    private void appendLog(String msg) {
        String line = "[" + timeFormat.format(new Date()) + "] " + msg + "\n";
        tvLog.append(line);
        svLog.post(new Runnable() {
            @Override
            public void run() {
                svLog.fullScroll(View.FOCUS_DOWN);
            }
        });
    }
}
