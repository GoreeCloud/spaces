package com.goreecloud.spaces

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow

/** Why Android did not install an app. Only the position of a value crosses between profiles. */
internal enum class InstallProblem(val text: String) {
    CANCELED(""),
    BLOCKED("Something on this phone blocked it."),
    CONFLICT("A different version is already on this phone, with another signature or a newer number."),
    INCOMPATIBLE("It doesn’t fit this phone."),
    STORAGE("There isn’t enough free space."),
    PARTS("This app needs more files than it came with."),
    INVALID("Its files are damaged, or don’t belong together."),
    OTHER("Android didn’t say why.");

    companion object {
        fun from(status: Int, message: String?): InstallProblem = when {
            status == PackageInstaller.STATUS_FAILURE_ABORTED -> CANCELED
            message?.contains("MISSING_SPLIT") == true -> PARTS
            status == PackageInstaller.STATUS_FAILURE_BLOCKED -> BLOCKED
            status == PackageInstaller.STATUS_FAILURE_CONFLICT -> CONFLICT
            status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> INCOMPATIBLE
            status == PackageInstaller.STATUS_FAILURE_STORAGE -> STORAGE
            status == PackageInstaller.STATUS_FAILURE_INVALID -> INVALID
            else -> OTHER
        }
        /** For a number that came from the other profile. */
        fun at(position: Int): InstallProblem = entries.getOrElse(position) { CANCELED }
    }
}

internal class InstallEvent(val session: Int, val status: Int, val message: String?, val question: Intent?)
internal object InstallEvents { val flow = MutableSharedFlow<InstallEvent>(extraBufferCapacity = 16) }

/** Android reports here. Not exported, and the request that leads here names this class. */
class InstallStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        @Suppress("DEPRECATION")
        val question = intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
        InstallEvents.flow.tryEmit(InstallEvent(intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1),
            intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE), intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), question))
    }
}

/**
 * Hands every file of one app to Android together. Android checks that they belong to the same app,
 * version and signer and that none is missing, and asks the person before installing.
 */
internal class InstallSession(private val context: Context) {
    private val installer = context.packageManager.packageInstaller

    fun create(review: ImportReview, expected: String, handedOver: Boolean): Int {
        val importer = ApkImport(context, handedOver)
        check(Guard.canImportApk(context.role(), importer.access() == InstallAccess.ALLOWED, "content", handedOver))
        importer.verifyReview(review, expected)
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(review.pkg)
            setSize(review.bytes)
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            // Android must ask, even where it would trust a profile owner to install quietly.
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
            if (Build.VERSION.SDK_INT >= 33) setPackageSource(if (handedOver) PackageInstaller.PACKAGE_SOURCE_OTHER else PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                review.files.forEachIndexed { i, part ->
                    session.openWrite("part-$i.apk", 0, part.receipt.bytes).use { out ->
                        // Hashes the very bytes Android receives, so a change after the review cannot slip in.
                        val sent = part.file.inputStream().use { BoundedApkCopy.copy(it, out, part.receipt.bytes) }
                        check(sent == part.receipt) { "File changed after the review" }
                        session.fsync(out)
                    }
                }
            }
        } catch (e: Exception) {
            abandon(id)
            throw e
        }
        return id
    }
    fun commit(id: Int) {
        val report = PendingIntent.getBroadcast(context, id, Intent(context, InstallStatusReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        installer.openSession(id).use { it.commit(report.intentSender) }
    }
    fun isOpen(id: Int): Boolean = installer.getSessionInfo(id) != null
    fun abandon(id: Int) { runCatching { installer.abandonSession(id) } }

    /** Android's own question, and nothing else, may be opened from a report. */
    fun trusted(question: Intent?): Intent? = question?.takeIf {
        val target = context.packageManager.resolveActivity(it, 0)?.activityInfo?.applicationInfo
        target != null && target.flags and ApplicationInfo.FLAG_SYSTEM != 0
    }
}
