"""What may pass between Personal and Work. Hosted disposable emulator only."""
import os
import re
import subprocess
import time

from freeze_group import start_home, until
from profile_smoke import ACTIVITY, ADMIN, FIXTURE, PKG, SERIAL, adb, allow_captures, click_label, click_text, dump_nodes, save_large_text, save_screen, shows, start, wait_text

BANK = FIXTURE + ".bank"
PERMISSION_ACTIONS = (("ReceiveCopy", "COPY_TO_PERSONAL"), ("PaymentSwitch", "PAYMENT_STAND_IN"))

def installed(user, pkg):
    return "package:" + pkg in adb("shell", "pm", "list", "packages", "--user", user, pkg).splitlines()

def crosses(user, *query):
    """Whether Android would offer the other space for this request."""
    return "ForwardIntentTo" in adb("shell", "cmd", "package", "query-activities", "--brief", "--user", user, *query)

SEND = ("-a", "android.intent.action.SEND", "-c", "android.intent.category.DEFAULT", "-t", "text/plain")
LINK = ("-a", "android.intent.action.VIEW", "-c", "android.intent.category.DEFAULT", "-c", "android.intent.category.BROWSABLE", "-d", "https://spaces-qa.example.test/")
PICK = ("-a", "android.intent.action.OPEN_DOCUMENT", "-c", "android.intent.category.DEFAULT", "-c", "android.intent.category.OPENABLE", "-t", "image/png")
SAVE = ("-a", "android.intent.action.CREATE_DOCUMENT", "-c", "android.intent.category.DEFAULT", "-c", "android.intent.category.OPENABLE", "-t", "image/png")

def stand_in():
    return any("PaymentStandIn" in l for l in adb("shell", "dumpsys", "package", PKG).split("enabledComponents:", 1)[-1].splitlines()[:6]) \
        if "enabledComponents:" in adb("shell", "dumpsys", "package", PKG) else False

def contact_rules():
    """Android's own record of who in Personal may see Work contacts, for the profile that Spaces owns."""
    lines = [l.strip() for l in adb("shell", "dumpsys", "device_policy").splitlines()]
    return [" ".join(lines[i:i + 3]) for i, l in enumerate(lines) if re.match(r"managedProfile(CallerId|Contacts)", l)]

def prepare():
    adb("install", "app/build/outputs/apk/debug/app-debug.apk")
    adb("shell", "input", "keyevent", "82")
    user = re.fullmatch(r"Success: created user id (\d+)", adb("shell", "pm", "create-user", "--profileOf", "0", "--managed", "SpacesQA")).group(1)
    adb("shell", "cmd", "package", "install-existing", "--user", user, PKG)
    assert "Success" in adb("shell", "dpm", "set-profile-owner", "--user", user, ADMIN)
    adb("shell", "am", "start-user", "-w", user)
    adb("install", "--user", user, "qa-fixture/build/outputs/apk/bank/debug/qa-fixture-bank-debug.apk")
    assert installed(user, BANK) and not installed("0", BANK)
    return user

def refuse_others(user):
    for name, action in PERMISSION_ACTIONS:
        result = subprocess.run(["adb", "-s", SERIAL, "shell", "am", "start", "--user", "0", "-n", PKG + "/." + name, "-a", PKG + ".action." + action,
                                 *(["-t", "application/vnd.android.package-archive", "-d", "content://" + user + "@" + PKG + ".reviewed/x"] if name == "ReceiveCopy" else ["--ez", "on", "true"])],
                                text=True, capture_output=True, timeout=45, check=False)
        assert "Permission Denial" in result.stdout + result.stderr, name + " accepted another caller"
    assert not stand_in(), "A refused caller turned the stand-in on"
    print("Verified: Android refuses anyone else at both entrances.", flush=True)

def copy_back(user):
    start("0", ACTIVITY)
    click_text("Not now") if shows("Not now") else None
    allow_captures()
    adb("shell", "appops", "set", "--user", "0", PKG, "REQUEST_INSTALL_PACKAGES", "allow")
    for finish in ("Cancel", "Install"):
        start_home(user)
        wait_text("1 app")
        if finish == "Install":
            # A frozen app must be copied too, and must stay frozen.
            click_label("Freeze Bank")
            wait_text("Bank is frozen.")
        click_text("Bank")
        click_text("More for this app")
        click_text("Copy to Personal")
        wait_text("Copy Bank to Personal")
        wait_text("Its account and data stay in Work.")
        wait_text("App file checked")
        save_screen("copy-back")
        click_text("Continue in Android")
        wait_text("Do you want to install this app?")
        click_text(finish)
        wait_text("Bank was not copied." if finish == "Cancel" else "Bank is in Personal now.")
        assert installed("0", BANK) == (finish == "Install"), "Unexpected result in Personal"
    lines = [l for l in adb("shell", "dumpsys", "package", BANK).splitlines() if l.strip().startswith("User ") and "hidden=" in l]
    assert any(l.strip().startswith("User 0:") and "hidden=false" in l for l in lines), lines
    assert any(l.strip().startswith("User " + user + ":") and "hidden=true" in l for l in lines), "Copying thawed the app in Work: " + repr(lines)
    left = subprocess.run(["adb", "-s", SERIAL, "shell", "run-as", PKG, "--user", user, "ls", "cache/outgoing-apks"], text=True, capture_output=True, timeout=45, check=False).stdout.split()
    assert not left, "Work kept a temporary copy: " + repr(left)
    print("Verified: an app can be copied back to Personal, and canceling copies nothing.", flush=True)

def opens_links(user, pkg, value):
    adb("shell", "pm", "set-app-links-allowed", "--user", user, "--package", pkg, str(value).lower())
    adb("shell", "pm", "set-app-links-user-selection", "--user", user, "--package", pkg, str(value).lower(), "spaces-qa.example.test")

def choices(user):
    untouched = contact_rules()
    # Android only carries a link to the other space when that one has the better app for it. Personal has it first.
    adb("install", "--user", "0", "qa-fixture/build/outputs/apk/chat/debug/qa-fixture-chat-debug.apk")
    chat = FIXTURE + ".chat"
    opens_links("0", chat, True)
    opens_links(user, BANK, False)
    base = {name: (crosses("0", *q), crosses(user, *q)) for name, q in (("send", SEND), ("link", LINK), ("pick", PICK), ("save", SAVE))}
    print("Android's own defaults (Personal, Work):", base, flush=True)
    assert not base["send"][1] and not base["link"][1] and not base["pick"][0], "Something already leaves Work"
    start(user, ACTIVITY)
    allow_captures()
    before = contact_rules()
    print("Contact rules without Spaces:", untouched, "\nContact rules when off:", before, flush=True)
    assert before != untouched, "Work contacts were not kept out of Personal"
    click_label("Settings")
    click_label("Between the spaces")
    wait_text("Spaces keeps these off until you turn them on.")
    save_screen("between")
    save_large_text("between", "Share and open links")
    click_text("Share and open links")
    until(lambda: crosses("0", *SEND) and crosses(user, *SEND), "sharing reaches the other space, both ways")
    until(lambda: crosses(user, *LINK), "a link in Work reaches the app for it in Personal")
    opens_links("0", chat, False)
    opens_links(user, BANK, True)
    until(lambda: crosses("0", *LINK), "a link in Personal reaches the app for it in Work")
    assert not crosses("0", *PICK), "Sharing also opened files"
    click_text("Share and open links")
    until(lambda: not crosses(user, *SEND) and not crosses(user, *LINK) and not crosses("0", *LINK), "turning it off stops that")
    click_text("Browse files")
    until(lambda: all(crosses(u, *q) for u in ("0", user) for q in (PICK, SAVE)), "files can be opened and saved across, both ways")
    click_text("Show Work contacts in Personal")
    until(lambda: contact_rules() != before, "Android's contact rules changed")
    print("Contact rules when on:", contact_rules(), flush=True)
    click_text("Show Work contacts in Personal")
    until(lambda: contact_rules() == before, "and changed back")
    click_text("Contactless payments in Work")
    until(stand_in, "the stand-in is on in Personal")
    wait_text("Contactless payments in Work")
    save_screen("between-on")
    click_text("Contactless payments in Work")
    until(lambda: not stand_in(), "and off again")
    # Copying must keep working after the rules were rebuilt.
    assert "ForwardIntentTo" in adb("shell", "cmd", "package", "query-activities", "--brief", "--user", "0", "-a", PKG + ".action.COPY_TO_WORK", "-c", "android.intent.category.DEFAULT",
                                    "-t", "application/vnd.android.package-archive", "-d", "content://x/y"), "Copying to Work was lost"

def pick_across(user):
    """Android's own file picker in Personal offers Work once that is allowed."""
    adb("shell", "input", "keyevent", "HOME")
    adb("shell", "am", "start", "--user", "0", "-a", "android.intent.action.OPEN_DOCUMENT", "-c", "android.intent.category.OPENABLE", "-t", "text/plain")
    end = time.monotonic() + 40
    while time.monotonic() < end:
        texts = [n.get("text") for n in dump_nodes() if n.get("text")]
        if "Work" in texts and "Personal" in texts:
            save_screen("picker")
            print("Verified: Android's file picker shows both spaces.", flush=True)
            return
        time.sleep(2)
    raise AssertionError("The file picker offers one space only: " + repr(texts))

def main():
    if os.environ.get("GITHUB_ACTIONS") != "true" or os.environ.get("SPACES_DISPOSABLE_QA") != "yes":
        raise SystemExit("Hosted disposable QA opt-in required")
    assert adb("get-state") == "device" and adb("shell", "getprop", "ro.kernel.qemu") == "1"
    assert re.findall(r"UserInfo\{(\d+):", adb("shell", "pm", "list", "users")) == ["0"]
    user = prepare()
    try:
        refuse_others(user)
        choices(user)
        pick_across(user)
        copy_back(user)
    except BaseException:
        try:
            save_screen("failure")
            print("Failure screen:", [n.get("text") or n.get("content-desc") for n in dump_nodes() if n.get("text") or n.get("content-desc")], flush=True)
            print("\n".join("Failure crash: " + l[:240] for l in adb("logcat", "-b", "crash", "-d", "-t", "60").splitlines()), flush=True)
        except Exception as error:
            print("Failure detail missing:", error, flush=True)
        raise

if __name__ == "__main__":
    main()
