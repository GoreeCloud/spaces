"""Hosted disposable-emulator smoke only; never run on personal devices."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

SERIAL = "emulator-5554"
PKG = "com.goreecloud.spaces"
ADMIN = PKG + "/.SpacesAdmin"
ACTIVITY = PKG + "/.MainActivity"

def adb(*args):
    return subprocess.check_output(["adb", "-s", SERIAL, *args], text=True, timeout=45).strip()

def wait_text(expected, timeout=70):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/spaces-qa.xml")
            tree = ET.fromstring(adb("shell", "cat", "/sdcard/spaces-qa.xml"))
            texts = [n.get("text", "") for n in tree.iter("node")]
            if any(expected in text for text in texts):
                print("Verified UI:", expected, flush=True)
                return
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    raise AssertionError("Expected UI not observed: " + expected)

def main():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("SPACES_DISPOSABLE_QA") != "yes":
        raise SystemExit("Hosted disposable QA opt-in required")
    assert adb("get-state") == "device"
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert adb("shell", "getprop", "sys.boot_completed") == "1"
    assert re.findall(r"UserInfo\{(\d+):", adb("shell", "pm", "list", "users")) == ["0"]
    adb("install", "app/build/outputs/apk/debug/app-debug.apk")
    adb("shell", "input", "keyevent", "82")
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Personal environment")
    wait_text("Set up work profile")
    wait_text("Export an app APK")
    # Shell-created fixture tests profile-owner boundaries, not consent-based provisioning.
    result = adb("shell", "pm", "create-user", "--profileOf", "0", "--managed", "SpacesQA")
    match = re.fullmatch(r"Success: created user id (\d+)", result)
    assert match, "Managed fixture not created"
    user = match.group(1)
    assert int(user) > 0
    adb("shell", "cmd", "package", "install-existing", "--user", user, PKG)
    result = adb("shell", "dpm", "set-profile-owner", "--user", user, ADMIN)
    assert "Success" in result, "Fixture owner not assigned"
    adb("shell", "am", "start-user", "-w", user)
    adb("shell", "am", "force-stop", "--user", "0", PKG)
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Setup unavailable")
    adb("shell", "am", "start", "-W", "--user", user, "-n", ACTIVITY)
    wait_text("Spaces is the profile owner")
    wait_text("Choose APK")
    print("Hosted profile-owner fixture smoke passed; actual provisioning and APK transfer not tested.", flush=True)

if __name__ == "__main__":
    main()
