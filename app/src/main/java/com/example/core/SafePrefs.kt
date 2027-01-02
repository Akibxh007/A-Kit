package com.example.core

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import com.example.feature.update.UpdateCheckWorker

/**
 * Centralized, crash-proof preference access, enum parsing, schema migration, and floating-point
 * math sanitization helpers.
 *
 * Prevents:
 * - ClassCastException when upgrading from older app versions with changed preference key types
 * - IllegalArgumentException when an old enum constant was renamed or removed
 * - NaN / Infinity / division-by-zero crashes in battery telemetry & Jetpack Compose Canvas drawing
 */
object SafePrefs {
    private const val TAG = "SafePrefs"
    private const val META_PREFS_NAME = "akit_schema_meta"
    private const val KEY_SCHEMA_VERSION = "pref_schema_version"

    /**
     * Bump whenever preference schemas or enum sets change across releases.
     * v3 = A-Kit v1.8.0 (Desk Clock, crash-loop self-healing, battery health prefs sanitization).
     */
    const val PREF_SCHEMA_VERSION = 3

    private val VALID_AOD_ANIM_KEYS = setOf(
        "pure_amoled_black",
        "power_stream",
        "liquid_charge_level",
        "electric_flux_arcs",
        "cinematic_aurora_ribbon",
        "orbital_energy_core",
        "sonic_pulse_waves",
    )

    private val VALID_UI_STYLE_KEYS = setOf(
        "liquid_glass",
        "glassmorphism",
        "neumorphism",
        "claymorphism",
        "aurora_ui",
        "fluent_design",
        "material_ui",
        "apple_hig",
        "material_you",
        "one_ui",
        "carbon_design",
    )

    private val VALID_THEME_MODE_KEYS = setOf("system", "light", "dark", "amoled")

    private val VALID_FONT_KEYS = setOf(
        "system_default",
        "inter",
        "outfit",
        "space_grotesk",
        "poppins",
        "plus_jakarta_sans",
        "jetbrains_mono",
        "montserrat",
        "sora",
        "manrope",
        "syne",
    )

    @Volatile
    private var migrationCompleted = false

    fun getString(prefs: SharedPreferences, key: String, default: String? = null): String? =
        prefs.safeGetString(key, default)

    fun getInt(prefs: SharedPreferences, key: String, default: Int = 0): Int =
        prefs.safeGetInt(key, default)

    fun getFloat(prefs: SharedPreferences, key: String, default: Float = 0f): Float =
        prefs.safeGetFloat(key, default)

    fun getLong(prefs: SharedPreferences, key: String, default: Long = 0L): Long =
        prefs.safeGetLong(key, default)

    fun getBoolean(prefs: SharedPreferences, key: String, default: Boolean = false): Boolean =
        prefs.safeGetBoolean(key, default)

    inline fun <reified T : Enum<T>> safeEnumValueOf(savedName: String?, defaultValue: T): T {
        if (savedName.isNullOrBlank()) return defaultValue
        return runCatching {
            enumValues<T>().firstOrNull { it.name.equals(savedName.trim(), ignoreCase = true) }
        }.getOrNull() ?: defaultValue
    }

    /**
     * Runs once per process on cold start (from Application.onCreate and MainActivity.onCreate)
     * to sanitize incompatible preference types or removed enum keys left over from older versions
     * without wiping valid user settings.
     */
    fun runSchemaMigrationIfNeeded(context: Context) {
        if (migrationCompleted) return
        synchronized(this) {
            if (migrationCompleted) return
            runCatching {
                val app = context.applicationContext
                val meta = app.getSharedPreferences(META_PREFS_NAME, Context.MODE_PRIVATE)
                val storedVersion = meta.safeGetInt(KEY_SCHEMA_VERSION, 0)
                if (storedVersion < PREF_SCHEMA_VERSION) {
                    sanitizeFastStylePrefs(app)
                    sanitizeBatteryHealthPrefs(app)
                    sanitizeUpdatePrefs(app)
                    meta.edit().putInt(KEY_SCHEMA_VERSION, PREF_SCHEMA_VERSION).apply()
                    Log.i(TAG, "Migrated preference schema from v$storedVersion to v$PREF_SCHEMA_VERSION")
                }
            }.onFailure { err ->
                Log.w(TAG, "Schema migration encountered recoverable error: ${err.message}")
            }
            migrationCompleted = true
        }
    }

    private fun sanitizeFastStylePrefs(context: Context) {
        runCatching {
            val prefs = context.getSharedPreferences("akit_ui_style_prefs", Context.MODE_PRIVATE)
            val all = runCatching { prefs.all }.getOrDefault(emptyMap())
            if (all.isEmpty()) return
            val editor = prefs.edit()
            var dirty = false

            fun sanitizeStringKey(key: String, validSet: Set<String>?, fallback: String? = null) {
                val raw = all[key] ?: return
                if (raw !is String) {
                    if (fallback != null) editor.putString(key, fallback) else editor.remove(key)
                    dirty = true
                } else if (validSet != null && raw !in validSet) {
                    if (fallback != null) editor.putString(key, fallback) else editor.remove(key)
                    dirty = true
                }
            }

            sanitizeStringKey("app_ui_style", VALID_UI_STYLE_KEYS, "liquid_glass")
            sanitizeStringKey("aod_background_theme", VALID_AOD_ANIM_KEYS, "pure_amoled_black")
            sanitizeStringKey("theme_mode", VALID_THEME_MODE_KEYS, "dark")
            sanitizeStringKey("app_font_family", VALID_FONT_KEYS, "system_default")
            sanitizeStringKey("accent_swatch", null, null)

            if (dirty) editor.apply()
        }
    }

    private fun sanitizeBatteryHealthPrefs(context: Context) {
        val storeNames = listOf("akit_battery_health_prefs", "akit_battery_health_v1")
        val floatKeys = setOf(
            "calibrated_full_mah",
            "last_hw_full_mah",
            "calibrated_full_capacity_mah",
            "hardware_full_capacity_mah",
        )
        val intKeys = setOf(
            "calibration_sessions",
            "design_capacity_anchor",
            "design_capacity_mah",
            "calibration_session_count",
        )
        val longKeys = setOf("last_updated_ms", "last_calibrated_at_ms")
        val stringKeys = setOf("hardware_health_source")

        storeNames.forEach { name ->
            runCatching {
                val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
                val all = runCatching { prefs.all }.getOrDefault(emptyMap())
                if (all.isEmpty()) return@forEach
                val editor = prefs.edit()
                var dirty = false

                for ((key, value) in all) {
                    when {
                        key in floatKeys && (value !is Float || !value.isFinite() || value <= 0f) -> {
                            editor.remove(key)
                            dirty = true
                        }
                        key in intKeys && value !is Int -> {
                            editor.remove(key)
                            dirty = true
                        }
                        key in longKeys && value !is Long -> {
                            editor.remove(key)
                            dirty = true
                        }
                        key in stringKeys && value !is String -> {
                            editor.remove(key)
                            dirty = true
                        }
                    }
                }
                if (dirty) editor.apply()
            }
        }
    }

    private fun sanitizeUpdatePrefs(context: Context) {
        runCatching {
            val prefs = context.getSharedPreferences(UpdateCheckWorker.PREFS_NAME, Context.MODE_PRIVATE)
            val all = runCatching { prefs.all }.getOrDefault(emptyMap())
            if (all.isEmpty()) return
            val editor = prefs.edit()
            var dirty = false
            val raw = all[UpdateCheckWorker.KEY_LAST_NOTIFIED_TAG]
            if (raw != null && raw !is String) {
                editor.remove(UpdateCheckWorker.KEY_LAST_NOTIFIED_TAG)
                dirty = true
            }
            if (all.containsKey("last_notified_tag")) {
                editor.remove("last_notified_tag")
                dirty = true
            }
            if (dirty) editor.apply()
        }
    }
}

fun SharedPreferences.safeGetString(key: String, default: String? = null): String? {
    return runCatching { getString(key, default) }.getOrDefault(default)
}

fun SharedPreferences.safeGetInt(key: String, default: Int = 0): Int {
    return runCatching { getInt(key, default) }.getOrElse {
        runCatching { getLong(key, default.toLong()).toInt() }.getOrDefault(default)
    }
}

fun SharedPreferences.safeGetFloat(key: String, default: Float = 0f): Float {
    return runCatching {
        val value = getFloat(key, default)
        if (value.isFinite()) value else default
    }.getOrElse {
        runCatching { getInt(key, default.toInt()).toFloat() }.getOrDefault(default)
    }
}

fun SharedPreferences.safeGetLong(key: String, default: Long = 0L): Long {
    return runCatching { getLong(key, default) }.getOrElse {
        runCatching { getInt(key, default.toInt()).toLong() }.getOrDefault(default)
    }
}

fun SharedPreferences.safeGetBoolean(key: String, default: Boolean = false): Boolean {
    return runCatching { getBoolean(key, default) }.getOrDefault(default)
}

fun <T> Preferences.safeGet(key: Preferences.Key<T>, default: T): T {
    return runCatching { this[key] ?: default }.getOrDefault(default)
}

fun <T> Preferences.safeGetOrNull(key: Preferences.Key<T>): T? {
    return runCatching { this[key] }.getOrNull()
}

fun Float.safeFinite(default: Float = 0f): Float =
    if (isNaN() || isInfinite()) default else this

fun Double.safeFinite(default: Double = 0.0): Double =
    if (isNaN() || isInfinite()) default else this

fun Float.safeUnitProgress(default: Float = 0f): Float =
    safeFinite(default).coerceIn(0f, 1f)
