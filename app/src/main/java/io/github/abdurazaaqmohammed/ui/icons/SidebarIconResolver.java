package io.github.abdurazaaqmohammed.ui.icons;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Side bar icon for an item key in the chosen "App icons" preset. The 3D, Modern, Simple and
 * Linear art is OpenManager's own (ui3d_*, uimodern_*, uisimple_*, uilucide_*); Classic keeps
 * Darknet's badge glyphs.
 */
public final class SidebarIconResolver {
    public static final String KEY_ROOT = "root";
    public static final String KEY_INTERNAL = "internal";
    public static final String KEY_DOWNLOADS = "downloads";
    public static final String KEY_ANDROID_DATA = "android_data";
    public static final String KEY_APKTOOL = "apktool";
    public static final String KEY_APPLICATIONS = "applications";
    public static final String KEY_RUNNING_APPS = "running_apps";
    public static final String KEY_TEXT_EDITOR = "text_editor";
    public static final String KEY_TERMINAL = "terminal";
    public static final String KEY_CONNECTIONS = "connections";
    public static final String KEY_ADD_STORAGE = "add_storage";
    public static final String KEY_RECYCLE_BIN = "recycle_bin";

    private SidebarIconResolver() {}

    /** {classic, 3d, modern, simple, linear} */
    private static int[] row(int classic, int d3, int modern, int simple, int linear) {
        return new int[]{classic, d3, modern, simple, linear};
    }

    private static int[] rowFor(String itemKey) {
        if (itemKey == null) itemKey = KEY_INTERNAL;
        switch (itemKey) {
            case KEY_ROOT: return row(R.drawable.ic_side_root_dir, R.drawable.ui3d_root, R.drawable.uimodern_root, R.drawable.uisimple_root, R.drawable.uilucide_root);
            case KEY_DOWNLOADS: return row(R.drawable.ic_side_downloads, R.drawable.ui3d_downloads, R.drawable.uimodern_downloads, R.drawable.uisimple_downloads, R.drawable.uilucide_downloads);
            case KEY_ANDROID_DATA: return row(R.drawable.ic_side_android_data, R.drawable.ui3d_androiddata, R.drawable.uimodern_androiddata, R.drawable.uisimple_androiddata, R.drawable.uilucide_androiddata);
            case KEY_APKTOOL: return row(R.drawable.ic_side_apktool, R.drawable.ui3d_apktool, R.drawable.uimodern_apktool, R.drawable.uisimple_apktool, R.drawable.uilucide_apktool);
            case KEY_APPLICATIONS: return row(R.drawable.ic_side_applications, R.drawable.ui3d_installedapps, R.drawable.uimodern_installedapps, R.drawable.uisimple_installedapps, R.drawable.uilucide_installedapps);
            case KEY_RUNNING_APPS: return row(R.drawable.ic_side_running_apps, R.drawable.ui3d_runningapps, R.drawable.uimodern_runningapps, R.drawable.uisimple_runningapps, R.drawable.uilucide_runningapps);
            case KEY_TEXT_EDITOR: return row(R.drawable.ic_side_text_editor, R.drawable.ui3d_texteditor, R.drawable.uimodern_texteditor, R.drawable.uisimple_texteditor, R.drawable.uilucide_texteditor);
            case KEY_TERMINAL: return row(R.drawable.ic_side_terminal, R.drawable.ui3d_terminal, R.drawable.uimodern_terminal, R.drawable.uisimple_terminal, R.drawable.uilucide_terminal);
            case KEY_CONNECTIONS: return row(R.drawable.ic_side_connections, R.drawable.ui3d_connections, R.drawable.uimodern_connections, R.drawable.uisimple_connections, R.drawable.uilucide_connections);
            case KEY_ADD_STORAGE: return row(R.drawable.add_24px, R.drawable.ui3d_addstorage, R.drawable.uimodern_addstorage, R.drawable.uisimple_addstorage, R.drawable.uilucide_addstorage);
            case KEY_RECYCLE_BIN: return row(R.drawable.baseline_delete_24, R.drawable.ui3d_recyclebin, R.drawable.uimodern_recyclebin, R.drawable.uisimple_recyclebin, R.drawable.uilucide_recyclebin);
            case KEY_INTERNAL:
            default: return row(R.drawable.ic_side_internal_storage, R.drawable.ui3d_internal, R.drawable.uimodern_internal, R.drawable.uisimple_internal, R.drawable.uilucide_internal);
        }
    }

    static int column(String navStyle) {
        if (IconStylePreferences.NAV_3D.equals(navStyle)) return 1;
        if (IconStylePreferences.NAV_MODERN.equals(navStyle)) return 2;
        if (IconStylePreferences.NAV_SIMPLE.equals(navStyle)) return 3;
        if (IconStylePreferences.NAV_LINEAR.equals(navStyle)) return 4;
        return 0;
    }

    public static int resolve(String itemKey, String navStyle) {
        return rowFor(itemKey)[column(navStyle)];
    }

    public static boolean shouldHideItemBox(String navStyle) {
        return IconStylePreferences.NAV_SIMPLE.equals(navStyle) || IconStylePreferences.NAV_LINEAR.equals(navStyle);
    }

    public static boolean shouldTintWithAccent(String navStyle) {
        return IconStylePreferences.NAV_LINEAR.equals(navStyle);
    }
}
