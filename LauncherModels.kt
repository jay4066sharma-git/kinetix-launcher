package com.kinetix.funtouchlauncher.data

import androidx.compose.ui.graphics.ImageBitmap

enum class LayoutMode(val label: String) {
    SPINNING_WHEEL("Spinning Orbital"),
    FUNTOUCH_GRID("Funtouch Grid"),
    BENTO_DOCK("Bento Kinetic"),
    FOCUS_ARC("Focus Thumb Arc")
}

enum class TouchEffectType(val label: String) {
    WATER_RIPPLE("Water Ripple"),
    ORBITAL_BURST("Orbital Burst"),
    HALO_PULSE("Halo Pulse"),
    PRISM_TRAIL("Prism Trail"),
    NONE("Disabled (Battery)")
}

enum class IconShapeType(val label: String) {
    SQUIRCLE("Squircle"),
    CIRCLE("Circle"),
    ROUNDED("Rounded")
}

enum class BatteryProfile(val label: String, val fpsCap: Int) {
    ADAPTIVE_120("120Hz Fluid", 120),
    BALANCED_60("60Hz Balanced", 60),
    ULTRA_SAVER_30("30Hz Saver", 30)
}

data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?
)

data class VaultNote(
    val id: String,
    val title: String,
    val body: String,
    val updatedAt: String
)

data class LauncherSettings(
    val layoutMode: LayoutMode = LayoutMode.SPINNING_WHEEL,
    val touchEffect: TouchEffectType = TouchEffectType.WATER_RIPPLE,
    val iconShape: IconShapeType = IconShapeType.SQUIRCLE,
    val batteryProfile: BatteryProfile = BatteryProfile.ADAPTIVE_120,
    val lowRamMode: Boolean = false,
    val showLabels: Boolean = true,
    val wheelRadiusDp: Float = 112f
)
