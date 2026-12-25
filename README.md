<div align="center">

<img src="assets/icon-codelove.png" alt="CodeLove icon" width="136" />

# CodeLove

**Create with Lua. Play with LÖVE.**

A native Lua and LÖVE development environment for Android.

<p>
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white&labelColor=242436" alt="Android 10+" />
  <img src="https://img.shields.io/badge/Lua-A78BFA?style=for-the-badge&logo=lua&logoColor=white" alt="Lua" />
  <img src="https://img.shields.io/badge/L%C3%96VE-242436?style=for-the-badge" alt="LÖVE" />
  <img src="https://img.shields.io/badge/source%20version-1.4.0-A78BFA?style=for-the-badge&labelColor=242436" alt="Source version 1.4.0" />
  <a href="https://discord.gg/YGR2f76urQ"><img src="https://img.shields.io/badge/Discord-5865F2?style=for-the-badge&logo=discord&logoColor=white" alt="Join the CodeLove Discord" /></a>
</p>

[Downloads](https://github.com/joa-no/CodeLove/releases) · [Changelog](CHANGELOG.md) · [Community](#community) · [Screenshots](#screenshots) · [Features](#features) · [Installation](#installation) · [Build from source](#build-from-source) · [Licenses](#licenses--credits)

</div>

---

## Screenshots

<table>
  <tr>
    <td align="center"><img src="screenshots/editor.jpg" alt="Code editor" width="260" /></td>
    <td align="center"><img src="screenshots/project-explorer.jpg" alt="Project explorer" width="260" /></td>
  </tr>
  <tr>
    <td align="center"><strong>Code Editor</strong></td>
    <td align="center"><strong>Project Explorer</strong></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/export.jpg" alt="APK export" width="260" /></td>
    <td align="center"><img src="screenshots/settings.jpg" alt="Settings" width="260" /></td>
  </tr>
  <tr>
    <td align="center"><strong>APK Export</strong></td>
    <td align="center"><strong>Settings</strong></td>
  </tr>
</table>

## About CodeLove

CodeLove combines a native Android interface, Sora Editor and the [LÖVE](https://love2d.org/) runtime. It is a code-first environment, not a visual game engine.

## Features

- Lua and LÖVE syntax highlighting, autocomplete, parameter hints, auto-pairs, indentation and line numbers.
- File tabs, explicit saving and direct local project-folder access with a built-in folder picker. Android's Storage Access Framework (SAF) is used for import and export.
- Build Lua/LÖVE logic visually in landscape mode with the experimental Node Editor. The regular text editor remains the primary editor.
- Create and rename files and folders. Select multiple items to move or delete them together.
- Run and restart projects with the integrated LÖVE runtime, or open `.love` archives directly and import them as editable projects.
- Inspect live logs, FPS, average frame time and the active renderer using a movable, resizable in-game console with adjustable background opacity.
- Select OpenGL or Vulkan for previews on supported devices.
- Check GitHub for official updates automatically or from Settings; downloads are verified before Android requests installation.
- Export `.love` archives, standalone signed APKs and Android App Bundles (`.aab`) offline.
- Portrait and landscape layouts, with adjustable split panels and automatically saved panel proportions in landscape mode.
- Slim, discreet editor scrollbars with full-size touch targets.
- Light/dark/system themes, six selectable interface accent colors, and English, Portuguese and Spanish localization.

CodeLove works directly with your selected project folder. Save your changes before removing files in another app. When CodeLove confirms that a file has disappeared from the project, it closes the tab and discards unsaved edits.

The experimental Node Editor uses CodeLove-specific diagram metadata in the project's `.codelove/` directory. Keep that directory with your project when making backups. Node-owned Lua is read-only in the regular editor; ordinary Lua remains editable there and is not automatically converted into a diagram. The experimental mode is not recommended as the primary editor. Exported games do not include the root diagram metadata directory. See the Node Editor user guide in [English](docs/node-editor/README.md), [Português](docs/node-editor/pt-BR.md) or [Español](docs/node-editor/es.md), and [development and validation](docs/development.md#experimental-node-editor-140) for implementation details and limitations.

## Community

Join the [official CodeLove Discord](https://discord.gg/YGR2f76urQ) to ask questions, share your projects, suggest improvements and connect with other Lua and LÖVE developers. Settings includes direct links to Discord and the GitHub repository.

## Installation

Download and install the signed `app-release.apk` from [GitHub Releases](https://github.com/joa-no/CodeLove/releases/latest).

- **Minimum Android version (CodeLove editor):** Android 10 (API 29).
- **Exported Android games:** Android 6.0 (API 23) minimum, subject to the game's own requirements.
- **Architectures:** ARM64, ARMv7 and x86_64.

Android may require permission to install APKs from your browser, file manager or CodeLove itself when installing a verified in-app update. Compatibility with every device has not been verified. Back up your projects and signing keys before uninstalling a previous build; debug and official release signatures differ.

## Exporting games

APK and AAB exports use OpenGL by default. Choose Vulkan or Automatic in the export dialog for each project. Automatic lets LÖVE use the renderer settings in `conf.lua` or its default order. The preview setting is independent.

Export standard `.love` files, standalone Android APKs or Android App Bundles directly on your device, without a build server. APKs can be installed directly; AABs are intended for app-store distribution and cannot be installed directly. Keep a secure backup of each game's signing key (`.p12`) outside the game project folder, with its password stored separately. Files inside the game project may be included in exported games. Export refuses common signing-container extensions (.p12, .pfx, .pkcs12, .jks, .keystore and .bks); renamed keys and keys inside other archives are not detected. For game updates, retain the application ID and signing identity and increase the version code. Google Play App Signing may use a different distribution certificate. See the [APK export guide](docs/exportacao-apk.md) and [AAB export guide](docs/exportacao-aab.md). Store acceptance remains subject to the store's requirements.

## Built with

| Component | Technology |
| :-- | :-- |
| Android | Java, native Views |
| Editor | Sora Editor 0.24.7 |
| Scripting | Lua |
| Game runtime | LÖVE |
| Native integration | C/C++, CMake, Android NDK |
| Build system | Gradle |
| CI | GitHub Actions |

## Build from source

Requirements: JDK 17, Android SDK platform 37, NDK 27.3.13750724, CMake 3.21+, Python 3.9+, curl and a configured Android SDK environment.

```bash
git clone --recurse-submodules https://github.com/joa-no/CodeLove.git
cd CodeLove
```

Follow the [build and relink instructions](docs/rebuild-and-relink.md) to prepare the runtime template and compile CodeLove. For the exact release source, including native submodules and Sora Editor, use the corresponding source archive provided with the release rather than GitHub's automatic source ZIP.

Debug builds use the Android Gradle Plugin's automatically managed local debug key. Debug signatures may differ between build environments; never use a debug key for public releases.

See [development and validation](docs/development.md) for the test tools and manually dispatched CI workflows.

## Project structure

```text
app/src/main/       Shared Android and native runtime integration
app/src/normal/     CodeLove editor, workspace and offline exporter
app/src/embed/      Standalone game runtime
app/src/testOffline/ SDK-free Java checks
tools/              Export validation and source packaging tools
docs/               Developer documentation
.github/workflows/  Development CI and validation
```

See the [dependency inventory and validation](docs/dependency-audit.md) for technical details.

## Licenses & credits

Copyright (c) 2026 joa-no (original CodeLove contributions only). Original CodeLove editor and tooling contributions: [GPL-3.0-only](LICENSE). Original CodeLove contributions to the standalone game runtime: [zlib](LICENSE-runtime.txt). LÖVE and all third-party components retain their respective terms and credits. See [licensing scope](LICENSING.md), [original notices](license.txt), and the documents available offline under **Settings → Licenses and credits → Licenses**. See also the [Terms of service](TERMS.md) for the GitHub edition.

The corresponding source, SHA-256 checksums and revision inventory are available in `codelove-source.zip` alongside the official APK on [GitHub Releases](https://github.com/joa-no/CodeLove/releases). See [rebuild and relink instructions](docs/rebuild-and-relink.md).

CodeLove is a modified distribution based on LÖVE and is not affiliated with or endorsed by the LÖVE project.

---

<div align="center">

**CodeLove — your Lua workspace, anywhere.**

<sub>Created by <a href="https://github.com/joa-no">joa-no</a> · Powered by <a href="https://love2d.org/">LÖVE</a></sub>

</div>
