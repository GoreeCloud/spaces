"""Builds a harmless app that comes in two files, the way app stores deliver many apps.

Usage: python3 tests/split_fixture.py OUTPUT_FOLDER
Writes base.apk (which refuses to install alone), part.apk, and stranger.apk: the same part, signed by
someone else. Both signing keys are made on the spot and thrown away.
"""
import glob
import os
import shutil
import subprocess
import sys
import tempfile

PACKAGE = "com.goreecloud.spaces.qa.parts"
MANIFEST = f"""<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{PACKAGE}"
    android:versionCode="7" android:versionName="7" android:isSplitRequired="true">
    <uses-sdk android:minSdkVersion="30" android:targetSdkVersion="36"/>
    <application android:label="@string/name" android:icon="@drawable/icon" android:hasCode="false" android:allowBackup="false">
        <activity android:name="android.app.Activity" android:exported="true">
            <intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
        </activity>
    </application>
</manifest>"""
ICON = """<shape xmlns:android="http://schemas.android.com/apk/res/android"><size android:width="108dp" android:height="108dp"/><solid android:color="#B23A78"/></shape>"""

def newest(tool):
    found = sorted(glob.glob(os.path.join(os.environ["ANDROID_HOME"], "build-tools", "36.*", tool)))
    assert found, "Build tools 36 are missing: " + tool
    return found[-1]

def run(*command):
    subprocess.run(command, check=True, timeout=120)

def build(output):
    os.makedirs(output, exist_ok=True)
    jar = os.path.join(os.environ["ANDROID_HOME"], "platforms", "android-36", "android.jar")
    with tempfile.TemporaryDirectory() as work:
        def path(*parts):
            full = os.path.join(work, *parts)
            os.makedirs(os.path.dirname(full), exist_ok=True)
            return full
        for name, text in (("AndroidManifest.xml", MANIFEST), ("res/drawable/icon.xml", ICON),
                           ("res/values/strings.xml", '<resources><string name="name">Parts Fixture</string></resources>'),
                           ("res/values-fr/strings.xml", '<resources><string name="name">Parts Fixture FR</string></resources>')):
            with open(path(name), "w", encoding="utf-8") as out:
                out.write(text)
        run(newest("aapt2"), "compile", "--dir", path("res", "."), "-o", path("res.zip"))
        run(newest("aapt2"), "link", "-I", jar, "--manifest", path("AndroidManifest.xml"), "-o", path("raw", "base.apk"),
            "--split", path("raw", "part.apk") + ":fr", path("res.zip"))
        shutil.copy(path("raw", "part.apk"), path("raw", "stranger.apk"))
        for key in ("own", "other"):
            run("keytool", "-genkeypair", "-keystore", path(key + ".p12"), "-storetype", "PKCS12", "-storepass", "throwaway", "-alias", "qa",
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "2", "-dname", "CN=Spaces QA " + key)
        for name, key in (("base", "own"), ("part", "own"), ("stranger", "other")):
            run(newest("zipalign"), "-f", "-p", "4", path("raw", name + ".apk"), path("aligned", name + ".apk"))
            run(newest("apksigner"), "sign", "--ks", path(key + ".p12"), "--ks-pass", "pass:throwaway", "--min-sdk-version", "30", "--v4-signing-enabled", "false",
                "--out", os.path.join(output, name + ".apk"), path("aligned", name + ".apk"))
    return output

if __name__ == "__main__":
    build(sys.argv[1])
