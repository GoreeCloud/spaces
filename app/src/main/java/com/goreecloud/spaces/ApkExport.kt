package com.goreecloud.spaces

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal data class ExportApp(val pkg: String, val label: String, val version: Long, val bytes: Long)
internal data class ExportReceipt(val bytes: Long, val sha256: String)

internal object BoundedApkCopy {
    const val MAX_BYTES = 512L * 1024 * 1024
    fun copy(input: InputStream, output: OutputStream, expected: Long): ExportReceipt {
        require(expected in 1..MAX_BYTES)
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var count = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            check(n > 0 && count + n <= expected) { "Source size changed" }
            output.write(buffer, 0, n)
            digest.update(buffer, 0, n)
            count += n
        }
        check(count == expected) { "Incomplete source" }
        output.flush()
        return ExportReceipt(count, digest.digest().joinToString("") { "%02x".format(it) })
    }
    fun verify(input: InputStream, receipt: ExportReceipt) {
        val sink = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {}
        }
        check(copy(input, sink, receipt.bytes) == receipt) { "Destination digest differs" }
    }
}

/** Checked copies of one app's files, waiting for Work to take them. The main file comes first. */
internal class OutgoingCopy(val pkg: String, val label: String, val folder: File, val uris: List<Uri>)

internal class ApkExport(private val context: Context) {
    private val outgoing = File(context.cacheDir, "outgoing-apks")
    private fun copyable(pkg: String): ApplicationInfo = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES).also {
        // A frozen app is still here. One that was removed is not.
        check(it.flags and ApplicationInfo.FLAG_INSTALLED != 0)
        check(Guard.canCopy(context.role(), context.packageName, it.packageName, it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0))
    }
    /** Changes whenever the app is updated, so files from two versions cannot be mixed. */
    private fun state(info: ApplicationInfo) = Pair(pm.getPackageInfo(info.packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES).let { it.longVersionCode to it.lastUpdateTime }, info.apkFiles().map { it.path to it.length() })
    fun stage(pkg: String): OutgoingCopy {
        val info = copyable(pkg)
        val before = state(info)
        val sources = info.apkFiles()
        check(Guard.canTransfer(sources.map { it.length() }))
        check(outgoing.isDirectory || outgoing.mkdirs())
        val folder = java.nio.file.Files.createTempDirectory(outgoing.toPath(), "spaces-").toFile()
        try {
            val files = sources.mapIndexed { i, source ->
                val file = File(folder, "part-$i.apk")
                val receipt = source.inputStream().use { from -> file.outputStream().use { to -> BoundedApkCopy.copy(from, to, source.length()) } }
                file.inputStream().use { BoundedApkCopy.verify(it, receipt) }
                file
            }
            check(state(copyable(pkg)) == before) { "App changed while copying" }
            return OutgoingCopy(pkg, info.loadLabel(pm).toString(), folder, files.map { FileProvider.getUriForFile(context, context.packageName + ".reviewed", it) })
        } catch (e: Exception) {
            folder.deleteRecursively()
            throw e
        }
    }
    fun discard(copy: OutgoingCopy) {
        copy.uris.forEach { context.revokeUriPermission(it, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        copy.folder.deleteRecursively()
    }
    /** Clears copies left behind by a crash. */
    fun expire() {
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        outgoing.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
    }
    private val pm = context.packageManager
    private fun eligible(): List<ApplicationInfo> {
        if (context.role() != SpaceRole.PERSONAL) return emptyList()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { Guard.canExport(context.role(), context.packageName, it.packageName,
                it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                !it.splitSourceDirs.isNullOrEmpty()) }
    }
    private fun inspect(info: ApplicationInfo): ExportApp? {
        val file = File(info.sourceDir)
        val size = file.length()
        if (!file.isFile || !file.canRead() || size !in 1..BoundedApkCopy.MAX_BYTES) return null
        return ExportApp(info.packageName, info.loadLabel(pm).toString(),
            pm.getPackageInfo(info.packageName, 0).longVersionCode, size)
    }
    fun catalog(): List<ExportApp> = eligible().mapNotNull { info ->
        try { inspect(info) } catch (_: Exception) { null }
    }.sortedBy { it.label.lowercase() }
    fun export(selection: ExportApp, destination: Uri): ExportReceipt {
        check(context.role() == SpaceRole.PERSONAL && destination.scheme == "content")
        val info = eligible().single { it.packageName == selection.pkg }
        check(inspect(info) == selection) { "App changed; choose it again" }
        val source = File(info.sourceDir)
        val before = source.lastModified()
        val receipt = source.inputStream().use { input ->
            context.contentResolver.openOutputStream(destination, "wt")?.use { output ->
                BoundedApkCopy.copy(input, output, selection.bytes)
            } ?: error("Destination unavailable")
        }
        check(source.lastModified() == before && source.length() == selection.bytes &&
            eligible().singleOrNull { it.packageName == selection.pkg }?.let { inspect(it) } == selection) {
            "App changed during export; discard the destination"
        }
        context.contentResolver.openInputStream(destination)?.use {
            BoundedApkCopy.verify(it, receipt)
        } ?: error("Destination cannot be read back")
        return receipt
    }
}
