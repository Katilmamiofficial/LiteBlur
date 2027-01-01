package com.katilmami.liteblur;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/**
 * Applies the in-app appearance choice: Dynamic follows the system (and the
 * wallpaper-derived Monet palette), Light forces the day palette and Dark
 * forces the night palette.
 */
final class ThemeHelper {

    static final String KEY_THEME = "theme_mode";
    static final String THEME_DYNAMIC = "dynamic";
    static final String THEME_LIGHT = "light";
    static final String THEME_DARK = "dark";

    private ThemeHelper() {
    }

    static String getTheme(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(
                PrefsSpec.PREFS_NAME, Context.MODE_PRIVATE);
        String theme = prefs.getString(KEY_THEME, THEME_DYNAMIC);
        if (THEME_LIGHT.equals(theme) || THEME_DARK.equals(theme)) {
            return theme;
        }
        return THEME_DYNAMIC;
    }

    static Context wrap(Context base) {
        String theme = getTheme(base);
        if (THEME_DYNAMIC.equals(theme)) {
            return base;
        }
        int nightMode = THEME_DARK.equals(theme)
                ? Configuration.UI_MODE_NIGHT_YES
                : Configuration.UI_MODE_NIGHT_NO;
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | nightMode;
        return base.createConfigurationContext(config);
    }
}
