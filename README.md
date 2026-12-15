# Darknet

<p align="center">
  <img src="./app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="72" alt="Darknet app icon">
</p>

<p align="center">
  <strong>Darknet</strong><br>
  Android file manager and APK/reverse-engineering toolkit.
</p>

<p align="center">
  <a href="https://github.com/johntezali56/Managermp/releases">
    <img src="https://img.shields.io/github/v/release/johntezali56/Managermp?style=for-the-badge&logo=github&label=Latest%20release" alt="Latest release">
  </a>
  <a href="https://github.com/johntezali56/Managermp/actions/workflows/android.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/johntezali56/Managermp/android.yml?branch=main&style=for-the-badge&logo=githubactions&label=Build" alt="Build status">
  </a>
</p>

Darknet is an Android application for managing files and working with APKs, DEX, resources, and code. The project is maintained in this repository and its Android application uses the package ID `com.darknet.tool`.

## Main capabilities

- **File management:** dual-pane browsing, archive access, search, checksums, and storage access.
- **APK tools:** APK install/sign/build workflows, decompilation, manifest and resource tools, APK inspection, and privacy-related checks.
- **Code and editors:** text and hex editing, structured formatters, AXML support, DEX browsing/editing, and Java/Smali editor tooling.
- **Network access:** FTP/SFTP, WebDAV, SMB, and related file-transfer features.
- **Additional tools:** SQLite/database tools, command shell, Logcat, image/media viewers, and plugin/tool-pack support.

The repository's `docs/` directory contains technical notes and feature-specific documentation. Useful starting points:

- [Third-party plugin guide](docs/THIRD_PARTY_PLUGINS.md)
- [Xposed/LSPatch integration notes](docs/XPOSED_PATCHER.md)
- [Release optimization notes](docs/RELEASE_OPTIMIZATION.md)
- [Database editor documentation](DATABASE_EDITOR.md)

## Download

Download published APKs from **[Darknet Releases](https://github.com/johntezali56/Managermp/releases)**.

The current Android minimum is **Android 11 (API 30)**. The application ID is `com.darknet.tool`.

## Build from source

Requirements:

- Android SDK with Android platform 37
- Android NDK `29.0.14206865`
- CMake `3.22.1`
- JDK 21

Build the full and lite debug APKs:

```bash
chmod +x gradlew
./gradlew --no-daemon assembleFullDebug assembleLiteDebug
```

Run the unit tests:

```bash
./gradlew --no-daemon testFullDebugUnitTest testLiteDebugUnitTest
```

The APK outputs are:

- `app/build/outputs/apk/full/debug/app-full-debug.apk`
- `app/build/outputs/apk/lite/debug/app-lite-debug.apk`

The **full** flavor includes the integrated LSPatch engine; the **lite** flavor omits it.

## CI builds and signing

GitHub Actions builds and tests the full and lite variants on pushes to `main` and through manual workflow dispatch. A permanently signed release APK is also built when all four repository secrets are configured:

- `DARKNET_KEYSTORE_BASE64`
- `DARKNET_KEYSTORE_PASSWORD`
- `DARKNET_KEY_ALIAS`
- `DARKNET_KEY_PASSWORD`

Keep the signing keystore and passwords private. Updates intended to install over an existing Darknet installation must use the same signing key.

Workflow: [Build Darknet APKs](.github/workflows/android.yml).

## Contributing

Changes and bug reports are welcome through GitHub issues and pull requests. Review the relevant documentation under `docs/` before changing build, signing, plugin, or runtime components.

## License

Darknet is distributed under the [GNU General Public License v3](LICENSE).
