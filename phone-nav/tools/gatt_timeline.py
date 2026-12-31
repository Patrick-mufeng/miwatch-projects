"""Summarise BtGatt.GattService logcat lines per 100 ms bucket: writes, completions, congestion.

Usage: python -I gatt_timeline.py <logcat-file> [HH:MM:SS-from] [HH:MM:SS-to]
"""
import re, sys
from collections import OrderedDict

path = sys.argv[1]
lo = sys.argv[2] if len(sys.argv) > 2 else "00:00:00"
hi = sys.argv[3] if len(sys.argv) > 3 else "23:59:59"
line_re = re.compile(r"^\d\d-\d\d (\d\d):(\d\d):(\d\d)\.(\d\d\d) [VDIWE]/BtGatt\.GattService.*?: (.*)$")

buckets = OrderedDict()  # ms bucket -> dict
def bucket(t):
    b = int(t // 100)
    return buckets.setdefault(b, {"w": 0, "len": 0, "ok": 0, "bad": 0, "cong": "", "other": ""})

with open(path, encoding="utf-8", errors="replace") as f:
    for line in f:
        m = line_re.match(line)
        if not m:
            continue
        h, mi, s, ms = m.group(1), m.group(2), m.group(3), m.group(4)
        if not (lo <= f"{h}:{mi}:{s}" <= hi):
            continue
        t = (int(h) * 3600 + int(mi) * 60 + int(s)) * 1000 + int(ms)
        msg = m.group(5)
        b = bucket(t)
        if msg.startswith("writeCharacteristic() - address"):
            b["w"] += 1
        elif msg.startswith("onWriteCharacteristic() - address"):
            if "status=0," in msg:
                b["ok"] += 1
                mm = re.search(r"length=(\d+)", msg)
                if mm:
                    b["len"] += int(mm.group(1))
            else:
                b["bad"] += 1
                b["other"] += " " + msg.split("status=")[1][:3]
        elif msg.startswith("onClientCongestion"):
            b["cong"] += "C" if "true" in msg else "c"
        elif msg.startswith("onNotify"):
            b["other"] += " N"

for b, d in buckets.items():
    if d["w"] == 0 and d["ok"] == 0 and not d["cong"] and not d["other"]:
        continue
    t = b * 100
    print(f"{t//3600000:02d}:{t//60000%60:02d}:{t//1000%60:02d}.{t//100%10}  writes={d['w']:3d} done={d['ok']:3d} bytes={d['len']:6d} fail={d['bad']:2d} {d['cong']:2s}{d['other']}")
