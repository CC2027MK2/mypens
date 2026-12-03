@echo off
chcp 65001 >nul
title 我的钢笔 · 电脑端同步服务
cd /d "%~dp0"

where python >nul 2>nul
if errorlevel 1 (
  echo 没有找到 python，请先安装 Python 3，或把 python 加入 PATH。
  pause
  exit /b 1
)

python pen_sync_server.py
echo.
echo 服务已退出，按任意键关闭窗口。
pause >nul
