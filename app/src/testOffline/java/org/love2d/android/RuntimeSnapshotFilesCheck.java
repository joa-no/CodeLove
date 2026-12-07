// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.File;
import java.nio.file.Files;

public final class RuntimeSnapshotFilesCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        File cache = Files.createTempDirectory("codelove-runtime-check").toFile();
        try {
            File prepared = new File(cache, "codelove-runtime/project");
            require(prepared.mkdirs(), "Preparation folder");
            require(FileOps.writeText(new File(prepared, "main.lua"), "print('old')"), "Initial source");
            File running = RuntimeSnapshotFiles.publish(cache, prepared);
            require(!prepared.exists() && new File(running, "main.lua").isFile(), "Publish moves the tree");
            require(prepared.mkdirs() && FileOps.writeText(new File(prepared, "main.lua"), "print('new')"), "New preparation");
            FileOps.deleteRecursive(prepared.getParentFile());
            require(new File(running, "main.lua").isFile(), "Editor cleanup touched runtime");
            File session = running.getParentFile();
            try (RuntimeSnapshotFiles.Lease lease = RuntimeSnapshotFiles.acquire(cache, running)) {
                require(lease != null, "Published lease");
                require(session.setLastModified(System.currentTimeMillis() - 2 * RuntimeSnapshotFiles.HANDOFF_GRACE_MS), "Age live session");
                RuntimeSnapshotFiles.prune(cache);
                RuntimeSnapshotFiles.discard(cache, running);
                require(running.isDirectory(), "Active runtime removed");
            }
            RuntimeSnapshotFiles.prune(cache);
            require(running.isDirectory(), "Restart grace removed");
            try (RuntimeSnapshotFiles.Lease lease = RuntimeSnapshotFiles.acquire(cache, running)) {
                require(lease != null, "Restart reuses published session");
            }
            require(session.setLastModified(System.currentTimeMillis() - 2 * RuntimeSnapshotFiles.HANDOFF_GRACE_MS), "Age abandoned session");
            RuntimeSnapshotFiles.prune(cache);
            require(!session.exists(), "Abandoned runtime retained");
            File retired = new File(session.getParentFile(), "retired-00000000-0000-0000-0000-000000000000");
            require(retired.mkdir() && FileOps.writeText(new File(retired, "main.lua"), "retired"), "Interrupted retirement fixture");
            RuntimeSnapshotFiles.prune(cache);
            require(!retired.exists(), "Interrupted retirement retained");
        } finally {
            FileOps.deleteRecursive(cache);
        }
        System.out.println("Runtime snapshot isolation checks passed");
    }
}
