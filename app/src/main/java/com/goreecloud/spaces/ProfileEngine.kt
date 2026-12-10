package com.goreecloud.spaces

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.CrossProfileApps
import android.content.pm.PackageManager
import android.os.UserManager

internal data class AppEntry(val pkg: String, val label: String, val suspended: Boolean)
internal data class ProfileState(val role: SpaceRole, val provision: Boolean, val canOpenOther: Boolean, val affiliatedInstall: Boolean, val apps: List<AppEntry>)
internal class ProfileEngine(private val context: Context) {
    private val pm = context.packageManager
    private val dpm = context.policy()
    private val cross = context.getSystemService(CrossProfileApps::class.java)
    private fun eligible(): List<ApplicationInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DISABLED_COMPONENTS)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { Guard.canSuspend(context.role(), context.packageName, it.packageName,
                it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0, true) }
    fun snapshot(): ProfileState {
        val role = context.role()
        val profiles = context.getSystemService(UserManager::class.java).userProfiles
        val provision = Guard.canProvision(role,
            dpm.isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE), profiles.size > 1)
        val apps = if (role == SpaceRole.OWNED_WORK) eligible().map {
            AppEntry(it.packageName, it.loadLabel(pm).toString(), dpm.isPackageSuspended(context.admin(), it.packageName))
        }.sortedBy { it.label.lowercase() } else emptyList()
        return ProfileState(role, provision, role == SpaceRole.PERSONAL && cross.targetUserProfiles.size == 1, role == SpaceRole.OWNED_WORK && dpm.isAffiliatedUser, apps)
    }
    fun provisionIntent(): Intent? = if (snapshot().provision)
        Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, context.admin())
        else null
    fun openOther() {
        check(context.role() == SpaceRole.PERSONAL)
        val user = cross.targetUserProfiles.single()
        cross.startMainActivity(android.content.ComponentName(context, MainActivity::class.java), user)
    }
    fun suspend(pkg: String, value: Boolean): Boolean {
        check(context.role() == SpaceRole.OWNED_WORK && eligible().any { it.packageName == pkg })
        val failed = dpm.setPackagesSuspended(context.admin(), arrayOf(pkg), value)
        return failed.isEmpty() && dpm.isPackageSuspended(context.admin(), pkg) == value
    }
    fun installExisting(pkg: String): Boolean {
        check(Guard.canInstallExisting(context.role(), dpm.isAffiliatedUser, context.packageName, pkg))
        return dpm.installExistingPackage(context.admin(), pkg)
    }
}
