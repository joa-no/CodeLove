#!/usr/bin/env python3
# Copyright (c) 2026 joa-no (original CodeLove contributions)
# SPDX-License-Identifier: GPL-3.0-only

"""Verify that the exported-game runtime does not include CodeLove editor code.

This checks the unsigned embed APK before it is bundled with CodeLove.
It must remain independent of the Java editor, SAF workspace and Sora editor.
The native LÖVE/SDL runtime and its own third-party license notices are kept.
"""
from pathlib import Path
import sys
from zipfile import ZipFile

EDITOR_CLASSES = (
    b"Lorg/love2d/android/Workspace;",
    b"Lorg/love2d/android/WorkspaceSettings",
    b"Lorg/love2d/android/WorkspaceFiles",
    b"Lorg/love2d/android/WorkspaceProjects",
    b"Lorg/love2d/android/WorkspacePlayback",
    b"Lorg/love2d/android/CodeEditor;",
    b"Lorg/love2d/android/NodeEditor",
    b"Lorg/love2d/android/NodeParameterDialogs;",
    b"Lorg/love2d/android/NodeAssetPicker;",
    b"Lorg/love2d/android/NodeAssetPreview;",
    b"Lorg/love2d/android/NodeGraph",
    b"Lorg/love2d/android/NodeGraphicPreview;",
    b"Lorg/love2d/android/NodePhysicsPreview;",
    b"Lorg/love2d/android/NodeScrubNumberField;",
    b"Lorg/love2d/android/CodeLoveConsolePanel;",
    b"Lorg/love2d/android/CodeLoveUpdater;",
    b"Lorg/love2d/android/CodeLoveLocale;",
    b"Lorg/love2d/android/GameExportDialog;",
    b"Lorg/love2d/android/GameExportArchive;",
    b"Lorg/love2d/android/ProjectStorage",
    b"Lorg/love2d/android/ProjectFileAccess;",
    b"Lorg/love2d/android/SafProjectFileAccess;",
    b"Lorg/love2d/android/LocalProjectFileAccess;",
    b"Lorg/love2d/android/LocalProjectManager",
    b"Lorg/love2d/android/LocalProjectMediaProvider;",
    b"Lorg/love2d/android/LocalStorageAccess",
    b"Lorg/love2d/android/LocalStoragePaths;",
    b"Lorg/love2d/android/LocalFolderPicker;",
    b"Lorg/love2d/android/EditorActivity;",
    b"Lorg/love2d/android/MainActivity;",
    b"Lio/github/rosemoe/",
)

def check(path: Path) -> None:
    if not path.is_file():
        raise SystemExit(f"Missing embed template: {path}")
    with ZipFile(path) as apk:
        entries = set(apk.namelist())
        dex_files = sorted(
            name for name in entries
            if name == "classes.dex"
            or (name.startswith("classes") and name.endswith(".dex")
                and name[7:-4].isdigit())
        )
        if not dex_files or "AndroidManifest.xml" not in entries:
            raise SystemExit("Missing runtime DEX or Android manifest")
        manifest = apk.read("AndroidManifest.xml")
        for permission in (
            "android.permission.MANAGE_EXTERNAL_STORAGE",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.WRITE_EXTERNAL_STORAGE",
        ):
            if permission.encode() in manifest or permission.encode("utf-16le") in manifest:
                raise SystemExit(f"Editor storage permission leaked into embed APK: {permission}")
        dex = b"".join(apk.read(name) for name in dex_files)
        if b"Lorg/love2d/android/GameActivity;" not in dex:
            raise SystemExit("The LÖVE runtime GameActivity is missing")
        for symbol in EDITOR_CLASSES:
            if symbol in dex:
                raise SystemExit(
                    f"Editor dependency leaked into embed APK: {symbol.decode()}"
                )

        if any(name.endswith("/libcodelove_diagnostics.so") for name in entries):
            raise SystemExit("Editor-only Lua diagnostics leaked into exported game")
        if b"Lorg/love2d/android/CodeLoveLuaDiagnostics;" in dex:
            raise SystemExit("Editor-only Lua diagnostics class leaked into exported game")

        if "assets/runtime-licenses.txt" not in entries or not apk.read("assets/runtime-licenses.txt").strip():
            raise SystemExit("Runtime license notices missing")
        if "assets/codelove-licenses.txt" in entries:
            raise SystemExit("CodeLove editor license screen asset leaked")
        if "resources.arsc" not in entries:
            raise SystemExit("Missing Android resources")
        resources = apk.read("resources.arsc")
        if b"game_launcher" not in resources and "game_launcher".encode("utf-16le") not in resources:
            raise SystemExit("Adaptive game launcher resource missing")
        for symbol in (b"cl_credits_full", b"cl_open_files", b"codelove_brand_fg"):
            if symbol in resources:
                raise SystemExit(
                    f"CodeLove UI resources leaked into embed APK: {symbol.decode()}"
                )

    print(f"Standalone LÖVE runtime OK: {len(dex_files)} DEX file(s), no editor UI")

if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("Usage: check_embed_template.py path/to/embed-unsigned.apk")
    check(Path(sys.argv[1]))
