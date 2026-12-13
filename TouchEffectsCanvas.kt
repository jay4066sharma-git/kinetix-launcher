package com.kinetix.funtouchlauncher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.kinetix.funtouchlauncher.data.TouchEffectType
import kotlin.math.cos
import kotlin.math.sin

data class TouchBurstEvent(
    val id: Long,
    val position: Offset,
    val createdAtMs: Long
)

@Composable
fun TouchEffectsCanvas(
    bursts: List<TouchBurstEvent>,
    effectType: TouchEffectType,
    accentColor: Color,
    lowRamMode: Boolean,
    onPruneExpired: (Long) -> Unit
) {
    if (effectType == TouchEffectType.NONE || bursts.isEmpty()) return

    var frameTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val durationMs = if (lowRamMode) 360L else 560L

    LaunchedEffect(bursts.size) {
        while (bursts.isNotEmpty()) {
            withFrameNanos {
                val now = System.currentTimeMillis()
                frameTick = now
                onPruneExpired(now - durationMs)
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val now = frameTick
        bursts.forEach { burst ->
            val progress = ((now - burst.createdAtMs).toFloat() / durationMs).coerceIn(0f, 1f)
            val alpha = (1f - progress).coerceIn(0f, 1f)

            when (effectType) {
                TouchEffectType.WATER_RIPPLE -> {
                    drawCircle(
                        color = accentColor.copy(alpha = alpha * 0.75f),
                        radius = 18f + progress * 96f,
                        center = burst.position,
                        style = Stroke(width = 4f * (1f - progress * 0.5f))
                    )
                }

                TouchEffectType.HALO_PULSE -> {
                    drawCircle(
                        color = accentColor.copy(alpha = alpha * 0.35f),
                        radius = 24f + progress * 110f,
                        center = burst.position
                    )
                }

                TouchEffectType.ORBITAL_BURST -> {
                    val count = if (lowRamMode) 4 else 8
                    for (i in 0 until count) {
                        val angle = (i * 2.0 * Math.PI) / count
                        val dist = 14f + progress * 86f
                        val cx = burst.position.x + (cos(angle) * dist).toFloat()
                        val cy = burst.position.y + (sin(angle) * dist).toFloat()
                        drawCircle(
                            color = if (i % 2 == 0) accentColor.copy(alpha = alpha) else Color.White.copy(alpha = alpha),
                            radius = (1f - progress * 0.7f) * 8f,
                            center = Offset(cx, cy)
                        )
                    }
                }

                TouchEffectType.PRISM_TRAIL -> {
                    drawCircle(
                        color = accentColor.copy(alpha = alpha * 0.65f),
                        radius = (1f - progress) * 20f,
                        center = burst.position,
                        style = Stroke(width = 3f)
                    )
                }

                TouchEffectType.NONE -> Unit
            }
        }
    }
}
