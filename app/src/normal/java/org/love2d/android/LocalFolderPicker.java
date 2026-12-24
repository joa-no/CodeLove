// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.app.Dialog;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** A folder-only picker using the same dialog components as the editor. */
final class LocalFolderPicker {
    private final Activity activity;
    private final Consumer<File> selected;
    private final List<LocalStorageAccess.Volume> volumes;
    private final CodeLoveDialogHeader header;
    private final TextView path, up, create;
    private final LinearLayout rows;
    private final ScrollView scroll;
    private final Dialog dialog;
    private LocalStorageAccess.Volume volume;
    private File folder;

    static void show(Activity activity, File initial, Consumer<File> selected) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        new LocalFolderPicker(activity, initial, selected);
    }

    private LocalFolderPicker(Activity activity, File initial, Consumer<File> selected) {
        this.activity = activity;
        this.selected = selected;
        this.volumes = LocalStorageAccess.volumes(activity);

        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(12), dp(16), dp(12));
        panel.setBackground(CodeLoveModal.background(activity, Workspace.COLOR_PANEL, 18, false));

        header = new CodeLoveDialogHeader(activity, activity.getString(R.string.cl_select_main_folder),
                R.string.cl_close, WorkspaceIconView.CHECK, R.string.cl_select_items, false);
        panel.addView(header, new LinearLayout.LayoutParams(-1, -2));
        path = CodeLoveModal.text(activity, "", 13, Workspace.COLOR_MUTED);
        path.setMaxLines(2);
        path.setEllipsize(TextUtils.TruncateAt.START);
        path.setPadding(dp(4), dp(7), dp(4), dp(7));
        panel.addView(path);
        up = CodeLoveModal.button(activity, activity.getString(R.string.cl_storage_parent), false);
        panel.addView(up, new LinearLayout.LayoutParams(-1, dp(40)));

        scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new ScrollView.LayoutParams(-1, -2));
        int height = activity.getResources().getDisplayMetrics().heightPixels;
        panel.addView(scroll, new LinearLayout.LayoutParams(-1,
                Math.min(dp(320), Math.max(dp(100), height / 3))));

        create = CodeLoveModal.button(activity, activity.getString(R.string.cl_storage_new_folder), false);
        LinearLayout.LayoutParams createParams = new LinearLayout.LayoutParams(-1, dp(42));
        createParams.topMargin = dp(6);
        panel.addView(create, createParams);

        dialog = CodeLoveModal.show(activity, panel);
        header.close.setOnClickListener(v -> dialog.dismiss());
        header.primary.setOnClickListener(v -> choose());
        up.setOnClickListener(v -> {
            if (folder == null || volume == null) return;
            if (folder.equals(volume.root)) showVolumes();
            else open(volume, folder.getParentFile());
        });
        create.setOnClickListener(v -> createFolder());

        showVolumes();
        if (initial != null) {
            try {
                File current = initial.getCanonicalFile();
                for (LocalStorageAccess.Volume item : volumes) {
                    if (LocalStorageAccess.allowed(item, current) && current.isDirectory() && current.canRead()) {
                        open(item, current);
                        return;
                    }
                }
            } catch (IOException | RuntimeException ignored) {}
        }
        if (volumes.size() == 1) open(volumes.get(0), volumes.get(0).root);
    }

    private void showVolumes() {
        folder = null;
        volume = null;
        path.setText(R.string.cl_storage_locations);
        up.setVisibility(View.GONE);
        create.setVisibility(View.GONE);
        header.primary.setEnabled(false);
        rows.removeAllViews();
        for (LocalStorageAccess.Volume item : volumes) {
            String name = item.primary ? activity.getString(R.string.cl_storage_internal)
                    : item.root.getName();
            addRow(name, () -> open(item, item.root));
        }
        if (volumes.isEmpty()) addMessage(R.string.cl_folder_unavailable);
        scroll.scrollTo(0, 0);
    }

    private void open(LocalStorageAccess.Volume nextVolume, File next) {
        try {
            if (!LocalStorageAccess.hasPermission(activity) || next == null
                    || !LocalStorageAccess.allowed(nextVolume, next) || !next.isDirectory())
                throw new IOException("Folder unavailable");
            File[] children = next.listFiles();
            if (children == null) throw new IOException("Cannot list folder");

            folder = next;
            volume = nextVolume;
            path.setText(folder.getAbsolutePath());
            up.setVisibility(View.VISIBLE);
            up.setText(folder.equals(volume.root) ? R.string.cl_storage_locations : R.string.cl_storage_parent);
            create.setVisibility(folder.canWrite() ? View.VISIBLE : View.GONE);
            boolean selectable = LocalStoragePaths.selectable(volume.root, folder) && folder.canWrite();
            header.primary.setEnabled(selectable);
            rows.removeAllViews();
            Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            int count = 0;
            for (File child : children) {
                if (!child.isDirectory()) continue;
                if (!LocalStorageAccess.allowed(volume, child)) continue;
                final File target = child;
                addRow(child.getName(), () -> open(nextVolume, target));
                count++;
            }
            if (count == 0) addMessage(R.string.cl_storage_no_subfolders);
            scroll.scrollTo(0, 0);
        } catch (IOException | RuntimeException e) {
            CodeLoveNotice.error(activity, R.string.cl_folder_unavailable);
        }
    }

    private void addRow(String name, Runnable action) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), 0, dp(10), 0);
        row.setBackground(CodeLoveModal.background(activity, Workspace.COLOR_FIELD, 10, true));
        WorkspaceIconView icon = new WorkspaceIconView(activity, WorkspaceIconView.FOLDER, Workspace.COLOR_FOLDER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView text = CodeLoveModal.text(activity, name, 14, Workspace.COLOR_TEXT);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams label = new LinearLayout.LayoutParams(0, -2, 1);
        label.leftMargin = dp(10);
        row.addView(text, label);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(44));
        params.topMargin = dp(5);
        rows.addView(row, params);
        row.setFocusable(true);
        row.setOnClickListener(v -> action.run());
    }

    private void addMessage(int message) {
        TextView text = CodeLoveModal.text(activity, activity.getString(message), 13, Workspace.COLOR_MUTED);
        text.setPadding(dp(4), dp(10), dp(4), dp(8));
        rows.addView(text);
    }

    private void choose() {
        if (folder == null) return;
        try {
            File chosen = LocalStorageAccess.projectRoot(activity, folder);
            dialog.dismiss();
            selected.accept(chosen);
        } catch (IOException | RuntimeException e) {
            CodeLoveNotice.error(activity, R.string.cl_folder_unavailable);
        }
    }

    private void createFolder() {
        File parent = folder;
        LocalStorageAccess.Volume selectedVolume = volume;
        if (parent == null || selectedVolume == null) return;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(12), dp(16), dp(16));
        panel.setBackground(CodeLoveModal.background(activity, Workspace.COLOR_PANEL, 18, false));
        CodeLoveDialogHeader actions = new CodeLoveDialogHeader(activity,
                activity.getString(R.string.cl_storage_new_folder), R.string.cl_close,
                WorkspaceIconView.CHECK, R.string.cl_create, false);
        panel.addView(actions);
        EditText text = new EditText(activity);
        text.setSingleLine(true);
        text.setTextColor(Workspace.COLOR_TEXT);
        text.setHintTextColor(Workspace.COLOR_MUTED);
        text.setHint(R.string.cl_storage_folder_name);
        text.setPadding(dp(10), dp(6), dp(10), dp(6));
        text.setBackground(CodeLoveModal.background(activity, Workspace.COLOR_FIELD, 10, true));
        panel.addView(text, new LinearLayout.LayoutParams(-1, dp(46)));
        Dialog input = CodeLoveModal.show(activity, panel);
        actions.close.setOnClickListener(v -> input.dismiss());
        actions.primary.setOnClickListener(v -> {
            try {
                if (!LocalStorageAccess.hasPermission(activity) || !LocalStorageAccess.allowed(selectedVolume, parent))
                    throw new IOException("Storage unavailable");
                String name = text.getText().toString().trim();
                ProjectStorage.validateName(name);
                File child = new File(parent, name);
                if (!LocalStorageAccess.allowed(selectedVolume, child))
                    throw new IOException("Invalid folder");
                Files.createDirectory(child.toPath());
                input.dismiss();
                open(selectedVolume, child);
            } catch (IOException | RuntimeException e) {
                CodeLoveNotice.error(activity, R.string.cl_cannot_create_folder);
            }
        });
    }

    private int dp(float value) { return CodeLoveDialogHeader.dp(activity, value); }
}
