// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

public final class EditorRecoveryStoreCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void awaitDraftQueue(EditorRecoveryStore store) throws Exception {
        java.util.concurrent.CountDownLatch finished = new java.util.concurrent.CountDownLatch(1);
        EditorRecoveryStore.Target marker = new EditorRecoveryStore.Target("queue-test", "marker", "marker.lua");
        // Invalid UTF-16 causes a deterministic failure on the same single worker,
        // providing a barrier without sleeps or production test hooks.
        store.queueDraft(marker, "original", String.valueOf((char) 0xD800), finished::countDown);
        require(finished.await(10, java.util.concurrent.TimeUnit.SECONDS), "Draft worker did not finish");
    }

    private static void checkQueuedDrafts(EditorRecoveryStore store, EditorRecoveryStore.Target target) throws Exception {
        Runnable unexpected = () -> { throw new AssertionError("Unexpected draft failure"); };
        synchronized (EditorRecoveryStore.class) {
            for (int i = 0; i < 100; i++) store.queueDraft(target, "base", "revision-" + i, unexpected);
        }
        awaitDraftQueue(store);
        require(Arrays.equals(store.load(EditorRecoveryStore.DRAFT, target).after,
                EditorTextCodec.encode("revision-99")), "Latest queued revision must win");
        synchronized (EditorRecoveryStore.class) {
            store.queueDraft(target, "base", "obsolete", unexpected);
            store.checkpointDraft(target, "base", "checkpoint");
        }
        awaitDraftQueue(store);
        require(Arrays.equals(store.load(EditorRecoveryStore.DRAFT, target).after,
                EditorTextCodec.encode("checkpoint")), "Queued revision replaced checkpoint");
        synchronized (EditorRecoveryStore.class) {
            store.queueDraft(target, "base", "discarded", unexpected);
            store.clearDraft(target);
        }
        awaitDraftQueue(store);
        require(!store.hasRecord(EditorRecoveryStore.DRAFT, target), "Discarded draft reappeared");

        EditorRecoveryStore.Target moved = new EditorRecoveryStore.Target(
                target.project, target.document, "sub/renamed.lua");
        synchronized (EditorRecoveryStore.class) {
            store.queueDraft(target, "base", "stale", unexpected);
            store.checkpointDraft(moved, "base", "unsaved");
        }
        awaitDraftQueue(store);
        EditorRecoveryStore.Record record = store.load(EditorRecoveryStore.DRAFT, moved);
        require(moved.path.equals(record.target.path) && Arrays.equals(record.after, EditorTextCodec.encode("unsaved")),
                "A stale checkpoint replaced the moved draft");
        store.clearDraft(moved);
        require(!store.hasRecord(EditorRecoveryStore.DRAFT, target), "Old path retained a second draft");
    }

    public static void main(String[] args) throws Exception {
        File directory = Files.createTempDirectory("codelove-recovery-test").toFile();
        try {
            EditorRecoveryStore store = new EditorRecoveryStore(directory);
            EditorRecoveryStore.Target target = new EditorRecoveryStore.Target("tree-A", "doc-1", "main.lua");
            EditorRecoveryStore.Target moved = new EditorRecoveryStore.Target("tree-A", "doc-1", "src/main.lua");
            EditorRecoveryStore.Target other = new EditorRecoveryStore.Target("tree-A", "doc-2", "main.lua");
            checkQueuedDrafts(store, target);
            store.checkpointDraft(target, "original", "rascunho ç");
            EditorRecoveryStore restarted = new EditorRecoveryStore(directory);
            EditorRecoveryStore.Record draft = restarted.load(EditorRecoveryStore.DRAFT, moved);
            require(draft != null && Arrays.equals(draft.after, EditorTextCodec.encode("rascunho ç")), "Draft did not survive restart");
            require(restarted.load(EditorRecoveryStore.DRAFT, other) == null, "Draft crossed document identity");
            byte[] before = EditorTextCodec.encode("original"), after = EditorTextCodec.encode("edited");
            restarted.write(EditorRecoveryStore.SAVE, new EditorRecoveryStore.Record(target, before, after));
            EditorRecoveryStore.Record journal = new EditorRecoveryStore(directory).load(EditorRecoveryStore.SAVE, target);
            require(Arrays.equals(journal.before, before), "Original was not durable");
            require(journal.matchesSavedContents(before), "Untouched original should not block use");
            require(journal.matchesSavedContents(after), "Completed save should not block use");
            require(!journal.matchesSavedContents(EditorTextCodec.encode("edi")), "Partial save must block use");
            require(!journal.matchesSavedContents(new byte[0]), "Truncated save must block use");
            require(!journal.matchesSavedContents(EditorTextCodec.encode("external edit")), "Unrecognized bytes must require review");
            require(new EditorRecoveryStore(directory).hasRecord(EditorRecoveryStore.SAVE, target),
                    "Checking saved contents must not remove recovery data");
            require(restarted.pendingPaths("tree-A").size() == 1, "Recovery path not deduplicated");
            require(restarted.pendingPaths("tree-B").isEmpty(), "Recovery crossed project identity");
            require(restarted.hasRecord(EditorRecoveryStore.SAVE, target), "Save journal not listed");
            require(restarted.pendingTargets("tree-A").size() == 1, "Document records must be grouped");
            restarted.checkpointDraft(moved, "original", "moved draft");
            require(restarted.pendingTargets("tree-A").get(0).path.equals("src/main.lua"), "Prefer latest draft path");
            restarted.checkpointDraft(target, "original", "new draft");
            require(Arrays.equals(restarted.load(EditorRecoveryStore.DRAFT, target).after, EditorTextCodec.encode("new draft")), "Checkpoint replacement failed");
            try {
                restarted.write(EditorRecoveryStore.SAVE,
                        new EditorRecoveryStore.Record(target, before, new byte[EditorRecoveryStore.MAX_BYTES + 1]));
                throw new AssertionError("Oversized record accepted");
            } catch (IOException expected) {}
            require(Arrays.equals(restarted.load(EditorRecoveryStore.SAVE, target).after, after), "Failed write replaced protected data");
            restarted.delete(EditorRecoveryStore.SAVE, target);
            require(restarted.load(EditorRecoveryStore.DRAFT, target) != null, "Journal cleanup deleted draft");
            restarted.clearDraft(target);
            require(restarted.pendingPaths("tree-A").isEmpty(), "Recovery cleanup failed");
            EditorRecoveryStore.Target companion = new EditorRecoveryStore.Target("tree-A", "doc-node", ".codelove/main.lua.node");
            byte[] oldGraph = EditorTextCodec.encode("old graph"), newGraph = EditorTextCodec.encode("new graph");
            restarted.write(EditorRecoveryStore.NODE_SAVE,
                    new EditorRecoveryStore.Record(target, before, after, companion, oldGraph, newGraph));
            EditorRecoveryStore.Record pair = new EditorRecoveryStore(directory).load(EditorRecoveryStore.NODE_SAVE, target);
            require(pair.companion.sameDocument(companion), "Companion identity not persisted");
            require(Arrays.equals(pair.before, before) && Arrays.equals(pair.after, after)
                    && Arrays.equals(pair.companionBefore, oldGraph) && Arrays.equals(pair.companionAfter, newGraph),
                    "Pair versions not persisted");
            require(pair.matchesSavedContents(before) && pair.matchesCompanionContents(newGraph),
                    "Mixed known versions must remain recoverable");
            require(!pair.matchesCompanionContents(new byte[0]), "Unknown companion accepted");
            require(pair.matchesIntendedPair(after, newGraph)
                    && !pair.matchesIntendedPair(before, newGraph)
                    && !pair.matchesIntendedPair(after, oldGraph), "Retry requires the exact intended pair");
            require(restarted.pendingTargets("tree-A").size() == 1, "Pair not listed");
            restarted.write(EditorRecoveryStore.DRAFT, new EditorRecoveryStore.Record(companion, oldGraph, newGraph));
            require(restarted.pendingTargets("tree-A").size() == 2
                    && restarted.pendingNodeTargets("tree-A").size() == 1, "Only paired journals in targeted scan");
            require(restarted.isPendingNodeCompanion(companion)
                    && !restarted.isPendingNodeCompanion(target), "Protect companion drafts");
            restarted.clearDraft(companion);
            require(restarted.load(EditorRecoveryStore.NODE_SAVE, other) == null, "Pair crossed document identity");
            restarted.write(EditorRecoveryStore.SAVE, new EditorRecoveryStore.Record(companion, oldGraph, newGraph));
            restarted.write(EditorRecoveryStore.DRAFT, new EditorRecoveryStore.Record(companion, newGraph, oldGraph));
            restarted.checkpointDraft(target, "original", "independent draft");
            EditorRecoveryStore.Record changed = new EditorRecoveryStore.Record(target, before,
                    EditorTextCodec.encode("newer source"), companion, oldGraph, newGraph);
            restarted.write(EditorRecoveryStore.NODE_SAVE, changed);
            try {
                restarted.discardNodeSave(pair);
                throw new AssertionError("Stale discard confirmation accepted");
            } catch (IOException expected) {}
            require(restarted.hasRecord(EditorRecoveryStore.SAVE, companion)
                    && restarted.hasRecord(EditorRecoveryStore.NODE_SAVE, target), "Stale decision removed records");
            restarted.discardNodeSave(changed);
            require(!restarted.hasRecord(EditorRecoveryStore.SAVE, companion)
                    && !restarted.hasRecord(EditorRecoveryStore.DRAFT, companion)
                    && !restarted.isPendingNodeCompanion(companion), "Pair transitions not cleared");
            require(Arrays.equals(restarted.load(EditorRecoveryStore.DRAFT, target).after,
                    EditorTextCodec.encode("independent draft")), "Independent draft removed");
            restarted.clearDraft(target);
            require(restarted.pendingPaths("tree-A").isEmpty(), "Pair cleanup failed");
            // Same project path following a mount identity change, never an in-place rebind.
            String oldLocal = "local:file:///storage/emulated/0/Projects/game#1:22";
            String newLocal = "local:file:///storage/emulated/0/Projects/game#4:77";
            EditorRecoveryStore.Target oldMount = new EditorRecoveryStore.Target(oldLocal, "1:23", "main.lua");
            EditorRecoveryStore.Target newMount = new EditorRecoveryStore.Target(newLocal, "1:23", "main.lua");
            EditorRecoveryStore.Target different = new EditorRecoveryStore.Target(
                    "local:file:///storage/emulated/0/Projects/game-other#1:22", "1:23", "main.lua");
            EditorRecoveryStore.Target oldMetadata = new EditorRecoveryStore.Target(
                    oldLocal, "1:24", ".codelove/main.lua.node");
            restarted.write(EditorRecoveryStore.DRAFT, new EditorRecoveryStore.Record(oldMount, before, after));
            restarted.write(EditorRecoveryStore.DRAFT, new EditorRecoveryStore.Record(newMount, before, new byte[]{1}));
            restarted.write(EditorRecoveryStore.DRAFT, new EditorRecoveryStore.Record(different, before, after));
            require(restarted.pendingTargets(newLocal).size() == 1, "Strict scope changed");
            require(restarted.pendingTargets(newLocal, true).size() == 2, "Both mounts must be visible");
            require(!oldMount.sameDocument(newMount), "Mount history must not authorize a write");
            require(Arrays.equals(restarted.load(EditorRecoveryStore.DRAFT, newMount).after, new byte[]{1}),
                    "Old mount must not replace a current draft");
            EditorRecoveryStore.Record historicalPair = new EditorRecoveryStore.Record(
                    oldMount, before, after, oldMetadata, oldGraph, newGraph);
            restarted.write(EditorRecoveryStore.NODE_SAVE, historicalPair);
            require(restarted.pendingNodeTargets(newLocal, true).size() == 1,
                    "Detached pair must remain visible and block use until reviewed");
            require(restarted.pendingNodeTargets(newLocal).isEmpty(), "Detached pair must not load as current");
            restarted.discardDetachedRecord(EditorRecoveryStore.NODE_SAVE, historicalPair);
            require(restarted.pendingNodeTargets(newLocal, true).isEmpty(), "Reviewed pair was not discarded");
            require(restarted.hasRecord(EditorRecoveryStore.DRAFT, newMount), "Discard crossed mount identity");
            EditorRecoveryStore.Record oldSave = new EditorRecoveryStore.Record(oldMount, before, after);
            restarted.write(EditorRecoveryStore.SAVE, oldSave);
            restarted.write(EditorRecoveryStore.SAVE, new EditorRecoveryStore.Record(oldMount, before, oldGraph));
            try {
                restarted.discardDetachedRecord(EditorRecoveryStore.SAVE, oldSave);
                throw new AssertionError("Stale detached record discard accepted");
            } catch (IOException expected) {}
            require(restarted.hasRecord(EditorRecoveryStore.SAVE, oldMount), "Stale decision discarded data");
            restarted.discardDetachedRecord(EditorRecoveryStore.SAVE,
                    restarted.load(EditorRecoveryStore.SAVE, oldMount));
            require(!restarted.hasRecord(EditorRecoveryStore.SAVE, oldMount), "Reviewed save was not discarded");
            require(restarted.pendingTargets(different.project, true).size() == 1,
                    "A different folder with a common prefix must not be included");
        } finally {
            File[] entries = directory.listFiles();
            if (entries != null) for (File f : entries) f.delete();
            directory.delete();
        }
        System.out.println("Persistent recovery record checks passed");
    }
}
