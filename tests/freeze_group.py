"""Freeze group, screen-off freezing, several apps at once, and home-screen buttons. Hosted disposable emulator only."""
import os
import re
import subprocess
import time

from profile_smoke import ACTIVITY, ADMIN, EXTRAS, FIXTURE, PKG, SERIAL, adb, allow_captures, click_label, click_text, dump_nodes, save_landscape, save_large_text, save_screen, shows, start, wait_gone, wait_text

CHAT, MAIL, NOTES = (FIXTURE + "." + n for n in ("chat", "mail", "notes"))
SCREEN = "com.goreecloud.spaces.qa.CounterActivity"

def until(check, what, timeout=60):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        if check():
            print("Verified:", what, flush=True)
            return
        time.sleep(1)
    raise AssertionError("Not observed: " + what)

def frozen(user, pkg):
    lines = [l for l in adb("shell", "dumpsys", "package", pkg).splitlines() if l.strip().startswith("User " + user + ":") and "hidden=" in l]
    assert len(lines) == 1, "No record of " + pkg
    return "hidden=true" in lines[0]

def states(user):
    return {n.rsplit(".", 1)[1]: frozen(user, n) for n in (CHAT, MAIL, NOTES)}

def hold(text):
    """A long press on one row."""
    node = next(n for n in dump_nodes() if n.get("text") == text)
    a, b, c, d = (int(x) for x in re.findall(r"\d+", node.get("bounds")))
    x, y = str((a + c) // 2), str((b + d) // 2)
    adb("shell", "input", "swipe", x, y, x, y, "1200")

def sleep_screen():
    adb("shell", "input", "keyevent", "KEYCODE_SLEEP")

def wake_screen():
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "input", "keyevent", "82")
    time.sleep(3)

def run_app(user, pkg):
    adb("shell", "am", "start", "-W", "--user", user, "-n", pkg + "/" + SCREEN)
    wait_text("QA counter")

def alarms():
    """Alarms that are still waiting. Android also lists old ones, which do not count."""
    return [l for l in adb("shell", "dumpsys", "alarm").splitlines() if re.match(r"\s*RTC\w* #\d+: Alarm\{", l) and l.rstrip().endswith(PKG + "}")]

def start_home(user):
    """Opens Spaces on its list. Android does not stop the app that owns Work, so it may still be on another page."""
    start(user, ACTIVITY)
    for _ in range(6):
        if shows("Settings") and shows("Personal"):
            return
        adb("shell", "input", "keyevent", "BACK")
        time.sleep(2)
    raise AssertionError("Spaces did not return to its list")

def open_freezing(user):
    start_home(user)
    wait_text("3 apps")
    click_label("Settings")
    click_label("Freezing")
    wait_text("When the screen turns off")

def thaw_all(user):
    start_home(user)
    wait_text("3 apps")
    hold("Chat")
    wait_text("1 selected")
    click_text("Select all")
    wait_text("3 selected")
    click_text("Thaw")
    until(lambda: not any(states(user).values()), "every app is active again")

def prepare():
    adb("install", "app/build/outputs/apk/debug/app-debug.apk")
    for name in EXTRAS[1:]:
        adb("install", f"qa-fixture/build/outputs/apk/{name}/debug/qa-fixture-{name}-debug.apk")
    adb("shell", "input", "keyevent", "82")
    user = re.fullmatch(r"Success: created user id (\d+)", adb("shell", "pm", "create-user", "--profileOf", "0", "--managed", "SpacesQA")).group(1)
    for pkg in (PKG, CHAT, MAIL, NOTES):
        adb("shell", "cmd", "package", "install-existing", "--user", user, pkg)
    assert "Success" in adb("shell", "dpm", "set-profile-owner", "--user", user, ADMIN)
    adb("shell", "am", "start-user", "-w", user)
    return user

def several(user):
    start_home(user)
    wait_text("3 apps")
    allow_captures()
    wait_text("3 apps")
    hold("Chat")
    wait_text("1 selected")
    click_text("Mail")
    wait_text("2 selected")
    save_screen("pick")
    save_large_text("pick", "2 selected")
    click_text("Freeze")
    wait_text("2 apps are frozen.")
    assert states(user) == {"chat": True, "mail": True, "notes": False}, states(user)
    click_text("Undo")
    wait_text("2 apps are active again.")
    assert not any(states(user).values()), states(user)
    hold("Chat")
    click_text("Mail")
    wait_text("2 selected")
    click_text("Freeze group")
    wait_text("2 apps are in the freeze group.")
    print("Verified: several apps at once.", flush=True)

def by_button(user):
    open_freezing(user)
    wait_text("2 apps")
    save_screen("freezing")
    save_large_text("freezing", "When the screen turns off")
    save_landscape("freezing", "Freezing")
    click_text("Freeze the group now")
    wait_text("The group is frozen")
    assert states(user) == {"chat": True, "mail": True, "notes": False}, states(user)
    click_text("Change")
    wait_text("Select all")
    save_screen("freeze-group")
    adb("shell", "input", "keyevent", "BACK")
    wait_text("When the screen turns off")
    print("Verified: the group freezes from its page.", flush=True)

def watching(user):
    return "FreezeWatch" in adb("shell", "dumpsys", "activity", "services", PKG)

def by_screen(user):
    assert not watching(user), "Spaces watches the screen without being asked"
    thaw_all(user)
    sleep_screen()
    time.sleep(6)
    wake_screen()
    assert not any(states(user).values()), "Something froze although this is off"

    open_freezing(user)
    click_text("At once")
    until(lambda: watching(user), "Android runs the watcher once it is asked for")
    adb("shell", "input", "keyevent", "HOME")
    sleep_screen()
    until(lambda: states(user) == {"chat": True, "mail": True, "notes": False}, "the group froze after the screen turned off, and nothing else did")
    wake_screen()

    # Five minutes: scheduled when dark, dropped when the screen comes back, and carried out when the time has passed.
    thaw_all(user)
    open_freezing(user)
    click_text("5 min")
    time.sleep(2)
    adb("shell", "input", "keyevent", "HOME")
    sleep_screen()
    until(lambda: alarms(), "a freeze is scheduled")
    wake_screen()
    until(lambda: not alarms(), "turning the screen on again drops it")
    assert not any(states(user).values()), "Froze too early"
    began = time.monotonic()
    sleep_screen()
    until(lambda: states(user) == {"chat": True, "mail": True, "notes": False}, "the group froze after the wait", timeout=780)
    waited = time.monotonic() - began
    print("Waited %.0f seconds for five minutes" % waited, flush=True)
    assert 285 < waited < 400, "Did not keep to the chosen time"
    wake_screen()

def spare_what_is_open(user):
    thaw_all(user)
    open_freezing(user)
    click_text("At once")
    click_text("Leave apps in use alone")
    until(lambda: "com.android.settings" in adb("shell", "dumpsys", "window", "displays"), "Android's own switch opens first")
    adb("shell", "input", "keyevent", "BACK")
    wait_text("Android has to allow it first")
    adb("shell", "appops", "set", "--user", user, PKG, "GET_USAGE_STATS", "allow")
    click_label("Dismiss message")
    click_text("Leave apps in use alone")
    time.sleep(3)
    run_app(user, MAIL)
    run_app(user, CHAT)
    sleep_screen()
    until(lambda: states(user) == {"chat": False, "mail": True, "notes": False}, "the open app was left alone, the other one froze")
    wake_screen()
    # Once access is taken away again, the promise cannot be kept, so the switch must show off.
    adb("shell", "appops", "set", "--user", user, PKG, "GET_USAGE_STATS", "default")
    adb("shell", "input", "keyevent", "HOME")
    sleep_screen()
    until(lambda: frozen(user, CHAT), "without access, the whole group freezes")
    wake_screen()

def after_restart(user):
    """The choice must survive a restart without opening Spaces."""
    thaw_all(user)
    before = int(adb("shell", "settings", "get", "global", "boot_count"))
    subprocess.run(["adb", "-s", SERIAL, "shell", "svc", "power", "reboot"], timeout=60, check=False)
    time.sleep(20)
    subprocess.check_call(["adb", "-s", SERIAL, "wait-for-device"], timeout=180)
    def ready():
        try:
            return adb("shell", "getprop", "sys.boot_completed") == "1" and int(adb("shell", "settings", "get", "global", "boot_count")) > before
        except (subprocess.SubprocessError, ValueError):
            return False
    until(ready, "restart finished", timeout=240)
    adb("shell", "am", "start-user", "-w", user)
    adb("shell", "input", "keyevent", "82")
    until(lambda: watching(user), "Android runs the watcher again after a restart", timeout=120)
    adb("shell", "input", "keyevent", "HOME")
    sleep_screen()
    until(lambda: states(user) == {"chat": True, "mail": True, "notes": False}, "the group froze after a restart, with Spaces never opened")
    wake_screen()
    open_freezing(user)
    click_text("Off")
    until(lambda: not watching(user), "turning it off stops the watcher")

def pin(user):
    """Android's launcher asks before it adds a button."""
    end = time.monotonic() + 40
    while time.monotonic() < end:
        texts = [n.get("text") or "" for n in dump_nodes()]
        for wanted in ("add to home screen", "add automatically"):
            if [t.casefold() for t in texts].count(wanted) == 1:
                click_text(wanted)
                time.sleep(3)
                return
        time.sleep(2)
    raise AssertionError("The home screen did not ask: " + repr(texts))

def tap_home(text):
    """Android's launcher may have put the button on its second page."""
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(3)
    if not shows(text):
        adb("shell", "input", "swipe", "900", "900", "150", "900", "250")
        time.sleep(3)
    save_screen("home-" + text.lower())
    click_text(text)

def buttons(user):
    open_freezing(user)
    click_text("Add a freeze button")
    pin(user)
    start_home(user)
    wait_text("3 apps")
    click_text("Chat")
    wait_text("More for this app")
    save_screen("work-app")
    click_text("More for this app")
    wait_text("Put on the home screen")
    save_screen("more")
    save_large_text("more", "In the freeze group")
    wait_text("This app has no widgets")
    click_text("Connect with Personal")
    until(lambda: CHAT in adb("shell", "dumpsys", "device_policy"), "Android records the connected app")
    click_text("Connect with Personal")
    time.sleep(2)
    click_text("Put on the home screen")
    pin(user)
    thaw_all(user)
    tap_home("Freeze")
    until(lambda: states(user) == {"chat": True, "mail": True, "notes": False}, "the home-screen button freezes the group")
    tap_home("Chat")
    wait_text("QA counter")
    assert not frozen(user, CHAT) and frozen(user, MAIL), states(user)
    print("Verified: the home-screen button thaws and opens one app.", flush=True)
    refused = subprocess.run(["adb", "-s", SERIAL, "shell", "am", "start", "--user", user, "-n", PKG + "/.ShortcutActivity", "-a", PKG + ".action.FREEZE_GROUP"],
                             text=True, capture_output=True, timeout=45, check=False)
    assert "Permission Denial" in refused.stdout + refused.stderr, "Another caller could run a home-screen button"
    assert not frozen(user, CHAT), "A refused caller froze an app"
    print("Verified: nobody else can run those buttons.", flush=True)

def main():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("SPACES_DISPOSABLE_QA") != "yes":
        raise SystemExit("Hosted disposable QA opt-in required")
    assert adb("get-state") == "device" and adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert re.findall(r"UserInfo\{(\d+):", adb("shell", "pm", "list", "users")) == ["0"]
    user = prepare()
    try:
        several(user)
        by_button(user)
        buttons(user)
        by_screen(user)
        spare_what_is_open(user)
        after_restart(user)
    except BaseException:
        print("Failure states:", states(user), flush=True)
        try:
            save_screen("failure")
            print("Failure screen:", [n.get("text") or n.get("content-desc") for n in dump_nodes() if n.get("text") or n.get("content-desc")], flush=True)
            print("\n".join("Failure crash: " + l[:240] for l in adb("logcat", "-b", "crash", "-d", "-t", "60").splitlines()), flush=True)
        except Exception as error:
            print("Failure detail missing:", error, flush=True)
        raise

if __name__ == "__main__":
    main()
