# 02 GitHub 项目清单

检索日期：2026-12-26。方法：用 `gh search repos` 和 `gh search code` 跑了约 50 轮关键词（小米手表、miwatch、XMWT01、XMWTCL01、baiji、MIUI for Watch、Wear OS 2 等，含按 topic 搜索），并逐个读了关键仓库的 README 和构建文件。

总体结论：

- 专门针对这块表的仓库很少，Star 数几乎都不到 5。
- 搜「小米手表」出来的大部分项目是给 Vela 系统手表（S 系列、手环）的，和这块表无关。
- 中文圈的现成工具（WearOS 工具箱、腕间应用助手）大多不开源，GitHub 上只有零散存档。

## A. 专门针对这块表的仓库

| 仓库 | Star | 内容 | 备注 |
|---|---|---|---|
| [xenxo-dev/xenxo-watch](https://github.com/xenxo-dev/xenxo-watch) | 0 | `mi-watch-china/` 是专为 XMWT01 国行 ROM 写的 Kotlin 套件：蜂窝启动器、两种表盘、约 11 个应用、AI 助手，以及精简和省电脚本 | MIT；README 是西班牙语；它引用的手机端仓库 `xenxo-io/xenxo-phone` 已不存在 |
| [notabug8/watch-ai](https://github.com/notabug8/watch-ai) | 0 | 把 WristAssist 移植到小米手表的语音 AI 客户端（Java） | README 写清了无 Google 服务时的语音、联网、配置做法 |
| [LuoJuly/BMS_app_WearOS](https://github.com/LuoJuly/BMS_app_WearOS) | 1 | 为 XMWT01 写的蓝牙电池保护板读取器（Kotlin） | 配置最保守，适合当最小模板 |
| [sanwecn/Micwatch](https://github.com/sanwecn/Micwatch) | 0 | 手表端 Java 源码（API 28、零依赖），把手表做成电脑麦克风 | 提醒连磁吸底座时优先用 USB 2.0 接口 |
| [zhangtony239/WearMax](https://github.com/zhangtony239/WearMax) | 3 | `init_env/baiji.ps1` 解除强制配对并精简系统；`update_watchface/baiji.ps1` 推送相册表盘；在表上运行 Termux | 已归档；脚本按「设备代号」组织，baiji 是第一个适配的 |
| [Flyfish233/project-atri](https://github.com/Flyfish233/project-atri) | 2 | 基于 Android Support 库的 Wear OS 2 表盘集合（Kotlin） | 可当表盘模板 |
| [karl0ss/MiWatchKleaner-APKs](https://github.com/karl0ss/MiWatchKleaner-APKs) | 2 | 给手表更新 Google 地图、GBoard、时钟、搜索、服务的 APK 集合 | 2021 年停更，无 README；主仓库 `karl0ss/MiWatchKleaner`（1 Star）也没有 README |
| [Kuinone/DSH-Remote-Wear](https://github.com/Kuinone/DSH-Remote-Wear) | 0 | minSdk 28 的 Wear OS 2 客户端（Kotlin） | 只在 API 28 模拟器上测过；记录了 Compose 版本和加密算法的坑 |
| [luoyu86/weitang](https://github.com/luoyu86/weitang) | 0 | 小米手表用蓝牙开智能门锁的逆向分析 | 只有分析结果 |
| [PieTech-WS/OpenWearWiki](https://github.com/PieTech-WS/OpenWearWiki) | 6 | 中文穿戴设备 wiki 的源码仓库 | [在线版](https://yizigezi.github.io/OpenWearWiki/xiaomiwatch.html)有 XMWT01 页面 |

## B. 系统、内核、Root

| 仓库 | Star | 内容 | 备注 |
|---|---|---|---|
| [MiCode/MiWatch_Kernel_Opensource](https://github.com/MiCode/MiWatch_Kernel_Opensource) | 22 | 小米官方的内核源码 | 2019-11-01 创建；`LCT_MSM8909W.LW.4.0.3` 分支就是这块表的内核 |
| [HarcicYang/miwatch-baiji-rescue](https://github.com/HarcicYang/miwatch-baiji-rescue) | 0 | 临时 Root（CVE-2021-1905）、持久化解锁 Bootloader、9008 救砖工具；只有源码和文档 | 偏移量只对 XM129 固件有效；会改分区表和 boot 分区，有变砖风险 |

## C. 安装和调试工具

| 仓库 | Star | 内容 | 备注 |
|---|---|---|---|
| [flyfishxu/Kadb](https://github.com/flyfishxu/Kadb) | 128 | 不依赖 adb 二进制直连 Android 设备的 Kotlin Multiplatform 库 | minSdk 23，Apache-2.0；适合自己写安装器 |
| [Genouka/RareBox](https://github.com/Genouka/RareBox) | 15 | 跑在手表上的 ADB 工具箱 | 可以不用电脑给手表装 APK |
| [Uotan-Dev/UotanWearBox](https://github.com/Uotan-Dev/UotanWearBox) | 7 | 柚坛手表助手，跨平台穿戴工具箱（Flutter） | AGPL-3.0；有 Android、iOS、Mac、Windows 版 |
| [NickWoluff/WearFiles](https://github.com/NickWoluff/WearFiles) | 2 | 手表文件管理器「嗷呜文件」 | README 提到用 ADB 或 WearOS 工具箱安装 |
| [isning/WearInstaller](https://github.com/isning/WearInstaller) | 1 | 手表端 APK 安装器 | 2021 年归档 |

## D. 可借鉴的 Wear OS 通用项目

| 仓库 | Star | 内容 | 备注 |
|---|---|---|---|
| [DevEmperor/WristAssist](https://github.com/DevEmperor/WristAssist) | 124 | watch-ai 的上游，Wear OS 语音 AI 客户端 | 已归档；上游依赖 Firebase，不能直接用于这块表 |
| [nowis97/bipqr-wearos](https://github.com/nowis97/bipqr-wearos) | 10 | 支持 Wear OS 2.0 及以上的二维码工具 | 声明兼容 Android 8.0 / API 26 以上 |
| [euler2dot7/binary_watch_face](https://github.com/euler2dot7/binary_watch_face) | 4 | 支持 Wear OS 1.x 和 2.x 的表盘项目 | Python |

## E. 不适用或需要避开的

| 仓库 | 原因 |
|---|---|
| `hassoneli/wearos_installer` | 依赖 Android 11 以上的无线调试配对，API 28 用不了 |
| `Heartcoolman/mi-watch`（小爱管家 HomeWrist） | 米家客户端，minSdk 33，这块表装不了；名字里的 mi-watch 指的是米家 |
| `zjs215/pocket-car-control`（口袋车控） | README 明确写着「2019 老款小米手表不支持」 |
| `m0tral/MiWatchEmulator`、`MiWatchNativeApps`、`MiWatchLuaWatchfaces`、`MiColor2_3rdparty_app` 等 | 都是给 Vela 系统手表（S1、S3、Color 2）的 |
| `windycn/miju`（米居手表版） | README 说明可能不支持不含 webview 的 Wear OS 设备；测试设备是 OPPO Watch |

## 关键项目的已核实细节

### xenxo-dev/xenxo-watch

- 结构：仓库下分两个子项目，`mi-watch-china/` 对应 XMWT01（Wear OS 2 中国版），`xiaomi-watch-2/` 对应小米手表 2 / 2 Pro。
- `mi-watch-china/` 的模块：
  - `:launcher` 蜂窝状应用启动器，带数字和模拟两种表盘。
  - `:wristai` 语音 AI 助手，以及通知回复。
  - `:xenxo` 应用套件：游戏、健身记录、帕德尔球比分、健康数据（直接读 PPG 心率）、浏览器、间歇训练、海拔和罗盘、蓝牙遥控器、网络唤醒、耗电监控、特斯拉车钥匙和控车。
- 技术做法：纯 Kotlin，不用重型依赖，界面全部用系统自带的 `android.view.View` 和 Canvas；表冠旋转在 `onGenericMotionEvent` 里处理。
- 构建配置（已读构建文件）：`compileSdk = 35`，`minSdk = 28`，`targetSdk = 30`，Java 17。依赖 `com.google.android.gms:play-services-wearable:18.2.0`、`com.google.android.support:wearable:2.9.0`、`androidx.percentlayout`。
- 和手机同步：走 Wear OS 的 Data Layer（`Wearable.DataClient` 和 `Wearable.MessageClient`）。要求两端应用 ID 相同（`io.xenxo`）并且**签名证书完全相同**，否则数据会被静默丢弃。中国版下由手表端主动发起，手机端回复。
- 精简脚本 `scripts/debloat.ps1` 会停用 12 个后台和遥测包，README 列出的有 `com.xiaomi.wear.xiaoai`、`anonymous.xiaoai`、`hotwordle`、`onetrack.watch`、`market`、`lpa`、`card`、`mihome` 等。
- 省电脚本 `scripts/ajustes-bateria.ps1`：亮度设为 70/255，关闭待机时的 Wi-Fi 扫描，调整亮屏超时。另有电池诊断和备份脚本。
- README 要求的环境：JDK 17 或 21，Android SDK Platform 28；安装用 `adb connect <手表IP>:5555` 再 `adb install -r`。

### notabug8/watch-ai

- 构建配置（已读 `app/build.gradle`）：`compileSdk 34`，`minSdk 26`，`targetSdk 34`。依赖有 `androidx.wear:wear:1.3.0`、`androidx.wear:wear-input:1.1.0`、`androidx.wear.watchface` 的复杂功能数据源库 1.2.1、`play-services-wearable:18.2.0`、appcompat 1.7.0 等。环境：JDK 17、Gradle 8.9、AGP 8.7.2。
- Manifest 要点：声明 `android.hardware.type.watch`；`com.google.android.wearable.standalone` 设为 true；带 `networkSecurityConfig`；复杂功能提供服务声明了权限 `com.google.android.wearable.permission.BIND_COMPLICATION_PROVIDER`；`uses-library` 引入 `com.google.android.wearable`。
- README 记录的适配要点：
  - 去掉了 Firebase 和 `google-services` 插件，因为手表上连不上，插件还会让构建失败。
  - 语音输入不自己录音上传，而是发 `RecognizerIntent` 交给手表自带的识别器，在小米手表上就是小爱同学；它同时也注册为标准的 TTS 引擎。
  - 离开 Wi-Fi 后，手表的网络走一个回环代理（`COMPANION_PROXY`），通过蓝牙经手机转发。只有遵循系统 `ProxySelector` 的客户端能用，所以所有请求都走 OkHttp 或 `HttpURLConnection`；裸 Socket 在家能用、出门就失效。
  - `targetSdk` 28 以上默认禁止明文 HTTP，所以配了网络安全配置。
  - API 密钥等在构建时写进 APK，避免在 368 像素的屏幕上打字；配置文件 `wristassist.properties` 不入库。

### LuoJuly/BMS_app_WearOS

- 包名 `com.luojuly.watchbms`；`minSdk 25`，`targetSdk 28`，`compileSdk 34`。README 说 target 停在 28 是为了和手表一致。
- 构建需要 JDK 17，依赖使用国内 Maven 镜像；命令是 `.\gradlew.bat testDebugUnitTest assembleRelease`；发布包用调试证书签名，`adb install -r` 安装。
- 交互约定（可借鉴）：上下左滑动翻页，右滑交给系统用来退出应用；表冠可以滚动列表，手指拖动不行。

### zhangtony239/WearMax（已归档）

- `init_env/baiji.ps1`：解决新表必须先配对手机才能用的问题；用 `pm uninstall --user 0` 精简大量预装软件；关闭 NFC、移动数据、定位，开飞行模式，关闭屏保。
- `update_watchface/baiji.ps1`：自动读取屏幕分辨率、校验图片尺寸，用 adb 一键推送相册表盘。
- `install.ps1`：把 Termux 和 zeroclaw 装到手表上。README 称已实测手表的心率、加速度计、陀螺仪可以通过 `termux-api` 读取。
- 详细步骤在仓库的 `setup.md`。

### Kuinone/DSH-Remote-Wear

- `minSdk 28`，`targetSdk 34`，`compileSdk 36`。
- `androidx.wear.compose` 固定在 1.6.2，因为 1.7.x 要求 `compileSdk 37` 和 AGP 9.1。
- 部分 Wear OS 2 机型没有 `ChaCha20-Poly1305` 算法，会报 `no provider found for chacha20-poly1305`，所以该项目用纯 Kotlin 实现。
- 后台保活用 `AlarmManager.setExactAndAllowWhileIdle`、前台服务和 JobScheduler 三重组合。README 说 Wear OS 2 装不了 Shizuku。
- 只在 API 28 的 Wear OS 2 模拟器（400×400 圆屏）上验证过，没有上过真机。

### MiCode/MiWatch_Kernel_Opensource

- 2019-11-01 创建，最后推送在 2023-10-09。
- 分支 `LCT_MSM8909W.LW.4.0.3`：内核版本 4.9.112，`arch/arm/configs/` 下有 `baiji_user_msm8909w-perf_defconfig` 和 `baiji_userdebug_msm8909w-perf_defconfig`。**这个分支对应 XMWT01。**
- 分支 `axolotl-r-oss`：内核版本 5.4.210，没有 baiji 专用的配置，和这块表无关。
- 标签有 `MSM8909W.LW.4.0.3_r00008.2` 到 `r00023.3`，以及 `QC_MSM8909W.LW.4.0.3_r*` 系列。

### HarcicYang/miwatch-baiji-rescue

- 功能：从 `adb shell`（uid 2000）获得临时 Root（利用 GPU 驱动 KGSL 的漏洞 CVE-2021-1905）；持久化解锁 Bootloader；卡在 9008 模式时的救砖辅助。
- 仓库只有源码和文档，不含固件、分区镜像和预编译程序。需要 Linux 主机和 Zig 或 Android NDK r27。
- 测试目标就是 XM129 固件加内核 4.9.112。偏移量写死，换固件或内核就要重新推导。
- 持久化解锁会改主分区表和备份分区表里的条目名，以及 boot 分区。文档明确要求不要刷改过的 `aboot`、`sbl1`、`tz`。
