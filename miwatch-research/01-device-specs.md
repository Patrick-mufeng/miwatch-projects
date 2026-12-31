# 01 设备信息：小米手表（XMWT01）

## 基本参数

| 项目 | 值 |
|---|---|
| 产品名 | 小米手表（2019 年 11 月 5 日发布，初代） |
| 型号 | XMWT01 |
| 代号 | `baiji`（`ro.boot.hardware=baiji`，产品名 `baiji_sw`） |
| SoC | 高通 MSM8909W，即 Snapdragon Wear 3100（Wear 3100 + QCC1110），四核 Cortex-A7 1.2 GHz |
| 架构 | 32 位 `armv7`（armeabi-v7a），不支持 64 位 |
| 系统 | Wear OS 2，基于 Android 9（API 28）；界面是小米定制的 MIUI for Watch |
| 内核 | Linux 4.9.112 |
| 内存 / 存储 | 1 GB LPDDR2 + 8 GB eMMC |
| 屏幕 | 1.78 英寸 AMOLED，368×448，326 PPI，方形 |
| 默认 DPI | 320（即约 184×224 dp） |
| 机身 | 44.69 × 36.92 mm，约 44 g；第三代康宁大猩猩玻璃、铝合金中框、不锈钢表冠 |
| 连接 | eSIM（LTE）、蓝牙 4.2、Wi-Fi 802.11 b/g/n（2.4 GHz）、NFC |
| 定位 | GPS + GLONASS + 北斗 |
| 传感器 | PPG 心率、压力、睡眠 |
| 其他硬件 | 扬声器和麦克风、气压计（TDK-Invensense icp101xx）、电子罗盘（AKM ak0991x） |
| 电池 | 570 mAh，官方续航约 36 小时 |
| 语音助手 | 小爱同学 |
| 输入 | 触屏、可旋转表冠（表冠转动会发出滚动事件） |

来源：OpenWearWiki 的 XMWT01 页面、`LuoJuly/BMS_app_WearOS` 的 README、`HarcicYang/miwatch-baiji-rescue` 的 README、`xenxo-dev/xenxo-watch` 的 `mi-watch-china/README.md`、mrjeke 的安装教程（DPI）。

## 系统版本

- 最后一个 OTA 版本号是 XM129，之后小米停止了更新（OpenWearWiki）。
- 实测过的固件完整版本号是 `PXDP.210508.001.XM129`，内核是 `4.9.112-g27615abb1e7c-ab6989574`（miwatch-baiji-rescue 的测试目标）。
- OTA 为什么很早就结束（OpenWearWiki 的说法）：一是部分地方 Google 不让改、没有权限；二是 Google 在大陆的 OTA 服务器受监管，小米用不了。这也是它不支持小米运动健康的原因。

## 固件形态：Wear OS 中国版

- 没有 Google Play 商店，也没有国际版的 Google 服务；Firebase、`google-services` 插件、Crashlytics 都不可用（watch-ai 的 README）。
- 手表上有一个「Google Play 服务」组件（Wear OS 2 上显示为「查找我的手机」）。**不能冻结或卸载它，否则重启会卡在开机画面**（WearOS 工具箱帮助中心）。
- 这个组件的大部分接口可以被调用，但会返回空值、提示设备不支持或权限被拒绝，甚至没有任何反应。手表上无法添加 Google 账户。
- 健康服务 API 不可用，传感器数据要自己读。

## 配套手机应用

| 应用 | 包名 | 作用 |
|---|---|---|
| 小米穿戴 | `com.xiaomi.wearable` | OTA、表盘、运动健康等增强功能 |
| Wear OS by Google 中国版 | `com.google.android.wearable.app.cn` | 配对、数据同步 |

- 两个都要装，缺一不可；都要锁定后台，否则蓝牙容易断连（小米在 2019 年对首批用户问题的回应）。
- 在 Wear OS 2 上，如果卸载了手机端应用，手表上的配套应用会跟着自动卸载（WearOS 工具箱帮助中心）。
- 没有查到这两个应用下架的官方公告。小米穿戴已被小米运动健康取代，获取难度可能上升，这是推断。

## 这块表特有的已知问题

来自 WearOS 工具箱帮助中心的「小米手表」专页：

- **省电模式直接关机**：原因是改过 DPI，改回默认的 320 即可。
- **屏幕自动旋转**：重启手表，或用工具箱的「屏幕工具」关闭自动旋转。
- **录音文件位置**：`Android/data/com.xiaomi.wear.recorder/files/recorder/`。
- **充电很慢**：系统限制了充电电流，换非原装充电头或第三方的线可能更快；因为系统无法解锁，这个限制改不了。
- **新表或恢复出厂后会卡在强制配对界面**，必须先和手机完成配对才能正常使用（WearMax 的说明）。

## 不要和这些型号混淆

- 小米手表 Color、S 系列、Redmi Watch、小米手环等运行的是小米自家的 Vela 系统，不是 Android，**不能安装 APK**。
- WearOS 工具箱支持列表的原话：「除小米手表 1 之外的所有小米生产线设备……均不支持」。
- 搜索「小米手表 APK」时，大量结果是给小米手表 5/6、Watch 2 这些新表的，不适用于这块表。

## 内核源码与 Root / 解锁现状

- 内核源码在 `MiCode/MiWatch_Kernel_Opensource`，对应分支 `LCT_MSM8909W.LW.4.0.3`（详见 `02-github-projects.md`）。
- Bootloader 解锁和 Root 的现状：
  - 4PDA 总帖的固件区写着 Bootloader 锁定，Root 方法清单标注「均无效」（截至抓取时）。
  - XDA 的解锁讨论帖，按搜索摘要没有成功案例（页面未能抓取）。
  - 2026 年 12 月的 `HarcicYang/miwatch-baiji-rescue` 声称能在 XM129 固件上临时 Root 并持久化解锁，但我没有验证过；它会改分区表和 boot 分区，有变砖风险。
- 制作和安装 APK 完全不需要 Root。
