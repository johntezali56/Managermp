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
- Use a dedicated Darknet-named app workspace/storage directory where Android permits it; migrate existing user files safely and do not delete old data without consent.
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
