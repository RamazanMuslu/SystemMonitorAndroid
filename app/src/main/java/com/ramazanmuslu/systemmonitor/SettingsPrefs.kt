package com.ramazanmuslu.systemmonitor

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.net.Uri
import java.util.Locale

object SettingsPrefs {
    const val PREFS_NAME = "kiosk_prefs"
    const val KEY_TARGET_URL = "target_url"
    const val KEY_MIN_SCALE = "min_scale"
    const val KEY_MAX_SCALE = "max_scale"
    const val KEY_USER_SCALABLE = "user_scalable"
    const val KEY_LANGUAGE = "app_language"

    const val LANG_SYSTEM = "system"
    const val LANG_ENGLISH = "en"
    const val LANG_TURKISH = "tr"

    const val SCALE_MIN = 0.10f
    const val SCALE_MAX = 5.00f
    const val DEFAULT_MIN_SCALE = 0.75f
    const val DEFAULT_MAX_SCALE = 3.00f
    const val DEFAULT_USER_SCALABLE = true

    fun getTargetUrl(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_TARGET_URL, null)?.trim()
        if (!saved.isNullOrEmpty() && isValidHttpUrl(saved)) {
            return saved
        }
        return ""
    }

    fun getMinScale(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return clampScale(prefs.getFloat(KEY_MIN_SCALE, DEFAULT_MIN_SCALE))
    }

    fun getMaxScale(context: Context): Float {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val minScale = getMinScale(context)
        val maxScale = clampScale(prefs.getFloat(KEY_MAX_SCALE, DEFAULT_MAX_SCALE))
        return maxScale.coerceAtLeast(minScale)
    }

    fun isUserScalable(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_USER_SCALABLE, DEFAULT_USER_SCALABLE)
    }

    fun getLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_LANGUAGE, LANG_SYSTEM)
        return if (saved == LANG_ENGLISH || saved == LANG_TURKISH || saved == LANG_SYSTEM) {
            saved
        } else {
            LANG_SYSTEM
        }
    }

    fun resolveEffectiveLanguageTag(languagePref: String, systemLanguage: String): String {
        return when (languagePref) {
            LANG_ENGLISH -> LANG_ENGLISH
            LANG_TURKISH -> LANG_TURKISH
            else -> if (systemLanguage.equals(LANG_TURKISH, ignoreCase = true)) {
                LANG_TURKISH
            } else {
                LANG_ENGLISH
            }
        }
    }

    fun wrapContext(base: Context): Context {
        val pref = getLanguage(base)
        val systemLang = Resources.getSystem().configuration.locales[0].language
        val effectiveTag = resolveEffectiveLanguageTag(pref, systemLang)
        val locale = Locale(effectiveTag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun saveSettings(
        context: Context,
        targetUrl: String,
        minScale: Float,
        maxScale: Float,
        userScalable: Boolean,
        language: String = getLanguage(context)
    ) {
        val clampedMin = clampScale(minScale)
        val clampedMax = clampScale(maxScale).coerceAtLeast(clampedMin)
        val normalizedLang = if (language == LANG_ENGLISH || language == LANG_TURKISH) {
            language
        } else {
            LANG_SYSTEM
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TARGET_URL, targetUrl.trim())
            .putFloat(KEY_MIN_SCALE, clampedMin)
            .putFloat(KEY_MAX_SCALE, clampedMax)
            .putBoolean(KEY_USER_SCALABLE, userScalable)
            .putString(KEY_LANGUAGE, normalizedLang)
            .commit()
    }

    fun isValidHttpUrl(url: String): Boolean {
        val uri = Uri.parse(url.trim())
        return (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
    }

    fun clampScale(value: Float): Float {
        if (value.isNaN()) return DEFAULT_MIN_SCALE
        return value.coerceIn(SCALE_MIN, SCALE_MAX)
    }

    fun parseScaleInput(raw: String): Float? {
        val normalized = raw.trim().replace(',', '.')
        val parsed = normalized.toFloatOrNull() ?: return null
        if (parsed.isNaN() || parsed.isInfinite()) return null
        return parsed
    }

    fun formatScale(value: Float): String {
        return String.format(Locale.US, "%.2f", clampScale(value))
    }

    fun scaleToProgress(value: Float): Int {
        val clamped = clampScale(value)
        return kotlin.math.round((clamped - SCALE_MIN) * 100f).toInt().coerceIn(0, 490)
    }

    fun progressToScale(progress: Int): Float {
        val clampedProgress = progress.coerceIn(0, 490)
        return SCALE_MIN + clampedProgress / 100f
    }
}
