package com.goreecloud.spaces

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal object ImportIntegrity {
    fun stage(input: InputStream, output: OutputStream, limit: Long = BoundedApkCopy.MAX_BYTES): ExportReceipt {
        require(limit in 1..BoundedApkCopy.MAX_BYTES)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var count = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            check(n > 0 && count + n <= limit) { "APK exceeds size limit" }
            output.write(buffer, 0, n)
            digest.update(buffer, 0, n)
            count += n
        }
        check(count > 0) { "Empty APK" }
        output.flush()
        return ExportReceipt(count, digest.digest().joinToString("") { "%02x".format(it) })
    }
    fun acceptsDigest(expected: String, observed: String): Boolean {
        val cleaned = expected.trim()
        return cleaned.isEmpty() || (Regex("[0-9a-fA-F]{64}").matches(cleaned) && cleaned.equals(observed, true))
    }
}

/** OWN_PROTECTION is the default restriction Spaces itself holds; POLICY_BLOCKED belongs to someone else. */
internal enum class InstallAccess { WRONG_PROFILE, POLICY_BLOCKED, OWN_PROTECTION, PERMISSION_REQUIRED, ALLOWED, UNAVAILABLE }
internal object InstallAccessPolicy {
    fun evaluate(role: SpaceRole, blocked: Boolean, ownProtection: Boolean, allowed: Boolean): InstallAccess = when {
        role != SpaceRole.OWNED_WORK -> InstallAccess.WRONG_PROFILE
        blocked -> InstallAccess.POLICY_BLOCKED
        ownProtection -> InstallAccess.OWN_PROTECTION
        allowed -> InstallAccess.ALLOWED
        else -> InstallAccess.PERMISSION_REQUIRED
    }
}

internal enum class InstallOutcome { MATCH, MISMATCH, NOT_VISIBLE, NOT_CONFIRMED }

internal object InstallVerification {
    fun compare(resultOk: Boolean, expectedVersion: Long, expectedSigners: List<String>,
                actualVersion: Long?, actualSigners: List<String>?): InstallOutcome {
        if (!resultOk) return InstallOutcome.NOT_CONFIRMED
        if (actualVersion == null || actualSigners == null) return InstallOutcome.NOT_VISIBLE
        return if (expectedVersion == actualVersion && expectedSigners.isNotEmpty() &&
            expectedSigners.toSet() == actualSigners.toSet()) InstallOutcome.MATCH else InstallOutcome.MISMATCH
    }
}

internal object ReviewStateValidation {
    fun validName(name: String) = name.length <= 128 &&
        Regex("spaces-[A-Za-z0-9_-]+[.]apk").matches(name)
    fun validReceipt(bytes: Long, sha256: String) =
        bytes in 1..BoundedApkCopy.MAX_BYTES && Regex("[0-9a-f]{64}").matches(sha256)
    fun validSigners(signers: List<String>) = signers.size in 1..32 &&
        signers.distinct().size == signers.size && signers.all { Regex("[0-9a-f]{64}").matches(it) }
}

internal data class ImportReview(
    val file: File,
    val pkg: String,
    val version: Long,
    val receipt: ExportReceipt,
    val signers: List<String>
)

/** How the file presents itself. Its name and picture are its own claim, not proof. */
internal class ReviewFace(val label: String, val picture: ImageBitmap?)

internal class ApkImport(private val context: Context) {
    fun face(review: ImportReview): ReviewFace {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(review.file.absolutePath, 0)?.applicationInfo?.apply {
            sourceDir = review.file.absolutePath
            publicSourceDir = review.file.absolutePath
        }
        val label = runCatching { info?.loadLabel(pm)?.toString()?.replace(Regex("\\s+"), " ")?.trim()?.take(60) }.getOrNull()
        return ReviewFace(if (label.isNullOrEmpty()) review.pkg else label, runCatching { info?.loadUnbadgedIcon(pm)?.tile(276)?.asImageBitmap() }.getOrNull())
    }
    private val folder = File(context.cacheDir, "reviewed-apks")
    fun restoreReview(saved: android.os.Bundle): ImportReview? {
        if (context.role() != SpaceRole.OWNED_WORK) return null
        val name = saved.getString("file") ?: return null
        val pkg = saved.getString("package") ?: return null
        val version = saved.getLong("version", -1)
        val bytes = saved.getLong("bytes", -1)
        val sha = saved.getString("sha256") ?: return null
        val signers = saved.getStringArrayList("signers") ?: return null
        if (!ReviewStateValidation.validName(name) || !Guard.validPackage(pkg) ||
            pkg == context.packageName || version < 0 ||
            !ReviewStateValidation.validReceipt(bytes, sha) ||
            !ReviewStateValidation.validSigners(signers)) return null
        val file = File(folder, name)
        // The installer may have already consumed the file; preserve metadata
        // for the returned result, but never restore an installable URI automatically.
        if (file.canonicalFile.parentFile != folder.canonicalFile) return null
        return ImportReview(file, pkg, version, ExportReceipt(bytes, sha), signers)
    }
    fun saveReview(review: ImportReview): android.os.Bundle = android.os.Bundle().apply {
        putString("file", review.file.name)
        putString("package", review.pkg)
        putLong("version", review.version)
        putLong("bytes", review.receipt.bytes)
        putString("sha256", review.receipt.sha256)
        putStringArrayList("signers", ArrayList(review.signers))
    }
    fun discard(review: ImportReview) {
        if (review.file.parentFile == folder && ReviewStateValidation.validName(review.file.name)) {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".reviewed", review.file)
            context.revokeUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            review.file.delete()
        }
    }
    // Reclaim only our expired staging files, never arbitrary cache or user documents.
    fun expire() {
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        folder.listFiles()?.filter { it.isFile && ReviewStateValidation.validName(it.name) && it.lastModified() < cutoff }
            ?.forEach {
                val uri = FileProvider.getUriForFile(context, context.packageName + ".reviewed", it)
                context.revokeUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                it.delete()
            }
    }
    fun access(): InstallAccess = try {
        val user = context.getSystemService(UserManager::class.java)
        val unknownSources = user.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        val own = unknownSources && InstallWindow(context).ownProtection()
        val blocked = (unknownSources && !own) ||
            user.hasUserRestriction(UserManager.DISALLOW_INSTALL_APPS) ||
            user.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
        InstallAccessPolicy.evaluate(context.role(), blocked, own, context.packageManager.canRequestPackageInstalls())
    } catch (_: RuntimeException) { InstallAccess.UNAVAILABLE }
    fun prepare(uri: Uri): ImportReview {
        check(Guard.canReviewApk(context.role(), uri.scheme))
        check(folder.isDirectory || folder.mkdirs())
        val file = File.createTempFile("spaces-", ".apk", folder)
        try {
            val receipt = context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> ImportIntegrity.stage(input, output) }
            } ?: error("APK source unavailable")
            file.inputStream().use { BoundedApkCopy.verify(it, receipt) }
            val info = context.packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: error("Not a readable Android package")
            check(Guard.validPackage(info.packageName) && info.packageName != context.packageName)
            val certs = info.signingInfo?.apkContentsSigners.orEmpty().map {
                MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
            }.distinct().sorted()
            check(certs.isNotEmpty()) { "No signer metadata" }
            return ImportReview(file, info.packageName, info.longVersionCode, receipt, certs)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
    fun verifyReview(review: ImportReview, expected: String) {
        check(Guard.canReviewApk(context.role(), "content"))
        check(review.file.parentFile == folder && review.file.isFile &&
            ReviewStateValidation.validName(review.file.name) &&
            review.file.canonicalFile.parentFile == folder.canonicalFile)
        check(ImportIntegrity.acceptsDigest(expected, review.receipt.sha256))
        review.file.inputStream().use { BoundedApkCopy.verify(it, review.receipt) }
    }
    fun reviewedUri(review: ImportReview, expected: String): Uri {
        check(Guard.canImportApk(context.role(), access() == InstallAccess.ALLOWED, "content"))
        verifyReview(review, expected)
        check(access() == InstallAccess.ALLOWED)
        return FileProvider.getUriForFile(context, context.packageName + ".reviewed", review.file)
    }
    fun verifyInstalled(review: ImportReview, resultOk: Boolean): InstallOutcome {
        if (!resultOk || context.role() != SpaceRole.OWNED_WORK) return InstallOutcome.NOT_CONFIRMED
        val info = try {
            context.packageManager.getPackageInfo(review.pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: PackageManager.NameNotFoundException) { return InstallOutcome.NOT_VISIBLE }
        val certs = info.signingInfo?.apkContentsSigners?.map {
            MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
        }
        return InstallVerification.compare(resultOk, review.version, review.signers, info.longVersionCode, certs)
    }
    fun installerIntent(review: ImportReview, expected: String): Intent {
        val uri = reviewedUri(review, expected)
        val request = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val candidates = context.packageManager.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 }
            .distinctBy { it.activityInfo.packageName }
        check(candidates.size == 1) { "No unique system installer" }
        val installer = candidates.single().activityInfo
        return request.setClassName(installer.packageName, installer.name)
            .putExtra(Intent.EXTRA_RETURN_RESULT, true)
    }
}
