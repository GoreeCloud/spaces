package com.goreecloud.spaces

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import androidx.core.content.FileProvider
import java.io.File

/** Test-only runner. The fixture APK is bundled in the instrumentation APK, never the shipping app. */
class ImportQaRunner : Instrumentation() {
    private val fixturePackage = "com.goreecloud.spaces.qa"
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        if (arguments?.getString("disposable") != "yes" ||
            android.os.Build.HARDWARE !in setOf("ranchu", "goldfish")) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", "SPACES_IMPORT_QA_FAIL: disposable emulator opt-in required")
            })
            return
        }
        start()
    }
    override fun onStart() {
        val result = Bundle()
        try {
            exercise()
            exerciseExpiry()
            result.putString("stream", "\nSPACES_IMPORT_QA_PASS\n")
            finish(Activity.RESULT_OK, result)
        } catch (e: Throwable) {
            result.putString("stream", "\nSPACES_IMPORT_QA_FAIL: " + e.javaClass.simpleName + ": " + e.message + "\n")
            finish(Activity.RESULT_CANCELED, result)
        }
    }
    /** The window must open only on request, close on time and leave Android's restriction in force. */
    private fun exerciseExpiry() {
        val importer = ApkImport(targetContext)
        val window = InstallWindow(targetContext)
        try {
            check(window.open()) { "Window did not reopen" }
            check(window.reconcile() && window.isOpen()) { "Current window closed early" }
            check(window.close())
            check(window.open(System.currentTimeMillis() - InstallWindowPolicy.WINDOW_MS)) { "Overdue fixture not opened" }
            check(importer.access() == InstallAccess.ALLOWED)
            check(window.reconcile() && !window.isOpen()) { "Overdue window stayed open" }
            check(importer.access() == InstallAccess.OWN_PROTECTION) { "Protection not restored after expiry" }
            check(window.close()) { "Closing twice must be harmless" }
            check(window.open())
            targetContext.policy().addUserRestriction(targetContext.admin(), android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
            check(window.reconcile() && !window.isOpen()) { "Record kept although the block is back" }
        } finally {
            window.close()
        }
    }
    private fun exercise() {
        val target = targetContext
        check(target.role() == SpaceRole.OWNED_WORK) { "Owned QA work profile required" }
        val importer = ApkImport(target)
        val window = InstallWindow(target)
        check(!window.isOpen()) { "Unexpected open install window" }
        val access = importer.access()
        val userManager = target.getSystemService(android.os.UserManager::class.java)
        sendStatus(0, Bundle().apply {
            putString("stream", "QA install access=$access; " +
                "no_install_apps=" + userManager.hasUserRestriction(android.os.UserManager.DISALLOW_INSTALL_APPS) +
                "; no_unknown_sources=" + userManager.hasUserRestriction(android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES) +
                "; global_no_unknown_sources=" + userManager.hasUserRestriction(android.os.UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY) +
                "; canRequest=" + target.packageManager.canRequestPackageInstalls() + "\n")
        })
        check(access == InstallAccess.OWN_PROTECTION) { "Default owned-profile protection not recognized: $access" }
        val dir = File(target.cacheDir, "reviewed-apks")
        check(dir.isDirectory || dir.mkdirs())
        val source = File.createTempFile("spaces-qa-source-", ".apk", dir)
        var review: ImportReview? = null
        try {
            context.assets.open("qa-fixture.apk").use { input ->
                source.outputStream().use { output -> input.copyTo(output) }
            }
            val uri = FileProvider.getUriForFile(target, target.packageName + ".reviewed", source)
            val item = importer.prepare(uri)
            review = item
            check(item.pkg == fixturePackage && item.version == 1L && item.signers.isNotEmpty())
            check(item.file != source && item.receipt.bytes == source.length())
            check(item.file.isFile)
            expectRejected { importer.verifyReview(item, "0".repeat(64)) }
            importer.verifyReview(item, item.receipt.sha256)
            // Review works while installs are blocked; handing the file over does not.
            expectRejected { importer.reviewedUri(item, item.receipt.sha256) }
            check(window.open()) { "Install window did not open" }
            check(window.isOpen() && importer.access() == InstallAccess.ALLOWED) { "Install still blocked: ${importer.access()}" }
            val reviewed = importer.reviewedUri(item, item.receipt.sha256)
            check(reviewed != uri && reviewed.scheme == "content")
            target.contentResolver.openInputStream(reviewed)!!.use { BoundedApkCopy.verify(it, item.receipt) }
            // A changed staged file must fail even with the original valid receipt.
            item.file.appendBytes(byteArrayOf(1))
            expectRejected { importer.verifyReview(item, item.receipt.sha256) }
            importer.discard(item)
            check(!item.file.exists())
            review = null
            // Re-stage untouched bytes and verify a production installer intent can resolve.
            val fresh = importer.prepare(uri)
            review = fresh
            val intent = importer.installerIntent(fresh, fresh.receipt.sha256)
            check(intent.component != null &&
                intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0 &&
                intent.flags and (Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION) == 0)
            check(intent.data != uri)
            check(window.close() && !window.isOpen()) { "Install window did not close" }
            check(importer.access() == InstallAccess.OWN_PROTECTION) { "Protection not restored" }
            expectRejected { importer.installerIntent(fresh, fresh.receipt.sha256) }
            // Fixture already installed in the owned work profile by the isolation test.
            val restored = importer.restoreReview(importer.saveReview(fresh))
            check(restored == fresh) { "Pending review metadata round trip failed" }
            val invalid = importer.saveReview(fresh).apply { putString("file", "../spaces-escape.apk") }
            check(importer.restoreReview(invalid) == null) { "Unsafe saved path accepted" }
            check(importer.verifyInstalled(fresh, true) == InstallOutcome.MATCH)
            check(importer.verifyInstalled(fresh, false) == InstallOutcome.NOT_CONFIRMED)
            check(importer.verifyInstalled(fresh.copy(version = fresh.version + 1), true) == InstallOutcome.MISMATCH)
            // Synthetic result flags exercise metadata comparison, not actual installer consent.
            importer.discard(fresh)
            check(!fresh.file.exists())
            review = null
            // Negative: a malformed source must be rejected without leaving a staging file.
            val before = dir.list()?.toSet().orEmpty()
            source.writeText("not an APK")
            expectRejected { importer.prepare(uri) }
            check(dir.list()?.toSet().orEmpty() == before)
        } finally {
            review?.let { importer.discard(it) }
            source.delete()
            window.close()
        }
    }
    private fun expectRejected(action: () -> Unit) {
        var rejected = false
        try { action() } catch (_: Exception) { rejected = true }
        check(rejected) { "Expected rejection" }
    }
}
