# Handoff log (newest at the bottom — append only)

Entries written by whichever assistant continued the work. Format is in HANDOFF.md section 5.

### 2026-12-21 06:55 — Claude Sonnet 5.5 — OpenManager app icons replace the icon.zip ones (step A, part 1)
- Commit: see git log ("Use OpenManager's real app icons ..."). CI run: check `gh run list --branch feature/darknet-advance-ui`. Result: not checked when written.
- Done: copied OM's `ui3d_*`, `uimodern_*`, `uisimple_*`, `uilucide_*` (102 vectors, `drawable` + `drawable-v24`) and `values(-night)/colors_icon_styles.xml` into the app. `SidebarIconResolver` and `BottomBarIconResolver` now map 5 columns (classic / 3D / modern / simple / linear) like OM's `UiIconStyles.kt`; before, only classic and linear existed so 3D/Modern/Simple looked identical. Added keys add_storage and recycle_bin. Picker preview tiles use the new icons. Add storage CI failure (unused string) fixed in 2b5c4c5.
- Not done / untested: not run on a device. Old `ic_lin_*` drawables are now unused (not deleted; grep before deleting). File/folder presets (`file3d_*`, `filedesk_*`, `fileduo_*`, `filem3_*`, `filepaper_*`, `fileyou_*`) still use the old `ic_folder_*` art: that is step A part 2. Popup/tool menus not restyled.
- Next step: port OM's file/folder icon sets into `FolderIconResolver` / `FileIconLoader`, then step B (Appearance page rows).

### 2026-12-21 07:15 — Claude Sonnet 5.5 — OpenManager folder/file icon presets (step A, part 2)
- Commit: see git log ("Use OpenManager's folder and file icon sets..."). CI: check `gh run list --branch feature/darknet-advance-ui`. Result: not checked when written. (Previous run 50723654105 for 6bd50ec was in progress.)
- Done: copied OM's `file3d_*`, `filepaper_*`, `filedesk_*`, `filem3_*`, `fileyou_*`, `fileduo_*` (269 vectors incl. drawable-v24). Rewrote `FolderIconResolver`: `resolveType(type, style)` over 30 kinds (apk, archive, arsc, audio, ..., directory, parent_directory), extension->kind map, Duotone special folders helper. `FileIconLoader.applyIconPresetOverrides` now also routes image, video, audio, arsc, archive, pdf, text, elf, database, font, document, sheet, slide, script and certificate through the preset (icon pack art still wins; Classic keeps old art). `extensionBadge` now uses the active preset. Picker preview tiles use the OM directory icons.
- Not done / untested: not run on device or CI when written. Duotone per-extension art (`fileduo_json_icon`, `fileduo_py_icon`, ...) and `resolveSpecialFolder` exist but are NOT wired into the list yet (FileIconLoader still picks by kind). Old `ic_folder_*`, `ic_file_*`, `ic_lin_*` drawables left in place. Popup/tool menus not restyled.
- Next step: confirm CI green, wire Duotone extension/special-folder art, then step B (Appearance rows).

### 2026-12-21 07:25 — Claude Sonnet 5.5 — saved Java->smali error log, no code change
- Commit: see git log ("Save Java-to-smali error log..."). CI: docs only. Latest green build: run 50724578870 (219fc1e).
- Done: saved the user's error log in `docs/notes/` and wrote analysis into HANDOFF.md section 4C.
- Not done / untested: no fix for the classpath problem yet. Duotone per-extension art and special folders still unwired; popup menus not restyled; Appearance settings page (step B) not started.
- Next step: user is testing build 219fc1e (icons + Add storage + rebuild fix). Wait for their screenshots, then step B.

### 2026-12-21 08:00 — Claude Sonnet 5.5 — External folder now pinned to sidebar; Duotone art wired; error logs saved
- Commit: see git log ("Add storage: pin picked folder..."). CI: check. Result: not checked when written.
- Done: Add storage > External folder now opens the system folder picker directly (`MainActivity.pickStorageFolder`), keeps the grant, adds it to the Documents providers list and PINS it to the sidebar (`DocumentsBrowserActivity.addPinnedTree`), so it persists like Internal storage. Before, it only opened the Documents screen and the user had to long-press > Pin. Duotone preset: per-extension art (json, py, kt, html, ...) and special folders (Download, Music, Movies, Pictures/DCIM, Documents, Android) are wired into `FileIconLoader`. Saved two more Java->smali error logs and wrote the error families + plan into HANDOFF.md section 4C.
- Not done / untested: not run on device. SMB/FTP/SFTP/WebDAV already pin via their own connect dialog ("pin" checkbox) — NOT changed. Popup/tool menus not restyled. Appearance settings page (step B) not started. Java->smali fixes not started.
- Next step: confirm CI, then the smali/Java phase (start with the ECJ target flag, section 4C item d).

## JavaScript tools (obfuscate / restore / beautify / minify)
- New package `feature/js`: `JsTokenizer`, `JsTools` (pure Java, no libraries), `JsToolsHub` (UI).
- Obfuscate: local rename, base64 string array with rotation, property access to encoded brackets, hex numbers, minify.
- Safety: input and output bracket check; in reversible mode the output is restored and must equal the input byte for byte, otherwise a gentler level is tried, then it fails instead of writing broken code.
- Reversible: original is deflated and AES-GCM encrypted (PBKDF2, optional password) into a trailing `/*DMP1:...*/` block. Deobfuscate uses it for an exact restore; without it, heuristic cleanup (names stay scrambled).
- Tested offline with Node on the sample and 12 npm source files: same behaviour, exact restore, wrong password rejected.
- Entry points: sidebar tool `js_tools` (off by default, add it from sidebar settings) and file long-press "JavaScript tools" for .js/.mjs/.cjs.
- Output files are written next to the source: `.obf`, `.clean`, `.pretty`, `.min`. The source is never changed.
- Not tested on a device. Check CI before trusting it.


### 2026-12-21 — GPT-6 — Git worker checked-exception compile repair
- Commit: see git log ("Allow checked I/O exceptions in Git worker tasks"). CI run: pending at push. Result: not checked.
- Done: changing only GitHubGitActivity's runIo task contract from Runnable to a private functional interface whose run() declares throws Exception; the existing centralized catch reports worker failures on the UI thread. Recorded run #213's exact compiler errors and root cause in progress.txt.
- Not done / untested: this is a compile repair only; Android CI result and device behavior are not yet verified.
- Next step: inspect the single android.yml run for this commit; if it fails, repair only its reported root cause.


### 2026-12-21 19:50 — GPT-6 — Git sidebar and string-governance test repair
- Commit: pending push. CI run: pending.
- Done: used the #214 JUnit XML artifact to identify both exact failures. Updated the default-tools sidebar test expectation to include the intentionally registered github_git entry; removed the unused github_git_download_title resource because the document picker uses the selected filename directly.
- Not done / untested: this repair has not yet been validated by android.yml; no feature step is marked passed.
- Next step: inspect the single android.yml run for this repair commit. If green, record the pass and proceed only according to the progress ledger; if red, repair only the exact reported failure.


### 2026-12-22 05:20 UTC — GPT-6 — CI #215 passed; bookkeeping update
- Commit: 7696cab8c98c693ee39d7819eae57e3b7e06a0c1. Android workflow: #215 / 50887313460 — SUCCESS.
- Done: verified the exact-commit Android workflow completed successfully. The prior repair's two test/resource-governance failures are resolved.
- Not done: no new feature implementation has started. Logical feature step remains #211 pending the required bookkeeping commit's own CI.
- Next step: wait for this bookkeeping commit's android.yml run; only then resume the next planned OpenManager UI/settings port task.

## 2026-12-22 — Ask AI (commit 6695ef0, CI #218 green)
- File menu "JavaScript tools" now has "Ask AI about this file": blank request = cleanup, or type your own. The dialog names the provider receiving the file. The reply is saved only on tap, as `name.ai.js` or `name.ai.js.txt`; the source is never changed. Limit 100,000 characters.
- Not tested on a device or with real provider keys.
- Next: Git screen History and Create branch; then replace the long repository button list with a picker.

## 2026-12-22 — Git screen redesign, history and branches (step #213)
- Replaced the single long form with three views: connect (token), file list, full-screen editor. Repo and branch are pickers; other actions are in the overflow menu.
- Added commit History and Create branch. Now extends BaseActivity, which fixes the title overlapping the status bar.
- Binary and very large files are refused so a text round trip cannot damage them.
- Untested on a device until the user tries the CI APK.

## 2026-12-22 — Git buttons and multi-file upload (step #214)
- Button bar: Upload, New file, History, Create branch (file view: Commit, Reload, Download).
- Upload takes several phone files of any type and makes one commit through the Git Data API on the branch head; the ref is never forced and is rebuilt if someone pushed in between. Limit 100 files, 20 MB. Replacing existing files asks first.
- Untested on a device and against the live API.
- Next: long-press "Push to GitHub" in the file manager; upload a whole folder.

## 2026-12-22 — Git editor uses the app's code editor (step #215)
- After the user's device screenshot: replaced the plain text box with sora CodeEditor (line numbers, syntax colours, word wrap on by default, undo/redo). Commit is now a filled button.
- Untested on a device.

## 2026-12-22 — Next: AI inside DARKNET (planned, not built)
Plan board: https://claude.ai/artifact/UnAB763oXrZZ6wDkuY5nS6
1. Ask AI about selected lines in any editor (send only the selection and nearby code).
2. Smali helper: one method in, edit out, assemble with the app's smali tool, errors back to the AI, save only after approval.
3. AI chat tab in the side bar with saved history (borrow the layout of the user's Cloudflare server.py; no Python server needed).
4. Big JS files: split by function.
Also: AiRequests.MAX_SOURCE_CHARS (100,000) is too high for Cloudflare Llama 3.3 (24,000-token window, 8,192 reserved for the reply); lower it for that provider. The dex editor's AIOverViewActivity has its own Gemini key; move it to AI settings.
Open question for the user: which provider should the smali helper use first?

## 2026-12-22 — Git side menu, Actions, Releases and artifacts (step #216)
- User gave a fuller spec (side drawer, 8 tools). Built into the existing Git screen, keeping encrypted token storage and no new dependencies.
- Done: drawer, Actions runs with step status, run a workflow, release assets and artifacts downloading to /Download, readable API errors, cyan outlined dock.
- Still to do from the spec: create/fork repository, starred repos, gists, issues and pull requests, secrets and visibility, breadcrumbs, file size and SHA in the list.
- Running workflows needs a token with Actions write permission.

## 2026-12-22 — Repositories: create, fork, starred, breadcrumbs, size and SHA (step #217)
- From the user's spec. Still to do: gists, issues and pull requests, Actions secrets, repo visibility.

## 2026-12-22 — Issues and pull requests (step #218)
- #217 passed as run #224. Added open issues/PRs, thread view, comment, merge with confirmation.
- Still to do from the spec: gists, Actions secrets (needs a sealed-box library), repo visibility toggle.

## 2026-12-22 — Gists and visibility toggle (step #219)
- List/view/edit/copy gists, create secret gists (token needs gist access); public/private toggle with confirmation.
- Still to do from the spec: Actions secrets (needs a sealed-box library).

## 2026-12-22 — AI chat (step #220)
- AiChatActivity (tool "ai_chat" and Git side menu): conversation with the AI settings provider, Cloudflare model picker, attach file lines from the Git editor, long-press to copy code or reply.
- Keys stay in the encrypted AiSettingsStore. History is in memory only.
- Next: smali helper in the dex editor, attach lines from other editors, saved chat history.

## 2026-12-23 — JavaScript deobfuscator and DARKNET storage folder (step #221)
- New JsParser/JsPrinter/JsScopes/JsDeobfuscator: string table, rotation, base64/RC4, wrappers, helper objects, shuffled switches, renaming. Never executes the input; unsupported files get a note and the old cleanup.
- Checked locally on the user's sample: 133 strings, 0 unresolved; original and cleaned made the same 40 stubbed calls.
- Default working folder is now DARKNET (was MP Manager): Extracted APKs, Decompiled, JavaScript, Translations. Old files are not moved (user's choice).

## 2026-12-23 — Names, live log, repo page (step #222)
- JsNameHints + JsRenamer: names come from how values are used and may repeat in unrelated functions.
- "Ask AI" with a blank request on an obfuscated file asks for names only (JsAiNames); they are applied locally, so code cannot change.
- GitHubRunLog: terminal-style run view, polls every 4 s; job logs appear when each job ends.
- Repo page: pill buttons, boxed search, two-line file rows with yellow folder icons.
- Checked locally: both user samples behave the same as their originals under stubs; rename tests pass.

## 2026-12-24 — DARKNET themes (ac65d02)
- Added Hacker, Redline and Synthwave themes (Settings > Appearance) with matching launcher icons.
- CI run #235 (51595290936) passed: full+lite unit tests, debug APKs, signed release artifact.
- Untested on a device. Not merged to main; the artifact also contains the unreleased heavy decoder (9859e72).

## 2026-12-25 — Terminal, live splash, themed backgrounds (ded9c7c)
- Full screen DARKNET terminal (module `terminal`; earlier opening crash fixed: text size set before typeface).
- Four themes (Hacker, Redline, Cyan, Gold) with animated splash and dimmed background supplied by the owner.
- CI run #240 (51687932529) passed, including the signed release. Untested on a device. Not merged to main.

## 2026-12-25 — Theme revert fix and new icons
- 07347c7: theme choice was reverted after Settings recreated (restored AMOLED switch / theme button state fired their listeners). Settings pages now bind from preferences only. CI run 51721612003 passed. User confirmed themes work with AMOLED off on the earlier build; the fix itself is untested on device.
- bd943e5: MP artwork removed; six adaptive icons (hacker, redline, cyan, gold, violet, mono); sidebar and About show the active one; default alias is now .LauncherDarknet; crimson/emerald/amber removed. CI run 51726108449 passed on attempt 2 (attempt 1: Maven Central 429). Untested on device.

## 2026-12-25 — Flat settings page, ended terminal shells
- 0649f94, CI run 51739610406 passed. Untested on device.
- Settings: SettingsRowStyler (flat cards, icon tiles, section headings), dropdown boxes removed, solid strip behind search.
- Terminal: an ended shell now restarts on Enter and is dropped on reopen. This is a defect found by reading the code; the user's "terminal hangs" report has not been reproduced.

## 2026-12-25 — Settings crash fix before 1.1.8
- 0649f94 crashed MainSettingsActivity on open (boxBackgroundMode=none on exposed dropdowns). Fixed in 799e2c8.
- New .github/workflows/smoke.yml + tools/smoke_screens.sh open Settings and Terminal on an API 34 emulator. Run 51755141124 passed. Not tested on a phone.

## 2026-12-25 — Package rename to io.github.johntezali56
- Asked by the user; they chose to include the tool-pack classes. Kept on the old name: Aapt2Jni, ZstdBridge, JpegtranJni, CapstoneBridge, GhidraDecompiler (prebuilt native libraries), upstream download URLs and author credit, built APK/zip files in the repo.
- Tool packs must be rebuilt from packs/ and packs.json pointed at the new builds. Old upstream packs already fail the same-signer check in release builds.
- Follow-up 03c1712: boundary test updated for the kept JNI classes. Unit tests, debug and release builds and the emulator screen check passed (runs 51770913221, 51770913252). Not merged to main yet.

## 2026-12-25 — Rebuild under the new package (1.1.9)
- User: "rebuild everything". zstd and aapt2 libraries are now built from source (8 prebuilt .so files removed); ZstdBridge and Aapt2Jni moved to io.github.johntezali56.
- Release workflow builds and signs the tool packs, attaches them to the release and writes their URLs and checksums into packs.json before building the app. Committed pack/sample APKs deleted.
- Still on the old name: CapstoneBridge and GhidraDecompiler (runtime download from the upstream native-re zips), JpegtranJni (downloaded binary, no source), upstream download URLs and author credit.
- Untested on a device.
- befb41a passed: Darknet Advance run 51775260887, smoke run 51775260842 (checks the new library entry points and that the packs build and sign with a throwaway key). The release publish step itself has not run yet. Not merged to main.

## 2026-12-25 — Downloads point to johntezali56/Managermp
- Asked by the user. native-tools-v1 release created in this repo by .github/workflows/mirror-native-tools.yml (files copied unchanged from upstream); app links switched to it. Lite "Download" buttons and pack links use this repo's latest release.
- Left as is: About screen link for Layout Inspector (a library source link, not a download).

## 2026-12-26 — JavaScript syntax check
- JavaScript tools > Check syntax (JsSyntaxChecker): quotes, curly quotes, comments, templates, regexes, brackets, then the built-in parser, with line and column. Reads the file only.
- Unit tests in JsSyntaxCheckerTest. Not tried on a device.

## 2026-12-26 — In-app update dialog
- UpdateDialog: card with version change, notes, progress, Later/Update; downloads in the app (checksum checked), then opens the system installer. UpdateController and the DownloadManager path removed.
- Fixed: code asked for FileProvider "io.github.johntezali56.MPManager.provider" but the manifest declares com.darknet.tool.provider.
- smoke.yml now runs tools/smoke_update.py (old versionName, taps Update, waits for Install).
- Fixed: on a fresh install onPause saved checkForUpdates=false before it had been read, turning the startup check off for good. Installs already affected must turn it on in Settings.

## 2026-12-26 — Merged to main (1.1.9)
- Asked by the user. Release v1.1.9 still to be published by them.

## 2026-12-26 — Live run view
- GitHubRunLog: spinner and running time on the current step, per-step durations, step counter, follows the running step; errors show in the view; GitHub reads retry twice on timeout. Job logs still arrive only when a job ends (GitHub API). Untested on a device.

## 2026-12-27 — Clone APK failed without framework files (1.1.10)
- Report: FileNotFoundException files/frameworks/android_36.apk. Only the decompile path downloaded them; Clone now downloads them first if missing. Untested on a device.

## 2026-12-27 — Find SDK (in 1.1.10)
- Asked by the user. Long-press a decompiled APK folder > Find SDK: lists caller lines, manifest and strings lines, SDK folders and files (default terms: ByteDance/Pangle). Read-only; tap a line to open its file. Untested on a device.

## 2026-12-27 — Merged to main (1.1.10)
- Asked by the user. Release v1.1.10 still to be published by them.
