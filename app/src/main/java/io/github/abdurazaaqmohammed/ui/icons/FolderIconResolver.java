package io.github.abdurazaaqmohammed.ui.icons;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.Locale;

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
        String ext = extension.toLowerCase(Locale.ROOT);
        if (ext.startsWith(".")) ext = ext.substring(1);
        switch (ext) {
            case "apk": case "apks": case "xapk": case "apkm":
                return R.drawable.ic_file_apk_duotone;
            case "dex": case "smali": case "jar": case "so":
                return R.drawable.ic_file_dex_smali;
            case "xml": case "json": case "md": case "java": case "kt": case "sh": case "js": case "html": case "css":
                return R.drawable.ic_file_code_md;
            case "zip": case "7z": case "rar": case "tar": case "gz":
                return R.drawable.ic_file_archive_duotone;
            case "png": case "jpg": case "jpeg": case "webp": case "gif": case "svg":
                return R.drawable.ic_file_image_duotone;
            case "mp3": case "m4a": case "wav": case "ogg":
            case "mp4": case "mkv": case "webm":
                return R.drawable.ic_file_media_duotone;
            default:
                return R.drawable.ic_file_generic_sheet;
        }
    }

    public static boolean isArchiveExtension(String extension) {
        return isOneOf(extension, "zip", "7z", "rar", "tar", "gz");
    }

    public static boolean isImageExtension(String extension) {
        return isOneOf(extension, "png", "jpg", "jpeg", "webp", "gif", "svg");
    }

    public static boolean isMediaExtension(String extension) {
        return isOneOf(extension, "mp3", "m4a", "wav", "ogg", "mp4", "mkv", "webm");
    }

    private static boolean isOneOf(String extension, String... values) {
        if (extension == null) return false;
        String normalized = extension.toLowerCase(Locale.ROOT);
        if (normalized.startsWith(".")) normalized = normalized.substring(1);
        for (String value : values) if (value.equals(normalized)) return true;
        return false;
    }
}
