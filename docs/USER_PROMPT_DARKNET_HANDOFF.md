# **USER PROMPT — DARKNET / MANAGERMP DEVELOPMENT HANDOFF**

> **Purpose:** Give another AI the exact project objective, repository context, work completed, CI history, current state, and the next required actions. Treat this document as the working handoff. **Do not assume a build or test passed unless GitHub Actions explicitly reports success for the exact commit.**

## **1. Project and repository**

- **Repository:** `johntezali56/Managermp`
- **Application:** **DARKNET** — Android file manager and APK/reverse-engineering toolkit.
- **Application ID:** `com.darknet.tool`
- **Active development branch:** `feature/darknet-advance-ui`
- **This handoff is stored on:** `main`
- **Current feature branch head recorded by the previous operator:** `7696cab8c98c693ee39d7819eae57e3b7e06a0c1`
- **Latest known logical feature step:** **#211 — still FAILED / not unlocked.**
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

## **3. Existing work and project documentation**

The repository already contains the UI audit and implementation plan:

- `docs/OPENMANAGER-UI-PORT-AUDIT.md`
- `docs/DARKNET-UI-PORT-PLAN.md`

Previously implemented UI work on the feature branch includes:

- **Quick-jump chips** expanded.
- **AMOLED switch** synchronized with theme presets.
- **Filename truncation modes** — End, Middle, Start, and None — applied to local/remote file rows and preview.

Earlier related commits include:

- `8d121f6c71082182ed4bc08db6848811f8f2e491`
- `8f1415733a04743a63718f502c83d4843ab15b0b`
- `58550f8fdb4843b3c5b1b184efd5d62c822458dd`
- `ffcafc84427a7d9ab00d3dc61785ec769c4a7684`
- `0d0bf5fdf5392095a82411dce328de225ab4c8aa`
- `5646f46be87b120a486f9c5c1719d7d2f09150a1`

**Known incomplete UI work:** custom background image dim/blur/restore behavior, a proper Network settings section, and broader OpenManager settings/main-interface parity. Before implementing, inspect the current feature branch and the existing audit/plan so completed work is not duplicated.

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

## **5. CI history — exact failures already diagnosed**

### **Run #211 — FAILED**

- **Commit:** `e1a2efaf9c227c1f5fd65ffc8429120d7545f34a`
- **File/location:** `app/src/main/java/io/github/abdurazaaqmohammed/feature/git/GitHubGitActivity.java:58`
- **Error:** invalid method reference; `onLocalFilePicked()` was not found.
- **Cause:** the launcher referenced `this::onLocalFilePicked`, but the implemented Uri callback was named `openLocalFilePicked(Uri)`.

### **Run #212 — FAILED**

- **Commit:** `bdf4f35df6e8d6600663ab0df8f1fea06540c26a`
- **Workflow ID:** `50880798884`
- **Failure:** the same callback-name compile error remained in the branch.
- **Cause:** the ledger-initialization commit triggered Android CI while the source defect still existed.

### **Run #213 — FAILED**

- **Commit:** `2d6148dcaebd5e69102b5a7d170d6411e988d88a`
- **Workflow ID:** `50881344277`
- **File:** `GitHubGitActivity.java`
- **Locations:** lines 163, 206, 232, 291, 334, 336, 395, 397, 417, 418, 432, 459, 460, 461.
- **Errors:** unreported checked `IOException`, `FileNotFoundException`, and `GitHubApiException`.
- **Cause:** `runIo()` accepted `Runnable`, whose `run()` method cannot declare checked exceptions, while the lambdas called APIs and ContentResolver methods that throw them.
- **Repair subsequently made:** use a private checked-exception-capable functional interface with `void run() throws Exception`, retaining centralized worker-thread exception handling and UI-thread reporting.

### **Run #214 — FAILED**

- **Commit:** `24569ded773c67bd86273ed0684572c2ef5aaeea`
- **Workflow ID:** `50883662293`
- **Java compilation:** succeeded.
- **Tests:** 2,039 executed, 2 failed, 13 skipped. APK build was skipped.
- **Failure A:** `app/src/test/java/io/github/abdurazaaqmohammed/feature/system/ToolRegistrySidebarDefaultsTest.java:51`
  - Expected default sidebar tools did not include `github_git`.
  - Actual list included `github_git` after `apktool`.
  - **Cause:** the test expectation was stale after the GitHub tool was intentionally added to the default sidebar.
- **Failure B:** `app/src/test/java/io/github/abdurazaaqmohammed/res/StringGovernanceTest.java:229`
  - Sole unused resource key: `github_git_download_title`.
  - **Cause:** the resource was not referenced; the CreateDocument flow passes the selected filename directly.

### **Latest repair commit — workflow result not yet verified in the prior check**

- **Commit:** `7696cab8c98c693ee39d7819eae57e3b7e06a0c1`
- **Commit message:** `Repair Git sidebar and string governance tests`
- **Files changed:**
  - `app/src/test/java/io/github/abdurazaaqmohammed/feature/system/ToolRegistrySidebarDefaultsTest.java` — expected list updated to include `github_git`.
  - `app/src/main/res/values/strings.xml` — unused `github_git_download_title` removed.
  - `progress.txt` — #214 failure and next action recorded.
  - `docs/HANDOFF_LOG.md` — repair handoff appended.
- **Last known workflow check:** an exact-commit lookup immediately after push returned no workflow run. **This is not evidence of success or failure.**
- **Logical step:** remains **#211** until the correct Android workflow passes.

## **6. First actions for the next AI**

**Do these in order; do not skip the ledger:**

1. Read `progress.txt` from `feature/darknet-advance-ui`.
2. Check GitHub Actions for the exact commit `7696cab8c98c693ee39d7819eae57e3b7e06a0c1` in `johntezali56/Managermp`. Identify the matching `android.yml` run and its actual conclusion.
3. If no run is visible, check the branch's latest workflow list once. Do not infer success from absence of a run.
4. If **IN_PROGRESS/QUEUED**, do not push. If your environment cannot maintain background polling, state that plainly and wait for the operator's next instruction.
5. If **SUCCESS**, create the required bookkeeping commit updating `progress.txt` and appending `docs/HANDOFF_LOG.md` in one commit; then wait for that commit's workflow.
6. If **FAILED**, inspect only the failing job/log tail and relevant test report, record the exact failure, and make one focused repair commit. Do not advance logical step #211.
7. Once CI is green and the ledger unlocks work, continue the real OpenManager UI/settings port from the audit/plan and current source. Choose one coherent concern per commit.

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

**Start by reading `progress.txt` and verifying the workflow for `7696cab8c98c693ee39d7819eae57e3b7e06a0c1`. Do not begin another feature change until that status and the required ledger sequence are resolved.**
