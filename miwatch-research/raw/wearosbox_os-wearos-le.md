<!-- source: https://help.wearosbox.com/faq/os/wearos/wearos-le.html | captured: 2026-12-26 -->
# Wear OS 中国版国际版区别与特性
大约 8 分钟

此页内容

- 交换应用 (/#交换应用)
-
- 在国际版手表上使用微信等国内应用 (/#在国际版手表上使用微信等国内应用)
- 在中国版手表上使用部分国际版应用 (/#在中国版手表上使用部分国际版应用)

- 健康服务 (/#健康服务)
- Google 健身 (/#google-健身)
- 更新 (/#更新)
- 开发者 (/#开发者)
- Wear OS 3+ 中国版 (/#wear-os-3-中国版)

本文展示的内容是 Wear OS 中国版的特别之处，包括了 Wear OS 2 和 Wear OS 3+。
相关信息
我们建议您继续阅读 Wear OS 玩表教程 (/faq/os/wearos/wearos.html)，以了解全部信息。
 如果您是 Wear OS 2 用户，您可以在 Wear OS 2 玩表教程 (/faq/os/wearos/wearos2.html) 中找到更多信息。
 上述文章展现的是 Wear OS 除本文外的更多内容，既适用于国际版，也适用于中国版。

Wear OS 中国版 (亦称作为 Wear OS LE 或 Wear OS Lite Edition)，与其相对的是 Wear OS 国际版。需要区分时，通常将国际版称为 Rest-Of-World (世界其他地区) 版。
凡是中国版，不论手表系统是什么版本，您都必须额外安装手机端 Wear OS App com.google.android.wearable.app.cn，其版本号后面标注 .le，在手表系统中有专用于中国版的 LeSetup 配对向导。
此外，请不要冻结 Google Play 服务 (Wear OS 2 为「查找我的手机」)，重启时将卡在开机屏幕上。
大部分的 Google Play 服务的功能接口都可以被正常调用，但是只会返回空值、声明设备不支持该功能，或者返回「隐私权未确认或权限被拒绝」等类似情况，甚至没有反应，亦称作 静默失败。手表上的账户功能将无效，您无法正常打开设置中的「账户」功能，并无法添加
 Google 账户。

- 在 Wear OS 2 的设备上，您可以打开手机上的无法复制 Google 账户。

- 在 Wear OS 3+ 的手表上，试图添加 Google 账户不会发生任何事。

由于大部分的 Google 应用都需要登录，您无法使用这些应用。
手机版与 Wear OS (国际版) 的区别如下：

- Wear OS 2 手表必须安装 Wear OS 手机端 App com.google.android.wearable.app，其版本号后面标注 .gms，在手表系统中有 Google 的 Play 商店。

- 在 Wear OS 3+ 手表上，Wear OS 手机端已集成进生产商的手表应用中，即使安装了 Wear OS App 也没有什么用处了，且已经停止更新。例如，您只需要安装 Google Pixel Watch App 就可以使用手表，而无需下载 Wear OS App。

## # 交换应用

### # 在国际版手表上使用微信等国内应用
如果是 Wear OS 3+，您无法直接在国际版手表上使用微信等国内应用。国际版手表已经脱离了对 Wear OS App 的需求，而是内嵌在各个厂商的穿戴应用里面，因此国外版手表无法正常传输数据，也就无法使用微信等国内应用。
但是，WearOS 工具箱团队已经发现了解决方案。

- 要使用微信等国内应用，您必须安装 Wear OS 手机端 App Wear OS by Google Smartwatchopen in new window (https://play.google.com/store/apps/details?id=com.google.android.wearable.app)。
注意了
您只需要在谷歌商店里面安装 Wear OS 手机端 App，就能正常用国内应用了。
 安装完成以后，进入 Wear OS App，打开，给足权限，后台、电池等，进入配对页面就取消，并重启手机手表。
不要去配对手表，这是没意义的，您也连不上手表。
删除 Wear OS by Google 对手表没任何影响，只是您无法使用部分国内应用罢了。

### # 在中国版手表上使用部分国际版应用

- 以下内容通用于所有 Wear OS 2 及以上的中国版手表，小米三星什么的都可以。
部分比较特殊的海外应用，比如说 Sleep as Androidopen in new window (https://play.google.com/store/apps/details?id=com.urbandroid.sleep)，是没法用 Wear OS 中国版 App 去同步数据的，就算您用 WearOS 工具箱去安装手表版，也无法正常使用。
WearOS 工具箱团队已经发现了解决方案：

- 要使用微信等国内应用，您必须安装 Wear OS 手机端 App Wear OS by Google Smartwatchopen in new window (https://play.google.com/store/apps/details?id=com.google.android.wearable.app)。
注意了

- 如果您是 Wear OS 3+ 手表，您只需要在谷歌商店里面安装 Wear OS 手机端 App，就能正常用国内应用了。具体信息和上面的一样。
- 如果您是 Wear OS 2 手表，您的手机得打开谷歌服务，并下载 Google App，否则 Wear OS 手机端国际版 App 无法正常工作。之后，打开国际版 App，你会发现国际版 App 和国内版看起来基本上一样，但是此时您已经可以使用国际版 App 同步数据到国外版 App 了。

## # 健康服务
Wear OS 3 自带健康服务和厂商的健康平台。
注意：如果您并没有使用到相关服务 (通常是第三方 App 或者支持的健康器械会使用)，即使更新国际版的健康服务，并不会有任何显著的变化。
预装在 Wear OS 中国版的健康服务是特殊的版本。和其他 Google Play 的服务一样，该版本的健康服务仍然会持续采集数据，在前后台运行并消耗手表的电量 (即使健康服务的初衷是节省电量)。但是第三方应用若调用相关服务，则始终返回空值或者提示设备不受支持，也可能提示因隐私权原因而不提供数据，并不能正常使用。
注意
即使这样，也请不要冻结或卸载健康服务，否则可能会导致手表功能无法正常运行，请勿轻易尝试。

但是，若您在使用第三方运动健康应用时，遇到了相关问题，只需下载最新版本的国际版健康服务，就可以开放部分接口，正常使用其部分功能。

## # Google 健身
中国支持 Google 健身的累计计步器、活动时间和心肺强化分数，相关历史记录最多可保留七天。您可以在不提供用户凭据的情况下查看此历史记录。

在通过洋葱商店安装了 Google Fit 应用后，您可以在 Wear OS 中国版手表上使用 Google 健身。您只能在手表上查看下列数据，并且无法在手机上查看。

- 计步器
- 活动时间
- 心肺强化分数
- 卡路里
在首次使用 Google 健身时，您需要在手表上选中「跳过」登录，即可使用。其他健身应用也只能获取上述数据。

## # 更新
如果您的手表是 Wear OS 中国版，在点击系统详情 「版本」 - 「主屏幕应用」 (Home App) 后，手表会提示「正在检查更新」，但是实际上它什么也没做。

## # 开发者

- 要同时支持 Wear OS 2, Wear OS 3 的国内和海外版本：
 请只使用 Google Play 服务 10.2.0 版本，通过 GoogleApiClient 传输数据，请勿使用基于 GoogleApi 类的客户端对象。
请勿使用健康服务 API。 中国版手表不支持健康服务。您必须手动编程处理传感器数据。
 使用 Fused Location Provider API 时，请务必了解中国使用的坐标系与读取到的 WGS-84 坐标系不同，您必须自行转换坐标系。

## # Wear OS 3+ 中国版
Wear OS by Google App 自带了 Google Play 服务中的一部分和 Wearable 套件，不论手机是否拥有 Google Play 服务套件，均会默认使用内建套件进行处理。
关于 Google Cloud Sync
如果您可以登录 Google 账号，您可以使用 Google Cloud Sync 服务。请在 Wear OS 中国版 App 上进入「隐私权」界面 -「Google Cloud Sync」，打开开关。如果您无法登录 Google 账号，在您打开开关后按下返回键，随后再次进入「隐私权」界面，您会发现开关已经关闭了。
 如果您在使用三星手表，进入三星智能穿戴 -「关于手表」- 「法律信息」-「Google 隐私政策」来进入 Wear OS 中国版 App 的「隐私权」界面。

禁止定位权限
Wear OS 会在您佩戴手表时，通过蓝牙连接手机，获取手机的定位信息，同时也会通过手表的自带 GPS 获取手表的定位信息，用于健身跟踪或者连接附近的设备和器械。即使 Wear OS 3+ 中国版不存在官方的离线地图导航应用。在进入敏感区域时，您可以在 Wear OS 中国版 App 上进入「隐私权」界面 -「定位权限」，关闭开关。如果您在 Wear OS 中国版 App 上关闭了开关，您的手表将无法获取定位信息，但是您仍然可以使用手表的其他功能。
 此功能同样关闭 Fused Location Provider API，也就是说手表也无法通过连接的手机获取定位信息。
 如果您在使用三星手表，进入三星智能穿戴 -「关于手表」- 「法律信息」-「Google 隐私政策」来进入 Wear OS 中国版 App 的「隐私权」界面。

上次编辑于:
贡献者: Flyfish233
