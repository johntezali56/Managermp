# Java to Smali conversion workflow

## Scope

Add an explicit Java-to-Smali conversion path to the DEX editor. The minimum supported Android version for Darknet is Android 11 (API 30). This is an app compatibility floor, not a device-model or RAM restriction.

## User flow

1. Open a class in the Java tab.
2. Edit the decompiled Java source.
3. Select **Convert to Smali** from the editor's More menu.
4. Validate and compile the exact editor buffer (not a stale file copy).
5. Convert generated JVM class files to DEX with D8, targeting API 30 or newer.
6. Disassemble the generated DEX class with the project's existing Baksmali/dexlib2 stack.
7. Show the generated Smali in a review screen with diagnostics.
8. Only after explicit confirmation, stage the reviewed Smali in the DEX editor's pending-change map.
9. Keep the original class and source recoverable until the user saves/rebuilds the DEX project.

## Required implementation pieces

- Enable editing for Java tabs and track modified Java buffers independently from Smali tabs.
- Add the Convert to Smali menu action only for Java tabs.
- Use Eclipse ECJ for Java source compilation.
- Use D8 for class-file-to-DEX conversion; set the DEX minimum API to 30.
- Reuse the existing Baksmali/dexlib2 classes for DEX-to-Smali output.
- Resolve compilation classpaths explicitly. Android framework references require a matching Android platform stub JAR; project references require the relevant class/JAR inputs. Never pretend a decompile is compilable when dependencies are missing.
- Run compilation off the UI thread, surface compiler diagnostics, and remove temporary files after completion or cancellation.
- Check the generated class descriptor against the selected class and detect duplicate class definitions before staging.
- Preserve the original Smali. Do not automatically overwrite or assemble generated output without user confirmation.

## Acceptance tests

- A self-contained Java class compiles and produces reviewable Smali.
- A class with a syntax error shows ECJ diagnostics and does not change the DEX project.
- A class using Android APIs reports missing framework stubs until the correct android.jar is supplied.
- A class referencing another app class reports missing classpath entries until those are supplied.
- A generated class with a descriptor different from the selected class is rejected.
- Cancelled and failed conversions leave the original Smali and DEX unchanged.
- The generated Smali can be staged explicitly, then assembled by the existing DEX save path.
- Build and install the full and lite debug variants on Android 11+.

## Compatibility and tool references

- ECJ batch compiler API: https://help.eclipse.org/latest/topic/org.eclipse.jdt.doc.isv/reference/api/org/eclipse/jdt/core/compiler/batch/BatchCompiler.html
- D8 overview and input formats: https://developer.android.com/tools/d8
- R8/D8 command API source: https://r8.googlesource.com/r8/
- Android 11 SDK/API level 30: https://developer.android.com/about/versions/11/setup-sdk

## Known limitation

JADX output is a decompilation, not guaranteed original source. Unsupported constructs, synthetic code, missing dependencies, and decompiler reconstruction errors can prevent compilation or produce behavior different from the original bytecode. The conversion screen must state this and require review.
