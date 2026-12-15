# Darknet — First Device Test Report

**Date:** 2026-12-14  
**Repository:** johntezali56/Managermp  
**Branch:** feature/java-edit-compile-smali  
**Build:** User-installed test build; version/build number not supplied  
**Device / Android:** Not supplied

## 1. Installation
- **Result:** Installed successfully.
- **Issue:** The installed app still uses a hardcoded `mpmanager` directory. This is not yet confirmed whether it is only an internal storage path or also affects project paths.

## 2. Project loading / decompilation
- **Result:** Project/editor opens sufficiently to display `MTDataFilesProvider.java`.
- **Issue:** User reports decompilation errors. The supplied screenshot shows a JADX-generated Java view containing the comment: “Code decompiled incorrectly, please refer to instructions dump.” This may be a decompiler limitation for that class and must be compared with the corresponding DEX/Smali before treating it as a Darknet regression.

## 3. Java editing
- **Result:** Java editing is present.
- **Issue:** User reports a compilation error when attempting the Java-to-Smali workflow.

## 4. Convert to Smali
- **Menu:** User reached the Java-to-Smali conversion path.
- **Compilation:** Failed.
- **Displayed error:** `Java-to-Smali conversion failed: org.eclipse.jdt.internal.compiler.batch.FileSystem`
- **Dialog guidance:** Says matching `android.jar` and project classpath are required when source references Android or app classes.
- **Assessment:** The exception text is incomplete; obtain the full stack trace/logcat before deciding whether this is a missing ECJ runtime class, classpath configuration, or another compiler setup problem. The displayed class name alone is not enough to diagnose it.

## 5. Branding / app identity
- **Issue:** Startup screen still displays the old MP folder icon rather than the selected Darknet icon/branding.
- **Required follow-up:** Inspect launcher icon resources, adaptive icon XML, manifest references, splash-screen assets, and app label. Check whether the APK was built from the latest feature branch commit.

## 6. Confirmed status
- Installation: PASS
- Java editor opens: PARTIAL PASS (editing is available; compile path fails)
- Java-to-Smali compilation: FAIL
- Decompilation: FAIL / PARTIAL (user reports errors; screenshot shows at least one JADX incomplete-decompilation notice)
- Darknet startup branding: FAIL
- Hardcoded `mpmanager` directory removal: FAIL / NOT YET VERIFIED (path still present)

## 7. Not yet tested / not reported
- Standalone Java class compilation
- Android API classpath
- Project dependency classpath
- Smali output correctness
- Stage Smali behavior
- Original Smali preservation
- DEX assembly and APK rebuild
- Cancel/duplicate-class/error handling
- App crashes or freezes

## 8. Evidence supplied
- `Screenshot_2026-12-14-20-03-48-201_com.darknet.tool.jpg` — Java editor showing the Java-to-Smali conversion error.
- `Screenshot_2026-12-14-19-50-27-616_com.android.settings.jpg` — startup screen showing the old MP icon.

The screenshots were supplied in the conversation. This Markdown report records their filenames and findings; the image binaries are not embedded in this repository file.

## 9. Assessment order
1. Verify the installed APK commit/build against the current feature branch.
2. Reproduce the compiler failure and capture the complete exception/stack trace.
3. Verify ECJ classes are packaged and accessible at runtime; then wire Android SDK and project classpaths.
4. Trace and remove hardcoded `mpmanager` storage paths, preserving safe migration/access to existing user data.
5. Replace old launcher and splash branding with Darknet assets.
6. Re-test decompilation against original DEX/Smali and distinguish JADX limitations from app defects.
7. Re-run conversion, staging, original-file protection, DEX assembly, and APK rebuild tests.

**Safety:** Do not modify `main`. Keep all fixes on `feature/java-edit-compile-smali` and verify builds before issuing another test APK.
