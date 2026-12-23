package com.goreecloud.spaces

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import android.content.Intent
import android.app.Activity
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val engine by lazy { ProfileEngine(this) }
    private var state by mutableStateOf<ProfileState?>(null)
    private var notice by mutableStateOf("")
    private val provision = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        notice = if (it.resultCode == Activity.RESULT_OK) "Android finished setup."
        else "Provisioning canceled or not completed. Check Android settings for any partially created profile."
        refresh()
    }
    private val importer by lazy { ApkImport(this) }
    private var importReview by mutableStateOf<ImportReview?>(null)
    private var importBusy by mutableStateOf(false)
    private var installAccess by mutableStateOf(InstallAccess.UNAVAILABLE)
    private val installWindow by lazy { InstallWindow(this) }
    private var windowOpen by mutableStateOf(false)
    private suspend fun refreshAccess() {
        val (access, open) = withContext(Dispatchers.IO) {
            installWindow.reconcile()
            importer.access() to installWindow.isOpen()
        }
        installAccess = access
        windowOpen = open
    }
    private fun openInstallWindow() {
        importBusy = true
        lifecycleScope.launch {
            if (!withContext(Dispatchers.IO) { installWindow.open() }) notice = "Android did not allow the change. APK installs stay blocked."
            refreshAccess()
            importBusy = false
        }
    }
    private suspend fun endInstallWindow() {
        if (!withContext(Dispatchers.IO) { installWindow.close() }) notice = "Android did not confirm that install protection is back on. Try again."
        refreshAccess()
    }
    private var handedOff: ImportReview? = null
    private val installerResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val review = handedOff
        handedOff = null
        importBusy = true
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                if (review == null) InstallOutcome.NOT_CONFIRMED
                else try {
                    importer.verifyInstalled(review, result.resultCode == Activity.RESULT_OK)
                } catch (_: Exception) {
                    InstallOutcome.NOT_VISIBLE
                } finally {
                    runCatching { importer.discard(review) }
                }
            }
            notice = when (outcome) {
                InstallOutcome.MATCH -> "Android reported success; installed package version and signer match the review."
                InstallOutcome.MISMATCH -> "Installer reported success, but visible package metadata differs from the review."
                InstallOutcome.NOT_VISIBLE -> "Installer reported success, but installed package metadata could not be verified."
                InstallOutcome.NOT_CONFIRMED -> "Installation not confirmed. Refresh the work app list to check the outcome."
            }
            endInstallWindow()
            importBusy = false
            refresh()
        }
    }
    private val apkPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && !importBusy && importReview == null) {
            importBusy = true
            lifecycleScope.launch {
                try {
                    importReview = withContext(Dispatchers.IO) { importer.prepare(uri) }
                } catch (_: Exception) {
                    notice = "APK could not be staged or inspected. Nothing was installed."
                } finally { importBusy = false }
            }
        }
    }
    private fun cancelImport(review: ImportReview) {
        importReview = null
        importer.discard(review)
        lifecycleScope.launch { endInstallWindow() }
    }
    private fun handOff(review: ImportReview, expected: String) {
        importBusy = true
        lifecycleScope.launch {
            try {
                val request = withContext(Dispatchers.IO) { importer.installerIntent(review, expected) }
                handedOff = review
                importReview = null
                installerResult.launch(request)
                notice = "Reviewed APK handed to Android installer. Installation is not verified."
            } catch (_: Exception) {
                handedOff = null
                cancelImport(review)
                importBusy = false
                notice = "Installer unavailable or reviewed file changed. Nothing was verified as installed."
            }
        }
    }
    private val exporter by lazy { ApkExport(this) }
    private var exportSelection: ExportApp? = null
    private var exportCatalog by mutableStateOf<List<ExportApp>>(emptyList())
    private var showExport by mutableStateOf(false)
    private var exporting by mutableStateOf(false)
    private val saveApk = registerForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) { uri ->
        val chosen = exportSelection
        exportSelection = null
        if (uri != null && chosen != null) {
            exporting = true
            lifecycleScope.launch {
                notice = withContext(Dispatchers.IO) {
                    try {
                        val receipt = exporter.export(chosen, uri)
                        "Exported and read back ${receipt.bytes} bytes. SHA-256: ${receipt.sha256}. Transfer through Android's permitted file sharing, then choose APK in work Spaces."
                    } catch (_: Exception) {
                        "Export not verified. Discard the selected output if it was created or partially written."
                    }
                }
                exporting = false
            }
        } else if (uri != null) notice = "Export selection expired. Discard the empty output and choose again."
    }
    private fun refresh() {
        state = try { engine.snapshot() } catch (_: RuntimeException) { notice = "Android could not report the current profile state."; null }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        handedOff?.let { outState.putBundle("spaces.pending.install", importer.saveReview(it)) }
        super.onSaveInstanceState(outState)
    }
    override fun onResume() {
        super.onResume()
        refresh()
        lifecycleScope.launch { refreshAccess() }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        // Keeps the clock and battery readable on a light or dark page.
        enableEdgeToEdge()
        // The page reaches the bottom edge in one color, so Android's extra tint there is not needed.
        window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        // Other apps must not cover a button here. Android 11 offers no way to hide their windows.
        if (android.os.Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        // Restore only previously handed-off metadata, not permission or an install request.
        // A pending review must be selected and reviewed again after recreation.
        handedOff = savedInstanceState?.getBundle("spaces.pending.install")?.let {
            runCatching { importer.restoreReview(it) }.getOrNull()
        }
        importBusy = handedOff != null
        if (handedOff != null) notice = "Waiting for Android's installer result. No install will be retried automatically."
        lifecycleScope.launch(Dispatchers.IO) { runCatching { importer.expire() } }
        setContent {
            MaterialTheme(colorScheme = if (androidx.compose.foundation.isSystemInDarkTheme()) SpacesColors.dark else SpacesColors.light) {
                val scope = rememberCoroutineScope()
                var confirm by remember { mutableStateOf(false) }
                var pkg by remember { mutableStateOf("") }
                var target by remember { mutableStateOf<AppEntry?>(null) }
                var busy by remember { mutableStateOf(false) }
                var search by remember { mutableStateOf("") }
                var showHelp by remember { mutableStateOf(false) }
                fun runAction(action: () -> Boolean) {
                    busy = true
                    scope.launch {
                        notice = withContext(Dispatchers.IO) {
                            try { if (action()) "Android confirmed the requested operation." else "Operation not confirmed by Android." }
                            catch (_: RuntimeException) { "Operation denied or unavailable on this device." }
                        }
                        refresh(); busy = false
                    }
                }
                Surface(Modifier.fillMaxSize()) {
                    val current = state
                    Column(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues()).padding(20.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Text("Spaces", style=MaterialTheme.typography.headlineLarge)
                        Text("One device. Many spaces.", style=MaterialTheme.typography.bodyMedium)
                        Text(when(current?.role) {
                            SpaceRole.OWNED_WORK -> "Work profile · Spaces is the profile owner"
                            SpaceRole.OTHER_WORK -> "Work profile · managed by another administrator"
                            SpaceRole.PERSONAL -> "Personal environment"
                            null -> "Profile status unavailable"
                        }, style=MaterialTheme.typography.titleMedium)
                        if (notice.isNotEmpty()) Text(notice, color=MaterialTheme.colorScheme.primary)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            SecondaryButton(onClick={refresh()}, enabled=!busy) { Text("Refresh") }
                            TextButton(onClick={showHelp=true}) { Text("Support") }
                        }
                        if (busy || importBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if (current?.role == SpaceRole.PERSONAL) {
                            if (current.canOpenOther) {
                                Text("Spaces is also in your work profile. Open it there to manage that profile's apps.")
                                Button(onClick={try { engine.openOther() } catch (_: RuntimeException) { notice="Spaces could not be opened there. Use the Work tab in your app drawer." }}) { Text("Open work Spaces") }
                            } else {
                                Text("Create a separate Android work profile for independent app data. Android controls availability and consent.")
                                Button(onClick={confirm=true}, enabled=current.provision && !busy) { Text("Set up work profile") }
                                if (!current.provision) Text("Setup unavailable: Android policy or another visible profile prevents safe provisioning.")
                            }
                            SecondaryButton(onClick={
                                exporting=true
                                scope.launch {
                                    exportCatalog=withContext(Dispatchers.IO) { try { exporter.catalog() } catch (_: Exception) { emptyList() } }
                                    exporting=false; showExport=true
                                }
                            }, enabled=!exporting && !busy) { Text("Export an app APK") }
                            if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
                        } else if (current?.role == SpaceRole.OWNED_WORK) {
                            Text("Install an APK you trust into this work profile. Android verifies and confirms installation; app data is not copied.")
                            Button(onClick={
                                try {
                                    check(role()==SpaceRole.OWNED_WORK)
                                    apkPicker.launch("application/vnd.android.package-archive")
                                } catch (_: RuntimeException) { notice="APK installation is unavailable on this device." }
                            }, enabled=!busy && !importBusy && importReview == null) { Text("Choose APK") }
                            if (windowOpen) {
                                Text("APK installs are temporarily allowed in this work profile.")
                                SecondaryButton(onClick={lifecycleScope.launch { endInstallWindow() }}) { Text("Block APK installs now") }
                            }
                            if(current.affiliatedInstall) {
                            Text("Install an existing package in this affiliated profile.")
                            OutlinedTextField(value=pkg,onValueChange={pkg=it},label={Text("Package name")},singleLine=true,modifier=Modifier.fillMaxWidth())
                            Button(onClick={val name=pkg.trim(); runAction { engine.installExisting(name) }}, enabled=!busy && Guard.validPackage(pkg.trim())) { Text("Install existing package") }
                            }
                            OutlinedTextField(value=search,onValueChange={search=it},label={Text("Search managed apps")},singleLine=true,modifier=Modifier.fillMaxWidth())
                            Text("Non-system launchable apps · ${current.apps.size}",style=MaterialTheme.typography.titleSmall)
                            LazyColumn(Modifier.weight(1f)) {
                                items(current.apps.filter { it.label.contains(search,true) || it.pkg.contains(search,true) },key={it.pkg}) { app ->
                                    Row(Modifier.fillMaxWidth().padding(vertical=8.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) { Text(app.label); Text(if(app.suspended) "Suspended" else "Available",style=MaterialTheme.typography.bodySmall); Text(app.pkg,style=MaterialTheme.typography.bodySmall) }
                                        TextButton(onClick={target=app}, enabled=!busy) { Text(if(app.suspended) "Thaw" else "Freeze") }
                                    }
                                    HorizontalDivider()
                                }
                            }
                        } else Text("No administrative actions are available here.")
                    }
                }
                importReview?.let { review ->
                    var expected by remember(review) { mutableStateOf("") }
                    AlertDialog(onDismissRequest={ if(!importBusy) cancelImport(review) },
                        title={Text("Review APK before installing")},
                        text={Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())) {
                            Text("Package: ${review.pkg}")
                            Text("Version code: ${review.version} · ${review.receipt.bytes} bytes")
                            Text("SHA-256: ${review.receipt.sha256}")
                            Text("Reported signer fingerprints (not independently trusted):")
                            review.signers.forEach { Text(it,style=MaterialTheme.typography.bodySmall) }
                            OutlinedTextField(value=expected,onValueChange={expected=it},label={Text("Expected SHA-256 (optional)")})
                            Text("Compare with a trusted export receipt. Android must still verify the package and ask for installation confirmation. Package versions may be shared across profiles.")
                            when (installAccess) {
                                InstallAccess.POLICY_BLOCKED -> Text("Profile or device policy blocks APK installation. Review is available; installation is not.")
                                InstallAccess.OWN_PROTECTION -> {
                                    Text("Spaces blocks APK installs in this work profile until you allow one. The block returns after this install, or after about 10 minutes.")
                                    TextButton(onClick={openInstallWindow()},enabled=!importBusy) { Text("Allow this install") }
                                }
                                InstallAccess.PERMISSION_REQUIRED -> {
                                    Text("Installation permission is not granted. You can review without granting it.")
                                    TextButton(onClick={
                                        try {
                                            check(importer.access() == InstallAccess.PERMISSION_REQUIRED)
                                            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:"+packageName)))
                                        } catch (_: RuntimeException) { notice="Android installation settings unavailable." }
                                    },enabled=!importBusy) { Text("Open Android installation settings") }
                                }
                                InstallAccess.ALLOWED -> Text("Android allows installation requests. Confirmation is still required.")
                                else -> Text("Installation authorization unavailable.")
                            }
                        }},
                        confirmButton={TextButton(onClick={handOff(review,expected)},enabled=!importBusy && installAccess == InstallAccess.ALLOWED && ImportIntegrity.acceptsDigest(expected,review.receipt.sha256)){Text("Continue to Android")}},
                        dismissButton={TextButton(onClick={cancelImport(review)},enabled=!importBusy){Text("Cancel")}})
                }
                if (showExport) AlertDialog(onDismissRequest={showExport=false},title={Text("Export installed app APK")},text={
                    Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState())) {
                        Text("Select a non-system, single-APK app. Only its original APK is copied, not its data or accounts. Split apps are excluded. Your selected file destination may be shared or cloud-backed; use a trusted local destination.")
                        if(exportCatalog.isEmpty()) Text("No eligible readable single-APK apps found.")
                        exportCatalog.forEach { app ->
                            TextButton(onClick={
                                exportSelection=app;showExport=false
                                try { saveApk.launch("${app.pkg}-${app.version}.apk") }
                                catch (_: RuntimeException) { exportSelection=null;notice="Android file picker unavailable." }
                            }) { Column { Text(app.label);Text("${app.pkg} · ${app.bytes} bytes",style=MaterialTheme.typography.bodySmall) } }
                        }
                    }
                },confirmButton={TextButton(onClick={showExport=false}){Text("Close")}})
                if (confirm) AlertDialog(onDismissRequest={confirm=false}, title={Text("Create a work profile?")}, text={Text("Spaces will become administrator of a new work profile only. Android will ask for consent. Its screens mention an IT admin; here, that is Spaces on this phone. Removing a profile can erase its app data; this app does not remove existing profiles.")}, confirmButton={TextButton(onClick={confirm=false; try { val request=engine.provisionIntent(); if(request!=null) provision.launch(request) else notice="Provisioning is no longer available." } catch (_: RuntimeException) { notice="Android could not start provisioning." }}) { Text("Continue in Android") }}, dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
                target?.let { app -> AlertDialog(onDismissRequest={target=null},title={Text(if(app.suspended) "Thaw ${app.label}?" else "Freeze ${app.label}?")},text={Text(if(app.suspended) "Allow the app to run again." else "Suspension can interrupt notifications and background work. App data is retained by Android.")},confirmButton={TextButton(onClick={target=null;runAction { engine.suspend(app.pkg,!app.suspended) }}){Text("Confirm")}},dismissButton={TextButton(onClick={target=null}){Text("Cancel")}}) }
                val build = remember { packageManager.getPackageInfo(packageName, 0) }
                if(showHelp) AlertDialog(onDismissRequest={showHelp=false},title={Text("Support & About")},text={Column(Modifier.verticalScroll(rememberScrollState())) { Text("Spaces ${build.versionName} · build ${build.longVersionCode}\nDevelopment preview. No cloud, analytics or remote control. Work profile support varies by device. If setup fails, check Android settings; do not remove an existing profile to force setup.\nApache-2.0 · Source and issue reporting: github.com/GoreeCloud/spaces") }},confirmButton={TextButton(onClick={showHelp=false}){Text("Close")}})
            }
        }
    }
}
