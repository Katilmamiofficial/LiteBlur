package com.katilmami.liteblur;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

/**
 * Applies the in-app language selection to the Activity context.
 * English is the default; Turkish is the only alternative.
 */
final class LocaleHelper {

    static final String KEY_LANGUAGE = "language";
    static final String LANG_EN = "en";
    static final String LANG_TR = "tr";

    private LocaleHelper() {
    }

    static String getLanguage(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                PrefsSpec.PREFS_NAME, Context.MODE_PRIVATE);
        String language = prefs.getString(KEY_LANGUAGE, LANG_EN);
        return LANG_TR.equals(language) ? LANG_TR : LANG_EN;
    }

    static Context wrap(Context base) {
        String language = getLanguage(base);
        Locale locale = new Locale(language);
        Locale.setDefault(locale);

        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }
}
