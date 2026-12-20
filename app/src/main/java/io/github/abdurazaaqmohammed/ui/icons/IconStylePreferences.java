package io.github.abdurazaaqmohammed.ui.icons;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;

public final class IconStylePreferences {
    public static final String KEY_FOLDER_ICON_STYLE = "folder_icon_style";
    public static final String KEY_APP_ICON_STYLE = "app_icon_style";
    public static final String LEGACY_KEY_USE_3D_ICONS = "use_3d_icons";

    public static final String FOLDER_CLASSIC = "classic";
    public static final String FOLDER_3D = "3d";
    public static final String FOLDER_PAPER = "paper";
    public static final String FOLDER_DESKTOP = "desktop";
    public static final String FOLDER_MATERIAL = "material";
    public static final String FOLDER_MATERIAL_YOU = "material_you";
    public static final String FOLDER_DUOTONE = "duotone";

    public static final String NAV_CLASSIC = "classic";
    public static final String NAV_3D = "3d";
    public static final String NAV_MODERN = "modern";
    public static final String NAV_SIMPLE = "simple";
    public static final String NAV_LINEAR = "linear";

    private final SharedPreferences prefs;

    public IconStylePreferences(Context context) {
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext());
    }

    public String getFolderIconStyle() {
        if (!prefs.contains(KEY_FOLDER_ICON_STYLE) && prefs.getBoolean(LEGACY_KEY_USE_3D_ICONS, false)) {
            return FOLDER_3D;
        }
        return prefs.getString(KEY_FOLDER_ICON_STYLE, FOLDER_DESKTOP);
    }

    public void setFolderIconStyle(String style) {
        prefs.edit()
                .putString(KEY_FOLDER_ICON_STYLE, style)
                .putBoolean(LEGACY_KEY_USE_3D_ICONS, FOLDER_3D.equals(style))
                .apply();
    }

    public String getAppIconStyle() {
        return prefs.getString(KEY_APP_ICON_STYLE, NAV_SIMPLE);
    }

    public void setAppIconStyle(String style) {
        prefs.edit().putString(KEY_APP_ICON_STYLE, style).apply();
    }

    /** Human-readable preset name for a folder/file icon style key. */
    public static String folderStyleLabel(String style) {
        if (style == null) return "Desktop";
        switch (style) {
            case FOLDER_CLASSIC: return "Classic";
            case FOLDER_3D: return "3D";
            case FOLDER_PAPER: return "Paper";
            case FOLDER_MATERIAL: return "Material";
            case FOLDER_MATERIAL_YOU: return "Material You";
            case FOLDER_DUOTONE: return "Duotone";
            case FOLDER_DESKTOP:
            default: return "Desktop";
        }
    }

    /** Human-readable preset name for an app (side bar and buttons) icon style key. */
    public static String appStyleLabel(String style) {
        if (style == null) return "Simple";
        switch (style) {
            case NAV_CLASSIC: return "Classic";
            case NAV_3D: return "3D";
            case NAV_MODERN: return "Modern";
            case NAV_LINEAR: return "Linear";
            case NAV_SIMPLE:
            default: return "Simple";
        }
    }

    public void registerListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }

    public void unregisterListener(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener);
    }
}
