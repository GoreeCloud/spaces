package com.goreecloud.spaces

import android.app.Activity
import android.app.Instrumentation
import android.content.pm.PackageInstaller
import android.os.Bundle
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** Test-only runner. The fixture APK is bundled in the instrumentation APK, never the shipping app. */
class ImportQaRunner : Instrumentation() {
    private val fixturePackage = "com.goreecloud.spaces.qa"
    private var partsFolder: File? = null
    private var widgetApps: List<String>? = null
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        if (arguments?.getString("disposable") != "yes" ||
            android.os.Build.HARDWARE !in setOf("ranchu", "goldfish")) {
            finish(Activity.RESULT_CANCELED, Bundle().apply {
                putString("stream", "SPACES_IMPORT_QA_FAIL: disposable emulator opt-in required")
            })
            return
        }
        partsFolder = arguments.getString("parts")?.let(::File)
        widgetApps = arguments.getString("widgets")?.split(",")
        start()
    }
    override fun onStart() {
        val result = Bundle()
        try {
            widgetApps?.let {
                drawWidgets(it)
                result.putString("stream", "\nSPACES_WIDGET_QA_PASS\n")
                return finish(Activity.RESULT_OK, result)
            }
            exercise()
            exerciseExpiry()
            exerciseParts(checkNotNull(partsFolder) { "Parts fixture required" })
            result.putString("stream", "\nSPACES_IMPORT_QA_PASS\n")
            finish(Activity.RESULT_OK, result)
        } catch (e: Throwable) {
            result.putString("stream", "\nSPACES_IMPORT_QA_FAIL: " + e.javaClass.simpleName + ": " + e.message + "\n")
            finish(Activity.RESULT_CANCELED, result)
        }
    }
    /** Draws every state of the widget at several sizes, for the eye. Nothing is placed on a home screen. */
    private fun drawWidgets(apps: List<String>) {
        val folder = File(targetContext.filesDir, "widgets").apply { deleteRecursively(); check(mkdirs()) }
        val states = mapOf("empty" to WidgetState(0, 0), "ready" to WidgetState(3, 3), "frozen" to WidgetState(3, 0), "icons" to WidgetState(3, 3, apps), "icons-frozen" to WidgetState(3, 0, apps))
        val unit = targetContext.resources.displayMetrics.density
        fun save(name: String, views: android.widget.RemoteViews, width: Int, height: Int) = runOnMainSync {
            val view = views.apply(targetContext, android.widget.FrameLayout(targetContext))
            val w = (width * unit).toInt(); val h = (height * unit).toInt()
            view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            view.layout(0, 0, w, h)
            val picture = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(picture))
            File(folder, "$name.png").outputStream().use { check(picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
        }
        for ((name, state) in states) {
            save("wide-$name", FreezeWidget.wide(targetContext, state, true), 350, 166)
            save("low-$name", FreezeWidget.wide(targetContext, state, false), 250, 110)
            save("small-$name", FreezeWidget.small(targetContext, state), 160, 160)
            save("least-$name", FreezeWidget.small(targetContext, state), 110, 110)
        }
        save("preview", android.widget.RemoteViews(targetContext.packageName, R.layout.widget_preview), 350, 166)
        save("starting", android.widget.RemoteViews(targetContext.packageName, R.layout.widget_wide), 350, 166)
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
    /** Android, not Spaces, decides whether files belong together. Nothing here is ever confirmed or installed. */
    private fun exerciseParts(folder: File) {
        val target = targetContext
        val importer = ApkImport(target)
        val window = InstallWindow(target)
        val sessions = InstallSession(target)
        val handover = File(target.cacheDir, "outgoing-apks/qa").apply { deleteRecursively(); check(mkdirs()) }
        fun review(vararg names: String) = importer.prepare(names.map { name ->
            val copy = File(handover, "$name.apk").also { if (!it.exists()) File(folder, "$name.apk").copyTo(it) }
            FileProvider.getUriForFile(target, target.packageName + ".reviewed", copy)
        })
        fun answer(review: ImportReview): InstallEvent {
            val id = sessions.create(review, "", true)
            return try {
                runBlocking { withTimeout(60_000) {
                    val reply = async(start = CoroutineStart.UNDISPATCHED) { InstallEvents.flow.first { it.session == id } }
                    sessions.commit(id)
                    reply.await()
                } }
            } finally { sessions.abandon(id); importer.discard(review) }
        }
        try {
            val blocked = review("base", "part")
            expectRejected { sessions.create(blocked, "", true) }
            check(window.open()) { "Window did not open for parts" }
            // A part that changes after the review must not reach Android.
            blocked.parts.single().file.appendBytes(byteArrayOf(1))
            expectRejected { sessions.create(blocked, "", true) }
            importer.discard(blocked)
            check(importer.restoreReview(importer.saveReview(blocked)) == blocked) { "Parts lost in the saved review" }
            check(importer.restoreReview(importer.saveReview(blocked).apply { putStringArrayList("part-files", arrayListOf("../x.apk")) }) == null) { "Unsafe part name accepted" }
            for ((what, files, expected) in listOf(
                Triple("a missing part", listOf("base"), InstallProblem.PARTS),
                Triple("a part signed by someone else", listOf("base", "stranger"), InstallProblem.INVALID),
                Triple("the same part twice", listOf("base", "part", "again"), InstallProblem.INVALID),
            )) {
                if ("again" in files) File(folder, "part.apk").copyTo(File(handover, "again.apk"), true)
                val event = answer(review(*files.toTypedArray()))
                sendStatus(0, Bundle().apply { putString("stream", "QA $what: status=${event.status} ${event.message}\n") })
                check(event.status != PackageInstaller.STATUS_PENDING_USER_ACTION && event.status != PackageInstaller.STATUS_SUCCESS) { "Android accepted $what" }
                check(InstallProblem.from(event.status, event.message) == expected) { "$what was explained as ${InstallProblem.from(event.status, event.message)}" }
            }
            val event = answer(review("base", "part"))
            check(event.status == PackageInstaller.STATUS_PENDING_USER_ACTION && sessions.trusted(event.question) != null) { "Android did not ask about a complete set: ${event.status} ${event.message}" }
            check(sessions.trusted(android.content.Intent().setClassName(fixturePackage, "$fixturePackage.CounterActivity")) == null) { "A question from an ordinary app was trusted" }
        } finally {
            handover.deleteRecursively()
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
        val outside = File(target.cacheDir, "outgoing-apks").apply { mkdirs() }
        val source = File.createTempFile("spaces-qa-source-", ".apk", outside)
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
            val sessions = InstallSession(target)
            expectRejected { sessions.create(item, item.receipt.sha256, false) }
            check(window.open()) { "Install window did not open" }
            check(window.isOpen() && importer.access() == InstallAccess.ALLOWED) { "Install still blocked: ${importer.access()}" }
            expectRejected { sessions.create(item, "0".repeat(64), false) }
            // What Spaces staged is never offered to other apps.
            expectRejected { FileProvider.getUriForFile(target, target.packageName + ".reviewed", item.file) }
            // A changed staged file must fail even with the original valid receipt.
            item.file.appendBytes(byteArrayOf(1))
            expectRejected { importer.verifyReview(item, item.receipt.sha256) }
            importer.discard(item)
            check(!item.file.exists())
            review = null
            // Re-stage untouched bytes and hand them to a real session, without committing it.
            val fresh = importer.prepare(uri)
            review = fresh
            val open = sessions.create(fresh, fresh.receipt.sha256, false)
            check(sessions.isOpen(open)) { "Session not created" }
            sessions.abandon(open)
            // Android drops an abandoned session a moment later, not at once.
            for (i in 1..50) if (sessions.isOpen(open)) Thread.sleep(200)
            check(!sessions.isOpen(open)) { "Session survived being abandoned" }
            check(window.close() && !window.isOpen()) { "Install window did not close" }
            check(importer.access() == InstallAccess.OWN_PROTECTION) { "Protection not restored" }
            expectRejected { sessions.create(fresh, fresh.receipt.sha256, false) }
            // Fixture already installed in the owned work profile by the isolation test.
            val restored = importer.restoreReview(importer.saveReview(fresh))
            check(restored == fresh) { "Pending review metadata round trip failed" }
            val invalid = importer.saveReview(fresh).apply { putString("file", "../spaces-escape.apk") }
            check(importer.restoreReview(invalid) == null) { "Unsafe saved path accepted" }
            check(importer.verifyInstalled(fresh, true) == InstallOutcome.MATCH)
            check(importer.verifyInstalled(fresh.copy(parts = listOf(StagedFile(fresh.file, fresh.receipt))), true) == InstallOutcome.MISMATCH)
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
