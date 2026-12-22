package com.example.core

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

data class AppLanguageOption(
    val tag: String,
    val nativeName: String,
    val englishHint: String,
)

/**
 * Offline-first in-app locale manager supporting Android 10 through Android 16:
 * - Android 13+ (API 33+): Delegates to system [LocaleManager.setApplicationLocales] (per-app language).
 * - Android 10–12 (API 29–32): Persists selected BCP-47 tag in SharedPreferences, wraps
 *   [MainActivity.attachBaseContext], and triggers [Activity.recreate].
 */
object LocaleManagerHelper {

    private const val PREFS_NAME = "akit_locale_prefs"
    private const val KEY_LANGUAGE_TAG = "selected_language_tag"

    val supportedLanguages: List<AppLanguageOption> = listOf(
        AppLanguageOption(tag = "", nativeName = "System Default", englishHint = "Device"),
        AppLanguageOption(tag = "en", nativeName = "English", englishHint = "EN"),
        AppLanguageOption(tag = "bn", nativeName = "বাংলা", englishHint = "Bengali"),
        AppLanguageOption(tag = "hi", nativeName = "हिन्दी", englishHint = "Hindi"),
        AppLanguageOption(tag = "zh-CN", nativeName = "简体中文", englishHint = "Chinese"),
        AppLanguageOption(tag = "es", nativeName = "Español", englishHint = "Spanish"),
        AppLanguageOption(tag = "ar", nativeName = "العربية", englishHint = "Arabic"),
        AppLanguageOption(tag = "ja", nativeName = "日本語", englishHint = "Japanese"),
        AppLanguageOption(tag = "de", nativeName = "Deutsch", englishHint = "German"),
        AppLanguageOption(tag = "in", nativeName = "Bahasa Indonesia", englishHint = "Indonesian"),
    )

    fun getCurrentLanguageTag(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            val tags = lm?.applicationLocales?.toLanguageTags().orEmpty()
            if (tags.isNotBlank()) {
                val first = tags.substringBefore(',').trim()
                return normalizeTag(first)
            }
            return ""
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return normalizeTag(prefs.getString(KEY_LANGUAGE_TAG, "").orEmpty())
    }

    fun applyLocale(activity: Activity, languageTag: String) {
        val normalized = normalizeTag(languageTag)
        val prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_LANGUAGE_TAG, normalized).apply()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = activity.getSystemService(LocaleManager::class.java)
            val list = if (normalized.isEmpty()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(normalized)
            }
            runCatching { lm?.applicationLocales = list }
        } else {
            updateLegacyResources(activity, normalized)
            activity.recreate()
        }
    }

    fun wrapContext(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return base
        }
        val tag = runCatching {
            val prefs = base.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            normalizeTag(prefs.getString(KEY_LANGUAGE_TAG, "").orEmpty())
        }.getOrDefault("")
        if (tag.isEmpty()) return base

        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    @Suppress("DEPRECATION")
    private fun updateLegacyResources(context: Context, tag: String) {
        val locale = if (tag.isEmpty()) {
            LocaleList.getDefault().get(0) ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(tag)
        }
        Locale.setDefault(locale)
        val res = context.resources
        val config = Configuration(res.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        res.updateConfiguration(config, res.displayMetrics)
    }

    private fun normalizeTag(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return when (trimmed.lowercase(Locale.ROOT)) {
            "id", "in", "id-id", "in-id" -> "in"
            "zh", "zh-cn", "zh-hans", "zh-hans-cn" -> "zh-CN"
            else -> trimmed
        }
    }
}
