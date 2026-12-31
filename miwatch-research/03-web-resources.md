# 03 网络资料（GitHub 之外）

整理日期：2026-12-26。

总体结论：

- 中文资料集中在两处：**WearOS 工具箱帮助中心**和**米坛社区的「Android & Wear OS 教程」版块**。
- 俄语的 4PDA 有一个 40 页的总帖，头帖索引了几乎所有玩法。
- 官方 Android 文档的多数页面已经换成 Wear OS 3 及以后的内容，看的时候要留意。

## 1. 开发教程和文档

| 资料 | 内容 | 状态 |
|---|---|---|
| [用 Android Studio 制作你自己的 APK 表盘](https://www.bandbbs.cn/threads/2185/)（米坛，2020-05） | 最直接的动手教程 | 已读正文 |
| [为中国市场创建 Wear OS 应用](https://developer.android.com/training/wearables/creating-app-china)（Google 官方，另有[镜像](https://android-docs.cn/training/wearables/creating-app-china)） | 专讲国行无 Google 服务的手表怎么写 | 可打开，已读镜像页 |
| [从 Android Wear 到 Wear OS 6](https://juejin.cn/post/7717956447359631386)（掘金） | 版本与 API 对照表、各 API 的最低版本、调试方法 | 已读正文 |
| [处理不同的手表形状](https://developer.android.com/training/wearables/views/layouts?hl=zh-cn) | `BoxInsetLayout` 的用法 | 可打开 |
| [androidx.wear.widget 参考](https://developer.android.com/reference/androidx/wear/widget/package-summary) | View 体系的 Wear 界面组件 | 可打开 |
| [androidx.wear.watchface 参考](https://developer.android.com/reference/androidx/wear/watchface/package-summary) | 表盘 API | 可打开 |
| [创建首个 Wear OS 应用](https://developer.android.com/training/wearables/get-started/creating?hl=zh-cn) | 官方入门；国内可访问 [developer.android.google.cn](https://developer.android.google.cn/training/wearables/get-started/creating?hl=zh-cn) | 可打开 |
| [Data Layer 概览](https://developer.android.com/training/wearables/data/overview?hl=zh-cn) | 手表和手机的数据层 | 可打开 |
| [Android Wear OS 手表应用开发 - UI](https://juejin.cn/post/6844903788541640712)（掘金） | 手表和手机在设计、交互上的差异 | 可打开 |
| [小米手表怎么玩？Wear OS 入门](https://blog.csdn.net/weixin_39710288/article/details/110293297)（CSDN） | 开发者模式和 ADB 调试 | 检查时返回 521，未读到 |
| [Wear OS 系统里如何自己制作表盘](https://www.bilibili.com/video/BV17N411C7FF)（B站） | 表盘制作视频 | 可打开 |
| [开发能够在小米手表中运行的应用，具体怎么操作？](https://www.zhihu.com/question/354682677)（知乎） | 开发讨论 | 知乎拦截抓取，未读到 |

### 米坛 APK 表盘教程的步骤

1. Android Studio 新建项目，选 Wear OS 里的 Watchface 模板。
2. 把 `res/drawable` 里的背景图 `bg` 换成自己的图，小米手表要用 368×448；`preview_analog.png` 是预览图。
3. 打开生成的 `mywatchface.kt`，删掉默认的触控提示代码；再到 `res/values/strings.xml` 删掉对应的字符串。
4. 执行 Build APK(s)，在 `app/build/outputs/apk/debug` 找到 APK。
5. 用腕间应用助手等工具装到手表。

### 官方中国版文档的要点

来自「为中国市场创建 Wear OS 应用」：

- Google Play 服务要用 10.2.0 版本：定位用 `com.google.android.gms:play-services-location:10.2.0`，数据层用 `com.google.android.gms:play-services-wearable:10.2.0`，通过 `GoogleApiClient` 调用。
- 数据层只在和 Android 手机配对时可用，和 iOS 配对不行；不要把它当唯一的通信方式。
- 身份验证尽量省掉；需要时用 OAuth 库 `androidx.wear.phone.interactions.authentication`，走带 PKCE 的授权码流程。
- 通知在手表通过蓝牙连着手机时可以桥接。
- 定位用 FusedLocationProvider；它输出 WGS-84 坐标，接国内地图 SDK 要转换坐标系。
- Google 健身可以免登录读取累计步数、活动分钟数、心率点数，最多保留七天。
- 模拟器用 SDK Manager 里的「Wear OS for China」镜像。
- 调用 `BluetoothAdapter.enable()`、`WifiManager.setEnabled(true)` 时系统会向用户确认；`targetSdk` 29 以上调用后者需要系统应用权限。
- 分发渠道列了三家：三星 Galaxy Store、小米应用商店、出门问问（其他设备）。

WearOS 工具箱帮助中心的补充：

- 要同时支持中国版和海外版：只用 Google Play 服务 10.2.0，通过 `GoogleApiClient` 传数据，不要用基于 `GoogleApi` 的客户端；不要用健康服务 API。
- 要用部分国际版应用：在手机上再装一个国际版 Wear OS 应用即可同步数据，配对页面取消即可，不要去配对。Wear OS 2 手表要求手机上有 Google 服务并装了 Google 应用。

## 2. WearOS 工具箱

[官网](https://wearosbox.com/)，[帮助中心](https://help.wearosbox.com/getting-started.html)。装在手机上，输入手表 IP 即可连接，能管理应用、传文件、安装第三方应用，内置「洋葱商店」。帮助中心由 Flyfish233 等人编写，页面文本已存到 `raw/`。

| 页面 | 要点 |
|---|---|
| [手表列表](https://help.wearosbox.com/connect/devices.html) | 明确支持「小米手表 1 (XMWT01, baiji)」；「除小米手表 1 之外的所有小米生产线设备……均不支持」 |
| [Wear OS 2 玩表教程](https://help.wearosbox.com/faq/os/wearos/wearos2.html) | 开发者模式路径，以及定位、前台服务、字体、权限等特性 |
| [Wear OS 中国版国际版区别与特性](https://help.wearosbox.com/faq/os/wearos/wearos-le.html) | 中国版的配套应用包名、静默失败、国际版应用怎么用、开发者注意事项 |
| [小米手表专页](https://help.wearosbox.com/faq/device/miwatch.html) | DPI 改了省电模式会关机、录音文件位置、充电慢 |
| [连接手表 - Wear OS 2](https://help.wearosbox.com/connect/device/wearos2.html) | 绝大部分 Wear OS 2 设备用 WLAN 调试连接；只有蓝牙的设备用 ADB 无线连接 |
| [开发者模式 - Wear OS 2](https://help.wearosbox.com/connect/developer/wearos2.html) | 设置 → 系统 → 关于 → 点版本号 7 次 → 开发者选项 → ADB 调试、通过 WLAN 调试 |
| [常见安卓手表系统之区别](https://help.wearosbox.com/faq/os/diff.html) | 各系统的对比 |

「Wear OS 2 玩表教程」里对开发有用的几条：

- **定位**：没连手机时用手表 GPS；连着手机时用手机的定位，但要求手机开精确定位、打开 Wear OS 应用、屏幕不熄。
- **前台服务**：用 ADB 停用 Wear OS 的前台服务后再打开「触摸锁定」，会导致进不了应用菜单，重启才恢复。
- **字体**：英文 `Roboto Condensed`，中文 `Noto Sans CJK SC`，中文字符显得偏宽。
- **运行时权限**：Wear OS 2 上用户没法直接授权，需要用 ADB 授予，例如屏幕投射和网络代理。
- **语音助手唤醒**：打开 `OK Google`、小爱同学等唤醒服务会让手表又卡又耗电，没必要不要开。
- **杂项**：打开 ADB 调试会增加耗电，用完关掉；很多设备没有通知声音；「关机」是假的，深度关机要进 Bootloader 选 `POWER OFF (DEEP)`；省电模式是独立的低功耗系统，不运行 Wear OS。

## 3. 米坛社区「Android & Wear OS 教程」版块

入口：[第 1 页](https://www.bandbbs.cn/forums/wearos_helper)、[第 2 页](https://www.bandbbs.cn/forums/wearos_helper?page=2)。浏览量是抓取时的数字。

### 与这块表直接相关的帖子

| 帖子 | 发布 | 浏览 / 回复 | 内容 |
|---|---|---|---|
| [小米手表开启ADB调试功能](https://www.bandbbs.cn/threads/2074/) | 2020-04 | 10K | 开发者模式、WLAN 调试、取 IPv4 地址，端口默认 5555 |
| [电脑adb装软件教程](https://www.bandbbs.cn/threads/1335/) | 2019-11 | 10K / 8 | 电脑端安装 |
| [小米手表软件安装过程教学视频](https://www.bandbbs.cn/threads/1362/) | 2019-11 | 37K / 51 | 视频 |
| [WearOS/Android OS通用安装应用教程](https://www.bandbbs.cn/threads/2311/) | 2020-05 | 27K / 7 | 通用方法 |
| [使用腕间应用助手管理你的手表](https://www.bandbbs.cn/threads/2075/) | 2020-04 | 29K / 35 | 手机端一键安装；Android 10 要允许「安装未知来源应用」 |
| [小米手表无法使用腕间应用助手的解决方案](https://www.bandbbs.cn/threads/2114/) | 2020-04 | 13K / 4 | |
| [小米手表自我安装APK及修改DPI教程](https://www.bandbbs.cn/threads/3741/) | 2021-10 | 16K / 4 | 见下方要点 |
| [使用终端给Android/wearos安装apk应用教程](https://www.bandbbs.cn/threads/2208/) | 2020-05 | 10K / 8 | 命令行安装 |
| [腕间助手+悟空遥控WearOS安装应用教程](https://www.bandbbs.cn/threads/3769/) | 2021-11 | 12K / 7 | |
| [使用ES文件浏览器管理手表文件](https://www.bandbbs.cn/threads/2077/) | 2020-04 | 37K / 62 | |
| [教你如何使用Android Studio制作你自己的APK表盘](https://www.bandbbs.cn/threads/2185/) | 2020-05 | 9K / 4 | 见第 1 节 |
| [如何安装WatchMaker表盘](https://www.bandbbs.cn/threads/2238/) | 2020-05 | 50K / 34 | 见第 5 节 |
| [如何调整单个APP的显示大小](https://www.bandbbs.cn/threads/3722/) | 2021-10 | 4K / 2 | 手机应用在小屏上的适配 |
| [关于通过修改apk中显示比例的方式来实现单独设定DPI](https://www.bandbbs.cn/threads/17029/) | 2025-03 | 13K / 52 | 同上 |
| [【小米手表】反编译apk屏幕方向来解决游戏错位问题](https://www.bandbbs.cn/threads/1363/) | 2019-11 | 16K | 改 APK 适配这块表 |
| [Wear OS强制关闭应用后台](https://www.bandbbs.cn/threads/2112/) | 2020-04 | 8K / 1 | |
| [米表应用内延长熄屏超时教程](https://www.bandbbs.cn/threads/3753/) | 2021-11 | 4K | |
| [小米手表是什么系统？](https://www.bandbbs.cn/threads/3731/) | 2021-10 | 15K / 3 | |
| [小米手表一代死机怎么办？无法打开设置，如何打开蓝牙，用adb](https://www.bandbbs.cn/threads/23289/) | 2025-11 | 774 | 刷了第三方桌面后进不了设置；没看到解决办法 |
| [小米手表通过PN532成功模拟加密门禁卡](https://www.bandbbs.cn/threads/1414/) | 2019-12 | 13K / 9 | 硬件向 |
| [如何不重置手表达到双设备随时切换绑定的方法](https://www.bandbbs.cn/threads/2068/) | 2020-04 | 5K / 5 | |
| [米坛Wear应用库上线](https://www.bandbbs.cn/threads/1978/) | 2020-04 | 93K / 143 | 应用库地址 wear.bandbbs.cn，现已 404 |

### 已读到正文的三个帖子

- **[小米手表开启ADB调试功能](https://www.bandbbs.cn/threads/2074/)**：表盘上划进设置 → 系统 → 关于 → 连点版本号直到提示已打开开发者模式 → 回到设置进开发者选项 → 开 ADB 调试和 WLAN 调试。在 WLAN 调试页面看 IPv4 地址和端口，忽略 IPv6 地址，端口默认 5555。
- **[小米手表自我安装APK及修改DPI教程](https://www.bandbbs.cn/threads/3741/)**：先用 ADB 把 WearOS 工具箱手机版装进手表，之后手表就能给自己装 APK、改 DPI。手表上开 WLAN 调试，记下 IP 和端口（示例 `192.168.1.7:5555`），在工具箱里连接。DPI 建议在 150–200 之间；改完后「移动数据网络设置界面」或「无障碍」打不开时，不必恢复出厂，把 DPI 设回 200 以上即可。发帖人还提到手表没连 Wi-Fi 时这样也能装。
- **[小米手表一代死机怎么办](https://www.bandbbs.cn/threads/23289/)**（2025-11）：楼主刷了一个第三方桌面，结果桌面打不开、设置也进不去、卸载不了。帖子没有回复。

## 4. 其他安装教程和工具

| 资料 | 内容 |
|---|---|
| [手机端完全操作安装教程](https://www.mrjeke.com/tutorials/395.html)（mrjeke） | MT 管理器加 WearOS 工具箱，全程不用电脑；连点版本号 5 次；注明默认 DPI 320；手机应用放不下时把 DPI 改到 150–200 |
| [腕间图库安装教程](https://ichenhe.github.io/wear-gallery/zh/docs/tutorials/install/) | 腕间图库是手表端和手机端配套的应用，两端版本要一致；手表没有应用商店时用 ADB 安装；Google Play 包名 `cc.chenhe.weargallery` |
| [WearStore for Wear OS](https://alberto115.com/wearstore/) | 手表端应用商店，4PDA 推荐 |
| [Wear应用库 - 收集的手表APP](https://www.dc6i.cn/76.html) | 网友收集的 Wear OS APK 合集 |
| B站：[小米手表apk安装方法](https://www.bilibili.com/video/BV1YD4y1U7CU)、[关于小米手表adb教程](https://www.bilibili.com/video/BV1v64y1X7Lm)、[国行没有 Play 商店怎么装应用](https://www.bilibili.com/video/BV1eG41157Qc) | 视频 |
| [安卓手表自启ADB实现离线APK安装](https://bbs.csdn.net/weixin_29192211/article/details/100693296)、[让手表自己给自己跑ADB](https://bbs.csdn.net/weixin_29159127/article/details/100702125)（CSDN） | 不用电脑给手表装应用 |
| [腕间应用助手 v1.6](https://www.bandbbs.cn/threads/1379/) | 手机一键安装 APK 到手表 |
| [如何在小米手表上安装哔哩哔哩](https://www.toutiao.com/article/6766824754683838990)（今日头条） | ADB 安装的例子 |

## 5. 表盘

- **自己写 APK 表盘**：见第 1 节的米坛教程；GitHub 上的 `Flyfish233/project-atri` 是同类成品。
- **WatchMaker**：付费表盘工具，分手机版和手表版，通过蓝牙同步表盘。米坛的[安装教程](https://www.bandbbs.cn/threads/2238/)要点：
  - 手表版 5.2 和手机版 5.2 配套；首次打开手机版要在设置里选一块方形手表，否则无法同步。
  - 手表上长按表盘 → 右滑 → 最右侧「+」里选 WatchMaker；手机上导入表盘文件后点同步。
  - 手机后台要有 Wear OS 应用在运行并显示已连接，否则不出进度条或卡住。
  - 天气数据源要手动改成 OpenWeatherMap 并填写城市，默认的雅虎天气国内访问不了。
  - 用非教程提供的版本会出现表盘只占半截屏幕的问题。
- **相册表盘**：WearMax 的 `update_watchface/baiji.ps1` 用 adb 一键推送图片。

## 6. 社区

### 米坛社区（bandbbs.cn）

中文圈最活跃的地方，上面的教程都在这里。

### 4PDA 总帖

[Xiaomi Mi Watch - Прошивки и программы](https://4pda.to/forum/index.php?showtopic=995261)（俄语，「固件与程序」，40 页，2020 年 6 月开帖）。头帖的索引我读过，原文存在 `raw/`。

- **固件区**：写着 Bootloader 锁定、没有 Google Play、救砖缺 Firehose 文件；有 XM128 版本经 Recovery 刷入的镜像；Root 方法清单标注「均无效」。
- **工具**：EasyMiWatch（Windows 上管理手表的软件）、FastMiWatch（改语言）、MI Watch Guide（收集了很多说明的应用）、Bugjaeger 安装教程。
- **装应用**：Bugjaeger 教程、从手机安装、不靠 Wi-Fi 也不靠电脑和手机直接在手表上用 ADB 装 APK、给手表克隆 Android 应用、修改 APK 的 DPI 并把画面居中以适配小屏。
- **配对**：配对和激活的视频；Xiaomi Wear（Google Play，区域设为中国）；WearOS China（APKMirror）；网友整理的中国版 WearOS 和 Xiaomi Wear 旧版本。
- **改造**：精简预装应用的现成 shell 命令；停用小米自带的 Card and Pay；进 Recovery 的方法；装 Google 助手、Google Fit、Google 拨号器和短信；装 GPay 和 MirPay。
- **其他**：改语言（ModLocale、MoreLocale）、表上改 DPI 不用 ADB、文件传输、MiWeared 同步工具、eSIM、拆解链接。
- **YouTube 频道**：jfulgen、Brau Tecno、DainisOff。

### XDA

- [mi-watch 标签](https://xdaforums.com/tags/mi-watch)：汇总了 XMWT01 的讨论帖，包括一个卡在高通 9008 模式的变砖帖。
- [How to unlock the bootloader on the Xiaomi watch?](https://xdaforums.com/t/how-to-unlock-the-bootloader-on-the-xiaomi-watch.4656543)：按搜索摘要，有人试了 `fastboot flashing unlock` 没有成功，帖子里没有成功的案例。
- [Make your Mi Watch smoother by disabling preinstalled software](https://forum.xda-developers.com/t/make-your-mi-watch-smoother-by-disabling-preinstalled-software.4028531/)：用 ADB 停用预装应用，4PDA 有引用。

XDA 拒绝程序抓取，这三条我都没有读到正文，需要用浏览器打开。

### Reddit

[r/Xiaomi_Mi_Watch](https://www.reddit.com/r/Xiaomi_Mi_Watch/comments/e6ga4q/)：设置、技巧、安装自定义应用的帖子。按搜索摘要，海外用户要自己找中国版配套应用的 APK。页面内容没有读出来。

### 知乎、B站

- [2019 年 11 月 5 日发布的小米手表有哪些亮点和不足？](https://www.zhihu.com/question/354243635)：当年用户对「小米穿戴、Wear OS、应用商店」的评价是三者体验割裂、不稳定。
- B站上以「小米手表 adb」「小米手表 apk」为关键词能搜到多篇安装视频，见第 4 节。

### 拆解

[iFixit：Xiaomi Mi Watch Teardown](https://www.ifixit.com/Teardown/Xiaomi+Mi+Watch+Teardown/130132)（[俄文版](https://ru.ifixit.com/Teardown/Xiaomi+Mi+Watch+Teardown/130132)）。

## 7. 配套应用

- 小米官方的说明：[配对连接](https://www.mi.com/service/smart/miwatch/Connect)写的是长按电源键开机，扫描手表二维码或在应用市场下载小米穿戴，登录小米账户后添加设备；[使用前准备](https://www.mi.com/service/smart/miwatch/use)写的是手机要同时安装 Wear OS by Google 中国版和小米穿戴。
- 当年的媒体报道：[IT之家](https://www.ithome.com/0/456/964.htm)、[搜狐](https://www.sohu.com/a/353757335_166680)（小米对首批用户问题的回应）、[新浪众测评测](https://zhongce.sina.com.cn/article/view/30781)。
- 获取途径（来自 4PDA）：Xiaomi Wear 在 Google Play 上，包名 `com.xiaomi.wearable`，区域要设为中国；WearOS China 在 [APKMirror](https://www.apkmirror.com/apk/google-inc/wear-os-by-google-china/)；还有网友整理的旧版本合集。
- 现状：没有查到下架的官方公告；小米穿戴已被小米运动健康取代，获取难度可能上升，这是推断。

## 8. 应用下载渠道

来自 4PDA 头帖和 WearOS 工具箱帮助中心：

- [Google Play 的 Wear 应用分类](https://play.google.com/store/apps/category/ANDROID_WEAR)、[APKMirror 的 Wear OS 应用](https://www.apkmirror.com/?post_type=app_release&searchtype=app&s=%22wear+os%22)。
- 4PDA 的 [Wear OS 应用帖](https://4pda.to/forum/index.php?showtopic=653384)。
- GitHub 的 `karl0ss/MiWatchKleaner-APKs`。
- WearOS 工具箱内置的洋葱商店；手表端的 WearStore；腕间图库。
- 4PDA 头帖还列了社区做的小工具：Enotche 的地图、播放器、记事本等，SimpleWeather、SimpleKeyboard、Google 键盘的 Wear 版、Flower Complication、GPS 状态等。

## 9. 没找到或已失效的

- 官方固件下载和救砖包：没有找到公开的。
- 米坛自己的 Wear 应用库（wear.bandbbs.cn）：已经 404。
- 旧的 Wear OS 2 官方文档入口（表盘、界面、网络同步等）：大多已重定向到新系统的内容；网络同步那篇直接 404。
- Gitee 的搜索需要登录，没有查。
- Reddit、知乎、XDA 的页面内容都没有抓到。

## 10. 链接检查结果（2026-12-26）

| 状态 | 链接 |
|---|---|
| 正常（200） | developer.android.com 的各篇（处理手表形状、创建应用、中国版、Data Layer、通知、表盘复杂功能、开发原则）、android-docs.cn 镜像、developer.android.google.cn、mi.com 两个页面、wearosbox.com、help.wearosbox.com 各页、腕间图库文档、WearStore、dc6i.cn、米坛各帖、掘金两篇、4PDA、iFixit（中英文路径各一）、IT之家、搜狐、新浪众测、B站四个视频 |
| 被拦截（403，浏览器一般能打开） | XDA 两个帖子、知乎两个页面、Reddit（返回 200 但正文读不出） |
| 服务器错误（521） | CSDN「小米手表怎么玩」 |
| 不存在（404） | wear.bandbbs.cn、`www.wearosbox.com/zh/`、旧的 `training/wearables/data/network` |
