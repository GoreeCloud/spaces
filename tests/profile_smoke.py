"""Hosted disposable-emulator smoke only; never run on personal devices."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

import split_fixture

SERIAL = "emulator-5554"
PKG = "com.goreecloud.spaces"
ADMIN = PKG + "/.SpacesAdmin"
ACTIVITY = PKG + "/.MainActivity"
FIXTURE = PKG + ".qa"
EXTRAS = ("bank", "chat", "mail", "notes")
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

def click_label(expected, timeout=40):
    """Taps a control by its visible text or its accessible name."""
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        try:
            matches = [n for n in dump_nodes() if expected in (n.get("text"), n.get("content-desc"))]
            if matches:
                points = [int(x) for x in re.findall(r"\d+", matches[0].get("bounds", ""))]
                adb("shell", "input", "tap", str((points[0]+points[2])//2), str((points[1]+points[3])//2))
                return
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    raise AssertionError("Control not observed: " + expected)

def shows(expected):
    return any(expected in (n.get("text"), n.get("content-desc")) for n in dump_nodes())

def wait_gone(expected, timeout=40):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        try:
            if not shows(expected):
                return
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    raise AssertionError("Still on screen: " + expected)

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

def save_large_text(name, expected):
    """The same screen at twice the text size. Nothing may crash or disappear."""
    adb("shell", "settings", "put", "system", "font_scale", "2.0")
    try:
        time.sleep(4)
        wait_text(expected)
        save_screen(name + "-large-text")
    finally:
        adb("shell", "settings", "put", "system", "font_scale", "1.0")
    time.sleep(4)
    wait_text(expected)

def captured():
    """Whether a capture shows the app. Android paints a protected window black."""
    raw = subprocess.check_output(["adb", "-s", SERIAL, "exec-out", "screencap"], timeout=45)
    width, height = int.from_bytes(raw[0:4], "little"), int.from_bytes(raw[4:8], "little")
    pixels = raw[len(raw) - width * height * 4:]
    middle = [pixels[(y * width + x) * 4:(y * width + x) * 4 + 3] for y in range(height // 5, height * 4 // 5, 40) for x in range(40, width - 40, 40)]
    return any(p != b"\0\0\0" for p in middle)

def expect_capture(allowed, what):
    end = time.monotonic() + 30
    while time.monotonic() < end:
        if captured() is allowed:
            print("Verified capture:", what, flush=True)
            return
        time.sleep(2)
    raise AssertionError("Capture is not " + ("allowed: " if allowed else "blocked: ") + what)

def allow_captures():
    """Pictures of Spaces need its own setting, in each space."""
    click_label("Settings")
    click_label("Always")
    wait_text("Anything in Spaces can be captured")
    adb("shell", "input", "keyevent", "BACK")

def check_screenshot_setting():
    """Starts on the personal list. Ends there, with captures allowed for good."""
    expect_capture(False, "blocked at first use")
    click_label("Settings")
    wait_text("Nothing in Spaces can be captured")
    click_label("Until I leave")
    expect_capture(True, "allowed at once")
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(2)
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Nothing in Spaces can be captured")
    expect_capture(False, "blocked again after leaving")
    click_label("Always")
    wait_text("Hide the picture in recent apps")
    expect_capture(True, "always allowed")
    click_label("Block")
    expect_capture(False, "blocked at once")
    click_label("Always")
    wait_text("Anything in Spaces can be captured")
    start("0", ACTIVITY)
    wait_text("Give work its own space")
    expect_capture(True, "still allowed after closing Spaces")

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
    start("0", ACTIVITY)
    wait_text("Give work its own space")

def user_state(user):
    """Android's own record of the fixture in one profile."""
    lines = [l for l in adb("shell", "dumpsys", "package", FIXTURE).splitlines() if l.strip().startswith("User " + user + ":") and "hidden=" in l]
    assert len(lines) == 1, "Unexpected record of the app in that profile: " + repr(lines)
    return lines[0]

def running(user):
    """Whether the fixture has a process in one profile."""
    names = adb("shell", "ps", "-A", "-o", "USER,NAME").splitlines()
    return any(l.split()[0].startswith("u" + user + "_") and l.split()[-1] == FIXTURE for l in names if len(l.split()) > 1)

def freeze_and_undo(user):
    """Freezing must end the app at once, and nothing may start it. Undo must bring it back."""
    assert running(user), "The app was not running before the freeze, so this would prove nothing"
    click_label("Freeze Spaces QA Fixture")
    wait_text("Spaces QA Fixture is frozen.")
    assert "hidden=true" in user_state(user), "Android does not list the app as hidden"
    assert not running(user), "A frozen app is still running"
    refused = subprocess.run(["adb", "-s", SERIAL, "shell", "am", "start", "--user", user, "-n", COUNTER], text=True, capture_output=True, timeout=45, check=False)
    assert "does not exist" in refused.stdout + refused.stderr, "A frozen app could be started: " + refused.stdout + refused.stderr
    assert not running(user), "A frozen app was started"
    click_text("Undo")
    wait_text("is active again.")
    assert "hidden=false" in user_state(user), "Undo did not thaw the app"
    print("Verified: freezing stops the app, nothing starts it, and Undo works.", flush=True)

def save_landscape(name, expected):
    """The same screen on its side. Nothing may crash or disappear."""
    adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    adb("shell", "settings", "put", "system", "user_rotation", "1")
    try:
        time.sleep(4)
        wait_text(expected)
        save_screen(name + "-landscape")
    finally:
        adb("shell", "settings", "put", "system", "user_rotation", "0")
    time.sleep(4)
    wait_text(expected)

def save_opening(name):
    """Pictures of the first moments. They are for the eye: a fast emulator may skip the opening picture."""
    adb("shell", "am", "force-stop", "--user", "0", PKG)
    adb("shell", "am", "start", "--user", "0", "-n", ACTIVITY)
    for i in range(5):
        save_screen(f"{name}-{i}")

def accounts():
    """How many accounts Android keeps in each profile."""
    return dict(re.findall(r"User UserInfo\{(\d+):[^\n]*\n\s*Accounts: (\d+)", adb("shell", "dumpsys", "account")))

def check_built_in_and_account(user):
    """Work gets one of the phone's own apps, then an account that Personal never sees."""
    clock = "com.android.deskclock"
    in_work = lambda: any(l.strip().startswith("User " + user + ":") and "installed=true" in l and "hidden=false" in l
                          for l in adb("shell", "dumpsys", "package", clock).splitlines())
    if in_work():
        adb("shell", "pm", "uninstall", "--user", user, clock)
    assert not in_work(), "The clock was already in Work, so this would prove nothing"
    start(user, ACTIVITY)
    wait_text("4 apps")
    click_label("Add an app to Work")
    click_text("Add a built-in app")
    wait_text("They came with your phone")
    save_screen("work-built-in")
    save_large_text("work-built-in", "Calendar")
    click_label("Add Clock to Work")
    wait_text("Clock is in Work now.")
    assert in_work(), "Android does not list the clock in Work"
    adb("shell", "input", "keyevent", "BACK")
    wait_text("5 apps")
    click_label("Freeze Clock")
    wait_text("5 apps, 1 frozen")
    assert not in_work(), "Android still offers the frozen clock"
    click_text("Clock")
    wait_text("Thaw and open")
    assert not shows("Remove from Work"), "Offered to remove an app that Android cannot remove"
    adb("shell", "input", "keyevent", "BACK")
    print("Verified: a built-in app can be added, frozen, and is never offered for removal.", flush=True)

    assert accounts() == {"0": "0", user: "0"}, "Unexpected accounts at the start: " + repr(accounts())
    click_label("Add an app to Work")
    click_text("Add an account")
    end = time.monotonic() + 60
    while accounts().get(user) != "1":
        assert time.monotonic() < end, "No account arrived in Work: " + repr(accounts())
        time.sleep(2)
    assert accounts()["0"] == "0", "The Work account also reached Personal"
    print("Verified: an account added in Work stays out of Personal.", flush=True)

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
    wait_text("Also in Work")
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
    wait_text("Give work its own space")
    wait_text("Set up Work")
    click_text("Not now")
    wait_text("Your apps will show up here")
    check_screenshot_setting()
    save_screen("setup")
    save_large_text("setup", "Set up Work")
    click_text("Not now")
    wait_text("No apps to copy")
    save_light_and_dark("personal-empty", "Your apps will show up here")
    save_landscape("personal-empty", "No apps to copy")
    click_label("Settings")
    wait_text("Appearance")
    save_light_and_dark("app-settings", "Appearance")
    click_label("Help")
    wait_text("What is Work?")
    save_light_and_dark("help", "What is Work?")
    save_large_text("help", "What is Work?")
    adb("shell", "input", "keyevent", "BACK")
    click_label("About Spaces")
    wait_text("One device. Many spaces.")
    save_light_and_dark("about", "Private by design")
    adb("shell", "input", "keyevent", "BACK")
    wait_text("Appearance")
    adb("shell", "input", "keyevent", "BACK")
    wait_text("No apps to copy")
    check_navigation_buttons()
    adb("install", "qa-fixture/build/outputs/apk/base/debug/qa-fixture-base-debug.apk")
    for name in EXTRAS:
        adb("install", f"qa-fixture/build/outputs/apk/{name}/debug/qa-fixture-{name}-debug.apk")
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
    wait_text("Work isn’t available right now")
    assert not shows("Set up Work"), "Setup offered next to someone else's profile"
    save_screen("setup-unavailable")
    save_opening("opening")
    adb("shell", "cmd", "package", "install-existing", "--user", user, PKG)
    result = adb("shell", "dpm", "set-profile-owner", "--user", user, ADMIN)
    assert "Success" in result, "Fixture owner not assigned"
    adb("shell", "am", "start-user", "-w", user)
    adb("shell", "am", "force-stop", "--user", "0", PKG)
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Also in Work")
    assert not shows("Set up Work"), "Setup offered twice"
    assert shows("Copy Spaces QA Fixture to Work"), "The app cannot be copied"
    wait_text("5 apps")
    start(user, ACTIVITY)
    wait_text("Bring in your first app")
    assert shows("Add an app to Work"), "An empty Work offers no way to add an account"
    assert not shows("Search apps"), "Search offered for a list that is empty"
    expect_capture(False, "Work has its own setting")
    allow_captures()
    wait_text("Bring in your first app")
    save_screen("work-empty")
    save_large_text("work-empty", "Copy from Personal")
    for name in EXTRAS[1:]:
        adb("shell", "cmd", "package", "install-existing", "--user", user, FIXTURE + "." + name)
    start("0", ACTIVITY)
    wait_text("In Work")
    save_light_and_dark("personal", "Also in Work")
    save_large_text("personal", "Bank")
    click_text("Only here")
    wait_gone("Mail")
    assert shows("Copy Bank to Work") and shows("Copy Spaces QA Fixture to Work"), "The filter hides the wrong apps"
    click_text("All")
    click_label("Search apps")
    adb("shell", "input", "text", "ban")
    wait_gone("Mail")
    assert shows("Bank"), "Search does not find an app by name"
    save_screen("personal-search")
    adb("shell", "input", "text", "zz")
    wait_text("No app called “banzz”")
    save_screen("personal-nothing-found")
    click_text("Clear search")
    wait_text("Mail")
    click_text("Bank")
    wait_text("Save the app file")
    save_screen("personal-app")
    adb("shell", "input", "keyevent", "BACK")
    adb("shell", "am", "start", "-W", "--user", user, "-n", ACTIVITY)
    wait_text("3 apps")
    expect_capture(True, "Work remembers its own setting")
    click_text("Frozen")
    wait_text("Nothing is frozen")
    save_screen("work-nothing-frozen")
    click_text("All")
    click_label("Add an app to Work")
    wait_text("Install from a file")
    save_screen("work-add")
    adb("shell", "input", "keyevent", "BACK")
    adb("shell", "cmd", "package", "install-existing", "--user", user, FIXTURE)
    start(user, COUNTER)
    wait_text("QA counter: 0")
    click_text("Increment")
    wait_text("QA counter: 1")
    click_text("Increment")
    wait_text("QA counter: 2")
    start(user, ACTIVITY)
    wait_text("Spaces QA Fixture")
    wait_text("4 apps")
    freeze_and_undo(user)
    click_label("Freeze Spaces QA Fixture")
    wait_text("4 apps, 1 frozen")
    save_screen("work")
    save_large_text("work", "Chat")
    save_landscape("work", "4 apps, 1 frozen")
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Spaces QA Fixture")
    assert not shows("Copy Spaces QA Fixture to Work"), "A frozen app was offered again"
    start(user, ACTIVITY)
    wait_text("4 apps, 1 frozen")
    click_label("Active")
    wait_gone("Thaw Spaces QA Fixture")
    click_text("All")
    start("0", COUNTER)
    wait_text("QA counter: 1")
    start(user, ACTIVITY)
    wait_text("4 apps, 1 frozen")
    click_text("Spaces QA Fixture")
    wait_text("Thaw and open")
    save_screen("work-frozen-app")
    click_text("Thaw and open")
    wait_text("QA counter: 2")
    assert "hidden=false" in user_state(user), "Android still lists the app as hidden"
    print("Verified: one tap thaws and opens a frozen app.", flush=True)
    start(user, ACTIVITY)
    wait_text("4 apps")
    click_text("Spaces QA Fixture")
    wait_text("Remove from Work")
    save_screen("work-app")
    click_text("App info")
    end = time.monotonic() + 30
    while "com.android.settings" not in adb("shell", "dumpsys", "window", "displays"):
        assert time.monotonic() < end, "App info did not open Android's settings"
        time.sleep(2)
    print("Verified: App info opens Android's settings.", flush=True)
    # Leave settings first. Android's test command can wait forever for a screen that was already drawn.
    adb("shell", "input", "keyevent", "HOME")
    adb("shell", "am", "force-stop", "--user", user, "com.android.settings")
    check_built_in_and_account(user)
    adb("shell", "am", "start", "--user", "0", "-n", ACTIVITY)
    wait_text("In Work")
    assert not shows("Copy Spaces QA Fixture to Work"), "An app that is already in Work was offered again"
    start(user, COUNTER)
    wait_text("QA counter: 2")
    print("Verified separate counters and owned-work freeze/thaw with data retained.", flush=True)
    show_app_drawer()
    check_overlay_hidden()
    # Temporary permission applies only to this disposable work-profile fixture.
    test_apk = "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
    adb("install", "--user", user, "-t", test_apk)
    adb("shell", "appops", "set", "--user", user, PKG, "REQUEST_INSTALL_PACKAGES", "allow")
    parts = "/data/local/tmp/spaces-qa-parts"
    adb("push", split_fixture.build(os.path.join(os.environ["RUNNER_TEMP"], "spaces-parts")), parts)
    adb("shell", "chmod", "-R", "a+rX", parts)
    try:
        report = subprocess.check_output(["adb", "-s", SERIAL, "shell", "am", "instrument", "--user", user,
            "-w", "-e", "disposable", "yes", "-e", "parts", parts, PKG + ".test/com.goreecloud.spaces.ImportQaRunner"],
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
