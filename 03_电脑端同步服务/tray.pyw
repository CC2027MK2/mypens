"""我的钢笔 · 同步服务托盘控制器。

启动并托管 pen_sync_server.py，在系统托盘显示运行状态：
  绿色圆点 = 服务正在监听 18765
  红色圆点 = 服务已停止
右键菜单：打开同步页面 / 重启服务 / 打开日志 / 退出。
"""
import os
import socket
import subprocess
import sys
import threading
import time
import webbrowser

import pystray
from PIL import Image, ImageDraw

BASE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(BASE, "pen_sync_server.py")
LOG_PATH = os.path.join(BASE, "sync.log")
PORT = 18765
PYTHON = sys.executable.replace("pythonw.exe", "python.exe")

_proc = None
_log = None
_lock = threading.Lock()


def port_open():
    """能连上 18765 就认为服务在运行"""
    try:
        with socket.create_connection(("127.0.0.1", PORT), timeout=1):
            return True
    except OSError:
        return False


def start_server():
    global _proc, _log
    with _lock:
        if _proc is not None and _proc.poll() is None:
            return
        if _log is None:
            _log = open(LOG_PATH, "a", encoding="utf-8", buffering=1)
        _log.write("\n===== %s 托盘启动 =====\n" % time.strftime("%Y-%m-%d %H:%M:%S"))
        env = dict(os.environ, PYTHONUNBUFFERED="1")
        _proc = subprocess.Popen(
            [PYTHON, SCRIPT],
            cwd=BASE,
            stdin=subprocess.DEVNULL,
            stdout=_log,
            stderr=_log,
            env=env,
            creationflags=subprocess.CREATE_NO_WINDOW,
        )


def stop_server():
    global _proc
    with _lock:
        if _proc is not None and _proc.poll() is None:
            _proc.terminate()
            try:
                _proc.wait(timeout=5)
            except subprocess.TimeoutExpired:
                _proc.kill()
        _proc = None


def make_icon(running):
    color = (34, 160, 84, 255) if running else (198, 58, 48, 255)
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.ellipse((1, 1, 62, 62), fill=color)
    # 钢笔：笔杆 + 笔尖 + 笔夹
    d.rectangle((27, 11, 35, 35), fill="white")
    d.polygon([(27, 34), (35, 34), (31, 50)], fill="white")
    d.rectangle((35, 13, 38, 26), fill="white")
    return img


def status_text(_item=None):
    if port_open():
        return "状态：运行中（127.0.0.1:%d）" % PORT
    return "状态：已停止"


def open_page(_icon=None, _item=None):
    webbrowser.open("http://127.0.0.1:%d/" % PORT)


def open_log(_icon=None, _item=None):
    if os.path.exists(LOG_PATH):
        os.startfile(LOG_PATH)


def restart(icon, _item=None):
    icon.title = "我的钢笔同步服务 · 正在重启"
    stop_server()
    time.sleep(1)
    start_server()


def quit_app(icon, _item=None):
    stop_server()
    icon.stop()


def watch(icon):
    """后台轮询状态，变化时换图标颜色"""
    last = None
    while True:
        up = port_open()
        if up != last:
            icon.icon = make_icon(up)
            icon.title = "我的钢笔同步服务 · " + ("运行中" if up else "已停止")
            last = up
        time.sleep(3)


def main():
    start_server()
    time.sleep(1.5)
    running = port_open()
    icon = pystray.Icon(
        "PenSync",
        make_icon(running),
        "我的钢笔同步服务 · " + ("运行中" if running else "已停止"),
        pystray.Menu(
            pystray.MenuItem(status_text, None, enabled=False),
            pystray.Menu.SEPARATOR,
            pystray.MenuItem("打开同步页面", open_page, default=True),
            pystray.MenuItem("重启服务", restart),
            pystray.MenuItem("打开日志", open_log),
            pystray.Menu.SEPARATOR,
            pystray.MenuItem("退出", quit_app),
        ),
    )
    threading.Thread(target=watch, args=(icon,), daemon=True).start()
    icon.run()


if __name__ == "__main__":
    main()
