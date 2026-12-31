# miwatch-projects

小米手表(Xiaomi Mi Watch XMWT01,Wear OS 2)项目合集,以手表 + 配对端(手机/PC)组合开发。

## 项目一览

### 导航伴侣(esp32nav-on-miwatch)
| 目录 | 说明 |
|---|---|
| `miwatch-nav/` | 手表端:圆屏全屏导航界面(62px 圆角适配),通过 BLE 接收手机推送的导航数据 |
| `phone-nav/` | 手机端:导航信息采集与转发,支持高德地图(运行时填入自己的高德 key,不入库) |

### PTT 语音输入(miwatch-voice-pc-dictation)
| 目录 | 说明 |
|---|---|
| `miwatch-voice/` | 手表端:按住说话的语音输入 App,录音后实时推送到 PC |
| `voice-bridge/` | PC 端:语音桥,接收手表音频并接入豆包语音输入法(改版),实现中文实时听写;从源码运行(入口 `启动语音桥.bat`) |

## 其他目录

| 目录 | 说明 |
|---|---|
| `miwatch-probe/` | 早期设备能力探测工程(一次性工具,已归档) |
| `miwatch-research/` | 设备规格、调研与安装调试笔记 |
| `原型/` | 语音 App 的 HTML 设计原型(方向 A–F) |
| `refs/` | 第三方参考资料:`esp32_Navigation`(导航项目灵感来源,非商业条款,见其 LICENSE.md)、`DoubaoVoiceIME`(语音输入法原版,github.com/yc-2018/DoubaoVoiceIME)、`_watch-overlays`、`aosp-bt` |

## 说明

- 构建产物(`build/`、`logs/`、APK 等)不入库;当前可用的构建见 [Releases](../../releases)。
- 高德开放平台 key 需在 phone-nav 运行时自行填写,仓库中不包含。
- voice-bridge 的第三方组件许可见其 `THIRD_PARTY_NOTICES.md`;云端识别引擎协议思路参考了 [J3n5en/voicekey](https://github.com/J3n5en/voicekey)。
- `refs/_amap-sdk-inspect` 为本地逆向分析材料,不随仓库发布。
