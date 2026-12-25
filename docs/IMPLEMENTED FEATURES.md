# Implemented features

Everything here exists in the source. The "Tested" column says how far each one has been checked. "Emulator" means a new Android 16 (API 36) emulator that hosted CI creates for each run and then deletes. No physical phone has been tested.

| Feature | Tested | Not tested yet |
| --- | --- | --- |
| Set up a work profile | Emulator, through Android's own consent screens: declining creates nothing, accepting creates one profile that Spaces owns, and setup is refused when a profile exists | Phones from different makers, Android 11 to 15 |
| Detect who owns the profile | Emulator and unit tests | Profiles managed by a real employer or school |
| Open the work copy of Spaces | Emulator | Paused or locked work profiles |
| Separate app data in each profile | Emulator, with a counter app kept in both profiles | Real third-party apps |
| Freeze and thaw apps | Emulator, with one tap and with Undo. Android's own record shows that the app stops, that nothing can start it, and that its data is kept | Restarts, real phones |
| Add a built-in app to Work | Emulator, with the clock, checked against Android's own record | Real app stores, real phones |
| Add an account to Work | Emulator, with a made-up account. Android keeps it in Work only | Real accounts, real phones, accounts that an employer or school manages |
| Freeze group, by button and when the screen turns off | Emulator: at once, after a real wait of 5 minutes, canceled by turning the screen on, and after a restart without opening Spaces | Real phones, whose battery savers may delay it. The 30-minute choice |
| Leave apps in use alone | Emulator, with the open app. Unit tests for music and other busy apps | Real music, calls and navigation |
| Home-screen buttons | Emulator, with Android's own launcher. Android refused another caller | Other launchers |
| Several apps at once | Emulator: freeze, thaw, undo and group | Removing several |
| Home-screen widget for the freeze group | Emulator, with Android's own launcher: before choosing apps, ready, frozen, with icons, and following changes made elsewhere. Every size drawn | Other launchers, resizing by hand, TalkBack |
| Allow widgets and connected apps | Emulator: Android records a connected app | An app with widgets, and two copies that really connect |
| Share, links and files between the spaces | Emulator: Android offers the other space when a choice is on, and no longer when it is off. Its file picker shows both spaces | Sending real files and links end to end |
| Work contacts in Personal | Emulator: Android's own rule changes with the choice | Real contacts and calls |
| Copy an app back to Personal | Emulator: canceled, installed, and copied while frozen. Unit tests | Apps from app stores, apps in several files in this direction |
| Stand-in for contactless payments | Emulator: turns on and off in Personal only | Whether it helps on any real phone. The emulator has no contactless payments |
| Copy an app from Personal to Work | Emulator: canceled once and installed once, the original kept, the temporary files deleted, anyone else refused. An app in two files arrived complete | Real apps from an app store, and apps larger than a few megabytes |
| Refuse an app whose files don't belong together | Emulator: a missing part, a repeated part, a part signed by someone else, and a part changed after the review | |
| See which personal apps are also in Work | Emulator, with five made-up apps, filters and search | Phones with many apps |
| Remove an app from Work | Emulator, through Android's own question | Apps with their own admin rights |
| Open an app or its Android settings | Not tested | Everything |
| Choose how screenshots work | Emulator: blocked at first, allowed until leaving, always allowed, blocked again at once, and remembered after closing. Work keeps its own choice | Screen recording and sharing, and the picture in recent apps |
| Light, dark and large text | Emulator pictures of the main screens, and unit tests for contrast | TalkBack, tablets, landscape |
| Save an app's file | Unit tests for size limits and readback | Android's file picker and real storage providers |
| Review an APK before installing | Emulator: chosen in Android's file picker, details, wrong SHA-256, changed file, invalid file | Cloud storage providers |
| Allow one install, then block again | Emulator: one tap in the app, then the block returns after canceling, after installing, from the scheduled job after a restart, and after a sudden power loss. Unit tests for timing | Waiting the full 10 minutes; the test triggers the job itself |
| Hand off to Android's installer | Emulator: canceled once and installed once, in the work profile only | Installers from other phone makers |
| Check the installed app | Emulator: a real install, plus mismatch and canceled results | Updating an app that is already installed |

## Platforms

Android 11 (API 30) and later, by configuration. Only API 36 has been run.

## Known limits

- An app in several files can be copied, but not installed from files you choose, and not saved as a file.
- Copying installs the app again for the whole phone, so Android may name Spaces as its installer. Whether an app store still updates it by itself has not been tested.
- On the emulator, Android did not tell Spaces that setup had succeeded. Spaces reads the actual profile state instead.
- On the emulator, the test tool could not read the work copy's screen after a real setup, although the app was open and in focus. TalkBack needs checking there.
- The app has not had a full accessibility review.
- GoreeCloud UI is integrated in part, and the other platform systems are not. See [integrations](INTEGRATIONS.md).
