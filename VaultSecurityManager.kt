package com.kinetix.funtouchlauncher.security

import android.content.Context
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.kinetix.funtouchlauncher.data.BatteryProfile
import com.kinetix.funtouchlauncher.data.IconShapeType
import com.kinetix.funtouchlauncher.data.LauncherSettings
import com.kinetix.funtouchlauncher.data.LayoutMode
import com.kinetix.funtouchlauncher.data.TouchEffectType
import com.kinetix.funtouchlauncher.data.VaultNote
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class VaultSecurityManager(private val context: Context) {

    private val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    // Backed by Android Keystore AES-256-GCM encryption
    private val prefs = EncryptedSharedPreferences.create(
        context,
        "kinetix_encrypted_vault_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    private var failedAttempts = 0
    private var lockoutUntilMs = 0L

    fun isPinConfigured(): Boolean {
        return !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank() &&
            !prefs.getString(KEY_PIN_SALT, null).isNullOrBlank()
    }

    fun getLockoutRemainingSeconds(): Int {
        val diff = lockoutUntilMs - System.currentTimeMillis()
        return if (diff > 0) ((diff + 999) / 1000).toInt() else 0
    }

    fun setupPin(pin: String): Boolean {
        if (!pin.matches(Regex("^\\d{4}$"))) return false
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
        failedAttempts = 0
        lockoutUntilMs = 0L
        return true
    }

    fun verifyPin(pin: String): Boolean {
        if (getLockoutRemainingSeconds() > 0) return false
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val hashB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(hashB64, Base64.NO_WRAP)
        val actual = pbkdf2(pin, salt)
        val match = MessageDigest.isEqual(expected, actual)
        if (match) {
            failedAttempts = 0
            lockoutUntilMs = 0L
        } else {
            failedAttempts++
            if (failedAttempts >= 5) {
                lockoutUntilMs = System.currentTimeMillis() + 30_000L
            }
        }
        return match
    }

    fun canUseBiometrics(): Boolean {
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    fun promptBiometric(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    failedAttempts = 0
                    lockoutUntilMs = 0L
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString.toString())
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }

    fun getLockedPackages(): Set<String> =
        prefs.getStringSet(KEY_LOCKED_PKGS, emptySet())?.toSet() ?: emptySet()

    fun toggleLockedPackage(pkg: String): Set<String> {
        val next = getLockedPackages().toMutableSet()
        if (!next.add(pkg)) next.remove(pkg)
        prefs.edit().putStringSet(KEY_LOCKED_PKGS, next).apply()
        return next
    }

    fun getHiddenPackages(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_PKGS, emptySet())?.toSet() ?: emptySet()

    fun toggleHiddenPackage(pkg: String): Set<String> {
        val next = getHiddenPackages().toMutableSet()
        if (!next.add(pkg)) next.remove(pkg)
        prefs.edit().putStringSet(KEY_HIDDEN_PKGS, next).apply()
        return next
    }

    fun getVaultNotes(): List<VaultNote> {
        val raw = prefs.getString(KEY_VAULT_NOTES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                VaultNote(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    body = obj.optString("body"),
                    updatedAt = obj.optString("updatedAt")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveVaultNotes(notes: List<VaultNote>) {
        val arr = JSONArray()
        notes.take(100).forEach { note ->
            arr.put(
                JSONObject().apply {
                    put("id", note.id)
                    put("title", note.title.take(80))
                    put("body", note.body.take(1000))
                    put("updatedAt", note.updatedAt)
                }
            )
        }
        prefs.edit().putString(KEY_VAULT_NOTES, arr.toString()).apply()
    }

    fun loadSettings(): LauncherSettings {
        val defaults = loadDefaultAssetProfile()
        return LauncherSettings(
            layoutMode = runCatching {
                LayoutMode.valueOf(prefs.getString(KEY_LAYOUT, defaults.layoutMode.name)!!)
            }.getOrDefault(defaults.layoutMode),
            touchEffect = runCatching {
                TouchEffectType.valueOf(prefs.getString(KEY_TOUCH_EFFECT, defaults.touchEffect.name)!!)
            }.getOrDefault(defaults.touchEffect),
            iconShape = runCatching {
                IconShapeType.valueOf(prefs.getString(KEY_ICON_SHAPE, defaults.iconShape.name)!!)
            }.getOrDefault(defaults.iconShape),
            batteryProfile = runCatching {
                BatteryProfile.valueOf(prefs.getString(KEY_BATTERY, defaults.batteryProfile.name)!!)
            }.getOrDefault(defaults.batteryProfile),
            lowRamMode = prefs.getBoolean(KEY_LOW_RAM, defaults.lowRamMode),
            showLabels = prefs.getBoolean(KEY_SHOW_LABELS, defaults.showLabels),
            wheelRadiusDp = prefs.getFloat(KEY_WHEEL_RADIUS, defaults.wheelRadiusDp).coerceIn(92f, 130f)
        )
    }

    fun saveSettings(settings: LauncherSettings) {
        prefs.edit()
            .putString(KEY_LAYOUT, settings.layoutMode.name)
            .putString(KEY_TOUCH_EFFECT, settings.touchEffect.name)
            .putString(KEY_ICON_SHAPE, settings.iconShape.name)
            .putString(KEY_BATTERY, settings.batteryProfile.name)
            .putBoolean(KEY_LOW_RAM, settings.lowRamMode)
            .putBoolean(KEY_SHOW_LABELS, settings.showLabels)
            .putFloat(KEY_WHEEL_RADIUS, settings.wheelRadiusDp)
            .apply()
    }

    private fun loadDefaultAssetProfile(): LauncherSettings {
        return runCatching {
            val raw = context.assets.open("kinetix_profile.json").bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            val layout = when (json.optString("layoutMode")) {
                "funtouch-grid" -> LayoutMode.FUNTOUCH_GRID
                "bento-dock" -> LayoutMode.BENTO_DOCK
                "focus-arc" -> LayoutMode.FOCUS_ARC
                else -> LayoutMode.SPINNING_WHEEL
            }
            val effect = when (json.optString("touchEffect")) {
                "orbital-burst" -> TouchEffectType.ORBITAL_BURST
                "halo-pulse" -> TouchEffectType.HALO_PULSE
                "prism-trail" -> TouchEffectType.PRISM_TRAIL
                "none" -> TouchEffectType.NONE
                else -> TouchEffectType.WATER_RIPPLE
            }
            val battery = when (json.optString("batteryProfile")) {
                "balanced-60" -> BatteryProfile.BALANCED_60
                "ultra-saver-30" -> BatteryProfile.ULTRA_SAVER_30
                else -> BatteryProfile.ADAPTIVE_120
            }
            LauncherSettings(
                layoutMode = layout,
                touchEffect = effect,
                batteryProfile = battery,
                lowRamMode = json.optBoolean("lowRamMode", false),
                showLabels = json.optBoolean("showIconLabels", true)
            )
        }.getOrDefault(LauncherSettings())
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(spec)
            .encoded
    }

    private companion object {
        const val KEY_PIN_HASH = "pin_hash"
        const val KEY_PIN_SALT = "pin_salt"
        const val KEY_LOCKED_PKGS = "locked_pkgs"
        const val KEY_HIDDEN_PKGS = "hidden_pkgs"
        const val KEY_VAULT_NOTES = "vault_notes"
        const val KEY_LAYOUT = "layout_mode"
        const val KEY_TOUCH_EFFECT = "touch_effect"
        const val KEY_ICON_SHAPE = "icon_shape"
        const val KEY_BATTERY = "battery_profile"
        const val KEY_LOW_RAM = "low_ram_mode"
        const val KEY_SHOW_LABELS = "show_labels"
        const val KEY_WHEEL_RADIUS = "wheel_radius"
    }
}
