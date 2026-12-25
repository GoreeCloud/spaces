package com.goreecloud.spaces

import android.app.admin.DevicePolicyManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.CrossProfileApps
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.UserManager

internal enum class CopyState { IN_WORK, READY, UNAVAILABLE }
/** How a freeze of the whole group went. */
internal class GroupFreeze(val frozen: Set<String>, val failed: Int) {
    fun words() = when {
        failed > 0 -> "Android did not freeze ${count(failed)}."
        frozen.isEmpty() -> "Nothing to freeze right now."
        else -> if (frozen.size == 1) "1 app is frozen." else "${frozen.size} apps are frozen."
    }
}
internal data class PersonalApp(val pkg: String, val label: String, val copy: CopyState, val singleFile: Boolean)
internal data class AppEntry(val pkg: String, val label: String, val frozen: Boolean, val builtIn: Boolean = false)
/** An app that came with the phone. */
internal data class BuiltInApp(val pkg: String, val label: String, val inWork: Boolean)
internal data class ProfileState(val role: SpaceRole, val provision: Boolean, val canOpenOther: Boolean, val apps: List<AppEntry>, val personal: List<PersonalApp>)
/** The app's main file first, then its other parts. */
internal fun ApplicationInfo.apkFiles(): List<java.io.File> = (listOf(sourceDir) + splitSourceDirs.orEmpty()).map { java.io.File(it) }

internal class ProfileEngine(private val context: Context) {
    private val pm = context.packageManager
    private val dpm = context.policy()
    private val cross = context.getSystemService(CrossProfileApps::class.java)
    /** Frozen apps only show up when removed ones are asked for too. This tells the two apart. */
    private fun ApplicationInfo.here() = flags and ApplicationInfo.FLAG_INSTALLED != 0
    private fun eligible(): List<ApplicationInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.MATCH_UNINSTALLED_PACKAGES)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { it.here() && Guard.canFreeze(context.role(), context.packageName, it.packageName,
                it.system() && it.packageName !in added(), true) }
    private fun ApplicationInfo.system() = flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    /** Built-in apps that the person added. Others came with Work, and Spaces leaves them alone. */
    private fun added(): Set<String> = notes.getStringSet("added", null).orEmpty()
    private val notes = context.getSharedPreferences("built-in", Context.MODE_PRIVATE)
    /** Apps the person installed. Those that came with the phone cannot be copied and are left out. */
    private fun personal(): List<PersonalApp> {
        val work = cross.targetUserProfiles.singleOrNull()
        val launcher = context.getSystemService(LauncherApps::class.java)
        fun inWork(pkg: String) = work != null && runCatching { launcher.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES, work) }.getOrNull()?.here() == true
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { it.packageName != context.packageName && it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 }
            .map { PersonalApp(it.packageName, it.loadLabel(pm).toString(), Guard.copyState(inWork(it.packageName), it.apkFiles().let { f -> f.all { one -> one.canRead() } && Guard.canTransfer(f.map { one -> one.length() }) }), it.splitSourceDirs.isNullOrEmpty()) }
            .sortedBy { it.label.lowercase() }
    }
    fun snapshot(): ProfileState {
        val role = context.role()
        val profiles = context.getSystemService(UserManager::class.java).userProfiles
        val provision = Guard.canProvision(role,
            dpm.isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE), profiles.size > 1)
        val apps = if (role == SpaceRole.OWNED_WORK) eligible().map {
            AppEntry(it.packageName, it.loadLabel(pm).toString(), frozen(it.packageName), it.system())
        }.sortedBy { it.label.lowercase() } else emptyList()
        val other = role == SpaceRole.PERSONAL && cross.targetUserProfiles.size == 1
        return ProfileState(role, provision, other, apps, if (role == SpaceRole.PERSONAL) personal() else emptyList())
    }
    fun provisionIntent(): Intent? = if (snapshot().provision)
        Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, context.admin())
        else null
    /** Waits for Android to finish. Some phones hand setup to Google's own app, whose answer can be wrong or early. */
    fun setupResult(reported: Boolean): SetupResult {
        val began = android.os.SystemClock.elapsedRealtime()
        while (true) {
            val others = context.getSystemService(UserManager::class.java).userProfiles.size > 1
            Guard.setupResult(cross.targetUserProfiles.size == 1, others, reported, android.os.SystemClock.elapsedRealtime() - began)?.let { return it }
            Thread.sleep(500)
        }
    }
    fun openOther() {
        check(context.role() != SpaceRole.OTHER_WORK)
        val user = cross.targetUserProfiles.single()
        cross.startMainActivity(android.content.ComponentName(context, MainActivity::class.java), user)
    }
    /** Android leaves most of the phone's own apps out of a new Work. */
    fun builtIn(): List<BuiltInApp> = if (context.role() != SpaceRole.OWNED_WORK) emptyList() else
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_UNINSTALLED_PACKAGES)
            .map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }.filter { it.system() && it.packageName != context.packageName }
            .map { BuiltInApp(it.packageName, it.loadLabel(pm).toString(), it.here()) }.sortedBy { it.label.lowercase() }
    fun addBuiltIn(pkg: String): Boolean {
        val app = builtIn().firstOrNull { it.pkg == pkg }
        check(Guard.canAddBuiltIn(context.role(), context.packageName, pkg, app != null, app?.inWork == true))
        dpm.enableSystemApp(context.admin(), pkg)
        if (builtIn().none { it.pkg == pkg && it.inWork }) return false
        return notes.edit().putStringSet("added", added() + pkg).commit()
    }
    /** Versions before 0.1.0-dev.10 only suspended an app, which could leave it working in the background. */
    private fun suspended(pkg: String) = runCatching { dpm.isPackageSuspended(context.admin(), pkg) }.getOrDefault(false)
    private fun frozen(pkg: String) = dpm.isApplicationHidden(context.admin(), pkg) || suspended(pkg)
    /** Android stops a hidden app and keeps its data. Nothing can start it until it is shown again. */
    fun freeze(pkg: String, value: Boolean): Boolean {
        check(context.role() == SpaceRole.OWNED_WORK && eligible().any { it.packageName == pkg })
        dpm.setApplicationHidden(context.admin(), pkg, value)
        if (!value && suspended(pkg)) dpm.setPackagesSuspended(context.admin(), arrayOf(pkg), false)
        return dpm.isApplicationHidden(context.admin(), pkg) == value && (value || !suspended(pkg))
    }
    /** Freezes every app of the group that is not frozen yet, except [spare]. */
    fun freezeGroup(spare: Set<String> = emptySet()): GroupFreeze {
        check(context.role() == SpaceRole.OWNED_WORK)
        val members = FreezePlan(context).group
        val (done, failed) = eligible().map { it.packageName }.filter { it in members && it !in spare && !frozen(it) }
            .partition { runCatching { freeze(it, true) }.getOrDefault(false) }
        return GroupFreeze(done.toSet(), failed.size)
    }
    fun thawGroup() {
        check(context.role() == SpaceRole.OWNED_WORK)
        val members = FreezePlan(context).group
        eligible().map { it.packageName }.filter { it in members && frozen(it) }.forEach { runCatching { freeze(it, false) } }
    }
    fun widgetState(): WidgetState {
        check(context.role() == SpaceRole.OWNED_WORK)
        val plan = FreezePlan(context)
        val here = eligible().filter { it.packageName in plan.group }.sortedBy { it.loadLabel(pm).toString().lowercase() }.map { it.packageName }
        return WidgetState(here.size, here.count { !frozen(it) }, if (plan.icons) here.take(3) else emptyList())
    }
    fun more(pkg: String): MoreState {
        check(context.role() == SpaceRole.OWNED_WORK)
        val widgets = context.getSystemService(android.appwidget.AppWidgetManager::class.java).getInstalledProvidersForPackage(pkg, android.os.Process.myUserHandle())
        return MoreState(widgets.isNotEmpty(), pkg in dpm.getCrossProfileWidgetProviders(context.admin()), pkg in dpm.getCrossProfilePackages(context.admin()))
    }
    fun allowWidgets(pkg: String, value: Boolean): Boolean {
        check(context.role() == SpaceRole.OWNED_WORK && eligible().any { it.packageName == pkg })
        if (value) dpm.addCrossProfileWidgetProvider(context.admin(), pkg) else dpm.removeCrossProfileWidgetProvider(context.admin(), pkg)
        return more(pkg).widgets == value
    }
    /** Only makes it possible. Android still asks the person before the two copies may talk. */
    fun allowConnection(pkg: String, value: Boolean): Boolean {
        check(context.role() == SpaceRole.OWNED_WORK && eligible().any { it.packageName == pkg })
        val now = dpm.getCrossProfilePackages(context.admin())
        dpm.setCrossProfilePackages(context.admin(), if (value) now + pkg else now - pkg)
        return more(pkg).connected == value
    }
    /** Android's own forwarder is named explicitly, so no other app can offer to take the files. */
    private fun forwarded(request: Intent): Intent {
        val forwarder = pm.queryIntentActivities(request, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo }.single { it.packageName == "android" }
        return request.setClassName(forwarder.packageName, forwarder.name)
    }
    /** Hands one app to Spaces in the other space. */
    fun copyIntent(files: List<Uri>): Intent {
        val role = context.role()
        check(role != SpaceRole.OTHER_WORK && files.size in 1..Guard.MAX_PARTS && files.all { it.scheme == "content" })
        return forwarded(Intent(if (role == SpaceRole.PERSONAL) ACTION_COPY else ACTION_COPY_BACK).addCategory(Intent.CATEGORY_DEFAULT).setDataAndType(files.first(), APK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("", files.first()).apply { files.drop(1).forEach { addItem(ClipData.Item(it)) } } })
    }
    fun paymentIntent(on: Boolean): Intent {
        check(context.role() == SpaceRole.OWNED_WORK)
        return forwarded(Intent(PaymentSwitch.ACTION).addCategory(Intent.CATEGORY_DEFAULT).putExtra(PaymentSwitch.ON, on))
    }
    companion object {
        const val ACTION_COPY = "com.goreecloud.spaces.action.COPY_TO_WORK"
        const val ACTION_COPY_BACK = "com.goreecloud.spaces.action.COPY_TO_PERSONAL"
        private const val APK = "application/vnd.android.package-archive"
    }
}
