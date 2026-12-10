# GoreeCloud Spaces
**One device. Many spaces.**

Native Android work-profile and application isolation manager. Kotlin + Jetpack Compose, Apache-2.0, Android 11+. Development preview; not a release.

Initial source scope: Android-consented work-profile provisioning, profile ownership detection, open eligible other instance, affiliated profile-owner install-existing request, user-selected APK handoff to the system installer, and suspend/thaw eligible non-system launchable apps in the owned profile. No automatic personal-to-work APK transfer or split APK support yet. No cross-profile arbitrary calls, root, ADB requirement, network permission, analytics, cloud or profile removal. Android may deny installation or suspension. Not unlimited cloning. Provisioning, physical device compatibility and all six MIPS require qualification; no Stable claim.

Build: JDK 21, Android SDK 36, Gradle 9.4.1, `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`. Debug only; do not install on an existing managed profile. Use isolated disposable emulator.
