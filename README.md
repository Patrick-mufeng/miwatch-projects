# miwatch-projects

小米手表(Xiaomi Mi Watch XMWT01,Wear OS 2)项目合集。全部项目都面向同一块实机开发,以下手表参数均经过实测或多方来源交叉验证,供同样拿这块表做开发的人参考。

---

## 小米手表(XMWT01)参数详解

### 基本参数

| 项目 | 值 |
|---|---|
| 产品名 | 小米手表(2019 年 11 月发布,初代) |
| 型号 | XMWT01 |
| 代号 | `baiji`(`ro.boot.hardware=baiji`,产品名 `baiji_sw`) |
| SoC | 高通 MSM8909W(Snapdragon Wear 3100 + QCC1110),四核 Cortex-A7 @ 1.2 GHz |
| 架构 | **32 位 armeabi-v7a**,不支持 64 位 |
| 系统 | Wear OS 2,基于 Android 9(API 28);界面为小米定制 MIUI for Watch |
| 内核 | Linux 4.9.112 |
| 内存 / 存储 | 1 GB LPDDR2 / 8 GB eMMC(可用约 897 MB 内存,约 400 MB 空闲) |
| 屏幕 | 1.78 英寸 AMOLED,**368×448**,326 PPI,方形 |
| 默认 DPI | 320(约 184×224 dp) |
| 机身 | 44.69 × 36.92 mm,约 44 g;第三代大猩猩玻璃 + 铝合金中框 + 不锈钢表冠 |
| 连接 | eSIM(LTE)、蓝牙 4.2、Wi-Fi 802.11 b/g/n(2.4 GHz)、NFC |
| 定位 | GPS + GLONASS + 北斗 |
| 传感器 | PPG 心率、压力、睡眠;气压计(icp101xx)、电子罗盘(ak0991x) |
| 电池 | 570 mAh,官方续航约 36 小时;系统限制充电电流,充电偏慢 |
| 输入 | 触屏 + 可旋转表冠(表冠转动会发出滚动事件) |

### 系统与固件

- 最后一个 OTA 固件为 **XM129**(`PXDP.210508.001.XM129`),之后小米停止更新;内核源码在 [MiCode/MiWatch_Kernel_Opensource](https://github.com/MiCode/MiWatch_Kernel_Opensource)(分支 `LCT_MSM8909W.LW.4.0.3`)。
- 这是 **Wear OS 中国版**:没有 Google Play 商店,没有国际版 Google 服务;Firebase / google-services 插件 / Crashlytics 均不可用,无法添加 Google 账户。
- 手表上的「Google Play 服务」组件**不能冻结或卸载**,否则重启会卡在开机画面;其大部分接口可调用但返回空值或报"设备不支持"。
- 健康服务 API 不可用,传感器数据需要自己读。
- Bootloader 至今无公开有效的解锁 / Root 方法;**开发安装 APK 完全不需要 Root**。
- 配套手机端要装两个 App(缺一不可,且都要锁定后台):小米穿戴 `com.xiaomi.wearable` + Wear OS 中国版 `com.google.android.wearable.app.cn`。

### 屏幕与 UI 适配(实测要点)

- 368×448 屏幕有**物理圆角**,被表圈遮挡;系统不暴露圆角半径(无 cutout insets)。用同心圆角矩形描边实测:**圆角半径约 62 px**(60–65 px 区间),布局按 62 px 圆角设计即可。
- ROM 把第三方 Activity 放在一个**不解析 MATCH_PARENT** 的容器里:根布局/滚动容器要显式给 `displayMetrics.widthPixels`,否则文字不换行、右侧被裁。
- 屏幕超时默认 10 秒,且 ROM **忽略 manifest 里的 `android:keepScreenOn`**;要在代码里 `window.addFlags(FLAG_KEEP_SCREEN_ON)` 才能常亮。
- 表盘左右滑出的卡片(天气、健康)由系统 App 提供,**用户和第三方 App 均不可自定义**;冻结对应系统 App 卡片即消失。

### 连接性(实测要点)

- 蓝牙控制器**没有 2M PHY、没有扩展广播、没有 DLE**:27 字节 LL PDU,每个连接事件约 5 包,BLE 吞吐上限约 **8.5 KB/s**。大批量传输要 write-without-response,并持续重申 `CONNECTION_PRIORITY_HIGH`(系统几秒后就会降回省电参数)。
- 可连接 BLE 广播 + `BluetoothGattServer` 均可用,手机可按 128 位服务 UUID 直连免配对。
- **没有 WebView provider**;本机未启用蜂窝(eSIM),走 Wi-Fi。
- 2026-12-31 清理后**系统已无 TTS 引擎**(小爱语音被冻结);需要朗读得先恢复 `com.xiaomi.wear.anonymous.xiaomi` 或换方案。
- HTTPS 报证书链错误时,先查手表时钟——实测出现过 `auto_time=0` 导致时钟慢 16 个月,所有 HTTPS 都失败。
- 调试:USB adb(推荐,可边充边调)+ WLAN 调试(地址会变,手表睡眠后常掉线)。

### 开发注意

- 只装 **armeabi-v7a** 的 so 库(32 位);高德地图 SDK 实测可用(10.1.600,`TextureMapView` 正常渲染,引擎初始化 2–4.5 s)。
- 运行时权限要用 `adb shell pm grant` 手动授予(如 `ACCESS_FINE_LOCATION`)。
- 别和小米手表 Color / S 系列 / Redmi Watch / 手环搞混——那些跑的是 Vela 系统,**不能装 APK**。

---

### PTT 语音输入(手表 ↔ PC 实时中文听写)

| 目录 | 说明 |
|---|---|
| `miwatch-voice/` | 手表端:按住说话的语音输入 App,录音经 UDP 实时推送到 PC |
| `voice-bridge/` | PC 端:语音桥,接收手表音频并接入豆包语音输入法(改版),实现中文实时听写;从源码运行(入口 `启动语音桥.bat`) |

#### 使用方法

**链路**:手表按住 PTT 说话 → 音频推送到 PC → PC 端流式识别 → 文字直接打进当前焦点窗口。

**PC 端(Windows + Python 3.9+)**
1. 克隆本仓库,进入 `voice-bridge/`
2. 双击 `启动语音桥.bat` —— 首次运行自动创建虚拟环境并安装依赖,出现托盘图标即已就绪
3. Windows 防火墙需放行 TCP 9527 入站(首次运行弹窗选"允许"即可)

**手表端(Wear OS)**
1. 从 [Releases](../../releases) 下载 `miwatch-voice-debug.apk`,`adb install` 安装
2. 手表与 PC 连同一 Wi-Fi,打开 App 即通过 UDP 广播自动发现 PC 并连接,零配置
3. 备选连接:PC 不在同一网段时,将 `PC IP:9527` 写入手表端 `files/pc.txt` 直连;或 USB 调试下执行 `adb reverse tcp:9527 tcp:9527` 走本机回环

**识别引擎**:默认豆包云端 API(无需登录、无需密钥);切换豆包本地 / 千问 / 微信输入法 / 百度 / 讯飞,改 `voice-bridge/app/config.json` 的 `asr_engine` 即可。

**已知限制**:手表端布局按 XMWT01(368×448、62px 圆角)设计,其他 Wear OS 手表可用但未专门适配;PC 端仅支持 Windows;PC 麦克风模式的完整说明(与手表模式互不影响)见 `voice-bridge/README.md`。

## 其他目录

| 目录 | 说明 |
|---|---|
| `miwatch-probe/` | 早期设备能力探测工程(一次性工具,已归档) |
| `miwatch-research/` | 设备规格、调研与安装调试笔记(上面手表参数的原始出处) |
| `原型/` | 语音 App 的 HTML 设计原型(方向 A–F) |
| `refs/` | 第三方参考资料:`esp32_Navigation`(非商业条款,见其 LICENSE.md)、`DoubaoVoiceIME`(github.com/yc-2018/DoubaoVoiceIME)、`_watch-overlays`、`aosp-bt` |

## 说明

- 构建产物(`build/`、`logs/`、APK 等)不入库;当前可用的构建见 [Releases](../../releases)。
- 导航项目(手表端 miwatch-nav + 手机端 phone-nav)为本地开发,不随本仓库发布。
- `refs/_amap-sdk-inspect` 为本地逆向分析材料,不随仓库发布。
- voice-bridge 的第三方组件许可见其 `THIRD_PARTY_NOTICES.md`;云端识别引擎协议思路参考了 [J3n5en/voicekey](https://github.com/J3n5en/voicekey)。
