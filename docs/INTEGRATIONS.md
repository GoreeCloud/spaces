# Integrations

Spaces works on its own. It has no network permission and connects to no service.

## GoreeCloud platform systems

None of these is integrated yet. All six must be connected and tested, or shown not to apply, before an Anchor release.

| System | Planned role |
| --- | --- |
| GoreeCloud UI | Shared design, setup and accessibility |
| GoreeCloud Mesh | Read-only status by default, and no remote removal without approval on the phone |
| GoreeCloud Identity | Optional sign-in. Local features will not need it |
| Open Sync | Optional sync of settings and rules, never other apps' data |
| Wardveil | Package integrity and security reports |
| GoreeShield | Consent and data limits |

## Android features in use

| Feature | Why | Limits |
| --- | --- | --- |
| Device policy (profile owner) | Create the profile, freeze apps, and hold the install block | Only in the profile Spaces owns |
| Permission to request installs | Open Android's installer with a reviewed APK | You grant it, and Android confirms each install |
| File sharing between apps | Give the installer one reviewed file | Read-only and withdrawn afterward |
| Scheduled jobs | Turn the install block back on after about 10 minutes | Android chooses the exact time |
| Permission to hide overlays | Keep other apps from drawing over Spaces | Android 12 and later, only while Spaces is open |
| Permission to run at startup | Keep that job after a restart | Used for nothing else |

## Libraries

AndroidX Activity, Jetpack Compose and Material 3 (Apache-2.0). JUnit 4 (EPL-1.0) is used only in tests.

## Later

Android Access, Launcher, Mobile OS, Files, Drive and Notify.
