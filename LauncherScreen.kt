package com.kinetix.funtouchlauncher.ui

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.kinetix.funtouchlauncher.data.BatteryProfile
import com.kinetix.funtouchlauncher.data.IconShapeType
import com.kinetix.funtouchlauncher.data.InstalledApp
import com.kinetix.funtouchlauncher.data.InstalledAppsRepository
import com.kinetix.funtouchlauncher.data.LayoutMode
import com.kinetix.funtouchlauncher.data.TouchEffectType
import com.kinetix.funtouchlauncher.data.VaultNote
import com.kinetix.funtouchlauncher.security.VaultSecurityManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LauncherScreen(
    activity: FragmentActivity,
    appsRepo: InstalledAppsRepository,
    security: VaultSecurityManager
) {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary

    var allApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var settings by remember { mutableStateOf(security.loadSettings()) }
    var lockedPackages by remember { mutableStateOf(security.getLockedPackages()) }
    var hiddenPackages by remember { mutableStateOf(security.getHiddenPackages()) }

    var showDrawer by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showVault by remember { mutableStateOf(false) }
    var vaultNotes by remember { mutableStateOf<List<VaultNote>>(emptyList()) }

    var pendingLockedApp by remember { mutableStateOf<InstalledApp?>(null) }
    var requestingVaultAuth by remember { mutableStateOf(false) }

    val bursts = remember { mutableStateListOf<TouchBurstEvent>() }
    var nextBurstId by remember { mutableLongStateOf(1L) }

    LaunchedEffect(Unit) {
        allApps = appsRepo.loadLaunchableApps()
    }

    val visibleApps = remember(allApps, hiddenPackages) {
        allApps.filterNot { hiddenPackages.contains(it.packageName) }
    }

    val launchWithAppLock: (InstalledApp) -> Unit = { app ->
        if (lockedPackages.contains(app.packageName)) {
            if (security.canUseBiometrics()) {
                security.promptBiometric(
                    activity = activity,
                    title = "Unlock ${app.label}",
                    subtitle = "Protected by Kinetix App Lock",
                    onSuccess = { appsRepo.launchApp(app.packageName) },
                    onError = { pendingLockedApp = app }
                )
            } else {
                pendingLockedApp = app
            }
        } else {
            appsRepo.launchApp(app.packageName)
        }
    }

    val openVaultAuthenticated: () -> Unit = {
        if (security.isPinConfigured() && security.canUseBiometrics()) {
            security.promptBiometric(
                activity = activity,
                title = "Open Secure Vault",
                subtitle = "Authenticate to view hidden apps and notes",
                onSuccess = {
                    vaultNotes = security.getVaultNotes()
                    showVault = true
                },
                onError = { requestingVaultAuth = true }
            )
        } else {
            requestingVaultAuth = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.24f))
            .pointerInput(settings.touchEffect) {
                detectTapGestures(
                    onDoubleTap = {
                        val modes = LayoutMode.entries
                        val next = modes[(modes.indexOf(settings.layoutMode) + 1) % modes.size]
                        settings = settings.copy(layoutMode = next)
                        security.saveSettings(settings)
                    },
                    onTap = { pos ->
                        bursts.add(TouchBurstEvent(nextBurstId++, pos, System.currentTimeMillis()))
                    }
                )
            }
            .pointerInput(Unit) {
                var totalDrag = 0f
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (totalDrag < -90f) {
                            showDrawer = true
                        } else if (totalDrag > 90f) {
                            expandSystemNotificationShade(context)
                        }
                        totalDrag = 0f
                    }
                ) { _, dragAmount ->
                    totalDrag += dragAmount
                }
            }
    ) {
        TouchEffectsCanvas(
            bursts = bursts,
            effectType = settings.touchEffect,
            accentColor = accent,
            lowRamMode = settings.lowRamMode,
            onPruneExpired = { cutoff -> bursts.removeAll { it.createdAtMs < cutoff } }
        )

        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Funtouch 14 Clock & Live Memory/Battery Widget
            FuntouchTopWidget(
                batteryProfile = settings.batteryProfile,
                lowRamMode = settings.lowRamMode,
                accent = accent
            )

            // Shapeshifting Home Screen Area
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(targetState = settings.layoutMode, label = "shapeshift") { mode ->
                    when (mode) {
                        LayoutMode.SPINNING_WHEEL -> SpinningWheelHome(
                            apps = visibleApps,
                            lockedPackages = lockedPackages,
                            iconShape = settings.iconShape,
                            showLabels = settings.showLabels,
                            radiusDp = settings.wheelRadiusDp,
                            accentColor = accent,
                            onLaunchApp = launchWithAppLock
                        )

                        LayoutMode.FUNTOUCH_GRID -> LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(visibleApps.take(16), key = { it.packageName }) { app ->
                                AppIconTile(
                                    app = app,
                                    iconShape = settings.iconShape,
                                    isLocked = lockedPackages.contains(app.packageName),
                                    showLabel = settings.showLabels,
                                    onClick = { launchWithAppLock(app) }
                                )
                            }
                        }

                        LayoutMode.BENTO_DOCK -> LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(visibleApps.take(8), key = { it.packageName }) { app ->
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = Color(0xCC0F172A)
                                    ),
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { launchWithAppLock(app) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        AppIconTile(
                                            app = app,
                                            iconShape = settings.iconShape,
                                            isLocked = lockedPackages.contains(app.packageName),
                                            showLabel = false,
                                            sizeDp = 42,
                                            onClick = { launchWithAppLock(app) }
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = app.label,
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        LayoutMode.FOCUS_ARC -> LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(visibleApps.take(9), key = { it.packageName }) { app ->
                                AppIconTile(
                                    app = app,
                                    iconShape = settings.iconShape,
                                    isLocked = lockedPackages.contains(app.packageName),
                                    showLabel = settings.showLabels,
                                    onClick = { launchWithAppLock(app) }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Dock & Quick Launcher Controls
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xBB0F172A))
                        .padding(vertical = 10.dp, horizontal = 8.dp)
                ) {
                    IconButton(onClick = { showDrawer = true }) {
                        Icon(Icons.Rounded.Apps, contentDescription = "Drawer", tint = Color.White)
                    }
                    IconButton(onClick = {
                        val modes = LayoutMode.entries
                        val next = modes[(modes.indexOf(settings.layoutMode) + 1) % modes.size]
                        settings = settings.copy(layoutMode = next)
                        security.saveSettings(settings)
                    }) {
                        Icon(Icons.Rounded.Layers, contentDescription = "Shapeshift", tint = Color.White)
                    }
                    IconButton(onClick = openVaultAuthenticated) {
                        Icon(Icons.Rounded.Security, contentDescription = "Secure Vault", tint = accent)
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Launcher Settings", tint = Color.White)
                    }
                }
            }
        }

        // App Drawer Modal
        if (showDrawer) {
            var searchQuery by remember { mutableStateOf("") }
            val filtered = visibleApps.filter {
                it.label.contains(searchQuery.trim(), ignoreCase = true)
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF20B1120))
                    .safeDrawingPadding()
                    .padding(16.dp)
            ) {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "App Drawer",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { showDrawer = false }) {
                            Text("Close", color = accent)
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search apps...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(filtered, key = { it.packageName }) { app ->
                            AppIconTile(
                                app = app,
                                iconShape = settings.iconShape,
                                isLocked = lockedPackages.contains(app.packageName),
                                showLabel = true,
                                onClick = {
                                    showDrawer = false
                                    launchWithAppLock(app)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Launcher Settings, App Lock, & Battery Optimizer Modal
        if (showSettings) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF50B1120))
                    .safeDrawingPadding()
                    .padding(16.dp)
            ) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Kinetix Funtouch 14 Settings",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = { showSettings = false }) {
                                Text("Done", color = accent)
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Set Kinetix as Default Funtouch Home App")
                        }
                    }

                    item {
                        Text("Shapeshifting Layout", color = Color.White, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LayoutMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.layoutMode == mode,
                                    onClick = {
                                        settings = settings.copy(layoutMode = mode)
                                        security.saveSettings(settings)
                                    },
                                    label = { Text(mode.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    item {
                        Text("Animated Touch Effect", color = Color.White, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TouchEffectType.entries.take(4).forEach { effect ->
                                FilterChip(
                                    selected = settings.touchEffect == effect,
                                    onClick = {
                                        settings = settings.copy(touchEffect = effect)
                                        security.saveSettings(settings)
                                    },
                                    label = { Text(effect.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    item {
                        Text("Battery & Low-RAM Optimization", color = Color.White, fontWeight = FontWeight.Medium)
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Low-RAM Everyday Mode", color = Color.White.copy(alpha = 0.85f))
                            Switch(
                                checked = settings.lowRamMode,
                                onCheckedChange = {
                                    settings = settings.copy(lowRamMode = it)
                                    security.saveSettings(settings)
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BatteryProfile.entries.forEach { bp ->
                                FilterChip(
                                    selected = settings.batteryProfile == bp,
                                    onClick = {
                                        settings = settings.copy(batteryProfile = bp)
                                        security.saveSettings(settings)
                                    },
                                    label = { Text(bp.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    item {
                        Text("App Lock & Vault Cloaking", color = Color.White, fontWeight = FontWeight.Medium)
                    }

                    items(allApps, key = { it.packageName }) { app ->
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = app.label,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                lockedPackages = security.toggleLockedPackage(app.packageName)
                            }) {
                                Text(
                                    if (lockedPackages.contains(app.packageName)) "Locked" else "Lock",
                                    color = if (lockedPackages.contains(app.packageName)) accent else Color.Gray
                                )
                            }
                            TextButton(onClick = {
                                hiddenPackages = security.toggleHiddenPackage(app.packageName)
                            }) {
                                Text(
                                    if (hiddenPackages.contains(app.packageName)) "Hidden" else "Hide",
                                    color = if (hiddenPackages.contains(app.packageName)) Color(0xFF34D399) else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }

        // Secure Vault Overlay (decrypted only after PIN / Biometric check)
        if (showVault) {
            var newTitle by remember { mutableStateOf("") }
            var newBody by remember { mutableStateOf("") }
            val hiddenApps = allApps.filter { hiddenPackages.contains(it.packageName) }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFA050810))
                    .safeDrawingPadding()
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Secure Vault",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = {
                            vaultNotes = emptyList()
                            showVault = false
                        }) {
                            Text("Lock & Exit", color = accent)
                        }
                    }

                    if (hiddenApps.isNotEmpty()) {
                        Text("Hidden Apps", color = Color.Gray, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            hiddenApps.take(5).forEach { app ->
                                AppIconTile(
                                    app = app,
                                    iconShape = settings.iconShape,
                                    isLocked = false,
                                    showLabel = true,
                                    sizeDp = 44,
                                    onClick = {
                                        vaultNotes = emptyList()
                                        showVault = false
                                        appsRepo.launchApp(app.packageName)
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it.take(80) },
                        placeholder = { Text("Encrypted note title") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newBody,
                        onValueChange = { newBody = it.take(1000) },
                        placeholder = { Text("Private encrypted note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            if (newTitle.isNotBlank() && newBody.isNotBlank()) {
                                val updated = listOf(
                                    VaultNote(
                                        id = System.currentTimeMillis().toString(),
                                        title = newTitle.trim(),
                                        body = newBody.trim(),
                                        updatedAt = "Saved"
                                    )
                                ) + vaultNotes
                                vaultNotes = updated
                                security.saveVaultNotes(updated)
                                newTitle = ""
                                newBody = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Encrypted Note")
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(vaultNotes, key = { it.id }) { note ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF111827))
                            ) {
                                Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
                                    Text(note.title, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text(note.body, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // PIN Verification / First-Run Setup Dialog
        if (pendingLockedApp != null || requestingVaultAuth) {
            PinAuthDialog(
                title = if (pendingLockedApp != null) "Unlock ${pendingLockedApp!!.label}" else "Open Secure Vault",
                security = security,
                onDismiss = {
                    pendingLockedApp = null
                    requestingVaultAuth = false
                },
                onAuthenticated = {
                    val target = pendingLockedApp
                    val openVault = requestingVaultAuth
                    pendingLockedApp = null
                    requestingVaultAuth = false
                    if (target != null) {
                        appsRepo.launchApp(target.packageName)
                    } else if (openVault) {
                        vaultNotes = security.getVaultNotes()
                        showVault = true
                    }
                }
            )
        }
    }
}

@Composable
private fun FuntouchTopWidget(
    batteryProfile: BatteryProfile,
    lowRamMode: Boolean,
    accent: Color
) {
    val context = LocalContext.current
    val timeText = remember {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }
    val dateText = remember {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date())
    }
    val memInfo = remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
    }
    val availMb = memInfo.availMem / (1024 * 1024)
    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    val batteryPct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xBB0F172A)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column {
                Text(timeText, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                Text(dateText, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        tint = accent
                    )
                    Text(
                        text = "$batteryPct% · ${batteryProfile.fpsCap}Hz",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = "${availMb} MB free · ${if (lowRamMode) "Low-RAM" else "Standard"}",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun PinAuthDialog(
    title: String,
    security: VaultSecurityManager,
    onDismiss: () -> Unit,
    onAuthenticated: () -> Unit
) {
    val isSetup = !security.isPinConfigured()
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isSetup) "Create 4-Digit Security PIN" else title) },
        text = {
            Column {
                Text(
                    if (isSetup) {
                        "Set a 4-digit PIN to protect locked apps and your encrypted vault."
                    } else {
                        "Enter your 4-digit security PIN."
                    },
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        pin = it.filter(Char::isDigit).take(4)
                        errorMsg = null
                    },
                    placeholder = { Text("4-digit PIN") },
                    singleLine = true
                )
                if (errorMsg != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(errorMsg!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val waitSec = security.getLockoutRemainingSeconds()
                    if (waitSec > 0) {
                        errorMsg = "Locked out. Try again in ${waitSec}s."
                        return@Button
                    }
                    if (isSetup) {
                        if (security.setupPin(pin)) {
                            onAuthenticated()
                        } else {
                            errorMsg = "Enter exactly 4 numeric digits."
                        }
                    } else {
                        if (security.verifyPin(pin)) {
                            onAuthenticated()
                        } else {
                            val rem = security.getLockoutRemainingSeconds()
                            errorMsg = if (rem > 0) "Too many attempts. Locked for ${rem}s." else "Incorrect PIN."
                        }
                    }
                }
            ) {
                Text(if (isSetup) "Save PIN" else "Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Suppress("PrivateApi")
private fun expandSystemNotificationShade(context: Context) {
    runCatching {
        val statusBarService = context.getSystemService("statusbar")
        val statusBarManager = Class.forName("android.app.StatusBarManager")
        statusBarManager.getMethod("expandNotificationsPanel").invoke(statusBarService)
    }
}
