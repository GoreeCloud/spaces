package com.goreecloud.spaces

import android.app.Activity
import android.app.UiModeManager
import android.content.Intent
import android.graphics.Color as WindowColor
import android.graphics.drawable.ColorDrawable
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Route { HOME, SETUP, SETTINGS, HELP, ABOUT, BUILT_IN }
private class Notice(val text: String, val action: String? = null, val run: () -> Unit = {})

/**
 * Each profile runs its own copy of this screen: Personal on one side, Work on the other.
 * Personal can also open it in Work through ReceiveCopy, to bring over one app.
 */
class MainActivity : ComponentActivity() {
    private val engine by lazy { ProfileEngine(this) }
    private val importer by lazy { ApkImport(this) }
    private val exporter by lazy { ApkExport(this) }
    private val installWindow by lazy { InstallWindow(this) }
    private val prefs by lazy { getSharedPreferences("look", MODE_PRIVATE) }

    private var state by mutableStateOf<ProfileState?>(null)
    private var builtIn by mutableStateOf<List<BuiltInApp>>(emptyList())
    private var notice by mutableStateOf<Notice?>(null)
    private var route by mutableStateOf(Route.HOME)
    private var setupLater by mutableStateOf(false)
    private var busy by mutableStateOf(false)
    private var appearance by mutableIntStateOf(0)

    private var importReview by mutableStateOf<ImportReview?>(null)
    private var face by mutableStateOf<ReviewFace?>(null)
    private var installAccess by mutableStateOf(InstallAccess.UNAVAILABLE)
    private var windowOpen by mutableStateOf(false)
    private var handedOff: ImportReview? = null
    private var sessionId = -1
    /** Android's unanswered question, so it can be asked again if its window disappears. */
    private var question: Intent? = null
    private val sessions by lazy { InstallSession(this) }
    /** True when Personal opened this screen to copy one app. It closes when that is over. */
    private var receiving by mutableStateOf(false)
    private var outgoing: OutgoingCopy? = null
    private var saveSelection: ExportApp? = null

    private fun say(text: String, action: String? = null, run: () -> Unit = {}) { notice = Notice(text, action, run) }

    private fun refresh() {
        lifecycleScope.launch {
            state = withContext(Dispatchers.IO) { try { engine.snapshot() } catch (_: RuntimeException) { null } }
            if (route == Route.BUILT_IN) builtIn = withContext(Dispatchers.IO) { runCatching { engine.builtIn() }.getOrDefault(emptyList()) }
            if (state == null) say("Android could not report the state of this space.")
        }
    }

    // --- Setting up Work ---

    private val provision = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) { say("Work is ready."); route = Route.HOME }
        else say("Setup didn’t finish. If a work profile appeared anyway, you can remove it in Android’s settings.")
        refresh()
    }
    private fun setUp() {
        try {
            val request = engine.provisionIntent()
            if (request != null) provision.launch(request) else { say("Android no longer allows this."); refresh() }
        } catch (_: RuntimeException) { say("Android could not start the setup.") }
    }
    private fun openOther() {
        try { engine.openOther() } catch (_: RuntimeException) { say("Android could not open the other space. Look for Spaces in your app drawer.") }
    }

    // --- Copying from Personal ---

    private val copyResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val sent = outgoing
        outgoing = null
        if (sent == null) return@registerForActivityResult refresh()
        lifecycleScope.launch {
            // Asks Android, rather than trusting the answer that came back from the other profile.
            val arrived = withContext(Dispatchers.IO) {
                exporter.discard(sent)
                runCatching { engine.snapshot() }.getOrNull()?.also { state = it }?.personal?.any { it.pkg == sent.pkg && it.copy == CopyState.IN_WORK } == true
            }
            say(when {
                arrived && result.resultCode == Activity.RESULT_OK -> "${sent.label} is in Work now."
                arrived || result.resultCode == RESULT_UNSURE -> "${sent.label} may be in Work, but Spaces could not confirm the copy. Check Work before using it."
                else -> "${sent.label} was not copied. ${InstallProblem.at(result.data?.getIntExtra(PROBLEM, 0) ?: 0).text}".trim()
            })
        }
    }
    private fun copyToWork(app: PersonalApp) {
        busy = true
        lifecycleScope.launch {
            try {
                val staged = withContext(Dispatchers.IO) { exporter.stage(app.pkg) }
                outgoing = staged
                copyResult.launch(engine.copyIntent(staged.uris))
            } catch (_: Exception) {
                outgoing?.let { withContext(Dispatchers.IO) { exporter.discard(it) } }
                outgoing = null
                say("${app.label} could not be sent to Work. Open Work once, then try again.")
            } finally { busy = false }
        }
    }
    private val saveApk = registerForActivityResult(ActivityResultContracts.CreateDocument(APK)) { uri ->
        val chosen = saveSelection
        saveSelection = null
        if (uri == null) return@registerForActivityResult
        if (chosen == null) { say("That took too long. Delete the empty file and try again."); return@registerForActivityResult }
        busy = true
        lifecycleScope.launch {
            say(withContext(Dispatchers.IO) {
                try { "Saved and checked. SHA-256: ${exporter.export(chosen, uri).sha256}" }
                catch (_: Exception) { "The file could not be checked. Delete it if it was created." }
            })
            busy = false
        }
    }
    private fun saveFile(app: PersonalApp) {
        lifecycleScope.launch {
            val selection = withContext(Dispatchers.IO) { runCatching { exporter.catalog().firstOrNull { it.pkg == app.pkg } }.getOrNull() }
            saveSelection = selection
            try { saveApk.launch("${checkNotNull(selection).pkg}-${selection.version}.apk") }
            catch (_: RuntimeException) { saveSelection = null; say("${app.label} could not be saved.") }
        }
    }

    // --- Installing in Work ---

    private suspend fun refreshAccess() {
        val (access, open) = withContext(Dispatchers.IO) { installWindow.reconcile(); importer.access() to installWindow.isOpen() }
        installAccess = access
        windowOpen = open
    }
    private suspend fun endInstallWindow() {
        if (!withContext(Dispatchers.IO) { installWindow.close() }) say("Android did not confirm that new apps are blocked again. Try again.")
        refreshAccess()
    }
    private fun review(uris: List<Uri>) {
        busy = true
        notice = null
        lifecycleScope.launch {
            try {
                val prepared = withContext(Dispatchers.IO) { importer.prepare(uris) }
                face = withContext(Dispatchers.IO) { importer.face(prepared) }
                importReview = prepared
                refreshAccess()
            } catch (_: Exception) {
                if (receiving) { setResult(Activity.RESULT_CANCELED); finish() }
                else say("That file could not be read as an app. Nothing was installed.")
            } finally { busy = false }
        }
    }
    private val apkPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && !busy && importReview == null) review(listOf(uri))
    }
    private fun pickFile() {
        try { check(role() == SpaceRole.OWNED_WORK); apkPicker.launch(APK) }
        catch (_: RuntimeException) { say("Android’s file picker is not available here.") }
    }
    private fun cancelImport() {
        if (sessionId != -1) sessions.abandon(sessionId)
        sessionId = -1
        question = null
        handedOff = null
        busy = false
        importReview?.let { importer.discard(it) }
        importReview = null
        face = null
        lifecycleScope.launch {
            endInstallWindow()
            if (receiving) { setResult(Activity.RESULT_CANCELED); finish() }
        }
    }
    /** One tap: lift Spaces' own block, then go straight on if Android needs nothing else. */
    private fun allowAndContinue(expected: String) {
        busy = true
        lifecycleScope.launch {
            val opened = withContext(Dispatchers.IO) { installWindow.open() }
            refreshAccess()
            busy = false
            if (!opened) say("Android did not allow the change. New apps stay blocked.")
            else if (installAccess == InstallAccess.ALLOWED) handOff(expected)
        }
    }
    private fun openInstallPermission() {
        try {
            check(importer.access() == InstallAccess.PERMISSION_REQUIRED)
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:$packageName".toUri()))
        } catch (_: RuntimeException) { say("Android’s settings could not be opened.") }
    }
    private fun handOff(expected: String) {
        val review = importReview ?: return
        busy = true
        if (sessionId != -1) return ask()
        lifecycleScope.launch {
            try {
                val id = withContext(Dispatchers.IO) { sessions.create(review, expected, receiving) }
                if (importReview != review) { sessions.abandon(id); return@launch }
                handedOff = review
                sessionId = id
                withContext(Dispatchers.IO) { sessions.commit(id) }
            } catch (_: Exception) {
                if (sessionId != -1) sessions.abandon(sessionId)
                handedOff = null
                sessionId = -1
                busy = false
                say("Android could not take the app, or a file changed. Nothing was installed.")
            }
        }
    }
    private fun onInstallEvent(event: InstallEvent) {
        if (event.session != sessionId || sessionId == -1) return
        if (event.status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            question = sessions.trusted(event.question)
            ask()
        } else settle(event.status == PackageInstaller.STATUS_SUCCESS, InstallProblem.from(event.status, event.message))
    }
    private fun ask() {
        try { startActivity(checkNotNull(question)) }
        catch (_: RuntimeException) { sessions.abandon(sessionId); settle(false, InstallProblem.OTHER) }
    }
    /** The end of one install. What Android lists decides, not only what it reported. */
    private fun settle(reported: Boolean, problem: InstallProblem) {
        val review = handedOff ?: return
        handedOff = null
        sessionId = -1
        question = null
        lifecycleScope.launch {
            val name = face?.label ?: "The app"
            val outcome = withContext(Dispatchers.IO) {
                try { importer.verifyInstalled(review, reported) }
                catch (_: Exception) { InstallOutcome.NOT_VISIBLE }
                finally { runCatching { importer.discard(review) } }
            }
            importReview = null
            face = null
            say(when (outcome) {
                InstallOutcome.MATCH -> "$name is in Work now. Android installed what you reviewed."
                InstallOutcome.MISMATCH -> "Android installed something that differs from what you reviewed. Check $name before using it."
                InstallOutcome.NOT_VISIBLE -> "$name was not installed, or Spaces could not confirm it."
                InstallOutcome.NOT_CONFIRMED -> "$name was not installed. ${problem.text}".trim()
            })
            endInstallWindow()
            busy = false
            if (receiving) {
                val answer = Intent().putExtra(PROBLEM, problem.ordinal)
                setResult(when (outcome) {
                    InstallOutcome.MATCH -> Activity.RESULT_OK
                    InstallOutcome.MISMATCH -> RESULT_UNSURE
                    else -> Activity.RESULT_CANCELED
                }, answer)
                finish()
            } else refresh()
        }
    }

    // --- Looking after apps in Work ---

    private fun freeze(app: AppEntry) {
        busy = true
        lifecycleScope.launch {
            if (!change(app, !app.frozen)) say("Android did not change ${app.label}.")
            else say(if (app.frozen) "${app.label} is active again." else "${app.label} is frozen.", "Undo") { freeze(app.copy(frozen = !app.frozen)) }
            busy = false
            refresh()
        }
    }
    private suspend fun change(app: AppEntry, frozen: Boolean) = withContext(Dispatchers.IO) { try { engine.freeze(app.pkg, frozen) } catch (_: RuntimeException) { false } }
    /** Android can only open or remove an app that is not frozen. */
    private fun thawThen(app: AppEntry, next: () -> Unit) {
        if (!app.frozen) return next()
        busy = true
        lifecycleScope.launch {
            if (change(app, false)) next() else say("Android did not change ${app.label}.")
            busy = false
            refresh()
        }
    }
    private fun addBuiltIn(app: BuiltInApp) {
        busy = true
        lifecycleScope.launch {
            val done = withContext(Dispatchers.IO) { try { engine.addBuiltIn(app.pkg) } catch (_: RuntimeException) { false } }
            say(if (done) "${app.label} is in Work now." else "Android did not add ${app.label}.")
            busy = false
            refresh()
        }
    }
    /** Android's own screen. Spaces never sees a name or a password. */
    private fun addAccount() = launchOr("Android’s account settings could not be opened.") { Intent(Settings.ACTION_ADD_ACCOUNT) }
    private fun launchOr(message: String, request: () -> Intent?) {
        try { startActivity(checkNotNull(request())) } catch (_: RuntimeException) { say(message) }
    }
    private fun openApp(pkg: String, label: String) = launchOr("$label can’t be opened from here.") { packageManager.getLaunchIntentForPackage(pkg) }
    private fun appInfo(pkg: String) = launchOr("Android’s settings could not be opened.") { Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$pkg".toUri()) }
    private fun remove(app: AppEntry) = launchOr("Android could not start removing ${app.label}.") { Intent(Intent.ACTION_DELETE, "package:${app.pkg}".toUri()) }
    private fun web(page: String) = launchOr("No browser is available in this space.") { Intent(Intent.ACTION_VIEW, (SOURCE + page).toUri()) }

    // --- Screen ---

    private fun chooseAppearance(value: Int) {
        if (Build.VERSION.SDK_INT < 31) return
        appearance = value
        prefs.edit().putInt("appearance", value).apply()
        getSystemService(UiModeManager::class.java).setApplicationNightMode(
            intArrayOf(UiModeManager.MODE_NIGHT_AUTO, UiModeManager.MODE_NIGHT_NO, UiModeManager.MODE_NIGHT_YES)[value])
    }
    override fun onSaveInstanceState(outState: Bundle) {
        handedOff?.let { outState.putBundle("spaces.pending.install", importer.saveReview(it)); outState.putInt("spaces.session", sessionId) }
        outState.putString("route", route.name)
        outState.putBoolean("setup-later", setupLater)
        super.onSaveInstanceState(outState)
    }
    override fun onResume() {
        super.onResume()
        refresh()
        lifecycleScope.launch { refreshAccess() }
        // The report can be missed when Android ends this screen. The session itself still tells.
        val waiting = sessionId
        if (waiting != -1) lifecycleScope.launch {
            delay(1_500)
            if (sessionId == waiting && !withContext(Dispatchers.IO) { sessions.isOpen(waiting) }) settle(true, InstallProblem.CANCELED)
            delay(8_000)
            if (sessionId == waiting && question != null) busy = false
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        val work = role() != SpaceRole.PERSONAL
        // Keeps the clock and battery readable on every page. The screen adjusts them again below.
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        // Other apps must not cover a button here. Android 11 offers no way to hide their windows.
        if (Build.VERSION.SDK_INT >= 31) window.setHideOverlayWindows(true)
        if (work) {
            window.setBackgroundDrawable(ColorDrawable(WORK_WINDOW))
            if (Build.VERSION.SDK_INT >= 31) splashScreen.setSplashScreenTheme(R.style.Theme_Spaces_Work)
        }
        appearance = prefs.getInt("appearance", 0).coerceIn(0, 2)
        route = savedInstanceState?.getString("route")?.let { runCatching { Route.valueOf(it) }.getOrNull() } ?: Route.HOME
        setupLater = savedInstanceState?.getBoolean("setup-later") ?: false
        // Restore only previously handed-off metadata, not permission or an install request.
        // A pending review must be selected and reviewed again after recreation.
        handedOff = savedInstanceState?.getBundle("spaces.pending.install")?.let { runCatching { importer.restoreReview(it) }.getOrNull() }
        sessionId = if (handedOff != null) savedInstanceState?.getInt("spaces.session", -1) ?: -1 else -1
        importReview = handedOff
        busy = handedOff != null
        handedOff?.let { waiting -> lifecycleScope.launch { face = withContext(Dispatchers.IO) { runCatching { importer.face(waiting) }.getOrNull() } } }
        lifecycleScope.launch { InstallEvents.flow.collect(::onInstallEvent) }
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { importer.expire() }
            runCatching { exporter.expire() }
            runCatching { engine.allowCopies() }
        }
        val incoming = intent.takeIf { it.action == ProfileEngine.ACTION_COPY }
        receiving = incoming != null
        if (receiving && handedOff == null) {
            val uris = incoming?.clipData?.let { c -> (0 until c.itemCount).mapNotNull { c.getItemAt(it).uri } }.orEmpty()
            if (uris.isNotEmpty() && uris.all { Guard.canReceiveCopy(role(), it.scheme, it.encodedAuthority, packageName) }) review(uris)
            else { setResult(Activity.RESULT_CANCELED); finish() }
        }
        setContent {
            val dark = isSystemInDarkTheme()
            val personal = if (dark) SpacesColors.dark else SpacesColors.light
            val current = state
            val home = current?.role == SpaceRole.PERSONAL && route == Route.HOME
            val setup = route == Route.SETUP || (home && !current.canOpenOther && !setupLater)
            val copying = importReview != null || receiving
            val scheme = if (work || (setup && current != null)) SpacesColors.work else personal
            val top = if (copying) personal else scheme
            LaunchedEffect(top, scheme) {
                WindowCompat.getInsetsController(window, window.decorView).run {
                    isAppearanceLightStatusBars = top.background.luminance() > 0.5f
                    isAppearanceLightNavigationBars = scheme.background.luminance() > 0.5f
                }
            }
            LaunchedEffect(notice) { if (notice != null) { delay(12_000); notice = null } }
            SpacesTheme(scheme) {
                val bar: @Composable () -> Unit = { notice?.let { n -> NoticeBar(n.text, n.action, { notice = null; n.run() }) { notice = null } } }
                var sheetFor by remember { mutableStateOf<Any?>(null) }
                val leave = { route = if (route == Route.HELP || route == Route.ABOUT) Route.SETTINGS else Route.HOME }
                BackHandler(copying) { cancelImport() }
                BackHandler(!copying && route != Route.HOME) { leave() }
                val version = remember { packageManager.getPackageInfo(packageName, 0).let { "Version ${it.versionName}, build ${it.longVersionCode}" } }
                when {
                    copying -> CopyScreen(importReview, face, receiving, installAccess, busy, personal, bar, ::cancelImport, ::allowAndContinue, ::openInstallPermission, ::handOff)
                    route == Route.SETTINGS -> SettingsScreen((application as SpacesApp).screenshots, if (!work && Build.VERSION.SDK_INT >= 31) appearance else null, ::chooseAppearance, version.substringAfter(" ").substringBefore(","),
                        { route = Route.HELP }, { web("/issues") }, { route = Route.ABOUT }, leave)
                    route == Route.HELP -> HelpScreen(leave)
                    route == Route.ABOUT -> AboutScreen(version, { web("") }, leave)
                    current == null -> Surface(Modifier.fillMaxSize()) { bar() }
                    route == Route.BUILT_IN && current.role == SpaceRole.OWNED_WORK -> BuiltInScreen(builtIn, busy, bar, ::addBuiltIn, { openApp(it.pkg, it.label) }, leave)
                    current.role == SpaceRole.OTHER_WORK -> OtherWorkScreen()
                    current.role == SpaceRole.OWNED_WORK -> WorkScreen(current.apps, windowOpen, busy, bar, { lifecycleScope.launch { endInstallWindow() } }, ::freeze,
                        { sheetFor = it }, ::openOther, { sheetFor = Unit }, ::pickFile) { route = Route.SETTINGS }
                    setup -> SetupScreen(current.provision, bar, ::setUp) { setupLater = true; route = Route.HOME }
                    else -> PersonalScreen(current.personal, current.canOpenOther, busy, bar, { if (current.canOpenOther) copyToWork(it) else route = Route.SETUP }, { sheetFor = it },
                        { if (current.canOpenOther) openOther() else route = Route.SETUP }) { route = Route.SETTINGS }
                }
                val green = MaterialTheme.colorScheme.primary
                val plain = MaterialTheme.colorScheme.onSurface
                when (val target = sheetFor) {
                    is AppEntry -> ActionSheet(target.label, if (target.frozen) "Frozen, with its data kept" else "Its own account and data, apart from Personal", { AppTile(target.pkg, 86.dp, target.frozen) }, listOfNotNull(
                        SheetAction(Glyphs.open, if (target.frozen) "Thaw and open" else "Open", null, green) { thawThen(target) { openApp(target.pkg, target.label) } },
                        SheetAction(Glyphs.freeze, if (target.frozen) "Thaw" else "Freeze", if (target.frozen) "Lets it run and notify again" else "Stops it and hides its icon. Its data stays.", SpacesColors.ice) { freeze(target) },
                        if (target.frozen) null else SheetAction(Glyphs.info, "App info", null, plain) { appInfo(target.pkg) },
                        // Android cannot remove its own apps. Freezing one does the same without that.
                        if (target.builtIn) null else SheetAction(Glyphs.remove, "Remove from Work", "Erases its data in Work. Android asks first.", MaterialTheme.colorScheme.error) { thawThen(target) { remove(target) } })) { sheetFor = null }
                    is PersonalApp -> ActionSheet(target.label, when (target.copy) {
                        CopyState.IN_WORK -> "Also in Work, with a separate account and data"
                        CopyState.UNAVAILABLE -> "Too large or not readable, so it can’t be copied"
                        else -> "Only in Personal"
                    }, { AppTile(target.pkg, 86.dp) }, listOfNotNull(
                        SheetAction(Glyphs.open, "Open", null, green) { openApp(target.pkg, target.label) },
                        SheetAction(Glyphs.info, "App info", null, plain) { appInfo(target.pkg) },
                        if (!target.singleFile || target.copy == CopyState.UNAVAILABLE) null
                        else SheetAction(Glyphs.save, "Save the app file", "The app only, not your data", plain) { saveFile(target) })) { sheetFor = null }
                    Unit -> ActionSheet("Add to Work", "Everything here gets its own data", null, listOf(
                        SheetAction(Glyphs.copy, "Copy from Personal", "Pick one of the apps you already have", green, ::openOther),
                        SheetAction(Glyphs.phone, "Add a built-in app", "Such as the store, camera or calendar", plain) { route = Route.BUILT_IN; refresh() },
                        SheetAction(Glyphs.file, "Install from a file", "Choose an APK you trust", plain, ::pickFile),
                        SheetAction(Glyphs.account, "Add an account", "Opens Android’s accounts for Work", plain, ::addAccount))) { sheetFor = null }
                }
            }
        }
    }

    private companion object {
        const val APK = "application/vnd.android.package-archive"
        const val SOURCE = "https://github.com/GoreeCloud/spaces"
        const val RESULT_UNSURE = Activity.RESULT_FIRST_USER
        const val PROBLEM = "spaces.problem"
        val WORK_WINDOW = WindowColor.rgb(0x26, 0x31, 0x3F)
    }
}
