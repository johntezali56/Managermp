# HANDOFF — read this fully before touching anything

You are continuing work on an EXISTING Android app. Do NOT create a new project, a new app, a new
repo, a new package name or a new build system. Everything below already exists.

## 1. What the project is
- App: **MPManager / "Darknet MP"** (Java, Android, compileSdk 37, Java 17).
- Repo: `johntezali56/Managermp` (older URL `johntezali56/managermp` also works).
- Package: `io.github.johntezali56`. Gradle modules: `app`, `apkkit` (REAndroid APKEditor/ARSCLib + smali/baksmali under `com.reandroid.*` / `com.android.tools.smali`).
- Reference app to copy UI from: **OpenManager-Darknet** (`johntezali56/OpenManager-Darknet`, Kotlin). Read-only. Clone it, never push to it.
- Goal: make Darknet MP look and behave like OpenManager (smooth pages, same icons, same Appearance settings, Add storage, a working APK tool) without breaking Darknet's own features.

## 2. Hard rules
1. Work ONLY on branch **`feature/darknet-advance-ui`**. Do NOT push to `main` unless the user says so in plain words ("push to main"). The user tests the CI APK first.
2. No Android SDK in the sandbox, no network for pip/npm. `./build.sh` cannot run there. Verify by reading code, static checks (XML well-formed, every `R.string.*` / `R.drawable.*` you use exists) and by letting **GitHub Actions** compile it.
3. CI = workflow "Darknet Advance" (`.github/workflows/android.yml`), runs on every push to the branch, ~9 min, uploads `Darknet-feature-release-apk` (~53 MB), `Darknet-feature-debug-apks`, `Darknet-unit-test-reports`. Check with `gh run list --branch feature/darknet-advance-ui` and `gh run view <id>`. Never say "done" until the run is green.
4. Push with: `git -c push.negotiate=true push origin HEAD:feature/darknet-advance-ui` (the clone may be shallow; `git fetch --unshallow origin` if merges say "unrelated histories").
5. Small commits, one concern each. Commit messages end with:
   `Co-Authored-By: <your model name> <noreply@anthropic.com>`
6. Android XML: every file must use `xmlns:android="http://schemas.android.com/apk/res/android"` (NOT `http://android.com`).
7. Never commit secrets/keystores, never commit `icon.zip`. Do not delete user features. The package is `io.github.johntezali56` (renamed at the user's request on 2026-12-25); keep the applicationId `com.darknet.tool`. Do not move the classes still under `io/github/abdurazaaqmohammed` (CapstoneBridge, GhidraDecompiler, JpegtranJni): the libraries the app downloads look them up by that name. Tool packs are built and signed by `tools/build_packs.py` during the release; do not commit built APKs.
8. Do not invent facts. If you could not test something, say "untested" in the log.
9. The user is often away and hits usage limits: keep each step small and pushed before starting the next.

## 3. DONE (all pushed; CI green unless noted)
| Commit | What |
|---|---|
| `9b4eae4` | Icon presets wired in: new package `ui/icons/` (`IconStylePreferences`, `IconPackPickerDialog`, `FolderIconResolver`, `SidebarIconResolver`, `BottomBarIconResolver`, `IconThemeResolver`), 42 vector drawables, `item_icon_style_option.xml`. Two Appearance rows: "Folder and file icons" (Desktop, Material, Material You, Duotone, Classic, 3D, Paper) and "App icons (side bar and buttons)" (Simple, Linear, Modern, 3D, Classic). Live refresh of file list, sidebar, bottom bar. Boxed sidebar rows removed for Simple/Linear; 3dp storage bars. NOT done: popup/tool menus not restyled. |
| `966b1f2` | **Apktool hub** (`feature/apk/ApktoolHub.java`, sidebar tool id `apktool`): Decompile APK, Decompile to Java (JADX), Rebuild APK, Sign, Verify signature. Reuses `ApkToolsHandler`, `MainActivity.showBuildApkDialog`. Registered in `ToolRegistry`, `ToolLauncher`, `SidebarController.openBuiltInTool`, `SidebarAdapter.sidebarKeyForEntry`; unit test `ToolRegistrySidebarDefaultsTest` updated. |
| `1ba856e` | Decompile hang fix in `apkkit/.../apk/ApkModuleDecoder.extractRootFiles`: thread-safe decoded-path set, every worker failure surfaced, executor always released. (Plausible cause of a 15-min "Extracting root files" stall; NOT proven.) |
| `ec52d83` | Rebuild finds decompiled projects up to 3 levels below the open folder (`ApktoolHub.findProjects`); clearer "no project" message. |
| `feff790` | Decompile dialog defaults to the baksmali ("developer-krushna") dex library instead of "Internal (REAndroid)" (faster on phones). User can switch back. |
| `692524b` | **Java -> smali fix** (`modder/hub/dexeditor/utils/JavaToSmaliCompiler.java`): D8 got a folder ("Unsupported source file type"); now passes individual `.class` files and expands the project classpath dir into jars. |
| `771d11c` | **Rebuild fix** (`apkkit/.../smali/SmaliCompiler.buildWithJesusFreke`): it called `smali2.Smali.assemble(String, options)` which parses its first argument as smali SOURCE TEXT, so a folder path failed with `Invalid text '/'`. Now uses `com.android.tools.smali.smali.Smali.assemble(options, dir)` and throws a clear error if assembly fails. CI run 50721317735 green. |
| `30df7f8` | **Add storage**: `feature/files/AddStorageDialog.java` + an "Add storage" row at the end of the sidebar Storage section (`SidebarAdapter.rebuild`, handled in `SidebarController.openSidebarToolChecked`). Rows: External folder (SAF -> `DocumentsBrowserActivity`), SMB, FTP, SFTP, WebDAV (-> `NetworkController.showConnectionDialog("smb"|"ftp"|"sftp"|"webdav")`). Strings `add_storage_*`. CI result: check it. |
`main` was merged into the branch once (`8e2f72c`) and pushed to main at that time (before the later fixes). Later commits are NOT on main.

- JavaScript tools (commit 131f640, branch only, CI run 50790903710 was still running when saved): `feature/js/JsTokenizer`, `JsTools`, `JsToolsHub`. Sidebar tool `js_tools` plus file long-press "JavaScript tools". Reversible obfuscation embeds the AES-GCM encrypted original in a `/*DMP1:...*/` block; deobfuscate restores it exactly. Checked with Node offline. NOT tested on a device. Known small gap: beautifier leaves `} ,` spacing.
- Also done: `e4ebee9` (pinned storage, Duotone file icons) CI green, waiting on user test. Rebuild fix `771d11c` and Java-to-smali D8 fix `692524b` waiting on user test.

## 4. REMAINING (do in this order, slowly, push after each step)
### A. Replace Darknet's icons with OpenManager's real icons
STATUS: app icons (sidebar/bottom bar) DONE in 6bd50ec; folder/file presets DONE in the commit after it (see HANDOFF_LOG.md). Still open in A: restyle popup/tool menus; delete the now-unused old `ic_lin_*`, `ic_folder_*`, `ic_file_*` drawables only after grepping that nothing references them.
User request: "use the icon from OM manager, replace mine". The icons I added from `icon.zip` look worse than OpenManager's.
- Source of truth: OpenManager `app/src/main/res/drawable*/`:
  - Nav/sidebar/bar sets: `ui3d_*`, `uilucide_*`, `uimodern_*`, `uisimple_*` (e.g. `ui3d_internal`, `ui3d_root`, `ui3d_downloads`, `ui3d_androiddata`, `ui3d_apktool`, `ui3d_addstorage`, `ui3d_recyclebin`, `ui3d_connections`, `ui3d_installedapps`, `ui3d_runningapps`, `ui3d_terminal`, `ui3d_texteditor`, `ui3d_bar_add|back|forward|home|swap`).
  - File/folder sets: `file3d_*`, `filedesk_*`, `fileduo_*`, `filem3_*`, `filepaper_*`, `fileyou_*` (`*_apk_icon`, `*_directory_icon`, `*_parent_directory_icon`, `*_dex_icon`, `*_archive_icon`, ... one per file type).
  - Mapping logic to read: `app/src/main/java/me/zhanghai/android/files/filelist/UiIconStyles.kt`, `settings/SettingsIconHelper.kt`, and the file-icon code that picks `file<style>_<type>_icon`.
- Darknet side to change: `ui/icons/*Resolver.java`, `IconStylePreferences`, `ui/main/SidebarAdapter.java` (`sidebarKeyForEntry`, `bindStyledOptionIcon`), `BottomBarViewBinder.applyNavIconStyle`, `FileIconLoader.applyIconPresetOverrides`.
- Method: copy the OM drawables in (keep file names; check for name clashes with existing Darknet drawables, don't overwrite non-icon files), fix namespaces, then repoint the resolvers to them. Keep the preset names the user sees (Folder: Desktop, Material, Material You, Duotone, 3D, Paper; App: Simple, Lucide/Linear, Modern, 3D). Remove the old `ic_folder_*`, `ic_lin_*`, `ic_side_*` drawables only once nothing references them (grep first).
- Then restyle popup/tool menus with the same app-icon style (never done).

### B. Appearance settings page like OpenManager
Look at OM Appearance settings (screenshots the user sent show: App theme, AMOLED mode, Theme color, Material Design 3, One panel at a time, Panel resize handle, Dual panel contrast, Folder and file icons, App icons, Background image, Launcher icon; chips Performance / Appearance / Root & Security / Files / Editor; a "Visual Performance & Thumbnails" section). Darknet's current Appearance page (`SettingsController`, `settings_page_*.xml`, a chip row) only has a plain list. Port in small pieces:
 1. Row styling: colored icon tile on the left, title + summary, switch on the right (OM `preference_*` layouts).
 2. Theme hub (Light/Dark/AMOLED/System, accent, theme color, Material Design 3).
 3. Menu settings (sort file menu, bottom-bar long-press, dual-panel contrast, panel resize handle).
 4. Performance (thumbnail Full/Optimized/Vector, High performance / Ultra RAM).
Only add prefs that Darknet can actually honor; wire each to real behavior or leave it out.

### C. Open problems the user reported, not yet investigated
- **PRIORITY NEXT PHASE: smali <-> Java errors.** Three saved logs in `docs/notes/`: `java-to-smali-errors-GoogleApiClient-Builder.txt`, `java-to-smali-errors-OfflineServer.txt` (100 errors), `java-to-smali-errors-LSPAppComponentFactoryStub.txt`. Error families seen:
  a. Obfuscated classes not on the classpath (yx1, hk0, ql, n31, ms) -> put ALL dex files of the APK on the ECJ classpath (see below).
  b. JADX artefacts that cannot be fixed by classpath: undeclared variables (`r2`, `c3`, `th`), uninitialised locals ("may not have been initialized"), `JSONObject x = 0`, "Unreachable code", `20080474156218` int literal out of range (needs `L` suffix), dropped generics. Needs a post-processing pass on the JADX output OR (better) compile only user-edited methods / fall back to editing smali.
  c. Checked exceptions: "Unhandled exception type JSONException / IOException / Exception" — JADX removes try/catch it considers unnecessary because dex has no checked exceptions. Fix: run ECJ with checked-exception analysis relaxed (e.g. `-err:-unhandledException`? verify option name in ECJ: `-warn:-unusedThrown` is different; the setting is `org.eclipse.jdt.core.compiler.problem.unhandledWarningToken`/`-proceedOnError`). Cheapest real fix: wrap each method body in `try { ... } catch (Throwable)` is wrong; instead use `-proceedOnError` and take the generated .class files anyway (ECJ emits classes with problem methods), or rewrite `throws` to `throws Exception` on every method before compiling.
  d. `java.lang.invoke.StringConcatFactory cannot be resolved` (OfflineServer #1): ECJ target 17 uses indy string concat which android.jar lacks. Fix: add `-XDstringConcat=inline` equivalent for ECJ: `-Djdt.compiler.stringConcat`? use compliance option `org.eclipse.jdt.core.compiler.codegen.targetPlatform=1.8` or `-1.8` (no indy concat); D8 desugars the rest.
  e. Hidden Android APIs (ActivityThread, IPackageManager, ServiceManager): need a hidden-API stub jar (e.g. `android-hidden-api` stubs) on the classpath, or user-supplied `java-classpath/*.jar`.
  Order of work: d (easy, one flag) -> c -> a -> e -> b.
- **Java -> smali still fails on big/obfuscated classes (user report 2026-12-21).** Saved log: `docs/notes/java-to-smali-errors-GoogleApiClient-Builder.txt` (22 errors compiling `com/google/android/gms/common/api/GoogleApiClient$Builder`). Screenshots show JADX views `WandaDeviceTelemetry.java` and `BillingClientImpl.java` carrying "Code decompiled incorrectly" blocks. Findings (from reading the log, not yet verified in code):
  1. `yx1`, `hk0`, `ql`, `n31`, `ms` "cannot be resolved": these are obfuscated classes that exist in the APK's dex files but are not on the ECJ classpath. `JavaToSmaliCompiler.buildProjectDexClasspath(workspace, classTree)` only converts `classTree.paths`; check that it includes EVERY dex of the APK (classes2.dex, classes3.dex, ...) and that `Dex2jar` did not fail silently per dex (`converted` counter). Also check short single-segment class names in the default package.
  2. `The primitive type int of zad does not have a field zac` / `zaa(LifecycleActivity)`: JADX named a local variable the same as a class (`zad`). Needs fully-qualified names or a rename pass before compiling.
  3. `Type mismatch: Object to Api` for `for (Api api2 : map.keySet())`: JADX dropped generics. ECJ should be run with a lenient/raw mode or the generics restored.
  4. "Code decompiled incorrectly" regions can never compile: the UI already says so and leaves the class untouched (good). Better product behaviour: offer to keep smali edit only for such methods, or compile only the methods the user changed.
  Do not promise full round trip; improve the classpath first (item 1) since it is the cheapest win, then re-test this exact class.
- Larger smali classes: "decoding error" when going smali <-> Java (earlier report, likely the same causes). Cause unknown. Ask for the exact error text and class size, reproduce by reading `JavaToSmaliCompiler` / `DexEditorActivity`.
- Java that references Android/app classes needs the matching `android.jar` on the classpath.
- Decompile speed vs OpenManager (OM uses baksmali/smali 3.0.9 + `apktool.yml`, its own `ApktoolEngine`); porting that engine is optional and large.
- The user's tests of the Rebuild fix (`771d11c`) and decompile speed are pending.

## 5. WRITE BACK (mandatory)
After EVERY pushed step, append an entry to `docs/HANDOFF_LOG.md` (same branch, own small commit):

```
### <date/time Africa/Nairobi> — <short title>
- Commit: <sha>   CI run: <url>   Result: green | red | not checked
- Done: <what actually changed, files>
- Not done / untested: <be honest>
- Next step: <one line>
```
Stop when you run out of budget; the user will paste your log to Claude to review and confirm. Do not claim a feature works unless CI is green AND you say whether it was run on a device (you cannot) — write "untested on device".
