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
FIXTURE = PKG + ".qa"
COUNTER = FIXTURE + "/.CounterActivity"

def adb(*args):
    return subprocess.check_output(["adb", "-s", SERIAL, *args], text=True, timeout=45).strip()

def dump_nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/spaces-qa.xml")
    return list(ET.fromstring(adb("shell", "cat", "/sdcard/spaces-qa.xml")).iter("node"))

def click_text(expected, timeout=40):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        try:
            matches = [n for n in dump_nodes() if n.get("text", "").casefold() == expected.casefold()]
            if len(matches) == 1:
                points = [int(x) for x in re.findall(r"\d+", matches[0].get("bounds", ""))]
                if len(points) == 4 and points[0] < points[2] and points[1] < points[3]:
                    adb("shell", "input", "tap", str((points[0]+points[2])//2), str((points[1]+points[3])//2))
                    return
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    raise AssertionError("Unique clickable text not observed: " + expected)

def start(user, activity):
    adb("shell", "am", "force-stop", "--user", user, activity.split("/")[0])
    adb("shell", "am", "start", "-W", "--user", user, "-n", activity)

def wait_out_system_ui(nodes):
    """A slow emulator can stall after a restart. Only System UI is excused, never Spaces."""
    if not any(n.get("text") == "System UI isn't responding" for n in nodes):
        return
    waits = [n for n in nodes if n.get("text") == "Wait"]
    if len(waits) == 1:
        points = [int(x) for x in re.findall(r"\d+", waits[0].get("bounds", ""))]
        adb("shell", "input", "tap", str((points[0]+points[2])//2), str((points[1]+points[3])//2))
        print("Emulator: waited for a stalled System UI", flush=True)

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
            wait_out_system_ui(list(tree.iter("node")))
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    raise AssertionError("Expected UI not observed: " + expected)

def save_screen(name):
    """Keeps a picture of the disposable emulator, which holds only synthetic apps."""
    folder = os.path.join(os.environ["RUNNER_TEMP"], "spaces-screens")
    os.makedirs(folder, exist_ok=True)
    with open(os.path.join(folder, name + ".png"), "wb") as out:
        subprocess.run(["adb", "-s", SERIAL, "exec-out", "screencap", "-p"], stdout=out, timeout=45, check=True)

def save_light_and_dark(name, expected):
    """The same screen in both appearances. Leaves the emulator in light."""
    save_screen(name + "-light")
    adb("shell", "cmd", "uimode", "night", "yes")
    try:
        time.sleep(3)
        wait_text(expected)
        save_screen(name + "-dark")
    finally:
        adb("shell", "cmd", "uimode", "night", "no")
    time.sleep(3)
    wait_text(expected)

def light_navigation_requested():
    """Whether the focused window asks Android for dark navigation buttons, as a light page needs."""
    focus = re.search(r"mCurrentFocus=Window\{(\w+)", adb("shell", "dumpsys", "window")).group(1)
    blocks = re.split(r"(?=^  Window #\d+ )", adb("shell", "dumpsys", "window", "windows"), flags=re.M)
    own = next(b for b in blocks if "Window{" + focus in b.split("\n", 1)[0])
    return "LIGHT_NAVIGATION_BARS" in own

def check_navigation_buttons():
    """Spaces must ask for buttons that suit its page. Android's own Settings is photographed for comparison."""
    assert light_navigation_requested(), "Light page did not ask for dark navigation buttons"
    adb("shell", "am", "start", "-W", "--user", "0", "-a", "android.settings.SETTINGS")
    time.sleep(4)
    print("Settings asks for dark navigation buttons:", light_navigation_requested(), flush=True)
    save_screen("settings-light")
    adb("shell", "am", "force-stop", "--user", "0", "com.android.settings")
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Export an app APK")

def show_app_drawer():
    """Android's own launcher must list Spaces with its icon."""
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(2)
    adb("shell", "input", "swipe", "540", "1500", "540", "300", "250")
    wait_text("Spaces")
    save_screen("app-drawer")

def overlay_visible():
    """Whether Android shows the fixture's overlay, or None when it does not exist."""
    blocks = re.split(r"(?=^  Window #\d+ )", adb("shell", "dumpsys", "window", "windows"), flags=re.M)
    own = [b for b in blocks if "SpacesQaOverlay" in b.split("\n", 1)[0]]
    if len(own) != 1:
        return None
    return re.search(r"isVisible=(\w+)", own[0]).group(1) == "true"

def wait_overlay(expected, what, timeout=30):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        if overlay_visible() is expected:
            print("Verified:", what, flush=True)
            return
        time.sleep(1)
    raise AssertionError("Not observed: " + what + ", last state " + repr(overlay_visible()))

def check_overlay_hidden():
    """Another app must not be able to draw over Spaces. The home screen is the control."""
    adb("shell", "input", "keyevent", "HOME")
    adb("shell", "appops", "set", "--user", "0", FIXTURE, "SYSTEM_ALERT_WINDOW", "allow")
    adb("shell", "am", "start", "-W", "--user", "0", "-n", FIXTURE + "/.OverlayActivity")
    adb("shell", "input", "keyevent", "HOME")
    wait_overlay(True, "the test overlay shows over the home screen")
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Personal environment")
    wait_overlay(False, "Spaces hides the overlay")
    adb("shell", "input", "keyevent", "HOME")
    wait_overlay(True, "the overlay is back after leaving Spaces")
    adb("shell", "am", "force-stop", "--user", "0", FIXTURE)
    adb("shell", "appops", "set", "--user", "0", FIXTURE, "SYSTEM_ALERT_WINDOW", "default")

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
    save_light_and_dark("personal", "Export an app APK")
    check_navigation_buttons()
    adb("install", "qa-fixture/build/outputs/apk/debug/qa-fixture-debug.apk")
    start("0", COUNTER)
    wait_text("QA counter: 0")
    click_text("Increment")
    wait_text("QA counter: 1")
    # Shell-created fixture tests profile-owner boundaries, not consent-based provisioning.
    result = adb("shell", "pm", "create-user", "--profileOf", "0", "--managed", "SpacesQA")
    match = re.fullmatch(r"Success: created user id (\d+)", result)
    assert match, "Managed fixture not created"
    user = match.group(1)
    assert int(user) > 0
    # A profile that Spaces is not part of must block setup.
    start("0", ACTIVITY)
    wait_text("Setup unavailable")
    adb("shell", "cmd", "package", "install-existing", "--user", user, PKG)
    result = adb("shell", "dpm", "set-profile-owner", "--user", user, ADMIN)
    assert "Success" in result, "Fixture owner not assigned"
    adb("shell", "am", "start-user", "-w", user)
    adb("shell", "am", "force-stop", "--user", "0", PKG)
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Spaces is also in your work profile")
    assert not any(n.get("text") == "Set up work profile" for n in dump_nodes()), "Setup offered twice"
    adb("shell", "am", "start", "-W", "--user", user, "-n", ACTIVITY)
    wait_text("Spaces is the profile owner")
    wait_text("Choose APK")
    adb("shell", "cmd", "package", "install-existing", "--user", user, FIXTURE)
    start(user, COUNTER)
    wait_text("QA counter: 0")
    click_text("Increment")
    wait_text("QA counter: 1")
    click_text("Increment")
    wait_text("QA counter: 2")
    start(user, ACTIVITY)
    wait_text("Spaces QA Fixture")
    click_text("Freeze")
    wait_text("Freeze Spaces QA Fixture?")
    save_screen("freeze-light")
    click_text("Confirm")
    wait_text("Suspended")
    wait_text("Android confirmed the requested operation.")
    start("0", COUNTER)
    wait_text("QA counter: 1")
    start(user, ACTIVITY)
    wait_text("Suspended")
    click_text("Thaw")
    wait_text("Thaw Spaces QA Fixture?")
    click_text("Confirm")
    wait_text("Android confirmed the requested operation.")
    wait_text("Available")
    save_light_and_dark("work", "Spaces QA Fixture")
    start(user, COUNTER)
    wait_text("QA counter: 2")
    print("Verified separate counters and owned-work freeze/thaw with data retained.", flush=True)
    show_app_drawer()
    check_overlay_hidden()
    # Temporary permission applies only to this disposable work-profile fixture.
    test_apk = "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
    adb("install", "--user", user, "-t", test_apk)
    adb("shell", "appops", "set", "--user", user, PKG, "REQUEST_INSTALL_PACKAGES", "allow")
    try:
        report = subprocess.check_output(["adb", "-s", SERIAL, "shell", "am", "instrument", "--user", user,
            "-w", "-e", "disposable", "yes", PKG + ".test/com.goreecloud.spaces.ImportQaRunner"],
            text=True, timeout=120)
        print(report, flush=True)
        if "SPACES_IMPORT_QA_PASS" not in report or "SPACES_IMPORT_QA_FAIL" in report:
            # Collect only the synthetic emulator crash buffer, not device/user data.
            print(adb("logcat", "-b", "crash", "-d", "-t", "100"), flush=True)
            raise AssertionError("Import instrumentation did not pass")
    finally:
        adb("shell", "appops", "set", "--user", user, PKG, "REQUEST_INSTALL_PACKAGES", "default")
    print("Reviewed APK import fixture verified; actual installation consent and provisioning not tested.", flush=True)

if __name__ == "__main__":
    main()
