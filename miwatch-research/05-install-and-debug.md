# 05 安装与调试

## 1. 开启 ADB 调试

在手表上操作：

1. 表盘页面上划，进「设置」。
2. 下滑进「系统」，再进「关于」。
3. 连点「版本号」，直到提示已打开开发者模式。不同资料写的是 5 次或 7 次，多点几次无妨。
4. 回到设置首页，进新出现的「开发者选项」。
5. 打开「ADB 调试」和「WLAN 调试」（有的资料叫「Wi-Fi 调试」）。
6. 在 WLAN 调试页面记下 IPv4 地址和端口，忽略 IPv6 地址；端口默认是 5555。

提示：

- 打开 ADB 调试会增加耗电，用完可以关掉。
- 手表要和电脑在同一个局域网。

## 2. 连接

### Wi-Fi 连接（推荐）

```
adb connect 192.168.x.x:5555
adb devices
```

第一次连接时手表会弹出授权窗口，选「永久信任」或「始终允许」。

### USB 连接

把手表放在磁吸充电底座上，底座的 USB 线接电脑。Micwatch 的 README 提醒：优先用 USB 2.0 接口，部分主板的 USB 3.x 接口和老的磁吸底座有兼容问题，表现为频繁掉线。

### 用不了的方式

Android 11 的「无线调试」配对（`adb pair`）这块表没有，依赖它的工具都连不上。

### 确认连的是这块表

```
adb shell getprop ro.boot.hardware      应返回 baiji
adb shell getprop ro.build.version.release   应返回 9
```

## 3. 安装 APK

```
adb install -r app-debug.apk
```

- `-r` 表示覆盖安装。签名变了会装不上，要先卸载：`adb uninstall <包名>`。
- 卸载：`adb uninstall <包名>`。
- 查看已安装的包：`adb shell pm list packages -3`（`-3` 只列第三方应用）。

## 4. 常用调试命令

```
adb logcat                                   看日志
adb logcat -s <TAG>                          只看某个标签
adb shell wm size                            屏幕分辨率
adb shell wm density                         当前 DPI
adb exec-out screencap -p > screen.png       截屏
adb shell am start -n <包名>/<Activity>      启动应用
adb shell dumpsys package <包名>             查看包信息
adb push <本地文件> /sdcard/                  传文件到手表
adb pull /sdcard/<文件> .                    从手表取文件
adb reboot                                   重启
```

需要用 ADB 授予的权限见 `04-development-notes.md` 第 10 节。

## 5. 不用电脑的安装方法

| 方法 | 说明 |
|---|---|
| WearOS 工具箱（手机版） | 手机上装工具箱，输入手表 IP 连接，选 APK 安装；内置洋葱商店 |
| 腕间应用助手 | 装在手机上的应用，通过 ADB 给手表一键装 APK；Android 10 要允许「安装未知来源应用」 |
| 把 WearOS 工具箱手机版装进手表 | 手表给自己装 APK、改 DPI，不需要电脑也不需要连 Wi-Fi（米坛 3741 帖） |
| RareBox（GitHub） | 跑在手表上的 ADB 工具箱 |
| WearInstaller（GitHub） | 手表端 APK 安装器，已归档 |
| Bugjaeger | 通过手机给手表安装应用，4PDA 有教程 |
| 唯趣应用商店、腕间图库、WearStore | 手表端的应用商店 |

## 6. 调整 DPI

- 默认是 320。装普通手机应用放不下时，可以用 WearOS 工具箱的「屏幕工具」改到 150–200。
- **DPI 不是 320 时，进入省电模式会直接关机。**用完改回 320。
- 改完后「移动数据网络设置界面」或「无障碍」打不开时，把 DPI 设回 200 以上即可，不必恢复出厂。
- 更稳妥的做法是不改全局 DPI，只改单个应用的显示比例（米坛 17029、3722 帖），或在 APK 里改显示比例（4PDA 有教程）。

## 7. 精简系统（可选，有风险）

这块表只有 1 GB 内存，停用用不到的预装应用会更流畅。现成方案：

- `xenxo-watch` 的 `scripts/debloat.ps1`：停用 12 个后台和遥测包。
- `WearMax` 的 `init_env/baiji.ps1`：用 `pm uninstall --user 0` 精简，同时解除强制配对、关 NFC 和移动数据。
- XDA 帖「Make your Mi Watch smoother by disabling preloaded software」和 4PDA 的现成 shell 命令。
- `karl0ss/MiWatchKleaner`。

注意：

- **不要停用 Google Play 服务**（Wear OS 2 上显示为「查找我的手机」），否则重启卡在开机画面。
- 不要停用健康服务。
- `pm uninstall --user 0` 只对当前用户生效，恢复出厂能还原；`pm disable-user --user 0 <包名>` 可以用 `pm enable <包名>` 恢复。
- 操作前先记下停用了哪些包。

## 8. 遇到问题时

| 问题 | 参考 |
|---|---|
| 刷了第三方桌面后进不了设置 | 米坛 [23289 帖](https://www.bandbbs.cn/threads/23289/)没有解决办法。我的建议（未验证）：只要 ADB 还连得上，就用 `adb uninstall <第三方桌面的包名>` 把它卸掉，或用 `adb shell cmd package set-home-activity` 改回原来的桌面 |
| 新表卡在强制配对 | 先用小米穿戴加 Wear OS 中国版完成配对；或用 WearMax 的 `init_env/baiji.ps1` |
| 恢复出厂 | 小米官方在无法连接时的建议是：长按电源键 3 秒 → 恢复出厂 → 重新添加手表。大部分系统改动都能靠恢复出厂还原 |
| 深度关机 | 「关机」是假的，要进 Bootloader 选 `POWER OFF (DEEP)` |
| 进 Recovery | 4PDA 头帖「Как зайти в рекавери (recovery)」有方法 |
| 彻底卡死、变砖 | 没有公开的官方固件包。4PDA 提到需要 Firehose 文件；`HarcicYang/miwatch-baiji-rescue` 有 9008 救砖的辅助工具，但只对特定固件验证过，且有风险。最稳妥的是找小米售后 |
