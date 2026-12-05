package org.love2d.android;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Experimental visual editor; the selected project's SAF files own its diagrams. */
final class NodeEditorView extends FrameLayout {
    private final Activity activity;
    private final OverlayUi ui;
    private final TextView hint, zoomReset;
    interface SaveGraph { void save(NodeGraph graph, String previousMetadata); }
    private final Runnable dirtyChanged;
    private final SaveGraph saveAction;
    private final LinkedHashMap<String, String> savedMetadata = new LinkedHashMap<>();
    private DirectSafStorage graphStorage;
    private final FrameLayout add, delete, unlink, parameters, preview, save;
    private final WorkspaceIconView addIcon, deleteIcon, unlinkIcon, parametersIcon, previewIcon, saveIcon;
    private final TextView saveStatus;
    private boolean lastDirty;
    private boolean loadFailed;
    private Dialog catalogDialog;
    private final LinearLayout toolbar;
    private final GridCanvas grid;
    private final LinkedHashMap<String, NodeGraph> graphs = new LinkedHashMap<>();
    private File file;
    private String graphKey;
    private NodeGraph graph;
    private NodeGraph.Node selected, pending;
    private boolean landscapeAvailable = true;

    NodeEditorView(Activity activity, OverlayUi ui, Runnable dirtyChanged, SaveGraph saveAction) {
        super(activity);
        this.activity = activity;
        this.ui = ui;
        this.dirtyChanged = dirtyChanged;
        this.saveAction = saveAction;
        setFocusableInTouchMode(true);
        grid = new GridCanvas();
        addView(grid, new LayoutParams(-1, -1));
        hint = new TextView(activity);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(12), dp(52), dp(12), dp(52));
        addView(hint, new LayoutParams(-1, -1));

        toolbar = new LinearLayout(activity);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        addIcon = new WorkspaceIconView(activity, WorkspaceIconView.PLUS, Workspace.COLOR_FOLDER);
        deleteIcon = new WorkspaceIconView(activity, WorkspaceIconView.NODE_DELETE, Workspace.COLOR_TEXT);
        unlinkIcon = new WorkspaceIconView(activity, WorkspaceIconView.NODE_UNLINK, Workspace.COLOR_TEXT);
        add = iconControl(addIcon);
        delete = iconControl(deleteIcon);
        unlink = iconControl(unlinkIcon);
        parametersIcon = new WorkspaceIconView(activity, WorkspaceIconView.SETTINGS, Workspace.COLOR_TEXT);
        previewIcon = new WorkspaceIconView(activity, WorkspaceIconView.CODE, Workspace.COLOR_TEXT);
        parameters = iconControl(parametersIcon);
        preview = iconControl(previewIcon);
        saveIcon = new WorkspaceIconView(activity, WorkspaceIconView.SAVE, Workspace.COLOR_TEXT);
        save = iconControl(saveIcon);
        for (FrameLayout control : new FrameLayout[]{add, delete, unlink, parameters, preview, save}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(44), dp(40));
            p.rightMargin = dp(4);
            toolbar.addView(control, p);
        }
        LayoutParams tools = new LayoutParams(-2, dp(40), Gravity.TOP | Gravity.START);
        tools.setMargins(dp(5), dp(5), dp(5), 0);
        addView(toolbar, tools);
        add.setOnClickListener(v -> showCatalog());
        delete.setOnClickListener(v -> {
            if (graph != null && selected != null) {
                graph.remove(selected);
                selected = pending = null;
                refreshContent();
            }
        });
        unlink.setOnClickListener(v -> {
            if (graph != null && selected != null) {
                if (selected.kind.isValue()) graph.disconnectDataOutput(selected);
                else if (selected.dataSource() != null) graph.disconnectDataInput(selected);
                else graph.disconnect(selected);
                pending = null;
                refreshContent();
            }
        });

        parameters.setOnClickListener(v -> showParameters());
        preview.setOnClickListener(v -> showPreview());
        save.setOnClickListener(v -> saveGraph());

        saveStatus = new TextView(activity);
        saveStatus.setTextSize(11);
        saveStatus.setPadding(dp(8), dp(5), dp(8), dp(5));
        LayoutParams status = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        status.setMargins(dp(5), 0, 0, dp(5));
        addView(saveStatus, status);

        zoomReset = control();
        zoomReset.setOnClickListener(v -> grid.reset());
        LayoutParams zoom = new LayoutParams(dp(58), dp(36), Gravity.BOTTOM | Gravity.END);
        zoom.setMargins(0, 0, dp(5), dp(5));
        addView(zoomReset, zoom);
        applyLanguage();
        applyAppearance();
        updateZoom();
    }

    private FrameLayout iconControl(WorkspaceIconView icon) {
        FrameLayout frame = new FrameLayout(activity);
        frame.setFocusable(true);
        frame.addView(icon, new LayoutParams(dp(20), dp(20), Gravity.CENTER));
        return frame;
    }

    private void labelControl(View control, int resource) {
        String label = activity.getString(resource);
        control.setContentDescription(label);
        if (android.os.Build.VERSION.SDK_INT >= 26) control.setTooltipText(label);
    }

    private TextView control() {
        TextView v = new TextView(activity);
        v.setGravity(Gravity.CENTER);
        v.setTextSize(12);
        v.setPadding(dp(10), 0, dp(10), 0);
        v.setFocusable(true);
        return v;
    }

    private static String graphIdentity(File file, EditorRecoveryStore.Target target) {
        if (file == null) return null;
        return target == null ? "local:" + file.getAbsolutePath()
                : "saf:" + target.project + "\u0000" + target.document;
    }

    void setFile(File selectedFile, EditorRecoveryStore.Target target,
                 DirectSafStorage storage, String originalLua) {
        String nextKey = graphIdentity(selectedFile, target);
        if (Objects.equals(file, selectedFile) && Objects.equals(graphKey, nextKey)
                && graphStorage == storage && graph != null) {
            if (savedMetadata.get(graphKey) != null && !graph.preview().code.equals(originalLua))
                graph.markChanged();
            refreshContent();
            return;
        }
        file = selectedFile;
        graphKey = nextKey;
        graphStorage = storage;
        selected = pending = null;
        graph = null;
        loadFailed = false;
        if (file != null && storage != null && target != null
                && file.getName().toLowerCase(Locale.ROOT).endsWith(".lua")) {
            graph = graphs.get(graphKey);
            if (graph == null || !graph.isDirty()) {
                try {
                    File metadata = storage.nodeMetadata(file, false, false);
                    String raw = metadata == null ? null : storage.readText(metadata, EditorRecoveryStore.MAX_BYTES);
                    if (metadata != null && raw == null) throw new java.io.IOException("Unreadable diagram");
                    if ("".equals(raw)) raw = null;
                    graph = raw == null ? new NodeGraph() : NodeGraphStore.decode(raw);
                    graphs.put(graphKey, graph);
                    savedMetadata.put(graphKey, raw);
                } catch (java.io.IOException | RuntimeException error) {
                    android.util.Log.w("CodeLove", "Cannot load project Node diagram", error);
                    graph = null;
                    loadFailed = true;
                }
            }
            if (graph != null && savedMetadata.get(graphKey) != null
                    && !graph.preview().code.equals(originalLua)) {
                graph.markChanged();
                CodeLoveNotice.show(activity, R.string.cl_node_source_differs);
            }
        }
        grid.reset();
        refreshContent();
    }

    boolean isCurrentGraph(NodeGraph expected) { return graph == expected && graphKey != null; }

    void metadataWritten(NodeGraph expected, String metadata) {
        if (isCurrentGraph(expected)) savedMetadata.put(graphKey, metadata);
    }

    void graphSaved(NodeGraph expected) {
        if (isCurrentGraph(expected)) {
            graph.markSaved();
            refreshContent();
        }
    }

    void forgetCleanGraph(File file, EditorRecoveryStore.Target target) {
        String key = graphIdentity(file, target);
        NodeGraph cached = graphs.get(key);
        if (cached != null && !cached.isDirty()) {
            graphs.remove(key);
            savedMetadata.remove(key);
        }
    }

    boolean isDirty(File file, EditorRecoveryStore.Target target) {
        NodeGraph value = graphs.get(graphIdentity(file, target));
        return value != null && value.isDirty();
    }

    boolean hasDirtyGraphs() {
        for (NodeGraph value : graphs.values()) if (value.isDirty()) return true;
        return false;
    }

    void clearSession() {
        graphs.clear();
        savedMetadata.clear();
        graphStorage = null;
        file = null;
        graphKey = null;
        graph = null;
        selected = pending = null;
        loadFailed = false;
        lastDirty = false;
        grid.reset();
        refreshContent();
    }

    private void saveGraph() {
        if (graph == null || !graph.isDirty() || graphKey == null) return;
        saveAction.save(graph, savedMetadata.get(graphKey));
    }

    private void updateSaveState() {
        boolean dirty = graph != null && graph.isDirty();
        save.setEnabled(landscapeAvailable && dirty);
        save.setAlpha(save.isEnabled() ? 1f : 0.45f);
        saveIcon.setAppearanceColor(dirty ? Workspace.COLOR_FOLDER : Workspace.COLOR_TEXT);
        saveStatus.setVisibility(landscapeAvailable && graph != null ? VISIBLE : GONE);
        saveStatus.setText(dirty ? R.string.cl_node_unsaved : R.string.cl_node_saved);
        saveStatus.setTextColor(dirty ? Workspace.COLOR_FOLDER : Workspace.COLOR_MUTED);
        if (lastDirty != dirty) {
            lastDirty = dirty;
            dirtyChanged.run();
        }
    }

    NodeGraph.Preview playbackPreview(EditorRecoveryStore.Target target) {
        if (target == null || graph == null || !landscapeAvailable
                || !Objects.equals(graphKey, graphIdentity(file, target))) return null;
        return graph.preview();
    }

    void setLandscapeAvailable(boolean available) {
        if (landscapeAvailable == available) return;
        landscapeAvailable = available;
        refreshContent();
    }

    void applyLanguage() {
        labelControl(add, R.string.cl_node_add);
        labelControl(delete, R.string.cl_node_delete);
        labelControl(unlink, R.string.cl_node_disconnect);
        labelControl(parameters, R.string.cl_node_parameters);
        labelControl(preview, R.string.cl_node_preview);
        labelControl(save, R.string.cl_node_save);
        zoomReset.setContentDescription(activity.getString(R.string.cl_node_reset_zoom));
        grid.setContentDescription(activity.getString(R.string.cl_node_canvas));
        refreshContent();
    }

    private void refreshContent() {
        boolean active = landscapeAvailable && graph != null;
        grid.setVisibility(active ? VISIBLE : GONE);
        toolbar.setVisibility(active ? VISIBLE : GONE);
        zoomReset.setVisibility(active ? VISIBLE : GONE);
        hint.setVisibility(!active || graph.nodes().isEmpty() ? VISIBLE : GONE);
        hint.setText(!landscapeAvailable ? R.string.cl_node_landscape_required
                : loadFailed ? R.string.cl_node_load_failed
                : graph == null ? R.string.cl_node_choose_lua : R.string.cl_node_empty);
        delete.setEnabled(active && selected != null);
        unlink.setEnabled(active && selected != null && (selected.next != null
                || selected.dataSource() != null || graph.hasDataConsumers(selected)));
        delete.setAlpha(delete.isEnabled() ? 1f : 0.45f);
        unlink.setAlpha(unlink.isEnabled() ? 1f : 0.45f);
        parameters.setEnabled(active && selected != null && selected.kind.parameterType != null);
        parameters.setAlpha(parameters.isEnabled() ? 1f : 0.45f);
        preview.setEnabled(active);
        updateSaveState();
        grid.invalidate();
    }

    private int categoryColor(boolean action) {
        return action ? (Workspace.isLightTheme() ? 0xFF247958 : 0xFF79C5A2)
                : Workspace.COLOR_LUA;
    }

    private int dataColor() {
        return Workspace.isLightTheme() ? 0xFF7047A6 : 0xFFBB9CEB;
    }

    private int categoryColor(NodeGraph.Category category) {
        return category == NodeGraph.Category.VALUES ? dataColor()
                : categoryColor(category != NodeGraph.Category.EVENTS);
    }

    private String nodeTitle(NodeGraph.Kind kind) {
        switch (kind) {
            case TEXT: return activity.getString(R.string.cl_node_value_text);
            case NUMBER: return activity.getString(R.string.cl_node_value_number);
            case BOOLEAN: return activity.getString(R.string.cl_node_value_boolean);
            default: return kind.title;
        }
    }

    private TextView catalogText(String text, int size, int color) {
        TextView label = new TextView(activity);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        return label;
    }

    private int catalogCategoryLabel(NodeGraph.Category category) {
        switch (category) {
            case EVENTS: return R.string.cl_node_events;
            case VALUES: return R.string.cl_node_category_values;
            case DEBUG: return R.string.cl_node_category_debug;
            default: throw new IllegalArgumentException("Unknown node category");
        }
    }

    private void showCatalog() {
        if (!landscapeAvailable || graph == null || catalogDialog != null
                || activity.isFinishing() || activity.isDestroyed()) return;
        final NodeGraph current = graph;
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        catalogDialog = dialog;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setBackground(surface(Workspace.COLOR_PANEL, 16));
        panel.setClipToOutline(true);
        panel.setFocusableInTouchMode(true);

        LinearLayout heading = new LinearLayout(activity);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = catalogText(activity.getString(R.string.cl_node_catalog), 16, Workspace.COLOR_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout close = iconControl(new WorkspaceIconView(activity, WorkspaceIconView.CLOSE, Workspace.COLOR_TEXT));
        close.setBackground(surface(Workspace.COLOR_FIELD, 8));
        close.setContentDescription(activity.getString(android.R.string.cancel));
        close.setOnClickListener(view -> dialog.dismiss());
        heading.addView(close, new LinearLayout.LayoutParams(dp(40), dp(36)));
        panel.addView(heading);

        EditText search = new EditText(activity);
        search.setSingleLine(true);
        search.setTextSize(13);
        search.setTextColor(Workspace.COLOR_TEXT);
        search.setHintTextColor(Workspace.COLOR_MUTED);
        search.setHint(R.string.cl_node_search);
        search.setContentDescription(activity.getString(R.string.cl_node_search));
        search.setPadding(dp(10), 0, dp(10), 0);
        search.setBackground(surface(Workspace.COLOR_FIELD, 10));
        search.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(-1, dp(38));
        searchParams.setMargins(0, dp(6), 0, dp(6));
        panel.addView(search, searchParams);

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        java.util.EnumSet<NodeGraph.Category> expanded = java.util.EnumSet.noneOf(NodeGraph.Category.class);
        Runnable filter = () -> {
            list.removeAllViews();
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            boolean any = false;
            for (NodeGraph.Category group : NodeGraph.Category.values()) {
                boolean action = group != NodeGraph.Category.EVENTS;
                String category = activity.getString(catalogCategoryLabel(group));
                java.util.ArrayList<NodeGraph.Kind> matches = new java.util.ArrayList<>();
                for (NodeGraph.Kind kind : NodeGraph.Kind.values()) {
                    if (kind.category == group && (kind.title.toLowerCase(Locale.ROOT).contains(query)
                            || nodeTitle(kind).toLowerCase(Locale.ROOT).contains(query)
                            || category.toLowerCase(Locale.ROOT).contains(query))) matches.add(kind);
                }
                if (matches.isEmpty()) continue;
                any = true;
                boolean open = !query.isEmpty() || expanded.contains(group);
                LinearLayout section = new LinearLayout(activity);
                section.setOrientation(LinearLayout.VERTICAL);
                LinearLayout header = new LinearLayout(activity);
                header.setGravity(Gravity.CENTER_VERTICAL);
                header.setPadding(dp(10), 0, dp(10), 0);
                header.setBackground(surface(Workspace.COLOR_FIELD, 9));
                WorkspaceIconView categoryIcon = new WorkspaceIconView(activity,
                        action ? WorkspaceIconView.CODE : WorkspaceIconView.NODE, categoryColor(group));
                LinearLayout.LayoutParams categoryIconParams = new LinearLayout.LayoutParams(dp(19), dp(19));
                categoryIconParams.rightMargin = dp(9);
                header.addView(categoryIcon, categoryIconParams);
                TextView label = catalogText(category, 13, categoryColor(group));
                label.setTypeface(Typeface.DEFAULT_BOLD);
                header.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
                TextView count = catalogText(Integer.toString(matches.size()), 12, Workspace.COLOR_MUTED);
                header.addView(count);
                WorkspaceIconView arrow = new WorkspaceIconView(activity,
                        open ? WorkspaceIconView.CHEVRON_DOWN : WorkspaceIconView.CHEVRON_RIGHT,
                        Workspace.COLOR_MUTED);
                LinearLayout.LayoutParams arrowParams = new LinearLayout.LayoutParams(dp(18), dp(18));
                arrowParams.leftMargin = dp(8);
                header.addView(arrow, arrowParams);
                LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1, dp(40));
                headerParams.bottomMargin = dp(4);
                section.addView(header, headerParams);
                LinearLayout children = new LinearLayout(activity);
                children.setOrientation(LinearLayout.VERTICAL);
                children.setPadding(dp(10), 0, 0, 0);
                children.setVisibility(open ? View.VISIBLE : View.GONE);
                section.addView(children, new LinearLayout.LayoutParams(-1, -2));
                list.addView(section, new LinearLayout.LayoutParams(-1, -2));
                header.setFocusable(query.isEmpty());
                if (query.isEmpty()) header.setOnClickListener(v -> {
                    boolean nextOpen = !expanded.contains(group);
                    if (nextOpen) expanded.add(group); else expanded.remove(group);
                    children.setVisibility(nextOpen ? View.VISIBLE : View.GONE);
                    arrow.setKind(nextOpen ? WorkspaceIconView.CHEVRON_DOWN : WorkspaceIconView.CHEVRON_RIGHT);
                    header.setSelected(nextOpen);
                });
                header.setSelected(open);
                for (NodeGraph.Kind kind : matches) {
                    LinearLayout row = new LinearLayout(activity);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(10), 0, dp(10), 0);
                    row.setBackground(surface(Workspace.COLOR_FIELD, 9));
                    WorkspaceIconView icon = new WorkspaceIconView(activity,
                            action ? WorkspaceIconView.CODE : WorkspaceIconView.NODE, categoryColor(group));
                    LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(19), dp(19));
                    iconParams.rightMargin = dp(9);
                    row.addView(icon, iconParams);
                    TextView name = catalogText(nodeTitle(kind), 13, Workspace.COLOR_TEXT);
                    row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                    row.setFocusable(true);
                    row.setOnClickListener(view -> {
                        dialog.dismiss();
                        if (graph == current && landscapeAvailable && isShown()) addNode(kind);
                    });
                    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(40));
                    p.bottomMargin = dp(4);
                    children.addView(row, p);
                }
            }
            if (!any) {
                TextView empty = catalogText(activity.getString(R.string.cl_node_no_results), 13, Workspace.COLOR_MUTED);
                empty.setPadding(dp(4), dp(12), dp(4), dp(12));
                list.addView(empty);
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                filter.run();
                scroll.scrollTo(0, 0);
            }
            @Override public void afterTextChanged(Editable text) {}
        });
        filter.run();
        dialog.setContentView(panel);
        dialog.setOnDismissListener(d -> { if (catalogDialog == dialog) catalogDialog = null; });
        dialog.setCanceledOnTouchOutside(true);
        panel.requestFocus();
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.45f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
            int availableHeight = Math.min(metrics.heightPixels, getRootView().getHeight());
            if (availableHeight <= 0) availableHeight = metrics.heightPixels;
            window.setLayout(Math.min(dp(380), Math.max(dp(160), metrics.widthPixels - dp(24))),
                    Math.min(dp(380), Math.max(dp(120), availableHeight - dp(24))));
        }
    }

    private LinearLayout dialogPanel() {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setBackground(surface(Workspace.COLOR_PANEL, 16));
        panel.setClipToOutline(true);
        panel.setFocusableInTouchMode(true);
        return panel;
    }

    private TextView dialogButton(int label, boolean primary) {
        TextView button = control();
        button.setText(label);
        button.setTextColor(primary ? Workspace.COLOR_ACCENT_TEXT : Workspace.COLOR_TEXT);
        button.setBackground(surface(primary ? Workspace.COLOR_FOLDER : Workspace.COLOR_FIELD, 9));
        return button;
    }

    private void addDialogHeading(LinearLayout panel, int resource) {
        TextView heading = catalogText(activity.getString(resource), 16, Workspace.COLOR_TEXT);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(0, 0, 0, dp(6));
        panel.addView(heading);
    }

    private void openNodeDialog(Dialog dialog, LinearLayout panel, int widthDp, int heightDp,
                                Runnable onDismiss) {
        catalogDialog = dialog;
        dialog.setContentView(panel);
        dialog.setOnDismissListener(d -> {
            if (catalogDialog == dialog) catalogDialog = null;
            if (onDismiss != null) onDismiss.run();
        });
        dialog.setCanceledOnTouchOutside(true);
        panel.requestFocus();
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0.45f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
            int availableHeight = Math.min(metrics.heightPixels, getRootView().getHeight());
            if (availableHeight <= 0) availableHeight = metrics.heightPixels;
            window.setLayout(Math.min(dp(widthDp), Math.max(1, metrics.widthPixels - dp(24))),
                    Math.min(dp(heightDp), Math.max(1, availableHeight - dp(24))));
        }
    }

    private boolean canOpenNodeDialog() {
        return landscapeAvailable && graph != null && catalogDialog == null && isShown()
                && !activity.isFinishing() && !activity.isDestroyed();
    }

    private void showParameters() {
        if (!canOpenNodeDialog() || selected == null || selected.kind.parameterType == null) return;
        final NodeGraph current = graph;
        final NodeGraph.Node node = selected;
        String title = activity.getString(R.string.cl_node_parameters) + " — " + nodeTitle(node.kind);
        if (node.kind.parameterType == NodeGraph.ValueType.BOOLEAN) {
            CodeLoveModal.choose(activity, title, activity.getString(R.string.cl_node_value_current, node.text()),
                    "true", () -> { if (graph == current && current.setText(node, "true")) refreshContent(); },
                    "false", () -> { if (graph == current && current.setText(node, "false")) refreshContent(); });
            return;
        }
        if (node.dataSource() != null) title += " (" + activity.getString(R.string.cl_node_value_fallback) + ")";
        ui.askNodeParameter(title, node.text(), activity.getString(R.string.cl_node_apply_parameter),
                NodeGraph.MAX_TEXT_LENGTH,
                value -> graph == current && current.setText(node, value)
                        ? null : activity.getString(node.kind.parameterType == NodeGraph.ValueType.NUMBER
                                ? R.string.cl_node_invalid_number : R.string.cl_node_invalid_parameter),
                value -> refreshContent());
    }

    private void showPreview() {
        if (!canOpenNodeDialog()) return;
        NodeGraph.Preview result = graph.preview();
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        addDialogHeading(panel, R.string.cl_node_preview);
        TextView notice = catalogText(activity.getString(R.string.cl_node_preview_notice),
                12, Workspace.COLOR_MUTED);
        panel.addView(notice);
        if (result.disconnectedActions > 0) {
            TextView warning = catalogText(activity.getString(R.string.cl_node_unconnected,
                    result.disconnectedActions), 12, Workspace.COLOR_FOLDER);
            warning.setPadding(0, dp(4), 0, 0);
            panel.addView(warning);
        }
        LinearLayout.LayoutParams source = new LinearLayout.LayoutParams(-1, 0, 1f);
        source.setMargins(0, dp(6), 0, dp(6));
        final io.github.rosemoe.sora.widget.CodeEditor code;
        if (result.code.isEmpty()) {
            code = null;
            TextView empty = catalogText(activity.getString(R.string.cl_node_preview_empty),
                    13, Workspace.COLOR_MUTED);
            empty.setGravity(Gravity.CENTER);
            panel.addView(empty, source);
        } else {
            code = new io.github.rosemoe.sora.widget.CodeEditor(activity);
            code.setEditable(false);
            code.setTypefaceText(Typeface.MONOSPACE);
            code.setTextSize(13f);
            code.setTabWidth(4);
            code.setWordwrap(true);
            code.setScalable(false);
            code.setLineNumberEnabled(true);
            code.setDividerWidth(0f);
            code.setHighlightCurrentLine(false);
            code.setColorScheme(CodeEditor.createSoraColorScheme());
            code.setText(result.code);
            FrameLayout frame = new FrameLayout(activity);
            frame.setPadding(dp(1), dp(1), dp(1), dp(1));
            frame.setBackground(surface(Workspace.COLOR_BORDER, 9));
            frame.setClipToOutline(true);
            frame.addView(code, new LayoutParams(-1, -1));
            panel.addView(frame, source);
        }
        LinearLayout actions = new LinearLayout(activity);
        TextView copy = dialogButton(R.string.cl_node_copy_code, true);
        TextView close = dialogButton(android.R.string.ok, false);
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        copyParams.rightMargin = dp(6);
        actions.addView(copy, copyParams);
        actions.addView(close, new LinearLayout.LayoutParams(0, dp(40), 1f));
        panel.addView(actions);
        copy.setEnabled(code != null);
        copy.setAlpha(code != null ? 1f : 0.45f);
        copy.setOnClickListener(v -> {
            if (code == null) return;
            android.content.ClipboardManager clipboard =
                    (android.content.ClipboardManager) activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Lua", result.code));
                // Android 13+ already provides clipboard confirmation.
                if (android.os.Build.VERSION.SDK_INT < 33) {
                    CodeLoveNotice.show(activity, R.string.cl_node_code_copied);
                }
            }
        });
        close.setOnClickListener(v -> dialog.dismiss());
        openNodeDialog(dialog, panel, 520, 360, () -> { if (code != null) code.release(); });
        if (code != null) code.post(() -> {
            if (dialog.isShowing()) code.setEditorLanguage(new CodeLoveLuaLanguage());
        });
    }

    private void addNode(NodeGraph.Kind kind) {
        float x = grid.worldX(grid.getWidth() * 0.5f) - GridCanvas.W / 2f;
        float y = grid.worldY(grid.getHeight() * 0.5f) - GridCanvas.H / 2f;
        for (int pass = 0; pass < graph.nodes().size(); pass++) {
            boolean overlap = false;
            for (NodeGraph.Node n : graph.nodes()) {
                if (Math.abs(n.x - x) < GridCanvas.W && Math.abs(n.y - y) < GridCanvas.MAX_H) {
                    overlap = true; break;
                }
            }
            if (!overlap) break;
            x += 34; y += 28;
        }
        NodeGraph.Node n = graph.add(kind, x, y);
        if (n == null) CodeLoveNotice.show(activity, R.string.cl_node_add_unavailable);
        else {
            selected = n;
            pending = null;
            grid.center(n);
        }
        refreshContent();
    }

    @Override protected void onDetachedFromWindow() {
        if (catalogDialog != null) catalogDialog.dismiss();
        super.onDetachedFromWindow();
    }

    void applyAppearance() {
        hint.setTextColor(Workspace.COLOR_MUTED);
        addIcon.setAppearanceColor(Workspace.COLOR_FOLDER);
        deleteIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        unlinkIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        parametersIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        previewIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        saveStatus.setBackground(surface(Workspace.COLOR_FIELD, 8));
        updateSaveState();
        for (View control : new View[]{add, delete, unlink, parameters, preview, save, zoomReset})
            control.setBackground(surface(Workspace.COLOR_FIELD, 9));
        zoomReset.setTextColor(Workspace.COLOR_TEXT);
        grid.setBackground(surface(Workspace.COLOR_OUTER, 8));
        grid.setClipToOutline(true);
        grid.invalidate();
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(Math.max(1, dp(1)), Workspace.COLOR_BORDER);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void updateZoom() {
        if (zoomReset != null) zoomReset.setText(Math.round(grid.zoom * 100f) + "%");
    }

    private final class GridCanvas extends View {
        static final float W = 132f, H = 60f, MAX_H = 94f, PORT_Y = 43f, DATA_Y = 76f;

        private float height(NodeGraph.Node node) {
            return node.kind.dataInputType != null ? MAX_H : H;
        }
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path line = new Path();
        private final RectF rect = new RectF();
        private final ScaleGestureDetector pinch;
        private float zoom = 1f, offsetX, offsetY, lastX, lastY, startX, startY;
        private boolean panning, connecting, moved, multiTouch;
        private NodeGraph.Node drag;

        GridCanvas() {
            super(activity);
            pinch = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector detector) {
                    float next = Math.max(0.5f, Math.min(2.5f, zoom * detector.getScaleFactor()));
                    float ratio = next / zoom;
                    float x = detector.getFocusX(), y = detector.getFocusY();
                    offsetX = x - (x - offsetX) * ratio;
                    offsetY = y - (y - offsetY) * ratio;
                    zoom = next;
                    updateZoom();
                    invalidate();
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
        }

        private float scale() { return getResources().getDisplayMetrics().density * zoom; }
        float worldX(float px) { return (px - offsetX) / scale(); }
        float worldY(float py) { return (py - offsetY) / scale(); }

        void center(NodeGraph.Node n) {
            offsetX = getWidth() / 2f - (n.x + W / 2f) * scale();
            offsetY = getHeight() / 2f - (n.y + height(n) / 2f) * scale();
            invalidate();
        }

        void reset() {
            zoom = 1f;
            offsetX = offsetY = 0f;
            drag = null;
            panning = connecting = moved = multiTouch = false;
            updateZoom();
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float step = 22f * scale();
            float sx = (offsetX % step + step) % step;
            float sy = (offsetY % step + step) % step;
            paint.setColor(Workspace.COLOR_BORDER);
            paint.setStyle(Paint.Style.FILL);
            for (float y = sy; y < getHeight(); y += step)
                for (float x = sx; x < getWidth(); x += step)
                    c.drawCircle(x, y, Math.max(1f, dp(1) * 0.8f), paint);
            if (graph == null) return;
            c.save();
            c.translate(offsetX, offsetY);
            c.scale(scale(), scale());
            for (NodeGraph.Node n : graph.nodes()) if (n.next != null)
                edge(c, n.x + W, n.y + PORT_Y, n.next.x, n.next.y + PORT_Y, Workspace.COLOR_MUTED);
            for (NodeGraph.Node n : graph.nodes()) if (n.dataSource() != null) {
                NodeGraph.Node source = n.dataSource();
                edge(c, source.x + W, source.y + PORT_Y, n.x, n.y + DATA_Y, dataColor());
            }
            if (pending != null && connecting)
                edge(c, pending.x + W, pending.y + PORT_Y, worldX(lastX), worldY(lastY),
                        pending.kind.isValue() ? dataColor() : Workspace.COLOR_FOLDER);
            for (NodeGraph.Node n : graph.nodes()) drawNode(c, n);
            c.restore();
        }

        private void edge(Canvas c, float x1, float y1, float x2, float y2, int color) {
            float bend = Math.max(32, Math.abs(x2 - x1) * 0.45f);
            line.reset();
            line.moveTo(x1, y1);
            line.cubicTo(x1 + bend, y1, x2 - bend, y2, x2, y2);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.4f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            c.drawPath(line, paint);
        }

        private void drawNode(Canvas c, NodeGraph.Node n) {
            float x = n.x, y = n.y;
            int accent = categoryColor(n.kind.category);
            float height = height(n);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Workspace.COLOR_PANEL);
            rect.set(x, y, x + W, y + height);
            c.drawRoundRect(rect, 9, 9, paint);
            // Tint only the header, keeping category labels readable on both themes.
            c.save();
            line.reset();
            line.addRoundRect(rect, 9, 9, Path.Direction.CW);
            c.clipPath(line);
            paint.setColor(Workspace.COLOR_FIELD);
            c.drawRect(x, y, x + W, y + 26, paint);
            paint.setColor((accent & 0x00FFFFFF) | (Workspace.isLightTheme() ? 0x17000000 : 0x26000000));
            c.drawRect(x, y, x + W, y + 26, paint);
            paint.setColor(accent);
            c.drawRect(x, y, x + 3, y + 26, paint);
            c.restore();
            paint.setColor(n == selected ? Workspace.COLOR_FOLDER : Workspace.COLOR_BORDER);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(n == selected ? 1.6f : 1f);
            c.drawRoundRect(rect, 9, 9, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(12);
            paint.setColor(accent);
            c.save();
            c.clipRect(x + 10, y, x + W - 5, y + 26);
            c.drawText(nodeTitle(n.kind), x + 11, y + 17, paint);
            c.restore();
            paint.setTypeface(Typeface.DEFAULT);
            paint.setColor(Workspace.COLOR_MUTED);
            paint.setTextSize(10.5f);
            String detail = n.kind.isValue() ? n.text()
                    : activity.getString(n.kind.input ? R.string.cl_node_action : R.string.cl_node_event);
            c.save();
            c.clipRect(x + 10, y + 28, x + W - 10, y + 58);
            c.drawText(detail.replace('\n', ' ').replace('\r', ' ').replace('\t', ' '),
                    x + 11, y + 43, paint);
            c.restore();
            if (n.kind.dataInputType != null) {
                String value = n.dataSource() == null ? n.text() : nodeTitle(n.dataSource().kind);
                String label = activity.getString(R.string.cl_node_value_input) + ": " + value;
                paint.setColor(dataColor());
                c.save();
                c.clipRect(x + 10, y + 59, x + W - 10, y + height - 3);
                c.drawText(label.replace('\n', ' ').replace('\r', ' ').replace('\t', ' '),
                        x + 11, y + DATA_Y, paint);
                c.restore();
                port(c, x, y + DATA_Y, n.dataSource() != null, false, dataColor());
            }
            boolean incoming = false;
            if (n.kind.input) {
                for (NodeGraph.Node other : graph.nodes()) if (other.next == n) { incoming = true; break; }
                port(c, x, y + PORT_Y, incoming, false, Workspace.COLOR_MUTED);
            }
            port(c, x + W, y + PORT_Y, n.kind.isValue() ? graph.hasDataConsumers(n) : n.next != null,
                    n == pending, n.kind.isValue() ? dataColor() : Workspace.COLOR_MUTED);
        }

        private void port(Canvas c, float x, float y, boolean linked, boolean active, int color) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Workspace.COLOR_OUTER);
            c.drawCircle(x, y, 4.6f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f);
            paint.setColor(active ? Workspace.COLOR_FOLDER : color);
            c.drawCircle(x, y, 4.6f, paint);
            if (linked || active) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(active ? Workspace.COLOR_FOLDER : Workspace.COLOR_TEXT);
                c.drawCircle(x, y, 2.1f, paint);
            }
        }

        private NodeGraph.Node hitPort(float x, float y, boolean input) {
            if (graph == null) return null;
            List<NodeGraph.Node> nodes = graph.nodes();
            float radius = Math.max(10, dp(16) / scale());
            boolean data = input && pending != null && pending.kind.isValue();
            for (int i = nodes.size() - 1; i >= 0; i--) {
                NodeGraph.Node n = nodes.get(i);
                if (input && (data ? n.kind.dataInputType == null : !n.kind.input)) continue;
                float portY = data ? DATA_Y : PORT_Y;
                // Keep the adjacent execution/data rows distinct, including at minimum zoom.
                float verticalRadius = input && n.kind.dataInputType != null ? Math.min(15, radius) : radius;
                if (Math.abs(y - n.y - portY) <= verticalRadius
                        && Math.hypot(x - (n.x + (input ? 0 : W)), y - n.y - portY) <= radius) return n;
            }
            return null;
        }

        private NodeGraph.Node hitNode(float x, float y) {
            List<NodeGraph.Node> nodes = graph.nodes();
            for (int i = nodes.size() - 1; i >= 0; i--) {
                NodeGraph.Node n = nodes.get(i);
                if (x >= n.x && x <= n.x + W && y >= n.y && y <= n.y + height(n)) return n;
            }
            return null;
        }

        private void finishConnection(NodeGraph.Node target) {
            if (pending != null && target != null) {
                boolean linked = pending.kind.isValue() ? graph.connectData(pending, target)
                        : graph.connect(pending, target);
                if (!linked) CodeLoveNotice.show(activity, R.string.cl_node_invalid_connection);
            }
            pending = null;
            connecting = false;
            refreshContent();
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (graph == null || !landscapeAvailable) return false;
            pinch.onTouchEvent(e);
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    startX = lastX = x; startY = lastY = y;
                    panning = connecting = moved = multiTouch = false;
                    drag = null;
                    NodeGraph.Node input = hitPort(worldX(x), worldY(y), true);
                    NodeGraph.Node output = hitPort(worldX(x), worldY(y), false);
                    if (pending != null && input != null) finishConnection(input);
                    else if (output != null) {
                        selected = pending = output;
                        connecting = true;
                    } else {
                        pending = null;
                        selected = drag = hitNode(worldX(x), worldY(y));
                        panning = drag == null;
                    }
                    refreshContent();
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    multiTouch = true;
                    drag = pending = null;
                    connecting = panning = false;
                    refreshContent();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!multiTouch && e.getPointerCount() == 1 && !pinch.isInProgress()) {
                        float dx = x - lastX, dy = y - lastY;
                        if (Math.abs(x - startX) + Math.abs(y - startY) > dp(4)) moved = true;
                        if (!connecting && drag != null) {
                            graph.move(drag, drag.x + dx / scale(), drag.y + dy / scale());
                            if (!lastDirty && graph.isDirty()) updateSaveState();
                        }
                        else if (panning) { offsetX += dx; offsetY += dy; }
                        lastX = x; lastY = y;
                        invalidate();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (connecting) {
                        NodeGraph.Node target = hitPort(worldX(x), worldY(y), true);
                        if (target != null) finishConnection(target);
                        else if (moved) pending = null;
                    }
                    drag = null;
                    panning = connecting = multiTouch = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    refreshContent();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    drag = pending = null;
                    panning = connecting = multiTouch = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    refreshContent();
                    break;
                default: break;
            }
            return true;
        }
    }
}
