package com.limelight.utils;

import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.preference.PreferenceManager;

import androidx.activity.ComponentActivity;

import com.limelight.R;
import com.limelight.preferences.PreferenceConfiguration;

public abstract class LocalizedActivity extends ComponentActivity {
    private String initialLanguage;

    private static String language(Context context) {
        String saved = PreferenceManager.getDefaultSharedPreferences(context).getString(
                PreferenceConfiguration.LANGUAGE_PREF_STRING, PreferenceConfiguration.DEFAULT_LANGUAGE);
        for (String tag : context.getResources().getStringArray(R.array.language_values)) {
            if (tag.equals(saved)) return tag;
        }
        PreferenceConfiguration.completeLanguagePreferenceMigration(context);
        return PreferenceConfiguration.DEFAULT_LANGUAGE;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            initialLanguage = language(base);
            if (!PreferenceConfiguration.DEFAULT_LANGUAGE.equals(initialLanguage)) {
                Configuration override = new Configuration();
                override.setLocales(LocaleList.forLanguageTags(initialLanguage));
                applyOverrideConfiguration(override);
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LocaleManager manager = getSystemService(LocaleManager.class);
            LocaleList current = manager.getApplicationLocales();
            if (!current.isEmpty()) {
                String language = current.get(0).getLanguage();
                if (!language.equals("en") && !language.equals("zh") && !language.equals("ja")) {
                    manager.setApplicationLocales(LocaleList.getEmptyLocaleList());
                }
            }
            String legacyLanguage = language(this);
            if (!PreferenceConfiguration.DEFAULT_LANGUAGE.equals(legacyLanguage)) {
                manager.setApplicationLocales(LocaleList.forLanguageTags(legacyLanguage));
                PreferenceConfiguration.completeLanguagePreferenceMigration(this);
            }
        }
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        // Preferences inflated before the language change still hold their original strings.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && !initialLanguage.equals(language(this))) {
            recreate();
        }
    }
}
