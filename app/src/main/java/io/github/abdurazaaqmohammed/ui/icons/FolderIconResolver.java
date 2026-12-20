package io.github.abdurazaaqmohammed.ui.icons;

import io.github.abdurazaaqmohammed.MPManager.R;

public final class FolderIconResolver {
    private FolderIconResolver() {}

    public static int resolveFolder(String style, boolean isParent) {
        if (isParent) return R.drawable.ic_folder_parent_up;
        if (style == null) return R.drawable.ic_folder_desktop;
        switch (style) {
            case IconStylePreferences.FOLDER_CLASSIC: return R.drawable.ic_folder_classic;
            case IconStylePreferences.FOLDER_3D: return R.drawable.ic_folder_3d;
            case IconStylePreferences.FOLDER_PAPER: return R.drawable.ic_folder_paper;
            case IconStylePreferences.FOLDER_DESKTOP: return R.drawable.ic_folder_desktop;
            case IconStylePreferences.FOLDER_MATERIAL: return R.drawable.ic_folder_material;
            case IconStylePreferences.FOLDER_MATERIAL_YOU: return R.drawable.ic_folder_material_you;
            case IconStylePreferences.FOLDER_DUOTONE: return R.drawable.ic_folder_duotone;
            default: return R.drawable.ic_folder_desktop;
        }
    }

    public static int resolveFile(String extension, String style) {
        if (extension == null) return R.drawable.ic_file_generic_sheet;
        switch (extension.toLowerCase()) {
            case "apk": case "apks": case "xapk": case "apkm":
                return R.drawable.ic_file_apk_duotone;
            case "dex": case "smali": case "jar": case "so":
                return R.drawable.ic_file_dex_smali;
            case "xml": case "json": case "md": case "java": case "kt": case "sh": case "js": case "html": case "css":
                return R.drawable.ic_file_code_md;
            default:
                return R.drawable.ic_file_generic_sheet;
        }
    }
}
