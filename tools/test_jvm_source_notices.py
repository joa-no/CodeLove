# Copyright (c) 2026 joa-no (original CodeLove contributions)
# SPDX-License-Identifier: GPL-3.0-only

import hashlib
import io
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import collect_jvm_source_notices as collector


class SourceNoticeTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.cache = Path(self.tmp.name)
        buffer = io.BytesIO()
        with ZipFile(buffer, "w") as jar:
            jar.writestr("Example.java", "/* Copyright example; Licensed under Apache */\nclass Example {}")
            jar.writestr("META-INF/NOTICE", "Original notice\n")
        self.payload = buffer.getvalue()
        self.coordinate = collector.coordinates[0]

    def download(self, url, target):
        if url.endswith(".sha1"):
            target.write_text(hashlib.sha1(self.payload).hexdigest() + "\n")
        else:
            target.write_bytes(self.payload)

    def test_mirror_and_cache(self):
        def first_mirror_fails(url, target):
            if url.startswith(collector.bases[0]):
                raise subprocess.CalledProcessError(22, "curl")
            self.download(url, target)
        with patch.object(collector, "download", side_effect=first_mirror_fails) as fetch:
            data, source = collector.source_artifact(self.cache, self.coordinate)
            self.assertEqual(data, self.payload)
            self.assertTrue(source.startswith(collector.bases[1]))
            self.assertEqual(fetch.call_count, 3)
        with patch.object(collector, "download") as fetch:
            self.assertEqual(collector.source_artifact(self.cache, self.coordinate), (data, source))
            fetch.assert_not_called()

    def test_corrupt_cache_is_downloaded_again(self):
        with patch.object(collector, "download", side_effect=self.download) as fetch:
            collector.source_artifact(self.cache, self.coordinate)
            next(self.cache.rglob("*.jar")).write_bytes(b"corrupt")
            self.assertEqual(collector.source_artifact(self.cache, self.coordinate)[0], self.payload)
            self.assertEqual(fetch.call_count, 4)

    def test_checksum_mismatch_is_fatal(self):
        def bad_checksum(url, target):
            self.download(url, target)
            if url.endswith(".sha1"):
                target.write_text("0" * 40)
        with patch.object(collector, "download", side_effect=bad_checksum):
            with self.assertRaisesRegex(ValueError, "checksum mismatch"):
                collector.source_artifact(self.cache, self.coordinate)
        self.assertFalse(list(self.cache.rglob("*.jar")))

    def test_backoff_and_total_failure(self):
        with patch.object(collector, "download", side_effect=subprocess.CalledProcessError(22, "curl")) as fetch:
            with patch.object(collector.time, "sleep") as sleep:
                with self.assertRaisesRegex(RuntimeError, "Unable to obtain verified"):
                    collector.source_artifact(self.cache, self.coordinate)
                self.assertEqual(fetch.call_count, len(collector.bases) * 3)
                self.assertEqual([call.args[0] for call in sleep.call_args_list], [10, 30])

    def test_signing_jars_use_exact_gradle_cache(self):
        gradle = self.cache / "gradle"
        group, artifact, version = collector.signing_coordinates[0]
        folder = gradle / group / artifact / version / hashlib.sha1(self.payload).hexdigest()
        folder.mkdir(parents=True)
        (folder / f"{artifact}-{version}.jar").write_bytes(self.payload)
        with patch.object(collector, "download") as fetch:
            self.assertEqual(collector.signing_jar(self.cache, gradle, (group, artifact, version)), self.payload)
            fetch.assert_not_called()

    def test_signing_jars_ignore_corrupt_gradle_cache_and_use_mirrors(self):
        gradle = self.cache / "gradle"
        group, artifact, version = collector.signing_coordinates[0]
        folder = gradle / group / artifact / version / ("0" * 40)
        folder.mkdir(parents=True)
        (folder / f"{artifact}-{version}.jar").write_bytes(b"corrupt")
        def first_mirror_fails(url, target):
            if url.startswith(collector.bases[0]):
                raise subprocess.CalledProcessError(22, "curl")
            self.download(url, target)
        with patch.object(collector, "download", side_effect=first_mirror_fails) as fetch:
            self.assertEqual(collector.signing_jar(self.cache, gradle, (group, artifact, version)), self.payload)
            self.assertEqual(fetch.call_count, 3)
            self.assertTrue(fetch.call_args_list[1].args[0].endswith(f"{artifact}-{version}.jar"))
        with patch.object(collector, "download") as fetch:
            self.assertEqual(collector.signing_jar(self.cache, gradle, (group, artifact, version)), self.payload)
            fetch.assert_not_called()

    def test_stage_all_signing_jars(self):
        output = self.cache / "output"
        with patch.object(collector, "download", side_effect=self.download):
            collector.stage_signing_jars(self.cache / "maven", self.cache / "gradle", output)
        self.assertEqual({p.name for p in output.iterdir()},
                         {f"{a}-{v}.jar" for _, a, v in collector.signing_coordinates})
        self.assertTrue(all(p.read_bytes() == self.payload for p in output.iterdir()))

    def test_verbatim_notices(self):
        with patch.object(collector, "download", side_effect=self.download):
            result = collector.collect(self.cache)
        self.assertEqual(result.count(b"/* Copyright example; Licensed under Apache */"), 2)
        self.assertEqual(result.count(b"Original notice\n"), 2)
        self.assertEqual(result.count(hashlib.sha256(self.payload).hexdigest().encode()), 2)


if __name__ == "__main__":
    unittest.main()
