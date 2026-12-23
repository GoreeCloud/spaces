package com.goreecloud.spaces

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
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

/** A checked copy of one app's file, waiting for Work to take it. */
internal class OutgoingCopy(val app: ExportApp, val file: File, val uri: Uri)

internal class ApkExport(private val context: Context) {
    private val outgoing = File(context.cacheDir, "outgoing-apks")
    fun stage(pkg: String): OutgoingCopy {
        check(context.role() == SpaceRole.PERSONAL)
        val info = eligible().single { it.packageName == pkg }
        val selection = checkNotNull(inspect(info))
        check(outgoing.isDirectory || outgoing.mkdirs())
        val file = File.createTempFile("spaces-", ".apk", outgoing)
        try {
            val receipt = File(info.sourceDir).inputStream().use { i -> file.outputStream().use { o -> BoundedApkCopy.copy(i, o, selection.bytes) } }
            check(eligible().singleOrNull { it.packageName == pkg }?.let { inspect(it) } == selection) { "App changed while copying" }
            file.inputStream().use { BoundedApkCopy.verify(it, receipt) }
            return OutgoingCopy(selection, file, FileProvider.getUriForFile(context, context.packageName + ".reviewed", file))
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
    fun discard(copy: OutgoingCopy) {
        context.revokeUriPermission(copy.uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        copy.file.delete()
    }
    /** Clears copies left behind by a crash. */
    fun expire() {
        val cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000
        outgoing.listFiles()?.filter { it.isFile && it.lastModified() < cutoff }?.forEach { it.delete() }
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
