# DARKNET JavaScript Deobfuscator — Handoff

## Project
- Repository: `johntezali56/Managermp`
- Working branch: `feature/darknet-advance-ui`
- Primary implementation files:
  - `app/src/main/java/io/github/abdurazaaqmohammed/feature/js/JsTools.java`
  - `app/src/main/java/io/github/abdurazaaqmohammed/feature/js/JsToolsHub.java`

## Objective
Turn heavily obfuscated JavaScript into beginner-readable JavaScript while preserving runtime behavior. This is a real deobfuscation pipeline, not merely a formatter.

## Confirmed sample structure
The supplied test sample uses:
- `_0x8acc()` as a function returning the encoded string table.
- An initialization loop that rotates the table.
- `_0x5d51()` as a decoder using Base64 followed by RC4-style XOR.
- `_0x3191ff()` and `_0x4bc8f8()` as wrappers that calculate decoder indexes.

Existing resolver limitations identified:
- It handles simple literal arrays and a narrow rotated-array/Base64 pattern.
- It does not handle the function-returned table, this rotation wrapper shape, function-declared decoder, RC4-style decoding, or dynamic arithmetic index wrappers in the sample.
- The current pipeline has no scope-aware renaming or control-flow unflattening pass.

## Required implementation phases
1. Extract and reconstruct function-returned string tables.
2. Detect and safely resolve table rotation.
3. Implement recognized Base64 and RC4-style string decoding.
4. Resolve arithmetic/dynamic index wrappers.
5. Replace encoded string lookups with decoded literals.
6. Simplify helper functions and constant expressions.
7. Add scope-aware identifier and function renaming where semantics are clear.
8. Simplify flattened control flow only when behavior can be established safely.
9. Produce readable formatting and useful comments.
10. Provide original-versus-cleaned comparison and clearly mark unsupported/uncertain constructs.

## Safety and correctness
- Never execute arbitrary uploaded JavaScript to decode it.
- Use a restricted evaluator for recognized decoder patterns.
- Preserve behavior; do not guess names or rewrite uncertain semantics.
- Keep unsupported patterns intact and report why they could not be transformed.
- Preserve the original supplied JavaScript samples unchanged.

## Workflow constraints
- Work locally/on the existing feature branch first.
- Keep prototypes and generated outputs separate from original samples.
- Do not push, trigger CI, or start a build until the entire agreed feature set is implemented and reviewed.
- Do not run multiple builds concurrently.
- Run one consolidated build only after implementation and review are complete.
- If that build fails, stop and report the exact failure before making another change.
- No repository source edits are authorized by this handoff commit; implementation must be done as separate, reviewable changes.

## Current status
- Investigation of the sample decoder architecture is complete.
- Existing output was identified as mostly formatting/numeric normalization rather than full deobfuscation.
- No standalone decoder prototype has been created yet.
- No source files have been modified for this feature.
- No build, CI run, or source-code push has been performed for this prototype.

## Immediate next task
Create an isolated decoder prototype against the supplied original and cleaned samples. First reconstruct the rotated table, then implement the Base64 + RC4-style decoder and resolve the two arithmetic wrappers. Generate a separate output file and verify decoded strings and behavior before integrating anything into `JsTools.java`.

## Update 2026-12-23 (supersedes "Current status" above)
- Implemented in JsDeobfuscator.java (not JsTools.java alone) and passed CI run #230.
- Sample: 133 strings decoded, 0 unresolved, same 40 stubbed calls as the original.
- Not covered: self-defending/debug-protection code, control-flow object operators other than simple forwarding, eval-packed files.
- Untested on a device.
