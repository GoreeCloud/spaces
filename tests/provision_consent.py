"""Walks Android's own work-profile consent screens on a hosted disposable emulator. Never run elsewhere.

Unlike profile_smoke.py, nothing here creates a profile from the shell. The only way a profile can
appear is for Android's setup to accept the request that Spaces makes.
"""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

from profile_smoke import ACTIVITY, ADMIN, PKG, adb, click_text, dump_nodes, wait_text

SETUP_PACKAGE = "com.android.managedprovisioning"
# Buttons that move Android's setup forward. Anything else on screen fails the test with a dump.
FORWARD = ("accept & continue", "agree", "accept", "next", "continue", "done")

def users():
    return re.findall(r"UserInfo\{(\d+):", adb("shell", "pm", "list", "users"))

def screen():
    """Returns (packages, texts, nodes) for the current screen, or empty values while it changes."""
    try:
        nodes = dump_nodes()
    except (subprocess.SubprocessError, ET.ParseError):
        return set(), [], []
    texts = [n.get("text") or n.get("content-desc") for n in nodes if n.get("text") or n.get("content-desc")]
    return {n.get("package") for n in nodes}, texts, nodes

def tap(node):
    x1, y1, x2, y2 = (int(v) for v in re.findall(r"\d+", node.get("bounds", "")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))

def wait_focus(user, timeout=40):
    expected = "u" + user + " " + PKG + "/" + PKG + ".MainActivity"
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        focus = [l for l in adb("shell", "dumpsys", "window", "displays").splitlines() if "mCurrentFocus" in l]
        if any(expected in l for l in focus):
            print("Verified focus: Spaces in user " + user, flush=True)
            return
        time.sleep(2)
    raise AssertionError("Work copy of Spaces did not open")

def work_pids(user):
    rows = [l.split() for l in adb("shell", "ps", "-A", "-o", "USER,PID,NAME").splitlines()]
    return {r[1] for r in rows if len(r) == 3 and r[0].startswith("u" + user + "_") and r[2] == PKG}

def replace_process(user, timeout=60):
    """Android refuses to force-stop a profile owner, so send it to the background and reclaim it."""
    before = work_pids(user)
    assert before, "Work copy of Spaces is not running"
    adb("shell", "input", "keyevent", "HOME")
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        adb("shell", "am", "kill", "--user", user, PKG)
        if not before & work_pids(user):
            return
        time.sleep(3)
    raise AssertionError("Work process was not replaced")

def request_setup():
    adb("shell", "am", "force-stop", "--user", "0", PKG)
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Personal environment")
    click_text("Set up work profile")
    wait_text("Create a work profile?")
    click_text("Continue in Android")
    end = time.monotonic() + 90
    while time.monotonic() < end:
        packages, texts, _ = screen()
        if SETUP_PACKAGE in packages and texts:
            print("Android setup screen:", texts, flush=True)
            return
        time.sleep(2)
    raise AssertionError("Android's setup screen did not appear")

def decline():
    """Leaving Android's setup must create nothing, and Spaces must say so."""
    request_setup()
    end = time.monotonic() + 60
    while time.monotonic() < end:
        packages, texts, nodes = screen()
        if PKG in packages and any("Provisioning canceled" in t for t in texts):
            break
        if SETUP_PACKAGE in packages:
            confirm = [n for n in nodes if (n.get("text") or "").casefold() in ("cancel", "yes", "stop", "exit")]
            if len(confirm) == 1:
                tap(confirm[0])
            else:
                adb("shell", "input", "keyevent", "BACK")
        time.sleep(2)
    else:
        raise AssertionError("Declining setup was not reported: " + repr(screen()[1]))
    assert users() == ["0"], "Declined setup left a profile behind"
    print("Verified: declining Android's setup creates nothing.", flush=True)

def accept():
    request_setup()
    seen = []
    end = time.monotonic() + 420
    while time.monotonic() < end:
        packages, texts, nodes = screen()
        if texts and texts != (seen[-1] if seen else None):
            seen.append(texts)
            print("Setup step:", texts, flush=True)
        if PKG in packages and any("Spaces is also in your work profile" in t for t in texts):
            print("Setup result message shown:", any("Android finished setup" in t for t in texts), flush=True)
            break
        if SETUP_PACKAGE in packages:
            forward = [n for n in nodes if (n.get("text") or "").strip().casefold() in FORWARD and n.get("enabled") == "true"]
            if len(forward) == 1:
                tap(forward[0])
        time.sleep(3)
    else:
        raise AssertionError("Android's setup did not finish. Last screen: " + repr(seen[-1:]))
    # Disposable emulator only: how Android ended the setup screens.
    log = adb("logcat", "-d", "-v", "brief", "-s", "ActivityTaskManager:I", "ManagedProvisioning:V", "ActivityManager:I")
    lines = [l for l in log.splitlines() if PKG in l or re.search(r"result|finish", l, re.I)]
    print("\n".join("Setup log: " + l[:300] for l in lines[-40:]), flush=True)
    created = [u for u in users() if u != "0"]
    assert len(created) == 1, "Expected one new profile, found " + repr(created)
    owners = adb("shell", "dpm", "list-owners")
    print(owners, flush=True)
    assert re.search(r"User\s+" + created[0] + r": admin=" + re.escape(ADMIN) + r".*ProfileOwner", owners), "Spaces does not own the new profile"
    return created[0]

def explain():
    """Disposable emulator only: what is on screen, and any crash, when a step fails."""
    for args in (("dumpsys", "window", "displays"), ("dumpsys", "activity", "activities"), ("dumpsys", "user"),
                 ("logcat", "-b", "crash", "-d", "-t", "60"), ("logcat", "-d", "-v", "brief", "-t", "400", "-s", "ActivityTaskManager", "ActivityManager", "WindowManager")):
        try:
            text = adb("shell", *args)
        except subprocess.SubprocessError as error:
            text = repr(error)
        lines = text.splitlines()
        if args[0] == "dumpsys":
            lines = [l for l in lines if re.search(r"mCurrentFocus|mFocusedApp|ResumedActivity|State:|RUNNING|quiet|QUIET", l)]
        print("\n".join("Failure detail: " + l.strip()[:260] for l in lines[-45:]), flush=True)

def main():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("SPACES_DISPOSABLE_QA") != "yes":
        raise SystemExit("Hosted disposable QA opt-in required")
    assert adb("get-state") == "device"
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert users() == ["0"]
    adb("install", "app/build/outputs/apk/debug/app-debug.apk")
    adb("shell", "input", "keyevent", "82")
    try:
        run()
    except BaseException:
        explain()
        raise

def run():
    decline()
    user = accept()
    # A second request must be refused now that a profile exists.
    adb("shell", "am", "force-stop", "--user", "0", PKG)
    adb("shell", "am", "start", "-W", "--user", "0", "-n", ACTIVITY)
    wait_text("Spaces is also in your work profile")
    assert not any(n.get("text") == "Set up work profile" for n in dump_nodes()), "Setup offered twice"
    click_text("Open work Spaces")
    # UI Automator cannot read this window when Android started the work process during setup,
    # so take the focus from the window manager, then read the screen from a new process.
    wait_focus(user)
    replace_process(user)
    adb("shell", "am", "start", "-W", "--user", user, "-n", ACTIVITY)
    wait_text("Spaces is the profile owner")
    print("Verified: Android's consent screens create a profile that Spaces owns.", flush=True)

if __name__ == "__main__":
    main()
