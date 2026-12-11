# GoreeCloud Spaces
**One device. Many spaces.**

Native Android work-profile and application isolation manager. Kotlin + Jetpack Compose, Apache-2.0, Android 11+. Development preview; not a release.

Initial source scope: Android-consented work-profile provisioning, profile ownership detection, open eligible other instance, affiliated profile-owner install-existing request, user-selected APK handoff to the system installer, and suspend/thaw eligible non-system launchable apps in the owned profile. Personal-profile single-APK export to a user-selected document is available in source. Transfer via Android-approved file sharing and install in work Spaces; automatic cross-profile transfer and split APK support are not implemented. APK export is bounded to 512 MiB and reports a SHA-256 receipt; it does not copy app data or independently authenticate the package signer. No cross-profile arbitrary calls, root, ADB requirement, network permission, analytics, cloud or profile removal. Android may deny installation or suspension. Not unlimited cloning. Provisioning, physical device compatibility and all six MIPS require qualification; no Stable claim.

Build: JDK 21, Android SDK 36, Gradle 9.4.1, `./gradlew :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`. Debug only; do not install on an existing managed profile. Use isolated disposable emulator.

APK export now checks destination readback against the source SHA-256 receipt; a failed readback must be treated as an unverified output. The disposable hosted QA fixture tests independent per-profile counters and actual freeze/thaw via the Spaces UI. This fixture is not shipped with the app, and shell-created QA profiles do not validate production provisioning consent.

Work-side APK import now stages a bounded private copy, displays package/version/digest and reported signer fingerprints, optionally compares an expected SHA-256, and grants only the reviewed URI to the system installer. Android remains the installation authority. No silent install, split APK import or independently established signer trust.

Disposable hosted instrumentation tests exercise the actual work-side staging, package metadata, readback, digest mismatch, tampering, malformed APK cleanup and system-installer intent resolution. The test APK embeds only the synthetic fixture and is not shipped. This does not automate or verify actual Android installation consent.

After a successful Android installer result, Spaces compares the visible work-profile package version and current signer fingerprints with the reviewed APK. Cancellation, mismatched metadata, and package visibility failures are reported separately. Matching metadata does not prove byte-identical installation or that a new install occurred.

Installer handoff metadata can survive Android activity recreation through validated saved state. Spaces never automatically repeats an installation or restores URI authority; pending reviews must be selected again. Runtime recreation and process-death recovery remain unqualified.

APK review is now independent of permission to request installation. Device/profile restrictions and per-source authorization are checked before handoff. The disposable QA gate reports review integrity separately and still fails if installer authorization is blocked; it never changes profile policy.
