"""The home-screen widget, on Android's own launcher. Hosted disposable emulator only."""
import os
import re
import subprocess
import time

from freeze_group import CHAT, MAIL, open_freezing, pin, prepare, sleep_screen, start_home, states, until, wake_screen
from profile_smoke import FIXTURE, PKG, SERIAL, adb, allow_captures, click_label, click_text, dump_nodes, save_screen, shows, wait_text

GROUP_FROZEN = {"chat": True, "mail": True, "notes": False}

def home(text):
    """Finds the widget on either page of the launcher, and waits for what it should say."""
    adb("shell", "input", "keyevent", "HOME")
    time.sleep(2)
    end = time.monotonic() + 40
    turn = 0
    while time.monotonic() < end:
        texts = [n.get("text") or "" for n in dump_nodes()]
        if text in texts:
            print("Verified widget:", text, flush=True)
            return texts
        if not any(t in texts for t in ("Freeze group", "All frozen")):
            a, b = ("900", "150") if turn % 2 == 0 else ("150", "900")
            adb("shell", "input", "swipe", a, "900", b, "900", "250")
            turn += 1
        time.sleep(2)
    raise AssertionError("The widget does not say: " + text + ", but " + repr(texts))

def draw(user):
    """Every state at every size, as pictures."""
    adb("install", "--user", user, "-t", "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk")
    report = subprocess.check_output(["adb", "-s", SERIAL, "shell", "am", "instrument", "--user", user, "-w", "-e", "disposable", "yes", "-e", "widgets", ",".join(FIXTURE + "." + n for n in ("chat", "mail", "notes")),
                                      PKG + ".test/com.goreecloud.spaces.ImportQaRunner"], text=True, timeout=120)
    assert "SPACES_WIDGET_QA_PASS" in report, report
    folder = os.path.join(os.environ["RUNNER_TEMP"], "spaces-screens")
    os.makedirs(folder, exist_ok=True)
    names = adb("shell", "run-as", PKG, "--user", user, "ls", "files/widgets").split()
    assert len(names) == 22, names
    for name in names:
        with open(os.path.join(folder, "widget-" + name), "wb") as out:
            subprocess.run(["adb", "-s", SERIAL, "exec-out", "run-as", PKG, "--user", user, "cat", "files/widgets/" + name], stdout=out, timeout=45, check=True)
    print("Verified: every state of the widget can be drawn.", flush=True)

def use(user):
    start_home(user)
    allow_captures()
    click_label("Settings")
    click_label("Freezing")
    wait_text("No apps chosen yet")
    click_text("Add the widget")
    pin(user)
    home("No apps chosen yet")
    save_screen("home-empty")
    click_text("Choose apps")
    wait_text("Select all")
    click_text("Chat")
    click_text("Mail")
    time.sleep(3)
    home("2 apps are active")
    save_screen("home-ready")
    labels = [n.get("content-desc") for n in dump_nodes() if n.get("content-desc")]
    assert "Freeze the group" in labels, "A screen reader is not told what the button does: " + repr(labels)
    assert not any(t in ("Chat", "Mail") for t in home("2 apps are active")), "The widget shows a name"
    click_text("Freeze")
    until(lambda: states(user) == GROUP_FROZEN, "the widget freezes the group")
    home("2 apps are resting")
    save_screen("home-frozen")
    click_text("Thaw")
    until(lambda: not any(states(user).values()), "and thaws it")
    home("2 apps are active")

    # It must follow what happens elsewhere.
    start_home(user)
    click_label("Freeze Chat")
    wait_text("Chat is frozen.")
    time.sleep(2)
    home("1 app is active")
    click_text("Freeze")
    until(lambda: states(user) == GROUP_FROZEN, "it freezes the rest of the group")
    home("2 apps are resting")
    click_text("Thaw")
    home("2 apps are active")
    open_freezing(user)
    click_text("At once")
    # The switch is below the fold.
    adb("shell", "input", "swipe", "540", "1300", "540", "500", "400")
    time.sleep(2)
    click_text("Show app icons in the widget")
    time.sleep(3)
    save_screen("freezing-widget")
    home("2 apps are active")
    save_screen("home-icons")
    sleep_screen()
    until(lambda: states(user) == GROUP_FROZEN, "the group froze after the screen turned off")
    wake_screen()
    home("2 apps are resting")
    save_screen("home-icons-frozen")

def refuse(user):
    subprocess.run(["adb", "-s", SERIAL, "shell", "am", "broadcast", "--user", user, "-n", PKG + "/.FreezeWidget", "-a", PKG + ".action.WIDGET_THAW"], text=True, capture_output=True, timeout=45, check=False)
    time.sleep(3)
    assert states(user) == GROUP_FROZEN, "Another caller used the widget"
    # Android lists what each profile switched on, one profile after the other.
    offered, now = set(), None
    for line in adb("shell", "dumpsys", "package", PKG).splitlines():
        found = re.match(r"\s*User (\d+):", line)
        now = found.group(1) if found else now
        if now and line.strip() == PKG + ".FreezeWidget":
            offered.add(now)
    assert offered == {user}, "The widget is not offered in Work alone: " + repr(offered)
    print("Verified: nobody else can use the widget, and Personal does not offer one.", flush=True)

def main():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("SPACES_DISPOSABLE_QA") != "yes":
        raise SystemExit("Hosted disposable QA opt-in required")
    assert adb("get-state") == "device" and adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert re.findall(r"UserInfo\{(\d+):", adb("shell", "pm", "list", "users")) == ["0"]
    user = prepare()
    try:
        draw(user)
        use(user)
        refuse(user)
    except BaseException:
        try:
            print("Failure states:", states(user), flush=True)
            save_screen("failure")
            print("Failure screen:", [n.get("text") or n.get("content-desc") for n in dump_nodes() if n.get("text") or n.get("content-desc")], flush=True)
            print("\n".join("Failure crash: " + l[:240] for l in adb("logcat", "-b", "crash", "-d", "-t", "60").splitlines()), flush=True)
        except Exception as error:
            print("Failure detail missing:", error, flush=True)
        raise

if __name__ == "__main__":
    main()
