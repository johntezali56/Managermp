# Darknet Follow-up — Next Session Handoff

Project identity: **Darknet**
- Android application ID: `com.darknet.tool`
- Work in the custom **Darknet** project area and keep app-facing names, paths, UI labels, build artifacts, and documentation branded Darknet.
- Do not refer to the installed product as MP Manager or put new user-facing features under an MP Manager-named folder.
- Git repository currently containing the customized source: `johntezali56/Managermp`
- Working branch: `feature/java-edit-compile-smali`
- Keep `main` untouched. Commit work to the feature branch unless the owner explicitly directs otherwise.
- Create/keep project handoff and Darknet-specific assets under a dedicated root `Darknet/` folder.

## 1. Preserve the installed app's signing identity (critical)

The next APK must be signed with the **same existing Darknet release keystore** so Android can update the already-installed app in place without uninstalling it or losing its app data.

Known signing configuration:
- Keystore file name used for the release identity: `darknet-release.jks`
- Key alias: `darknet`
- Key type/size: RSA-2048
- Validity: 10,000 days
- GitHub Actions secrets:
  - `DARKNET_KEYSTORE_BASE64`
  - `DARKNET_KEYSTORE_PASSWORD`
  - `DARKNET_KEY_ALIAS`
  - `DARKNET_KEY_PASSWORD`
- Release workflow previously validated the decoded keystore and alias and verified the APK signature (prior successful signed artifact: `Darknet-release.apk`).

**Private-key handling:** The actual private-key bytes, keystore contents, and passwords must NOT be copied into this plaintext handoff, committed to Git, printed in logs, or embedded in the APK. They remain in the owner's existing secure keystore backup and GitHub Actions secrets. Reuse those exact secrets; do not generate a replacement key. If a build runner cannot access the existing secret, stop and report that signing is blocked rather than silently producing an APK signed with a different key.

Before sharing a build:
1. Decode the existing keystore from the configured secret into a temporary protected CI file.
2. Verify the keystore and alias are readable.
3. Build the intended release variant.
4. Verify the resulting APK certificate SHA-256 matches the previously installed/release APK certificate.
5. Verify package name is exactly `com.darknet.tool`.
6. Verify Android recognizes it as an update signed by the same certificate (do not uninstall the existing app).
7. Never label a debug-key or differently signed APK as an update-ready release.

## 2. Fix Java → Smali conversion permanently

Observed device error:
`Failed resolution of: Ljavax/lang/model/SourceVersion;`

Repository inspection found:
- `app/src/main/java/modder/hub/dexeditor/utils/JavaToSmaliCompiler.java`
- It already imports ECJ `BatchCompiler`, uses D8, and obtains Smali through the existing dexlib2/ClassTree path.
- `app/build.gradle` already declares ECJ `org.eclipse.jdt:ecj:3.39.0` and R8/D8 `8.13.19`.

Do not blindly add a desktop `javax-lang-model.jar` or call desktop `ToolProvider.getSystemJavaCompiler()` / `JavacTool.create()` on Android. Investigate the actual crash stack and runtime dependency graph:
1. Trace every Java-to-Smali entry point and confirm no other code path invokes javac/JavacTool/ToolProvider.
2. Check ECJ runtime dependencies and class loading on Android ART; ensure the ECJ version and required classes are packaged and not removed by R8.
3. Keep using ECJ's batch compiler directly (or replace it with a proven Android-compatible compiler implementation if tests demonstrate ECJ itself is the failing component).
4. Ensure diagnostics capture both compiler output streams and preserve the complete exception/cause chain in the UI/log.
5. Build classpath from the selected app's DEX/JAR dependencies plus the matching Android platform stubs. Do not assume `android.jar` is already present; provide a clear import/select action and remember the selected SDK stub path.
6. Support package-relative source files, nested/inner classes, multiple generated class files, and correct D8 input handling.
7. Feed D8 output to the existing Baksmali/dexlib2 code and return the selected class descriptor only.
8. Keep generated output in a temporary workspace. Never overwrite the original DEX/Smali until the user reviews and explicitly stages the result.
9. Add tests for a self-contained class, Android API references, app-class references, inner classes, syntax errors, missing dependencies, and descriptor mismatch.
10. Test on a real Android device/runtime, not only desktop Gradle tests.

Expected user workflow:
Java editor buffer → ECJ compile to .class → D8 to DEX → Baksmali to Smali → review → explicit stage → existing DEX save/rebuild flow.

Also test the reverse Smali → DEX assembly path and preserve original files on all failures/cancellations. JADX output is reconstructed source and is not guaranteed to round-trip exactly; surface that limitation.

## 3. Repair all four native/tool areas (user reports all are not working)

Audit and fix each independently; do not assume one generic loader fix repairs all.

### 3.1 Capstone + Ghidra native reverse engineering
Relevant code/config references include `NativeReLibraries`, native RE hub, CMake outputs, and runtime ZIP assets.
- Verify the per-ABI native archives are actually generated, published, downloaded, extracted, and loaded.
- Verify supported ABIs: `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` where artifacts are truly available.
- Check ELF machine type, 32/64-bit match, required shared-library dependencies, linker search paths, and JNI method names/signatures.
- Confirm the Java facade loads the correct library name and reports the actual `UnsatisfiedLinkError` cause.
- Verify pinned SHA-256 digests against the exact downloaded files and fail safely on mismatch.
- Test a small native disassembly/decode operation and a real Ghidra-backed analysis task on device.

### 3.2 IL2CPP Dumper
Assets currently include ABI-specific `libil2cppdumper.so` under `app/src/main/assets/il2cppdumper/`.
- Verify extraction destination, executable/load permissions, ABI selection, and native dependencies.
- Check JNI bridge and argument/input/output paths.
- Test with a known small IL2CPP sample and show clear unsupported-file/ABI errors.
- Confirm all required companion files are packaged and version-matched.

### 3.3 LSPatch
Full flavor has ABI assets under `app/src/full/assets/lspatch/so/`; lite flavor intentionally omits the full patcher pack.
- Verify the full-flavor asset copy/extraction/loading path and ABI selection.
- Verify LSPatch companion assets and native dependencies are present.
- Ensure lite flavor explains that this feature requires the full build instead of failing silently.
- Test patching a harmless test APK and validate the output package/signature workflow.

### 3.4 Zstandard + AAPT2 JNI
Relevant native libraries include `libmp_zstd.so` and `libmp_aapt2_jni.so` under `app/src/main/jniLibs/<abi>/`, plus CMake fallback builds.
- Check each ABI's ELF type, exported JNI symbols, dependencies, and actual load names.
- Verify the Gradle/CMake prebuilt-versus-build-from-source selection for every ABI.
- Ensure the CMake sentinel arguments cannot leave stale native build outputs.
- Run real Zstandard compression/decompression and AAPT2 resource compile/link smoke tests on device.
- Check that `libc++_shared.so` is present and matches the expected ABI; do not remove it if a native dependency requires it.

### Shared native diagnostics and validation
- Add a Darknet native diagnostics screen listing each tool, supported device ABI, packaged/downloaded status, file size, SHA-256, load result, and last error.
- Log the full root cause of `UnsatisfiedLinkError`, missing dependency, extraction failure, and checksum mismatch.
- Never report a library as working merely because its file exists.
- Validate APK contents with `apkanalyzer`/APK ZIP inspection and inspect ELF headers with `readelf` (or equivalent) before device tests.
- Test on the owner's actual phone architecture and at least one clean install plus an in-place upgrade.
- Preserve low-storage/device constraints; avoid bundling unnecessary copies for every ABI into one APK when a split or on-demand pack is more suitable.

## 4. Add local storage and Android/data browsing (MT Manager-style)

Add a Darknet **Storage** area with:
- Internal shared storage and user-selected folders.
- Browse, search, sort, create folder, rename, copy, move, delete, share, and view file details.
- Text/code viewer and editor for supported text files; binary files should open in a hex viewer or be clearly marked unsupported.
- Archive browsing/extraction where existing archive tools support the format.
- A persistent permission state and clear re-grant flow when access is revoked.
- Use Android Storage Access Framework (SAF) folder selection and persisted URI permissions for broad user-selected access.
- Add an Android/data and Android/obb entry with honest Android-version-specific behavior. Android 11+ restricts access to many other apps' private external app directories; use only access the system picker/API actually grants. Do not claim unrestricted access or attempt to bypass Android security restrictions. Explain when the user must select an allowed folder or use a supported system-mediated route.
- Do not request all-files access unless a specific feature genuinely requires it and the Play/distribution policy permits it. Prefer SAF.
- Protect app-private files and require confirmation for destructive operations.
- Test on Android 11 through current supported Android versions, including scoped-storage permission denial and revocation.

## 5. Add a working in-app update option

Add a Darknet **Check for updates** option in Settings/About:
1. Read current app version/versionCode and query the official configured release source.
2. Show current version, available version, release notes, APK size, and published SHA-256.
3. Download the complete APK with progress, pause/cancel where supported, retry, and storage-space checks. Standard APK updates download the full APK, not just changed bytes.
4. Verify the downloaded APK checksum and package name before offering installation.
5. Verify the APK signing certificate matches the installed Darknet certificate. Reject mismatched signatures; never suggest uninstalling the existing app as a workaround.
6. Use Android PackageInstaller / the supported install flow and handle the user's unknown-app/install permission and confirmation screens.
7. Preserve user data by installing as an update to `com.darknet.tool`.
8. Handle no update, offline, release unavailable, bad checksum, incompatible ABI, insufficient storage, cancelled download, and install failure states.
9. Do not silently install or execute a downloaded APK.
10. Include a manual update/download link fallback and a visible build/version identifier.

The release pipeline must publish the signed APK and a checksum file, and the updater must point only to the intended official release channel. Keep update signing identity stable using the existing keystore secrets above.

## 6. Darknet branding, paths, and custom project folder

- Keep app name **Darknet**, package `com.darknet.tool`, and Darknet icon/theme.
- Search for leftover MP Manager branding, hardcoded `mpmanager` directories, old icons, and misleading feature labels.
- Use a dedicated `Darknet/` public-storage directory for Darknet-owned extraction/output features where shared storage is appropriate; migrate existing user files safely and do not delete old data without consent.
- New handoff notes, Darknet-specific configuration, and project assets should live under root `Darknet/`, not in an MP Manager-named folder.
- Keep upstream-derived source/license notices intact where required; branding changes do not remove license obligations.

## 7. Build, regression, and delivery checklist

Before calling the next build ready:
- [ ] Inspect current feature branch and working tree; preserve existing user changes.
- [ ] Implement and test Java-to-Smali crash fix.
- [ ] Test all four native/tool areas individually on device.
- [ ] Implement/test local storage and SAF browsing, including Android/data limitations.
- [ ] Implement/test in-app update check/download/verification/install flow.
- [ ] Build full and lite variants; confirm feature differences are intentional.
- [ ] Run unit tests and relevant instrumentation tests.
- [ ] Inspect APK package, assets, native libraries, ABI coverage, and size.
- [ ] Sign release with the existing Darknet keystore from secure CI secrets.
- [ ] Verify signature certificate matches the installed release before delivery.
- [ ] Install as an in-place update on top of the existing app; do not uninstall first.
- [ ] Launch and smoke-test the app and the affected features.
- [ ] Upload the final APK and checksum to the release/artifact location.
- [ ] Provide a real, verified download link, exact APK size, version, package name, signing verification result, and test results. Never invent a link or claim a test passed when it was not run.

## 8. Immediate next actions

1. Start from `feature/java-edit-compile-smali`; do not push to `main`.
2. Reproduce the `SourceVersion` crash on-device and capture the complete stack trace before changing the compiler.
3. Trace native library loading for Capstone/Ghidra, IL2CPP Dumper, LSPatch, and Zstandard/AAPT2; create a per-library failure matrix.
4. Add the native diagnostics and fix packaging/ABI/extraction/load issues based on observed errors.
5. Implement SAF-based Storage browser and Android/data access messaging.
6. Implement the signed-release updater and certificate/checksum validation.
7. Build, sign with the existing secure key, install over the current app, and test before sharing.

**Do not mark the work complete until the installed-app upgrade test and all requested feature tests have passed.**


## 9. Work already completed — preserve it; do not start over

The next session must continue from the current feature branch and existing build state. Do not recreate the Android project, re-import the upstream MP Manager project, reset the branch, or discard the existing Java editor/compiler work.

### Current source baseline

- Repository: `johntezali56/Managermp`
- Branch: `feature/java-edit-compile-smali`
- Latest handoff commit: `d84ab4e6aa2365c1bde6f277fed441f9546ee821`
- Latest successful signed build source commit: `74045d920b89717cacc405fcbd6266853192e289` (workflow run #28).
- A debug APK ZIP was subsequently saved to the branch by the workflow at commit `661b3e040dff707d6739c3e7a6d04acd2a2cc10b`.
- Keep `main` untouched and preserve all later feature-branch commits.

### Latest known installable build artifact

GitHub Actions workflow: **Build Darknet APKs**  
Workflow file: `.github/workflows/android.yml`

Latest confirmed successful run at handoff preparation:
- Run number: **28**
- Run ID: `49366052010`
- Result: **success**
- Run page: https://github.com/johntezali56/Managermp/actions/runs/49366052010
- Release artifact: `Darknet-feature-release-apk`
- Debug artifact: `Darknet-feature-debug-apk`
- Release artifact archive size reported by GitHub: **30,141,293 bytes** (this is the compressed artifact ZIP size, not the APK's extracted file size).
- Debug artifact archive size reported by GitHub: **49,928,078 bytes**.
- The release build step, permanent signing configuration, and APK signature verification all passed in this run. The previously recorded extracted release APK name is `Darknet-release.apk`; a prior inspection reported about **60.5 MB**, but re-check the exact extracted size before reporting it as the current APK size.
- Run #28 artifact records were not expired when checked.

**Baseline rule:** Before editing code, retrieve/download the existing `Darknet-feature-release-apk` artifact from run #28 and preserve it as the known-good comparison/install test APK. Also preserve the matching debug artifact. Do not overwrite or delete these baseline artifacts. If a newer successful run exists when work resumes, inspect its commit, artifacts, package, and signing result first and use that newer verified release as the baseline.

Artifact page: https://github.com/johntezali56/Managermp/actions/runs/49366052010  
Do not invent a direct APK download URL. Use the workflow run's Artifacts section or the GitHub Actions artifact download action available to the owner.

### Confirmed implementation milestones already in the branch

These are existing changes; inspect and extend them instead of recreating them:

- Darknet application identity and release naming are configured for package `com.darknet.tool`.
- GitHub Actions workflow builds the full debug APK and, when the four signing secrets are configured, the permanently signed full release APK.
- Release signing secrets are integrated; CI decodes the existing keystore only in the runner, checks the alias, signs the release, runs `apksigner verify`, prints certificate details, and uploads the signed APK artifact.
- Gradle setup caching and Android NDK/CMake caching were added to reduce repeat setup/download work.
- Java decompiler tabs were made editable.
- A Java-to-Smali editor action and review flow were wired using ECJ → D8 → Baksmali/dexlib2, with temporary output and review-before-integration behavior.
- Compiler diagnostics/import handling, temporary-file cleanup on D8 failure, and rejection of incomplete method-only decompiler snippets were improved.
- First device-test findings were recorded in the repository.
- A Capstone JNI package-symbol correction was committed, but its associated CI run failed; treat it as unverified until the actual device/native test passes.
- Java compiler classpath/optional JAR handling was attempted in later commits, but the associated CI runs failed and the on-device `javax/lang/model/SourceVersion` error is still reported. Do not mark Java-to-Smali fixed.

### Existing workflow/tool reuse — no repeated downloads

**Do not download the tools again just because a new session starts.** The repository and existing Actions workflow are the source of truth for tool provisioning.

Before adding any download step or fetching a tool archive:
1. Inspect the existing workflow `.github/workflows/android.yml`, all other workflow files, Gradle configuration, CMake configuration, project asset directories, and any existing tool ZIPs/native libraries.
2. Reuse the tools and native assets already checked into the repository or already extracted in the current build workspace.
3. Reuse the existing Gradle dependency cache and the workflow's Android NDK/CMake cache. The current workflow uses `gradle/actions/setup-gradle@v4` and caches:
   - `${ANDROID_HOME}/ndk/29.0.14206865`
   - `${ANDROID_HOME}/cmake/3.22.1`
   with cache key `Linux-android-tools-ndk-29.0.14206865-cmake-3.22.1` (the actual key is generated with the runner OS prefix).
4. Reuse existing Maven/Gradle dependencies, Android SDK/build-tools, NDK, CMake, and all project-provided native/tool archives. Do not add unconditional curl/wget downloads or re-fetch the same release ZIPs on every run.
5. For Ghidra, Capstone, IL2CPP Dumper, LSPatch, Zstandard, and AAPT2 JNI, inspect their current repository paths and the existing build/run workflow's download, extraction, cache, and ABI-selection logic first. Reuse any existing asset/archive/cache and verify it with the existing checksum or file metadata.
6. If an asset is genuinely missing or corrupt, identify the exact missing file and ABI, explain why the existing copy cannot be reused, and fetch only that missing item. Cache it for later runs and verify its SHA-256. Never redownload the entire tool bundle to replace one missing file.
7. Keep setup idempotent: a second workflow run should use the cached/downloaded tool files and should not repeat large downloads when the cache is valid.
8. Run the existing workflow for builds and tests; do not create a parallel workflow that repeats the same provisioning. If workflow edits are required, extend the existing workflow and preserve its signing, verification, and artifact-upload steps.

Important distinction: the current `.github/workflows/android.yml` explicitly caches Gradle dependencies plus the Android NDK/CMake packages. It does not, in the inspected version, show a dedicated named cache for every reverse-engineering tool bundle. Therefore inspect the existing project assets and other workflow scripts before assuming a tool is absent; do not claim a tool is cached unless its path/cache is confirmed.

### Correct continuation sequence

1. Check the current branch head and working tree; fetch/preserve the latest source without resetting or force-pushing.
2. Check whether a newer successful workflow run than #28 exists. If yes, inspect it and its artifacts; otherwise use run #28 as the known-good release baseline.
3. Preserve the baseline APKs and record their package, version, file size, and signing certificate SHA-256.
4. Reuse the current source tree, tool assets, Gradle/Maven caches, Android SDK, NDK, and CMake cache. Do not start from a fresh clone unless the existing workspace is unavailable or damaged.
5. Reproduce and fix the reported failures one at a time; keep the baseline artifact unchanged for comparison.
6. Run the existing **Build Darknet APKs** workflow. Confirm its run completed successfully and download the new artifact only after checking the run and artifact metadata.
7. Compare the new APK with the baseline, verify package and signing certificate, and test it as an in-place update over the installed Darknet app.

A successful CI build alone does not prove the Java compiler or native tools work on the phone. Keep build success, signature verification, and real-device feature tests as separate results.

### Java-to-Smali ECJ Android runtime compatibility (2026-12-15)

The on-device crash was traced to ECJ 3.39.0 FileSystem static initialization: it calls SourceVersion.valueOf("RELEASE_12"), but Android does not ship javax.lang.model.SourceVersion. The Java source classpath (android.jar and app/dependency JARs) cannot supply this compiler-runtime class.

A narrowly scoped compatibility shim is being added at app/src/ecjAndroidStubs/java/javax/lang/model/SourceVersion.java. It contains only the enum constants ECJ needs and deliberately avoids JDK-only methods such as Runtime.version(). Gradle compiles it in an isolated --release 8 task, packages it as a runtime JAR, verifies the expected class entry, and R8 is instructed to keep it. This is a targeted fix for the reported NoClassDefFoundError; it does not yet prove full Java 17 compilation or successful device conversion.

Required validation: CI build, inspect APK DEX for the shim, then run a real on-device Java-to-Smali conversion with an Android framework class and an app/dependency class reference. If ECJ accesses additional javax.lang.model APIs, add only the exact required compatibility surface and test it.


### ECJ shim build validation follow-up (2026-12-15)

CI run #44 failed before tests/build because Gradle 9.4.1 requires JavaCompile.classpath to be explicitly configured. The isolated ECJ shim compile task now sets an empty classpath (`files()`), which is correct because the enum has no external dependencies. Release rules now keep all `javax.lang.model.**` shim types and ECJ's batch compiler internals. The APK verification step checks each debug variant's DEX for both `Ljavax/lang/model/SourceVersion;` and `Lorg/eclipse/jdt/internal/compiler/batch/FileSystem;`. This verifies packaging/preservation, not successful device execution; device conversion remains required.


## 10. Latest clarification and verified build result (2026-12-15)

### Storage-folder clarification — authoritative
The device screenshot shows the existing public folder at `/storage/emulated/0/MP Manager/`. That is an existing folder on the user's phone; it is **not** the desired output directory for Darknet's APK extraction feature.

The user's explicit requirement is:
- When the user taps **Extract APK**, the extracted APK contents/output must go to `/storage/emulated/0/Darknet/`, not `/storage/emulated/0/MP Manager/`.
- Keep the existing `MP Manager/` folder untouched; do not rename it, delete it, or create new Darknet feature output inside it.
- Inspect the Extract APK implementation and central storage/path helpers before changing anything. Use the app's existing SAF/storage permission model and handle Android scoped-storage restrictions correctly.
- Do not globally replace every `MP Manager` or `MPManager` reference: package/resource namespaces and existing user data may legitimately retain those identifiers. Change only the extraction destination and any clearly related Darknet-owned output paths required by the feature.
- Add a regression test that verifies Extract APK resolves to the Darknet directory and never falls back to the MP Manager directory.

### Workflow #45 — completed successfully
- Workflow: **Build Darknet APKs**
- Run number: **45**
- Run ID: `49457162807`
- Commit built: `c52654ab61b736cfd1b12033dc1ea53f4792f1e3`
- Result: **success**
- Run page: https://github.com/johntezali56/Managermp/actions/runs/49457162807
- Full and lite unit tests: passed.
- Full and lite debug APK builds and package/native-payload checks: passed.
- Permanent release signing configuration: passed.
- Signed release APK build: passed.
- Release package and signing-certificate verification: passed.
- Artifacts available (not expired at time of check):
  - `Darknet-feature-release-apk` — artifact ID `16841806186`
  - `Darknet-feature-debug-apks` — artifact ID `16841725871`
  - `Darknet-unit-test-reports` — artifact ID `16841480780`

Watch/download from the run page's **Artifacts** section. The signed release artifact is the update-ready candidate; still perform the real-device Java-to-Smali conversion test before declaring that compiler issue fixed. CI success and signing verification do not establish runtime feature correctness.

### Immediate next steps
1. Download and inspect the #45 artifacts; preserve them as the latest successful build baseline.
2. Test Java-to-Smali conversion on the device, including framework and app-class references; record any remaining runtime exception.
3. Fix the Extract APK output path to `/storage/emulated/0/Darknet/` only, with SAF/scoped-storage-safe behavior and regression coverage.
4. Continue the editor saved-state/Binder-size crash investigation and the per-tool native diagnostics.
5. Update this handoff with each verified change and the next concrete action. Do not mark device-only tests complete based solely on CI.


## 10. Latest on-device Java-to-Smali failure — 2026-12-15

The first ECJ runtime shim build (#45, commit `c52654ab61b736cfd1b12033dc1ea53f4792f1e3`) passed CI, but the user's device test still fails. Do not call Java-to-Smali fixed.

### Exact device findings

The attempted compile of `com/offline/server/OfflineServer$2.java` reports:
- `java.lang.Object`, `java.lang.Error`, and `java.lang.String` cannot be resolved.
- `javax.net.ssl.HostnameVerifier` and `javax.net.ssl.SSLSession` cannot be resolved.
- ECJ reports implicit `Object()` is undefined.
- The UI then displays a generic hint that Android framework classes are unavailable and asks for `/data/user/0/com.darknet.tool/cache/java-classpath/android.jar`.

### Root cause confirmed in current source

`JavaToSmaliCompiler.discoverClasspath(File)` only looks for a manually placed `<cacheDir>/java-classpath/android.jar` and optional adjacent JARs. The normal app install does not provision that file. When absent, `convert()` builds an ECJ command with no `-classpath` at all, so even core Java symbols are unresolved. This is not evidence that the SourceVersion shim failed; it is a separate compiler input/classpath defect.

Caller: `DexEditorActivity` invokes `discoverClasspath(getCacheDir())` immediately before `convert()`. There is currently no SDK import/download/provisioning UI in this call path.

### Required next implementation

1. Provide a reliable, versioned Android platform stub JAR matching the app's chosen compile SDK (currently compileSdk 37). Prefer generating a compressed copy from the Android SDK platform already installed on the CI runner and packaging it as a generated app asset, then extracting it to the private cache on first use. Do not rely on the end user's having Android SDK files installed.
2. Verify that the bundled platform JAR contains `java/lang/Object.class`, `java/lang/String.class`, `java/lang/Error.class`, `javax/net/ssl/HostnameVerifier.class`, and `javax/net/ssl/SSLSession.class`. Validate the archive and its pinned/build identity before use.
3. In `discoverClasspath()`, provision/extract the bundled JAR atomically, validate it, and fail with a precise provisioning error rather than invoking ECJ with an empty classpath.
4. Preserve optional dependency JAR support. Add a deliberate way to supply project dependency JARs; a platform `android.jar` alone does not contain app-specific classes.
5. Investigate how the active DEX project's classes can be exposed as ECJ compile-time symbols. Do not pass raw DEX files as ECJ JARs. If conversion/stub generation is needed, implement and test it explicitly.
6. Add tests for the five required platform classes, missing/corrupt asset, atomic extraction, a source using `javax.net.ssl`, and a source referencing an app/project class. Verify both full and lite APKs contain the generated compressed stub asset.
7. Keep ECJ's `SourceVersion` Android shim and R8 keep rules unless a tested replacement makes them unnecessary.
8. Rebuild, inspect APK asset contents, install on the user's device, and retest the exact `OfflineServer$2` conversion. CI success alone is not a device-runtime pass.

### CI status at this handoff update

- Workflow #45: success, commit `c52654ab61b736cfd1b12033dc1ea53f4792f1e3`; this validates build/tests and DEX packaging checks, not runtime compilation.
- Workflow #46: in progress at the time of this update, triggered by the handoff-only commit `5a395a912e0c4b8e3a31a6d6e5b1351c3c5dc6e4`.
- Do not report #46 or any later run as successful until its final conclusion is checked.


## 11. Java-to-Smali classpath fix (implementation in progress; device verification pending)
- The build now finds an installed Android SDK platform archive dynamically and generates a compressed `android.jar` asset. It checks for `java.lang.Object`, `String`, `Error`, `HostnameVerifier`, and `SSLSession`.
- At first Java-to-Smali use, the app expands the bundled platform archive into `cache/java-classpath/android.jar`, validates it, and replaces a missing or corrupt cached copy through a temporary file and rename.
- `discoverClasspath()` validates the platform JAR and optional dependency JARs.
- Active DEX project classes are now exposed to ECJ as compile-only JVM class signatures: each path in `ClassTree.paths` is converted to a temporary no-code class directory through dex2jar. ECJ receives that directory as a classpath entry; D8 receives it as a library input. The live DEX project is not modified.
- Unit tests cover missing/corrupt platform-cache recovery, dependency-JAR discovery, and ECJ compilation of `OfflineServer$2.java` using `HostnameVerifier`, `SSLSession`, and a separately compiled `OfflineServer` dependency.
- Pending: current CI completion, an end-to-end regression that exercises the DEX-to-classpath conversion itself, and device testing of the resulting APK. No APK with this fix has been verified yet.

### Current CI state
- Earlier runs #47–#51 failed while resolving the generated Android SDK asset source/path. Those failures are being corrected; do not treat them as successful builds.
- Latest code commit before this handoff edit: `6cd357e66a5bce8514fb9e0b21a18e15ee65ba69`.
- Check the newest Actions run for the handoff commit before reporting build status.
