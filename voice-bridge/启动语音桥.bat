@echo off
rem miwatch-voice PC 端：手表 PTT → 豆包流式识别 → 打字进焦点窗口
rem 手表端连接：同一局域网内自动 UDP 广播发现（零配置）；
rem 也可在手表端 files/pc.txt 写入 本机IP:9527 直连，或 USB 下 adb reverse tcp:9527 tcp:9527
cd /d "%~dp0"

rem 首次运行自动创建虚拟环境并安装依赖
if not exist .venv\Scripts\pythonw.exe (
    where python >nul 2>nul || (
        echo 未找到 Python，请先安装 Python 3.9+ 并勾选 Add to PATH
        pause & exit /b 1
    )
    echo 首次运行：正在创建虚拟环境并安装依赖...
    python -m venv .venv || (echo 创建虚拟环境失败 & pause & exit /b 1)
    .venv\Scripts\python.exe -m pip install -r requirements.txt
)

start "" .venv\Scripts\pythonw.exe app\voice_ime.py --tcp-listen 9527 --engine doubao_api
