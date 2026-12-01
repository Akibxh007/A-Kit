package com.example.core

import android.content.SharedPreferences

/**
 * Type-safe SharedPreferences and floating-point math sanitization helpers.
 * Prevents ClassCastException crashes on corrupted/migrated preference files
 * and eliminates NaN/Infinity/division-by-zero crashes in battery telemetry & Canvas rendering.
 */
fun SharedPreferences.safeGetString(key: String, default: String? = null): String? {
    return try {
        getString(key, default)
    } catch (_: ClassCastException) {
        default
    } catch (_: Throwable) {
        default
    }
}

fun SharedPreferences.safeGetInt(key: String, default: Int = 0): Int {
    return try {
        getInt(key, default)
    } catch (_: ClassCastException) {
        try {
            getLong(key, default.toLong()).toInt()
        } catch (_: Throwable) {
            default
        }
    } catch (_: Throwable) {
        default
    }
}

fun SharedPreferences.safeGetFloat(key: String, default: Float = 0f): Float {
    return try {
        val value = getFloat(key, default)
        if (value.isFinite()) value else default
    } catch (_: ClassCastException) {
        try {
            getInt(key, default.toInt()).toFloat()
        } catch (_: Throwable) {
            default
        }
    } catch (_: Throwable) {
        default
    }
}

fun SharedPreferences.safeGetLong(key: String, default: Long = 0L): Long {
    return try {
        getLong(key, default)
    } catch (_: ClassCastException) {
        try {
            getInt(key, default.toInt()).toLong()
        } catch (_: Throwable) {
            default
        }
    } catch (_: Throwable) {
        default
    }
}

fun SharedPreferences.safeGetBoolean(key: String, default: Boolean = false): Boolean {
    return try {
        getBoolean(key, default)
    } catch (_: ClassCastException) {
        default
    } catch (_: Throwable) {
        default
    }
}

fun Float.safeFinite(default: Float = 0f): Float =
    if (isNaN() || isInfinite()) default else this

fun Double.safeFinite(default: Double = 0.0): Double =
    if (isNaN() || isInfinite()) default else this

fun Float.safeUnitProgress(default: Float = 0f): Float =
    safeFinite(default).coerceIn(0f, 1f)
