// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.Workspace.*;

import android.Manifest;
import android.app.Activity;
import android.os.Build;
import android.provider.Settings;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;
import android.view.View;
import android.widget.RelativeLayout;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Local project selection/restoration, SAF import and verified export entry points. */
final class WorkspaceProjects {
    private final Workspace host;
    private final Activity activity;
    private final RelativeLayout root;
    static final int REQUEST_STORAGE_SETTINGS = 4210;
    static final int REQUEST_STORAGE_LEGACY = 4211;
    static final int REQUEST_LEGACY_RECOVERY_TREE = 4212;
    static final int REQUEST_IMPORT_LOVE_FILE = 4190;
    static final int REQUEST_IMPORT_LOVE_DESTINATION = 4191;
    private Uri pendingLoveImport;
    private String pendingLoveName;
    private boolean importingLove;
    private boolean checkingExportProject;

    WorkspaceProjects(Workspace host, Activity activity, RelativeLayout root) {
        this.host = host;
        this.activity = activity;
        this.root = root;
    }

    boolean isImporting() { return importingLove; }
    boolean isCheckingExport() { return checkingExportProject; }

    void importPreviouslyRegisteredProjects() {
        LocalProjectManager.Selection local = LocalProjectManager.saved(activity);
        if (local != null) {
            try {
                ProjectStorage storage = LocalProjectManager.restore(activity, local);
                storage.list(storage.getRoot());
                attachRestoredProject(storage);
                ProjectStorage legacy = legacyProject();
                if (legacy != null && !hasLegacyRecovery(legacy))
                    SafProjectManager.clearRegistration(activity);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Cannot restore local project", e);
                host.showProjectNotice(activity.getString(R.string.cl_local_access_lost));
            }
            return;
        }
        // Legacy SAF selections remain available until the user selects a local
        // folder. No URI-to-path guess or unattended recovery migration.
        List<SafProjectManager.RegisteredProject> projects =
            SafProjectManager.getRegisteredProjects(activity);
        if (projects.isEmpty()) return;

        // O projeto registrado e aberto diretamente pelo SAF. Nenhum arquivo e
        // copiado para gamesDir. Se houver varios, o ultimo selecionado pelo
        // usuario pode ser aberto novamente pelo seletor sem duplicacao local.
        SafProjectManager.RegisteredProject project = projects.get(0);
        final ProjectStorage storage;
        try {
            if (!SafProjectManager.hasPersistedReadWritePermission(activity, project.treeUri)) {
                throw new IOException("Saved project grant is unavailable");
            }
            storage = new ProjectStorage(
                activity, project.treeUri, project.documentId, project.displayName);
            // A persisted URI grant is not proof that the directory still exists.
            // Validate before attaching storage to the editor or preparing the runtime.
            storage.list(storage.getRoot());
        } catch (IOException | IllegalArgumentException | SecurityException | IllegalStateException e) {
            Log.w(TAG, "Cannot restore saved SAF project", e);
            // Do not erase the registration: a temporarily unavailable provider may
            // return. Selecting another project replaces it through the normal flow.
            host.showProjectNotice(activity.getString(R.string.cl_access_lost));
            return;
        }
        attachRestoredProject(storage);
    }

    private void attachRestoredProject(ProjectStorage storage) {
        host.setProjectStorage(storage);
        host.setProjectFile(storage.getRoot());
        host.files.expand(host.project());
        host.projectTitle().setText(storage.getDisplayName());
        host.placeholder().setVisibility(View.GONE);
        if (host.editor() != null) host.editor().setStorage(storage);
        // O painel foi criado antes de recuperar o projeto salvo.
        // Reativa e atualiza o Play assim que o projeto SAF e restaurado.
        host.updatePlayButton();
        host.files.renderTree();
        host.playback.queueRuntimePreparation();
    }

    void showAddMenu(View anchor) {
        if (importingLove || host.files.isBatchInProgress()) return;
        if (host.project() == null || host.storage() == null) {
            List<String> labels = new ArrayList<>(Arrays.asList(
                    activity.getString(R.string.cl_select_main_folder),
                    activity.getString(R.string.cl_love_import)));
            List<Runnable> actions = new ArrayList<>(Arrays.asList(this::addExistingProject, this::chooseLoveImport));
            List<Integer> icons = new ArrayList<>(Arrays.asList(WorkspaceIconView.FOLDER, WorkspaceIconView.ANDROID));
            addLegacyAction(labels, actions, icons);
            host.overlay().showMenu(anchor, labels, actions, icons);
            return;
        }

        // O botao global cria na raiz; o menu de contexto cria dentro de uma pasta.
        final File folder = host.project();

        List<String> labels = new ArrayList<String>();
        List<Runnable> actions = new ArrayList<Runnable>();
        List<Integer> icons = new ArrayList<>();
        labels.add(activity.getString(R.string.cl_add_file_in, folder.getName()));
        icons.add(WorkspaceIconView.CODE);
        actions.add(() -> host.files.newFile(folder));
        labels.add(activity.getString(R.string.cl_add_folder_in, folder.getName()));
        icons.add(WorkspaceIconView.FOLDER);
        actions.add(() -> host.files.newFolder(folder));
        labels.add(activity.getString(R.string.cl_change_main_folder));
        icons.add(WorkspaceIconView.RELOAD);
        actions.add(this::addExistingProject);
        labels.add(activity.getString(R.string.cl_love_import));
        icons.add(WorkspaceIconView.ANDROID);
        actions.add(this::chooseLoveImport);
        final ProjectStorage storage = host.storage();
        if (host.editor().hasPendingRecovery(storage)) {
            labels.add(activity.getString(R.string.cl_recovery_title));
            icons.add(WorkspaceIconView.UNDO);
            actions.add(() -> {
                if (!host.isDisposed() && host.storage() == storage) host.editor().showRecoveryNotice(storage);
            });
        }
        addLegacyAction(labels, actions, icons);
        host.overlay().showMenu(anchor, labels, actions, icons);
    }

    /** Opens export from the Android button beside Settings. */
    void showExportDialog() {
            final File project = host.project();
            final ProjectStorage storage = host.storage();
            if (host.isNodeMode() || host.isDisposed() || checkingExportProject) return;
            if (project == null || storage == null) {
                host.toast(activity.getString(R.string.cl_export_project_required));
                return;
            }
            // A SAF folder can be selected without being a valid LÖVE project.
            // Check its actual root, not the virtual File or the active editor tab.
            checkingExportProject = true;
            new Thread(() -> {
                int error = 0;
                try {
                    boolean hasMain = false;
                    for (ProjectStorage.Entry entry : storage.list(storage.getRoot())) {
                        if (!entry.directory && "main.lua".equals(entry.name)) {
                            hasMain = true;
                            break;
                        }
                    }
                    if (!hasMain) error = R.string.cl_export_project_required;
                } catch (IOException | RuntimeException ex) {
                    Log.w(TAG, "Cannot verify export project", ex);
                    error = R.string.cl_export_project_unreadable;
                }
                final int result = error;
                activity.runOnUiThread(() -> {
                    checkingExportProject = false;
                    if (host.isNodeMode() || host.isDisposed() || !host.isCurrent() || activity.isFinishing()
                            || activity.isDestroyed()) return;
                    if (host.storage() != storage || host.project() == null
                            || !sameFile(host.project(), project)) return;
                    if (result != 0) {
                        host.toast(activity.getString(result));
                        return;
                    }
                    openVerifiedExportDialog(project, storage);
                });
            }, "CodeLove-ExportPreflight").start();
    }

    private void openVerifiedExportDialog(File project, ProjectStorage storage) {
            if (host.isNodeMode()) return;
            GameExportDialog.show(activity, project.getAbsolutePath(),
                projectDisplayName(project), storage, (name, includeExportArtifacts) -> {
                    if (host.isNodeMode() || host.isDisposed() || host.storage() != storage || host.project() == null
                            || !sameFile(host.project(), project)) {
                        host.toast(activity.getString(R.string.cl_export_love_project_changed));
                        return;
                    }
                    if (host.editor() != null && host.editor().hasUnsavedTabs()) {
                        host.toast(activity.getString(R.string.cl_export_love_save_first));
                        return;
                    }
                    GameExportPackage.prepare(activity, storage, name, includeExportArtifacts);
                }, (name, packageName, version, code, iconUri, architecture, orientation, permissions, bundle, includeExportArtifacts) -> {
                    if (host.isNodeMode() || host.isDisposed() || host.storage() != storage || host.project() == null
                            || !sameFile(host.project(), project)) {
                        host.toast(activity.getString(R.string.cl_export_love_project_changed));
                        return;
                    }
                    if (host.editor() != null && host.editor().hasUnsavedTabs()) {
                        host.toast(activity.getString(R.string.cl_export_love_save_first));
                        return;
                    }
                    if (BuildConfig.FLAVOR.startsWith("embed")) return;
                    try {
                        Class<?> type = Class.forName("org.love2d.android.GameExportApk");
                        java.lang.reflect.Method method = type.getDeclaredMethod(
                            "prepare", Activity.class, ProjectStorage.class,
                            String.class, String.class, String.class, int.class, Uri.class, String.class,
                            int.class, int.class, boolean.class, boolean.class);
                        method.setAccessible(true);
                        method.invoke(null, activity, storage, name, packageName,
                            version, code, iconUri, architecture, orientation, permissions, bundle, includeExportArtifacts);
                    } catch (ReflectiveOperationException e) {
                        Log.e(TAG, "Offline Android export handler unavailable", e);
                        CodeLoveNotice.error(activity, R.string.cl_locale_export_13);
                    }
                });
    }

    private void chooseLoveImport() {
        if (host.isDisposed() || importingLove || host.playback.isPreparing() || host.playback.isPlaying() || LoveArchivePlayback.isBusy()) return;
        if (!host.editorChangesAreSaved(R.string.cl_save_before_play)) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        // Many providers report .love as a generic ZIP or binary document.
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivityForResult(intent, REQUEST_IMPORT_LOVE_FILE);
        } catch (RuntimeException e) {
            CodeLoveNotice.error(activity, R.string.cl_love_import_failed);
        }
    }

    void chooseLoveDestination(Uri source, String filename) {
        if (host.isDisposed() || importingLove || host.playback.isPreparing() || host.playback.isPlaying() || LoveArchivePlayback.isBusy()) return;
        if (!host.editorChangesAreSaved(R.string.cl_save_before_play)) return;
        String name = LoveProjectImport.projectName(filename);
        if (name == null) {
            host.toast(activity.getString(R.string.cl_love_import_invalid_name));
            return;
        }
        CodeLoveModal.confirm(activity, activity.getString(R.string.cl_love_import),
            activity.getString(R.string.cl_love_import_destination, name),
            activity.getString(R.string.cl_love_import_choose), () -> {
                pendingLoveImport = source;
                pendingLoveName = name;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                try {
                    activity.startActivityForResult(intent, REQUEST_IMPORT_LOVE_DESTINATION);
                } catch (RuntimeException e) {
                    pendingLoveImport = null;
                    pendingLoveName = null;
                    CodeLoveNotice.error(activity, R.string.cl_choose_folder_failure);
                }
            }, () -> {});
    }

    void handleLoveImportResult(int request, int result, Intent data) {
        if (request == REQUEST_IMPORT_LOVE_FILE) {
            if (result != Activity.RESULT_OK || data == null || data.getData() == null) return;
            Uri source = data.getData();
            chooseLoveDestination(source, LoveArchivePlayback.displayName(activity, source));
            return;
        }
        Uri source = pendingLoveImport;
        String name = pendingLoveName;
        pendingLoveImport = null;
        pendingLoveName = null;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        if (source == null || name == null || importingLove) {
            CodeLoveNotice.error(activity, R.string.cl_love_import_failed);
            return;
        }
        if (!host.editorChangesAreSaved(R.string.cl_save_before_play)) return;
        Uri treeUri = data.getData();
        int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        SafProjectManager.ProjectSelection selection = SafProjectManager.inspectProject(activity, treeUri);
        if (!selection.isValid()) {
            host.showProjectNotice(selection.error);
            return;
        }
        int required = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        if (flags != required && !SafProjectManager.hasPersistedReadWritePermission(activity, treeUri)) {
            host.toast(activity.getString(R.string.cl_saf_permission));
            return;
        }
        importingLove = true;
        android.app.Dialog progress = CodeLoveModal.progress(activity,
            activity.getString(R.string.cl_love_import), activity.getString(R.string.cl_love_import_working));
        new Thread(() -> {
            LoveProjectImport.Result imported = LoveProjectImport.extract(
                activity, source, treeUri, selection.documentId, selection.displayName, name);
            activity.runOnUiThread(() -> {
                importingLove = false;
                if (host.isDisposed() || !host.isCurrent() || activity.isFinishing() || activity.isDestroyed()) return;
                progress.dismiss();
                if (imported.error != 0) {
                    CodeLoveModal.message(activity, activity.getString(R.string.cl_love_import),
                        activity.getString(imported.error), activity.getString(android.R.string.ok));
                    return;
                }
                // Never discard unsaved editor text or switch before extraction succeeds.
                if (!host.editorChangesAreSaved(R.string.cl_save_before_play)) {
                    CodeLoveNotice.success(activity, R.string.cl_love_import_saved_only);
                    return;
                }
                File folder = LocalStorageAccess.importedFolder(activity, treeUri, imported.documentId);
                if (folder == null || !folder.getName().equals(imported.name) || !finishLocalSelection(folder, null, false)) {
                    CodeLoveNotice.success(activity, R.string.cl_love_import_saved_only);
                    return;
                }
                CodeLoveNotice.success(activity, R.string.cl_love_import_done);
            });
        }, "CodeLove-love-import").start();
    }

    void addExistingProject() {
        if (host.isDisposed() || importingLove || host.files.isBatchInProgress()
                || host.playback.isPreparing() || host.playback.isPlaying() || LoveArchivePlayback.isBusy()) return;
        if (LocalStorageAccess.hasPermission(activity)) {
            openLocalPicker();
            return;
        }
        CodeLoveModal.confirm(activity, activity.getString(R.string.cl_storage_permission_title),
                activity.getString(R.string.cl_storage_permission_detail),
                activity.getString(R.string.cl_storage_permission_action), this::requestLocalPermission, () -> {});
    }

    private void requestLocalPermission() {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    activity.startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:" + activity.getPackageName())), REQUEST_STORAGE_SETTINGS);
                } catch (android.content.ActivityNotFoundException unavailable) {
                    activity.startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                            REQUEST_STORAGE_SETTINGS);
                }
            } else {
                activity.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQUEST_STORAGE_LEGACY);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Cannot request storage access", e);
            CodeLoveNotice.error(activity, R.string.cl_storage_permission_denied);
        }
    }

    void storagePermissionResult() {
        if (host.isDisposed() || !host.isCurrent() || activity.isFinishing() || activity.isDestroyed()) return;
        if (LocalStorageAccess.hasPermission(activity)) openLocalPicker();
        else CodeLoveNotice.show(activity, R.string.cl_storage_permission_denied);
    }

    private void openLocalPicker() {
        if (host.isDisposed() || !host.isCurrent() || activity.isFinishing() || activity.isDestroyed()
                || !LocalStorageAccess.hasPermission(activity)) return;
        LocalProjectManager.Selection saved = LocalProjectManager.saved(activity);
        File initial = host.storage() != null && host.storage().isLocal() ? host.storage().getRoot()
                : saved == null ? null : saved.folder;
        LocalFolderPicker.show(activity, initial, folder -> finishLocalSelection(folder, null, true));
    }

    /** A listing failure is not proof of deletion: the provider may recover. */
    private boolean canListProject(ProjectStorage storage) {
        try {
            storage.list(storage.getRoot());
            return true;
        } catch (IOException | IllegalArgumentException | SecurityException | IllegalStateException e) {
            Log.w(TAG, "Cannot list project", e);
            return false;
        }
    }

    private ProjectStorage legacyProject() {
        List<SafProjectManager.RegisteredProject> registered = SafProjectManager.getRegisteredProjects(activity);
        if (registered.isEmpty()) return null;
        SafProjectManager.RegisteredProject old = registered.get(0);
        ProjectStorage current = host.storage();
        String identity = old.treeUri.toString() + "#" + old.documentId;
        if (current != null && !current.isLocal() && identity.equals(current.recoveryProject())) return current;
        return new ProjectStorage(activity, old.treeUri, old.documentId, old.displayName);
    }

    private boolean hasLegacyRecovery(ProjectStorage legacy) {
        if (legacy == null) return false;
        try {
            EditorRecoveryStore recovery = new EditorRecoveryStore(
                    new File(activity.getNoBackupFilesDir(), EditorRecoveryStore.DIRECTORY));
            return !recovery.pendingTargets(legacy.recoveryProject()).isEmpty();
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot verify legacy recovery", error);
            return true; // Keep the registration when its recovery status is unknown.
        }
    }

    private void addLegacyAction(List<String> labels, List<Runnable> actions, List<Integer> icons) {
        ProjectStorage legacy = legacyProject();
        if (legacy == null || host.storage() == legacy || !hasLegacyRecovery(legacy)) return;
        labels.add(activity.getString(R.string.cl_storage_legacy_recovery));
        icons.add(WorkspaceIconView.UNDO);
        actions.add(() -> openLegacyRecovery(legacy, true));
    }

    private void openLegacyRecovery(ProjectStorage legacy, boolean offerGrant) {
        if (legacy == null || host.isDisposed() || !host.isCurrent() || host.files.isBatchInProgress()
                || host.playback.isPreparing() || host.playback.isPlaying()) return;
        if (!host.editor().closeAllTabs()) return;
        if (!canListProject(legacy)) {
            if (offerGrant) {
                // This picker is a recovery-only exception for a previously stored
                // SAF tree: it cannot register a new workspace.
                CodeLoveModal.confirm(activity, activity.getString(R.string.cl_storage_legacy_recovery),
                        activity.getString(R.string.cl_storage_legacy_reauthorize),
                        activity.getString(R.string.cl_storage_permission_action),
                        () -> requestLegacyRecoveryGrant(), () -> {});
            } else host.showProjectNotice(activity.getString(R.string.cl_access_lost));
            return;
        }
        // Temporary recovery session only: the newly registered local folder
        // remains the normal startup selection.
        selectDirectProject(legacy);
        host.dismissProjectNotice();
    }

    private void requestLegacyRecoveryGrant() {
        List<SafProjectManager.RegisteredProject> old = SafProjectManager.getRegisteredProjects(activity);
        if (old.isEmpty()) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, old.get(0).treeUri);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            activity.startActivityForResult(intent, REQUEST_LEGACY_RECOVERY_TREE);
        } catch (RuntimeException e) {
            CodeLoveNotice.error(activity, R.string.cl_choose_folder_failure);
        }
    }

    void handleLegacyRecoveryResult(int result, Intent data) {
        if (result != Activity.RESULT_OK || data == null || host.isDisposed() || !host.isCurrent()) return;
        if (!SafProjectManager.reauthorizeLegacy(activity, data.getData(), data.getFlags())) {
            CodeLoveNotice.error(activity, R.string.cl_storage_legacy_wrong_folder);
            return;
        }
        openLegacyRecovery(legacyProject(), false);
    }

    private boolean finishLocalSelection(File folder, ProjectStorage confirmedDiscard, boolean reportSuccess) {
        return finishLocalSelection(folder, confirmedDiscard, reportSuccess, false);
    }

    private boolean finishLocalSelection(File folder, ProjectStorage confirmedDiscard,
                                         boolean reportSuccess, boolean deferLegacyRecovery) {
        if (host.isDisposed() || !host.isCurrent() || activity.isFinishing()
                || activity.isDestroyed() || host.editor() == null || host.files.isBatchInProgress()
                || host.playback.isPreparing() || host.playback.isPlaying() || LoveArchivePlayback.isBusy())
            return false;
        if (confirmedDiscard != null && host.storage() != confirmedDiscard) return false;
        try {
            ProjectStorage candidate = ProjectStorage.local(activity, folder);
            ProjectStorage previous = host.storage();
            boolean sameProject = previous != null && previous.isLocal()
                    && previous.recoveryProject().equals(candidate.recoveryProject());
            boolean discardGraph = false;
            if (!sameProject && (host.editor().hasUnsavedTabs() || host.editor().hasUnsavedNodeGraphs())) {
                if (host.editor().hasUnsavedTabs() || previous == null || canListProject(previous)) {
                    host.editor().closeAllTabs(); // Normal save-before-close notice; do not switch.
                    return false;
                }
                if (confirmedDiscard == null) {
                    // Existing explicit escape hatch for an unavailable graph session.
                    CodeLoveModal.confirm(activity,
                            activity.getString(R.string.cl_node_project_unavailable),
                            activity.getString(R.string.cl_node_project_unavailable_detail),
                            activity.getString(R.string.cl_node_project_discard_continue),
                            () -> finishLocalSelection(folder, previous, reportSuccess, deferLegacyRecovery), () -> {});
                    return false;
                }
                discardGraph = true;
            }

            if (!canListProject(candidate)) {
                host.showProjectNotice(activity.getString(R.string.cl_local_access_lost));
                return false;
            }
            ProjectStorage legacy = legacyProject();
            boolean keepLegacy = hasLegacyRecovery(legacy);
            if (keepLegacy && !deferLegacyRecovery && (previous == legacy
                    || LocalProjectManager.saved(activity) == null)) {
                if (previous == legacy && canListProject(legacy)) {
                    CodeLoveNotice.show(activity, R.string.cl_storage_resolve_legacy);
                    host.editor().showRecoveryNotice(legacy);
                    return false;
                }
                if (reportSuccess) {
                    final ProjectStorage discard = confirmedDiscard;
                    CodeLoveModal.confirm(activity, activity.getString(R.string.cl_storage_legacy_recovery),
                            activity.getString(R.string.cl_storage_keep_legacy),
                            activity.getString(R.string.cl_storage_continue),
                            () -> finishLocalSelection(folder, discard, true, true), () -> {});
                }
                return false;
            }
            ProjectStorage destination = sameProject ? previous : candidate;
            if (!LocalProjectManager.register(activity, destination)) {
                host.showProjectNotice(activity.getString(R.string.cl_storage_register_failed));
                return false;
            }
            // Persist the replacement before releasing the previous legacy grant.
            // A failure to release it cannot erase the newly selected folder.
            if (!keepLegacy) SafProjectManager.clearRegistration(activity);
            if (sameProject) {
                host.editor().reconcileExternalTabs();
                host.files.renderTree();
                host.saveState();
            } else {
                if (discardGraph) host.editor().discardNodeChanges();
                selectDirectProject(destination);
            }
            host.dismissProjectNotice();
            if (reportSuccess) CodeLoveNotice.success(activity, R.string.cl_folder_selected);
            return true;
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "Cannot select local project", e);
            host.showProjectNotice(activity.getString(R.string.cl_local_access_lost));
            return false;
        }
    }

    String projectDisplayName(File project) {
        if (host.storage() != null && host.storage().contains(project)) {
            return host.storage().getDisplayName();
        }
        return project == null ? "CodeLove" : project.getName();
    }

    private void selectDirectProject(ProjectStorage storage) {
        selectProjectInternal(storage.getRoot(), storage);
        root.post(() -> {
            if (!host.isDisposed() && host.isCurrent() && host.storage() == storage)
                host.editor().showRecoveryNotice(storage);
        });
    }

    void selectProject(File project) {
        selectProjectInternal(project, null);
    }

    private void selectProjectInternal(File project, ProjectStorage storage) {
        boolean changingProject = host.project() == null
            || !sameFile(host.project(), project)
            || host.storage() != storage;
        if (host.editor() != null && changingProject && (host.editor().isOpen() || host.editor().hasUnsavedNodeGraphs())
                && !host.editor().closeAllTabs()) {
            return;
        }


        if (changingProject) {
            host.files.clearFileSelection();
            host.playback.cancelPendingPlayback();
        }
        host.setProjectStorage(storage);
        host.setProjectFile(project);
        host.files.expand(project);
        host.playback.clearPlaying();

        host.editor().setStorage(storage);
        if (storage != null) {
            host.playback.queueRuntimePreparation();
        } else {
            host.playback.deleteRuntimeProject();
        }

        host.projectTitle().setText(projectDisplayName(project));
        host.placeholder().setVisibility(View.GONE);
        host.updatePlayButton();
        host.files.renderTree();
        host.saveState();
    }
}
