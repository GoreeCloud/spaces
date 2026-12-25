package com.goreecloud.spaces

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.app.admin.PackagePolicy
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.nfc.cardemulation.HostApduService
import android.os.Build
import android.os.Bundle

internal data class CrossingState(val share: Boolean = false, val files: Boolean = false, val contacts: Boolean = false, val payments: Boolean = false)

/**
 * What may pass between Personal and Work. Everything starts off. Android carries each thing across, asks the
 * person which app to use, and passes on only what they picked. Android's own defaults are left as they are.
 */
internal class Crossings(private val context: Context) {
    private val notes = context.getSharedPreferences("crossings", Context.MODE_PRIVATE)
    private val dpm = context.policy()
    val state get() = CrossingState(notes.getBoolean("share", false), notes.getBoolean("files", false), notes.getBoolean("contacts", false), notes.getBoolean("payments", false))

    fun save(next: CrossingState) {
        check(context.role() == SpaceRole.OWNED_WORK)
        notes.edit().putBoolean("share", next.share).putBoolean("files", next.files).putBoolean("contacts", next.contacts).putBoolean("payments", next.payments).commit()
        apply()
    }
    /** Makes Android's rules match what was chosen. Safe to repeat. */
    fun apply() {
        if (context.role() != SpaceRole.OWNED_WORK) return
        val now = state
        dpm.clearCrossProfileIntentFilters(context.admin())
        // Despite their names, these flags mean: activities in Work may answer requests from Personal, and the reverse.
        add(app(ProfileEngine.ACTION_COPY), DevicePolicyManager.FLAG_MANAGED_CAN_ACCESS_PARENT)
        add(app(ProfileEngine.ACTION_COPY_BACK), DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED)
        add(IntentFilter(PaymentSwitch.ACTION).apply { addCategory(Intent.CATEGORY_DEFAULT) }, DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED)
        if (now.share) {
            add(typed(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE), BOTH)
            add(IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT); addCategory(Intent.CATEGORY_BROWSABLE); addDataScheme("https"); addDataScheme("http")
            }, BOTH)
        }
        if (now.files) add(typed(Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT, Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE) }, BOTH)
        contacts(now.contacts)
        FreezeWidget.follow(context)
    }
    private fun contacts(allowed: Boolean) {
        if (Build.VERSION.SDK_INT >= 34) {
            // The older calls below still let the phone's own apps see Work contacts here. An empty list lets nobody.
            val rule = if (allowed) null else PackagePolicy(PackagePolicy.PACKAGE_POLICY_ALLOWLIST, emptySet())
            dpm.managedProfileContactsAccessPolicy = rule
            dpm.managedProfileCallerIdAccessPolicy = rule
        } else {
            @Suppress("DEPRECATION") dpm.setCrossProfileContactsSearchDisabled(context.admin(), !allowed)
            @Suppress("DEPRECATION") dpm.setCrossProfileCallerIdDisabled(context.admin(), !allowed)
        }
    }
    private fun add(filter: IntentFilter, way: Int) = dpm.addCrossProfileIntentFilter(context.admin(), filter, way)
    private fun app(action: String) = IntentFilter(action).apply { addCategory(Intent.CATEGORY_DEFAULT); addDataType("application/vnd.android.package-archive") }
    private fun typed(vararg actions: String) = IntentFilter().apply { actions.forEach(::addAction); addCategory(Intent.CATEGORY_DEFAULT); addDataType("*/*") }
    private companion object {
        const val BOTH = DevicePolicyManager.FLAG_MANAGED_CAN_ACCESS_PARENT or DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED
    }
}

/**
 * Turns the stand-in below on or off in Personal, when Spaces in Work asks. The caller needs Spaces' own signature.
 * Nothing is shown, because the person just made the choice in Work.
 */
class PaymentSwitch : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val done = role() == SpaceRole.PERSONAL && intent.action == ACTION && runCatching {
            val on = intent.getBooleanExtra(ON, false)
            packageManager.setComponentEnabledSetting(ComponentName(this, PaymentStandIn::class.java),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
        }.isSuccess
        setResult(if (done) RESULT_OK else RESULT_CANCELED)
        finish()
    }
    internal companion object {
        const val ACTION = "com.goreecloud.spaces.action.PAYMENT_STAND_IN"
        const val ON = "on"
    }
}

/**
 * Cannot pay. Some phones only offer a payment app in Work when Personal has one too, so this fills that place.
 * It answers every request from a payment terminal with "not supported" and keeps nothing.
 */
class PaymentStandIn : HostApduService() {
    override fun processCommandApdu(command: ByteArray?, extras: Bundle?): ByteArray = byteArrayOf(0x6A.toByte(), 0x81.toByte())
    override fun onDeactivated(reason: Int) = Unit
}
