# 04 开发要点

## 1. 这块表上做应用的本质

它是一台运行 Android 9 的 32 位小屏设备，所以就是普通的 Android 应用开发。区别只有两点：界面要用手表专用的组件，配置要按这块表的限制来。

## 2. 技术选型

| 方案 | 是否适用 | 说明 |
|---|---|---|
| View 体系 + `androidx.wear:wear` | **推荐** | `BoxInsetLayout`、`WearableRecyclerView` 等组件；watch-ai 和本机示例工程用的都是它 |
| 系统自带 View + Canvas | 适用 | xenxo-watch 的做法，零依赖，最轻 |
| Android Support 库（`com.google.android.support:wearable`） | 适用 | 老方案；project-atri 的表盘和 xenxo 的启动器在用 |
| Compose for Wear OS（`androidx.wear.compose`） | 能跑但风险高 | 最低 API 25；只有一个项目（DSH-Remote-Wear）在模拟器上试过；对 1 GB 内存偏重 |
| Tiles | 没有验证 | 旧版 `androidx.wear.tiles` 库最低 API 25，理论上可用，但没有找到在这块表上用过的例子 |
| WFF 表盘格式、健康服务 API | 不适用 | 前者是 Wear OS 4 以后、后者是 Wear OS 3 以后才有的，官方文档现在主要讲这些 |

语言用 Kotlin 或 Java 都可以，参考项目里两种都有。

## 3. 工程配置

### 已在真机项目里用过的配置

| 项目 | minSdk | targetSdk | compileSdk | 语言 | 主要依赖 |
|---|---|---|---|---|---|
| BMS_app_WearOS | 25 | 28 | 34 | Kotlin | 蓝牙 |
| watch-ai | 26 | 34 | 34 | Java | `androidx.wear:wear:1.3.0` 等 |
| xenxo-watch | 28 | 30 | 35 | Kotlin | `play-services-wearable:18.2.0`、`com.google.android.support:wearable:2.9.0` |
| 本机示例 miwatch-hello | 28 | 28 | 34 | Kotlin | `androidx.wear:wear:1.3.0` |

说明：前三个项目的作者声明是针对这块表做的，我没有上表验证；第四个只验证了能打包。

建议值：`minSdk 28`，`targetSdk 28` 到 `30`，`compileSdk 34` 或 `35`，JDK 17。

### 本机示例工程的配置

`D:\work_file\android-projects\miwatch-hello`，工具链是 AGP 8.7.3、Gradle 8.11.1、Kotlin 2.0.21。

`app/build.gradle.kts` 的核心部分：

```kotlin
android {
    namespace = "com.example.miwatchhello"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.miwatchhello"
        // Xiaomi Mi Watch (XMWT01): Wear OS 2 / Android 9, 32-bit armv7, no GMS.
        minSdk = 28
        targetSdk = 28
        versionCode = 1
        versionName = "0.1"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.wear:wear:1.3.0")
}
```

## 4. Manifest 要点

```xml
<!-- 声明只跑在手表上 -->
<uses-feature android:name="android.hardware.type.watch" />

<application ...>
    <!-- 不依赖手机应用即可工作 -->
    <meta-data
        android:name="com.google.android.wearable.standalone"
        android:value="true" />
</application>
```

- 如果要用数据层，参照 watch-ai 加上 `<uses-library android:name="com.google.android.wearable" android:required="true" />`。
- 如果提供表盘复杂功能（Complication），服务要声明权限 `com.google.android.wearable.permission.BIND_COMPLICATION_PROVIDER`，动作是 `android.support.wearable.complications.ACTION_COMPLICATION_UPDATE_REQUEST`。

## 5. 界面

- 可用区域按约 184×224 dp 的方屏设计（368×448 像素、DPI 320）。
- 列表用 `WearableRecyclerView`，自带表冠滚动。BMS 的做法是右滑交给系统用于退出应用，上下左滑自己处理。
- 自己处理表冠旋转：在 `onGenericMotionEvent` 里读 `AXIS_SCROLL`、`AXIS_VSCROLL`。
- `BoxInsetLayout` 在方屏上没有可见效果，留着是为了以后移植到圆屏手表。
- 普通手机应用装上去会放不下，需要改 DPI 到 150–200 才能用；但 DPI 不是 320 时省电模式会关机，见第 12 节。
- 系统字体是 `Roboto Condensed` 和 `Noto Sans CJK SC`，中文字符偏宽，排版时留意。

## 6. 手机与手表通信

两条路：

1. **Wear OS 数据层**（`Wearable.DataClient`、`Wearable.MessageClient`）。xenxo-watch 实测可用，要求：
   - 两端的应用 ID 相同，签名证书完全相同，否则数据被静默丢弃。开发时让两个工程用同一个 `~/.android/debug.keystore`。
   - 手机上装中国版 Wear OS 应用（`com.google.android.wearable.app.cn`）。
   - 由手表端主动发起发送，因为中国版的省电管理让手机端不一定能唤醒手表。
   - 只在和 Android 手机配对时可用；数据层「不是文件管道」，大文件走网络。
2. **直接走网络**（Wi-Fi 下，或经系统代理用手机的网络），见下一节。不依赖配套应用，最省事。

官方中国版文档的要求：Google Play 服务用 10.2.0，通过 `GoogleApiClient` 调用，不要用基于 `GoogleApi` 的客户端。

## 7. 联网

- 离开 Wi-Fi 后，手表的网络走一个回环代理（`COMPANION_PROXY`），通过蓝牙经手机转发。只有遵循系统 `ProxySelector` 的客户端能用：**所有请求都走 OkHttp 或 `HttpURLConnection`**。裸 Socket 在家能用、出门就失效。
- `targetSdk` 28 以上默认禁止明文 HTTP，局域网访问要配 `network_security_config`。
- 联网要 `INTERNET` 权限；用前台服务保持运行还要 `FOREGROUND_SERVICE`。watch-ai 的 Manifest 另外声明了 `WAKE_LOCK` 和 `VIBRATE`。
- 调用 `WifiManager.setEnabled(true)` 时系统会向用户确认。
- 推送类功能不要依赖常驻后台：Wear OS 2 上后台保活要用 `AlarmManager.setExactAndAllowWhileIdle`、前台服务和 JobScheduler 组合（DSH-Remote-Wear 的做法）。

## 8. 语音

- 语音识别：发 `RecognizerIntent`，交给手表自带的识别器；在小米手表上就是小爱同学，它注册为标准的语音识别器。
- 播报：用系统的 `TextToSpeech`。它没有暂停功能，需要暂停时按句子切分排队（watch-ai 的做法）。
- 不要打开语音助手唤醒服务，会让手表又卡又耗电。
- 录音文件的位置是 `Android/data/com.xiaomi.wear.recorder/files/recorder/`。

## 9. 传感器与健康数据

- 健康服务 API 不可用，心率、计步等要自己读传感器（xenxo-watch 的做法，直接读 PPG 心率）。
- Google 健身可以免登录拿到累计步数、活动分钟数、心率点数，最多七天。
- 只带手表出门运动时，直接在手表上开始运动，不要从手机的配套运动应用开始，否则可能丢失部分数据，或 GPS、心率记录不准。

## 10. 需要用 ADB 授予的权限

Wear OS 2 上用户没法直接授权运行时权限，一些权限要用 ADB 给。xenxo-watch 用到的命令（包名换成自己的）：

```
adb shell pm grant <包名> android.permission.WRITE_SECURE_SETTINGS
adb shell appops set <包名> WRITE_SETTINGS allow
adb shell pm grant <包名> android.permission.CHANGE_CONFIGURATION
adb shell pm grant <包名> com.google.android.wearable.permission.RECEIVE_COMPLICATION_DATA
adb shell cmd package set-home-activity <包名>/<Activity>   （把自己设为默认桌面）
```

屏幕投射、网络代理等权限同样需要这样授予。

## 11. 模拟器

- Google 官方索引里仍有 API 28 的 Wear OS 镜像：`system-images;android-28;android-wear;x86`，可在 SDK Manager 里安装（可能要在「显示包详情」里找）。
- 中国版镜像只有 API 30 的，和真机行为不完全一致。
- 本机没有装模拟器和任何系统镜像，用真机测最可靠。

## 12. 踩坑清单

| 现象 | 原因和处理 |
|---|---|
| 省电模式一进就关机 | DPI 不是 320。改回 320。 |
| 新表卡在配对界面，进不了系统 | 必须先和手机完成配对；WearMax 的 `init_env/baiji.ps1` 可以解除 |
| 应用里的 Google 接口没反应、返回空值 | 中国版固件的静默失败，按「不可用」处理 |
| 重启卡在开机画面 | 冻结或卸载了 Google Play 服务（「查找我的手机」）。不要动它 |
| 连手机后定位拿不到 | 手机要开精确定位、打开 Wear OS 应用、屏幕不熄；否则只能用手表 GPS |
| 报 `no provider found for chacha20-poly1305` | 部分 Wear OS 2 机型没有这个算法，用纯 Kotlin 实现 |
| 想用 Shizuku | Wear OS 2 装不了 |
| 签了新 APK 后数据层不通 | 两端包名或签名不一致 |
| 磁吸底座连电脑频繁掉线 | 换 USB 2.0 接口或带独立供电的 USB 2.0 Hub |
| 依赖 Android 11 无线调试配对的工具连不上 | API 28 没有这个功能，用普通的 `adb connect ip:端口` |

## 13. 表盘应用

- 最快的路：Android Studio 新建 Wear OS 的 Watchface 模板，换背景图、删提示代码、打包（见 `03-web-resources.md` 第 1 节）。
- 表盘 API 有两种写法：Support 库里继承 `CanvasWatchFaceService` 自己画（project-atri 用的这种）；`androidx.wear.watchface` 里用 `WatchFaceService` 配 `CanvasRenderer`。WFF 表盘格式是 Wear OS 4 以后的，这块表用不了。
- 表盘复杂功能的数据来源：因为健康服务 API 不可用，步数、心率这类数据要自己读传感器来提供。

## 14. 本机构建环境

工具都不在 PATH 里，也没有装 Android Studio，命令行打包足够。

| 工具 | 位置 |
|---|---|
| JDK 17 | `D:\android-tools\jdk-17.0.20.1+1` |
| Gradle | `D:\android-tools\gradle-8.11.1`（另有 8.7；`gradle.zip` 是 8.7） |
| Android SDK | `D:\android-sdk`（build-tools 34.0.0、platform 34 和 35、platform-tools、cmdline-tools） |
| adb | `D:\android-sdk\platform-tools\adb.exe` |

- 已缓存的构建构件：AGP 8.5.2 和 8.7.3、Kotlin Gradle 插件 2.0.21、`androidx.wear:wear:1.3.0` 及其依赖。
- 从这台机器访问 services.gradle.org 极慢（约 25 KB/s），Gradle Wrapper 下载会卡住。8.11.1 的 Wrapper 发行包已经离线放进 `C:\Users\admin\.gradle\wrapper\dists\gradle-8.11.1-bin\`，不会再下载。
- 打包命令（在工程目录下）：

```
set JAVA_HOME=D:\android-tools\jdk-17.0.20.1+1
gradlew.bat assembleDebug --offline
```

- 新增依赖时去掉 `--offline`。没有配置全局的国内镜像，`google()` 和 `mavenCentral()` 可以直接访问。
