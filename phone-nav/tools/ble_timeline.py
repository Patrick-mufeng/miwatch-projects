"""BLE event timeline from a full phone logcat dump (see tools/gatt_timeline.py for write stats).

Usage: python -I ble_timeline.py <logcat-file> [HH:MM:SS-from] [HH:MM:SS-to]
Prints connection parameter requests/results, congestion, incoming notifications and block stats.
"""
import re, sys

path = sys.argv[1]
lo = sys.argv[2] if len(sys.argv) > 2 else "00:00:00"
hi = sys.argv[3] if len(sys.argv) > 3 else "23:59:59"

pats = [
    (re.compile(r"MotoNavBLE.*?: conn params interval=(\S+)ms latency=(\d+) timeout=(\d+)ms status=(\d+)"), "PARAM"),
    (re.compile(r"updateConnectionPriority\(\) - address=\S+ params=(\d+) interval=(\S+) timeout=(\d+)"), "PRIORITY"),
    (re.compile(r"onClientCongestion\(\) - connId=(\d+), congested=(\w+)"), "CONG"),
    (re.compile(r"onNotify\(\) - address=\S+, handle=(\d+), length=(\d+)"), "NOTIFY"),
    (re.compile(r"MotoNavBleStats: (TX #\d+ mode=\S+ wire=\d+B|ACK #\d+ del=\d+ms wire=\d+B tp=\S+)"), "STATS"),
    (re.compile(r"MotoNavBLE.*?: (connection status=\d+ state=\d+|channel ready.*|authenticated|congested x\d+|retry.*)"), "APP"),
]
ts_re = re.compile(r"^\d\d-\d\d (\d\d:\d\d:\d\d\.\d{3})")

def fmt(kind, m):
    if kind == "PARAM":
        return f"PARAM  interval={m.group(1)}ms latency={m.group(2)} status={m.group(4)}"
    if kind == "PRIORITY":
        return f"PRIORITY app->stack params={m.group(1)} interval={m.group(2)}"
    if kind == "CONG":
        return f"CONGESTED={m.group(2)}" if m.group(2) == "true" else "congestion cleared"
    if kind == "NOTIFY":
        return f"notify from watch len={m.group(2)}"
    if kind == "STATS":
        return "STATS " + m.group(1)
    return "APP " + m.group(1)

with open(path, encoding="utf-8", errors="replace") as f:
    for line in f:
        m = ts_re.match(line)
        if not m:
            continue
        t = m.group(1)
        if not (lo <= t[:8] <= hi):
            continue
        for rx, kind in pats:
            mm = rx.search(line)
            if mm:
                print(t, fmt(kind, mm))
                break
