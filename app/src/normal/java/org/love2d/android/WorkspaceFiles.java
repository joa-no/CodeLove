// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.Workspace.*;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Project explorer, file operations and transient bulk selection. */
final class WorkspaceFiles {
    private final Workspace host;
    private final Activity activity;
    private final RelativeLayout root;
    private final File gamesDir;
    private static final int ROW_HEIGHT_DP = 36;
    private static final int LEVEL_WIDTH_DP = 16;
    private static final int MAX_DEPTH = 12;
    private final Set<String> expanded = new HashSet<String>();
    private LinearLayout treeBox;
    private final ArrayList<Row> visibleTreeRows = new ArrayList<Row>();
    private final java.util.LinkedHashMap<String, Row> selectedRows = new java.util.LinkedHashMap<>();
    private boolean fileSelectionMode, batchInProgress;
    private LinearLayout normalFooter, selectionFooter;
    private TextView selectionCount;
    private View moveSelectionButton, deleteSelectionButton;
    private EditText search;
    private TextView projectPath;
    private TextView treeLanguageNote;
    private int treeLanguageNoteRes;

    WorkspaceFiles(Workspace host, Activity activity, RelativeLayout root, File gamesDir) {
        this.host = host;
        this.activity = activity;
        this.root = root;
        this.gamesDir = gamesDir;
    }

    boolean isBatchInProgress() { return batchInProgress; }
    boolean isSelectionMode() { return fileSelectionMode; }
    void expand(File file) { expanded.add(file.getAbsolutePath()); }
    void refreshLanguage() {
        updateSelectionFooter();
        if (treeLanguageNote != null) treeLanguageNote.setText(activity.getString(treeLanguageNoteRes));
    }
    void refreshAppearance() {
        if (treeBox != null) refreshTreeAppearance();
    }

    void populatePanel(LinearLayout panel) {
        panel.addView(buildSearch(), new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        projectPath = new TextView(activity);
        projectPath.setTextSize(12);
        projectPath.setMaxLines(2);
        projectPath.setEllipsize(TextUtils.TruncateAt.START);
        projectPath.setPadding(host.dp(6), host.dp(5), host.dp(6), 0);
        host.bindAppearance(() -> projectPath.setTextColor(COLOR_MUTED));
        projectPath.setVisibility(View.GONE);
        panel.addView(projectPath, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(activity);
        treeBox = new LinearLayout(activity);
        treeBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(treeBox, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.setMargins(0, host.dp(10), 0, 0);
        panel.addView(scroll, scrollLp);

        // Rodape do painel: botoes de acao (perto dos dedos).
        View footerDivider = new View(activity);
        host.bindAppearance(() -> footerDivider.setBackgroundColor(COLOR_BORDER));
        LinearLayout.LayoutParams footerDividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(1)));
        footerDividerLp.setMargins(0, host.dp(8), 0, host.dp(10));
        panel.addView(footerDivider, footerDividerLp);

        LinearLayout footer = new LinearLayout(activity);
        normalFooter = footer;
        footer.setOrientation(LinearLayout.HORIZONTAL);
        View addFileButton = host.footerIconButton(WorkspaceIconView.PLUS, v -> host.projects.showAddMenu(v));
        host.bindLanguage(() -> host.setButtonHint(addFileButton, activity.getString(R.string.cl_create)));
        footer.addView(addFileButton, host.footerButtonParams(true));
        LinearLayout selectFiles = host.footerIconButton(WorkspaceIconView.CHECK, v -> beginFileSelection());
        TextView selectLabel = new TextView(activity);
        selectLabel.setSingleLine(true);
        selectLabel.setEllipsize(TextUtils.TruncateAt.END);
        selectLabel.setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        selectLabel.setGravity(Gravity.CENTER);
        host.bindAppearance(() -> selectLabel.setTextColor(COLOR_TEXT));
        host.bindLanguage(() -> {
            selectLabel.setText(R.string.cl_select_items);
            host.setButtonHint(selectFiles, activity.getString(R.string.cl_select_items));
        });
        LinearLayout.LayoutParams selectLabelParams = new LinearLayout.LayoutParams(-2, -1);
        selectLabelParams.leftMargin = host.dp(4);
        selectFiles.addView(selectLabel, selectLabelParams);
        footer.addView(selectFiles, host.footerButtonParams(false));
        footer.addView(host.buildMovePanelButton(), host.footerButtonParams(false));
        panel.addView(footer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, host.dp(44)));

        selectionFooter = new LinearLayout(activity);
        selectionFooter.setOrientation(LinearLayout.VERTICAL);
        selectionCount = new TextView(activity);
        selectionCount.setTextSize(13);
        selectionCount.setTypeface(Typeface.DEFAULT_BOLD);
        host.bindAppearance(() -> selectionCount.setTextColor(COLOR_TEXT));
        selectionCount.setPadding(host.dp(4), 0, host.dp(4), host.dp(6));
        selectionFooter.addView(selectionCount);
        LinearLayout selectionActions = new LinearLayout(activity);
        View cancelSelection = host.footerIconButton(WorkspaceIconView.CLOSE, v -> clearFileSelection());
        host.bindLanguage(() -> host.setButtonHint(cancelSelection, activity.getString(R.string.cl_cancel)));
        selectionActions.addView(cancelSelection, host.footerButtonParams(true));
        View selectVisible = host.footerIconButton(WorkspaceIconView.CHECK, v -> selectVisibleRows());
        host.bindLanguage(() -> host.setButtonHint(selectVisible, activity.getString(R.string.cl_select_visible)));
        selectionActions.addView(selectVisible, host.footerButtonParams(false));
        moveSelectionButton = host.footerIconButton(WorkspaceIconView.FOLDER, v -> moveSelectedRows());
        host.bindLanguage(() -> host.setButtonHint(moveSelectionButton, activity.getString(R.string.cl_move_to)));
        selectionActions.addView(moveSelectionButton, host.footerButtonParams(false));
        deleteSelectionButton = host.footerIconButton(WorkspaceIconView.NODE_DELETE, v -> deleteSelectedRows());
        host.bindLanguage(() -> host.setButtonHint(deleteSelectionButton, activity.getString(R.string.cl_delete)));
        selectionActions.addView(deleteSelectionButton, host.footerButtonParams(false));
        selectionFooter.addView(selectionActions, new LinearLayout.LayoutParams(-1, host.dp(44)));
        panel.addView(selectionFooter, new LinearLayout.LayoutParams(-1, -2));
        updateSelectionFooter();
    }

    private View buildSearch() {
        search = new CodeLoveEditText(activity);
        host.bindLanguage(() -> search.setHint(activity.getString(R.string.cl_search_files)));
        host.bindAppearance(() -> search.setHintTextColor(COLOR_MUTED));
        host.bindAppearance(() -> search.setTextColor(COLOR_TEXT));
        host.bindAppearance(() -> CodeLoveEditText.applySelectionAppearance(search));
        search.setTextSize(14);
        search.setSingleLine(true);
        host.bindAppearance(() -> search.setBackground(host.box(COLOR_FIELD, 12, true)));
        search.setPadding(host.dp(12), host.dp(8), host.dp(12), host.dp(8));
        // Sem a tela cheia de edicao do teclado na horizontal.
        search.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                renderTree();
            }
        });
        search.setOnEditorActionListener((v, actionId, event) -> {
            InputMethodManager imm =
                (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
            }
            root.requestFocus();
            return true;
        });
        return search;
    }

    // ------------------------------------------------------------------
    // Posicao do painel, do botao e da area do jogo
    private static final class Row {
        final File file;
        final int depth;
        final boolean dir;
        final boolean expanded;
        final boolean hasNodeDiagram;
        final String documentId;

        Row(File file, int depth, boolean dir, boolean expanded) {
            this(file, depth, dir, expanded, false, null);
        }

        Row(File file, int depth, boolean dir, boolean expanded, boolean hasNodeDiagram,
                String documentId) {
            this.file = file;
            this.depth = depth;
            this.dir = dir;
            this.expanded = expanded;
            this.hasNodeDiagram = hasNodeDiagram;
            this.documentId = documentId;
        }
    }

    void renderTree() {
        updateSelectionFooter();
        if (projectPath != null) {
            ProjectStorage storage = host.storage();
            boolean local = storage != null && storage.isLocal();
            projectPath.setVisibility(local ? View.VISIBLE : View.GONE);
            if (local) projectPath.setText(storage.getRoot().getAbsolutePath());
        }
        treeBox.removeAllViews();
        visibleTreeRows.clear();
        treeLanguageNote = null;
        treeLanguageNoteRes = 0;

        File treeRoot = host.storage() != null
            ? host.project()
            : ((gamesDir != null && gamesDir.isDirectory()) ? gamesDir : host.project());

        if (treeRoot == null) {
            TextView note = new TextView(activity);
            treeLanguageNote = note;
            treeLanguageNoteRes = R.string.cl_folder_unavailable;
            note.setText(activity.getString(treeLanguageNoteRes));
            note.setTextColor(COLOR_MUTED);
            note.setTextSize(13);
            note.setPadding(host.dp(4), host.dp(4), host.dp(4), host.dp(4));
            treeBox.addView(note);
            return;
        }

        String query = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        ArrayList<Row> rows = new ArrayList<Row>();
        collect(treeRoot, 0, query, rows);

        if (rows.isEmpty()) {
            TextView note = new TextView(activity);
            treeLanguageNote = note;
            treeLanguageNoteRes = query.isEmpty() ? R.string.cl_no_files : R.string.cl_no_results;
            note.setText(activity.getString(treeLanguageNoteRes));
            note.setTextColor(COLOR_MUTED);
            note.setTextSize(13);
            note.setPadding(host.dp(4), host.dp(4), host.dp(4), host.dp(4));
            treeBox.addView(note);
            return;
        }

        visibleTreeRows.addAll(rows);
        appendVisibleTreeRows();
    }

    private void appendVisibleTreeRows() {
        for (Row row : visibleTreeRows) {
            treeBox.addView(buildRow(row), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, host.dp(ROW_HEIGHT_DP)));
        }
    }

    /** Refreshes only the rendered file list; never enumerates storage. */
    void refreshTreeAppearance() {
        if (visibleTreeRows.isEmpty()) {
            for (int i = 0; i < treeBox.getChildCount(); i++) {
                View child = treeBox.getChildAt(i);
                if (child instanceof TextView) ((TextView) child).setTextColor(COLOR_MUTED);
            }
            return;
        }
        treeBox.removeAllViews();
        appendVisibleTreeRows();
    }

    /** Monta a lista de linhas visiveis, usando o armazenamento do projeto selecionado. */
    private boolean collect(File dir, int depth, String query, ArrayList<Row> out) {
        if (depth > MAX_DEPTH) return false;

        if (host.storage() != null && host.storage().contains(dir)) {
            try {
                List<ProjectStorage.Entry> kids = host.storage().list(dir);
                java.util.Set<String> diagrams = null;
                boolean any = false;
                for (ProjectStorage.Entry entry : kids) {
                    if (ExportArtifactPolicy.editorMetadata(entry.name, entry.directory, depth)) continue;
                    File f = entry.file;
                    boolean isDir = entry.directory;
                    boolean nameMatch = query.isEmpty()
                        || entry.name.toLowerCase(Locale.ROOT).contains(query);

                    if (isDir) {
                        if (query.isEmpty()) {
                            boolean isOpen = expanded.contains(f.getAbsolutePath());
                            out.add(new Row(f, depth, true, isOpen, false, entry.documentId));
                            if (isOpen) collect(f, depth + 1, query, out);
                            any = true;
                        } else {
                            int mark = out.size();
                            out.add(new Row(f, depth, true, true, false, entry.documentId));
                            boolean childMatch = collect(f, depth + 1, query, out);
                            if (childMatch || nameMatch) any = true;
                            else while (out.size() > mark) out.remove(out.size() - 1);
                        }
                    } else if (nameMatch) {
                        boolean hasDiagram = false;
                        if (entry.name.toLowerCase(Locale.ROOT).endsWith(".lua")) {
                            if (diagrams == null) diagrams = host.storage().nodeDiagramNames(dir);
                            hasDiagram = diagrams.contains(entry.name);
                        }
                        out.add(new Row(f, depth, false, false, hasDiagram, entry.documentId));
                        any = true;
                    }
                }
                return any;
            } catch (IOException e) {
                host.showProjectNotice(activity.getString(R.string.cl_access_lost));
                return false;
            }
        }

        if (dir == null || !dir.isDirectory()) return false;
        File[] kids = dir.listFiles();
        if (kids == null) return false;

        Arrays.sort(kids, new Comparator<File>() {
            @Override public int compare(File a, File b) {
                boolean da = a.isDirectory();
                boolean db = b.isDirectory();
                if (da != db) return da ? -1 : 1;
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });

        boolean any = false;
        for (File f : kids) {
            boolean isDir = f.isDirectory();
            boolean nameMatch = query.isEmpty()
                || f.getName().toLowerCase(Locale.ROOT).contains(query);

            if (isDir) {
                if (query.isEmpty()) {
                    boolean isOpen = expanded.contains(f.getAbsolutePath());
                    out.add(new Row(f, depth, true, isOpen));
                    if (isOpen) collect(f, depth + 1, query, out);
                    any = true;
                } else {
                    int mark = out.size();
                    out.add(new Row(f, depth, true, true));
                    boolean childMatch = collect(f, depth + 1, query, out);
                    if (childMatch || nameMatch) any = true;
                    else while (out.size() > mark) out.remove(out.size() - 1);
                }
            } else if (nameMatch) {
                out.add(new Row(f, depth, false, false));
                any = true;
            }
        }
        return any;
    }

    private View buildRow(final Row row) {
        LinearLayout line = new LinearLayout(activity);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(host.dp(4), 0, host.dp(4), 0);
        boolean selected = (host.project() != null
                && row.file.getAbsolutePath().equals(host.project().getAbsolutePath()))
            || (host.editor() != null && host.editor().isOpen()
                && row.file.getAbsolutePath().equals(host.editor().getFile().getAbsolutePath()));
        boolean marked = fileSelectionMode && isRowSelected(row);
        if (fileSelectionMode ? marked : selected) {
            line.setBackground(host.box(marked ? actionBackground(COLOR_FOLDER) : COLOR_FIELD, 10, false));
        }
        if (fileSelectionMode) line.setSelected(marked);

        // Linhas guia verticais, uma por nivel de profundidade.
        for (int i = 0; i < row.depth; i++) {
            line.addView(new GuideView(activity), new LinearLayout.LayoutParams(
                host.dp(LEVEL_WIDTH_DP), ViewGroup.LayoutParams.MATCH_PARENT));
        }

        // Seta de abrir/fechar (so para pastas).
        if (row.dir) {
            WorkspaceIconView arrow = new WorkspaceIconView(activity,
                    row.expanded ? WorkspaceIconView.CHEVRON_DOWN : WorkspaceIconView.CHEVRON_RIGHT, COLOR_MUTED);
            if (fileSelectionMode) {
                arrow.setOnClickListener(v -> {
                    String path = row.file.getAbsolutePath();
                    if (!expanded.remove(path)) expanded.add(path);
                    renderTree();
                });
            }
            line.addView(arrow, new LinearLayout.LayoutParams(host.dp(fileSelectionMode ? 28 : 14), host.dp(fileSelectionMode ? ROW_HEIGHT_DP : 14)));
        } else {
            line.addView(new View(activity), new LinearLayout.LayoutParams(host.dp(14), host.dp(14)));
        }

        // Pastas preservam o icone existente. Arquivos usam a mesma
        // identificacao de linguagem exibida nas abas do editor.
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(host.dp(18), host.dp(18));
        iconLp.setMargins(host.dp(6), 0, host.dp(8), 0);
        View fileIcon = row.dir
            ? new WorkspaceIconView(activity, WorkspaceIconView.FOLDER, colorFor(row))
            : new LanguageTabIcon(activity, row.file.getName());
        line.addView(fileIcon, iconLp);

        TextView label = new TextView(activity);
        label.setText(row.file.getName());
        label.setTextColor(COLOR_TEXT);
        label.setTextSize(14);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        if (row.hasNodeDiagram) {
            // Keep the marker adjacent to the filename; long names may shrink.
            LinearLayout nameGroup = new LinearLayout(activity);
            nameGroup.setOrientation(LinearLayout.HORIZONTAL);
            nameGroup.setGravity(Gravity.CENTER_VERTICAL);
            nameGroup.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            WorkspaceIconView marker = new WorkspaceIconView(activity,
                    WorkspaceIconView.NODE, COLOR_FOLDER);
            marker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams markerLp = new LinearLayout.LayoutParams(host.dp(14), host.dp(14));
            markerLp.leftMargin = host.dp(6);
            nameGroup.addView(marker, markerLp);
            label.setContentDescription(row.file.getName() + ". "
                    + activity.getString(R.string.cl_node_file_indicator));
            line.addView(nameGroup, new LinearLayout.LayoutParams(
                    fileSelectionMode ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, fileSelectionMode ? 1f : 0f));
        } else {
            line.addView(label, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }

        if (fileSelectionMode && selectableRow(row)) {
            WorkspaceIconView check = new WorkspaceIconView(activity, WorkspaceIconView.CHECK, COLOR_FOLDER);
            android.widget.FrameLayout indicator = new android.widget.FrameLayout(activity);
            indicator.setBackground(host.box(marked ? actionBackground(COLOR_FOLDER) : COLOR_PANEL, 5, true));
            if (marked) indicator.addView(check, new android.widget.FrameLayout.LayoutParams(
                    host.dp(16), host.dp(16), Gravity.CENTER));
            LinearLayout.LayoutParams indicatorParams = new LinearLayout.LayoutParams(host.dp(22), host.dp(22));
            indicatorParams.leftMargin = host.dp(6);
            line.addView(indicator, indicatorParams);
            line.setContentDescription(row.file.getName() + (marked
                    ? activity.getString(R.string.cl_selected) : ""));
        }
        line.setOnClickListener(v -> {
            if (fileSelectionMode) toggleSelectedRow(row);
            else onRowClicked(row);
        });
        line.setOnLongClickListener(v -> {
            if (fileSelectionMode) toggleSelectedRow(row);
            else showRowMenu(row, v);
            return true;
        });
        return line;
    }

    /** Pasta de projeto (filho direto da pasta de jogos) que contem este arquivo. */
    private File projectOf(File file) {
        if (host.storage() != null && host.storage().contains(file)) {
            return host.project();
        }
        if (gamesDir == null) return null;
        File current = file;
        while (current != null) {
            File parent = current.getParentFile();
            if (parent != null && parent.getAbsolutePath().equals(gamesDir.getAbsolutePath())) {
                return current;
            }
            current = parent;
        }
        return null;
    }


    private void onRowClicked(Row row) {
        if (row.dir) {
            String path = row.file.getAbsolutePath();
            if (!expanded.remove(path)) {
                expanded.add(path);
            }
        }

        // Tocar em qualquer pasta ou arquivo de outro projeto abre esse projeto.
        File project = projectOf(row.file);
        if (project != null
            && (host.project() == null
                || !project.getAbsolutePath().equals(host.project().getAbsolutePath()))) {
            host.projects.selectProject(project);
            if (host.project() == null || !sameFile(host.project(), project)) return;
            if (!row.dir) {
                openInEditor(row.file);
            }
            return;
        }

        if (row.dir) {
            renderTree();
        } else {
            openInEditor(row.file);
        }
    }

    // ------------------------------------------------------------------
    // Criar, renomear e apagar
    // ------------------------------------------------------------------

    private void showRowMenu(Row row, View anchor) {
        final File file = row.file;
        List<String> labels = new ArrayList<String>();
        List<Runnable> actions = new ArrayList<Runnable>();
        boolean externalProjectRoot = row.dir
            && host.storage() != null
            && sameFile(file, host.project());
        if (row.dir) {
            labels.add(activity.getString(R.string.cl_add_file_here));
            actions.add(() -> newFile(file));
            labels.add(activity.getString(R.string.cl_add_folder_here));
            actions.add(() -> newFolder(file));
        }
        // A raiz do projeto aberto nao pode ser renomeada/apagada pelo menu.
        if (!externalProjectRoot) {
            if (selectableRow(row)) {
                labels.add(activity.getString(R.string.cl_select_items));
                actions.add(() -> {
                    fileSelectionMode = true;
                    toggleSelectedRow(row);
                });
            }
            labels.add(activity.getString(R.string.cl_rename));
            actions.add(() -> rename(file));
            labels.add(activity.getString(R.string.cl_delete));
            actions.add(() -> delete(row));
            if (host.project() != null && isInside(file, host.project())) {
                labels.add(activity.getString(R.string.cl_move_to));
                actions.add(() -> showMoveDestinationMenu(row));
            }
        }
        host.overlay().showMenu(anchor, labels, actions);
    }

    private void beginFileSelection() {
        if (batchInProgress || host.storage() == null) return;
        fileSelectionMode = true;
        updateSelectionFooter();
        refreshTreeAppearance();
    }

    private boolean selectableRow(Row row) {
        return host.storage() != null && host.project() != null && row.documentId != null
                && !sameFile(row.file, host.project()) && isInside(row.file, host.project())
                && !isMoveMetadataPath(row.file);
    }

    private boolean isRowSelected(Row row) {
        Row selected = selectedRows.get(row.file.getAbsolutePath());
        return selected != null && java.util.Objects.equals(row.documentId, selected.documentId);
    }

    private void addSelectedRow(Row row) {
        if (!selectableRow(row)) return;
        for (Row selected : selectedRows.values()) {
            if (selected.dir && !sameFile(row.file, selected.file)
                    && isInside(row.file, selected.file)) return;
        }
        if (row.dir) selectedRows.values().removeIf(selected -> isInside(selected.file, row.file));
        selectedRows.put(row.file.getAbsolutePath(), row);
    }

    private void toggleSelectedRow(Row row) {
        if (!selectableRow(row) || batchInProgress) return;
        if (isRowSelected(row)) selectedRows.remove(row.file.getAbsolutePath());
        else addSelectedRow(row);
        updateSelectionFooter();
        refreshTreeAppearance();
    }

    private void selectVisibleRows() {
        if (!fileSelectionMode || batchInProgress) return;
        String query = search == null ? "" : search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for (Row row : visibleTreeRows) {
            // Search shows ancestor folders for context; bulk selection must not
            // include their unrelated contents unless the folder itself matches.
            if (query.isEmpty() || row.file.getName().toLowerCase(Locale.ROOT).contains(query))
                addSelectedRow(row);
        }
        updateSelectionFooter();
        refreshTreeAppearance();
    }

    void clearFileSelection() {
        if (!fileSelectionMode && selectedRows.isEmpty()) return;
        fileSelectionMode = false;
        selectedRows.clear();
        updateSelectionFooter();
        if (treeBox != null) refreshTreeAppearance();
    }

    void updateSelectionFooter() {
        if (selectionFooter == null) return;
        normalFooter.setVisibility(fileSelectionMode ? View.GONE : View.VISIBLE);
        selectionFooter.setVisibility(fileSelectionMode ? View.VISIBLE : View.GONE);
        selectionCount.setText(activity.getString(R.string.cl_selection_count, selectedRows.size()));
        boolean enabled = !selectedRows.isEmpty() && !batchInProgress;
        for (View action : new View[]{moveSelectionButton, deleteSelectionButton}) {
            action.setEnabled(enabled);
            action.setAlpha(enabled ? 1f : 0.45f);
        }
    }

    private boolean canStartBatch(ProjectStorage storage) {
        return !host.isDisposed() && !batchInProgress && !host.projects.isImporting() && !host.projects.isCheckingExport()
                && storage != null && host.storage() == storage;
    }

    private void deleteSelectedRows() {
        ProjectStorage storage = host.storage();
        if (!canStartBatch(storage) || selectedRows.isEmpty()) return;
        List<Row> rows = new ArrayList<>(selectedRows.values());
        StringBuilder message = new StringBuilder(activity.getString(
                R.string.cl_confirm_delete_selection, rows.size()));
        for (Row row : rows) {
            message.append('\n').append(relativePath(storage.getRoot(), row.file));
            if (row.dir) message.append('/');
        }
        host.overlay().confirm(message.toString(), activity.getString(R.string.cl_delete),
                () -> performFileBatch(storage, rows, null, null));
    }

    private void moveSelectedRows() {
        ProjectStorage storage = host.storage();
        if (!canStartBatch(storage) || selectedRows.isEmpty()) return;
        List<Row> rows = new ArrayList<>(selectedRows.values());
        List<File> targets = new ArrayList<>();
        for (Row row : rows) targets.add(row.file);
        showMoveDestinations(targets, (destination, id) -> performFileBatch(storage, rows, destination, id));
    }

    private void showMoveDestinationMenu(Row row) {
        final ProjectStorage storage = host.storage();
        showMoveDestinations(java.util.Collections.singletonList(row.file), (destination, id) -> {
            if (storage != null) {
                try {
                    storage.verifyExplorerDocument(row.file, row.documentId, row.dir);
                    storage.verifyExplorerDocument(destination, id, true);
                    storage.verifyMoveDestination(destination, row.file.getName());
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Move selection changed", error);
                    CodeLoveNotice.error(activity, R.string.cl_cannot_move);
                    renderTree();
                    return;
                }
            }
            moveItem(row.file, destination);
        });
    }

    private void showMoveDestinations(List<File> targets, java.util.function.BiConsumer<File, String> action) {
        final File project = host.project();
        final ProjectStorage storage = host.storage();
        if (project == null || targets.isEmpty()) return;
        for (File target : targets) {
            if (sameFile(target, project) || !isInside(target, project) || isMoveMetadataPath(target)) return;
        }
        ArrayList<File> destinations = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        try {
            collectMoveFolders(project, targets, destinations);
            for (File destination : destinations) {
                boolean alreadyThere = false;
                for (File target : targets) {
                    if (sameFile(destination, target.getParentFile())) {
                        alreadyThere = true;
                        break;
                    }
                }
                if (alreadyThere) continue;
                String id = storage == null ? null : storage.explorerDocumentId(destination);
                String label = sameFile(destination, project)
                        ? host.projects.projectDisplayName(project) + " (" + activity.getString(R.string.cl_project_root) + ")"
                        : relativePath(project, destination);
                labels.add(label);
                actions.add(() -> {
                    if (!host.isDisposed() && host.storage() == storage && host.project() != null
                            && sameFile(project, host.project())) action.accept(destination, id);
                });
            }
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot list move destinations", error);
            CodeLoveNotice.error(activity, R.string.cl_cannot_move);
            return;
        }
        if (labels.isEmpty()) {
            host.toast(activity.getString(R.string.cl_no_move_targets));
            return;
        }
        host.overlay().showMoveMenu(activity.getString(R.string.cl_move_to), labels, actions);
    }

    /** Execute only confirmed document identities, with one tab preflight and one final refresh. */
    private void performFileBatch(ProjectStorage storage, List<Row> rows, File destination, String destinationId) {
        if (!canStartBatch(storage) || rows.isEmpty()) return;
        final boolean singleDelete = destination == null && !fileSelectionMode && rows.size() == 1;
        for (Row row : rows) {
            if (!selectableRow(row) || !host.editor().canCloseTabsInside(row.file)) return;
        }
        final boolean move = destination != null;
        host.playback.cancelPendingPlayback();
        host.playback.clearPlaying();
        batchInProgress = true;
        clearFileSelection();
        Dialog progress = CodeLoveModal.progress(activity, activity.getString(move
                ? R.string.cl_move_to : R.string.cl_delete), activity.getString(R.string.cl_batch_working));
        new Thread(() -> {
            List<Row> completed = new ArrayList<>();
            List<String> failed = new ArrayList<>();
            List<String> cleanupFailed = new ArrayList<>();
            boolean preflightPassed = false;
            try {
                synchronized (storage) {
                    if (move) storage.verifyExplorerDocument(destination, destinationId, true);
                    Set<String> names = new HashSet<>();
                    if (move) for (ProjectStorage.Entry entry : storage.list(destination)) names.add(entry.name);
                    for (Row row : rows) {
                        try {
                            storage.verifyExplorerDocument(row.file, row.documentId, row.dir);
                            if (move && (isInside(destination, row.file)
                                    || sameFile(destination, row.file.getParentFile())
                                    || !names.add(row.file.getName())))
                                throw new IOException("Conflicting move destination");
                        } catch (IOException | RuntimeException error) {
                            failed.add(relativePath(storage.getRoot(), row.file));
                            Log.w(TAG, "Batch preflight failed", error);
                        }
                    }
                }
                preflightPassed = failed.isEmpty();
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Batch destination unavailable", error);
                failed.add(destination == null ? storage.getDisplayName()
                        : relativePath(storage.getRoot(), destination));
            }

            if (preflightPassed) {
                for (Row row : rows) {
                    if (host.isDisposed() || !host.isCurrent() || host.storage() != storage) break;
                    try {
                        synchronized (storage) {
                            storage.verifyExplorerDocument(row.file, row.documentId, row.dir);
                            if (move) {
                                storage.verifyExplorerDocument(destination, destinationId, true);
                                storage.verifyMoveDestination(destination, row.file.getName());
                                storage.move(row.file, destination);
                            } else if (!storage.delete(row.file, () ->
                                    cleanupFailed.add(relativePath(storage.getRoot(), row.file)))) {
                                throw new IOException("Provider refused deletion");
                            }
                        }
                        completed.add(row);
                    } catch (IOException | RuntimeException error) {
                        Log.w(TAG, "Batch file operation failed", error);
                        failed.add(relativePath(storage.getRoot(), row.file));
                    }
                }
            }
            final boolean passed = preflightPassed;
            activity.runOnUiThread(() -> {
                batchInProgress = false;
                if (host.isDisposed() || !host.isCurrent() || host.storage() != storage
                        || activity.isFinishing() || activity.isDestroyed()) return;
                progress.dismiss();
                for (Row row : completed) {
                    host.editor().closeTabsInside(row.file);
                    if (move) updateExpandedAfterMove(row.file, new File(destination, row.file.getName()), destination);
                    else expanded.removeIf(path -> isInside(new File(path), row.file));
                }
                host.editor().reconcileExternalTabs();
                renderTree();
                host.saveState();
                host.updatePlayButton();
                if (singleDelete) {
                    if (completed.isEmpty()) CodeLoveNotice.error(activity, R.string.cl_cannot_delete);
                    else if (!cleanupFailed.isEmpty()) CodeLoveNotice.error(activity, R.string.cl_node_delete_metadata_failed);
                    return;
                }
                String detail = activity.getString(R.string.cl_batch_result_count, completed.size(), rows.size());
                if (!passed) detail += "\n\n" + activity.getString(R.string.cl_batch_not_started);
                if (!failed.isEmpty()) detail += "\n\n" + activity.getString(R.string.cl_batch_failed)
                        + "\n" + android.text.TextUtils.join("\n", failed);
                if (!cleanupFailed.isEmpty()) detail += "\n\n" + activity.getString(R.string.cl_node_delete_metadata_failed)
                        + "\n" + android.text.TextUtils.join("\n", cleanupFailed);
                CodeLoveModal.message(activity, activity.getString(move ? R.string.cl_move_to : R.string.cl_delete),
                        detail, activity.getString(android.R.string.ok));
            });
        }, "CodeLove-FileBatch").start();
    }

    private boolean isMoveMetadataPath(File file) {
        return isInside(file, new File(host.project(), NodeGraphStore.DIRECTORY));
    }

    private void collectMoveFolders(File directory, List<File> targets, List<File> out) throws IOException {
        if (directory == null || !isInside(directory, host.project())
                || isMoveMetadataPath(directory)) return;
        for (File target : targets) if (isInside(directory, target)) return;
        out.add(directory);

        if (out.size() >= 200) return;
        if (host.storage() != null && host.storage().contains(directory)) {
            List<ProjectStorage.Entry> children = host.storage().list(directory);
            for (ProjectStorage.Entry entry : children) {
                if (entry.directory) {
                    collectMoveFolders(entry.file, targets, out);
                    if (out.size() >= 200) return;
                }
            }
        } else {
            File[] children = directory.listFiles();
            if (children == null) return;
            Arrays.sort(children, new Comparator<File>() {
                @Override public int compare(File a, File b) {
                    return a.getName().compareToIgnoreCase(b.getName());
                }
            });
            for (File child : children) {
                if (child.isDirectory()) {
                    collectMoveFolders(child, targets, out);
                    if (out.size() >= 200) return;
                }
            }
        }
    }

    private void moveItem(final File target, final File destination) {
        if (host.project() == null || destination == null
            || sameFile(target, host.project()) || sameFile(target, destination)
            || !isInside(target, host.project()) || !isInside(destination, host.project())
            || isInside(destination, target)
            || isMoveMetadataPath(destination)) {
            host.toast(activity.getString(R.string.cl_invalid_destination));
            return;
        }

        final File targetParent = target.getParentFile();
        if (targetParent != null && sameFile(targetParent, destination)) {
            host.toast(activity.getString(R.string.cl_already_there));
            return;
        }

        final File editedFile = host.editor().isOpen() ? host.editor().getFile() : null;
        if (!host.editor().canCloseTabsInside(target)) return;

        host.playback.cancelPendingPlayback();
        host.playback.clearPlaying();

        final String editedRelativePath = editedFile != null && isInside(editedFile, target)
            ? relativePath(target, editedFile) : null;

        try {
            File moved;
            if (host.storage() != null && host.storage().contains(target)) {
                moved = host.storage().move(target, destination).getAbsoluteFile();
            } else {
                moved = FileOps.move(target, destination);
            }

            if (moved == null) {
                CodeLoveNotice.error(activity, R.string.cl_cannot_move);
                return;
            }

            host.editor().closeTabsInside(target);
            updateExpandedAfterMove(target, moved, destination);
            renderTree();
            host.toast(activity.getString(R.string.cl_locale_export_14));
            if (editedRelativePath != null) reopenMovedFile(moved, editedRelativePath);
            host.saveState();
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "File operation failed", e);
            CodeLoveNotice.error(activity, R.string.cl_cannot_move);
            renderTree();
        }
    }

    private void updateExpandedAfterMove(File target, File moved, File destination) {
        updateExpandedPaths(target, moved);
        expanded.add(destination.getAbsolutePath());
    }

    private void updateExpandedPaths(File target, File moved) {
        String oldPath = target.getAbsolutePath();
        String newPath = moved.getAbsolutePath();
        Set<String> next = new HashSet<>();
        for (String path : expanded) {
            if (path.equals(oldPath) || path.startsWith(oldPath + File.separator))
                next.add(newPath + path.substring(oldPath.length()));
            else next.add(path);
        }
        expanded.clear();
        expanded.addAll(next);
    }

    private String relativePath(File rootDir, File file) {
        String rootPath = rootDir.getAbsolutePath();
        String filePath = file.getAbsolutePath();
        if (!isInside(file, rootDir) || sameFile(file, rootDir)) return "";
        return filePath.substring(rootPath.length() + 1);
    }

    private void reopenMovedFile(File moved, String relative) {
        // moveDocument already registered the moved entry. Only descendants need resolving.
        File reopened = relative.isEmpty() ? moved : new File(moved, relative);
        try {
            ProjectStorage storage = host.storage();
            if (!relative.isEmpty() && storage != null
                    && (!reopened.equals(storage.resolveOpenDocument(reopened)) || !storage.isFile(reopened))) {
                throw new IOException("Moved document is unavailable");
            }
            openInEditor(reopened);
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot reopen document after move", error);
            CodeLoveNotice.error(activity, R.string.cl_file_unopenable);
        }
    }

    void newFile(final File folder) {
        final ProjectStorage storage = host.storage();
        if (storage == null || !storage.contains(folder)) {
            newFileName(folder, false, storage, null);
            return;
        }
        try {
            final String folderId = storage.explorerDocumentId(folder);
            host.overlay().chooseFileEditor(
                    () -> newFileName(folder, false, storage, folderId),
                    () -> newFileName(folder, true, storage, folderId),
                    storage.isLocal() ? () -> newSprite(folder, storage, folderId) : null,
                    storage.isLocal() ? () -> newScene(folder, storage, folderId) : null);
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot identify file destination", error);
            CodeLoveNotice.error(activity, R.string.cl_cannot_create_file);
        }
    }

    private static String spriteName(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".png") ? name : name + ".png";
    }

    private void newSprite(File folder, ProjectStorage storage, String folderId) {
        host.overlay().askText(activity.getString(R.string.cl_add_file_in, folder.getName()),
                "", activity.getString(R.string.cl_create), true,
                name -> !isSafeName(name) || name.equalsIgnoreCase(".png")
                        ? activity.getString(R.string.cl_invalid_file_name)
                        : translatedNameError(FileOps.checkName(folder, spriteName(name))),
                name -> {
                    if (host.isDisposed() || host.storage() != storage) return;
                    try {
                        storage.verifyExplorerDocument(folder, folderId, true);
                        host.playback.cancelPendingPlayback();
                        activity.startActivity(PixelFile.intent(activity, storage,
                                new File(folder, spriteName(name)), true));
                    } catch (IOException | RuntimeException error) {
                        CodeLoveNotice.error(activity, R.string.cl_cannot_create_file);
                    }
                });
    }

    void newProjectScene() {
        ProjectStorage storage = host.storage();
        File folder = host.project();
        if (!canStartBatch(storage) || !storage.isLocal() || folder == null
                || host.playback.isPlaying() || host.playback.isPreparing()) return;
        try {
            newScene(folder, storage, storage.explorerDocumentId(folder));
        } catch (IOException | RuntimeException error) {
            CodeLoveNotice.error(activity, R.string.s3_open_error);
        }
    }

    private static String sceneName(String name) {
        return Scene3dFile.isScene(name) ? name : name + ".cl3d";
    }

    private void newScene(File folder, ProjectStorage storage, String folderId) {
        host.overlay().askText(activity.getString(R.string.cl_add_file_in, folder.getName()),
                "", activity.getString(R.string.cl_create), true,
                name -> !isSafeName(name) || name.equalsIgnoreCase(".cl3d")
                        ? activity.getString(R.string.cl_invalid_file_name)
                        : translatedNameError(FileOps.checkName(folder, sceneName(name))),
                name -> {
                    if (host.isDisposed() || host.storage() != storage) return;
                    try {
                        storage.verifyExplorerDocument(folder, folderId, true);
                        host.playback.cancelPendingPlayback();
                        activity.startActivity(Scene3dFile.intent(activity, storage,
                                new File(folder, sceneName(name)), true));
                    } catch (IOException | RuntimeException error) {
                        CodeLoveNotice.error(activity, R.string.s3_open_error);
                    }
                });
    }

    private void newFileName(final File folder, boolean visual, ProjectStorage storage, String folderId) {
        host.overlay().askText(activity.getString(R.string.cl_add_file_in, folder.getName()),
            "", activity.getString(R.string.cl_create), true,
            text -> {
                String name = FileOps.withDefaultExtension(text);
                if (!isSafeName(text) || !isSafeName(name))
                    return activity.getString(R.string.cl_invalid_file_name);
                if (visual && !name.toLowerCase(Locale.ROOT).endsWith(".lua"))
                    return activity.getString(R.string.cl_create_node_lua_only);
                if (storage != null && storage.contains(folder)) return null;
                return FileOps.checkName(folder, name);
            },
            text -> {
                String name = FileOps.withDefaultExtension(text);
                Runnable create = () -> createEditorFile(folder, name, visual, storage, folderId);
                // Reuse the normal mode-switch confirmations before creating anything.
                host.setNodeMode(visual, false, create);
            });
    }

    private void createEditorFile(File folder, String name, boolean visual, ProjectStorage storage, String folderId) {
        if (host.isDisposed() || host.storage() != storage || host.isNodeMode() != visual) return;
        host.playback.cancelPendingPlayback();
        File file;
        if (storage != null && storage.contains(folder)) {
            try {
                synchronized (storage) {
                    storage.verifyExplorerDocument(folder, folderId, true);
                    file = (visual ? storage.createNodeFile(folder, name) : storage.createFile(folder, name)).file;
                }
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "File operation failed", e);
                CodeLoveNotice.error(activity, R.string.cl_cannot_create_file);
                return;
            }
        } else {
            if (visual) {
                CodeLoveNotice.show(activity, R.string.cl_node_saf_required);
                return;
            }
            file = FileOps.createFile(folder, name);
        }
        if (file == null) {
            CodeLoveNotice.error(activity, R.string.cl_cannot_create_file);
            return;
        }
        enterProjectOf(file);
        expanded.add(folder.getAbsolutePath());
        renderTree();
        openInEditor(file);
    }

    void newFolder(final File parent) {
        host.overlay().askText(activity.getString(R.string.cl_add_folder_in, parent.getName()),
            "", activity.getString(R.string.cl_create), host.isNodeMode(),
            text -> {
                if (host.storage() != null && host.storage().contains(parent)) {
                    return isSafeName(text) ? null : activity.getString(R.string.cl_invalid_folder_name);
                }
                return translatedNameError(FileOps.checkName(parent, text));
            },
            text -> {
                host.playback.cancelPendingPlayback();
                File folder;
                if (host.storage() != null && host.storage().contains(parent)) {
                    try {
                        folder = host.storage().createDirectory(parent, text).file;
                    } catch (IOException | RuntimeException e) {
                        Log.w(TAG, "File operation failed", e);
                        CodeLoveNotice.error(activity, R.string.cl_cannot_create_folder);
                        return;
                    }
                } else {
                    folder = FileOps.createFolder(parent, text);
                }
                if (folder == null) {
                    CodeLoveNotice.error(activity, R.string.cl_cannot_create_folder);
                    return;
                }
                enterProjectOf(folder);
                expanded.add(parent.getAbsolutePath());
                expanded.add(folder.getAbsolutePath());
                renderTree();
            });
    }

    private void enterProjectOf(File file) {
        File project = projectOf(file);
        if (project != null && (host.project() == null || !sameFile(project, host.project()))) {
            host.projects.selectProject(project);
        }
    }

    /** FileOps e Java puro; apenas os textos mostrados sao traduzidos. */
    private String translatedNameError(String error) {
        if (error == null) return null;
        if (error.startsWith("Nome muito longo (maximo "))
            return activity.getString(R.string.cl_fileops_long);
        if (error.startsWith("O nome nao pode ter "))
            return activity.getString(R.string.cl_fileops_chars);
        if (error.equals("Digite um nome."))
            return activity.getString(R.string.cl_fileops_enter);
        if (error.equals("Esse nome nao e permitido."))
            return activity.getString(R.string.cl_fileops_disallowed);
        if (error.equals("O nome nao pode terminar com ponto ou espaco."))
            return activity.getString(R.string.cl_fileops_ending);
        if (error.equals("Nomes terminados em .tmp sao reservados."))
            return activity.getString(R.string.cl_fileops_reserved);
        if (error.equals("Ja existe um item com esse nome."))
            return activity.getString(R.string.cl_fileops_exists);
        return error;
    }

    private void rename(final File target) {
        final File parent = target.getParentFile();
        host.overlay().askText(activity.getString(R.string.cl_rename), target.getName(), activity.getString(R.string.cl_rename), host.isNodeMode(),
            text -> text.equals(target.getName()) ? null
                : ((host.storage() != null && host.storage().contains(target))
                    ? (isSafeName(text) ? null : activity.getString(R.string.cl_invalid_name))
                    : translatedNameError(FileOps.checkName(parent, text))),
            text -> {
                if (text.equals(target.getName())) return;
                if (host.storage() != null && host.storage().contains(target)) {
                    doDirectRename(target, text);
                } else {
                    doRename(target, new File(parent, text));
                }
            });
    }

    private void doDirectRename(File target, String newName) {
        boolean isActiveProject = host.project() != null && sameFile(target, host.project());
        File editedFile = host.editor().isOpen() ? host.editor().getFile() : null;
        if (!host.editor().canCloseTabsInside(target)) return;

        host.playback.cancelPendingPlayback();
        try {
            File dest = host.storage().rename(target, newName).getAbsoluteFile();
            host.editor().closeTabsInside(target);
            updateExpandedPaths(target, dest);

            if (isActiveProject) {
                host.setProjectFile(dest);
                host.projectTitle().setText(host.storage().getDisplayName());
            }
            renderTree();
            if (editedFile != null && sameFile(editedFile, target)) openInEditor(dest);
            host.saveState();
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "File operation failed", e);
            CodeLoveNotice.error(activity, R.string.cl_cannot_rename);
        }
    }

    private void doRename(File target, File dest) {
        boolean isActiveProject = host.project() != null && sameFile(target, host.project());
        File editedFile = host.editor().isOpen() ? host.editor().getFile() : null;
        if (!host.editor().canCloseTabsInside(target)) return;

        host.playback.cancelPendingPlayback();
        if (!target.renameTo(dest)) {
            CodeLoveNotice.error(activity, R.string.cl_cannot_rename);
            renderTree();
            return;
        }

        host.editor().closeTabsInside(target);
        updateExpandedPaths(target, dest);

        if (isActiveProject) {
            host.setProjectFile(dest);
            host.projectTitle().setText(dest.getName());
            host.playback.clearPlaying();
            host.updatePlayButton();
        } else if (host.project() != null && isInside(target, host.project())) {
            host.playback.clearPlaying();
            host.updatePlayButton();
        }

        renderTree();
        if (editedFile != null && sameFile(editedFile, target)) openInEditor(dest);
        host.saveState();
    }

    private void delete(Row row) {
        ProjectStorage storage = host.storage();
        String what = "\"" + row.file.getName() + "\"";
        String message = activity.getString(row.dir ? R.string.cl_confirm_delete_folder
                : R.string.cl_confirm_delete_file, what);
        host.overlay().confirm(message, activity.getString(R.string.cl_delete), () -> {
            if (storage != null) {
                performFileBatch(storage, java.util.Collections.singletonList(row), null, null);
            } else if (host.storage() == null && !batchInProgress && host.editor().canCloseTabsInside(row.file)) {
                deleteLocal(row.file);
            }
        });
    }

    private void deleteLocal(File target) {
        host.playback.cancelPendingPlayback();
        batchInProgress = true;
        Dialog progress = CodeLoveModal.progress(activity, activity.getString(R.string.cl_delete),
                activity.getString(R.string.cl_batch_working));
        new Thread(() -> {
            boolean deleted;
            try {
                deleted = FileOps.deleteRecursive(target);
            } catch (RuntimeException error) {
                Log.w(TAG, "Local deletion failed", error);
                deleted = false;
            }
            final boolean ok = deleted;
            activity.runOnUiThread(() -> {
                batchInProgress = false;
                if (activity.isFinishing() || activity.isDestroyed()) return;
                progress.dismiss();
                if (!host.isDisposed() && host.isCurrent() && host.storage() == null) finishLocalDelete(target, ok);
            });
        }, "CodeLove-LocalDelete").start();
    }

    private void finishLocalDelete(File target, boolean ok) {
        if (!ok) {
            CodeLoveNotice.error(activity, R.string.cl_cannot_delete);
            return;
        }

        host.editor().closeTabsInside(target);
        expanded.remove(target.getAbsolutePath());

        if (host.project() != null && sameFile(target, host.project())) {
            host.playback.deleteRuntimeProject();
            host.setProjectFile(null);
            host.setProjectStorage(null);
            host.playback.clearPlaying();
            host.projectTitle().setText("CodeLove");
            host.placeholder().setVisibility(View.VISIBLE);
            host.updatePlayButton();
            host.editor().setStorage(null);
        } else if (host.project() != null && isInside(target, host.project())) {
            host.playback.clearPlaying();
            host.updatePlayButton();
        }
        renderTree();
        host.saveState();
    }

    private boolean isSafeName(String name) {
        return name != null && !name.trim().isEmpty()
            && !name.equals(".") && !name.equals("..")
            && name.indexOf('/') < 0 && name.indexOf('\\') < 0;
    }

    void openInEditor(File file) {
        if (Scene3dFile.isScene(file.getName())) {
            ProjectStorage storage = host.storage();
            if (storage == null || !storage.isLocal() || !storage.contains(file)
                    || host.playback.isPlaying() || host.isDisposed()) {
                CodeLoveNotice.error(activity, R.string.s3_open_error);
                return;
            }
            try {
                host.playback.cancelPendingPlayback();
                activity.startActivity(Scene3dFile.intent(activity, storage, file, false));
            } catch (IOException | RuntimeException error) {
                CodeLoveNotice.error(activity, R.string.s3_open_error);
            }
            return;
        }
        if (LoveArchivePlayback.isLoveName(file.getName())) {
            if (host.playback.isPreparing() || host.playback.isPlaying() || host.isDisposed()) return;
            if (!host.editorChangesAreSaved(R.string.cl_save_before_play)) return;
            try {
                Uri uri = host.storage() != null && host.storage().contains(file)
                    ? host.storage().uriForExternalView(file) : Uri.fromFile(file);
                CodeLoveModal.choose(activity, file.getName(),
                    activity.getString(R.string.cl_love_import_choice),
                    activity.getString(R.string.cl_love_open_run),
                    () -> LoveArchivePlayback.open(activity, uri, null, false),
                    activity.getString(R.string.cl_love_import),
                    () -> host.projects.chooseLoveDestination(uri, file.getName()));
            } catch (IOException | RuntimeException e) {
                CodeLoveNotice.error(activity, R.string.cl_love_open_failed);
            }
            return;
        }
        String extension = android.webkit.MimeTypeMap.getFileExtensionFromUrl(
            android.net.Uri.encode(file.getName()));
        String mime = android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension.toLowerCase(java.util.Locale.ROOT));
        if (mime != null && (mime.startsWith("image/") || mime.startsWith("audio/"))) {
            openExternalMedia(file, mime);
            return;
        }
        if (EditorTextCodec.isNonTextFilename(file.getName())
                || (mime != null && (mime.startsWith("video/") || mime.startsWith("font/")))) {
            CodeLoveNotice.show(activity, R.string.cl_file_not_text_editable);
            return;
        }
        host.editor().setStorage(host.storage() != null && host.storage().contains(file)
            ? host.storage() : null);
        try {
            if (host.editor().open(file)) {
                host.setDrawerOpen(false);
                if (host.saveIcon() != null) host.saveIcon().setKind(WorkspaceIconView.SAVE);
                host.applyLayout();
                renderTree();
                host.saveState();
            } else if (!host.editor().hasUnsavedChanges()) {
                CodeLoveNotice.error(activity, R.string.cl_file_unopenable);
            }
        } catch (EditorTextCodec.InvalidEncodingException error) {
            CodeLoveNotice.error(activity, R.string.cl_invalid_utf8);
        }
    }

    private void openExternalMedia(File file, String mime) {
        try {
            Uri uri;
            if (host.storage() != null && host.storage().contains(file)) {
                uri = host.storage().uriForExternalView(file);
            } else {
                File root = activity.getExternalFilesDir(null);
                if (root == null) throw new IOException("Storage unavailable");
                String base = root.getCanonicalPath() + File.separator;
                String path = file.getCanonicalPath();
                if (!path.startsWith(base)) throw new IOException("Outside provider root");
                uri = android.provider.DocumentsContract.buildDocumentUri(
                    activity.getPackageName() + ".documents", "root:" + path.substring(base.length()));
            }
            Intent view = new Intent(Intent.ACTION_VIEW);
            view.setDataAndType(uri, mime);
            view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.setClipData(android.content.ClipData.newRawUri(file.getName(), uri));
            ProjectStorage storage = host.storage();
            if (PixelFile.supported(mime) && storage != null && storage.isLocal() && storage.contains(file)) {
                Intent chooser = Intent.createChooser(view, null);
                // Initial targets can occupy a separate page on One UI. Let the resolver
                // rank the private editor alongside the normal image viewers instead.
                chooser.putExtra(Intent.EXTRA_ALTERNATE_INTENTS,
                        new Intent[]{PixelFile.intent(activity, storage, file, false)});
                activity.startActivity(chooser);
            } else {
                activity.startActivity(view);
            }
        } catch (android.content.ActivityNotFoundException e) {
            CodeLoveNotice.error(activity, R.string.cl_external_media_no_app);
        } catch (Exception e) {
            CodeLoveNotice.error(activity, R.string.cl_external_media_failed);
        }
    }

    void onFileSaved(File file) {
        if (host.project() != null && isInside(file, host.project())) {
            host.playback.cancelPendingPlayback();
            host.playback.clearPlaying();
            host.updatePlayButton();
        }
    }

    private int colorFor(Row row) {
        if (row.dir) {
            return COLOR_FOLDER;
        }
        String name = row.file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".lua")) {
            return COLOR_LUA;
        }
        if (name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg")
            || name.endsWith(".gif") || name.endsWith(".webp")) {
            return COLOR_IMAGE;
        }
        return COLOR_OTHER;
    }

    /** Linha vertical fina que liga pais e filhos na arvore. */
    private static final class GuideView extends View {
        private final Paint paint = new Paint();

        GuideView(Context context) {
            super(context);
            paint.setColor(COLOR_BORDER);
            paint.setStrokeWidth(2f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float x = getWidth() / 2f;
            canvas.drawLine(x, 0f, x, (float) getHeight(), paint);
        }
    }
}
