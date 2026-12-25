package com.goreecloud.spaces

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.UserManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
    fun evaluate(role: SpaceRole, blocked: Boolean, ownProtection: Boolean, allowed: Boolean, handedOver: Boolean = false): InstallAccess = when {
        !Guard.canReviewApk(role, "content", handedOver) -> InstallAccess.WRONG_PROFILE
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

internal data class StagedFile(val file: File, val receipt: ExportReceipt)

/** One app, checked and waiting. `file` is its main file and `parts` are the others, if it has any. */
internal data class ImportReview(
    val file: File,
    val pkg: String,
    val version: Long,
    val receipt: ExportReceipt,
    val signers: List<String>,
    val parts: List<StagedFile> = emptyList()
) {
    val files get() = listOf(StagedFile(file, receipt)) + parts
    val bytes get() = files.sumOf { it.receipt.bytes }
}

/** How the file presents itself. Its name and picture are its own claim, not proof. */
internal class ReviewFace(val label: String, val picture: ImageBitmap?)

/** [handedOver] is true only while Spaces in the other space is sending one app. */
internal class ApkImport(private val context: Context, private val handedOver: Boolean = false) {
    private fun mayReview(scheme: String?) = Guard.canReviewApk(context.role(), scheme, handedOver)
    fun face(review: ImportReview): ReviewFace {
        val pm = context.packageManager
        val info = pm.getPackageArchiveInfo(review.file.absolutePath, 0)?.applicationInfo?.apply {
            sourceDir = review.file.absolutePath
            publicSourceDir = review.file.absolutePath
            // Names and pictures often live in the other parts.
            splitSourceDirs = review.parts.map { it.file.absolutePath }.toTypedArray().ifEmpty { null }
            splitPublicSourceDirs = splitSourceDirs
        }
        val label = runCatching { info?.loadLabel(pm)?.toString()?.replace(Regex("\\s+"), " ")?.trim()?.take(60) }.getOrNull()
        return ReviewFace(if (label.isNullOrEmpty()) review.pkg else label, runCatching { info?.loadUnbadgedIcon(pm)?.tile(276)?.asImageBitmap() }.getOrNull())
    }
    private val folder = File(context.cacheDir, "reviewed-apks")
    fun restoreReview(saved: android.os.Bundle): ImportReview? {
        if (!mayReview("content")) return null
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
        val names = saved.getStringArrayList("part-files").orEmpty()
        val sizes = saved.getLongArray("part-bytes") ?: LongArray(0)
        val digests = saved.getStringArrayList("part-sha256").orEmpty()
        if (names.size >= Guard.MAX_PARTS || sizes.size != names.size || digests.size != names.size) return null
        val parts = names.indices.map { i ->
            val part = File(folder, names[i])
            if (!ReviewStateValidation.validName(names[i]) || !ReviewStateValidation.validReceipt(sizes[i], digests[i]) ||
                part.canonicalFile.parentFile != folder.canonicalFile) return null
            StagedFile(part, ExportReceipt(sizes[i], digests[i]))
        }
        return ImportReview(file, pkg, version, ExportReceipt(bytes, sha), signers, parts)
    }
    fun saveReview(review: ImportReview): android.os.Bundle = android.os.Bundle().apply {
        putString("file", review.file.name)
        putString("package", review.pkg)
        putLong("version", review.version)
        putLong("bytes", review.receipt.bytes)
        putString("sha256", review.receipt.sha256)
        putStringArrayList("signers", ArrayList(review.signers))
        putStringArrayList("part-files", ArrayList(review.parts.map { it.file.name }))
        putLongArray("part-bytes", review.parts.map { it.receipt.bytes }.toLongArray())
        putStringArrayList("part-sha256", ArrayList(review.parts.map { it.receipt.sha256 }))
    }
    fun discard(review: ImportReview) {
        review.files.map { it.file }.filter { it.parentFile == folder && ReviewStateValidation.validName(it.name) }.forEach { it.delete() }
    }
    // Reclaim only our expired staging files, never arbitrary cache or user documents.
    fun expire() {
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        folder.listFiles()?.filter { it.isFile && ReviewStateValidation.validName(it.name) && it.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }
    fun access(): InstallAccess = try {
        val user = context.getSystemService(UserManager::class.java)
        val unknownSources = user.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES)
        val own = unknownSources && InstallWindow(context).ownProtection()
        val blocked = (unknownSources && !own) ||
            user.hasUserRestriction(UserManager.DISALLOW_INSTALL_APPS) ||
            user.hasUserRestriction(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY)
        InstallAccessPolicy.evaluate(context.role(), blocked, own, context.packageManager.canRequestPackageInstalls(), handedOver)
    } catch (_: RuntimeException) { InstallAccess.UNAVAILABLE }
    private fun stage(uri: Uri, limit: Long): StagedFile {
        val file = File.createTempFile("spaces-", ".apk", folder)
        try {
            val receipt = context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output -> ImportIntegrity.stage(input, output, limit) }
            } ?: error("APK source unavailable")
            file.inputStream().use { BoundedApkCopy.verify(it, receipt) }
            return StagedFile(file, receipt)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
    fun prepare(uri: Uri): ImportReview = prepare(listOf(uri))
    /** The main file comes first. Android itself checks later that the other parts fit it. */
    fun prepare(uris: List<Uri>): ImportReview {
        check(uris.size in 1..Guard.MAX_PARTS && uris.distinct().size == uris.size && uris.all { mayReview(it.scheme) })
        check(folder.isDirectory || folder.mkdirs())
        val staged = mutableListOf<StagedFile>()
        try {
            for (uri in uris) staged += stage(uri, BoundedApkCopy.MAX_BYTES - staged.sumOf { it.receipt.bytes })
            val main = staged.first()
            val info = context.packageManager.getPackageArchiveInfo(main.file.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: error("Not a readable Android package")
            check(Guard.validPackage(info.packageName) && info.packageName != context.packageName)
            val certs = info.signingInfo?.apkContentsSigners.orEmpty().map {
                MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
            }.distinct().sorted()
            check(certs.isNotEmpty()) { "No signer metadata" }
            return ImportReview(main.file, info.packageName, info.longVersionCode, main.receipt, certs, staged.drop(1))
        } catch (e: Exception) {
            staged.forEach { it.file.delete() }
            throw e
        }
    }
    fun verifyReview(review: ImportReview, expected: String) {
        check(mayReview("content"))
        check(ImportIntegrity.acceptsDigest(expected, review.receipt.sha256))
        for (part in review.files) {
            check(part.file.parentFile == folder && part.file.isFile && ReviewStateValidation.validName(part.file.name) &&
                part.file.canonicalFile.parentFile == folder.canonicalFile)
            part.file.inputStream().use { BoundedApkCopy.verify(it, part.receipt) }
        }
    }
    fun verifyInstalled(review: ImportReview, resultOk: Boolean): InstallOutcome {
        if (!resultOk || !mayReview("content")) return InstallOutcome.NOT_CONFIRMED
        val info = try {
            context.packageManager.getPackageInfo(review.pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: PackageManager.NameNotFoundException) { return InstallOutcome.NOT_VISIBLE }
        val certs = info.signingInfo?.apkContentsSigners?.map {
            MessageDigest.getInstance("SHA-256").digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) }
        }
        val outcome = InstallVerification.compare(resultOk, review.version, review.signers, info.longVersionCode, certs)
        // Android's count of parts must match too.
        return if (outcome == InstallOutcome.MATCH && info.splitNames.orEmpty().size != review.parts.size) InstallOutcome.MISMATCH else outcome
    }
}
