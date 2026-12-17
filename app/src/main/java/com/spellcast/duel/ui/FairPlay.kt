package com.spellcast.duel.ui

import com.spellcast.duel.R
import com.spellcast.duel.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spellcast.duel.audio.Sfx
import com.spellcast.duel.audio.SoundEngine

/**
 * The "fair battle" switch of a PvP lobby: when on, nobody's spell upgrades count (off by default:
 * everyone fights with their upgrades, applied by the host). Only
 * the host can change it ([onToggle] null = shown only). [note] explains when upgrades still
 * don't count (an older phone in the room).
 */
@Composable
fun FairPlayChip(fair: Boolean, onToggle: (() -> Unit)?, note: String? = null, modifier: Modifier = Modifier) {
    val color = if (fair) Palette.green else Palette.gold
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .clickable(enabled = onToggle != null) { SoundEngine.play(Sfx.CLICK, 0.5f); onToggle?.invoke() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("fairPlay"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (fair) "⚖" else "✨", fontSize = 24.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (fair) tr(R.string.fairplay_fair_play_on) else tr(R.string.fairplay_fair_play_off),
                color = color, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            )
            Text(
                if (fair) tr(R.string.fairplay_magic_shop_upgrades_don_t_count_ever) else tr(R.string.fairplay_magic_shop_upgrades_count_in_the_fig),
                color = Palette.text, fontSize = 13.sp,
            )
            if (note != null) Text(note, color = Palette.dim, fontSize = 12.sp)
            if (onToggle == null) Text(tr(R.string.fairplay_the_host_decides), color = Palette.dim, fontSize = 12.sp)
        }
        if (onToggle != null) {
            Text(
                if (fair) tr(R.string.fairplay_turn_off) else tr(R.string.fairplay_turn_on),
                color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = 0.35f)).padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** Shown when the host allows upgrades but an older phone in the room can't apply them. */
val FAIR_PLAY_FORCED_NOTE = tr(R.string.fairplay_one_of_the_phones_has_an_old_version)
