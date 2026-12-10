#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
我的钢笔 · 电脑端同步服务
运行后保持窗口开启，手机在同一个 Wi-Fi 下填入本机 IP:8765 即可自动同步。
数据保存在同目录 data/library.json，照片在 data/photos/。
"""

import json
import os
import socket
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import unquote

ROOT = os.path.dirname(os.path.abspath(__file__))
DATA_DIR = os.path.join(ROOT, "data")
PHOTO_DIR = os.path.join(DATA_DIR, "photos")
LIB_FILE = os.path.join(DATA_DIR, "library.json")
PORT = int(os.environ.get("PEN_SYNC_PORT", "18765"))
DISCOVER_PORT = int(os.environ.get("PEN_SYNC_DISCOVER_PORT", "18767"))
DISCOVER_REQ = b"PENSYNC_DISCOVER_V1"

_dev_id_cache = None


def device_id() -> str:
    """本机固定的 16 位设备 ID，首次启动时生成，存在 data/device.json。

    NFC 标签写的是这个 ID，BLE 广播也带它，手机据此确认「是同一台电脑」。
    """
    global _dev_id_cache
    if _dev_id_cache:
        return _dev_id_cache
    path = os.path.join(DATA_DIR, "device.json")
    try:
        if os.path.exists(path):
            with open(path, "r", encoding="utf-8") as f:
                did = (json.load(f) or {}).get("id") or ""
            if len(did) == 16:
                _dev_id_cache = did
                return did
    except Exception:  # noqa: BLE001
        pass
    import secrets
    did = secrets.token_hex(8)
    try:
        with open(path, "w", encoding="utf-8") as f:
            json.dump({"id": did, "createdAt": now_ms()}, f)
    except Exception:  # noqa: BLE001
        pass
    _dev_id_cache = did
    return did


_lock = threading.Lock()

os.makedirs(PHOTO_DIR, exist_ok=True)


def now_ms() -> int:
    return int(time.time() * 1000)


def load_library() -> dict:
    if os.path.exists(LIB_FILE):
        try:
            with open(LIB_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
            if isinstance(data, dict) and isinstance(data.get("records"), list):
                data.setdefault("version", 0)
                data.setdefault("updatedAt", 0)
                data.setdefault("devices", {})
                data.setdefault("inks", [])
                return data
        except Exception as exc:  # noqa: BLE001
            print("[警告] 读取 data/library.json 失败：", exc)
    return {"version": 0, "updatedAt": 0, "records": [], "devices": {}, "inks": []}


LIB = load_library()


def save_library() -> None:
    tmp = LIB_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(LIB, f, ensure_ascii=False, indent=1)
    os.replace(tmp, LIB_FILE)


def visible_records() -> list:
    return [r for r in LIB["records"] if not r.get("deleted")]


def photo_names() -> list:
    try:
        return sorted(
            n for n in os.listdir(PHOTO_DIR)
            if os.path.isfile(os.path.join(PHOTO_DIR, n))
        )
    except OSError:
        return []


def delete_photo(name: str) -> None:
    if not name:
        return
    path = os.path.join(PHOTO_DIR, os.path.basename(name))
    try:
        if os.path.exists(path):
            os.remove(path)
    except OSError:
        pass


def cleanup_photos() -> None:
    """删掉没有任何记录引用的照片（两端各自上传的重复照片会在这里收敛）"""
    keep = {str(r.get("photo") or "") for r in visible_records()}
    keep |= {str(r.get("photo") or "") for r in visible_inks()}
    keep.discard("")
    try:
        for name in os.listdir(PHOTO_DIR):
            if name.endswith(".part"):
                continue
            path = os.path.join(PHOTO_DIR, name)
            if os.path.isfile(path) and name not in keep:
                try:
                    os.remove(path)
                except OSError:
                    pass
    except OSError:
        pass


def content_key(rec: dict) -> str:
    """内容指纹：兼容老安装里同一条笔 id 不同的情况"""
    return "|".join(str(rec.get(k) or "").strip() for k in
                    ("brand", "model", "date", "price", "nib", "nibMat"))


def inherit_missing_dates(incoming: dict, current: dict) -> dict:
    """补齐旧客户端没有发送的字段，避免升级后数据被旧版本覆盖丢失。

    旧版本只发一个合并的 ink 字段，没有 inkBrand / inkModel；
    这里从库里已有的那条记录继承，而不是当成清空。
    """
    merged = dict(incoming)
    for key in ("inkedDate", "manufactureDate", "inkBrand", "inkModel", "inkCount"):
        if key not in merged and key in current:
            merged[key] = current[key]
    return merged


def visible_inks() -> list:
    return [r for r in LIB.get("inks", []) if not r.get("deleted")]


def ink_key(rec: dict) -> str:
    """墨水内容指纹：品牌 + 型号 + 颜色"""
    return "|".join(str(rec.get(k) or "").strip().lower() for k in ("brand", "model", "color"))


def inherit_missing_ink_fields(incoming: dict, current: dict) -> dict:
    """旧客户端缺少的字段沿用库里已有的值，不当成清空。"""
    merged = dict(incoming)
    for key in ("capacity", "purchases"):
        if key not in merged and key in current:
            merged[key] = current[key]
    if "capacity" not in merged:
        merged["capacity"] = current.get("capacity") or ""
    if "purchases" not in merged:
        # 老客户端只发 date/price，无法表达多瓶，补一条兜底记录
        merged["purchases"] = [{"date": merged.get("date") or "", "price": merged.get("price") or ""}]
    return merged


def merge_inks(incoming: list) -> bool:
    """墨水收藏逐条按 updatedAt 取新；返回是否有变化。"""
    records = {r.get("id"): r for r in LIB.get("inks", []) if r.get("id")}
    by_content = {ink_key(r): r for r in records.values()}
    changed = False

    for rec in incoming:
        if not isinstance(rec, dict):
            continue
        rid = str(rec.get("id") or "")
        if not rid:
            continue
        cur = records.get(rid)
        if cur is None:
            twin = by_content.get(ink_key(rec))
            if twin is not None:
                # 同一瓶墨水在别的设备用了不同 id：保留已有 id
                if int(rec.get("updatedAt") or 0) > int(twin.get("updatedAt") or 0):
                    merged = inherit_missing_ink_fields(rec, twin)
                    merged["id"] = twin.get("id")
                    records[merged["id"]] = merged
                    by_content[ink_key(merged)] = merged
                    if merged.get("deleted"):
                        delete_photo(merged.get("photo") or "")
                    changed = True
                continue
        if cur is None or int(rec.get("updatedAt") or 0) > int(cur.get("updatedAt") or 0):
            merged = inherit_missing_ink_fields(rec, cur) if cur is not None else rec
            records[rid] = merged
            by_content[ink_key(merged)] = merged
            if merged.get("deleted"):
                delete_photo(merged.get("photo") or "")
            changed = True

    if changed:
        LIB["inks"] = list(records.values())
        save_library()
    return changed


def merge_records(incoming: list, device_id: str, device_name: str) -> bool:
    """逐条按 updatedAt 取新；返回是否有变化。"""
    records = {r.get("id"): r for r in LIB["records"] if r.get("id")}
    by_content = {content_key(r): r for r in records.values()}
    changed = False

    for rec in incoming:
        if not isinstance(rec, dict):
            continue
        rid = str(rec.get("id") or "")
        if not rid:
            continue
        cur = records.get(rid)
        if cur is None:
            twin = by_content.get(content_key(rec))
            if twin is not None:
                # 老安装同一条记录 id 不同：保留已有 id，内容取更新的那份
                if int(rec.get("updatedAt") or 0) > int(twin.get("updatedAt") or 0):
                    merged = inherit_missing_dates(rec, twin)
                    merged["id"] = twin.get("id")
                    records[merged["id"]] = merged
                    by_content[content_key(merged)] = merged
                    if merged.get("deleted"):
                        delete_photo(merged.get("photo") or "")
                    changed = True
                continue
        if cur is None or int(rec.get("updatedAt") or 0) > int(cur.get("updatedAt") or 0):
            merged = inherit_missing_dates(rec, cur) if cur is not None else rec
            records[rid] = merged
            by_content[content_key(merged)] = merged
            changed = True
            if merged.get("deleted"):
                delete_photo(merged.get("photo") or "")

    devices = LIB.setdefault("devices", {})
    devices[device_id or "unknown"] = {
        "name": device_name or "未命名设备",
        "lastSync": now_ms(),
        "count": len([r for r in records.values() if not r.get("deleted")]),
    }

    if changed:
        LIB["records"] = list(records.values())
        LIB["version"] = max(now_ms(), int(LIB.get("version") or 0) + 1)
        LIB["updatedAt"] = now_ms()
        save_library()
    return changed


def lan_ips() -> list:
    """本机局域网 IPv4，真实物理网卡排在前面（虚拟机/回环网段靠后）。"""
    ips = set()
    try:
        hostname = socket.gethostname()
        for info in socket.getaddrinfo(hostname, None, socket.AF_INET):
            ips.add(info[4][0])
    except OSError:
        pass
    try:
        sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        sock.connect(("8.8.8.8", 80))
        ips.add(sock.getsockname()[0])
        sock.close()
    except OSError:
        pass

    def rank(ip: str) -> int:
        # VMware / Hyper-V / VirtualBox 常见网段排后面
        virtual_prefix = ("192.168.92.", "192.168.229.", "192.168.56.", "172.17.", "172.18.", "172.19.")
        if ip.startswith(virtual_prefix):
            return 2
        if ip.startswith("169.254."):
            return 3
        return 0

    return sorted((ip for ip in ips if not ip.startswith("127.")), key=lambda x: (rank(x), x))


def primary_ip() -> str:
    """给手机用的首选地址：优先真实网卡"""
    ips = lan_ips()
    return ips[0] if ips else "127.0.0.1"


INDEX_HTML = """<!doctype html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>我的钢笔 · 同步服务</title>
<style>
body{margin:0;background:#F6F4EF;color:#1E2A26;font-family:-apple-system,"Microsoft YaHei",sans-serif}
header{background:linear-gradient(135deg,#1E5546,#123A30);color:#fff;padding:22px 26px}
h1{margin:0;font-size:20px;letter-spacing:1px}
.sub{color:#b9cfc6;font-size:12px;margin-top:6px}
main{max-width:960px;margin:0 auto;padding:18px}
.card{background:#fff;border:1px solid #E9E6DE;border-radius:12px;padding:14px 16px;margin-bottom:12px;display:flex;gap:14px;align-items:center}
.thumb{width:64px;height:64px;border-radius:8px;object-fit:cover;background:#EFEBE1;flex:none}
.name{font-weight:600;font-size:15px}
.meta{font-size:12px;color:#6E7A74;margin-top:4px;line-height:1.7}
.badge{display:inline-block;background:#E8F1EC;color:#1B4D40;border-radius:999px;padding:2px 9px;font-size:11px;margin-left:6px}
.stat{font-size:13px;color:#6E7A74;margin-bottom:12px}
.empty{color:#A6ADA7;text-align:center;padding:40px 0}
</style></head><body>
<header><h1>我的钢笔 · 同步服务</h1><div class="sub" id="sub"></div></header>
<main><div class="stat" id="stat"></div><div id="list"></div><div id="inks"></div></main>
<script>
fetch('/api/version').then(r=>r.json()).then(v=>{
  document.getElementById('sub').textContent = '版本 ' + v.version + ' · 记录 ' + v.count + ' 支 · 墨水 ' + (v.inkCount||0) + ' 瓶 · 照片 ' + v.photos.length + ' 张';
  document.getElementById('stat').textContent = '最近同步：' + (v.updatedAt ? new Date(v.updatedAt).toLocaleString('zh-CN') : '暂无');
  return fetch('/api/library').then(r=>r.json());
}).then(lib=>{
  const list = document.getElementById('list');
  const inks = document.getElementById('inks');
  if(!lib.records.length){ list.innerHTML = '<div class="empty">服务器还没有数据，先在手机上点一次「同步」。</div>'; }
  else {
    list.innerHTML = lib.records.map(p=>`
    <div class="card">
      ${p.photo ? `<img class="thumb" src="/api/photo/${encodeURIComponent(p.photo)}" alt="">` : '<div class="thumb"></div>'}
      <div>
        <div class="name">${esc(p.brand)} ${esc(p.model)}<span class="badge">${esc(p.status||'使用中')}</span></div>
        <div class="meta">${esc(p.nib)} · ${esc(p.nibMat)}<br>${esc(inkName(p)||'未上墨')} ${esc(p.inkColor)} · ${esc(p.price)} · ${esc(p.date)}
        <br>最近修改 ${p.updatedAt ? new Date(p.updatedAt).toLocaleString('zh-CN') : '—'}</div>
      </div>
    </div>`).join('');
  }
  const inkList = lib.inks || [];
  if(inkList.length){
    inks.innerHTML = '<h2 style="font-size:16px;margin:22px 0 10px">墨水收藏（' + inkList.length + ' 瓶）</h2>' +
      inkList.map(k=>`
      <div class="card">
        ${k.photo ? `<img class="thumb" src="/api/photo/${encodeURIComponent(k.photo)}" alt="">` : '<div class="thumb"></div>'}
        <div>
          <div class="name">${esc(k.brand)} ${esc(k.model)}</div>
          <div class="meta">${esc(k.color)} · ${esc(capText(k.capacity))} · ${esc(k.price)} · ${esc(k.date)}</div>
        </div>
      </div>`).join('');
  }
});
function inkName(p){
  var parts = [p.inkBrand || '', p.inkModel || ''].filter(function(s){ return s; });
  return parts.length ? parts.join(' ') : (p.ink || '');
}
function capText(v){
  v = String(v == null ? '' : v).trim();
  if(!v) return '';
  return /ml$/i.test(v) ? v : v + 'ml';
}
function esc(s){ return String(s==null?'':s).replace(/[&<>"']/g, c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }
</script></body></html>
"""


class Handler(BaseHTTPRequestHandler):
    server_version = "PenSync/1.0"

    def log_message(self, fmt, *args):
        print("[%s] %s" % (time.strftime("%H:%M:%S"), fmt % args))

    # ---------- 工具 ----------
    def send_json(self, obj, code=200):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def read_body(self) -> bytes:
        length = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(length) if length > 0 else b""

    def safe_photo_path(self, name: str):
        name = unquote(name)
        if not name or "/" in name or "\\" in name or name.startswith("."):
            return None
        return os.path.join(PHOTO_DIR, name)

    # ---------- 路由 ----------
    def do_GET(self):
        path = self.path.split("?")[0]
        if path == "/" or path == "/index.html":
            body = INDEX_HTML.encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(body)))
            self.end_headers()
            self.wfile.write(body)
            return

        if path == "/api/info":
            with _lock:
                count = len(visible_records())
            self.send_json({
                "ok": True,
                "service": "mypens",
                "deviceId": device_id(),
                "deviceName": socket.gethostname(),
                "port": PORT,
                "count": count,
                "protocol": "pensync/1",
            })
            return

        if path == "/api/version":
            with _lock:
                self.send_json({
                    "version": LIB.get("version", 0),
                    "updatedAt": LIB.get("updatedAt", 0),
                    "count": len(visible_records()),
                    "inkCount": len(visible_inks()),
                    "photos": photo_names(),
                    "devices": LIB.get("devices", {}),
                })
            return

        if path == "/api/library":
            with _lock:
                self.send_json({
                    "version": LIB.get("version", 0),
                    "records": visible_records(),
                    "inks": visible_inks(),
                })
            return

        if path.startswith("/api/photo/"):
            target = self.safe_photo_path(path[len("/api/photo/"):])
            if not target or not os.path.isfile(target):
                self.send_json({"error": "photo not found"}, 404)
                return
            data = open(target, "rb").read()
            self.send_response(200)
            self.send_header("Content-Type", "image/jpeg")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)
            return

        self.send_json({"error": "not found"}, 404)

    def do_POST(self):
        path = self.path.split("?")[0]
        if path != "/api/sync":
            self.send_json({"error": "not found"}, 404)
            return
        try:
            body = json.loads(self.read_body().decode("utf-8"))
        except Exception:  # noqa: BLE001
            self.send_json({"error": "bad json"}, 400)
            return

        records = body.get("records") or []
        inks = body.get("inks")
        with _lock:
            changed = merge_records(
                records,
                str(body.get("deviceId") or ""),
                str(body.get("deviceName") or ""),
            )
            ink_changed = merge_inks(inks) if isinstance(inks, list) else False
            cleanup_photos()
            result = {
                "version": LIB.get("version", 0),
                "updatedAt": LIB.get("updatedAt", 0),
                "changed": changed,
                "inkChanged": ink_changed,
                "records": LIB["records"],
                "inks": LIB.get("inks", []),
                "photos": photo_names(),
                "count": len(visible_records()),
                "inkCount": len(visible_inks()),
            }
        self.send_json(result)

    def do_PUT(self):
        path = self.path.split("?")[0]
        if not path.startswith("/api/photo/"):
            self.send_json({"error": "not found"}, 404)
            return
        target = self.safe_photo_path(path[len("/api/photo/"):])
        if not target:
            self.send_json({"error": "bad name"}, 400)
            return
        data = self.read_body()
        if not data:
            self.send_json({"error": "empty body"}, 400)
            return
        with _lock:
            tmp = target + ".part"
            with open(tmp, "wb") as f:
                f.write(data)
            os.replace(tmp, target)
        self.send_json({"ok": True, "size": len(data)})


def discover_responder():
    """在同一局域网内广播自己的地址，手机 App 收到后自动填入，IP 变化也不用改。"""
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        sock.bind(("", DISCOVER_PORT))
    except OSError as exc:
        print("[警告] 自动发现端口 %d 绑定失败：%s" % (DISCOVER_PORT, exc))
        return
    print(" 自动发现：UDP %d 已开启" % DISCOVER_PORT)
    while True:
        try:
            data, addr = sock.recvfrom(512)
            if not data.startswith(b"PENSYNC_DISCOVER"):
                continue
            with _lock:
                count = len(visible_records())
            reply = "PENSYNC_SERVER %d %s %d %s" % (
                PORT, socket.gethostname(), count, device_id()
            )
            sock.sendto(reply.encode("utf-8"), addr)
        except Exception:
            continue


def main():
    print("=" * 52)
    print(" 我的钢笔 · 电脑端同步服务")
    print(" 数据目录：", DATA_DIR)
    print(" 记录数量：", len(visible_records()), " 已连接设备：", len(LIB.get("devices", {})))
    print("-" * 52)
    for ip in lan_ips():
        print(" 手机填： http://%s:%d" % (ip, PORT))
    print(" 本机查看： http://127.0.0.1:%d" % PORT)
    print(" 设备 ID：", device_id())

    # BLE 广播：跨网段发现用，失败不影响 HTTP 同步
    try:
        from ble_announcer import BleAnnouncer
        announcer = BleAnnouncer(device_id(), PORT, primary_ip)
        if announcer.start():
            print(" BLE 广播：已启动（手机跨网段也能找到）")
        else:
            print(" BLE 广播：%s（仅同网段可用）" % announcer.status())
    except Exception as exc:  # noqa: BLE001
        print(" BLE 广播：不可用（%s）" % exc)

    print(" 保持本窗口开启；按 Ctrl+C 停止服务。")
    print("=" * 52)

    threading.Thread(target=discover_responder, daemon=True).start()
    httpd = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    try:
        httpd.serve_forever()
    except KeyboardInterrupt:
        print("\n服务已停止")
    finally:
        httpd.server_close()


if __name__ == "__main__":
    main()
