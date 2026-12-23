# Implemented features

Everything here exists in the source. The "Tested" column says how far each one has been checked. "Emulator" means a new Android 16 (API 36) emulator that hosted CI creates for each run and then deletes. No physical phone has been tested.

| Feature | Tested | Not tested yet |
| --- | --- | --- |
| Set up a work profile | Emulator, through Android's own consent screens: declining creates nothing, accepting creates one profile that Spaces owns, and setup is refused when a profile exists | Phones from different makers, Android 11 to 15 |
| Detect who owns the profile | Emulator and unit tests | Profiles managed by a real employer or school |
| Open the work copy of Spaces | Emulator | Paused or locked work profiles |
| Separate app data in each profile | Emulator, with a counter app kept in both profiles | Real third-party apps |
| Freeze and thaw apps | Emulator, with one tap and an undo, checked against Android's own record, including that data is kept | Restarts |
| Copy an app from Personal to Work | Emulator: canceled once and installed once, the original kept, the temporary file deleted, anyone else refused | Apps larger than a few megabytes |
| See which personal apps are also in Work | Emulator, with five made-up apps, filters and search | Phones with many apps |
| Remove an app from Work | Emulator, through Android's own question | Apps with their own admin rights |
| Open an app or its Android settings | Not tested | Everything |
| Light, dark and large text | Emulator pictures of the main screens, and unit tests for contrast | TalkBack, tablets, landscape |
| Save an app's file | Unit tests for size limits and readback | Android's file picker and real storage providers |
| Review an APK before installing | Emulator: chosen in Android's file picker, details, wrong SHA-256, changed file, invalid file | Cloud storage providers |
| Allow one install, then block again | Emulator: one tap in the app, then the block returns after canceling, after installing, from the scheduled job after a restart, and after a sudden power loss. Unit tests for timing | Waiting the full 10 minutes; the test triggers the job itself |
| Hand off to Android's installer | Emulator: canceled once and installed once, in the work profile only | Installers from other phone makers |
| Check the installed app | Emulator: a real install, plus mismatch and canceled results | Updating an app that is already installed |

## Platforms

Android 11 (API 30) and later, by configuration. Only API 36 has been run.

## Known limits

- Apps that come in several parts (split APKs) cannot be copied or installed yet.
- On the emulator, Android did not tell Spaces that setup had succeeded. Spaces reads the actual profile state instead.
- On the emulator, the test tool could not read the work copy's screen after a real setup, although the app was open and in focus. TalkBack needs checking there.
- The app has not had a full accessibility review.
- None of the GoreeCloud platform systems is integrated. See [integrations](INTEGRATIONS.md).
