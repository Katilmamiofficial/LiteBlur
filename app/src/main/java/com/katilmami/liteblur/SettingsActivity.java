package com.katilmami.liteblur;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/**
 * Appearance and language preferences. Changes are applied immediately by
 * recreating the activity and are reported back to MainActivity.
 */
public class SettingsActivity extends Activity {

    private SharedPreferences prefs;
    private TextView themeDynamic;
    private TextView themeLight;
    private TextView themeDark;
    private TextView languageEnglish;
    private TextView languageTurkish;
    private boolean changed = false;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(ThemeHelper.wrap(LocaleHelper.wrap(newBase)));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        if (savedInstanceState != null) {
            changed = savedInstanceState.getBoolean("changed", false);
        }
        prefs = openPrefs();

        themeDynamic = findViewById(R.id.theme_dynamic);
        themeLight = findViewById(R.id.theme_light);
        themeDark = findViewById(R.id.theme_dark);
        languageEnglish = findViewById(R.id.lang_en);
        languageTurkish = findViewById(R.id.lang_tr);

        View back = findViewById(R.id.btn_back);
        back.setOnClickListener(v -> finish());

        themeDynamic.setOnClickListener(v -> switchTheme(ThemeHelper.THEME_DYNAMIC));
        themeLight.setOnClickListener(v -> switchTheme(ThemeHelper.THEME_LIGHT));
        themeDark.setOnClickListener(v -> switchTheme(ThemeHelper.THEME_DARK));

        languageEnglish.setOnClickListener(v -> switchLanguage(LocaleHelper.LANG_EN));
        languageTurkish.setOnClickListener(v -> switchLanguage(LocaleHelper.LANG_TR));

        refreshIndicators();
    }

    private SharedPreferences openPrefs() {
        try {
            return getSharedPreferences(PrefsSpec.PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (Throwable t) {
            return getSharedPreferences(PrefsSpec.PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    private void switchTheme(String theme) {
        if (theme.equals(ThemeHelper.getTheme(this))) {
            return;
        }
        prefs.edit().putString(ThemeHelper.KEY_THEME, theme).apply();
        markChanged();
        recreate();
    }

    private void switchLanguage(String language) {
        if (language.equals(LocaleHelper.getLanguage(this))) {
            return;
        }
        prefs.edit().putString(LocaleHelper.KEY_LANGUAGE, language).apply();
        markChanged();
        recreate();
    }

    private void refreshIndicators() {
        String theme = ThemeHelper.getTheme(this);
        themeDynamic.setSelected(ThemeHelper.THEME_DYNAMIC.equals(theme));
        themeLight.setSelected(ThemeHelper.THEME_LIGHT.equals(theme));
        themeDark.setSelected(ThemeHelper.THEME_DARK.equals(theme));

        String language = LocaleHelper.getLanguage(this);
        languageEnglish.setSelected(LocaleHelper.LANG_EN.equals(language));
        languageTurkish.setSelected(LocaleHelper.LANG_TR.equals(language));
    }

    private void markChanged() {
        changed = true;
        setResult(RESULT_OK);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("changed", changed);
    }

    @Override
    public void finish() {
        if (changed) {
            setResult(RESULT_OK);
        }
        super.finish();
    }
}
