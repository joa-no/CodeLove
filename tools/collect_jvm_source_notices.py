#!/usr/bin/env python3
# Copyright (c) 2026 joa-no (original CodeLove contributions)
# SPDX-License-Identifier: GPL-3.0-only

"""Collect exact Maven source notices and stage verified signing-test JARs."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
from zipfile import BadZipFile, ZipFile

root = Path(__file__).resolve().parents[1]
coordinates = (
    ("com.google.guava", "listenablefuture", "1.0"),
    ("org.jetbrains", "annotations", "13.0"),
)
signing_coordinates = tuple(
    ("org.bouncycastle", artifact, "1.87")
    for artifact in ("bcprov-jdk18on", "bcutil-jdk18on", "bcpkix-jdk18on")
)
bases = (
    "https://repo.maven.apache.org/maven2/",
    "https://maven-central.storage-download.googleapis.com/maven2/",
    "https://repo1.maven.org/maven2/",
)


def download(url, target):
    subprocess.run(["curl", "--fail", "--silent", "--show-error", "--location",
                    "--proto", "=https", "--proto-redir", "=https",
                    "--connect-timeout", "20", "--max-time", "60",
                    "--output", str(target), url], check=True)


def verify(payload, expected, filename):
    if not re.fullmatch(r"[0-9a-f]{40}", expected) or hashlib.sha1(payload).hexdigest() != expected:
        raise ValueError("Maven Central checksum mismatch: " + filename)
    with ZipFile(io.BytesIO(payload)) as jar:
        if jar.testzip() is not None:
            raise ValueError("Corrupt JAR: " + filename)


def source_artifact(cache, coordinate, classifier="sources"):
    group, artifact, version = coordinate
    suffix = "-" + classifier if classifier else ""
    filename = f"{artifact}-{version}{suffix}.jar"
    relative = group.replace(".", "/") + f"/{artifact}/{version}/{filename}"
    urls = tuple(base + relative for base in bases)
    path = cache / relative
    metadata = path.with_suffix(".json")
    if path.is_file() or metadata.is_file():
        try:
            payload = path.read_bytes()
            record = json.loads(metadata.read_text())
            if record["url"] not in urls or record["sha256"] != hashlib.sha256(payload).hexdigest():
                raise ValueError("Cached artifact metadata mismatch")
            verify(payload, record["sha1"], filename)
        except (OSError, ValueError, KeyError, TypeError, AttributeError, RuntimeError, BadZipFile) as error:
            print(f"Discarding invalid cached {filename}: {error}", flush=True)
        else:
            print(f"Using verified cached {filename}", flush=True)
            return payload, record["url"]

    # Try independent hosts before backing off. Never skip checksum verification.
    last_error = None
    with tempfile.TemporaryDirectory() as tmp:
        jar_path = Path(tmp) / filename
        checksum_path = jar_path.with_suffix(".sha1")
        for delay in (0, 10, 30):
            if delay:
                print(f"All Maven mirrors failed; retrying in {delay}s", flush=True)
                time.sleep(delay)
            for url in urls:
                try:
                    download(url, jar_path)
                    download(url + ".sha1", checksum_path)
                except subprocess.CalledProcessError as error:
                    last_error = error
                    print(f"Download failed: {url}", flush=True)
                    continue
                payload = jar_path.read_bytes()
                fields = checksum_path.read_text().split()
                expected = fields[0].lower() if fields else ""
                verify(payload, expected, filename)
                record = {"url": url, "sha1": expected,
                          "sha256": hashlib.sha256(payload).hexdigest()}
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(payload)
                metadata.write_text(json.dumps(record, sort_keys=True) + "\n")
                return payload, url
    raise RuntimeError("Unable to obtain verified Maven JAR: " + filename) from last_error


def signing_jar(cache, gradle_cache, coordinate):
    group, artifact, version = coordinate
    filename = f"{artifact}-{version}.jar"
    # Gradle's module file cache stores the SHA-1 of the downloaded artifact
    # as the parent directory name. Check it and ZIP integrity before reuse.
    folder = gradle_cache / group / artifact / version
    for path in sorted(folder.glob("*/" + filename)):
        try:
            payload = path.read_bytes()
            verify(payload, path.parent.name, filename)
        except (OSError, ValueError, RuntimeError, BadZipFile) as error:
            print(f"Ignoring invalid Gradle cached {filename}: {error}", flush=True)
            continue
        print(f"Using Gradle cached {filename}", flush=True)
        return payload
    return source_artifact(cache, coordinate, classifier="")[0]


def stage_signing_jars(cache, gradle_cache, output):
    output.mkdir(parents=True, exist_ok=True)
    for coordinate in signing_coordinates:
        _, artifact, version = coordinate
        payload = signing_jar(cache, gradle_cache, coordinate)
        (output / f"{artifact}-{version}.jar").write_bytes(payload)


def collect(cache):
    out = [b"Supplemental source copyright and license notices\n"
           b"Original headers and notice files from the exact Maven Central source artifacts.\n"
           b"The Apache 2.0 license text is in jvm-dependency-notices.txt.\n"]
    for coordinate in coordinates:
        group, artifact, version = coordinate
        payload, url = source_artifact(cache, coordinate)
        out.append(("\n" + "=" * 64 + "\n" + ":".join(coordinate)
                    + "\nSource: " + url + "\nSHA-256: "
                    + hashlib.sha256(payload).hexdigest() + "\n").encode())
        count = 0
        with ZipFile(io.BytesIO(payload)) as jar:
            for name in sorted(jar.namelist()):
                if name.endswith("/"):
                    continue
                data = jar.read(name)
                leaf = name.rsplit("/", 1)[-1].upper()
                if re.fullmatch(r"(LICENSE|NOTICE|COPYING|COPYRIGHT)(\.[A-Z0-9]+)?", leaf):
                    notice = data
                elif name.endswith(".java"):
                    header = re.match(rb"\s*/\*[\s\S]*?\*/", data)
                    if not header:
                        continue
                    notice = header.group()
                    if not re.search(rb"copyright|licensed under|license", notice, re.I):
                        continue
                else:
                    continue
                out.extend([b"\nFile: " + name.encode() + b"\n", notice, b"\n"])
                count += 1
        if not count:
            raise SystemExit("No source notice found: " + ":".join(coordinate))
        print(f"{group}:{artifact}:{version}: {count} original source notices")
    return b"".join(out)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache-dir", type=Path)
    parser.add_argument("--signing-jars", type=Path,
                        help="Stage binary signing-test dependencies instead of collecting notices")
    parser.add_argument("--gradle-cache-dir", type=Path, default=(
        Path(os.environ.get("GRADLE_USER_HOME", str(Path.home() / ".gradle")))
        / "caches" / "modules-2" / "files-2.1"))
    args = parser.parse_args()
    if args.signing_jars is not None:
        if args.cache_dir is None:
            parser.error("--signing-jars requires --cache-dir")
        stage_signing_jars(args.cache_dir, args.gradle_cache_dir, args.signing_jars)
        return
    if args.cache_dir is None:
        with tempfile.TemporaryDirectory() as tmp:
            payload = collect(Path(tmp))
    else:
        payload = collect(args.cache_dir)
    target = root / "app/src/main/assets/jvm-source-notices.txt"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(payload)


if __name__ == "__main__":
    main()
