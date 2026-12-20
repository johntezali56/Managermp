# Darknet UI Port and Terminal Plan

Reference: https://github.com/uamo11/OpenManager

Target repository: johntezali56/Managermp
Working branch: feature/darknet-advance-ui
Never modify main during this work.

## Terminal feature (planned, separate milestone)
Build a native Darknet terminal based on the behaviour and architecture observed in OpenManager:
- Interactive PTY-backed shell sessions with live output and process lifecycle management.
- Extra-key row: ESC, CTRL, ALT, TAB, arrows, and other terminal navigation keys.
- Command history, copy/select output, font zoom, and clear-screen support.
- Shell-script execution with exit status and session cleanup.
- Optional root and Shizuku execution paths, guarded by explicit privilege checks and safe-command handling.
- Preserve all existing Darknet tools and file-manager features.
- Keep icon-pack integration as a later step.

## UI and appearance port (current priority)
Recreate the reference experience in original Darknet code while retaining every existing Darknet feature:
- Searchable Settings page with category quick-jump chips for Performance, Appearance, Root & Security, Files, and Editor.
- Visual theme presets: Light, Dark, AMOLED, System, and Accent.
- Thumbnail/scroll rendering choices: Full, Optimized, Vector.
- Appearance controls: AMOLED mode, theme color, Material Design 3, one-panel-at-a-time, resize handle, dual-panel contrast.
- Folder/file icon picker with seven styles: Classic, 3D, Paper, Desktop, Material, Material You, Duotone.
- Sidebar/button icon picker with five styles: Classic, 3D, Modern, Simple, Linear.
- Main drawer with borderless selectable rows, storage usage bars, About and Exit footer, and a five-action bottom bar (Back, Forward, Add, Swap Panels, Home).
- Preserve Darknet-specific tools, including Tools Hub, Extract APK, Documents provider, Recycle bin, FTP Server, HTTP file server, Quick LAN transfer, Network connections, Command Shell, Web Preview Studio, and MCP Service.

## Porting constraints
- Treat OpenManager as a behavioural and visual reference. Its repository currently declares All Rights Reserved; do not copy its source files or vector artwork verbatim unless the owner grants a compatible license. Reimplement equivalent behaviour and draw original Darknet assets.
- Preserve existing preference keys and callbacks where possible; add migrations only when necessary.
- Keep changes on feature/darknet-advance-ui and do not merge the draft PR until the user tests and approves.
- Run the Android build only once after the complete port is ready; stop at the first build error and report the exact failing log.
