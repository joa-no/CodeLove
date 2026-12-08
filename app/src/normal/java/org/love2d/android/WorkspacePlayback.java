// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.Workspace.*;

import android.app.Activity;
import android.content.Intent;
import android.util.Log;
import java.io.File;
import java.io.IOException;

/** Integrated Play and runtime snapshot lifecycle. */
final class WorkspacePlayback {
    private final Workspace host;
    private final Activity activity;
    private File runtimeProject = null; // snapshot temporario usado somente pelo LOVE
    private boolean playing = false;
    private boolean preparingPlayback = false;
    private boolean hostResumed;
    private volatile long runtimePreparationGeneration;

    WorkspacePlayback(Workspace host, Activity activity) {
        this.host = host;
        this.activity = activity;
    }

    boolean isPlaying() { return playing; }
    boolean isPreparing() { return preparingPlayback; }
    void clearPlaying() { playing = false; }
    void onResume() {
        hostResumed = true;
        if (playing) {
            playing = false;
            host.updatePlayButton();
        }
    }
    void onPause() {
        hostResumed = false;
        cancelPendingPlayback();
    }

    void cancelPendingPlayback() {
        if (!preparingPlayback) return;
        runtimePreparationGeneration++;
        preparingPlayback = false;
    }

    private boolean openStandalonePlayback(File project) {
        if (!hostResumed || host.isDisposed() || activity.isFinishing() || activity.isDestroyed()
                || project == null || !project.isDirectory()) return false;
        if (host.editor() != null && host.editor().hasUnsavedTabs()) {
            host.toast(activity.getString(R.string.cl_save_before_play));
            return false;
        }
        Intent intent = new Intent(activity, GameActivity.class);
        intent.putExtra(EXTRA_RUNTIME_ONLY, true);
        intent.putExtra(EXTRA_RUNTIME_PROJECT, project.getAbsolutePath());
        playing = true;
        host.updatePlayButton();
        try {
            activity.startActivity(intent);
            return true;
        } catch (RuntimeException error) {
            playing = false;
            host.updatePlayButton();
            Log.w(TAG, "Cannot start runtime", error);
            host.toast(activity.getString(R.string.cl_locale_export_15));
            return false;
        }
    }

    private void discardUnlaunchedSnapshot(File project) {
        if (project == null) return;
        RUNTIME_QUEUE.execute(() -> RuntimeSnapshotFiles.discard(activity.getCacheDir(), project));
    }

    private void launchStandalonePlayback() {
        if (!hostResumed || preparingPlayback || playing || host.isDisposed() || LoveArchivePlayback.isBusy()) return;
        if (host.project() == null) {
            host.toast(activity.getString(R.string.cl_select_project_hint));
            return;
        }
        if (!host.editorChangesAreSaved(R.string.cl_save_before_play)) return;
        if (host.isNodeMode()) {
            // Synchronize the canvas before asking for its playback preview.
            host.applyLayout();
            if (host.isVerticalEditor()) {
                CodeLoveNotice.show(activity, R.string.cl_node_landscape_required);
                return;
            }
        }
        final boolean requestedNodeMode = host.isNodeMode();
        final EditorRecoveryStore.Target previewTarget;
        final String previewLua;
        final NodeGraph.SourceBinding previewBinding;
        if (host.isNodeMode() && host.editor() != null) host.editor().reconcileExternalTabs();
        final boolean previewMain = host.isNodeMode() && host.editor() != null && host.editor().hasActiveNodeDiagram()
                && host.storage() != null && host.editor().getFile() != null
                && sameFile(host.editor().getFile(), new File(host.project(), "main.lua"));
        if (host.isNodeMode() && host.editor() != null && (host.editor().hasOtherUnsavedNodeGraphs()
                || (!previewMain && host.editor().hasUnsavedNodeGraphs()))) {
            CodeLoveNotice.show(activity, R.string.cl_node_save_before_close);
            return;
        }
        if (host.isNodeMode() && host.editor() != null && host.editor().nodeSourceConflict()) {
            CodeLoveNotice.show(activity, R.string.cl_node_run_conflict);
            return;
        }
        if (previewMain) {
            try {
                previewTarget = host.storage().recoveryTarget(host.editor().getFile());
            } catch (IOException e) {
                Log.w(TAG, "Cannot identify Node preview source", e);
                host.toast(activity.getString(R.string.cl_node_run_main));
                return;
            }
            NodeGraph.Preview preview = host.editor().nodePlaybackPreview(previewTarget);
            if (preview == null) {
                CodeLoveNotice.show(activity, R.string.cl_node_run_main);
                return;
            }
            if (preview.invalidDeltaScope) {
                CodeLoveNotice.show(activity, R.string.cl_node_delta_scope);
                return;
            }
            if (preview.tooLarge) {
                CodeLoveNotice.show(activity, R.string.cl_node_code_too_large);
                return;
            }
            if (preview.code.isEmpty()) {
                host.toast(activity.getString(R.string.cl_node_run_event));
                return;
            }
            if (!preview.isRunnable()) {
                host.toast(activity.getString(R.string.cl_node_run_unconnected));
                return;
            }
            previewBinding = host.editor().nodePlaybackBinding();
            if (previewBinding == null) {
                CodeLoveNotice.show(activity, R.string.cl_node_run_conflict);
                return;
            }
            previewLua = preview.code;
        } else {
            previewTarget = null;
            previewLua = null;
            previewBinding = null;
        }
        if (host.storage() != null) {
            final DirectSafStorage storage = host.storage();
            final File selected = host.project();
            preparingPlayback = true;
            // A Play request supersedes queued background warmups.
            final long generation = ++runtimePreparationGeneration;
            RUNTIME_QUEUE.execute(() -> {
                File prepared = null;
                try {
                    if (generation == runtimePreparationGeneration)
                        prepared = prepareRuntimeSnapshot(storage, true, previewTarget, previewLua, previewBinding, generation);
                } finally {
                    final File ready = prepared;
                    activity.runOnUiThread(() -> {
                        if (generation != runtimePreparationGeneration) {
                            discardUnlaunchedSnapshot(ready);
                            return;
                        }
                        preparingPlayback = false;
                        if (ready == null || host.isDisposed() || !hostResumed || !host.isCurrent()
                            || storage != host.storage() || host.project() == null
                            || !sameFile(host.project(), selected)
                            || host.isNodeMode() != requestedNodeMode || LoveArchivePlayback.isBusy()) {
                            discardUnlaunchedSnapshot(ready);
                            return;
                        }
                        if (requestedNodeMode && host.editor() != null) {
                            if (host.editor().hasOtherUnsavedNodeGraphs() || host.editor().nodeSourceConflict()) {
                                discardUnlaunchedSnapshot(ready);
                                return;
                            }
                            if (previewTarget == null) {
                                if (host.editor().hasUnsavedNodeGraphs()) {
                                    discardUnlaunchedSnapshot(ready);
                                    return;
                                }
                            } else {
                                NodeGraph.Preview latest = host.editor().nodePlaybackPreview(previewTarget);
                                NodeGraph.SourceBinding binding = host.editor().nodePlaybackBinding();
                                if (latest == null || !latest.isRunnable() || !previewLua.equals(latest.code)
                                        || binding == null || !previewBinding.matchesSource(binding.source)
                                        || !previewBinding.matchesMetadata(binding.metadata)) {
                                    discardUnlaunchedSnapshot(ready);
                                    return;
                                }
                            }
                        }
                        if (!openStandalonePlayback(ready)) discardUnlaunchedSnapshot(ready);
                    });
                }
            });
        } else {
            openStandalonePlayback(host.project());
        }
    }

    void togglePlayback() {
        launchStandalonePlayback();
    }


    private static final java.util.concurrent.ExecutorService RUNTIME_QUEUE =
        java.util.concurrent.Executors.newSingleThreadExecutor();

    void queueRuntimePreparation() {
        final DirectSafStorage storage = host.storage();
        if (storage == null || host.isDisposed() || preparingPlayback || playing || host.files.isBatchInProgress()) return;
        final long generation = ++runtimePreparationGeneration;
        RUNTIME_QUEUE.execute(() -> {
            if (generation == runtimePreparationGeneration)
                prepareRuntimeSnapshot(storage, false, null, null, null, generation);
        });
    }

    private File prepareRuntimeSnapshot(DirectSafStorage storage, boolean announceFailure,
            EditorRecoveryStore.Target previewTarget, String previewLua, NodeGraph.SourceBinding previewBinding,
            long generation) {
        if (host.isDisposed() || !host.isCurrent() || storage != host.storage()
                || generation != runtimePreparationGeneration) return null;
        File storageRoot = storage.getRoot();
        File storageKey = storageRoot == null ? null : storageRoot.getParentFile();
        String runtimeKey = storageKey == null ? "project" : storageKey.getName();
        File destination = new File(new File(activity.getCacheDir(), "codelove-runtime"),
            runtimeKey);
        try {
            storage.createRuntimeSnapshot(destination, previewTarget, previewLua, previewBinding);
            if (runtimeProject != null && !sameFile(runtimeProject, destination)) {
                storage.deleteLocalSnapshot(runtimeProject);
            }
            runtimeProject = destination;
            if (!announceFailure) return destination;
            if (host.isDisposed() || !host.isCurrent() || storage != host.storage()
                    || generation != runtimePreparationGeneration) return null;
            // The editor owns only the mutable preparation directory. A running
            // game owns a separate, immutable-to-the-editor published snapshot.
            RuntimeSnapshotFiles.prune(activity.getCacheDir());
            File published = RuntimeSnapshotFiles.publish(activity.getCacheDir(), destination);
            runtimeProject = null;
            return published;
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Falha ao preparar o projeto para execucao", e);
            if (announceFailure) {
                activity.runOnUiThread(() -> {
                    if (!host.isDisposed() && hostResumed && host.isCurrent() && storage == host.storage()
                            && generation == runtimePreparationGeneration) {
                        if (e instanceof DirectSafStorage.InterruptedSaveException) {
                            DirectSafStorage.InterruptedSaveException interrupted =
                                    (DirectSafStorage.InterruptedSaveException) e;
                            CodeLoveModal.message(activity,
                                    activity.getString(R.string.cl_recovery_pending_save),
                                    activity.getString(R.string.cl_recovery_blocked_use, interrupted.record.target.path),
                                    activity.getString(android.R.string.ok));
                        } else if (e instanceof DirectSafStorage.NodePreviewConflictException) {
                            host.editor().reconcileExternalTabs();
                            CodeLoveNotice.show(activity, R.string.cl_node_run_conflict);
                        } else {
                            host.toast(activity.getString(R.string.cl_locale_export_15));
                        }
                    }
                });
            }
            return null;
        }
    }

    void deleteRuntimeProject() {
        final DirectSafStorage storage = host.storage();
        RUNTIME_QUEUE.execute(() -> {
            if (runtimeProject != null) {
                if (storage != null) storage.deleteLocalSnapshot(runtimeProject);
                else FileOps.deleteRecursive(runtimeProject);
                runtimeProject = null;
            }
            File fallback = new File(activity.getCacheDir(), "codelove-runtime");
            if (fallback.isDirectory()) {
                File[] children = fallback.listFiles();
                if (children != null) {
                    for (File child : children) FileOps.deleteRecursive(child);
                }
            }
        });
    }
}
