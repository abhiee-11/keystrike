package com.hidgamepad

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** The pill's body: near-black, so it reads as an island on any wallpaper. */
private val PillBlack = Color(0xFF0B0B0F)

/**
 * Dot colour is a pure function of the phase, so "green means connected" can be tested
 * without a device. Red means action is needed (setup or Bluetooth off); grey is terminal.
 */
fun islandDotColor(phase: IslandPhase): Color = when (phase) {
    IslandPhase.CONNECTED -> Color(0xFF34C759)
    IslandPhase.SETUP_NEEDED -> Color(0xFFFF3B30)
    IslandPhase.BLUETOOTH_OFF -> Color(0xFFFF3B30)
    IslandPhase.UNSUPPORTED -> Color(0xFF8E8E93)
}

/**
 * The collapsed island: a black pill with one state dot, sitting beside the camera hole.
 *
 * [pillHeight] is the pill itself, in pixels. The overlay window is taller — at least 48 dp, so
 * the target is comfortable — so the pill is drawn at its own height at the window's top edge
 * and the extra band below stays invisible while still being tappable.
 */
@Composable
fun IslandPill(phase: IslandPhase, dotStart: Int, pillHeight: Int = 0, onClick: () -> Unit) {
    val density = LocalDensity.current
    val dotStartDp = with(density) { dotStart.toDp() }
    // The whole overlay window is the tap target — including the invisible band under the pill —
    // so a touch anywhere in and around the island expands it, not only the thin drawn capsule.
    Box(Modifier.fillMaxSize().clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (pillHeight > 0) Modifier.height(with(density) { pillHeight.toDp() }) else Modifier.fillMaxSize())
                .clip(RoundedCornerShape(percent = 50))
                .background(PillBlack),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .offset(x = dotStartDp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(islandDotColor(phase)),
            )
        }
    }
}
