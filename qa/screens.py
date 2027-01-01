"""Read only the QA app UI. Stop before any input outside that package."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.medkeep.app.review"

def adb(*args):
    return subprocess.check_output(["adb", *map(str, args)], timeout=40).decode()

def guard():
    focus = adb("shell", "dumpsys window | grep mCurrentFocus")
    if "Pop-up window" in focus:
        resumed = adb("shell", "dumpsys activity activities | grep topResumedActivity")
        if PACKAGE + "/" in resumed:
            return
    if PACKAGE + "/" not in focus:
        raise RuntimeError("QA app lost focus. Stopping.")

def screen():
    time.sleep(1)
    guard()
    raw = adb("exec-out", "uiautomator", "dump", "/dev/tty")
    nodes = ET.fromstring(raw[:raw.index("</hierarchy>") + 12])
    guard()
    if not any(n.get("package") == PACKAGE for n in nodes.iter("node")):
        raise RuntimeError("Unexpected popup owner")
    return {n.get("text") or n.get("content-desc"): list(map(int, re.findall(r"\d+", n.get("bounds"))))
            for n in nodes.iter("node") if n.get("package") == PACKAGE and (n.get("text") or n.get("content-desc"))}

def tap(label):
    global ui
    x, y, r, b = ui[label]
    guard()
    adb("shell", "input", "tap", (x+r)//2, (y+b)//2)
    ui = screen()

def check(name, passed):
    print(name, "PASS" if passed else "FAIL", flush=True)
    if not passed:
        failures.append(name)

failures = []
adb("shell", "am", "start", "-W", "-n", PACKAGE + "/com.medkeep.app.MainActivity")
time.sleep(2)
ui = screen()
tap("Today")
if "QA Alpha" in ui:
    tap("QA Alpha")
check("no_offline_banner", not any("Offline-Only Mode" in k for k in ui))
check("navigation", all(k in ui for k in ["Today","Meds","Records","Emergency"]))
tap("Meds")
check("inventory", any("Search medicine" in k for k in ui))
print("Active chips", [k for k in ui if k.startswith("Active")], flush=True)
check("active_count", "Active (1)" in ui)
tap("Active (1)")
check("actions_hidden", "Complete course" not in ui and "Stop & archive" not in ui)
tap("More options for QA Daily")
tap("Stop & archive")
tap("Stop & archive")
check("archived", "Active (0)" in ui and "Archived (1)" in ui)
tap("Archived (1)")
tap("More options for QA Daily")
tap("Restore")
tap("Restore")
check("restored", "Active (1)" in ui and "Archived (0)" in ui)
tap("List (4)")
tap("Medicine history")
check("history_notice", any("Previously recorded medicines" in k for k in ui))
tap("Close")
tap("Add medicine")
check("entry", "Add Medicine" in ui and any("Medicine Name" in k for k in ui))
tap(next(k for k in ui if "Medicine Name" in k))
guard()
adb("shell","input","text","metformn")
time.sleep(1)
ui = screen()
check("catalog_with_backup_off", any("metformin" in k.lower() and "openFDA" in k for k in ui))
guard()
adb("shell","input","keyevent","BACK")
ui = screen()
if "Cancel" in ui:
    tap("Cancel")
tap("Records")
check("prescriptions", any("QA Doctor" in k for k in ui))
for tab, phrase in [("Lab Reports","QA Lab"), ("Vaccines","QA Vaccine"), ("BP","Log BP"), ("Reports","Scheduled")]:
    if tab not in ui or ui[tab][2] - ui[tab][0] < 38:
        x,y,r,b = next(ui[k] for k in ["Vaccines","Lab Reports","Prescriptions","BP"] if k in ui)
        guard()
        adb("shell","input","swipe", int(max(v[2] for v in ui.values()) * .85),(y+b)//2, 30,(y+b)//2,350)
        ui = screen()
    tap(tab)
    check(tab, any(phrase in k for k in ui))
tap("Emergency")
check("emergency", "Doctor Visit PDF" in ui and "Share Summary" in ui)
tap("Today")
tap("Settings")
check("settings", "Cloud backup & sync" in ui and any("Backup is off" in k for k in ui))
guard()
adb("shell","input","keyevent","BACK")
raise SystemExit(bool(failures))
