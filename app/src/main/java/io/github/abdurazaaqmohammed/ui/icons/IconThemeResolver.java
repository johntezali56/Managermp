package io.github.abdurazaaqmohammed.ui.icons;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Environment;
import android.os.StatFs;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.core.widget.ImageViewCompat;
import java.io.File;
import java.util.Locale;

public final class IconThemeResolver {
    private final IconStylePreferences preferences;
    private Runnable onStyleChangedCallback;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefListener =
            (sharedPreferences, key) -> {
                if (IconStylePreferences.KEY_FOLDER_ICON_STYLE.equals(key)
                        || IconStylePreferences.KEY_APP_ICON_STYLE.equals(key)
                        || IconStylePreferences.LEGACY_KEY_USE_3D_ICONS.equals(key)) {
                    if (onStyleChangedCallback != null) onStyleChangedCallback.run();
                }
            };

    public IconThemeResolver(Context context) {
        this.preferences = new IconStylePreferences(context);
    }

    public IconStylePreferences getPreferences() { return preferences; }

    public void attach(Runnable onStyleChanged) {
        this.onStyleChangedCallback = onStyleChanged;
        this.preferences.registerListener(prefListener);
    }

    public void detach() {
        this.preferences.unregisterListener(prefListener);
        this.onStyleChangedCallback = null;
    }

    public int getFolderDrawable(boolean isParent) {
        return FolderIconResolver.resolveFolder(preferences.getFolderIconStyle(), isParent);
    }

    public int getFileDrawable(String extension) {
        return FolderIconResolver.resolveFile(extension, preferences.getFolderIconStyle());
    }

    public void bindSidebarIcon(ImageView target, String sidebarKey, int accentColor) {
        if (target == null) return;
        String navStyle = preferences.getAppIconStyle();
        target.setImageResource(SidebarIconResolver.resolve(sidebarKey, navStyle));
        if (SidebarIconResolver.shouldHideItemBox(navStyle)) target.setBackground(null);
        ImageViewCompat.setImageTintList(target, SidebarIconResolver.shouldTintWithAccent(navStyle) ? ColorStateList.valueOf(accentColor) : null);
    }

    public void bindBottomBarIcon(ImageView target, String actionKey, int accentColor) {
        if (target == null) return;
        String navStyle = preferences.getAppIconStyle();
        target.setImageResource(BottomBarIconResolver.resolve(actionKey, navStyle));
        ImageViewCompat.setImageTintList(target, SidebarIconResolver.shouldTintWithAccent(navStyle) ? ColorStateList.valueOf(accentColor) : null);
    }

    public static void bindRealStorageStats(File path, ProgressBar progressBar, TextView statsLabel) {
        try {
            StatFs stat = new StatFs(path.getAbsolutePath());
            long total = stat.getTotalBytes();
            long free = stat.getAvailableBytes();
            long used = Math.max(0L, total - free);
            int pct = total > 0 ? (int) ((used * 100L) / total) : 0;
            if (progressBar != null) { progressBar.setMax(100); progressBar.setProgress(pct); }
            if (statsLabel != null) {
                statsLabel.setText(String.format(Locale.US, "%.2f GB used, %.2f GB free (%d%%)", used / 1073741824.0, free / 1073741824.0, pct));
            }
        } catch (Exception ignored) {}
    }

    public static void bindDefaultStorages(ProgressBar rootProg, TextView rootText, ProgressBar internalProg, TextView internalText) {
        bindRealStorageStats(Environment.getRootDirectory(), rootProg, rootText);
        bindRealStorageStats(Environment.getExternalStorageDirectory(), internalProg, internalText);
    }
}
