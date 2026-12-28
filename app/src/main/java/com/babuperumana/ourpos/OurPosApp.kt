package com.babuperumana.ourpos

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.babuperumana.ourpos.data.PosDatabaseHelper

class OurPosApp : Application() {
    val db: PosDatabaseHelper by lazy { PosDatabaseHelper(this) }

    override fun onCreate() {
        super.onCreate()
        val settings = db.getStoreSettings()
        if (settings.appLanguage.isNotBlank() && settings.appLanguage != "system") {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(settings.appLanguage)
            )
        }
    }
}
