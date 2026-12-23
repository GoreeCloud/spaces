package com.goreecloud.spaces

import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.UserManager

internal fun Context.admin() = ComponentName(this, SpacesAdmin::class.java)
internal fun Context.policy() = getSystemService(DevicePolicyManager::class.java)
internal fun Context.role() = Guard.role(getSystemService(UserManager::class.java).isManagedProfile, policy().isProfileOwnerApp(packageName))
internal fun Context.enableOwnedProfile(): Boolean {
    if (role() != SpaceRole.OWNED_WORK) return false
    return try { policy().setProfileEnabled(admin()); runCatching { ProfileEngine(this).allowCopies() }; true } catch (_: RuntimeException) { false }
}
class SpacesAdmin : DeviceAdminReceiver() {
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        context.enableOwnedProfile()
    }
}
class ProvisionMode : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT < 31) { setResult(RESULT_CANCELED); finish(); return }
        val modes = intent.getIntegerArrayListExtra(DevicePolicyManager.EXTRA_PROVISIONING_ALLOWED_PROVISIONING_MODES)
        if (intent.action == DevicePolicyManager.ACTION_GET_PROVISIONING_MODE &&
            modes?.contains(DevicePolicyManager.PROVISIONING_MODE_MANAGED_PROFILE) == true) {
            setResult(RESULT_OK, Intent().putExtra(DevicePolicyManager.EXTRA_PROVISIONING_MODE, DevicePolicyManager.PROVISIONING_MODE_MANAGED_PROFILE))
        } else setResult(RESULT_CANCELED)
        finish()
    }
}
class ProvisionCompliance : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(if (intent.action == DevicePolicyManager.ACTION_ADMIN_POLICY_COMPLIANCE && enableOwnedProfile()) RESULT_OK else RESULT_CANCELED)
        finish()
    }
}
