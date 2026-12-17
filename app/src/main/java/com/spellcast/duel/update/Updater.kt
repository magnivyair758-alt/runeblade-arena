package com.spellcast.duel.update

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.spellcast.duel.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** The network calls of the updater (replaced by a fake in tests). */
interface UpdateHttp {
    /** The body of a 200 answer; throws IOException otherwise. */
    fun get(url: String): String

    /** Downloads to [to]; [onProgress] gets (bytes so far, total or -1) and may throw to stop. */
    fun download(url: String, to: File, onProgress: (Long, Long) -> Unit)
}

object GitHubHttp : UpdateHttp {
    private fun open(url: String, readTimeout: Int): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            this.readTimeout = readTimeout
            instanceFollowRedirects = true // GitHub sends release files from another https host.
            setRequestProperty("User-Agent", "Spellcast-Updater")
        }

    override fun get(url: String): String {
        val c = open(url, 15_000)
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    override fun download(url: String, to: File, onProgress: (Long, Long) -> Unit) {
        val c = open(url, 30_000)
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val total = c.contentLengthLong
            var done = 0L
            c.inputStream.use { input ->
                FileOutputStream(to).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done, total)
                    }
                }
            }
        } finally { c.disconnect() }
    }
}

/** What an APK file says about itself. */
data class ApkFacts(val packageName: String, val versionCode: Long, val signers: Set<String>?)

sealed interface UpdateState {
    /** Nothing to show. */
    data object Idle : UpdateState
    /** A check started from Settings is running. */
    data object Checking : UpdateState
    /** The check from Settings found nothing newer. */
    data object UpToDate : UpdateState
    /** The check from Settings could not reach GitHub (the automatic check stays silent). */
    data object Offline : UpdateState
    /** "גרסה חדשה זמינה!" */
    data class Available(val info: ReleaseInfo) : UpdateState
    data class Downloading(val info: ReleaseInfo, val bytes: Long, val total: Long) : UpdateState {
        val fraction: Float get() = if (total > 0) (bytes.toFloat() / total).coerceIn(0f, 1f) else 0f
    }
    /** Downloaded and checked, but Android does not yet let Spellcast install apps. */
    data class NeedsPermission(val info: ReleaseInfo, val file: File) : UpdateState
    /** Downloaded and checked: the system installer can take it. */
    data class ReadyToInstall(val info: ReleaseInfo, val file: File) : UpdateState
    data class Failed(val info: ReleaseInfo, val message: String) : UpdateState
}

/** True for the states that show the update dialog (on menu screens only). */
val UpdateState.showsDialog: Boolean
    get() = this is UpdateState.Available || this is UpdateState.Downloading ||
        this is UpdateState.NeedsPermission || this is UpdateState.ReadyToInstall || this is UpdateState.Failed

/**
 * Self-updater: compares the "latest" GitHub Release with the installed versionCode,
 * downloads Spellcast.apk, checks it is really Spellcast and newer, and hands it to
 * the system installer.
 */
class Updater(
    context: Context,
    private val http: UpdateHttp = GitHubHttp,
    private val now: () -> Long = System::currentTimeMillis,
    val installedCode: Int = BuildConfig.VERSION_CODE,
    /** Off in Robolectric so UI tests never reach the network. */
    private val autoCheck: Boolean = Build.FINGERPRINT != "robolectric",
) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("updater", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    var io: CoroutineDispatcher = Dispatchers.IO

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state

    /** Reads an APK's package name, version and signers (replaceable in tests). */
    var inspect: (File) -> ApkFacts? = ::inspectArchive

    /** Whether Android lets Spellcast open the installer (replaceable in tests). */
    var canInstall: () -> Boolean = { app.packageManager.canRequestPackageInstalls() }

    /** Opens the system installer for a file (replaceable in tests). */
    var launchInstaller: (Context, File) -> Boolean = ::openInstaller

    val dir: File get() = File(app.cacheDir, "updates").apply { mkdirs() }

    private var download: Job? = null

    // ---------------------------------------------------------------- checking

    /** On app start and when the app comes back: checks at most once every [INTERVAL_MS]. */
    fun onAppStart() {
        if (!autoCheck) return
        scope.launch {
            if (!cleaned) {
                // After an update is installed its APK is no longer needed.
                cleaned = true
                val s = _state.value
                if (s !is UpdateState.Downloading && s !is UpdateState.NeedsPermission && s !is UpdateState.ReadyToInstall)
                    withContext(io) { runCatching { cleanup() } }
            }
            checkIfDue()
        }
    }
    private var cleaned = false

    suspend fun checkIfDue(): Boolean {
        val last = prefs.getLong(KEY_LAST, 0L)
        if (now() - last in 0 until INTERVAL_MS) return false
        check(manual = false)
        return true
    }

    /** The "בדוק עדכונים" button. */
    fun checkNow() { scope.launch { check(manual = true) } }

    suspend fun check(manual: Boolean) {
        val busy = _state.value
        if (busy is UpdateState.Downloading || busy is UpdateState.NeedsPermission || busy is UpdateState.ReadyToInstall) return
        if (manual) _state.value = UpdateState.Checking
        val info = try {
            withContext(io) { ReleaseParser.parse(http.get(ReleaseParser.API_URL)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No internet (or GitHub unreachable): silent for the automatic check.
            if (manual) _state.value = UpdateState.Offline
            return
        }
        prefs.edit().putLong(KEY_LAST, now()).apply()
        withContext(io) { cleanup() }
        _state.value = when {
            info != null && info.versionCode > installedCode -> UpdateState.Available(info)
            manual -> UpdateState.UpToDate
            else -> if (_state.value is UpdateState.Checking) UpdateState.Idle else _state.value
        }
    }

    // ------------------------------------------------------------- downloading

    /** "עדכן עכשיו". */
    fun startDownload() {
        val info = currentInfo() ?: return
        download?.cancel()
        download = scope.launch { downloadAndVerify(info) }
    }

    suspend fun downloadAndVerify(info: ReleaseInfo) {
        val target = File(dir, "Spellcast-${info.versionCode}.apk")
        // Downloaded before (and still fine)? Skip straight to installing.
        if (target.exists() && withContext(io) { verify(target, info) } == null) {
            readyOrAsk(info, target)
            return
        }
        withContext(io) { dir.listFiles()?.forEach { it.delete() } } // old downloads
        val part = File(dir, target.name + ".part")
        _state.value = UpdateState.Downloading(info, 0, info.apkSize)
        val job = coroutineContext[Job]
        var shown = -1
        try {
            withContext(io) {
                http.download(info.apkUrl, part) { bytes, total ->
                    if (job?.isActive == false) throw CancellationException()
                    val t = if (total > 0) total else info.apkSize
                    val pct = if (t > 0) (bytes * 100 / t).toInt() else (bytes / (256 * 1024)).toInt()
                    if (pct != shown) {
                        shown = pct
                        _state.value = UpdateState.Downloading(info, bytes, t)
                    }
                }
                if (!part.renameTo(target)) throw IOException("rename")
            }
        } catch (e: CancellationException) {
            part.delete()
            throw e
        } catch (e: Exception) {
            part.delete()
            _state.value = UpdateState.Failed(info, tr(R.string.updater_the_download_failed_check_your_inter))
            return
        }
        val problem = withContext(io) { verify(target, info) }
        if (problem != null) {
            target.delete()
            _state.value = UpdateState.Failed(info, problem)
            return
        }
        readyOrAsk(info, target)
    }

    /** "ביטול" during the download. */
    fun cancelDownload() {
        download?.cancel()
        download = null
        val s = _state.value
        if (s is UpdateState.Downloading) _state.value = UpdateState.Available(s.info)
    }

    // -------------------------------------------------------------- installing

    private fun readyOrAsk(info: ReleaseInfo, file: File) {
        _state.value = if (canInstall()) UpdateState.ReadyToInstall(info, file) else UpdateState.NeedsPermission(info, file)
        if (_state.value is UpdateState.ReadyToInstall) launchInstaller(app, file)
    }

    /** "התקן עכשיו" (again, if the installer was closed). */
    fun install(context: Context) {
        when (val s = _state.value) {
            is UpdateState.ReadyToInstall ->
                if (!canInstall()) _state.value = UpdateState.NeedsPermission(s.info, s.file)
                else if (!launchInstaller(context, s.file)) _state.value = UpdateState.Failed(s.info, tr(R.string.updater_couldn_t_open_the_install_screen))
            is UpdateState.NeedsPermission -> resumeAfterPermission()
            else -> {}
        }
    }

    /** "פתח הגדרות": the "install unknown apps" switch for Spellcast. */
    fun openInstallSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}"))
        if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Back from Settings: if the switch is on now, continue to the installer by itself. */
    fun onResume() {
        resumeAfterPermission()
        onAppStart()
    }

    private fun resumeAfterPermission() {
        val s = _state.value
        if (s is UpdateState.NeedsPermission && canInstall()) readyOrAsk(s.info, s.file)
    }

    /** "אחר כך" / "סגור". The automatic check asks again after a few hours. */
    fun later() {
        download?.cancel()
        download = null
        _state.value = UpdateState.Idle
    }

    /** The Settings status line was seen; forget it. */
    fun clearStatus() {
        val s = _state.value
        if (s is UpdateState.UpToDate || s is UpdateState.Offline) _state.value = UpdateState.Idle
    }

    private fun currentInfo(): ReleaseInfo? = when (val s = _state.value) {
        is UpdateState.Available -> s.info
        is UpdateState.Failed -> s.info
        is UpdateState.Downloading -> s.info
        is UpdateState.NeedsPermission -> s.info
        is UpdateState.ReadyToInstall -> s.info
        else -> null
    }

    // ------------------------------------------------------------ verification

    /** Null when [file] is a Spellcast APK newer than this one, otherwise why not (in Hebrew). */
    fun verify(file: File, info: ReleaseInfo? = null): String? {
        if (!file.exists() || file.length() == 0L) return tr(R.string.updater_the_downloaded_file_is_empty)
        if (info != null && info.apkSize > 0 && file.length() != info.apkSize) return tr(R.string.updater_the_downloaded_file_is_incomplete)
        val facts = runCatching { inspect(file) }.getOrNull() ?: return tr(R.string.updater_the_downloaded_file_is_corrupted)
        if (facts.packageName != app.packageName) return tr(R.string.updater_the_downloaded_file_isn_t_spellcast)
        if (facts.versionCode <= installedCode) return tr(R.string.updater_the_downloaded_file_isn_t_a_newer_ve)
        val mine = installedSigners()
        if (facts.signers != null && mine != null && facts.signers.isNotEmpty() && mine.isNotEmpty() && facts.signers != mine)
            return tr(R.string.updater_the_downloaded_file_s_signature_does)
        return null
    }

    /** Deletes old downloads: half-finished files and APKs that are not newer than this app. */
    fun cleanup() {
        dir.listFiles()?.forEach { f ->
            if (!f.name.endsWith(".apk") || verify(f) != null) f.delete()
        }
    }

    private fun inspectArchive(file: File): ApkFacts? {
        val pm = app.packageManager
        val info = pm.getPackageArchiveInfo(file.path, 0) ?: return null
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) runCatching {
            pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
                ?.signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
        }.getOrNull() else null
        return ApkFacts(info.packageName, PackageInfoCompat.getLongVersionCode(info), signers)
    }

    private fun installedSigners(): Set<String>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) runCatching {
            app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.map { it.toCharsString() }?.toSet()
        }.getOrNull() else null

    private fun openInstaller(context: Context, file: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${app.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { context.startActivity(intent); true } catch (_: ActivityNotFoundException) { false }
    }

    companion object {
        const val INTERVAL_MS = 6L * 60 * 60 * 1000
        private const val KEY_LAST = "last_check"
    }
}
