<!-- source: https://help.wearosbox.com/connect/devices.html | captured: 2026-12-26 -->
# 手表列表
大约 5 分钟

此页内容

- Wear OS (/#wear-os)
-
- 出门问问 (/#出门问问)
- 小米 (/#小米)
- 华为 (/#华为)
- 三星 (/#三星)
- Google (/#google)
- OPPO (/#oppo)
- Fossil (/#fossil)
- Moto 360 (/#moto-360)
- Summit (/#summit)
- ASUS (/#asus)

- AOSP 手表 (/#aosp-手表)
-
- 华为 (/#华为-1)
- OPPO (/#oppo-1)
- 魅族 (/#魅族)
- 华米 (/#华米)
- 注意 (/#注意)

- 不支持的手表 (/#不支持的手表)
-
- 关于车机、电视和其他设备 (/#关于车机、电视和其他设备)

以下是 WearOS 工具箱支持的手表列表。如果您的手表不在列表中，您仍然可以使用 WearOS 工具箱，但是某些功能可能无法正常工作，而且需要采取其他措施才能连接到手表。
为您总结三点

- 出现在列表中的手表，目前可以直接或间接地通过 WearOS 工具箱连接。
- 没有出现在列表中的手表，我们不清楚是否可以连接，或者没有足够的用户支撑和测试。但是您完全可以尝试连接，如果成功了，欢迎您告诉我们。
- 在文章末尾处出现的黑名单手表，受系统限制，目前肯定无法连接。

关于 WearOS 工具箱支持的手表的更多信息，请参阅 Wikipedia 上的 Wear OS 设备列表open in new window (https://en.wikipedia.org/wiki/List_of_Wear_OS_devices)。(您所在的位置可能无法访问该页面)

## # Wear OS
部分受支持的设备如下：

### # 出门问问

- TicWatch Pro 3 系列
- TicWatch Pro 2020
- TicWatch C2
- TicWatch S & E
- TicWatch S2 & E2
- TicWatch Pro 5
部分「蓝牙版」手表需要蓝牙调试。连接教程请参阅 这篇文章 (/connect/method/bluetooth.html)。

### # 小米

- 小米手表 1 (XMWT01, baiji)
 针对 Wear OS 2，您可以查看专属的 这篇文章 (/connect/device/wearos2.html) 了解如何使用 WearOS 工具箱连接到手表。

### # 华为

- 华为 Watch 2
 针对华为 Watch 系列，您可以查看专属的 这篇文章 (/connect/device/huawei.html) 了解如何使用 WearOS 工具箱连接到手表。

### # 三星

- Galaxy Watch 4 系列及后续设备，如 Galaxy Watch 5 和 Galaxy Watch 6 系列。
针对 Galaxy Watch 系列，您可以查看专属的 这篇文章 (/connect/device/samsung.html) 了解如何打开 ADB 调试，并使用 WearOS 工具箱连接到手表。

- Galaxy Watch 4/5 系列在升级到 One UI 5 以后需要使用无线调试 (Wireless Debugging) 才能建立连接。
 Galaxy Watch 6 系列及后续设备，需要使用无线调试 (Wireless Debugging) 才能建立连接。
 连接教程请参阅 这篇文章 (/connect/method/pair.html)。

- Galaxy Gear Live (sprat)
 此设备需要蓝牙调试。连接教程请参阅 这篇文章 (/connect/method/bluetooth.html)。

### # Google

- Pixel Watch
Pixel Watch 手表在升级到 2023 年 3 月系统后，需要使用无线调试 (Wireless Debugging) 才能建立连接。
 打开开发者模式请参阅 这篇文章 (/connect/developer/wearos.html)。
 连接教程请参阅 这篇文章 (/connect/method/pair.html)。

下述 Wear OS 手表请参阅 这篇文章 (/connect/developer/wearos2.html) 打开 ADB 调试。

### # OPPO

- OPPO Watch 1 (国际版)

### # Fossil

- Fossil Gen 5 系列
- Fossil Gen 6 系列
- Fossil Sport
- Q Venture HR
- Q Explorist HR ...

### # Moto 360

- Moto 360 1rd Gen
 此设备需要蓝牙调试。连接教程请参阅 这篇文章 (/connect/method/bluetooth.html)。
- Moto 360 2rd Gen+, 3rd Gen, Sport

### # Summit

- Summit 系列

### # ASUS

- ZenWatch 系列

## # AOSP 手表

### # 华为

- 华为 Watch 3

- 华为 Watch 3 Pro

- 华为 Watch 3 Elite
针对华为 Watch 系列，您可以查看专属的 这篇文章 (/connect/device/huawei.html) 了解如何使用 WearOS 工具箱连接到手表。
提示
以下设备需要使用 ADB 网络调试一键激活器和 OTG 数据线才能连接。您可以 查看这里 (/connect/method/webadb) 了解如何使用。

### # OPPO

- OPPO Watch 系列

### # 魅族

- 魅族手表

### # 华米

- 华米智能手表 2
- 华米智能手表 3

### # 注意
可以打开 ADB 调试的手表，WearOS 工具箱便能连接。但是，由于厂商可能加入的特定功能，连接后，某些功能可能无法正常工作，甚至无法正常连接。而且不是所有的手表都可以打开 ADB 调试。
 您可以尝试搜索或想办法打开 ADB 调试。
如果您成功了，您可以查看 这篇文章 (/connect/method/webadb/webadb.html) 了解如何通过 USB-OTG 打开 WLAN 调试，然后通过 WLAN 连接到手表。
如果您的手表系统版本为 Android 11 或更高版本，请查看开发者选项中是否有「无线调试」 (Wireless Debugging) 选项。如果有，您可以查看 这篇文章 (/connect/method/pair.html) 了解如何通过快速而便捷地通过无线调试连接到手表。

## # 不支持的手表
我们经常收到部分用户询问是否可以连接到他们的手表。有很多手表使用了 RTOS 或者轻量级私有化系统，而不是
 Android。因此我们无法连接到这些手表。以下是一些常见的不支持的手表：

- 华为 Watch GT 以及各类产品。
 仅 HUAWEI Watch 系列手表支持。

- 三星 Gear / Active 系列。
 三星 Gear S3 可能可以通过刷入 Wear OS 固件来支持。但由于用户较少，并且需要刷入第三方固件，因此我们不推荐这样做。

- 除小米手表 1 之外的所有小米生产线设备以及上述华米设备。其余如 Color, 小米手表 S1, 华米, Redmi, Amazfit 等品牌均不支持。

### # 关于车机、电视和其他设备
WearOS 工具箱主要是为手表设计的，但是由于 ADB 工具包的通用性，我们发现它也能正常连接很多其他的 Android 设备。

- 如果您是从某博主或视频中了解到 WearOS 工具箱的，而且连接的不是手机，如果遇到了任何问题，除非是 WearOS 工具箱本身遇到异常外，请先向他们询问和反馈问题，之后再向我们反馈，更为合适。
- 如果您是自己尝试的，遇到了任何问题，我们将尽力帮助您解决，但是由于我们无法测试所有设备，我们无法保证能够解决您的问题。
WearOS 工具箱帮助中心给出了额外的两份教程。

- 您可以查看 这篇文章 (/connect/device/others/phone.html) 了解如何连接到 Android 11+ 的手机。
- 查看 这篇文章 (/connect/device/others/phone.html) 了解如何连接到 Windows 上的 Android 子系统 (WSA)。
声明
由于车机、电视等设备的系统不同，我们无法保证工具箱能在所有设备上正常工作，也难以对其他设备的兼容性进行测试。但是，我们将尽力去做兼容性适配，来支持更多的设备。
请保持更新，以便获得最新的功能和修复。如果您在使用其他设备时遇到问题，受开发精力限制，我们暂且难以十全十美地提供帮助，很抱歉。

上次编辑于:
贡献者: Flyfish233
