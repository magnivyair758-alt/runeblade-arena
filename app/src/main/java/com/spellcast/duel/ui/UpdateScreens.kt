package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.BuildConfig
import com.spellcast.duel.update.ReleaseInfo
import com.spellcast.duel.update.UpdateState
import com.spellcast.duel.update.Updater
import kotlinx.coroutines.delay
import java.util.Locale

/** Screens where an update dialog may appear: menus only, never a duel, a lobby or training. */
fun Screen.isMenu(): Boolean = when (this) {
    Screen.Menu, Screen.Settings, Screen.Spellbook, Screen.Loadout, Screen.Shop, Screen.Wardrobe, Screen.SpellColors,
    Screen.AiSelect, Screen.ArenaSelect, Screen.Campaign, Screen.SurvivalLobby, Screen.Daily, is Screen.Hub -> true
    else -> false
}

private fun mb(bytes: Long) = String.format(Locale.US, "%.1f", bytes / (1024f * 1024f))

/** "גרסה חדשה זמינה!" and the steps after it: download, permission, install. */
@Composable
fun UpdateDialog(state: UpdateState, updater: Updater) {
    val context = LocalContext.current
    val info: ReleaseInfo = when (state) {
        is UpdateState.Available -> state.info
        is UpdateState.Downloading -> state.info
        is UpdateState.NeedsPermission -> state.info
        is UpdateState.ReadyToInstall -> state.info
        is UpdateState.Failed -> state.info
        else -> return
    }
    // Back = the secondary button.
    BackHandler {
        if (state is UpdateState.Downloading) updater.cancelDownload() else updater.later()
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xE605020C))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .testTag("updateDialog"),
        contentAlignment = Alignment.Center,
    ) {
        Panel(Modifier.padding(20.dp).fillMaxWidth(), border = Palette.gold) {
            val title = when (state) {
                is UpdateState.Downloading -> tr(R.string.updatescreens_downloading_the_update)
                is UpdateState.NeedsPermission -> tr(R.string.updatescreens_one_more_approval)
                is UpdateState.ReadyToInstall -> tr(R.string.updatescreens_the_update_is_ready)
                is UpdateState.Failed -> tr(R.string.updatescreens_the_update_failed)
                else -> tr(R.string.updatescreens_a_new_version_is_available)
            }
            Text(title, style = glowStyle(Palette.gold, 26), modifier = Modifier.fillMaxWidth())
            VerticalSpace(6.dp)
            Text(
                tr(R.string.updatescreens_version_x_build_x, ltr(info.versionName), info.versionCode),
                color = Palette.text, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Text(
                tr(R.string.updatescreens_your_version_x_build_x, ltr(BuildConfig.VERSION_NAME), updater.installedCode),
                color = Palette.dim, fontSize = 13.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            VerticalSpace(12.dp)
            when (state) {
                is UpdateState.Available -> {
                    Notes(info)
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.updatescreens_update_now), color = Palette.green, height = 54.dp, modifier = Modifier.testTag("updateNow")) { updater.startDownload() }
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.updatescreens_later), color = Palette.violet, height = 46.dp, modifier = Modifier.testTag("updateLater")) { updater.later() }
                }
                is UpdateState.Downloading -> {
                    XpBar(state.fraction, Modifier.fillMaxWidth().testTag("updateProgress"))
                    VerticalSpace(6.dp)
                    Text(
                        if (state.total > 0) tr(R.string.updatescreens_downloaded_x_x, ltr("${mb(state.bytes)} / ${mb(state.total)} MB"), (state.fraction * 100).toInt())
                        else tr(R.string.updatescreens_downloaded_x, ltr("${mb(state.bytes)} MB")),
                        color = Palette.text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.grouplobbyscreen_cancel), color = Palette.violet, height = 46.dp) { updater.cancelDownload() }
                }
                is UpdateState.NeedsPermission -> {
                    Text(
                        tr(R.string.updatescreens_to_update_android_needs_to_allow_spe),
                        color = Palette.text, fontSize = 15.sp, modifier = Modifier.fillMaxWidth(),
                    )
                    VerticalSpace(6.dp)
                    Text(
                        tr(R.string.updatescreens_1_tap_the_open_settings_button_below) +
                            tr(R.string.updatescreens_2_turn_on_the_allow_from_this_source) +
                            tr(R.string.updatescreens_3_come_back_to_the_game_back_button),
                        color = Palette.dim, fontSize = 14.sp, modifier = Modifier.fillMaxWidth(),
                    )
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.permissions_open_settings), color = Palette.cyan, height = 54.dp, modifier = Modifier.testTag("updateSettings")) { updater.openInstallSettings(context) }
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.updatescreens_later), color = Palette.violet, height = 46.dp) { updater.later() }
                }
                is UpdateState.ReadyToInstall -> {
                    Text(
                        tr(R.string.updatescreens_on_android_s_install_screen_tap_upda),
                        color = Palette.text, fontSize = 15.sp, modifier = Modifier.fillMaxWidth(),
                    )
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.updatescreens_install_now), color = Palette.green, height = 54.dp, modifier = Modifier.testTag("updateInstall")) { updater.install(context) }
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.updatescreens_later), color = Palette.violet, height = 46.dp) { updater.later() }
                }
                is UpdateState.Failed -> {
                    Text(state.message, color = Palette.red, fontSize = 15.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    VerticalSpace(14.dp)
                    MagicButton(tr(R.string.campaignscreens_try_again), color = Palette.green, height = 54.dp) { updater.startDownload() }
                    VerticalSpace(8.dp)
                    MagicButton(tr(R.string.updatescreens_close), color = Palette.violet, height = 46.dp) { updater.later() }
                }
                else -> {}
            }
        }
    }
}

@Composable
private fun Notes(info: ReleaseInfo) {
    if (info.notes.isBlank()) return
    Text(tr(R.string.updatescreens_what_s_new), color = Palette.cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    VerticalSpace(4.dp)
    Box(
        Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp))
            .background(Color(0x33000000)).padding(10.dp)
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (line in info.notes.lines()) {
                // Each line in its own direction: release notes may be English.
                Text(
                    line, color = Palette.text, fontSize = 13.sp,
                    style = TextStyle(textDirection = TextDirection.Content),
                    modifier = Modifier.fillMaxWidth().testTag("updateNotes"),
                )
            }
        }
    }
}

/** "בדוק עדכונים" in Settings, with the result of a manual check. */
@Composable
fun UpdateSettingsPanel(state: UpdateState, updater: Updater) {
    Panel(Modifier.fillMaxWidth()) {
        Text(tr(R.string.updatescreens_updates), color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        VerticalSpace(8.dp)
        MagicButton(
            if (state is UpdateState.Checking) tr(R.string.updatescreens_checking) else tr(R.string.updatescreens_check_for_updates),
            color = Palette.cyan, height = 52.dp, enabled = state !is UpdateState.Checking,
            modifier = Modifier.testTag("checkUpdates"),
        ) { updater.checkNow() }
        VerticalSpace(6.dp)
        val status = when (state) {
            UpdateState.UpToDate -> tr(R.string.updatescreens_you_have_the_latest_version)
            UpdateState.Offline -> tr(R.string.updatescreens_no_internet_connection_try_again_lat)
            else -> tr(R.string.updatescreens_the_game_checks_for_a_new_version_by)
        }
        Text(
            status, fontSize = 13.sp, modifier = Modifier.testTag("updateStatus"),
            color = when (state) { UpdateState.UpToDate -> Palette.green; UpdateState.Offline -> Palette.red; else -> Palette.dim },
        )
        if (state is UpdateState.UpToDate || state is UpdateState.Offline) {
            LaunchedEffect(state) { delay(6000); updater.clearStatus() }
        }
    }
}
