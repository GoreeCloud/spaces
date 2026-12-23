# Implemented features

Everything here exists in the source. The "Tested" column says how far each one has been checked. "Emulator" means a new Android 16 (API 36) emulator that hosted CI creates for each run and then deletes. No physical phone has been tested.

| Feature | Tested | Not tested yet |
| --- | --- | --- |
| Set up a work profile | Emulator, through Android's own consent screens: declining creates nothing, accepting creates one profile that Spaces owns, and setup is refused when a profile exists | Phones from different makers, Android 11 to 15 |
| Detect who owns the profile | Emulator and unit tests | Profiles managed by a real employer or school |
| Open the work copy of Spaces | Emulator | Paused or locked work profiles |
| Separate app data in each profile | Emulator, with a counter app kept in both profiles | Real third-party apps |
| Freeze and thaw apps | Emulator, including that data is kept | Restarts |
| Export a single APK | Unit tests for size limits and readback | Android's file picker and real storage providers |
| Review an APK before installing | Emulator: chosen in Android's file picker, details, wrong SHA-256, changed file, invalid file | Cloud storage providers |
| Allow one install, then block again | Emulator: one tap in the app, then the block returns after canceling, after installing, from the scheduled job after a restart, and after a sudden power loss. Unit tests for timing | Waiting the full 10 minutes; the test triggers the job itself |
| Hand off to Android's installer | Emulator: canceled once and installed once, in the work profile only | Installers from other phone makers |
| Check the installed app | Emulator: a real install, plus mismatch and canceled results | Updating an app that is already installed |
| Install an existing package | Unit tests for who may use it | Any device where Android allows it |

## Platforms

Android 11 (API 30) and later, by configuration. Only API 36 has been run.

## Known limits

- Split APKs and automatic transfer between profiles are not implemented.
- On the emulator, Android did not tell Spaces that setup had succeeded. Spaces reads the actual profile state instead.
- On the emulator, the test tool could not read the work copy's screen after a real setup, although the app was open and in focus. TalkBack needs checking there.
- The app has not had a full accessibility review.
- None of the GoreeCloud platform systems is integrated. See [integrations](INTEGRATIONS.md).
