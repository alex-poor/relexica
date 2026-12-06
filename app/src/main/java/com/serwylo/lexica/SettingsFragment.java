/*
 *  Copyright (C) 2008-2009 Rev. Johnny Healey <rev.null@gmail.com>
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.serwylo.lexica;

import android.content.res.XmlResourceParser;
import android.os.Bundle;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import com.serwylo.lexica.db.Database;

import org.xmlpull.v1.XmlPullParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsFragment extends PreferenceFragmentCompat {

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        addPreferencesFromResource(R.xml.preferences);
        getResetScoresPreference().setOnPreferenceClickListener(preference -> promptThenResetScores());

        Preference appLanguage = findPreference("appLanguage");
        if (appLanguage != null) {
            updateAppLanguageSummary(appLanguage);
            appLanguage.setOnPreferenceClickListener(p -> {
                showLanguagePicker(appLanguage);
                return true;
            });
        }
    }

    /**
     * The BCP-47 tags the app is translated into, read from res/xml/locales_config so this list
     * never drifts from the manifest's {@code android:localeConfig}.
     */
    private List<String> readLocaleTags() {
        List<String> tags = new ArrayList<>();
        try (XmlResourceParser parser = getResources().getXml(R.xml.locales_config)) {
            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && "locale".equals(parser.getName())) {
                    String name = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name");
                    if (name != null && !name.isEmpty()) {
                        tags.add(name);
                    }
                }
                event = parser.next();
            }
        } catch (Exception ignored) {
        }
        return tags;
    }

    private String nativeName(String tag) {
        Locale locale = Locale.forLanguageTag(tag);
        String name = locale.getDisplayName(locale);
        if (name.isEmpty()) {
            return tag;
        }
        return name.substring(0, 1).toUpperCase(locale) + name.substring(1);
    }

    private void updateAppLanguageSummary(Preference pref) {
        LocaleListCompat current = AppCompatDelegate.getApplicationLocales();
        if (current.isEmpty()) {
            pref.setSummary(R.string.pref_app_language_system);
        } else {
            pref.setSummary(nativeName(current.get(0).toLanguageTag()));
        }
    }

    private void showLanguagePicker(Preference pref) {
        List<String> tags = readLocaleTags();
        CharSequence[] labels = new CharSequence[tags.size() + 1];
        labels[0] = getString(R.string.pref_app_language_system);
        for (int i = 0; i < tags.size(); i++) {
            labels[i + 1] = nativeName(tags.get(i));
        }

        new AlertDialog.Builder(getContext())
                .setTitle(R.string.pref_app_language)
                .setItems(labels, (dialog, which) -> {
                    if (which == 0) {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList());
                    } else {
                        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tags.get(which - 1)));
                    }
                    updateAppLanguageSummary(pref);
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {})
                .show();
    }

    @NonNull
    private Preference getResetScoresPreference() {
        Preference preference = findPreference("resetScores");

        if (preference == null) {
            throw new IllegalArgumentException("Could not find reset scores preference.");
        }

        return preference;
    }

    public boolean promptThenResetScores() {
        new AlertDialog.Builder(getContext())
                .setTitle(getString(R.string.pref_resetScores))
                .setMessage(getString(R.string.reset_scores_prompt))
                .setPositiveButton(android.R.string.ok, (dialog, which) -> clearHighScores())
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> {})
                .create()
                .show();

        return true;
    }

    private void clearHighScores() {
        Database.writeExecutor.execute(() -> {
            Database.get(getContext()).resultDao().deleteAll();
            Toast.makeText(getContext(), R.string.high_scores_reset, Toast.LENGTH_SHORT).show();
        });
    }
}
