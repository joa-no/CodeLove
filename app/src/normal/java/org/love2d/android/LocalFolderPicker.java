// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.app.Dialog;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** A folder-only picker using the same dialog components as the editor. */
final class LocalFolderPicker {
    private final Activity activity;
    private final Consumer<File> selected;
    private final List<LocalStorageAccess.Volume> volumes;
    private final CodeLoveDialogHeader header;
    private final HorizontalScrollView path;
    private final LinearLayout crumbs;
    private final ListView list;
    private final PickerAdapter adapter = new PickerAdapter();
    private List<LocalStoragePaths.PickerEntry> entries = Collections.emptyList();
    private boolean loading;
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
                R.string.cl_close, WorkspaceIconView.CHECK, R.string.cl_select_main_folder, false);
        panel.addView(header, new LinearLayout.LayoutParams(-1, -2));
        path = new HorizontalScrollView(activity);
        path.setHorizontalScrollBarEnabled(false);
        crumbs = new LinearLayout(activity);
        crumbs.setGravity(Gravity.CENTER_VERTICAL);
        path.addView(crumbs);
        panel.addView(path, new LinearLayout.LayoutParams(-1, -2));

        list = new ListView(activity);
        list.setDivider(null);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (loading || !adapter.isEnabled(position)) return;
            if (volume == null) {
                LocalStorageAccess.Volume item = volumes.get(position);
                open(item, item.root);
            } else {
                open(volume, entries.get(position).file);
            }
        });
        int height = activity.getResources().getDisplayMetrics().heightPixels;
        panel.addView(list, new LinearLayout.LayoutParams(-1,
                Math.min(dp(360), Math.max(dp(100), height / 3))));

        dialog = CodeLoveModal.show(activity, panel);
        header.close.setOnClickListener(v -> dialog.dismiss());
        header.primary.setOnClickListener(v -> choose());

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

    private void renderPath() {
        crumbs.removeAllViews();
        String locations = activity.getString(R.string.cl_storage_locations);
        if (volume == null) {
            addLabel(locations, null);
        } else {
            String name = volume.primary ? activity.getString(R.string.cl_storage_internal)
                    : volume.root.getName();
            if (folder.equals(volume.root)) {
                addLabel(locations, v -> { if (!loading) showVolumes(); });
                addSeparator();
                addLabel(name, null);
            } else {
                LinearLayout home = new LinearLayout(activity);
                home.setGravity(Gravity.CENTER);
                home.addView(new WorkspaceIconView(activity, WorkspaceIconView.HOME, Workspace.COLOR_FOLDER),
                        new LinearLayout.LayoutParams(dp(17), dp(17)));
                home.setContentDescription(name);
                home.setOnClickListener(v -> open(volume, volume.root));
                crumbs.addView(home, new LinearLayout.LayoutParams(dp(36), dp(40)));
                for (File part : LocalStoragePaths.breadcrumbs(volume.root, folder)) {
                    addSeparator();
                    addLabel(part.getName(), part.equals(folder) ? null : v -> open(volume, part));
                }
            }
        }
        path.post(() -> path.scrollTo(crumbs.getWidth(), 0));
    }

    private void addLabel(String name, View.OnClickListener action) {
        TextView label = CodeLoveModal.text(activity, name, 12,
                action == null ? Workspace.COLOR_MUTED : Workspace.COLOR_FOLDER);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER);
        label.setPadding(dp(6), 0, dp(6), 0);
        label.setMinimumHeight(dp(40));
        if (action != null) {
            label.setMinimumWidth(dp(36));
            label.setOnClickListener(action);
        }
        crumbs.addView(label, new LinearLayout.LayoutParams(-2, -2));
    }

    private void addSeparator() {
        WorkspaceIconView arrow = new WorkspaceIconView(activity, WorkspaceIconView.CHEVRON_RIGHT,
                Workspace.COLOR_MUTED);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        crumbs.addView(arrow, new LinearLayout.LayoutParams(dp(12), dp(12)));
    }

    private void showVolumes() {
        folder = null;
        volume = null;
        renderPath();
        header.primary.setEnabled(false);
        entries = Collections.emptyList();
        adapter.notifyDataSetChanged();
        list.setSelection(0);
    }

    private void open(LocalStorageAccess.Volume nextVolume, File next) {
        if (loading || next == null) return;
        loading = true;
        header.primary.setEnabled(false);
        new Thread(() -> {
            try {
                if (!LocalStorageAccess.hasPermission(activity)) throw new IOException("Storage unavailable");
                List<LocalStoragePaths.PickerEntry> items = LocalStoragePaths.pickerEntries(nextVolume.root, next);
                activity.runOnUiThread(() -> finishOpen(nextVolume, next, items));
            } catch (IOException | RuntimeException error) {
                activity.runOnUiThread(() -> finishOpen(nextVolume, next, null));
            }
        }, "CodeLove-FolderPicker").start();
    }

    private void finishOpen(LocalStorageAccess.Volume nextVolume, File next,
                            List<LocalStoragePaths.PickerEntry> items) {
        if (!dialog.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;
        loading = false;
        if (items == null) {
            CodeLoveNotice.error(activity, R.string.cl_folder_unavailable);
        } else {
            folder = next;
            volume = nextVolume;
            entries = items;
            renderPath();
            adapter.notifyDataSetChanged();
            list.setSelection(0);
        }
        header.primary.setEnabled(false);
        try {
            if (folder != null && LocalStoragePaths.selectable(volume.root, folder) && folder.canWrite())
                header.primary.setEnabled(true);
        } catch (IOException | RuntimeException ignored) {
            // Keep the folder visible but unavailable for selection.
        }
    }

    private final class PickerAdapter extends BaseAdapter {
        private int size() { return volume == null ? volumes.size() : entries.size(); }
        @Override public int getCount() { return Math.max(1, size()); }
        @Override public Object getItem(int position) {
            if (size() == 0) return null;
            return volume == null ? volumes.get(position) : entries.get(position);
        }
        @Override public long getItemId(int position) { return position; }
        @Override public boolean areAllItemsEnabled() { return false; }
        @Override public boolean isEnabled(int position) {
            return position >= 0 && position < size() && (volume == null || entries.get(position).directory);
        }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            if (size() == 0) {
                int message = volume == null ? R.string.cl_folder_unavailable : R.string.cl_storage_empty;
                TextView text = CodeLoveModal.text(activity, activity.getString(message), 13, Workspace.COLOR_MUTED);
                text.setPadding(dp(4), dp(12), dp(4), dp(8));
                return text;
            }
            String name;
            if (volume == null) {
                LocalStorageAccess.Volume item = volumes.get(position);
                name = item.primary ? activity.getString(R.string.cl_storage_internal) : item.root.getName();
            } else {
                name = entries.get(position).file.getName();
            }
            boolean directory = isEnabled(position);
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(46));
            row.setPadding(dp(10), 0, dp(10), 0);
            View icon = directory
                    ? new WorkspaceIconView(activity, WorkspaceIconView.FOLDER, Workspace.COLOR_FOLDER)
                    : new LanguageTabIcon(activity, name);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (!directory) icon.setAlpha(0.65f);
            row.addView(icon, new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView text = CodeLoveModal.text(activity, name, 14,
                    directory ? Workspace.COLOR_TEXT : Workspace.COLOR_MUTED);
            text.setSingleLine(true);
            text.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            LinearLayout.LayoutParams label = new LinearLayout.LayoutParams(0, -2, 1);
            label.leftMargin = dp(10);
            row.addView(text, label);
            if (directory) row.addView(new WorkspaceIconView(activity, WorkspaceIconView.CHEVRON_RIGHT,
                    Workspace.COLOR_MUTED), new LinearLayout.LayoutParams(dp(18), dp(18)));
            return row;
        }
    }

    private void choose() {
        if (loading || folder == null) return;
        try {
            File chosen = LocalStorageAccess.projectRoot(activity, folder);
            dialog.dismiss();
            selected.accept(chosen);
        } catch (IOException | RuntimeException e) {
            CodeLoveNotice.error(activity, R.string.cl_folder_unavailable);
        }
    }

    private int dp(float value) { return CodeLoveDialogHeader.dp(activity, value); }
}
