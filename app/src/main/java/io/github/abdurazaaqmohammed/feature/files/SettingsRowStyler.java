package io.github.abdurazaaqmohammed.feature.files;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Turns the settings pages into a flat list like Open Manager's: no boxes, section
 * headings with a small accent bar, and rows that start with a colored icon tile.
 * Only the look changes; views keep their ids and listeners.
 */
final class SettingsRowStyler {
    private static final int BLUE = 0xFF2F80ED;
    private static final int GREEN = 0xFF27AE60;
    private static final int ORANGE = 0xFFF2994A;
    private static final int PURPLE = 0xFF9B51E0;
    private static final int RED = 0xFFEB5757;
    private static final int TEAL = 0xFF00A3A3;
    private static final int GREY = 0xFF6B7280;

    static void apply(View view) {
        if (view instanceof MaterialCardView card) {
            card.setCardBackgroundColor(Color.TRANSPARENT);
            card.setStrokeWidth(0);
            card.setCardElevation(0f);
        }
        if (view instanceof MaterialSwitch toggle) {
            styleSwitch(toggle);
        } else if (view instanceof MaterialButton button) {
            styleButton(button);
        } else if (view instanceof TextInputLayout field) {
            styleField(field);
        } else if (view instanceof TextView text && isSectionTitle(text)) {
            styleSectionTitle(text);
        }
        if (view instanceof ViewGroup group && !(view instanceof TextInputLayout)) {
            for (int i = 0; i < group.getChildCount(); i++) apply(group.getChildAt(i));
            indentSummaries(group);
        }
    }

    private static void styleSwitch(MaterialSwitch toggle) {
        toggle.setMinHeight(dp(toggle, 60));
        toggle.setTextSize(16);
        Drawable tile = tile(toggle.getContext(), toggle.getId());
        if (tile != null) {
            toggle.setCompoundDrawablesRelativeWithIntrinsicBounds(tile, null, null, null);
            toggle.setCompoundDrawablePadding(dp(toggle, 16));
        }
    }

    private static void styleButton(MaterialButton button) {
        button.setStrokeWidth(0);
        int primary = MaterialColors.getColor(button, androidx.appcompat.R.attr.colorPrimary);
        boolean inGroup = button.getParent() instanceof MaterialButtonToggleGroup;
        button.setBackgroundTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{inGroup ? (primary & 0x00FFFFFF) | 0x38000000 : Color.TRANSPARENT,
                        Color.TRANSPARENT}));
        ViewGroup.LayoutParams params = button.getLayoutParams();
        if (inGroup || params == null || params.width != ViewGroup.LayoutParams.MATCH_PARENT) return;
        // A full width button becomes an ordinary list row.
        button.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        button.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        button.setAllCaps(false);
        button.setLetterSpacing(0f);
        button.setTextSize(16);
        button.setTextColor(MaterialColors.getColor(button,
                com.google.android.material.R.attr.colorOnSurface));
        button.setMinHeight(dp(button, 60));
        button.setPaddingRelative(0, button.getPaddingTop(), 0, button.getPaddingBottom());
        Drawable tile = tile(button.getContext(), button.getId());
        if (tile != null) {
            button.setIconTint(null);
            button.setIcon(tile);
            button.setIconSize(dp(button, 32));
            button.setIconGravity(MaterialButton.ICON_GRAVITY_START);
            button.setIconPadding(dp(button, 16));
        }
    }

    private static void styleField(TextInputLayout field) {
        Drawable tile = tile(field.getContext(), field.getId() == View.NO_ID
                && field.getEditText() != null ? field.getEditText().getId() : field.getId());
        if (tile != null) {
            field.setStartIconTintList(null);
            field.setStartIconDrawable(tile);
        }
    }

    /** A large bold label that heads a card. */
    private static boolean isSectionTitle(TextView text) {
        if (text instanceof android.widget.Button) return false;
        Typeface face = text.getTypeface();
        float sp = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 15,
                text.getResources().getDisplayMetrics());
        if (face == null || !face.isBold() || text.getTextSize() < sp) return false;
        ViewParent parent = text.getParent();
        if (parent == null) return false;
        if (parent.getParent() instanceof MaterialCardView) return true;
        return parent instanceof LinearLayout row && row.getOrientation() == LinearLayout.HORIZONTAL
                && row.getParent() != null && row.getParent().getParent() instanceof MaterialCardView;
    }

    private static void styleSectionTitle(TextView title) {
        int primary = MaterialColors.getColor(title, androidx.appcompat.R.attr.colorPrimary);
        title.setTextColor(primary);
        title.setTextSize(15.5f);
        GradientDrawable bar = new GradientDrawable();
        bar.setColor(primary);
        bar.setCornerRadius(dp(title, 2));
        bar.setSize(dp(title, 4), dp(title, 18));
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(bar, null, null, null);
        title.setCompoundDrawablePadding(dp(title, 10));
    }

    /** Lines a switch's explanation up with its title rather than with the icon. */
    private static void indentSummaries(ViewGroup group) {
        for (int i = 1; i < group.getChildCount(); i++) {
            View above = group.getChildAt(i - 1);
            View child = group.getChildAt(i);
            if (above instanceof MaterialSwitch toggle && toggle.getCompoundDrawablesRelative()[0] != null
                    && child instanceof TextView && !(child instanceof android.widget.Button)) {
                child.setPaddingRelative(dp(child, 48), child.getPaddingTop(),
                        child.getPaddingEnd(), child.getPaddingBottom());
            }
        }
    }

    private static Drawable tile(Context context, int id) {
        int icon;
        int color;
        if (id == R.id.settingsLayoutToggle) { icon = R.drawable.ic_tune_24; color = GREY; }
        else if (id == R.id.installedThemesButton) { icon = R.drawable.inventory_2_24px; color = PURPLE; }
        else if (id == R.id.myThemesButton) { icon = R.drawable.colorize_24px; color = ORANGE; }
        else if (id == R.id.appIconButton) { icon = R.drawable.ic_android_24; color = GREEN; }
        else if (id == R.id.accentThemeButton) { icon = R.drawable.colorize_24px; color = BLUE; }
        else if (id == R.id.ultraRamSwitch) { icon = R.drawable.ic_flash_on_24px; color = ORANGE; }
        else if (id == R.id.amoledModeSwitch) { icon = R.drawable.ic_circle_outline_24; color = GREY; }
        else if (id == R.id.material3DynamicColorsSwitch) { icon = R.drawable.colorize_24px; color = PURPLE; }
        else if (id == R.id.onePanelAtATimeSwitch) { icon = R.drawable.ic_vertical_reader_24; color = BLUE; }
        else if (id == R.id.panelResizeHandleSwitch) { icon = R.drawable.drag_handle_24px; color = TEAL; }
        else if (id == R.id.dualPanelContrastSwitch) { icon = R.drawable.baseline_compare_24; color = BLUE; }
        else if (id == R.id.paneHighlightAnimateSwitch) { icon = R.drawable.play_24px; color = TEAL; }
        else if (id == R.id.filenameEllipsizeTv) { icon = R.drawable.wrap_text_24px; color = TEAL; }
        else if (id == R.id.dateFormatTv) { icon = R.drawable.ic_calendar_today_24; color = RED; }
        else if (id == R.id.languageTv) { icon = R.drawable.language_24px; color = BLUE; }
        else if (id == R.id.paneHighlightTv) { icon = R.drawable.aspect_ratio_24px; color = ORANGE; }
        else if (id == R.id.fontTv) { icon = R.drawable.ic_font_aa_24px; color = PURPLE; }
        else if (id == R.id.folderAnimTv) { icon = R.drawable.folder_24px; color = ORANGE; }
        else if (id == R.id.startupTv1 || id == R.id.startupTv2) { icon = R.drawable.baseline_home_24; color = BLUE; }
        else if (id == R.id.backupSwitch) { icon = R.drawable.save_24px; color = GREEN; }
        else if (id == R.id.showRestoreDialogToggle) { icon = R.drawable.baseline_refresh_24; color = TEAL; }
        else if (id == R.id.deferredArchiveSaveToggle) { icon = R.drawable.archive_24px; color = ORANGE; }
        else if (id == R.id.recycleBinModeTv || id == R.id.recycleBinRetentionTv) { icon = R.drawable.baseline_delete_24; color = RED; }
        else if (id == R.id.preserveSwitch) { icon = R.drawable.ic_calendar_today_24; color = PURPLE; }
        else if (id == R.id.customizeMenuBtn) { icon = R.drawable.baseline_menu_24; color = BLUE; }
        else if (id == R.id.fileMenuTwoColumnSwitch) { icon = R.drawable.baseline_menu_24; color = TEAL; }
        else if (id == R.id.filePermsSwitch) { icon = R.drawable.lock_24px; color = GREY; }
        else if (id == R.id.iconTapToggle) { icon = R.drawable.baseline_select_all_24; color = GREEN; }
        else if (id == R.id.compressLevelTv) { icon = R.drawable.baseline_compress_24; color = ORANGE; }
        else if (id == R.id.rootChannelToggle) { icon = R.drawable.ic_shield_24; color = RED; }
        else if (id == R.id.silentInstallToggle) { icon = R.drawable.apk_document_24px; color = GREEN; }
        else if (id == R.id.rootFileOpsToggle) { icon = R.drawable.folder_24px; color = RED; }
        else if (id == R.id.rootExtractorToggle) { icon = R.drawable.archive_24px; color = PURPLE; }
        else if (id == R.id.dhizukuChannelToggle) { icon = R.drawable.ic_shield_24; color = BLUE; }
        else if (id == R.id.shizukuChannelToggle) { icon = R.drawable.ic_shield_24; color = TEAL; }
        else if (id == R.id.shizukuFileOpsToggle) { icon = R.drawable.folder_24px; color = TEAL; }
        else if (id == R.id.shizukuSilentToggle) { icon = R.drawable.apk_document_24px; color = TEAL; }
        else if (id == R.id.hapticsEnabled || id == R.id.hapticsSelection || id == R.id.hapticsActions
                || id == R.id.hapticsNavigation || id == R.id.hapticsCompletion) { icon = R.drawable.volume_up_24px; color = PURPLE; }
        else if (id == R.id.backNavigatesFoldersToggle) { icon = R.drawable.chevron_left_24px; color = BLUE; }
        else if (id == R.id.compressPathToggle) { icon = R.drawable.folder_24px; color = GREY; }
        else if (id == R.id.logToggle) { icon = R.drawable.baseline_text_snippet_24; color = GREY; }
        else if (id == R.id.playerModeToggle) { icon = R.drawable.video_24px; color = RED; }
        else if (id == R.id.askBookmarkTabToggle || id == R.id.sidebarBookmarksToggle
                || id == R.id.sidebarBookmarkGroupsToggle) { icon = R.drawable.baseline_bookmark_24; color = ORANGE; }
        else if (id == R.id.sidebarPluginsToggle) { icon = R.drawable.tools_24px; color = GREEN; }
        else if (id == R.id.sidebarHideHeadersToggle || id == R.id.rightMenuHideHeadersToggle) { icon = R.drawable.visibility_off_24px; color = GREY; }
        else if (id == R.id.autoBackupSettingsSwitch || id == R.id.btn_cloud_backup_now) { icon = R.drawable.cloud_upload_24px; color = BLUE; }
        else if (id == R.id.btn_export_settings) { icon = R.drawable.baseline_share_24; color = GREEN; }
        else if (id == R.id.btn_import_settings) { icon = R.drawable.cloud_download_24px; color = TEAL; }
        else if (id == R.id.checkUpdateNow) { icon = R.drawable.baseline_refresh_24; color = GREEN; }
        else if (id == R.id.btnClearCache) { icon = R.drawable.baseline_delete_24; color = RED; }
        else if (id == R.id.about) { icon = R.drawable.baseline_info_24; color = BLUE; }
        else return null;

        Drawable glyph = AppCompatResources.getDrawable(context, icon);
        if (glyph == null) return null;
        glyph = glyph.mutate();
        glyph.setTint(Color.WHITE);
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable square = new GradientDrawable();
        square.setColor(color);
        square.setCornerRadius(9 * density);
        LayerDrawable tile = new LayerDrawable(new Drawable[]{square, glyph});
        tile.setLayerSize(0, Math.round(32 * density), Math.round(32 * density));
        tile.setLayerSize(1, Math.round(19 * density), Math.round(19 * density));
        tile.setLayerGravity(1, Gravity.CENTER);
        return tile;
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    private SettingsRowStyler() {
    }
}
