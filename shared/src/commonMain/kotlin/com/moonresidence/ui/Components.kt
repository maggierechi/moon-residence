package com.moonresidence.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

object UiColors {
    val lavender = Color(0xFFA98BF5)
    val ink = Color(0xFF17132B)
    val card = Color(0xCC12152A)
    val cardBorder = Color(0x33FFFFFF)
    val cyan = Color(0xFF7FE7FF)
    val text = Color(0xFFF3F1FA)
    val textDim = Color(0xFFB9B6CC)
}

/** Translucent dark card used for hints and readouts. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(UiColors.card)
            .border(1.dp, UiColors.cardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) { content() }
}

@Composable
fun HintCard(text: String, modifier: Modifier = Modifier) {
    GlassCard(modifier.widthIn(max = 460.dp)) {
        Text(text, color = UiColors.text, fontSize = 15.sp, lineHeight = 20.sp)
    }
}

@Composable
fun PrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(containerColor = UiColors.lavender, contentColor = UiColors.ink),
    ) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@Composable
fun SecondaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) UiColors.cyan.copy(alpha = 0.25f) else UiColors.card,
            contentColor = UiColors.text,
        ),
    ) {
        Text(label, fontSize = 14.sp)
    }
}

/**
 * Virtual thumbstick. Reports x (right = +1) and y (up = +1) in -1..1, and snaps back to centre on release.
 */
@Composable
fun Joystick(onChange: (Float, Float) -> Unit, modifier: Modifier = Modifier) {
    var knob by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .size(150.dp)
            .clip(CircleShape)
            .background(Color(0x2EFFFFFF))
            .border(2.dp, Color(0x55FFFFFF), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.width / 2f
                    fun update(p: Offset) {
                        var d = p - center
                        val len = d.getDistance()
                        if (len > radius) d = d * (radius / len)
                        knob = d
                        onChange(d.x / radius, -d.y / radius)
                    }
                    update(down.position)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        update(change.position)
                        change.consume()
                    }
                    knob = Offset.Zero
                    onChange(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .offset { IntOffset(knob.x.roundToInt(), knob.y.roundToInt()) }
                .size(62.dp)
                .clip(CircleShape)
                .background(UiColors.lavender.copy(alpha = 0.9f))
                .border(2.dp, Color(0x99FFFFFF), CircleShape)
        )
    }
}

/** An arrow that points toward a target; [angle] is radians, 0 = straight up (ahead), positive = to the left. */
@Composable
fun DirectionArrow(angle: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.size(34.dp).clip(CircleShape).background(Color(0x33FFFFFF)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "▲",
            color = UiColors.cyan,
            fontSize = 18.sp,
            modifier = Modifier.rotate(-angle * 180f / kotlin.math.PI.toFloat()),
        )
    }
}

/** Card with a title, subtitle and scrollable body text, used for exhibits. */
@Composable
fun InfoCard(title: String, subtitle: String, body: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier.widthIn(max = 520.dp)) {
        Column {
            Text(title, color = UiColors.text, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = UiColors.cyan, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.heightIn(max = 230.dp).verticalScroll(rememberScrollState())) {
                Text(body, color = UiColors.text, fontSize = 15.sp, lineHeight = 21.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PrimaryButton("Close", onClose)
            }
        }
    }
}
