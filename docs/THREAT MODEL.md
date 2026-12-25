# Threat model

What could go wrong with Spaces, what stops it, and what is still open. It covers 0.1.0-dev.14. The author wrote and checked it; nobody else has reviewed it.

## What Spaces protects

- Your work profile and the data of the apps in it.
- Your say over which apps get installed there.
- Your list of apps. Spaces has no network permission, so it cannot send the list anywhere.

Spaces relies on Android to separate profiles, verify signatures and confirm installs. If Android itself is compromised, or the phone is rooted, Spaces cannot help.

## Threats

"Emulator" means a test on a disposable Android 16 emulator. "Code" means the protection exists but no test proves it.

| Threat | Protection | Proof |
| --- | --- | --- |
| Spaces takes over a profile someone else manages | Setup is refused when another profile exists, and every action checks that Spaces owns the profile | Emulator and unit tests |
| A profile is created without your consent | Only Android's own screens can create it, and declining creates nothing | Emulator |
| A harmful APK is installed quietly | Installs are blocked by default. You choose the file, allow the install and confirm it in Android | Emulator |
| An app's files change after you reviewed them | Spaces keeps private copies and checks the SHA-256 of the very bytes it hands to Android | Emulator |
| A harmful file is mixed in with a good app | Android refuses a set with a missing part, a repeated part, or a part signed by someone else, before it asks you anything | Emulator |
| Android installs without asking you | Spaces tells Android to always ask, and opens only a question that comes from the system. Android 11 has no such setting, so there it relies on Android's own rules | Emulator for Android 16 |
| A different app ends up installed | Version and signer are compared afterward | Emulator |
| The install block stays off | It returns after an install, a cancel, about 10 minutes, a restart, or a power loss | Emulator. The timer was triggered by the test, not waited for |
| Spaces lifts someone else's restriction | It lifts only the block it holds itself | Unit tests |
| Another app draws over a button to trick you | On Android 12 and later, Android hides other apps' windows while Spaces is open | Emulator: a test overlay disappeared over Spaces and came back on the home screen |
| A build dependency or the Gradle download is swapped | The build stops unless every SHA-256 matches | A wrong checksum for each one stopped the build |
| Another app reads the files being installed | Spaces never shares what it staged in Work. In Personal, only the copy's receiver gets read-only access, to those files alone | Emulator |
| Another app sends Spaces commands | The main screen ignores incoming data, except that a request can open the Freezing page, which changes nothing by itself, and the setup screens accept calls only from Android | Code |
| Another app hands a file to Work while posing as Personal | Only an app with Spaces' own signature may use that entrance, and it takes only files from Spaces' own provider in the other profile | Emulator: Android refused the test shell. Unit tests for the file's address |
| Copying takes your data along | Only the app's own file is passed on, read-only, and Personal deletes its temporary copy afterward | Emulator |
| Spaces removes an app by mistake | Android asks before every removal | Emulator |
| Profile data leaks through backups | Backup and device transfer are off | Code |
| Someone captures your list of apps | Screenshots, screen recording and sharing are blocked until you allow them. A photo of the screen still works | Emulator for screenshots |
| A frozen app keeps working in the background | Android stops it and refuses to start it until it is thawed | Emulator |
| Spaces learns your Work password | Android's own screen adds the account. Spaces asks for no account permission and gets nothing back | Code. An emulator test shows that the account stays out of Personal |
| Adding a built-in app opens Work to anything | Only an app that came with the phone and is missing from Work can be added, one tap at a time. Nothing is downloaded | Emulator and unit tests |
| Spaces watches how you use your phone | It asks Android which apps in Work are in use only when it is about to freeze the group, only if you turned that on, and keeps nothing. Android's usage access is off until you allow it, and Spaces has no network permission | Emulator: without access the choice stays off. Code |
| Another app freezes or opens your apps through a home-screen button | Only the home screen can run them, on behalf of Spaces | Emulator: Android refused the test shell |
| A connected app carries data between the spaces | Off for every app until you turn it on for one. Android then asks you as well | Emulator for the setting. Code |
| Something leaves Work without your say | Sharing, links, files and contacts start off in Spaces, and each has its own switch. Android then passes on only what you pick. Android's own defaults, such as copying text or using the phone's dialer from Work, are not changed | Emulator: nothing crossed before a switch was on |
| Another app hands Personal a file to install, posing as Work | The same entrance as for copies to Work: only Spaces' own signature, only its own files, and Android asks you | Emulator: Android refused the test shell. Unit tests |
| Another app turns on the payment stand-in, or mistakes it for a real one | Only Spaces in Work can switch it. It is off by default, says that it can't pay, and refuses every request | Emulator: Android refused the test shell. Code |
| Someone reads your apps from the home screen | The widget shows only a number. Icons appear only if you allow them, and names never do | Emulator |
| Another app freezes or thaws your apps through the widget | Only Android and Spaces itself can reach it | Emulator: a request from the test shell changed nothing |
| Your apps show up in logs | Spaces writes no logs | Code |

## Open risks

| Risk | Why it matters | Plan |
| --- | --- | --- |
| While one install is allowed, another app in the work profile could ask for one too | Android's block covers the whole profile. That app would still need Android's permission and your confirmation | Shorten the time the block is off, now that Spaces uses Android's package installer sessions |
| An app in Work claims it can receive copied apps too | Android would then ask you which one to use, and that app could get the copied app's file. The file holds no accounts or data. Spaces checks with Android whether the copy really arrived | Look for a way to name the receiver across profiles |
| On Android 11, another app can still draw over "Allow this install" | You could be tricked into tapping it. Android would still ask you to confirm | Ignore taps while something covers the screen, or require Android 12 |
| A dependency was already bad when its checksum was recorded | Checksums prove a file has not changed since then, not that it was safe | Review each update, and check publisher signatures where they exist |
| Removing the work profile erases its apps and data | Android can do this from Settings, outside Spaces | Warn clearly, and never describe settings export as a backup |
| Someone holding your unlocked phone opens Spaces | They could freeze apps or allow an install | Optional screen lock check for sensitive actions |
| A debug build is used as if it were a release | Debug builds let a connected computer read the app's private files | Publish only signed release builds |

## What Spaces does not claim

- A work profile is not a second phone. Both sides share the hardware, the system and the network.
- A matching version and signer do not prove a file is safe, or byte-for-byte the one you reviewed.
- Freezing an app is not removing it.

Update this page whenever Spaces gains a permission, a new way to receive data, or a new action in the profile.
