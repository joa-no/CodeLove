#!/usr/bin/env python3
"""Prepare an internal AAB template without duplicating APK native libraries."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil
from zipfile import ZIP_DEFLATED, ZipFile

INDEX = "CODELOVE_NATIVE_LIBRARIES.json"
DEBUG_PREFIX = "BUNDLE-METADATA/com.android.tools.build.debugsymbols/"
REQUIRED = {"BundleConfig.pb", "base/manifest/AndroidManifest.xml",
            "base/resources.pb", "base/dex/classes.dex", "base/assets/game.love",
            "base/root/META-INF/CODELOVE-SOURCE.txt"}
ABIS = {"arm64-v8a", "armeabi-v7a", "x86_64"}


def entries(archive):
    names = set()
    files = set()
    for item in archive.infolist():
        name = item.filename
        parts = name.rstrip("/").split("/")
        if (name in names or "\\" in name or any(p in ("", ".", "..") for p in parts)):
            raise ValueError(f"Invalid archive entry: {name}")
        names.add(name)
        if not item.is_dir():
            files.add(name)
    return files


def sha256(archive, name):
    digest = hashlib.sha256()
    with archive.open(name) as source:
        for chunk in iter(lambda: source.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def prepare(apk_path, bundle_path, output_path):
    if len({p.resolve() for p in (apk_path, bundle_path, output_path)}) != 3:
        raise ValueError("APK, AAB and output must be different files")
    with ZipFile(apk_path) as apk, ZipFile(bundle_path) as bundle:
        apk_files, bundle_files = entries(apk), entries(bundle)
        if not REQUIRED <= bundle_files or INDEX in bundle_files:
            raise ValueError("Missing required unsigned base bundle entries")
        if any(n.startswith("META-INF/") for n in bundle_files):
            raise ValueError("Expected an unsigned AAB without root META-INF entries")
        if any(not n.startswith(("base/", "BUNDLE-METADATA/")) and n != "BundleConfig.pb"
               for n in bundle_files):
            raise ValueError("Only the standalone base module is supported")
        apk_libs = {n for n in apk_files if n.startswith("lib/")}
        bundle_libs = {n for n in bundle_files if n.startswith("base/lib/")}
        if {"base/" + n for n in apk_libs} != bundle_libs:
            raise ValueError("APK and AAB native library sets differ")
        if {n.split("/")[1] for n in apk_libs} != ABIS:
            raise ValueError("Expected all three runtime architectures")
        records = []
        for name in sorted(bundle_libs):
            source = name[len("base/"):]
            size = apk.getinfo(source).file_size
            digest = sha256(apk, source)
            if size != bundle.getinfo(name).file_size or digest != sha256(bundle, name):
                raise ValueError(f"Native library differs: {source}")
            records.append({"path": name, "size": size, "sha256": digest})
        # All runtime notices must survive. The Java resource provenance is
        # stored in base/root in a bundle, and at the root of an APK.
        for name in sorted(apk_files):
            if name.startswith("assets/") and ("license" in name or "notice" in name):
                if "base/" + name not in bundle_files or sha256(apk, name) != sha256(bundle, "base/" + name):
                    raise ValueError(f"Runtime notice differs: {name}")
        provenance = "META-INF/CODELOVE-SOURCE.txt"
        if provenance not in apk_files or sha256(apk, provenance) != sha256(bundle, "base/root/" + provenance):
            raise ValueError("Runtime source revision differs")
        # The internal overlay is NOT an AAB. Optional native debug symbols
        # are omitted; they do not belong in every installed editor copy.
        # Keep all other bundle metadata and compiled protobuf resources.
        with ZipFile(output_path, "x", compression=ZIP_DEFLATED) as output:
            for name in sorted(bundle_files - bundle_libs):
                if name.startswith(DEBUG_PREFIX):
                    continue
                with bundle.open(name) as source, output.open(name, "w") as target:
                    shutil.copyfileobj(source, target, 65536)
            output.writestr(INDEX, json.dumps({"version": 1, "libraries": records},
                                             separators=(",", ":")))
    return len(records)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    parser.add_argument("bundle", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    print(f"Shared {prepare(args.apk, args.bundle, args.output)} native libraries")
