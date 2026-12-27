import argparse
import ipaddress
import json
import os
import re
import socket
import sys
import time
import urllib.request

import psutil

UDP_PORT = 47800
INTERVAL_SEC = 2.0
LHM_URL = "http://localhost:8085/data.json"
LHM_TIMEOUT_SEC = 1.0
MAX_PACKET_BYTES = 256
NUM_RE = re.compile(r"(-?\d+(?:[.,]\d+)?)")


def safe_log(msg: str) -> None:
    if sys.stdout is None:
        return
    try:
        sys.stdout.write(msg + "\n")
        sys.stdout.flush()
    except Exception:
        pass


def get_broadcast_addresses() -> list[str]:
    targets: list[str] = []
    seen: set[str] = set()
    try:
        stats = psutil.net_if_stats()
        addrs = psutil.net_if_addrs()
    except Exception:
        return targets

    for if_name, snics in addrs.items():
        st = stats.get(if_name)
        if st is not None and not st.isup:
            continue
        for snic in snics:
            if snic.family != socket.AF_INET or not snic.address or not snic.netmask:
                continue
            try:
                iface = ipaddress.IPv4Interface(f"{snic.address}/{snic.netmask}")
            except Exception:
                continue
            if iface.ip.is_loopback or iface.ip.is_link_local:
                continue
            bcast = str(iface.network.broadcast_address)
            if bcast not in seen:
                seen.add(bcast)
                targets.append(bcast)
    return targets


def parse_lhm_number(raw: object) -> float | None:
    if not isinstance(raw, str):
        return None
    m = NUM_RE.search(raw)
    if not m:
        return None
    try:
        val = float(m.group(1).replace(",", "."))
        if val != val:  # NaN
            return None
        return round(val, 1)
    except ValueError:
        return None


def _walk_lhm(node: dict, hw_kind: str, out: dict) -> None:
    text = str(node.get("Text") or "")
    text_l = text.lower()
    img = str(node.get("ImageURL") or "").lower()
    sensor_type = str(node.get("Type") or "").lower()
    val_str = node.get("Value")

    cur_hw = hw_kind
    if "cpu" in img or "intel" in text_l or "amd" in text_l or "ryzen" in text_l:
        if not cur_hw:
            cur_hw = "cpu"
    elif "nvidia" in img or "ati" in img or "gpu" in img or "nvidia" in text_l or "radeon" in text_l or "geforce" in text_l or "intel arc" in text_l:
        cur_hw = "gpu"

    is_temp = sensor_type == "temperature" or (isinstance(val_str, str) and ("°c" in val_str.lower() or " c" in val_str.lower()))
    is_load = sensor_type == "load" or (isinstance(val_str, str) and "%" in val_str)

    if is_temp and "tjmax" not in text_l and "distance" not in text_l:
        num = parse_lhm_number(val_str)
        if num is not None and -20.0 <= num <= 150.0:
            if cur_hw == "cpu" or "cpu" in text_l or "tctl" in text_l or "package" in text_l:
                if "package" in text_l or "tctl" in text_l or "core average" in text_l:
                    out.setdefault("cpu_temp_prio", num)
                else:
                    out.setdefault("cpu_temp_fb", num)
            elif cur_hw == "gpu" or "gpu" in text_l:
                if "core" in text_l:
                    out.setdefault("gpu_temp_prio", num)
                elif "hot spot" not in text_l and "memory" not in text_l:
                    out.setdefault("gpu_temp_fb", num)

    elif is_load:
        num = parse_lhm_number(val_str)
        if num is not None and 0.0 <= num <= 100.0:
            if cur_hw == "gpu" or "gpu" in text_l:
                if "gpu core" in text_l or text_l == "core":
                    out.setdefault("gpu_load_prio", num)
                elif "d3d 3d" in text_l:
                    out.setdefault("gpu_load_fb", num)

    children = node.get("Children")
    if isinstance(children, list):
        for child in children:
            if isinstance(child, dict):
                _walk_lhm(child, cur_hw, out)


def query_lhm(url: str = LHM_URL, timeout: float = LHM_TIMEOUT_SEC) -> tuple[float | None, float | None, float | None]:
    try:
        req = urllib.request.Request(url, headers={"Accept": "application/json"})
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            data = json.loads(resp.read().decode("utf-8", errors="replace"))
    except Exception:
        return None, None, None

    if not isinstance(data, dict):
        return None, None, None

    found: dict = {}
    _walk_lhm(data, "", found)
    cpu_temp = found.get("cpu_temp_prio", found.get("cpu_temp_fb"))
    gpu_load = found.get("gpu_load_prio", found.get("gpu_load_fb"))
    gpu_temp = found.get("gpu_temp_prio", found.get("gpu_temp_fb"))
    return cpu_temp, gpu_load, gpu_temp


def build_payload(cpu_interval: float | None = None) -> bytes:
    cpu = round(float(psutil.cpu_percent(interval=cpu_interval)), 1)
    ram = round(float(psutil.virtual_memory().percent), 1)
    cpu_temp, gpu_load, gpu_temp = query_lhm()
    obj = {
        "cpu": cpu,
        "cpu_temp": cpu_temp,
        "ram": ram,
        "gpu": gpu_load,
        "gpu_temp": gpu_temp,
    }
    raw = json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    if len(raw) > MAX_PACKET_BYTES:
        obj = {"cpu": cpu, "cpu_temp": None, "ram": ram, "gpu": None, "gpu_temp": None}
        raw = json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    return raw


def create_broadcast_socket() -> socket.socket:
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    sock.settimeout(1.0)
    return sock


def main() -> int:
    parser = argparse.ArgumentParser(description="HearthOS PC Stats UDP broadcaster")
    parser.add_argument("--once", action="store_true", help="Send one packet and exit")
    args = parser.parse_args()

    if args.once:
        payload = build_payload(cpu_interval=0.2)
        targets = get_broadcast_addresses()
        sock = None
        try:
            sock = create_broadcast_socket()
            for bcast in targets:
                try:
                    sock.sendto(payload, (bcast, UDP_PORT))
                except Exception as e:
                    safe_log(f"send error ({bcast}): {e}")
        finally:
            if sock is not None:
                try:
                    sock.close()
                except Exception:
                    pass
        safe_log(f"payload ({len(payload)}B): {payload.decode('utf-8')}")
        safe_log(f"broadcasts: {targets}")
        return 0

    # Prime psutil CPU counter
    try:
        psutil.cpu_percent(interval=None)
    except Exception:
        pass

    sock = None
    while True:
        loop_start = time.monotonic()
        try:
            if sock is None:
                sock = create_broadcast_socket()
            payload = build_payload(cpu_interval=None)
            for bcast in get_broadcast_addresses():
                try:
                    sock.sendto(payload, (bcast, UDP_PORT))
                except OSError:
                    try:
                        sock.close()
                    except Exception:
                        pass
                    sock = None
                    break
        except Exception:
            if sock is not None:
                try:
                    sock.close()
                except Exception:
                    pass
                sock = None

        elapsed = time.monotonic() - loop_start
        sleep_for = max(0.2, INTERVAL_SEC - elapsed)
        time.sleep(sleep_for)


if __name__ == "__main__":
    raise SystemExit(main())
