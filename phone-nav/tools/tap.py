import re, subprocess, sys, time
ADB = r"D:/android-sdk/platform-tools/adb.exe"; SER = "1a890421"
def dump():
    subprocess.run([ADB, "-s", SER, "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    subprocess.run([ADB, "-s", SER, "pull", "/sdcard/ui.xml", "D:/work_file/android-projects/phone-nav/ui.xml"], capture_output=True)
    return open("D:/work_file/android-projects/phone-nav/ui.xml", encoding="utf-8").read()
def center(x, text):
    for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', x):
        t = m.group(1)
        if (t == text) or text.endswith("…") and text[:-1] in t:
            l, tp, r, b = map(int, m.groups()[1:]); return (l + r) // 2, (tp + b) // 2
    return None
def tap(xy): subprocess.run([ADB, "-s", SER, "shell", "input", "tap", str(xy[0]), str(xy[1])]); time.sleep(0.8)
for arg in sys.argv[1:]:
    text, _, wait = arg.partition("@"); w = float(wait) if wait else 3
    x = dump(); xy = center(x, text)
    print(arg, "->", xy)
    if xy: tap(xy); time.sleep(w)
