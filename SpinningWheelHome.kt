package com.kinetix.funtouchlauncher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.funtouchlauncher.data.IconShapeType
import com.kinetix.funtouchlauncher.data.InstalledApp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun iconShapeFor(type: IconShapeType): Shape = when (type) {
    IconShapeType.CIRCLE -> CircleShape
    IconShapeType.ROUNDED -> RoundedCornerShape(14.dp)
    IconShapeType.SQUIRCLE -> RoundedCornerShape(18.dp)
}

@Composable
fun AppIconTile(
    app: InstalledApp,
    iconShape: IconShapeType,
    isLocked: Boolean,
    showLabel: Boolean,
    sizeDp: Int = 52,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Box(contentAlignment = Alignment.BottomEnd) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(sizeDp.dp)
                    .clip(iconShapeFor(iconShape))
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                if (app.icon != null) {
                    Image(
                        bitmap = app.icon,
                        contentDescription = app.label,
                        modifier = Modifier
                            .size((sizeDp - 4).dp)
                            .clip(iconShapeFor(iconShape))
                    )
                } else {
                    Text(
                        text = app.label.take(2).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (isLocked) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A))
                        .border(1.dp, Color.White, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = app.label,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SpinningWheelHome(
    apps: List<InstalledApp>,
    lockedPackages: Set<String>,
    iconShape: IconShapeType,
    showLabels: Boolean,
    radiusDp: Float,
    accentColor: Color,
    onLaunchApp: (InstalledApp) -> Unit
) {
    val wheelApps = apps.take(8)
    val stepDeg = if (wheelApps.isNotEmpty()) 360f / wheelApps.size else 45f
    var targetRotation by remember { mutableFloatStateOf(0f) }
    val animatedRotation by animateFloatAsState(
        targetValue = targetRotation,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 240f),
        label = "wheelRotation"
    )

    var centerOffset by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val radiusPx = with(density) { radiusDp.dp.toPx() }
    val boxSizeDp = (radiusDp * 2 + 96f).dp

    val normalized = (((-targetRotation % 360f) + 360f) % 360f)
    val focusedIndex = if (wheelApps.isNotEmpty()) {
        (normalized / stepDeg).roundToInt() % wheelApps.size
    } else 0
    val focusedApp = wheelApps.getOrNull(focusedIndex)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(boxSizeDp)
                .onSizeChanged { size ->
                    centerOffset = size.width / 2f
                }
                .pointerInput(wheelApps.size) {
                    var lastAngle = 0f
                    detectDragGestures(
                        onDragStart = { offset ->
                            lastAngle = atan2(
                                offset.y - centerOffset,
                                offset.x - centerOffset
                            ) * (180f / PI.toFloat())
                        },
                        onDragEnd = {
                            targetRotation = (targetRotation / stepDeg).roundToInt() * stepDeg
                        }
                    ) { change, _ ->
                        change.consume()
                        val currentAngle = atan2(
                            change.position.y - centerOffset,
                            change.position.x - centerOffset
                        ) * (180f / PI.toFloat())
                        var delta = currentAngle - lastAngle
                        if (delta > 180f) delta -= 360f
                        if (delta < -180f) delta += 360f
                        lastAngle = currentAngle
                        targetRotation += delta
                    }
                }
        ) {
            // Orbital ring guide
            Box(
                modifier = Modifier
                    .size((radiusDp * 2).dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .background(Color.Black.copy(alpha = 0.16f))
            )

            // Central Focus Core Dial
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .size(118.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC0F172A))
                    .border(1.5.dp, accentColor.copy(alpha = 0.7f), CircleShape)
                    .padding(10.dp)
            ) {
                Text(
                    text = "${((targetRotation % 360f + 360f) % 360f).roundToInt()}°",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp
                )
                if (focusedApp != null) {
                    Text(
                        text = focusedApp.label,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { onLaunchApp(focusedApp) },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = CircleShape,
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("Open", fontSize = 11.sp)
                    }
                }
            }

            // Orbiting App Icons
            wheelApps.forEachIndexed { index, app ->
                val angleRad = Math.toRadians((index * stepDeg + animatedRotation - 90f).toDouble())
                val xPx = (cos(angleRad) * radiusPx).roundToInt()
                val yPx = (sin(angleRad) * radiusPx).roundToInt()

                Box(
                    modifier = Modifier.offset { IntOffset(xPx, yPx) }
                ) {
                    AppIconTile(
                        app = app,
                        iconShape = iconShape,
                        isLocked = lockedPackages.contains(app.packageName),
                        showLabel = showLabels,
                        sizeDp = if (index == focusedIndex) 56 else 46,
                        onClick = { onLaunchApp(app) }
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = { targetRotation -= stepDeg }) {
                Icon(Icons.Rounded.RotateLeft, contentDescription = "Spin CCW", tint = Color.White)
            }
            Text(
                text = "Drag ring to spin",
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
            OutlinedButton(onClick = { targetRotation += stepDeg }) {
                Icon(Icons.Rounded.RotateRight, contentDescription = "Spin CW", tint = Color.White)
            }
        }
    }
}
