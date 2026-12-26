# SmartEye Android Wi-Fi 连接 SDK (`com.smarteye.wifi`)

纯 Java、零第三方依赖、不依赖 AndroidX 的 Android Wi-Fi 连接 SDK，完整适配 **Android 5.0 – Android 11（API 21 – 30）**，同时支持设备热点直连（`WifiNetworkSpecifier` + 进程网络绑定）与系统建议/保存模式（`WifiNetworkSuggestion` / `ACTION_WIFI_ADD_NETWORKS`）。

---

## 一、如何集成

### 1.1 环境与工具链要求

| 项目 | 版本 / 说明 |
| :--- | :--- |
| 开发语言 | Java 8（无 Kotlin 依赖） |
| AGP / Gradle | `3.5.4` / `5.4.1` |
| `minSdkVersion` | `21`（Android 5.0） |
| `compileSdkVersion` / `targetSdkVersion` | `30`（Android 11） |
| AndroidX | **不使用**（`android.useAndroidX=false`、`android.enableJetifier=false`） |
| 传递依赖 | **0**（纯 Android 原生 Framework API） |
| 编译 JDK | JDK 8（如 Corretto 1.8 / Zulu 8） |

### 1.2 打包输出 `.aar`

在工程根目录执行（Windows PowerShell 下请确保 `JAVA_HOME` 指向 JDK 8）：

```powershell
$env:JAVA_HOME = 'C:\Users\MECHREVO\.jdks\corretto-1.8.0_512'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\gradlew.bat :wifi-sdk:assembleRelease
```

产物路径：`wifi-sdk/build/outputs/aar/wifi-sdk-release.aar`

### 1.3 两种引入方式

#### 方式 A：源码模块依赖（推荐用于联调）

1. 在宿主工程 `settings.gradle` 中加入模块：
   ```groovy
   include ':app', ':wifi-sdk'
   ```
2. 在宿主模块 `build.gradle` 中添加依赖：
   ```groovy
   dependencies {
       implementation project(':wifi-sdk')
   }
   ```

#### 方式 B：本地 `.aar` 引入

1. 将 `wifi-sdk-release.aar` 复制到宿主模块 `libs/` 目录。
2. 在宿主模块 `build.gradle` 中配置 `flatDir` 并引入（零传递依赖，无需额外添加三方库）：
   ```groovy
   repositories {
       flatDir {
           dirs 'libs'
       }
   }

   dependencies {
       implementation(name: 'wifi-sdk-release', ext: 'aar')
   }
   ```

### 1.4 权限与系统定位配置

SDK 的 `AndroidManifest.xml` 已自动声明以下权限，Gradle 构建时会自动合并到宿主 App：

```xml
<uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
<uses-permission android:name="android.permission.CHANGE_WIFI_STATE" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
<uses-permission android:name="android.permission.CHANGE_NETWORK_STATE" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
```

> **重要说明**：
> - **Android 6.0+（API 23+）**：扫描 Wi-Fi 与读取真实 SSID（否则返回 `<unknown ssid>`）前，宿主 App 必须动态申请 `ACCESS_FINE_LOCATION` 运行时权限，且用户必须开启**系统定位服务开关**。
> - **Android 10+（API 29+）**：系统禁止普通 App 静默开关 Wi-Fi，如需开启请引导用户调用 `openWifiSettingsPanel(context)`。
> - 若连接后需要在 App 内发起 HTTP / Socket 通信，请宿主 App 自身在 `AndroidManifest.xml` 中声明 `android.permission.INTERNET`。

### 1.5 混淆规则

`:wifi-sdk` 已通过 `consumerProguardFiles 'consumer-rules.pro'` 自动携带混淆规则，使用模块依赖或 `.aar` 时默认生效。如宿主工程手动管理混淆规则，请确保保留：

```proguard
-keep class com.smarteye.wifi.WifiConnector { *; }
-keep class com.smarteye.wifi.model.** { *; }
-keep class com.smarteye.wifi.callback.** { *; }
-keepclassmembers enum com.smarteye.wifi.model.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepattributes Signature,InnerClasses,EnclosingMethod
```

### 1.6 常见问题排查

1. **Gradle 5.4.1 构建报 JDK 版本不兼容**：系统默认 `JAVA_HOME` 若为 JDK 17，请切换为 JDK 8 再执行 `gradlew`。
2. **扫描返回 `ERR_SCAN_FAILED` 或结果不更新**：Android 9+ 对前台 App 限流为每 2 分钟最多 4 次 `startScan()`。SDK 默认开启 `allowCachedOnThrottle = true` 自动回退返回缓存结果。
3. **Android 10+ 连接无外网设备热点后 Socket 请求超时/走了 4G**：请保持 `WifiConnectConfig.Builder.bindProcessToNetwork(true)`（默认已开启）。
4. **Android 10+ 连接成功后立刻自动断开**：检查是否过早调用了 `WifiConnector.disconnect()` 或 `release()`（如在页面跳转 `onPause` 中误调 `release()`）。
5. **Android 10+ 无法连接 WEP 加密网络**：系统原生 `WifiNetworkSpecifier` / `WifiNetworkSuggestion` 均不支持 WEP，SDK 会提前返回 `ERR_UNSUPPORTED_SECURITY`。

---

## 二、如何使用接口

### 2.1 核心门面类 `com.smarteye.wifi.WifiConnector`

| 方法签名 | 说明 |
| :--- | :--- |
| `static WifiConnector getInstance(Context context)` | 获取全局单例（内部自动持有 `ApplicationContext`） |
| `static void setLogEnabled(boolean enabled)` | 开启/关闭日志（Tag: `SmartEyeWifi`，默认 `true`） |
| `boolean isWifiEnabled()` | 判断系统 Wi-Fi 开关是否开启 |
| `WifiState getWifiState()` | 获取当前 Wi-Fi 开关状态枚举 |
| `boolean hasLocationPermission()` | API 23+ 检查是否已授予 `ACCESS_FINE_LOCATION` |
| `boolean isLocationEnabled()` | API 23+ 检查系统定位服务是否开启 |
| `boolean setWifiEnabled(boolean enabled)` | API < 29 静默开关 Wi-Fi；API 29+ 返回 `false` |
| `void openWifiSettingsPanel(Context context)` | API 29+ 拉起 Wi-Fi 悬浮面板，低版本跳转 Wi-Fi 设置页 |
| `void openLocationSettings(Context context)` | 跳转系统定位设置页 |
| `boolean openAddNetworkSettings(Activity activity, WifiConnectConfig config, int requestCode)` | API 30+ 拉起系统“保存网络”弹窗 |
| `WifiConnectionInfo getCurrentConnectionInfo()` | 读取当前已连接 Wi-Fi 信息快照 |
| `boolean isProcessBoundToNetwork()` | 当前进程是否已绑定指定 Wi-Fi 网络 |
| `void startScan(WifiScanCallback callback)` | 启动扫描（限流时默认回退缓存） |
| `void startScan(boolean allowCachedOnThrottle, WifiScanCallback callback)` | 启动扫描（可控制限流/超时回退策略） |
| `List<WifiScanResult> getCachedScanResults()` | 立即读取去重排序后的系统缓存扫描列表 |
| `void cancelScan()` | 取消进行中的扫描 |
| `void connect(String ssid, String password, WifiConnectCallback callback)` | 快捷连接（自动识别模式与加密类型，默认绑定进程网络） |
| `void connect(WifiConnectConfig config, WifiConnectCallback callback)` | 使用完整配置发起连接 |
| `void cancelConnect()` | 取消进行中的连接请求 |
| `void disconnect()` | 断开当前由 SDK 建立的连接并解绑进程网络 |
| `boolean removeNetwork(String ssid)` | 移除 Legacy 保存配置或本 SDK 添加的 Suggestion |
| `boolean bindProcessToNetwork(Network network)` | 手动绑定当前进程默认网络 |
| `void unbindProcessNetwork()` | 手动解除进程网络绑定 |
| `void addStateListener(WifiStateListener listener)` | 注册全局 Wi-Fi 状态监听 |
| `void removeStateListener(WifiStateListener listener)` | 注销全局 Wi-Fi 状态监听 |
| `void release()` | 释放广播、取消扫描与连接、解除进程绑定 |

### 2.2 `WifiConnectConfig.Builder` 参数表

| Builder 方法 | 类型 | 默认值 | 说明 |
| :--- | :--- | :--- | :--- |
| `new Builder(String ssid)` | `String` | 必填 | 目标 Wi-Fi 名称（自动剥离首尾双引号） |
| `password(String)` | `String` | `null` | Wi-Fi 密码（开放网络留空；WPA/WPA2/WPA3 需 8–63 位，WPA/WPA2 也支持 64 位 Hex PSK） |
| `bssid(String)` | `String` | `null` | 目标 AP 的 MAC 地址（`AA:BB:CC:DD:EE:FF`） |
| `securityType(WifiSecurityType)` | enum | `null` | 加密类型；不传时按「扫描缓存 -> 是否填密码」自动推导 |
| `hiddenSsid(boolean)` | `boolean` | `false` | 是否为隐藏网络 |
| `timeoutMs(long)` | `long` | `30000` | 连接超时毫秒数（下限钳位为 `5000`） |
| `connectMode(WifiConnectMode)` | enum | `AUTO` | `AUTO` / `SPECIFIER` / `SUGGESTION` |
| `bindProcessToNetwork(boolean)` | `boolean` | `true` | 连接成功后是否将进程流量绑定到该 Wi-Fi |
| `removePreviousSuggestion(boolean)` | `boolean` | `true` | `SUGGESTION` 模式下添加前是否先移除同 SSID 旧建议 |
| `appInteractionRequired(boolean)` | `boolean` | `false` | `SUGGESTION` 模式下是否需要应用交互确认 |

> 安全提示：`WifiConnectConfig.toString()` 会自动将密码脱敏为 `******`，不会向日志泄露明文密码。

### 2.3 回调接口与线程模型

所有公共接口均为纯 Java 接口（不含 `default` / `static` 方法，避免低版本消费者 D8 desugar 异常），**全部回调均由 SDK 统一切换至主线程（Main Looper）派发**：

- `WifiScanCallback`：`onScanSuccess(List<WifiScanResult>)`、`onScanFailure(int errorCode, String message)`
- `WifiConnectCallback`：`onConnectSuccess(WifiConnectionInfo info, Network network)`、`onConnectFailure(int errorCode, String message)`（单次请求严格只回调一次）
- `WifiStateListener`（及空实现适配器 `SimpleWifiStateListener`）：`onWifiStateChanged(WifiState)`、`onNetworkConnected(WifiConnectionInfo)`、`onNetworkDisconnected()`、`onRssiChanged(int rssi, int signalLevel)`

### 2.4 状态机与错误码说明

```text
IDLE ──connect()──► CONNECTING ──onAvailable / CONNECTED──► CONNECTED ──disconnect() / onLost()──► DISCONNECTED
                         │
                         ├──cancel() / timeout / auth error / onUnavailable()──► FAILED / CANCELLED
```

| 常量 | 值 | 说明 |
| :--- | :--- | :--- |
| `ERR_INVALID_PARAM` | `1001` | 参数非法（SSID 为空、BSSID 格式错误、密码长度不合法等） |
| `ERR_WIFI_DISABLED` | `1002` | Wi-Fi 开关未开启 |
| `ERR_PERMISSION_DENIED` | `1003` | 缺少定位或网络控制权限 |
| `ERR_LOCATION_DISABLED` | `1004` | 系统定位服务未开启 |
| `ERR_SCAN_FAILED` | `1005` | 扫描启动失败或超时 |
| `ERR_ADD_NETWORK_FAILED` | `2001` | Legacy `addNetwork()` 返回 `-1` |
| `ERR_ENABLE_NETWORK_FAILED` | `2002` | Legacy `enableNetwork()` 返回 `false` |
| `ERR_AUTH_FAILED` | `2003` | 认证失败（密码错误） |
| `ERR_TIMEOUT` | `2004` | 连接超时 |
| `ERR_USER_REJECTED_OR_UNAVAILABLE` | `2005` | 用户拒绝弹窗或目标网络不可用（Android 10+ `onUnavailable`） |
| `ERR_SUGGESTION_FAILED` | `2006` | `addNetworkSuggestions()` 返回错误状态码 |
| `ERR_CANCELLED` | `2007` | 连接请求已主动取消或被新请求抢占 |
| `ERR_UNSUPPORTED_SECURITY` | `2008` | 当前系统/模式不支持该加密类型（如 EAP、API < 29 的 WPA3、API 29+ 的 WEP） |
| `ERR_INTERNAL` | `2999` | 内部未知异常 |

### 2.5 完整 Java 调用示例

```java
WifiConnector connector = WifiConnector.getInstance(this);
WifiConnector.setLogEnabled(true);

// 1. 监听全局 Wi-Fi 状态
connector.addStateListener(new SimpleWifiStateListener() {
    @Override
    public void onNetworkConnected(WifiConnectionInfo info) {
        Log.d("Demo", "已连接: " + (info != null ? info.getSsid() : ""));
    }

    @Override
    public void onNetworkDisconnected() {
        Log.d("Demo", "已断开");
    }
});

// 2. 扫描周边 Wi-Fi（需确保已申请 ACCESS_FINE_LOCATION 并开启定位开关）
connector.startScan(new WifiScanCallback() {
    @Override
    public void onScanSuccess(List<WifiScanResult> results) {
        for (WifiScanResult item : results) {
            Log.d("Demo", item.getSsid() + " [" + item.getSecurityType() + "] " + item.getRssi() + "dBm");
        }
    }

    @Override
    public void onScanFailure(int errorCode, String message) {
        Log.e("Demo", "扫描失败 " + errorCode + ": " + message);
    }
});

// 3. 连接设备热点（Android 10+ 默认使用 Specifier 直连并自动绑定进程网络）
WifiConnectConfig config = new WifiConnectConfig.Builder("SmartEye_Cam_01")
        .password("12345678")
        .securityType(WifiSecurityType.WPA2)
        .connectMode(WifiConnectMode.AUTO)
        .bindProcessToNetwork(true)
        .timeoutMs(25_000L)
        .build();

connector.connect(config, new WifiConnectCallback() {
    @Override
    public void onConnectSuccess(WifiConnectionInfo info, Network network) {
        Log.i("Demo", "连接成功 IP=" + info.getIpAddress() + ", bound=" + info.isBoundToProcess());
    }

    @Override
    public void onConnectFailure(int errorCode, String message) {
        Log.e("Demo", "连接失败 [" + errorCode + "] " + message);
    }
});

// 4. 断开与释放（建议在不再需要连接/退出组件时调用）
// connector.disconnect();
// connector.release();
```

---

## 三、怎么实现的

### 3.1 跨版本机制差异

| 能力 | Android 5.0–9 (API 21–28) | Android 10–11 (API 29–30) |
| :--- | :--- | :--- |
| 连接 API | `WifiConfiguration` + `WifiManager.addNetwork()` / `enableNetwork()` | `WifiNetworkSpecifier` + `ConnectivityManager.requestNetwork()`（直连）<br>`WifiNetworkSuggestion`（系统建议）<br>`Settings.ACTION_WIFI_ADD_NETWORKS`（API 30 系统保存面板） |
| 开关 Wi-Fi | 支持 `setWifiEnabled()` | 禁止静默开关，使用 `Settings.Panel.ACTION_WIFI` |
| 密码错误检测 | 监听 `SUPPLICANT_STATE_CHANGED_ACTION` 的 `ERROR_AUTHENTICATING` | 系统弹窗内直接提示，超时/取消回调 `onUnavailable()` |
| 无外网热点通信 | 通常自动路由 | 必须移除 `NET_CAPABILITY_INTERNET` 并绑定进程网络 |

### 3.2 模块分层架构

```mermaid
flowchart TD
    App["宿主 App / :app Demo"] --> Facade["WifiConnector (统一门面 / 单例)"]
    Facade --> Helper["WifiHelper (纯 Java 校验/解析/信号算法)"]
    Facade --> Scanner["WifiScanner (扫描 / 限流兜底 / 去重排序)"]
    Facade --> Monitor["WifiStateMonitor (全局状态广播分发)"]
    Facade --> Binder["NetworkBinder (跨版本进程网络绑定)"]
    Facade --> Strategy{"WifiConnectStrategy (策略路由)"}
    Strategy -->|"API 21-28"| Legacy["LegacyWifiConnectStrategy"]
    Strategy -->|"API 29+ AUTO / SPECIFIER"| Specifier["SpecifierWifiConnectStrategy"]
    Strategy -->|"API 29+ SUGGESTION"| Suggestion["SuggestionWifiConnectStrategy"]
```

### 3.3 关键类职责与核心难点解析

1. **移除 `NET_CAPABILITY_INTERNET`（`SpecifierWifiConnectStrategy`）**
   Android 10+ 调用 `ConnectivityManager.requestNetwork()` 时默认要求目标网络具备互联网能力。对于摄像头、传感器等**无外网局域网热点**，若不显式调用 `.removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)`，系统会一直等待验证而导致连接失败或超时。

2. **进程网络绑定（`NetworkBinder`）**
   连接无外网 Wi-Fi 后，Android 会因蜂窝数据有外网而继续将应用流量路由至 4G/5G。`NetworkBinder` 在 API 23+ 调用 `ConnectivityManager.bindProcessToNetwork(network)`，在 API 21–22 调用 `ConnectivityManager.setProcessDefaultNetwork(network)`，并在 `disconnect()` 或 `onLost()` 时精准解绑，防止断网后后续业务流量“黑洞”。

3. **`NetworkCallback` 保活与防泄漏**
   Android 10+ 的 `WifiNetworkSpecifier` 连接与 `NetworkCallback` 生命周期强绑定：一旦在 `onAvailable()` 中注销回调，系统会立即切断 Wi-Fi。SDK 仅在下一次 `connect()` 抢占、`disconnect()` 或 `release()` 时注销并置空引用。

4. **Legacy 快速失败与配置复用（`LegacyWifiConnectStrategy`）**
   - 发起连接前通过 `getConfiguredNetworks()` 查找同名 SSID，避免重复创建垃圾配置；若 `updateNetwork()` 因权限/ROM 限制返回 `-1` 则平滑降级至 `addNetwork()`。
   - 同时监听 `SUPPLICANT_STATE_CHANGED_ACTION`，捕获 `WifiManager.ERROR_AUTHENTICATING` 时立即回调 `ERR_AUTH_FAILED`，无需干等 30 秒超时。

5. **单次回调原子保证与扫描限流兼容**
   - 所有异步扫描与连接流程均通过 `AtomicBoolean.compareAndSet(false, true)` 确保成功/失败/取消/超时互斥，严格只回调一次且统一派发至主线程。
   - `WifiScanner` 针对 Android 9+ 扫描限流（`startScan()` 返回 `false` 或 `EXTRA_RESULTS_UPDATED=false`）提供 `allowCachedOnThrottle` 兜底策略，同时按 SSID 去重（保留 RSSI 最强 AP）并按「当前已连接优先 + RSSI 降序」输出。

6. **零依赖纯 Java 兼容设计**
   - 不使用任何 `androidx.annotation.*` 注解，API 29/30 策略类使用 `android.annotation.TargetApi`；
   - 信号强度计算使用纯 Java `WifiHelper.calculateSignalLevel()`（与系统 `-100 ~ -55 dBm` 算法一致），兼容 API 21–30 且支持 JVM 单元测试直跑；
   - 所有公共接口不包含 `default` / `static` 方法，确保低版本接入方无 D8 desugar 风险。
