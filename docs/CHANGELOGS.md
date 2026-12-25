# Changelog

There are no releases yet. These are development versions.

## 0.1.0-dev.14 (build 14) — December 24, 2026

**Added**

- **A home-screen widget** that shows how many apps of your freeze group are active, and freezes or thaws them in one tap. It has a wide and a small size. App names never show. App icons stay hidden until you allow them, because anyone near your phone can see its home screen.

**Fixed**

- Spaces could say that setup didn't finish although Work was there. Found on a real phone, where Google's own setup app took over and restarted several times. Spaces now checks whether Work exists, waits for Android to finish, and explains the detour before you start.
- The freeze group could stay active if the screen turned off right after a restart. Spaces now notices that too.
- Pages no longer scroll behind the clock.

## 0.1.0-dev.13 (build 13) — December 24, 2026

**Added**

- **Between the spaces**, in Work's settings. Each choice starts off:
  - Share and open links with apps in the other space.
  - Open and save files in the other space through Android's own file picker. Spaces needs no access to your files for this.
  - Show Work contacts in Personal, for caller names and searches.
  - A stand-in for contactless payments, for phones that only offer a payment app in Work if Personal has one too. It can't pay.
- **Copy to Personal:** an app in Work can be copied back. Android asks before it installs, and the account and data stay in Work.

**Changed**

- Work contacts no longer show up in Personal by default. Android allows that by itself; Spaces now keeps it off until you turn it on.

## 0.1.0-dev.12 (build 12) — December 24, 2026

**Added**

- **Freeze group:** choose apps in Work that freeze together. Freeze them with one button, or let Spaces do it when the screen turns off: at once, after 5 minutes, or after 30. Turning the screen on again first cancels it. It is off until you choose it.
- **Leave apps in use alone:** apps that are open, playing music or otherwise busy can be skipped. This needs Android's usage access, which you turn on yourself in Android's settings.
- **Home-screen buttons:** one that freezes the group, and one for any app in Work that thaws and opens it.
- **Several apps at once:** hold an app in the list to select it, then freeze, thaw, group or remove them all.
- **More for this app:** allow its widgets on your home screen, or let its two copies connect if the app supports that.

## 0.1.0-dev.11 (build 11) — December 24, 2026

**Added**

- **Add an account** in Work. It opens Android's own account screen for Work. Spaces never sees the name or password.
- **Add a built-in app** to Work, such as the app store, camera or calendar. Android leaves most of them out of a new Work. An app you add this way can be frozen, but not removed, because it is part of your phone.
- Help explains job and school accounts, and that some employers and schools insist on managing the work profile themselves.

## 0.1.0-dev.10 (build 10) — December 24, 2026

**Added**

- Pictures for the screens that had only words: settings, help, about, an empty Work or Personal list, nothing found, nothing frozen, and Work not available. Spaces also opens with its own icon on slate.
- Frozen apps can be opened in one tap, with **Thaw and open**. Removing one no longer needs a separate thaw.

**Changed**

- **Freezing now really stops an app.** Before, Android only locked it and hid its notifications, so it could keep working in the background. Now Android stops it and nothing can start it. Its data stays. Its icon leaves the app drawer until you thaw it.
- An app that is frozen in Work still shows as **In Work** on the personal side.
- The build is smaller to download.

## 0.1.0-dev.9 (build 9) — December 24, 2026

**Added**

- A screenshot setting: block, allow until you leave, or always allow. It also covers screen recording and sharing. On Android 13 and later, you can hide just the picture in recent apps. Personal and Work each have their own choice.

**Changed**

- Screenshots start blocked, because the lists show which apps you use. Before this version, they were always allowed.
- Spaces now uses the GoreeCloud UI library, version 1.3.0, for that setting. It brings newer versions of Compose and Material 3.

## 0.1.0-dev.8 (build 8) — December 24, 2026

**Added**

- Apps that come in several files can be copied to Work, up to 512 MB in all. Many apps from app stores come this way.
- When Android refuses an app, Spaces says why, such as too little space or a missing file.

**Changed**

- Spaces now hands apps to Android through its package installer sessions. Android gets every file together and refuses a set that is incomplete, mixed, or signed by different people. Spaces no longer shares a file with the installer.
- You can cancel while Android is asking.

## 0.1.0-dev.7 (build 7) — December 23, 2026

**Changed**

- A new interface. Personal and Work each fill the screen with their own look, and a switch at the bottom moves between them.
- Freezing an app takes one tap, with an undo.
- Installing shows its steps in order. The package, version, SHA-256 and signers are under "Show file details".

**Added**

- Copy an app from Personal to Work without saving a file first. Spaces still asks, and so does Android. Apps that come in several parts cannot be copied yet.
- Personal lists the apps you installed and shows which are also in Work.
- Open an app, see its Android settings, or remove it from Work.
- Filters, search, settings with a light or dark choice (Android 12 and later), and help.
- The Figtree typeface, bundled under the SIL Open Font License.
- Permission to ask Android to remove an app. Android confirms each time.

**Removed**

- "Install existing package". It needed a kind of managed phone that Spaces does not support, so it never appeared.

## 0.1.0-dev.6 (build 6) — December 23, 2026

**Changed**

- The app's screens are slate and green, to match the icon, in light and dark. A test checks that text stays readable.

**Fixed**

- Opening Spaces in dark mode no longer starts with a white screen.
- The clock and battery at the top now suit a light or dark page.
- Outlined buttons have a border that is easy to see.

## 0.1.0-dev.5 (build 5) — December 23, 2026

**Changed**

- Spaces has its official icon: an app, its copy and a work badge, in slate and green. It adapts to round and square launchers, and to Android's themed icons.

## 0.1.0-dev.4 (build 4) — December 23, 2026

**Added**

- On Android 12 and later, other apps can no longer draw over Spaces while it is open.
- The build checks the SHA-256 of the Gradle download and of every dependency, and stops if one is wrong.

## 0.1.0-dev.3 (build 3) — December 23, 2026

**Fixed**

- The install block now returns after a restart without opening Spaces. The timer used to be lost.
- After a sudden power loss, Spaces could say installs were allowed while Android blocked them. It now shows what Android enforces, and takes back control of the block.

**Added**

- An emulator test of a complete install: Android's file picker, one tap to allow, Android's permission and installer, a cancel, a restart and a power loss.
- Permission to run at startup, used only to keep the timer.
- A [threat model](THREAT%20MODEL.md).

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
