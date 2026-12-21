package io.github.abdurazaaqmohammed.ui.icons;

import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Folder and file art per "Folder and file icons" preset. The 3D, Paper, Desktop, Material,
 * Material You and Duotone sets are OpenManager's own (file3d_*, filepaper_*, filedesk_*,
 * filem3_*, fileyou_*, fileduo_*). Classic keeps Darknet's existing art.
 */
public final class FolderIconResolver {
    private FolderIconResolver() {}

    /** type -> {3d, paper, desktop, material, material_you, duotone} */
    private static final Map<String, int[]> TABLE = new HashMap<>();
    static {
        TABLE.put("apk", new int[]{R.drawable.file3d_apk_icon, R.drawable.filepaper_apk_icon, R.drawable.filedesk_apk_icon, R.drawable.filem3_apk_icon, R.drawable.fileyou_apk_icon, R.drawable.fileduo_apk_icon});
        TABLE.put("archive", new int[]{R.drawable.file3d_archive_icon, R.drawable.filepaper_archive_icon, R.drawable.filedesk_archive_icon, R.drawable.filem3_archive_icon, R.drawable.fileyou_archive_icon, R.drawable.fileduo_archive_icon});
        TABLE.put("arsc", new int[]{R.drawable.file3d_arsc_icon, R.drawable.filepaper_arsc_icon, R.drawable.filedesk_arsc_icon, R.drawable.filem3_arsc_icon, R.drawable.fileyou_arsc_icon, R.drawable.fileduo_arsc_icon});
        TABLE.put("audio", new int[]{R.drawable.file3d_audio_icon, R.drawable.filepaper_audio_icon, R.drawable.filedesk_audio_icon, R.drawable.filem3_audio_icon, R.drawable.fileyou_audio_icon, R.drawable.fileduo_audio_icon});
        TABLE.put("calendar", new int[]{R.drawable.file3d_calendar_icon, R.drawable.filepaper_calendar_icon, R.drawable.filedesk_calendar_icon, R.drawable.filem3_calendar_icon, R.drawable.fileyou_calendar_icon, R.drawable.fileduo_calendar_icon});
        TABLE.put("certificate", new int[]{R.drawable.file3d_certificate_icon, R.drawable.filepaper_certificate_icon, R.drawable.filedesk_certificate_icon, R.drawable.filem3_certificate_icon, R.drawable.fileyou_certificate_icon, R.drawable.fileduo_certificate_icon});
        TABLE.put("code", new int[]{R.drawable.file3d_code_icon, R.drawable.filepaper_code_icon, R.drawable.filedesk_code_icon, R.drawable.filem3_code_icon, R.drawable.fileyou_code_icon, R.drawable.fileduo_code_icon});
        TABLE.put("contact", new int[]{R.drawable.file3d_contact_icon, R.drawable.filepaper_contact_icon, R.drawable.filedesk_contact_icon, R.drawable.filem3_contact_icon, R.drawable.fileyou_contact_icon, R.drawable.fileduo_contact_icon});
        TABLE.put("database", new int[]{R.drawable.file3d_database_icon, R.drawable.filepaper_database_icon, R.drawable.filedesk_database_icon, R.drawable.filem3_database_icon, R.drawable.fileyou_database_icon, R.drawable.fileduo_database_icon});
        TABLE.put("dex", new int[]{R.drawable.file3d_dex_icon, R.drawable.filepaper_dex_icon, R.drawable.filedesk_dex_icon, R.drawable.filem3_dex_icon, R.drawable.fileyou_dex_icon, R.drawable.fileduo_dex_icon});
        TABLE.put("directory", new int[]{R.drawable.file3d_directory_icon, R.drawable.filepaper_directory_icon, R.drawable.filedesk_directory_icon, R.drawable.filem3_directory_icon, R.drawable.fileyou_directory_icon, R.drawable.fileduo_directory_icon});
        TABLE.put("document", new int[]{R.drawable.file3d_document_icon, R.drawable.filepaper_document_icon, R.drawable.filedesk_document_icon, R.drawable.filem3_document_icon, R.drawable.fileyou_document_icon, R.drawable.fileduo_document_icon});
        TABLE.put("ebook", new int[]{R.drawable.file3d_ebook_icon, R.drawable.filepaper_ebook_icon, R.drawable.filedesk_ebook_icon, R.drawable.filem3_ebook_icon, R.drawable.fileyou_ebook_icon, R.drawable.fileduo_ebook_icon});
        TABLE.put("elf", new int[]{R.drawable.file3d_elf_icon, R.drawable.filepaper_elf_icon, R.drawable.filedesk_elf_icon, R.drawable.filem3_elf_icon, R.drawable.fileyou_elf_icon, R.drawable.fileduo_elf_icon});
        TABLE.put("email", new int[]{R.drawable.file3d_email_icon, R.drawable.filepaper_email_icon, R.drawable.filedesk_email_icon, R.drawable.filem3_email_icon, R.drawable.fileyou_email_icon, R.drawable.fileduo_email_icon});
        TABLE.put("excel", new int[]{R.drawable.file3d_excel_icon, R.drawable.filepaper_excel_icon, R.drawable.filedesk_excel_icon, R.drawable.filem3_excel_icon, R.drawable.fileyou_excel_icon, R.drawable.fileduo_excel_icon});
        TABLE.put("font", new int[]{R.drawable.file3d_font_icon, R.drawable.filepaper_font_icon, R.drawable.filedesk_font_icon, R.drawable.filem3_font_icon, R.drawable.fileyou_font_icon, R.drawable.fileduo_font_icon});
        TABLE.put("generic", new int[]{R.drawable.file3d_generic_icon, R.drawable.filepaper_generic_icon, R.drawable.filedesk_generic_icon, R.drawable.filem3_generic_icon, R.drawable.fileyou_generic_icon, R.drawable.fileduo_generic_icon});
        TABLE.put("image", new int[]{R.drawable.file3d_image_icon, R.drawable.filepaper_image_icon, R.drawable.filedesk_image_icon, R.drawable.filem3_image_icon, R.drawable.fileyou_image_icon, R.drawable.fileduo_image_icon});
        TABLE.put("parent_directory", new int[]{R.drawable.file3d_parent_directory_icon, R.drawable.filepaper_parent_directory_icon, R.drawable.filedesk_parent_directory_icon, R.drawable.filem3_parent_directory_icon, R.drawable.fileyou_parent_directory_icon, R.drawable.fileduo_parent_directory_icon});
        TABLE.put("pdf", new int[]{R.drawable.file3d_pdf_icon, R.drawable.filepaper_pdf_icon, R.drawable.filedesk_pdf_icon, R.drawable.filem3_pdf_icon, R.drawable.fileyou_pdf_icon, R.drawable.fileduo_pdf_icon});
        TABLE.put("powerpoint", new int[]{R.drawable.file3d_powerpoint_icon, R.drawable.filepaper_powerpoint_icon, R.drawable.filedesk_powerpoint_icon, R.drawable.filem3_powerpoint_icon, R.drawable.fileyou_powerpoint_icon, R.drawable.fileduo_powerpoint_icon});
        TABLE.put("presentation", new int[]{R.drawable.file3d_presentation_icon, R.drawable.filepaper_presentation_icon, R.drawable.filedesk_presentation_icon, R.drawable.filem3_presentation_icon, R.drawable.fileyou_presentation_icon, R.drawable.fileduo_presentation_icon});
        TABLE.put("sh", new int[]{R.drawable.file3d_sh_icon, R.drawable.filepaper_sh_icon, R.drawable.filedesk_sh_icon, R.drawable.filem3_sh_icon, R.drawable.fileyou_sh_icon, R.drawable.fileduo_sh_icon});
        TABLE.put("so", new int[]{R.drawable.file3d_so_icon, R.drawable.filepaper_so_icon, R.drawable.filedesk_so_icon, R.drawable.filem3_so_icon, R.drawable.fileyou_so_icon, R.drawable.fileduo_so_icon});
        TABLE.put("spreadsheet", new int[]{R.drawable.file3d_spreadsheet_icon, R.drawable.filepaper_spreadsheet_icon, R.drawable.filedesk_spreadsheet_icon, R.drawable.filem3_spreadsheet_icon, R.drawable.fileyou_spreadsheet_icon, R.drawable.fileduo_spreadsheet_icon});
        TABLE.put("text", new int[]{R.drawable.file3d_text_icon, R.drawable.filepaper_text_icon, R.drawable.filedesk_text_icon, R.drawable.filem3_text_icon, R.drawable.fileyou_text_icon, R.drawable.fileduo_text_icon});
        TABLE.put("video", new int[]{R.drawable.file3d_video_icon, R.drawable.filepaper_video_icon, R.drawable.filedesk_video_icon, R.drawable.filem3_video_icon, R.drawable.fileyou_video_icon, R.drawable.fileduo_video_icon});
        TABLE.put("word", new int[]{R.drawable.file3d_word_icon, R.drawable.filepaper_word_icon, R.drawable.filedesk_word_icon, R.drawable.filem3_word_icon, R.drawable.fileyou_word_icon, R.drawable.fileduo_word_icon});
        TABLE.put("xml_mt", new int[]{R.drawable.file3d_xml_mt_icon, R.drawable.filepaper_xml_mt_icon, R.drawable.filedesk_xml_mt_icon, R.drawable.filem3_xml_mt_icon, R.drawable.fileyou_xml_mt_icon, R.drawable.fileduo_xml_mt_icon});
    }

    private static int column(String style) {
        if (style == null) return 2;
        switch (style) {
            case IconStylePreferences.FOLDER_3D: return 0;
            case IconStylePreferences.FOLDER_PAPER: return 1;
            case IconStylePreferences.FOLDER_MATERIAL: return 3;
            case IconStylePreferences.FOLDER_MATERIAL_YOU: return 4;
            case IconStylePreferences.FOLDER_DUOTONE: return 5;
            case IconStylePreferences.FOLDER_DESKTOP:
            default: return 2;
        }
    }

    /**
     * OpenManager art of a file kind ("apk", "archive", "image", "directory", ...) in the given
     * preset, or 0 for Classic / an unknown kind so callers keep their existing icon.
     */
    public static int resolveType(String type, String style) {
        if (IconStylePreferences.FOLDER_CLASSIC.equals(style)) return 0;
        int[] row = TABLE.get(type);
        return row == null ? 0 : row[column(style)];
    }

    public static int resolveFolder(String style, boolean isParent) {
        if (IconStylePreferences.FOLDER_CLASSIC.equals(style)) {
            return isParent ? R.drawable.ic_folder_parent_up : R.drawable.ic_folder_classic;
        }
        int id = resolveType(isParent ? "parent_directory" : "directory", style);
        return id != 0 ? id : R.drawable.ic_folder_desktop;
    }

    /** Duotone folder art keyed on a few well-known names (Downloads, Music, ...), else 0. */
    public static int resolveSpecialFolder(String folderName, String style) {
        if (!IconStylePreferences.FOLDER_DUOTONE.equals(style) || folderName == null) return 0;
        switch (folderName.toLowerCase(Locale.ROOT)) {
            case "download": case "downloads": return R.drawable.fileduo_folder_download_icon;
            case "music": case "audiobooks": case "ringtones": case "alarms":
            case "notifications": case "podcasts": return R.drawable.fileduo_folder_music_icon;
            case "movies": case "videos": return R.drawable.fileduo_folder_video_icon;
            case "pictures": case "dcim": case "screenshots": return R.drawable.fileduo_folder_image_icon;
            case "documents": return R.drawable.fileduo_folder_document_icon;
            case "android": return R.drawable.fileduo_folder_android_icon;
            default: return 0;
        }
    }

    /** Duotone-only art for well-known extensions (json, py, kt, ...), or 0 when none applies. */
    public static int resolveDuotoneExtension(String extension, String style) {
        if (!IconStylePreferences.FOLDER_DUOTONE.equals(style) || extension == null) return 0;
        switch (norm(extension)) {
            case "json": case "json5": case "jsonl": return R.drawable.fileduo_json_icon;
            case "html": case "htm": case "xhtml": case "mhtml": return R.drawable.fileduo_html_icon;
            case "css": case "scss": case "less": return R.drawable.fileduo_css_icon;
            case "js": case "mjs": case "cjs": case "ts": case "tsx": case "jsx": return R.drawable.fileduo_js_icon;
            case "py": case "pyw": return R.drawable.fileduo_py_icon;
            case "kt": case "kts": return R.drawable.fileduo_kt_icon;
            case "java": case "jar": case "class": return R.drawable.fileduo_java_icon;
            case "c": case "cpp": case "cc": case "cxx": case "h": case "hpp": case "go": return R.drawable.fileduo_cpp_icon;
            case "rs": return R.drawable.fileduo_rust_icon;
            case "smali": case "jasm": return R.drawable.fileduo_smali_icon;
            case "md": case "markdown": case "rst": return R.drawable.fileduo_md_icon;
            case "ini": case "conf": case "cfg": case "prop": case "properties": case "toml":
            case "yaml": case "yml": case "env": return R.drawable.fileduo_config_icon;
            case "log": case "trace": case "crash": return R.drawable.fileduo_log_icon;
            case "exe": case "dll": case "msi": case "sys": case "bat": case "cmd": return R.drawable.fileduo_exe_icon;
            case "iso": case "img": case "bin": case "rom": case "raw": case "vhd": return R.drawable.fileduo_iso_icon;
            case "sql": return R.drawable.fileduo_sql_icon;
            case "svg": case "psd": case "ai": case "eps": return R.drawable.fileduo_svg_icon;
            case "key": case "pub": case "ppk": case "gpg": case "asc": case "jks": case "keystore": return R.drawable.fileduo_key_icon;
            case "mdx": case "mdd": return R.drawable.fileduo_dict_icon;
            case "bak": case "backup": case "old": case "tmp": case "ab": return R.drawable.fileduo_backup_icon;
            case "7z": return R.drawable.fileduo_7z_icon;
            case "rar": return R.drawable.fileduo_rar_icon;
            case "tar": case "gz": case "tgz": case "bz2": case "xz": case "zst": return R.drawable.fileduo_tar_icon;
            default: return 0;
        }
    }

    /** Preset art for a file extension; unknown extensions fall back to the generic sheet. */
    public static int resolveFile(String extension, String style) {
        String ext = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        if (ext.startsWith(".")) ext = ext.substring(1);
        String type = typeForExtension(ext);
        int id = resolveType(type, style);
        if (id != 0) return id;
        // Classic (or a gap in the table): the earlier Darknet art.
        switch (type) {
            case "apk": return R.drawable.ic_file_apk_duotone;
            case "dex": return R.drawable.ic_file_dex_smali;
            case "code": case "text": case "sh": return R.drawable.ic_file_code_md;
            case "archive": return R.drawable.ic_file_archive_duotone;
            case "image": return R.drawable.ic_file_image_duotone;
            case "audio": case "video": return R.drawable.ic_file_media_duotone;
            default: return R.drawable.ic_file_generic_sheet;
        }
    }

    public static String typeForExtension(String ext) {
        switch (ext) {
            case "apk": case "apks": case "xapk": case "apkm": return "apk";
            case "dex": case "smali": return "dex";
            case "arsc": return "arsc";
            case "so": return "so";
            case "elf": return "elf";
            case "jar": case "java": case "kt": case "js": case "css": case "html": case "htm": return "code";
            case "xml": case "json": return "xml_mt";
            case "sh": return "sh";
            case "md": case "txt": case "log": return "text";
            case "zip": case "7z": case "rar": case "tar": case "gz": case "tgz": case "xz": case "bz2": return "archive";
            case "png": case "jpg": case "jpeg": case "webp": case "gif": case "svg": case "bmp": case "heic": return "image";
            case "mp3": case "m4a": case "wav": case "ogg": case "flac": case "aac": case "opus": return "audio";
            case "mp4": case "mkv": case "webm": case "avi": case "mov": case "3gp": return "video";
            case "pdf": return "pdf";
            case "doc": case "docx": case "odt": case "rtf": return "word";
            case "xls": case "xlsx": case "csv": case "ods": return "spreadsheet";
            case "ppt": case "pptx": case "odp": return "presentation";
            case "db": case "sqlite": case "sqlite3": return "database";
            case "ttf": case "otf": case "woff": case "woff2": return "font";
            case "epub": case "mobi": return "ebook";
            case "eml": case "msg": return "email";
            case "ics": return "calendar";
            case "vcf": return "contact";
            case "pem": case "crt": case "cer": case "der": case "p12": case "pfx": case "jks": case "keystore": return "certificate";
            default: return "generic";
        }
    }

    public static boolean isArchiveExtension(String extension) {
        return "archive".equals(typeForExtension(norm(extension)));
    }

    public static boolean isImageExtension(String extension) {
        return "image".equals(typeForExtension(norm(extension)));
    }

    public static boolean isMediaExtension(String extension) {
        String t = typeForExtension(norm(extension));
        return "audio".equals(t) || "video".equals(t);
    }

    private static String norm(String extension) {
        if (extension == null) return "";
        String n = extension.toLowerCase(Locale.ROOT);
        return n.startsWith(".") ? n.substring(1) : n;
    }
}
