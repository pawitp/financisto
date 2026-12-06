package ru.orangesoftware.financisto.utils;

import androidx.preference.Preference;
import androidx.preference.PreferenceGroup;

public final class PreferenceUtils {

    private PreferenceUtils() {
    }

    /**
     * The app's preferences have no icons, so drop the icon gutter androidx reserves by default.
     */
    public static void removeIconSpace(Preference preference) {
        preference.setIconSpaceReserved(false);
        if (preference instanceof PreferenceGroup) {
            PreferenceGroup group = (PreferenceGroup) preference;
            for (int i = 0; i < group.getPreferenceCount(); i++) {
                removeIconSpace(group.getPreference(i));
            }
        }
    }
}
