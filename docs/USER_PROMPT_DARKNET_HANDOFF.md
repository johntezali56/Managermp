# **USER PROMPT — DARKNET / MANAGERMP DEVELOPMENT HANDOFF**

> **Purpose:** Give another AI the exact project objective, repository context, work completed, CI history, current state, and the next required actions. Treat this document as the working handoff. **Do not assume a build or test passed unless GitHub Actions explicitly reports success for the exact commit.**

## **1. Project and repository**

- **Repository:** `johntezali56/Managermp`
- **Application:** **DARKNET** — Android file manager and APK/reverse-engineering toolkit.
- **Application ID:** `com.darknet.tool`
- **Active development branch:** `feature/darknet-advance-ui`
- **This handoff is stored on:** `main`
- **Last green build (2026-12-22):** run #230, commit `b6e15f2`.
- **Latest logical feature step:** **#221 — passed (JavaScript deobfuscator, DARKNET storage folder).**
- **Primary Android workflow:** `android.yml`

**Important branch separation:** The active implementation work is on `feature/darknet-advance-ui`. This document being committed to `main` does not authorize moving feature work to `main`. Do not merge, reset, force-push, or otherwise alter either branch without explicit instruction.

## **2. Exact product objective**

Port the **genuine OpenManager application's real UI and settings experience** into the existing DARKNET Android application.

This is an implementation task, not a mockup or a proposal. Study the actual OpenManager source and reproduce its relevant:

- **Main interface, navigation, screen hierarchy, layouts, and visual styling.**
- **Settings screens, setting categories, controls, defaults, and persistence behavior.**
- **Theme options, including AMOLED/dark behavior, colors, icons, and appearance controls.**
- **File-browser interaction patterns, toolbars, menus, dialogs, and selection behavior.**
- **Animations, transitions, background treatments, and other observable interaction details.**

**Preserve DARKNET:** retain its application identity, package/application ID, project architecture, signing configuration, existing features, and integrations. Integrate the port into the existing application. Do not create a separate app, replace the project with a superficial clone, or introduce placeholder settings that do not work.

The user has already addressed the earlier rights/licensing discussion. **Do not reopen that discussion** unless a genuinely new legal issue arises. Focus on the agreed technical implementation.

## **3. Current state**

### Git tool (user's priority)
The user wants a mini GitHub app in the side bar: minimal, useful buttons, works like the web UI from a phone, easy access to local files, uses their own token, and never fails a push because the branch moved.

Done (`feature/git/`):
- Connect screen, file list, full-screen editor; repository and branch pickers.
- Buttons: Upload, New file, History, Create branch; in a file: Commit, Reload, Download.
- Multi-file upload from the phone as one commit, on the latest branch head, never forced.
- The token is entered on the Connect screen and stored encrypted.
- File view uses the app code editor: line numbers, syntax colours, word wrap, undo/redo.

Next:
1. Fix whatever the user reports after trying the APK.
2. Long-press "Push to GitHub" on files in the file manager.
3. Upload a whole folder, keeping its paths.
4. Delete/rename files.

### JavaScript AI
"JavaScript tools → Ask AI about this file" sends one `.js` file to the provider chosen in AI settings. The reply is saved only on tap.

### Git tool: the user's fuller spec (2026-12-22)
Done in #216: side drawer, Actions runs with step status, run workflow, release assets and artifacts downloading to /Download.
Done in #217 to #219: create and fork repositories, starred repos, breadcrumbs, size and SHA, issues and pull requests (read, comment, merge), gists (view, edit, copy, create), public/private toggle.
Still to do: Actions secrets (needs a sealed-box encryption library), yellow folder icons, History as a bottom sheet, commit message on New file. Keep encrypted token storage and build into the existing screen.

### Deobfuscator
Built in #221; status in `docs/DARKNET-DEOBFUSCATOR-HANDOFF.md` on the feature branch.

### Storage
Default folder is `DARKNET` with `Extracted APKs`, `Decompiled`, `JavaScript`, `Translations`. Old `MP Manager` files are left in place.

### Built in #220
AI chat screen (side menu and tools list), model picker, ask about lines of an open Git file, copy code. Still to build: smali helper in the dex editor, saved chat history.

### AI inside DARKNET (after the Git spec unless the user says otherwise; not built)
Plan board: https://claude.ai/artifact/UnAB763oXrZZ6wDkuY5nS6
1. **Start here:** Ask AI about selected lines in any editor.
2. **Then:** smali helper that assembles the AI's edit, returns errors to the AI, and saves only after approval.
3. AI chat tab in the side bar with saved history and in-app help.
4. Big JS files split by function.

Known limit to fix: the 100,000-character cap is too high for Cloudflare Llama 3.3 (24,000-token window). Ask the user which provider the smali helper should use first.

### OpenManager UI port
See `docs/OPENMANAGER-UI-PORT-AUDIT.md` and `docs/DARKNET-UI-PORT-PLAN.md` on the feature branch. Still open: background image dim/blur/restore, Network settings section, wider settings parity.

## **4. Mandatory progress and CI rules**

The repository-tracked `progress.txt` is the authoritative ledger. **Read it first at the start of every repository work session.**

Every ledger event must record:

1. **Logical step number.**
2. **UTC timestamp.**
3. **Commit SHA.**
4. **Files touched.**
5. **Exact `android.yml` workflow run number/ID and status.**
6. **Relevant failure location, root cause, and gotchas.**
7. **Next action that is unlocked.**

**A logical step is PASSED/DONE only after its exact `android.yml` run completes successfully.** A failed repair or documentation-only commit does not advance the logical feature-step counter.

**One concern per commit.** Push one commit at a time and wait for its workflow to finish before pushing another. Never push while the preceding workflow is queued or running. If a workflow fails, inspect the relevant job/log tail or test report, identify the exact root cause, and make only one focused repair commit. Stop after the first failed repair rather than trying speculative patches.

After a successful feature commit:

1. Update `progress.txt` and append to `docs/HANDOFF_LOG.md` together in one bookkeeping commit.
2. Wait for that bookkeeping commit's Android workflow result.
3. Only then begin the next logical feature commit.

**Do not claim CI success based on a commit existing, a workflow being queued, compilation alone, or a partial test result.**

## **5. CI history**

Full details are in `progress.txt` on the feature branch. Lessons: pushing several commits back to back cancels runs; there is no Android SDK in the sandbox, so GitHub Actions is the only compiler. Runs #218 to #226 passed (#226 on rerun). Nothing from them is tested on a device or against live APIs.

## **6. First actions for the next AI**

1. Read `progress.txt` from `feature/darknet-advance-ui`.
2. Check the latest `android.yml` run before pushing.
3. Ask the user what they saw on their phone, or continue the Git spec in section 3, then "AI inside DARKNET" step 1. The Git "Next" list comes after what the user reports.
4. Text-only commits may use `[skip ci]`.

## **7. Technical working standards**

- **Inspect before editing.** Read the relevant source, resources, tests, and existing project documentation.
- **Use real implementations.** Settings must persist and affect the app; controls must not be decorative.
- **Preserve compatibility.** Avoid breaking existing DARKNET functionality, package identity, signing, or build variants.
- **Keep changes narrow.** Do not mix unrelated UI work, cleanup, and test changes in one feature commit.
- **Use exact evidence.** Report file paths, line numbers, commit SHAs, workflow IDs, and actual test results.
- **Avoid noisy output.** Read targeted source ranges and failing log tails, not entire repositories or full logs.
- **Do not force-push or rewrite history.**
- **Do not push feature work to `main`.** The handoff document is on `main`; active implementation remains on `feature/darknet-advance-ui`.

## **8. Required response format to the operator**

At the end of each work session, report:

- **What changed:** concise list of files/behavior.
- **Commit:** full SHA and branch.
- **CI:** exact `android.yml` run number/ID and status, or explicitly say no run was visible.
- **Logical step:** current number and whether it is unlocked.
- **Next action:** exact next operation, with no speculative claims.

## Latest state (2026-12-23, step #222)
- Branch `feature/darknet-advance-ui`, commit cfe9edb; android.yml #232 / 51283661960 passed.
- Added: usage-based names for decoded JavaScript, AI names-only pass, live Actions run view, tidier Git repo page.
- Not tested on a device or against a live AI provider.
- Next: user's device check of these, then Actions secrets and the smali AI helper.

## Release 1.1.7 (2026-12-23)
- `feature/darknet-advance-ui` merged into `main`; version 1.1.7 (code 17), commit 028208e, tag v1.1.7.
- android.yml #233 passed; release.yml run 51309314897 published darknet-1.1.7.apk.
- Not tested on a device by the assistant.

## Step #223 (2026-12-24)
- Feature branch commit 9859e72 (android.yml #234 passed): decodes numbers and text in the heavier obfuscation. Not merged or released.
- Open: undo control-flow scrambling; device test.
