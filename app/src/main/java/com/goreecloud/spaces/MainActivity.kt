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

private enum class Route { HOME, SETUP, SETTINGS, HELP, ABOUT, BUILT_IN, FREEZING, GROUP, MORE, BETWEEN }
private class Notice(val text: String, val action: String? = null, val run: () -> Unit = {})

/**
 * Each profile runs its own copy of this screen: Personal on one side, Work on the other.
 * Personal can also open it in Work through ReceiveCopy, to bring over one app.
 */
class MainActivity : ComponentActivity() {
    private val engine by lazy { ProfileEngine(this) }
    private val importer by lazy { ApkImport(this, receiving) }
    private val exporter by lazy { ApkExport(this) }
    private val installWindow by lazy { InstallWindow(this) }
    private val prefs by lazy { getSharedPreferences("look", MODE_PRIVATE) }

    private var state by mutableStateOf<ProfileState?>(null)
    private var builtIn by mutableStateOf<List<BuiltInApp>>(emptyList())
    private var freezing by mutableStateOf(FreezingState(emptySet(), FreezePlan.OFF, false))
    private var chosen by mutableStateOf<Set<String>>(emptySet())
    /** The app that the "more" page is about. */
    private var subject by mutableStateOf<String?>(null)
    private var more by mutableStateOf(MoreState(hasWidgets = false, widgets = false, connected = false))
    private var askedForUse = false
    private var crossing by mutableStateOf(CrossingState())
    private val crossings by lazy { Crossings(this) }
    private var paymentsWanted = false
    private val removals = ArrayDeque<AppEntry>()
    private val plan by lazy { FreezePlan(this) }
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
    /** True when the other space opened this screen to copy one app. It closes when that is over. */
    private var receiving by mutableStateOf(false)
    private var outgoing: OutgoingCopy? = null
    private var saveSelection: ExportApp? = null

    private fun say(text: String, action: String? = null, run: () -> Unit = {}) { notice = Notice(text, action, run) }

    private fun refresh() {
        lifecycleScope.launch {
            state = withContext(Dispatchers.IO) { try { engine.snapshot() } catch (_: RuntimeException) { null } }
            if (state?.role == SpaceRole.OWNED_WORK) withContext(Dispatchers.IO) {
                freezing = FreezingState(plan.group, plan.minutes, plan.sparing, plan.icons)
                crossing = crossings.state
                runCatching { FreezeWidget.refresh(this@MainActivity) }
                subject?.let { pkg -> runCatching { engine.more(pkg) }.getOrNull()?.let { more = it } }
            }
            state?.apps?.map { it.pkg }?.let { here -> chosen = chosen intersect here.toSet() }
            if (route == Route.BUILT_IN) builtIn = withContext(Dispatchers.IO) { runCatching { engine.builtIn() }.getOrDefault(emptyList()) }
            if (state == null) say("Android could not report the state of this space.")
        }
    }

    // --- Setting up Work ---

    private val provision = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val reported = it.resultCode == Activity.RESULT_OK
        busy = true
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { engine.setupResult(reported) }.getOrDefault(SetupResult.NOTHING) }
            if (result == SetupResult.READY) route = Route.HOME
            say(when (result) {
                SetupResult.READY -> "Work is ready."
                SetupResult.ELSEWHERE -> "Android made a work profile, but Spaces isn’t in it. You can remove it in Android’s settings, then try again."
                SetupResult.NOTHING -> "Setup didn’t finish, and nothing was created. You can try again."
            })
            busy = false
            refresh()
        }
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
        if (role() == SpaceRole.OWNED_WORK) return@registerForActivityResult copiedBack(sent, result.resultCode, result.data)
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
    /** Android doesn't let Work look into Personal, so here the answer from Spaces in Personal has to do. */
    private fun copiedBack(sent: OutgoingCopy, code: Int, data: Intent?) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) { exporter.discard(sent) }
            say(when (code) {
                Activity.RESULT_OK -> "${sent.label} is in Personal now."
                RESULT_UNSURE -> "${sent.label} may be in Personal, but Spaces could not confirm the copy. Check it before using it."
                else -> "${sent.label} was not copied. ${InstallProblem.at(data?.getIntExtra(PROBLEM, 0) ?: 0).text}".trim()
            })
            refresh()
        }
    }
    private val paymentSwitch = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val wanted = paymentsWanted
        if (result.resultCode == Activity.RESULT_OK) update { crossings.save(crossings.state.copy(payments = wanted)); true }
        else say("Personal did not accept the change. Nothing changed.")
    }
    private fun payments(value: Boolean) {
        paymentsWanted = value
        try { paymentSwitch.launch(engine.paymentIntent(value)) } catch (_: RuntimeException) { say("Personal could not be reached. Nothing changed.") }
    }
    private fun copyToWork(app: PersonalApp) = sendToOther(app.pkg, app.label, "Work")
    private fun sendToOther(pkg: String, label: String, place: String) {
        busy = true
        lifecycleScope.launch {
            try {
                val staged = withContext(Dispatchers.IO) { exporter.stage(pkg) }
                outgoing = staged
                copyResult.launch(engine.copyIntent(staged.uris))
            } catch (_: Exception) {
                outgoing?.let { withContext(Dispatchers.IO) { exporter.discard(it) } }
                outgoing = null
                say("$label could not be sent to $place. Open $place once, then try again.")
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
                InstallOutcome.MATCH -> "$name is in ${if (role() == SpaceRole.PERSONAL) "Personal" else "Work"} now. Android installed what you reviewed."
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
    /** Changes something off the main thread, then shows what Android says now. */
    private fun update(done: String? = null, change: () -> Boolean) {
        busy = true
        lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) { try { change() } catch (_: RuntimeException) { false } }
            if (!ok) say("Android did not allow that change.") else if (done != null) say(done)
            busy = false
            refresh()
        }
    }
    private fun member(pkgs: Collection<String>, value: Boolean) = update { plan.setMember(pkgs, value); true }
    private fun changeSeveral(frozen: Boolean) {
        val apps = state?.apps.orEmpty().filter { it.pkg in chosen && it.frozen != frozen }
        chosen = emptySet()
        if (apps.isEmpty()) return say(if (frozen) "Those are frozen already." else "Those are active already.")
        changeAll(apps, frozen)
    }
    private fun changeAll(apps: List<AppEntry>, frozen: Boolean) {
        busy = true
        lifecycleScope.launch {
            val (done, failed) = apps.map { it to change(it, frozen) }.partition { it.second }
            if (failed.isNotEmpty()) say("Android did not change ${failed.joinToString { it.first.label }}.")
            else say(count(done.size) + (if (done.size == 1) " is " else " are ") + if (frozen) "frozen." else "active again.", "Undo") { changeAll(apps, !frozen) }
            busy = false
            refresh()
        }
    }
    private fun freezeGroupNow() {
        busy = true
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { engine.freezeGroup() }.getOrNull() }
            val changed = state?.apps.orEmpty().filter { it.pkg in result?.frozen.orEmpty() }
            if (result == null) say("Android did not freeze the group.")
            else say(result.words(), if (changed.isEmpty()) null else "Undo") { changeAll(changed, false) }
            busy = false
            refresh()
        }
    }
    /** Android's own switch decides. Coming back from it shows the result. */
    private fun spare(value: Boolean) {
        if (value && !AppUse(this).allowed()) {
            askedForUse = true
            launchOr("Android’s settings could not be opened.") { Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        } else update { plan.setSparing(value); true }
    }
    private fun toHome(request: (HomeShortcuts) -> Boolean) {
        lifecycleScope.launch {
            val asked = withContext(Dispatchers.IO) { runCatching { request(HomeShortcuts(this@MainActivity)) }.getOrDefault(false) }
            if (!asked) say("Your home screen doesn’t accept buttons from apps.")
        }
    }
    /** Android asks about each app, one after the other. */
    private val removal = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { removeNext() }
    private fun removeSeveral() {
        val (own, others) = state?.apps.orEmpty().filter { it.pkg in chosen }.partition { it.builtIn }
        chosen = emptySet()
        if (own.isNotEmpty()) say("${own.joinToString { it.label }} came with your phone, so Android can’t remove it. You can freeze it instead.")
        removals.clear()
        removals.addAll(others)
        removeNext()
    }
    private fun removeNext() {
        val app = removals.removeFirstOrNull() ?: return refresh()
        thawThen(app) { try { removal.launch(Intent(Intent.ACTION_DELETE, "package:${app.pkg}".toUri())) } catch (_: RuntimeException) { say("Android could not start removing ${app.label}.") } }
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
        outState.putString("subject", subject)
        outState.putStringArrayList("chosen", ArrayList(chosen))
        super.onSaveInstanceState(outState)
    }
    /** Straight to the list while no app is chosen. */
    private fun freezingPage() = if (plan.group.isEmpty()) Route.GROUP else Route.FREEZING
    /** The widget opens the page that belongs to it. Nothing else in a request is read. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == FREEZING && role() == SpaceRole.OWNED_WORK && importReview == null && !receiving) { route = freezingPage(); refresh() }
    }
    override fun onResume() {
        super.onResume()
        if (askedForUse) {
            askedForUse = false
            if (AppUse(this).allowed()) plan.setSparing(true) else say("Nothing changed. Android has to allow it first.")
        }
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
        route = savedInstanceState?.getString("route")?.let { runCatching { Route.valueOf(it) }.getOrNull() }
            ?: if (work && intent.action == FREEZING) freezingPage() else Route.HOME
        setupLater = savedInstanceState?.getBoolean("setup-later") ?: false
        // Decides what the importer accepts, so it comes first.
        val incoming = intent.takeIf { it.action == ProfileEngine.ACTION_COPY || it.action == ProfileEngine.ACTION_COPY_BACK }
        receiving = incoming != null
        subject = savedInstanceState?.getString("subject")
        chosen = savedInstanceState?.getStringArrayList("chosen").orEmpty().toSet()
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
            runCatching { crossings.apply() }
            runCatching { plan.follow() }
        }
        if (receiving && handedOff == null) {
            val uris = incoming?.clipData?.let { c -> (0 until c.itemCount).mapNotNull { c.getItemAt(it).uri } }.orEmpty()
            if (uris.isNotEmpty() && uris.all { Guard.canReceiveCopy(role(), it.scheme, it.encodedAuthority, packageName, incoming?.action == ProfileEngine.ACTION_COPY) }) review(uris)
            else { setResult(Activity.RESULT_CANCELED); finish() }
        }
        setContent {
            val dark = isSystemInDarkTheme()
            val personal = if (dark) SpacesColors.dark else SpacesColors.light
            val current = state
            val home = current?.role == SpaceRole.PERSONAL && route == Route.HOME
            val setup = route == Route.SETUP || (home && !current.canOpenOther && !setupLater)
            val copying = importReview != null || receiving
            val scheme = if (work || (setup && current != null && !copying)) SpacesColors.work else personal
            val top = if (!copying) scheme else if (work) personal else SpacesColors.work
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
                val leave = {
                    route = when (route) {
                        Route.HELP, Route.ABOUT, Route.FREEZING, Route.BETWEEN -> Route.SETTINGS
                        Route.GROUP -> Route.FREEZING
                        else -> Route.HOME
                    }
                    subject = null
                }
                val picking = chosen.isNotEmpty() && route == Route.HOME && current?.role == SpaceRole.OWNED_WORK
                BackHandler(!copying && picking) { chosen = emptySet() }
                BackHandler(copying) { cancelImport() }
                BackHandler(!copying && route != Route.HOME) { leave() }
                val version = remember { packageManager.getPackageInfo(packageName, 0).let { "Version ${it.versionName}, build ${it.longVersionCode}" } }
                when {
                    copying -> CopyScreen(importReview, face, if (!receiving) Way.FILE else if (work) Way.TO_WORK else Way.TO_PERSONAL, installAccess, busy, top, bar, ::cancelImport, ::allowAndContinue, ::openInstallPermission, ::handOff)
                    route == Route.SETTINGS -> SettingsScreen((application as SpacesApp).screenshots, if (!work && Build.VERSION.SDK_INT >= 31) appearance else null, ::chooseAppearance, if (current?.role == SpaceRole.OWNED_WORK) ({ route = Route.FREEZING; refresh() }) else null,
                        if (current?.role == SpaceRole.OWNED_WORK) ({ route = Route.BETWEEN; refresh() }) else null, version.substringAfter(" ").substringBefore(","),
                        { route = Route.HELP }, { web("/issues") }, { route = Route.ABOUT }, leave)
                    route == Route.HELP -> HelpScreen(leave)
                    route == Route.ABOUT -> AboutScreen(version, { web("") }, leave)
                    current == null -> Surface(Modifier.fillMaxSize()) { bar() }
                    route == Route.BUILT_IN && current.role == SpaceRole.OWNED_WORK -> BuiltInScreen(builtIn, busy, bar, ::addBuiltIn, { openApp(it.pkg, it.label) }, leave)
                    current.role == SpaceRole.OTHER_WORK -> OtherWorkScreen()
                    route == Route.FREEZING && work -> FreezingScreen(freezing, current.apps, busy, bar, leave, { route = Route.GROUP },
                        { update { plan.setMinutes(it); true } }, ::spare, { toHome { it.freezeGroup() } },
                        { toHome { FreezeWidget.pin(this) } }, { update { plan.setIcons(it); true } }, ::freezeGroupNow)
                    route == Route.BETWEEN && work -> BetweenScreen(crossing, bar, leave, { next -> update { crossings.save(next); true } }, ::payments)
                    route == Route.GROUP && work -> PickScreen("Freeze group", Glyphs.back, "Back", current.apps, freezing.group, leave, { member(listOf(it.pkg), it.pkg !in freezing.group) },
                        { current.apps.map { it.pkg }.let { all -> member(all, !freezing.group.containsAll(all)) } }, bar) {}
                    route == Route.MORE && work && current.apps.any { it.pkg == subject } -> current.apps.first { it.pkg == subject }.let { app ->
                        MoreScreen(app, more, app.pkg in freezing.group, bar, leave, { member(listOf(app.pkg), it) }, { update { engine.allowWidgets(app.pkg, it) } },
                            { update { engine.allowConnection(app.pkg, it) } }, { toHome { it.openApp(app) } },
                            if (app.builtIn) null else ({ sendToOther(app.pkg, app.label, "Personal") }))
                    }
                    picking -> PickScreen("${chosen.size} selected", Glyphs.close, "Stop selecting", current.apps, chosen, { chosen = emptySet() }, { chosen = if (it.pkg in chosen) chosen - it.pkg else chosen + it.pkg },
                        { chosen = if (chosen.size == current.apps.size) emptySet() else current.apps.map { it.pkg }.toSet() }, bar) {
                        PickBar(busy, { changeSeveral(true) }, { changeSeveral(false) }, {
                            val added = chosen
                            chosen = emptySet()
                            update("${count(added.size)} ${if (added.size == 1) "is" else "are"} in the freeze group.") { plan.setMember(added, true); true }
                        }, ::removeSeveral)
                    }
                    current.role == SpaceRole.OWNED_WORK -> WorkScreen(current.apps, windowOpen, busy, bar, { lifecycleScope.launch { endInstallWindow() } }, ::freeze,
                        { sheetFor = it }, { chosen = setOf(it.pkg) }, ::openOther, { sheetFor = Unit }, ::pickFile) { route = Route.SETTINGS }
                    setup -> SetupScreen(current.provision, busy, bar, ::setUp) { setupLater = true; route = Route.HOME }
                    else -> PersonalScreen(current.personal, current.canOpenOther, busy, bar, { if (current.canOpenOther) copyToWork(it) else route = Route.SETUP }, { sheetFor = it },
                        { if (current.canOpenOther) openOther() else route = Route.SETUP }) { route = Route.SETTINGS }
                }
                val green = MaterialTheme.colorScheme.primary
                val plain = MaterialTheme.colorScheme.onSurface
                when (val target = sheetFor) {
                    is AppEntry -> ActionSheet(target.label, if (target.frozen) "Frozen, with its data kept" else "Its own account and data, apart from Personal", { AppTile(target.pkg, 86.dp, target.frozen) }, listOfNotNull(
                        SheetAction(Glyphs.open, if (target.frozen) "Thaw and open" else "Open", null, green) { thawThen(target) { openApp(target.pkg, target.label) } },
                        SheetAction(Glyphs.freeze, if (target.frozen) "Thaw" else "Freeze", if (target.frozen) "Lets it run and notify again" else "Stops it and hides its icon. Its data stays.", SpacesColors.ice) { freeze(target) },
                        SheetAction(Glyphs.more, "More for this app", "Freeze group, widgets, copy to Personal", plain) { subject = target.pkg; route = Route.MORE; refresh() },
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

    internal companion object {
        const val FREEZING = "com.goreecloud.spaces.action.FREEZING"
        private const val APK = "application/vnd.android.package-archive"
        private const val SOURCE = "https://github.com/GoreeCloud/spaces"
        private const val RESULT_UNSURE = Activity.RESULT_FIRST_USER
        private const val PROBLEM = "spaces.problem"
        private val WORK_WINDOW = WindowColor.rgb(0x26, 0x31, 0x3F)
    }
}
