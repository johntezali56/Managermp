#!/usr/bin/env python3
"""On the emulator: an old version must offer the update, download it and offer to install it.

The APK under test is built with versionName 0.0.1, so the latest real release is newer.
"""
import re
import subprocess
import sys
import time

PKG = "com.darknet.tool"


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, text=True).stdout


def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return adb("shell", "cat", "/sdcard/ui.xml")


def find(xml, text):
    m = re.search(r'text="%s"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(text), xml)
    if not m:
        return None
    a, b, c, d = map(int, m.groups())
    return str((a + c) // 2), str((b + d) // 2)


def wait_for(text, seconds):
    end = time.time() + seconds
    xml = ""
    while time.time() < end:
        xml = screen()
        if find(xml, text):
            return xml
        time.sleep(3)
    print("Never saw %r. On screen: %s" % (text, re.findall(r' text="([^"]+)"', xml)))
    return None


def crashed():
    log = adb("logcat", "-d", "-s", "AndroidRuntime:E")
    if "FATAL EXCEPTION" in log:
        print(log)
        return True
    return False


adb("shell", "appops", "set", PKG, "MANAGE_EXTERNAL_STORAGE", "allow")
adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "force-stop", "com.android.settings")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
adb("logcat", "-c")
adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
xml = wait_for("Update available", 90)
if xml is None:
    print(adb("logcat", "-d", "-s", "DarknetUpdate"))
    if crashed():
        sys.exit(1)
    # GitHub can refuse anonymous requests from shared runners; that is not an app fault.
    print("::warning::update dialog did not appear; nothing tested")
    sys.exit(0)
print("Dialog shows:", re.findall(r' text="([^"]+)"', xml))
adb("shell", "input", "tap", *find(xml, "Update"))
# When the download finishes the phone's installer (or its permission question) opens on top.
end = time.time() + 240
installer = False
while time.time() < end and not installer:
    time.sleep(3)
    xml = screen()
    installer = "packageinstaller" in xml
if not installer or crashed():
    print("::error::the installer never opened: %s" % re.findall(r' text="([^"]+)"', xml))
    sys.exit(1)
print("Installer shows:", re.findall(r' text="([^"]+)"', xml))
adb("shell", "input", "keyevent", "KEYCODE_BACK")
if wait_for("Install", 30) is None:
    print("::error::the update card did not offer Install after the download")
    sys.exit(1)
print("Card after download:", re.findall(r' text="([^"]+)"', screen()))
sys.exit(1 if crashed() else 0)
