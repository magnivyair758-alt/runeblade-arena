package com.spellcast.duel.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.BuildConfig
import com.spellcast.duel.R
import com.spellcast.duel.net.NetLog
import com.spellcast.duel.tr

/** The text "report a problem" copies: build, device and the multiplayer log (nothing is sent anywhere). */
fun netReport(): String = NetLog.dump(
    listOf(
        "app ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        "android ${Build.VERSION.RELEASE} (sdk ${Build.VERSION.SDK_INT})",
        "device ${Build.MANUFACTURER} ${Build.MODEL}",
    ),
)

fun copyNetReport(context: Context) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Spellcast log", netReport()))
    Toast.makeText(context, tr(R.string.net_report_copied), Toast.LENGTH_LONG).show()
}

/** A quiet link-style button under the multiplayer screens: copies the connection log to the clipboard. */
@Composable
fun ReportProblemLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Text(
        "🐞 " + tr(R.string.net_report_problem),
        color = Palette.dim, fontSize = 14.sp, textAlign = TextAlign.Center,
        textDecoration = TextDecoration.Underline,
        modifier = modifier.fillMaxWidth().testTag("report_problem").clickable { copyNetReport(context) }.padding(vertical = 10.dp),
    )
}
