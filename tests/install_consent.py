"""Installs a real APK the way a person would, on a hosted disposable emulator. Never run elsewhere.

Picks the file in Android's file picker, allows the install in Spaces, grants the Android permission
and answers Android's installer. The only shortcuts are creating the work profile from the shell and
placing the synthetic fixture in its Downloads folder. Android's own user record decides whether
installs are blocked, not what Spaces displays.
"""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

from profile_smoke import ACTIVITY, ADMIN, FIXTURE, PKG, SERIAL, adb, click_text, dump_nodes, wait_text

FIXTURE_APK = "qa-fixture/build/outputs/apk/debug/qa-fixture-debug.apk"
FILE_NAME = "spaces-qa.apk"
JOB_ID = "1001"

def nodes_now():
    try:
        return dump_nodes()
    except (subprocess.SubprocessError, ET.ParseError):
        return []

def label(node):
    return node.get("text") or node.get("content-desc") or ""

def find(expected, nodes):
    return [n for n in nodes if label(n).casefold() == expected.casefold()]

def tap(node):
    x1, y1, x2, y2 = (int(v) for v in re.findall(r"\d+", node.get("bounds", "")))
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))

def until(check, what, timeout=60):
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        if check():
            print("Verified:", what, flush=True)
            return
        time.sleep(2)
    raise AssertionError("Not observed: " + what)

def scroll_to(expected, timeout=60):
    """Scrolls the review dialog until a label is on screen, and returns it."""
    end = time.monotonic() + timeout
    while time.monotonic() < end:
        matches = [n for n in nodes_now() if expected in label(n)]
        if matches:
            return matches[0]
        adb("shell", "input", "swipe", "540", "1120", "540", "860", "400")
        time.sleep(1)
    raise AssertionError("Not found in the review: " + expected)

def blocked(user):
    """Android's effective restriction for the work profile."""
    text = adb("shell", "dumpsys", "user")
    section = re.split(r"(?=UserInfo\{\d+:)", text)
    own = [s for s in section if s.startswith("UserInfo{" + user + ":")]
    assert len(own) == 1, "Work profile not found in Android's user record"
    effective = own[0].split("Effective restrictions:", 1)
    assert len(effective) == 2, "Android's user record has an unexpected format"
    lines = []
    for line in effective[1].splitlines()[1:]:
        if not re.fullmatch(r"\s+(no_\w+|none)", line):
            break
        lines.append(line.strip())
    return "no_install_unknown_sources" in lines

def installed(user):
    return ("package:" + FIXTURE) in adb("shell", "pm", "list", "packages", "--user", user).splitlines()

def pick_apk():
    click_text("Choose APK")
    end = time.monotonic() + 120
    seen = None
    while time.monotonic() < end:
        nodes = nodes_now()
        texts = [label(n) for n in nodes if label(n)]
        if texts and texts != seen:
            seen = texts
            print("Install step:", texts[:25], flush=True)
        if any("Review APK before installing" in t for t in texts):
            wait_text("Package: " + FIXTURE)
            return
        for target in (FILE_NAME, "Downloads", "Show roots"):
            matches = find(target, nodes)
            if matches:
                tap(matches[0])
                break
        time.sleep(2)
    raise AssertionError("The APK could not be picked. Last screen: " + repr(seen))

def grant_permission():
    """Android's own setting for Spaces. Needed once."""
    tap(scroll_to("Open Android installation settings"))
    wait_text("Allow from this source")
    click_text("Allow from this source")
    time.sleep(2)
    adb("shell", "input", "keyevent", "BACK")
    end = time.monotonic() + 40
    while time.monotonic() < end:
        texts = [label(n) for n in nodes_now()]
        if any("Review APK before installing" in t for t in texts):
            print("Review survived granting the permission.", flush=True)
            return
        if "Choose APK" in texts:
            raise AssertionError("Android closed Spaces when the permission was granted, and the review was lost")
        time.sleep(2)
    raise AssertionError("Spaces did not return after granting the permission")

def allow(user):
    assert blocked(user), "Installs were not blocked before asking"
    tap(scroll_to("Allow this install"))
    until(lambda: not blocked(user), "Android lifted the block after one tap")

def to_installer():
    scroll_to("Android allows installation requests")
    click_text("Continue to Android")
    wait_text("Do you want to install this app?")

def start_work(user):
    adb("shell", "am", "start", "-W", "--user", user, "-n", ACTIVITY)
    wait_text("Spaces is the profile owner")

def shell_id():
    try:
        return adb("shell", "id", "-u")
    except subprocess.SubprocessError:
        return ""

def switch_shell(command, expected):
    # The connection drops while adbd restarts, so the user ID decides, not the exit code.
    subprocess.run(["adb", "-s", SERIAL, command], timeout=60, check=False)
    until(lambda: shell_id() == expected, "test shell runs as user " + expected)

def prepare():
    adb("install", "app/build/outputs/apk/debug/app-debug.apk")
    adb("shell", "input", "keyevent", "82")
    result = adb("shell", "pm", "create-user", "--profileOf", "0", "--managed", "SpacesQA")
    match = re.fullmatch(r"Success: created user id (\d+)", result)
    assert match, "Managed fixture not created"
    user = match.group(1)
    adb("shell", "cmd", "package", "install-existing", "--user", user, PKG)
    assert "Success" in adb("shell", "dpm", "set-profile-owner", "--user", user, ADMIN)
    adb("shell", "am", "start-user", "-w", user)
    # Root is used only to place the synthetic file. The rest of the test runs without it.
    folder = "/data/media/" + user + "/Download"
    switch_shell("root", "0")
    adb("push", FIXTURE_APK, folder + "/" + FILE_NAME)
    adb("shell", "chown", "media_rw:media_rw", folder + "/" + FILE_NAME)
    print(adb("shell", "content", "call", "--user", user, "--uri", "content://media", "--method", "scan_file",
              "--arg", "/storage/emulated/" + user + "/Download/" + FILE_NAME), flush=True)
    switch_shell("unroot", "2000")
    return user

def run():
    user = prepare()
    assert not installed(user) and not installed("0")
    start_work(user)

    # Cancel in Android's installer.
    pick_apk()
    allow(user)
    grant_permission()
    to_installer()
    click_text("Cancel")
    wait_text("Installation not confirmed")
    until(lambda: blocked(user), "block restored after canceling")
    assert not installed(user), "Canceled install left the app behind"

    # Install for real.
    pick_apk()
    allow(user)
    to_installer()
    click_text("Install")
    wait_text("installed package version and signer match the review")
    until(lambda: blocked(user), "block restored after installing")
    assert installed(user), "Android does not list the installed app"
    assert not installed("0"), "The app also appeared on the personal side"
    print("Verified: installed in the work profile only.", flush=True)

    # Lose power right after allowing. Android may not have saved everything, so either state is
    # possible. Spaces must report the one Android enforces, and must be able to block again.
    pick_apk()
    allow(user)
    restart(user, sudden=True)
    was_blocked = blocked(user)
    print("After power loss: blocked =", was_blocked, "| record =", record(user), "| jobs =", len(jobs()), flush=True)
    start_work(user)
    until(lambda: says_allowed() != blocked(user), "Spaces and Android agree after a power loss")
    if not blocked(user):
        click_text("Block APK installs now")
    until(lambda: blocked(user), "blocked after a power loss")

    # Restart normally. The scheduled job must survive and restore the block without opening Spaces.
    pick_apk()
    allow(user)
    until(lambda: len(jobs()) > 0, "the re-block job is scheduled")
    time.sleep(15)
    restart(user, sudden=False)
    print("After restart: blocked =", blocked(user), "| record =", record(user), "| jobs =", jobs(), flush=True)
    assert not blocked(user), "Expected installs to still be allowed right after a normal restart"
    until(lambda: len(jobs()) > 0, "the re-block job survived the restart")
    print(adb("shell", "cmd", "jobscheduler", "run", "-f", "-u", user, PKG, JOB_ID), flush=True)
    until(lambda: blocked(user), "the job restored the block without opening Spaces")
    start_work(user)
    until(lambda: not says_allowed(), "Spaces shows that installs are blocked")

def says_allowed():
    texts = [label(n) for n in nodes_now()]
    assert not texts or "Choose APK" in texts or "Spaces" in texts, "Spaces is not on screen"
    return any("temporarily allowed" in t for t in texts)

def jobs():
    lines = adb("shell", "dumpsys", "jobscheduler", PKG).splitlines()
    return [l.strip()[:160] for l in lines if l.strip().startswith("JOB ") and "InstallWindowJob" in l]

def restart(user, sudden):
    before = boot_count()
    assert before > 0, "Android did not report its boot counter"
    # A restart cuts off the command that asked for it, so Android's boot counter decides.
    command = ["reboot"] if sudden else ["shell", "svc", "power", "reboot"]
    subprocess.run(["adb", "-s", SERIAL, *command], timeout=60, check=False)
    time.sleep(20)
    subprocess.check_call(["adb", "-s", SERIAL, "wait-for-device"], timeout=180)
    until(lambda: boot_done() and boot_count() > before, "restart finished", timeout=240)
    adb("shell", "am", "start-user", "-w", user)
    adb("shell", "input", "keyevent", "82")

def record(user):
    """Spaces' own note of an open window. Readable because this is a debug build."""
    result = subprocess.run(["adb", "-s", SERIAL, "shell", "run-as", PKG, "--user", user, "cat", "shared_prefs/install-window.xml"],
                            text=True, capture_output=True, timeout=45, check=False)
    return re.findall(r'name="opened-at" value="(\d+)"', result.stdout) or result.stdout.strip()[-120:] or result.stderr.strip()[-160:]

def boot_count():
    try:
        return int(adb("shell", "settings", "get", "global", "boot_count"))
    except (subprocess.SubprocessError, ValueError):
        return -1

def boot_done():
    try:
        return adb("shell", "getprop", "sys.boot_completed") == "1"
    except subprocess.SubprocessError:
        return False

def explain():
    """Disposable emulator only: what is on screen when a step fails."""
    for args in (("dumpsys", "window", "displays"), ("logcat", "-b", "crash", "-d", "-t", "60")):
        try:
            lines = adb("shell", *args).splitlines()
        except subprocess.SubprocessError as error:
            lines = [repr(error)]
        if args[1] == "window":
            lines = [l for l in lines if "mCurrentFocus" in l]
        print("\n".join("Failure detail: " + l[:240] for l in lines[-110:]), flush=True)
    print("Failure screen:", [label(n) for n in nodes_now() if label(n)], flush=True)

def main():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("SPACES_DISPOSABLE_QA") != "yes":
        raise SystemExit("Hosted disposable QA opt-in required")
    assert adb("get-state") == "device"
    assert adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert re.findall(r"UserInfo\{(\d+):", adb("shell", "pm", "list", "users")) == ["0"]
    try:
        run()
    except BaseException:
        explain()
        raise

if __name__ == "__main__":
    main()
