package com.spellcast.duel.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.spellcast.duel.ui.Screen
import com.spellcast.duel.ui.isMenu
import com.spellcast.duel.game.Boss
import com.spellcast.duel.game.Difficulty
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class UpdaterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val apkBytes = ByteArray(300_000) { (it % 251).toByte() }

    /** The release notes exactly as CI writes them now. */
    private fun body(code: Int) = """
        <!-- spellcast-version-code: $code -->
        ## Spellcast 1.0.$code

        **versionCode: $code**

        **versionName: 1.0.$code**

        ### What's new
        Add a self-updater

        - Checks the latest release
        Co-Authored-By: Someone <x@y.z>

        Commit: `abc1234`

        Download **Spellcast.apk** below and open it on your phone to install / update.
    """.trimIndent()

    private fun releaseJson(code: Int, body: String = body(code), state: String = "uploaded", size: Int = apkBytes.size, title: String = "Spellcast (build $code)") =
        JSONObject()
            .put("tag_name", "latest").put("name", title).put("draft", false).put("body", body)
            .put("assets", JSONArray().put(
                JSONObject().put("name", "Spellcast.apk").put("state", state).put("size", size)
                    .put("browser_download_url", "https://github.com/magnivyair758-alt/runeblade-arena/releases/download/latest/Spellcast.apk")
            )).toString()

    private class FakeHttp(var json: String?, val bytes: ByteArray) : UpdateHttp {
        var gets = 0
        var downloads = 0
        var failDownload = false
        override fun get(url: String): String {
            gets++
            return json ?: throw IOException("offline")
        }
        override fun download(url: String, to: File, onProgress: (Long, Long) -> Unit) {
            downloads++
            if (failDownload) throw IOException("cut")
            to.outputStream().use { out ->
                var i = 0
                while (i < bytes.size) {
                    val n = minOf(65536, bytes.size - i)
                    out.write(bytes, i, n); i += n
                    onProgress(i.toLong(), bytes.size.toLong())
                }
            }
        }
    }

    private var clock = 1_000_000_000L
    private val launched = mutableListOf<File>()

    private fun updater(http: UpdateHttp, installed: Int = 21, pkg: String = "com.spellcast.duel", canInstall: Boolean = true) =
        Updater(context, http, now = { clock }, installedCode = installed, autoCheck = true).apply {
            io = Dispatchers.Unconfined
            dir.listFiles()?.forEach { it.delete() }
            context.getSharedPreferences("updater", 0).edit().clear().commit()
            // The fake APK "says" it is this package with the version in its file name.
            inspect = { f -> ApkFacts(pkg, Regex("""(\d+)""").find(f.name)?.value?.toLong() ?: 0L, null) }
            this.canInstall = { canInstall }
            launchInstaller = { _, f -> launched += f; true }
        }

    @Test
    fun parsesTheVersionCodeFromNewAndOldReleaseNotes() {
        val info = ReleaseParser.parse(releaseJson(42))!!
        assertEquals(42, info.versionCode)
        assertEquals("1.0.42", info.versionName)
        assertTrue(info.apkUrl.endsWith("/Spellcast.apk"))
        assertEquals(apkBytes.size.toLong(), info.apkSize)
        // The dialog gets plain notes: no build bookkeeping, no markdown, no trailers.
        assertEquals("Add a self-updater\n\n• Checks the latest release", info.notes)

        // Releases made before this change only had "build N" in the title and body.
        val old = ReleaseParser.parse(releaseJson(21, body = "## Spellcast build #21 (version 1.0.21)\n\nCommit: `978d43f`\n\n### Commit message\nEnforce the loadout"))!!
        assertEquals(21, old.versionCode)
        assertEquals("Enforce the loadout", old.notes)

        // The marker wins over everything else.
        assertEquals(7, ReleaseParser.versionCodeOf("<!-- spellcast-version-code: 7 -->\nversionCode: 9", "Spellcast (build 3)"))
        assertEquals(9, ReleaseParser.versionCodeOf("**versionCode: 9**", "Spellcast (build 3)"))
        assertNull(ReleaseParser.versionCodeOf("no numbers here", "Spellcast"))

        // Half-uploaded APK, missing APK, garbage: no update offered.
        assertNull(ReleaseParser.parse(releaseJson(42, state = "starter")))
        assertNull(ReleaseParser.parse(JSONObject(releaseJson(42)).put("assets", JSONArray()).toString()))
        assertNull(ReleaseParser.parse("<html>rate limited</html>"))
    }

    @Test
    fun offersOnlyNewerBuildsAndChecksAtMostEveryFewHours() = runBlocking {
        val http = FakeHttp(releaseJson(25), apkBytes)
        val u = updater(http, installed = 21)
        assertTrue(u.checkIfDue())
        val s = u.state.value
        assertTrue(s is UpdateState.Available && s.info.versionCode == 25)
        assertTrue(s.showsDialog)

        // Within a few hours: no second request.
        u.later()
        clock += 2 * 3600_000L
        assertFalse(u.checkIfDue())
        assertEquals(1, http.gets)
        assertEquals(UpdateState.Idle, u.state.value)
        clock += 5 * 3600_000L
        assertTrue(u.checkIfDue())
        assertEquals(2, http.gets)

        // Same build as installed: nothing for the automatic check, "up to date" for the button.
        val same = updater(FakeHttp(releaseJson(21), apkBytes), installed = 21)
        same.check(manual = false)
        assertEquals(UpdateState.Idle, same.state.value)
        same.check(manual = true)
        assertEquals(UpdateState.UpToDate, same.state.value)
        assertFalse(UpdateState.UpToDate.showsDialog)
    }

    @Test
    fun noInternetIsSilentForTheAutomaticCheck() = runBlocking {
        val http = FakeHttp(null, apkBytes)
        val u = updater(http)
        u.check(manual = false)
        assertEquals(UpdateState.Idle, u.state.value)
        // A failed attempt does not count: the next start tries again.
        assertTrue(u.checkIfDue())
        assertEquals(UpdateState.Idle, u.state.value)
        // The Settings button says why.
        u.check(manual = true)
        assertEquals(UpdateState.Offline, u.state.value)
    }

    @Test
    fun downloadsVerifiesDeletesOldFilesAndOpensTheInstaller() = runBlocking {
        val http = FakeHttp(releaseJson(25), apkBytes)
        val u = updater(http, installed = 21)
        // Leftovers: an old update that is already installed and a half download.
        File(u.dir, "Spellcast-20.apk").writeBytes(ByteArray(10))
        File(u.dir, "Spellcast-24.apk.part").writeBytes(ByteArray(10))
        u.check(manual = false)
        val info = (u.state.value as UpdateState.Available).info
        assertFalse("old downloads are removed", File(u.dir, "Spellcast-20.apk").exists())
        u.downloadAndVerify(info)
        val s = u.state.value
        assertTrue("state $s", s is UpdateState.ReadyToInstall)
        val file = (s as UpdateState.ReadyToInstall).file
        assertEquals(listOf("Spellcast-25.apk"), u.dir.list()!!.toList())
        assertEquals(apkBytes.size.toLong(), file.length())
        assertEquals(listOf(file), launched)

        // Already downloaded: "התקן" again does not download again.
        u.downloadAndVerify(info)
        assertEquals(1, http.downloads)

        // After the update is installed, the next start deletes the file.
        val after = updater(http, installed = 25)
        File(after.dir, "Spellcast-25.apk").writeBytes(apkBytes)
        after.cleanup()
        assertTrue(after.dir.list()!!.isEmpty())
    }

    @Test
    fun rejectsAnApkThatIsNotSpellcast() = runBlocking {
        val u = updater(FakeHttp(releaseJson(25), apkBytes), pkg = "com.evil.app")
        u.check(manual = true)
        u.downloadAndVerify((u.state.value as UpdateState.Available).info)
        val s = u.state.value
        assertTrue(s is UpdateState.Failed && s.message.contains("לא Spellcast"))
        assertTrue(launched.isEmpty())
        assertTrue("the bad file is deleted", u.dir.list()!!.isEmpty())

        // A cut download is not installed either.
        val cut = updater(FakeHttp(releaseJson(25), apkBytes).apply { failDownload = true })
        cut.check(manual = true)
        cut.downloadAndVerify((cut.state.value as UpdateState.Available).info)
        assertTrue(cut.state.value is UpdateState.Failed)
        assertTrue(cut.dir.list()!!.isEmpty())

        // Wrong size (truncated file) is caught by verify.
        val ok = updater(FakeHttp(null, apkBytes))
        val info = ReleaseParser.parse(releaseJson(25, size = apkBytes.size + 1))!!
        val f = File(ok.dir, "Spellcast-25.apk").apply { writeBytes(apkBytes) }
        assertNotNull(ok.verify(f, info))
        assertNull(ok.verify(f, ReleaseParser.parse(releaseJson(25))))
    }

    @Test
    fun asksForInstallPermissionAndContinuesWhenBack() = runBlocking {
        var allowed = false
        val u = updater(FakeHttp(releaseJson(25), apkBytes))
        u.canInstall = { allowed }
        u.check(manual = true)
        u.downloadAndVerify((u.state.value as UpdateState.Available).info)
        assertTrue(u.state.value is UpdateState.NeedsPermission)
        assertTrue(launched.isEmpty())

        // Back from Settings without switching it on: still waiting.
        u.onResume()
        assertTrue(u.state.value is UpdateState.NeedsPermission)
        // Switched on: the installer opens by itself.
        allowed = true
        u.onResume()
        assertTrue(u.state.value is UpdateState.ReadyToInstall)
        assertEquals(1, launched.size)
    }

    @Test
    fun theDialogNeverShowsOverADuel() {
        for (s in listOf(
            Screen.AiDuel(Difficulty.entries.first()), Screen.NetDuel, Screen.GroupBattle, Screen.GroupLobby, Screen.Lobby,
            Screen.BossFight(Boss.entries.first()), Screen.BossRush(), Screen.Survival, Screen.Training(), Screen.Splash,
            Screen.BossIntro(Boss.entries.first()), Screen.ProfileEdit(true),
        )) assertFalse("$s", s.isMenu())
        for (s in listOf(Screen.Menu, Screen.Settings, Screen.Campaign, Screen.Loadout)) assertTrue("$s", s.isMenu())
    }
}
