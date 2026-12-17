package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.spellcast.duel.data.InputMode
import com.spellcast.duel.game.CastingSetup
import com.spellcast.duel.input.HandStatus
import com.spellcast.duel.input.HandTracker

fun hasPermission(context: Context, p: String) =
    ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

/** A runtime permission with its Hebrew explanation. */
data class PermissionInfo(val permission: String?, val title: String, val reason: String)

/** Every permission Nearby Connections needs on this Android version (null = granted at install). */
fun nearbyPermissions(): List<PermissionInfo> {
    val list = ArrayList<PermissionInfo>()
    if (Build.VERSION.SDK_INT >= 31) {
        list += PermissionInfo(Manifest.permission.BLUETOOTH_SCAN, tr(R.string.permissions_bluetooth_scanning), tr(R.string.permissions_to_find_wizards_who_are_near_you))
        list += PermissionInfo(Manifest.permission.BLUETOOTH_ADVERTISE, tr(R.string.permissions_bluetooth_advertising), tr(R.string.permissions_so_other_wizards_can_find_the_arena))
        list += PermissionInfo(Manifest.permission.BLUETOOTH_CONNECT, tr(R.string.permissions_bluetooth_connecting), tr(R.string.permissions_to_connect_to_your_opponent_s_phone))
    }
    if (Build.VERSION.SDK_INT >= 33) {
        list += PermissionInfo(Manifest.permission.NEARBY_WIFI_DEVICES, tr(R.string.permissions_nearby_wi_fi_devices), tr(R.string.permissions_to_create_a_fast_direct_wi_fi_connec))
    } else {
        list += PermissionInfo(Manifest.permission.ACCESS_FINE_LOCATION, tr(R.string.permissions_location), tr(R.string.permissions_on_this_version_of_android_finding_n))
    }
    list += PermissionInfo(null, tr(R.string.permissions_wi_fi_state_automatic), tr(R.string.permissions_to_check_and_turn_on_wi_fi_for_the_d))
    return list
}

fun missingNearby(context: Context): List<String> =
    nearbyPermissions().mapNotNull { it.permission }.filter { !hasPermission(context, it) }

/**
 * Gate for Nearby permissions: explains every permission in Hebrew before asking, and shows a
 * friendly screen with a link to app settings when they were denied.
 */
@Composable
fun NearbyPermissionGate(onBack: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var recheck by remember { mutableIntStateOf(0) }
    var denied by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { recheck++ }
    val missing = remember(recheck) { missingNearby(context) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        denied = result.values.any { !it }
        recheck++
    }
    if (missing.isEmpty()) {
        content()
        return
    }
    FullScreenBox {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(if (denied) tr(R.string.permissions_permissions_needed) else tr(R.string.permissions_before_we_start), onBack)
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (denied) tr(R.string.permissions_without_these_permissions_the_phones)
                    else tr(R.string.permissions_to_fight_a_friend_without_internet_t),
                    color = Palette.text, fontSize = 16.sp,
                )
                for (p in nearbyPermissions()) {
                    val ok = p.permission == null || hasPermission(context, p.permission)
                    Panel(Modifier.fillMaxWidth(), border = if (ok) Palette.green else Palette.violet) {
                        Text((if (ok) "✓ " else "• ") + p.title, color = if (ok) Palette.green else Palette.cyan, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(p.reason, color = Palette.dim, fontSize = 14.sp)
                    }
                }
                VerticalSpace(8.dp)
                if (denied) {
                    MagicButton(tr(R.string.permissions_open_app_settings), color = Palette.gold) { openAppSettings(context) }
                    MagicButton(tr(R.string.campaignscreens_try_again), color = Palette.violet) { launcher.launch(missing.toTypedArray()) }
                } else {
                    MagicButton(tr(R.string.permissions_allow_permissions), color = Palette.cyan) { launcher.launch(missing.toTypedArray()) }
                }
                VerticalSpace(24.dp)
            }
        }
    }
}

/** Session memory so we don't nag about the camera every duel. */
object CameraChoice {
    var declinedThisSession = false
}

/**
 * Hosts the front camera preview (darkened by the scene) and the hand tracker, handling the
 * camera permission with Hebrew explanations. Sets [CastingSetup.airActive] when tracking runs.
 */
@Composable
fun CastingCamera(casting: CastingSetup) {
    val context = LocalContext.current
    val tracker = casting.hand
    val wantAir = casting.mode != InputMode.TOUCH && tracker != null && HandTracker.modelAvailable(context)
    var recheck by remember { mutableIntStateOf(0) }
    var showExplain by remember { mutableStateOf(false) }
    var showDenied by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { recheck++ }
    val granted = remember(recheck) { hasPermission(context, Manifest.permission.CAMERA) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        recheck++
        if (!ok) showDenied = true
    }
    LaunchedEffect(wantAir, granted) {
        if (wantAir && !granted && !CameraChoice.declinedThisSession) showExplain = true
        if (granted) { showExplain = false; showDenied = false }
    }

    if (wantAir && granted && tracker != null) {
        val owner = LocalLifecycleOwner.current
        val previewView = remember {
            PreviewView(context).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
        }
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        DisposableEffect(tracker) {
            tracker.start(owner, previewView)
            onDispose {
                tracker.stop()
                casting.airActive = false
            }
        }
        val status by tracker.status.collectAsState()
        LaunchedEffect(status) { casting.airActive = status == HandStatus.RUNNING }
    } else {
        casting.airActive = false
    }

    if (showExplain) {
        PermissionDialog(
            title = tr(R.string.permissions_casting_spells_in_the_air),
            body = tr(R.string.permissions_spellcast_uses_the_front_camera_to_r),
            primary = tr(R.string.permissions_allow_camera),
            onPrimary = { showExplain = false; launcher.launch(Manifest.permission.CAMERA) },
            secondary = tr(R.string.permissions_play_with_touch),
            onSecondary = { showExplain = false; CameraChoice.declinedThisSession = true },
        )
    }
    if (showDenied) {
        PermissionDialog(
            title = tr(R.string.permissions_the_camera_is_blocked),
            body = tr(R.string.permissions_without_the_camera_permission_you_ca),
            primary = tr(R.string.permissions_open_settings),
            onPrimary = { showDenied = false; openAppSettings(context) },
            secondary = tr(R.string.permissions_continue_with_touch),
            onSecondary = { showDenied = false; CameraChoice.declinedThisSession = true },
        )
    }
}

@Composable
fun PermissionDialog(title: String, body: String, primary: String, onPrimary: () -> Unit, secondary: String, onSecondary: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xCC05020C)), contentAlignment = Alignment.Center) {
        Panel(Modifier.padding(24.dp).fillMaxWidth(), border = Palette.cyan) {
            Text(title, style = glowStyle(Palette.cyan, 24), modifier = Modifier.fillMaxWidth())
            VerticalSpace(12.dp)
            Text(body, color = Palette.text, fontSize = 16.sp)
            VerticalSpace(20.dp)
            MagicButton(primary, color = Palette.cyan, height = 56.dp, onClick = onPrimary)
            VerticalSpace(10.dp)
            MagicButton(secondary, color = Palette.violet, height = 50.dp, onClick = onSecondary)
        }
    }
}
