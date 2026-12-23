package io.github.abdurazaaqmohammed.ui.icons;

import android.app.AlertDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.MPManager.R;
import java.util.Arrays;
import java.util.List;

public final class IconPackPickerDialog {
    public static final class StyleOption {
        public final String key;
        public final String title;
        public final String subtitle;
        public final int previewDrawable;

        public StyleOption(String key, String title, String subtitle, int previewDrawable) {
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.previewDrawable = previewDrawable;
        }
    }

    private IconPackPickerDialog() {}

    public static void showFolderPicker(Context context, Runnable onApplied) {
        IconStylePreferences prefs = new IconStylePreferences(context);
        String current = prefs.getFolderIconStyle();
        List<StyleOption> options = Arrays.asList(
                new StyleOption(IconStylePreferences.FOLDER_CLASSIC, "Classic (default)", "Badges like MT Manager", R.drawable.ic_folder_classic),
                new StyleOption(IconStylePreferences.FOLDER_3D, "3D", "Glossy tiles and 3D folders", R.drawable.file3d_directory_icon),
                new StyleOption(IconStylePreferences.FOLDER_PAPER, "Paper", "Paper sheets with a colored label", R.drawable.filepaper_directory_icon),
                new StyleOption(IconStylePreferences.FOLDER_DESKTOP, "Desktop", "Manila folders and white sheets, Windows 11 style", R.drawable.filedesk_directory_icon),
                new StyleOption(IconStylePreferences.FOLDER_MATERIAL, "Material", "Flat matte amber folders, files on one sheet with a small badge", R.drawable.filem3_directory_icon),
                new StyleOption(IconStylePreferences.FOLDER_MATERIAL_YOU, "Material You", "Flat folders in your wallpaper colors (Android 12+), files on one sheet", R.drawable.fileyou_directory_icon),
                new StyleOption(IconStylePreferences.FOLDER_DUOTONE, "Duotone", "Crafted folded sheets with badges, black-and-grey layered folders", R.drawable.fileduo_directory_icon)
        );
        showDialog(context, "Folder and file icons", R.drawable.ic_folder_desktop, options, current, selected -> {
            prefs.setFolderIconStyle(selected.key);
            if (onApplied != null) onApplied.run();
        });
    }

    public static void showAppIconPicker(Context context, Runnable onApplied) {
        IconStylePreferences prefs = new IconStylePreferences(context);
        String current = prefs.getAppIconStyle();
        List<StyleOption> options = Arrays.asList(
                new StyleOption(IconStylePreferences.NAV_CLASSIC, "Classic (default)", "Round badges, as always", R.drawable.ic_side_terminal),
                new StyleOption(IconStylePreferences.NAV_3D, "3D", "Full-color 3D icons with depth and shine", R.drawable.ui3d_terminal),
                new StyleOption(IconStylePreferences.NAV_MODERN, "Modern", "Rounded outline icons with a soft fill", R.drawable.uimodern_terminal),
                new StyleOption(IconStylePreferences.NAV_SIMPLE, "Simple", "Background-free crafted duotone objects without tiles or boxes", R.drawable.uisimple_terminal),
                new StyleOption(IconStylePreferences.NAV_LINEAR, "Linear", "Clean line icons in the accent color (Lucide, 2dp strokes)", R.drawable.uilucide_terminal)
        );
        showDialog(context, "App icons (side bar and buttons)", R.drawable.ic_side_terminal, options, current, selected -> {
            prefs.setAppIconStyle(selected.key);
            if (onApplied != null) onApplied.run();
        });
    }

    private interface OnOptionSelected { void onSelect(StyleOption option); }

    private static void showDialog(Context context, String title, int headerIcon, List<StyleOption> options, String selectedKey, OnOptionSelected callback) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(title);
        builder.setIcon(headerIcon);
        ArrayAdapter<StyleOption> adapter = new ArrayAdapter<StyleOption>(context, R.layout.item_icon_style_option, options) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                View row = convertView != null ? convertView : LayoutInflater.from(context).inflate(R.layout.item_icon_style_option, parent, false);
                StyleOption item = getItem(position);
                if (item != null) {
                    ((ImageView) row.findViewById(R.id.iv_style_preview)).setImageResource(item.previewDrawable);
                    ((TextView) row.findViewById(R.id.tv_style_title)).setText(item.title);
                    ((TextView) row.findViewById(R.id.tv_style_subtitle)).setText(item.subtitle);
                    ((RadioButton) row.findViewById(R.id.rb_style_selected)).setChecked(item.key.equals(selectedKey));
                }
                return row;
            }
        };
        builder.setAdapter(adapter, (dialog, which) -> { callback.onSelect(options.get(which)); dialog.dismiss(); });
        builder.setNegativeButton("CANCEL", (d, w) -> d.dismiss());
        builder.show();
    }
}
