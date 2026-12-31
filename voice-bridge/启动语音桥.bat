@echo off
rem miwatch-voice PC 端：手表 PTT → 豆包流式识别 → 打字进焦点窗口
rem 手表目标地址在手表端 files/pc.txt（当前 192.168.31.180:9527，Wi-Fi 直连）
cd /d D:\work_file\android-projects\voice-bridge
.venv\Scripts\pythonw.exe app\voice_ime.py --tcp-listen 9527 --engine doubao_api
