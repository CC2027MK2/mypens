"""BLE 广播：让手机跨网段也能找到这台电脑的同步服务。

NFC 标签只负责把设备 ID 交给手机；真正让手机知道「电脑现在在哪个 IP」的，
是这条 BLE 广播。手机扫到后取出 IP + 端口，再用 HTTP 同步。

载荷（ManufacturerData，Company ID 0xFFFE）：
  0-1   magic b"PN"
  2-17  设备 ID，16 个 ASCII 字符
  18-21 IPv4（4 字节）
  22-23 端口（大端）
共 24 字节（含 Company ID 为 26 字节），在 BLE 广播 31 字节上限内。
手机端用广播接收时刻判断新鲜度，不需要时间戳字段。

注意：publisher 只在 IP 变化或异常时重建。之前每 20 秒 stop/start 一次，
重建的空档会让手机的扫描窗口刚好落空，实测很难被扫到。
"""
import socket
import struct
import threading
import time

COMPANY_ID = 0xFFFE
DEVICE_ID_LEN = 16
REFRESH_SEC = 20

# BLE 广播包上限 31 字节：AD 长度 1 + AD 类型 1 + Company ID 2 + 数据
MAX_PAYLOAD = 27


def _ipv4_bytes(ip: str) -> bytes:
    try:
        return socket.inet_aton(ip)
    except OSError:
        return b"\x00\x00\x00\x00"


def build_payload(device_id: str, ip: str, port: int) -> bytes:
    """组装 ManufacturerData 主体（不含 Company ID），固定 24 字节"""
    did = (device_id or "").lower()[:DEVICE_ID_LEN].ljust(DEVICE_ID_LEN, "0")
    payload = (
        b"PN"
        + did.encode("ascii")
        + _ipv4_bytes(ip)
        + struct.pack(">H", port & 0xFFFF)
    )
    if len(payload) > MAX_PAYLOAD:
        raise ValueError("BLE 载荷 %d 字节超过上限 %d" % (len(payload), MAX_PAYLOAD))
    return payload


class BleAnnouncer:
    """用 WinRT 广播；环境不支持时静默降级，不影响 HTTP 同步。"""

    def __init__(self, device_id: str, port: int, get_ip):
        self.device_id = device_id
        self.port = port
        self.get_ip = get_ip
        self._running = False
        self._thread = None
        self.last_error = ""
        self.available = False

    def start(self) -> bool:
        try:
            from winrt.windows.devices.bluetooth.advertisement import (  # noqa: F401
                BluetoothLEAdvertisementPublisher,
            )
            self.available = True
        except Exception as exc:  # noqa: BLE001
            self.last_error = "蓝牙组件不可用：%s" % exc
            return False
        self._running = True
        self._thread = threading.Thread(target=self._loop, daemon=True)
        self._thread.start()
        return True

    def _loop(self):
        from winrt.windows.devices.bluetooth.advertisement import (
            BluetoothLEAdvertisementPublisher,
            BluetoothLEManufacturerData,
        )
        from winrt.windows.storage.streams import DataWriter

        publisher = None
        current_ip = None

        while self._running:
            try:
                ip = self.get_ip()
                # IP 变了才重建：反复 stop/start 会让广播出现空档，手机可能刚好扫不到
                if publisher is not None and ip != current_ip:
                    try:
                        publisher.stop()
                    except Exception:  # noqa: BLE001
                        pass
                    publisher = None

                if publisher is None:
                    payload = build_payload(self.device_id, ip, self.port)
                    publisher = BluetoothLEAdvertisementPublisher()
                    item = BluetoothLEManufacturerData()
                    item.company_id = COMPANY_ID
                    writer = DataWriter()
                    writer.write_bytes(payload)
                    item.data = writer.detach_buffer()
                    publisher.advertisement.manufacturer_data.append(item)
                    publisher.start()
                    current_ip = ip

                # status: 0=Created 1=Waiting 2=Started 3=Stopped
                st = publisher.status
                if st == 2:
                    self.last_error = ""
                elif st == 3:
                    self.last_error = "广播已停止，准备重建"
                    publisher = None
                else:
                    self.last_error = "广播等待中（status=%d）" % st

                time.sleep(REFRESH_SEC)
            except Exception as exc:  # noqa: BLE001
                self.last_error = str(exc)
                if publisher is not None:
                    try:
                        publisher.stop()
                    except Exception:  # noqa: BLE001
                        pass
                publisher = None
                time.sleep(10)

        if publisher is not None:
            try:
                publisher.stop()
            except Exception:  # noqa: BLE001
                pass

    def stop(self):
        self._running = False

    def status(self) -> str:
        if not self.available:
            return "不可用"
        if not self._running:
            return "未启动"
        if self.last_error:
            return "异常：" + self.last_error
        return "广播中 %s:%d" % (self.get_ip(), self.port)