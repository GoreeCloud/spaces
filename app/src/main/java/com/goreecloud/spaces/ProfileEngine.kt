package com.goreecloud.spaces

import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.CrossProfileApps
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.UserManager

internal enum class CopyState { IN_WORK, READY, UNAVAILABLE }
internal data class PersonalApp(val pkg: String, val label: String, val copy: CopyState, val singleFile: Boolean)
internal data class AppEntry(val pkg: String, val label: String, val suspended: Boolean)
internal data class ProfileState(val role: SpaceRole, val provision: Boolean, val canOpenOther: Boolean, val apps: List<AppEntry>, val personal: List<PersonalApp>)
/** The app's main file first, then its other parts. */
internal fun ApplicationInfo.apkFiles(): List<java.io.File> = (listOf(sourceDir) + splitSourceDirs.orEmpty()).map { java.io.File(it) }

internal class ProfileEngine(private val context: Context) {
    private val pm = context.packageManager
    private val dpm = context.policy()
    private val cross = context.getSystemService(CrossProfileApps::class.java)
    private fun eligible(): List<ApplicationInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DISABLED_COMPONENTS)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { Guard.canSuspend(context.role(), context.packageName, it.packageName,
                it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0, true) }
    /** Apps the person installed. Those that came with the phone cannot be copied and are left out. */
    private fun personal(): List<PersonalApp> {
        val inWork = cross.targetUserProfiles.singleOrNull()?.let { user ->
            context.getSystemService(LauncherApps::class.java).getActivityList(null, user).map { it.applicationInfo.packageName }.toSet()
        }.orEmpty()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { it.packageName != context.packageName && it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 }
            .map { PersonalApp(it.packageName, it.loadLabel(pm).toString(), Guard.copyState(it.packageName in inWork, it.apkFiles().let { f -> f.all { one -> one.canRead() } && Guard.canTransfer(f.map { one -> one.length() }) }), it.splitSourceDirs.isNullOrEmpty()) }
            .sortedBy { it.label.lowercase() }
    }
    fun snapshot(): ProfileState {
        val role = context.role()
        val profiles = context.getSystemService(UserManager::class.java).userProfiles
        val provision = Guard.canProvision(role,
            dpm.isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE), profiles.size > 1)
        val apps = if (role == SpaceRole.OWNED_WORK) eligible().map {
            AppEntry(it.packageName, it.loadLabel(pm).toString(), dpm.isPackageSuspended(context.admin(), it.packageName))
        }.sortedBy { it.label.lowercase() } else emptyList()
        val other = role == SpaceRole.PERSONAL && cross.targetUserProfiles.size == 1
        return ProfileState(role, provision, other, apps, if (role == SpaceRole.PERSONAL) personal() else emptyList())
    }
    fun provisionIntent(): Intent? = if (snapshot().provision)
        Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, context.admin())
        else null
    fun openOther() {
        check(context.role() != SpaceRole.OTHER_WORK)
        val user = cross.targetUserProfiles.single()
        cross.startMainActivity(android.content.ComponentName(context, MainActivity::class.java), user)
    }
    fun suspend(pkg: String, value: Boolean): Boolean {
        check(context.role() == SpaceRole.OWNED_WORK && eligible().any { it.packageName == pkg })
        val failed = dpm.setPackagesSuspended(context.admin(), arrayOf(pkg), value)
        return failed.isEmpty() && dpm.isPackageSuspended(context.admin(), pkg) == value
    }
    /** Lets this phone's personal Spaces, and only Spaces, hand an app file to Work. Android carries it across. */
    fun allowCopies() {
        if (context.role() != SpaceRole.OWNED_WORK) return
        val filter = IntentFilter(ACTION_COPY).apply { addCategory(Intent.CATEGORY_DEFAULT); addDataType(APK) }
        dpm.clearCrossProfileIntentFilters(context.admin())
        // Despite its name, this flag means: activities in Work may answer requests from Personal, and not the reverse.
        dpm.addCrossProfileIntentFilter(context.admin(), filter, DevicePolicyManager.FLAG_MANAGED_CAN_ACCESS_PARENT)
    }
    /** Android's own forwarder is named explicitly, so no other app can offer to take the file. */
    fun copyIntent(files: List<Uri>): Intent {
        check(context.role() == SpaceRole.PERSONAL && files.size in 1..Guard.MAX_PARTS && files.all { it.scheme == "content" })
        val request = Intent(ACTION_COPY).addCategory(Intent.CATEGORY_DEFAULT).setDataAndType(files.first(), APK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", files.first()).apply { files.drop(1).forEach { addItem(ClipData.Item(it)) } } }
        val forwarder = pm.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo }.single { it.packageName == "android" }
        return request.setClassName(forwarder.packageName, forwarder.name)
    }
    companion object {
        const val ACTION_COPY = "com.goreecloud.spaces.action.COPY_TO_WORK"
        private const val APK = "application/vnd.android.package-archive"
    }
}
