"""托盘入口（供计划任务调用）。

用 python.exe 启动 tray.pyw，把输出重定向到 tray.log 并隐藏控制台。
tray.pyw 自己负责拉起 pen_sync_server.py 并常驻托盘。
"""
import datetime
import os
import subprocess
import sys

BASE = os.path.dirname(os.path.abspath(__file__))
TRAY = os.path.join(BASE, "tray.pyw")
LOG = os.path.join(BASE, "tray.log")
PYTHON = sys.executable.replace("pythonw.exe", "python.exe")

log = open(LOG, "a", encoding="utf-8", buffering=1)
log.write("\n===== %s 启动托盘 =====\n" % datetime.datetime.now().strftime("%Y-%m-%d %H:%M:%S"))

proc = subprocess.Popen(
    [PYTHON, TRAY],
    cwd=BASE,
    stdin=subprocess.DEVNULL,
    stdout=log,
    stderr=log,
    creationflags=subprocess.CREATE_NO_WINDOW,
)
proc.wait()
