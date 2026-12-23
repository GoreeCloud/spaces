# Changelog

There are no releases yet. These are development versions.

## 0.1.0-dev.2 (build 2) — December 23, 2026

**Fixed**

- Reviewed APKs could never be installed in a profile that Spaces owns. Android blocks unknown-source installs there by default and records the block against Spaces, but Spaces reported it as someone else's policy.
- After a successful setup, the personal side still showed "Setup unavailable". It now says that Spaces is in your work profile and offers to open it.

**Added**

- An "Allow this install" choice in the APK review. The block returns after the install, on cancel, or after about 10 minutes, and can be turned back on at any time.
- A note before setup that the "IT admin" on Android's screens is Spaces on your phone.
- An emulator test that declines and then accepts Android's own work profile screens.
- Runtime tests for the blocked, allowed, restored and overdue install states.
- The six required files in `docs/`.

**Changed**

- Support & About reads the version from the installed app.

## 0.1.0-dev.1 (build 1) — December 10–11, 2026

- Work profile setup, ownership detection, and app freeze and thaw.
- Single-APK export with SHA-256 readback.
- APK review, handoff to Android's installer, and a check of the installed version and signer.
- Pending installer details survive when Android recreates the screen.
- Hosted build checks and a disposable-emulator profile test.
