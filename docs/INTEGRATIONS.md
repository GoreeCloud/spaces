# Integrations

Spaces works on its own. It has no network permission and connects to no service.

## GoreeCloud platform systems

One is partly integrated. All six must be connected and tested, or shown not to apply, before an Anchor release.

| System | Planned role |
| --- | --- |
| GoreeCloud UI | **In part:** the released Android library, 1.3.0, runs the screenshot setting. Its theme and other parts are not used yet |
| GoreeCloud Mesh | Read-only status by default, and no remote removal without approval on the phone |
| GoreeCloud Identity | Optional sign-in. Local features will not need it |
| Open Sync | Optional sync of settings and rules, never other apps' data |
| Wardveil | Package integrity and security reports |
| GoreeShield | Consent and data limits |

## Android features in use

| Feature | Why | Limits |
| --- | --- | --- |
| Device policy (profile owner) | Create the profile, freeze apps, and hold the install block | Only in the profile Spaces owns |
| Permission to request installs | Hand a reviewed app to Android through a package installer session | You grant it, and Android confirms each install |
| Permission to request removals | Ask Android to remove an app from Work | Android confirms each one |
| Cross-profile requests | Send a copied app's files from Personal to Work | One direction, and only for Spaces itself |
| File sharing between apps | Give Work those files | Read-only and withdrawn afterward |
| Screen capture protection | Apply your screenshot choice | It cannot stop a photo of the screen |
| Scheduled jobs | Turn the install block back on after about 10 minutes | Android chooses the exact time |
| Permission to hide overlays | Keep other apps from drawing over Spaces | Android 12 and later, only while Spaces is open |
| Permission to run at startup | Keep that job after a restart | Used for nothing else |

## Libraries

GoreeCloud UI for Android (MIT). AndroidX Activity, Jetpack Compose and Material 3 (Apache-2.0). The Figtree typeface (SIL Open Font License 1.1). JUnit 4 (EPL-1.0) is used only in tests.

## Later

Android Access, Launcher, Mobile OS, Files, Drive and Notify.
