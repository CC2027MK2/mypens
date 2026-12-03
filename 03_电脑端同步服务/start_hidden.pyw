"""无窗口启动 pen_sync_server.py。

pythonw 没有 stdout/stderr，而 pen_sync_server.py 启动时会 print，
直接用 pythonw 运行会因 print 失败而退出。本脚本用 python.exe 启动，
把输出重定向到 sync.log，并用 CREATE_NO_WINDOW 隐藏控制台窗口。

启动后本进程保持存活（等待子进程），避免父进程退出时子进程被系统一起回收。
"""
import datetime
import os
import subprocess
import sys

BASE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(BASE, "pen_sync_server.py")
LOG = os.path.join(BASE, "sync.log")
PYTHON = sys.executable.replace("pythonw.exe", "python.exe")

log = open(LOG, "a", encoding="utf-8", buffering=1)
log.write("\n===== %s 启动 =====\n" % datetime.datetime.now().strftime("%Y-%m-%d %H:%M:%S"))

proc = subprocess.Popen(
    [PYTHON, SCRIPT],
    cwd=BASE,
    stdin=subprocess.DEVNULL,
    stdout=log,
    stderr=log,
    creationflags=subprocess.CREATE_NO_WINDOW,
)
proc.wait()
