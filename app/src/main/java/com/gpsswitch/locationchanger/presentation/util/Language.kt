package com.gpsswitch.locationchanger.presentation.util

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** Switches between Arabic and English. Android redraws the app and flips it to right-to-left for Arabic. */
fun toggleAppLanguage() {
    val current = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val next = if (current.startsWith("ar")) "en" else "ar"
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(next))
}
