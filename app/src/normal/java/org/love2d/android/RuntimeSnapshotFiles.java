// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.util.UUID;

/** Separate published runtime snapshots from mutable editor preparation. */
final class RuntimeSnapshotFiles {
    private static final String DIRECTORY = "codelove-runtime-running";
    static final long HANDOFF_GRACE_MS = 120_000L;

    private RuntimeSnapshotFiles() {}

    private static File root(File cache) throws IOException {
        return new File(cache, DIRECTORY).getCanonicalFile();
    }

    static File publish(File cache, File prepared) throws IOException {
        File root = root(cache);
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Runtime cache unavailable");
        File session = new File(root, "run-" + UUID.randomUUID());
        if (!session.mkdir()) throw new IOException("Cannot create runtime session");
        File project = new File(session, "project");
        try {
            if (!new File(session, ".lease").createNewFile())
                throw new IOException("Cannot reserve runtime lease");
        } catch (IOException | RuntimeException error) {
            FileOps.deleteRecursive(session);
            throw error;
        }
        if (!prepared.renameTo(project)) {
            FileOps.deleteRecursive(session);
            throw new IOException("Cannot publish runtime snapshot");
        }
        session.setLastModified(System.currentTimeMillis());
        return project;
    }

    private static boolean sessionName(String name) {
        return name.matches("run-[0-9a-f-]{36}");
    }

    private static File session(File cache, File project) throws IOException {
        File root = root(cache);
        File canonical = project.getCanonicalFile();
        File session = canonical.getParentFile();
        if (session == null || !root.equals(session.getParentFile())) return null;
        if (!"project".equals(canonical.getName()) || !sessionName(session.getName()))
            throw new IOException("Invalid runtime session path");
        return session;
    }

    static final class Lease implements AutoCloseable {
        private final File session;
        private final RandomAccessFile handle;
        private final FileLock lock;

        Lease(File session, RandomAccessFile handle, FileLock lock) {
            this.session = session;
            this.handle = handle;
            this.lock = lock;
        }

        void touch() { session.setLastModified(System.currentTimeMillis()); }

        @Override public void close() {
            touch();
            try { lock.release(); } catch (IOException ignored) {}
            try { handle.close(); } catch (IOException ignored) {}
        }
    }

    private static Lease tryLease(File session) throws IOException {
        RandomAccessFile handle = new RandomAccessFile(new File(session, ".lease"), "rw");
        boolean acquired = false;
        try {
            FileLock lock = handle.getChannel().tryLock();
            if (lock == null) return null;
            acquired = true;
            return new Lease(session, handle, lock);
        } catch (OverlappingFileLockException busy) {
            return null;
        } finally {
            if (!acquired) handle.close();
        }
    }

    /** Legacy/local editor paths remain supported; published paths require a lease. */
    static Lease acquire(File cache, File project) throws IOException {
        File session = session(cache, project);
        if (session == null) return null;
        Lease lease = tryLease(session);
        if (lease == null) throw new IOException("Runtime session already in use");
        if (!new File(project, "main.lua").isFile()) {
            lease.close();
            throw new IOException("Missing published runtime source");
        }
        lease.touch();
        return lease;
    }

    /** Called only for a never-launched or finished session. Never remove a leased tree. */
    static void discard(File cache, File project) {
        try {
            File session = session(cache, project);
            if (session != null) discardSession(session, false);
        } catch (IOException | RuntimeException ignored) {}
    }

    private static void discardSession(File session, boolean staleOnly) throws IOException {
        if (staleOnly && System.currentTimeMillis() - session.lastModified() < HANDOFF_GRACE_MS) return;
        File retired = new File(session.getParentFile(), "retired-" + UUID.randomUUID());
        try (Lease lease = tryLease(session)) {
            if (lease == null) return;
            // A live runtime may have renewed its restart grace immediately
            // before releasing the lock. Recheck age under exclusive ownership.
            if (staleOnly && System.currentTimeMillis() - session.lastModified() < HANDOFF_GRACE_MS) return;
            // Remove the published path atomically before unlinking its lock.
            // A racing runtime cannot open a new lock in the retiring tree.
            if (!session.renameTo(retired)) return;
        }
        FileOps.deleteRecursive(retired);
    }

    /** Reclaim abandoned sessions only on later explicit Play, never a live lease. */
    static void prune(File cache) {
        try {
            File root = root(cache);
            File[] sessions = root.listFiles();
            if (sessions == null) return;
            for (File session : sessions) {
                if (!session.isDirectory() || !session.equals(session.getCanonicalFile())) continue;
                if (session.getName().matches("retired-[0-9a-f-]{36}")) {
                    // A previous cleanup may have been interrupted after retirement.
                    FileOps.deleteRecursive(session);
                    continue;
                }
                if (!sessionName(session.getName())) continue;
                try { discardSession(session, true); }
                catch (IOException | RuntimeException ignored) {}
            }
        } catch (IOException | RuntimeException ignored) {}
    }
}
