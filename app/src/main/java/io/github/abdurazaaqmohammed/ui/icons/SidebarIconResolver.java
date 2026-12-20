package io.github.abdurazaaqmohammed.ui.icons;

import io.github.abdurazaaqmohammed.MPManager.R;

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

    private SidebarIconResolver() {}

    public static int resolve(String itemKey, String navStyle) {
        boolean isLinear = IconStylePreferences.NAV_LINEAR.equals(navStyle);
        if (itemKey == null) return isLinear ? R.drawable.ic_lin_internal : R.drawable.ic_side_internal_storage;
        switch (itemKey) {
            case KEY_ROOT: return isLinear ? R.drawable.ic_lin_root : R.drawable.ic_side_root_dir;
            case KEY_INTERNAL: return isLinear ? R.drawable.ic_lin_internal : R.drawable.ic_side_internal_storage;
            case KEY_DOWNLOADS: return isLinear ? R.drawable.ic_lin_downloads : R.drawable.ic_side_downloads;
            case KEY_ANDROID_DATA: return isLinear ? R.drawable.ic_lin_android_data : R.drawable.ic_side_android_data;
            case KEY_APKTOOL: return isLinear ? R.drawable.ic_lin_apktool : R.drawable.ic_side_apktool;
            case KEY_APPLICATIONS: return isLinear ? R.drawable.ic_lin_applications : R.drawable.ic_side_applications;
            case KEY_RUNNING_APPS: return isLinear ? R.drawable.ic_lin_running_apps : R.drawable.ic_side_running_apps;
            case KEY_TEXT_EDITOR: return isLinear ? R.drawable.ic_lin_text_editor : R.drawable.ic_side_text_editor;
            case KEY_TERMINAL: return isLinear ? R.drawable.ic_lin_terminal : R.drawable.ic_side_terminal;
            case KEY_CONNECTIONS: return isLinear ? R.drawable.ic_lin_connections : R.drawable.ic_side_connections;
            default: return isLinear ? R.drawable.ic_lin_internal : R.drawable.ic_side_internal_storage;
        }
    }

    public static boolean shouldHideItemBox(String navStyle) {
        return IconStylePreferences.NAV_SIMPLE.equals(navStyle) || IconStylePreferences.NAV_LINEAR.equals(navStyle);
    }

    public static boolean shouldTintWithAccent(String navStyle) {
        return IconStylePreferences.NAV_LINEAR.equals(navStyle);
    }
}
