# GoreeCloud Spaces

**One device. Many spaces.**

Spaces is a native Android app that sets up and manages a work profile, so you can keep separate copies of apps with separate data. It is written in Kotlin and Jetpack Compose, runs on Android 11 and later, works offline, and is licensed under Apache-2.0. It includes the Figtree typeface under the [SIL Open Font License](app/src/main/assets/licenses/Figtree-OFL.txt).

This is a development preview, not a release. Do not install it on a phone that already has a work profile.

## What it does today

- **Sets up a work profile** through Android's own consent screens. It never takes over a profile that another administrator manages.
- **Shows one space at a time.** Personal and Work each have their own screen, and a switch at the bottom moves between them.
- **Copies an app to Work** in one guided flow. Only the app is copied, never its accounts or data, and Android asks you to confirm.
- **Freezes, thaws and removes apps** in Work. Freezing keeps the app's data; removing erases it.
- **Blocks screenshots until you allow them,** separately in Personal and Work.
- **Saves an app's file** from the personal side to a place you choose. It covers single-APK apps up to 512 MiB, reads the copy back, and shows its SHA-256.
- **Reviews an APK** on the work side before installing it. You see the package, version, SHA-256 and reported signer fingerprints, and can compare an expected SHA-256.
- **Hands a reviewed app to Android to install.** Android checks that its files belong together and still asks you to confirm. Afterward, Spaces compares the installed version and signer with the review.

## How installs stay blocked by default

Android blocks APK installs from outside an app store in any work profile an app owns. Spaces keeps that block on. When you review an APK, you can allow that one install. The block returns when the installer finishes, when you cancel, or after about 10 minutes.

Spaces only lifts the block it holds itself. If your phone or another administrator restricts installs, Spaces says so and leaves that alone.

## Limits

- An app that comes in several files can be copied to Work, but not installed from files you choose.
- Apps over 512 MB cannot be copied.
- A matching version and signer do not prove that the installed file is byte-for-byte the one you reviewed.
- Signer fingerprints are reported, not independently trusted.
- While you allow one install, other apps in the work profile could ask for one too. Android would still ask you to confirm.

See [implemented features](docs/IMPLEMENTED%20FEATURES.md) for what has been tested, the [threat model](docs/THREAT%20MODEL.md) for known risks, and the [roadmap](docs/ROADMAP.md) for what comes next.

## Build

You need JDK 21 and Android SDK 36. The Gradle wrapper is included.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

The build checks the SHA-256 of everything it downloads. The list covers Linux; on another system, the build stops at Android's `aapt2` tool until you add its checksum.

When you change a dependency, regenerate the list from an empty cache and review every changed line:

```sh
rm gradle/verification-metadata.xml
GRADLE_USER_HOME=$(mktemp -d) ./gradlew --write-verification-metadata sha256 \
  :app:testDebugUnitTest :app:assembleDebug :app:lintDebug \
  :qa-fixture:assembleDebug :app:assembleDebugAndroidTest
```

The tests in `tests/` run only on a disposable emulator in hosted CI. They refuse to run anywhere else.
