// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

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
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Experimental visual editor; the selected project's SAF files own its diagrams. */
final class NodeEditorView extends FrameLayout {
    private final Activity activity;
    private final TextView hint, zoomReset;
    interface SaveGraph { void save(NodeGraph graph, String previousMetadata); }
    private final Runnable dirtyChanged;
    private final SaveGraph saveAction;
    private final LinkedHashMap<String, NodeGraph.SourceBinding> bindings = new LinkedHashMap<>();
    private boolean sourceConflict, metadataConflict;
    private String observedSource;
    private DirectSafStorage graphStorage;
    private final FrameLayout add, delete, unlink, parameters, duplicate, help, organize, preview, save;
    private final WorkspaceIconView addIcon, deleteIcon, unlinkIcon, parametersIcon, duplicateIcon, helpIcon, organizeIcon, previewIcon, saveIcon;
    private final TextView saveStatus;
    private boolean lastDirty;
    private boolean loadFailed;
    private Dialog catalogDialog, choiceDialog;
    private android.widget.PopupWindow inlineEditor;
    private final LinearLayout toolbar;
    private final ScrollView toolbarScroll;
    private final GridCanvas grid;
    private final LinkedHashMap<String, NodeGraph> graphs = new LinkedHashMap<>();
    private File file;
    private String graphKey;
    private NodeGraph graph;
    private NodeGraph.Node selected, pending;
    private NodeGraph.Annotation selectedAnnotation;
    private boolean landscapeAvailable = true;

    NodeEditorView(Activity activity, Runnable dirtyChanged, SaveGraph saveAction) {
        super(activity);
        this.activity = activity;
        this.dirtyChanged = dirtyChanged;
        this.saveAction = saveAction;
        setFocusableInTouchMode(true);
        grid = new GridCanvas();
        LayoutParams canvasParams = new LayoutParams(-1, -1);
        canvasParams.leftMargin = dp(52);
        addView(grid, canvasParams);
        hint = new TextView(activity);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(64), dp(12), dp(12), dp(52));
        addView(hint, new LayoutParams(-1, -1));

        toolbar = new LinearLayout(activity);
        toolbar.setOrientation(LinearLayout.VERTICAL);
        toolbar.setGravity(Gravity.CENTER_HORIZONTAL);
        addIcon = new WorkspaceIconView(activity, WorkspaceIconView.PLUS, Workspace.COLOR_FOLDER);
        deleteIcon = new WorkspaceIconView(activity, WorkspaceIconView.NODE_DELETE, Workspace.COLOR_TEXT);
        unlinkIcon = new WorkspaceIconView(activity, WorkspaceIconView.NODE_UNLINK, Workspace.COLOR_TEXT);
        add = iconControl(addIcon);
        delete = iconControl(deleteIcon);
        unlink = iconControl(unlinkIcon);
        parametersIcon = new WorkspaceIconView(activity, WorkspaceIconView.SETTINGS, Workspace.COLOR_TEXT);
        previewIcon = new WorkspaceIconView(activity, WorkspaceIconView.CODE, Workspace.COLOR_TEXT);
        parameters = iconControl(parametersIcon);
        duplicateIcon = new WorkspaceIconView(activity, WorkspaceIconView.COPY, Workspace.COLOR_TEXT);
        helpIcon = new WorkspaceIconView(activity, WorkspaceIconView.INFO, Workspace.COLOR_TEXT);
        duplicate = iconControl(duplicateIcon);
        help = iconControl(helpIcon);
        organizeIcon = new WorkspaceIconView(activity, WorkspaceIconView.NODE, Workspace.COLOR_TEXT);
        organize = iconControl(organizeIcon);
        preview = iconControl(previewIcon);
        saveIcon = new WorkspaceIconView(activity, WorkspaceIconView.SAVE, Workspace.COLOR_TEXT);
        save = iconControl(saveIcon);
        for (FrameLayout control : new FrameLayout[]{add, delete, unlink, parameters, duplicate, help, organize, preview, save}) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(42), dp(40));
            p.bottomMargin = dp(4);
            toolbar.addView(control, p);
        }
        LayoutParams tools = new LayoutParams(dp(48), -1, Gravity.TOP | Gravity.LEFT);
        tools.setMargins(dp(3), dp(5), 0, dp(5));
        toolbarScroll = new ScrollView(activity);
        toolbarScroll.setVerticalScrollBarEnabled(false);
        toolbarScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        toolbarScroll.addView(toolbar, new FrameLayout.LayoutParams(-1, -2));
        addView(toolbarScroll, tools);
        add.setOnClickListener(v -> showCatalog());
        delete.setOnClickListener(v -> {
            if (graph != null && selectedAnnotation != null) {
                graph.removeAnnotation(selectedAnnotation);
                selectedAnnotation = null;
                refreshContent();
            } else if (graph != null && selected != null) {
                graph.remove(selected);
                selected = pending = null;
                selectedAnnotation = null;
                refreshContent();
            }
        });

        unlink.setOnClickListener(v -> showDisconnectOptions());

        parameters.setOnClickListener(v -> showParameters());
        duplicate.setOnClickListener(v -> duplicateSelected());
        organize.setOnClickListener(v -> showOrganization());
        help.setOnClickListener(v -> { if (selected != null) showNodeHelp(selected); });
        preview.setOnClickListener(v -> showPreview());
        save.setOnClickListener(v -> saveGraph());

        saveStatus = new TextView(activity);
        saveStatus.setTextSize(11);
        saveStatus.setPadding(dp(8), dp(5), dp(8), dp(5));
        LayoutParams status = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        status.setMargins(dp(57), 0, 0, dp(5));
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
            observeSource(originalLua);
            refreshContent();
            return;
        }
        if (choiceDialog != null) choiceDialog.dismiss();
        file = selectedFile;
        graphKey = nextKey;
        graphStorage = storage;
        selected = pending = null;
        selectedAnnotation = null;
        graph = null;
        loadFailed = false;
        sourceConflict = metadataConflict = false;
        observedSource = null;
        if (file != null && storage != null && target != null
                && file.getName().toLowerCase(Locale.ROOT).endsWith(".lua")) {
            graph = graphs.get(graphKey);
            if (graph == null || !graph.isDirty()) {
                try {
                    loadCleanDiagram(originalLua);
                } catch (java.io.IOException | RuntimeException error) {
                    android.util.Log.w("CodeLove", "Cannot load project Node diagram", error);
                    graphs.remove(graphKey);
                    bindings.remove(graphKey);
                    graph = null;
                    loadFailed = true;
                    metadataConflict = true;
                }
            }
            observeSource(originalLua);
        }
        grid.reset();
        refreshContent();
    }

    boolean isCurrentGraph(NodeGraph expected) { return graph == expected && graphKey != null; }

    private void loadCleanDiagram(String current) throws java.io.IOException {
        String raw = graphStorage.reconcileNodeMetadata(file, graphStorage.recoveryTarget(file), current);
        // Only a persisted companion grants visual editing ownership.
        graph = raw == null ? null : NodeGraphStore.decode(raw);
        if (graph == null) {
            graphs.remove(graphKey);
            bindings.remove(graphKey);
        } else {
            graphs.put(graphKey, graph);
            bindings.put(graphKey, new NodeGraph.SourceBinding(graph.preview().code, raw));
        }
        selected = pending = null;
        selectedAnnotation = null;
        loadFailed = false;
        metadataConflict = false;
        grid.reset();
    }

    private void observeSource(String current) {
        observedSource = current;
        NodeGraph.SourceBinding binding = bindings.get(graphKey);
        if (graph != null && !graph.isDirty() && binding != null && binding.metadata != null
                && current != null && !binding.matchesSource(current)) {
            try {
                loadCleanDiagram(current);
                binding = bindings.get(graphKey);
            } catch (java.io.IOException | RuntimeException error) {
                android.util.Log.w("CodeLove", "Cannot reconcile obsolete diagram", error);
                graphs.remove(graphKey);
                bindings.remove(graphKey);
                graph = null;
                selected = pending = null;
                selectedAnnotation = null;
                loadFailed = true;
                metadataConflict = true;
                CodeLoveNotice.error(activity, R.string.cl_node_cleanup_failed);
            }
        }
        boolean differs = graph != null && (binding == null || !binding.matchesSource(current));
        if (differs && !sourceConflict)
            CodeLoveNotice.show(activity, R.string.cl_node_source_differs);
        sourceConflict = differs;
    }

    /** Reuse the ordinary editor's external-file reconciliation. */
    void reconcileFile(File selectedFile, EditorRecoveryStore.Target target,
            DirectSafStorage storage, String current) {
        if (graph == null || !Objects.equals(graphKey, graphIdentity(selectedFile, target))
                || graphStorage != storage || !Objects.equals(file, selectedFile)) {
            setFile(selectedFile, target, storage, current);
            return;
        }
        NodeGraph.SourceBinding binding = bindings.get(graphKey);
        try {
            String raw = storage.readNodeMetadata(selectedFile);
            if (binding == null || !binding.matchesMetadata(raw)) {
                if (graph.isDirty()) {
                    if (!metadataConflict) CodeLoveNotice.show(activity, R.string.cl_node_metadata_changed);
                    metadataConflict = true;
                } else {
                    graphs.remove(graphKey);
                    bindings.remove(graphKey);
                    graph = null;
                    setFile(selectedFile, target, storage, current);
                    return;
                }
            } else metadataConflict = false;
        } catch (java.io.IOException | RuntimeException error) {
            android.util.Log.w("CodeLove", "Cannot reconcile project Node diagram", error);
            metadataConflict = true;
        }
        observeSource(current);
        refreshContent();
    }

    void sourceUnavailable() {
        observeSource(null);
        refreshContent();
    }

    boolean hasSourceConflict() { return sourceConflict || metadataConflict; }

    boolean showsDiagram() { return graph != null || loadFailed; }

    boolean hasOtherDirtyGraphs() {
        for (NodeGraph value : graphs.values())
            if (value != graph && value.isDirty()) return true;
        return false;
    }

    NodeGraph.SourceBinding playbackBinding() {
        return graph == null || hasSourceConflict() ? null : bindings.get(graphKey);
    }

    void metadataWritten(NodeGraph expected, String metadata) {
        if (isCurrentGraph(expected)) {
            // Keep the last verified source until the second write succeeds.
            // A retry may update the same Lua, but never a new external version.
            NodeGraph.SourceBinding previous = bindings.get(graphKey);
            NodeGraph.SourceBinding binding = new NodeGraph.SourceBinding(
                    previous == null ? null : previous.source, metadata);
            bindings.put(graphKey, binding);
            sourceConflict = !binding.matchesSource(observedSource);
            refreshContent();
        }
    }

    void graphSaved(NodeGraph expected) {
        if (isCurrentGraph(expected)) {
            graph.markSaved();
            observedSource = expected.preview().code;
            NodeGraph.SourceBinding previous = bindings.get(graphKey);
            if (previous != null)
                bindings.put(graphKey, new NodeGraph.SourceBinding(observedSource, previous.metadata));
            sourceConflict = metadataConflict = false;
            refreshContent();
        }
    }

    void forgetCleanGraph(File file, EditorRecoveryStore.Target target) {
        String key = graphIdentity(file, target);
        NodeGraph cached = graphs.get(key);
        if (cached != null && !cached.isDirty()) {
            graphs.remove(key);
            bindings.remove(key);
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
        if (choiceDialog != null) choiceDialog.dismiss();
        dismissInlineEditor();
        graphs.clear();
        bindings.clear();
        graphStorage = null;
        file = null;
        graphKey = null;
        graph = null;
        selected = pending = null;
        selectedAnnotation = null;
        loadFailed = false;
        sourceConflict = metadataConflict = false;
        observedSource = null;
        lastDirty = false;
        grid.reset();
        refreshContent();
    }

    private void saveGraph() {
        if (graph == null || graphKey == null || !graph.isDirty()) return;
        if (hasSourceConflict()) {
            CodeLoveNotice.show(activity, R.string.cl_node_run_conflict);
            return;
        }
        NodeGraph.SourceBinding binding = bindings.get(graphKey);
        if (binding != null) saveAction.save(graph, binding.metadata);
    }

    private void updateSaveState() {
        boolean dirty = graph != null && graph.isDirty();
        boolean conflict = hasSourceConflict();
        boolean canSave = landscapeAvailable && dirty && !conflict;
        save.setEnabled(canSave);
        save.setAlpha(save.isEnabled() ? 1f : 0.45f);
        saveIcon.setAppearanceColor(canSave ? Workspace.COLOR_FOLDER : Workspace.COLOR_TEXT);
        saveStatus.setVisibility(landscapeAvailable && graph != null ? VISIBLE : GONE);
        NodeGraph.SourceBinding binding = bindings.get(graphKey);
        saveStatus.setText(conflict
                ? (dirty ? R.string.cl_node_conflict_unsaved : R.string.cl_node_conflict)
                : dirty ? R.string.cl_node_unsaved
                : binding == null || binding.metadata == null ? R.string.cl_node_no_diagram
                : R.string.cl_node_saved);
        saveStatus.setTextColor(conflict ? Workspace.COLOR_DANGER
                : dirty ? Workspace.COLOR_FOLDER : Workspace.COLOR_MUTED);
        if (lastDirty != dirty) {
            lastDirty = dirty;
            dirtyChanged.run();
        }
    }

    NodeGraph.Preview playbackPreview(EditorRecoveryStore.Target target) {
        if (target == null || graph == null || !landscapeAvailable || hasSourceConflict()
                || !Objects.equals(graphKey, graphIdentity(file, target))) return null;
        return graph.preview();
    }

    void setLandscapeAvailable(boolean available) {
        if (landscapeAvailable == available) return;
        if (!available) {
            if (choiceDialog != null) choiceDialog.dismiss();
            dismissInlineEditor();
        }
        landscapeAvailable = available;
        refreshContent();
    }

    void applyLanguage() {
        labelControl(add, R.string.cl_node_add);
        labelControl(delete, R.string.cl_node_delete);
        labelControl(unlink, R.string.cl_node_disconnect);
        labelControl(parameters, R.string.cl_node_parameters);
        labelControl(duplicate, R.string.cl_node_duplicate);
        labelControl(help, R.string.cl_node_context_help);
        labelControl(organize, R.string.cl_node_organize);
        labelControl(preview, R.string.cl_node_preview);
        labelControl(save, R.string.cl_node_save);
        zoomReset.setContentDescription(activity.getString(R.string.cl_node_reset_zoom));
        grid.setContentDescription(activity.getString(R.string.cl_node_canvas));
        refreshContent();
    }

    private void refreshContent() {
        boolean active = landscapeAvailable && graph != null;
        grid.setVisibility(active ? VISIBLE : GONE);
        toolbarScroll.setVisibility(active ? VISIBLE : GONE);
        zoomReset.setVisibility(active ? VISIBLE : GONE);
        hint.setVisibility(!active || (graph.nodes().isEmpty() && graph.annotations().isEmpty()) ? VISIBLE : GONE);
        hint.setText(!landscapeAvailable ? R.string.cl_node_landscape_required
                : loadFailed ? R.string.cl_node_load_failed
                : graph == null ? R.string.cl_node_choose_lua : R.string.cl_node_empty);
        if (active && selectedAnnotation != null && !graph.annotations().contains(selectedAnnotation))
            selectedAnnotation = null;
        delete.setEnabled(active && (selected != null || selectedAnnotation != null));
        unlink.setEnabled(active && selected != null && graph.hasConnections(selected));
        delete.setAlpha(delete.isEnabled() ? 1f : 0.45f);
        unlink.setAlpha(unlink.isEnabled() ? 1f : 0.45f);
        parameters.setEnabled(active && ((selectedAnnotation != null) || (selected != null
                && (selected.kind.parameterType != null || selected.kind.inputCount() > 0))));
        parameters.setAlpha(parameters.isEnabled() ? 1f : 0.45f);
        duplicate.setEnabled(active && selected != null && !selected.kind.isEvent()
                && graph.nodes().size() < NodeGraph.MAX_NODES);
        help.setEnabled(active && selected != null);
        organize.setEnabled(active);
        duplicate.setAlpha(duplicate.isEnabled() ? 1f : 0.45f);
        help.setAlpha(help.isEnabled() ? 1f : 0.45f);
        preview.setEnabled(active);
        updateSaveState();
        grid.invalidate();
    }

    private int categoryColor(boolean action) {
        return action ? (Workspace.isLightTheme() ? 0xFF247958 : 0xFF79C5A2)
                : Workspace.COLOR_LUA;
    }

    private int dataColor() {
        return Workspace.COLOR_FOLDER;
    }

    private int categoryColor(NodeGraph.Category category) {
        if (category == NodeGraph.Category.VARIABLES)
            return Workspace.isLightTheme() ? 0xFF236F88 : 0xFF83C8DF;
        if (category == NodeGraph.Category.MATH)
            return Workspace.isLightTheme() ? 0xFF91621B : 0xFFE1BD77;
        if (category == NodeGraph.Category.COMPARISON)
            return Workspace.isLightTheme() ? 0xFF7851A0 : 0xFFC2A5EF;
        if (category == NodeGraph.Category.LOGIC)
            return Workspace.isLightTheme() ? 0xFF356D54 : 0xFF87CDAA;
        if (category == NodeGraph.Category.FLOW)
            return Workspace.isLightTheme() ? 0xFF975130 : 0xFFE6AC8C;
        if (category == NodeGraph.Category.EXTERNAL)
            return Workspace.isLightTheme() ? 0xFF3167A2 : 0xFF8CB8EF;
        if (category == NodeGraph.Category.GRAPHICS || category == NodeGraph.Category.IMAGES)
            return Workspace.isLightTheme() ? 0xFF9A446B : 0xFFEAA5C5;
        if (category == NodeGraph.Category.PHYSICS)
            return Workspace.isLightTheme() ? 0xFF925F35 : 0xFFE2B38A;
        if (category == NodeGraph.Category.ANIMATIONS)
            return Workspace.isLightTheme() ? 0xFF7851A0 : 0xFFC2A5EF;
        if (category == NodeGraph.Category.TABLES)
            return Workspace.isLightTheme() ? 0xFF527229 : 0xFFC1DA88;
        if (category == NodeGraph.Category.AUDIO)
            return Workspace.isLightTheme() ? 0xFF266D75 : 0xFF83CDD2;
        return category == NodeGraph.Category.VALUES ? dataColor()
                : categoryColor(category != NodeGraph.Category.EVENTS);
    }

    private String familyTitle(NodeGraph.Kind kind) {
        switch (kind.catalogKind()) {
            case SET_NUMBER: return activity.getString(R.string.cl_node_define_variable);
            case GET_NUMBER: return activity.getString(R.string.cl_node_read_variable);
            case INCREASE_VARIABLE: return activity.getString(R.string.cl_node_change_variable);
            case AUDIO_PLAY: return activity.getString(R.string.cl_node_audio_control);
            case ADD: return activity.getString(R.string.cl_node_math_operation);
            case EQUAL: return activity.getString(R.string.cl_node_comparison);
            default: return variantLabel(kind);
        }
    }

    private String nodeTitle(NodeGraph.Kind kind) {
        if (kind.isVariableChange() || kind.isAudioControl()) return variantLabel(kind);
        if (kind.category == NodeGraph.Category.MATH || kind.category == NodeGraph.Category.COMPARISON)
            return variantLabel(kind) + " (" + kind.operator + ")";
        return familyTitle(kind);
    }

    private String variantLabel(NodeGraph.Kind kind) {
        switch (kind) {
            case PRINT: return activity.getString(R.string.cl_node_console_print);
            case TEXT: return activity.getString(R.string.cl_node_value_text);
            case NUMBER: return activity.getString(R.string.cl_node_value_number);
            case BOOLEAN: return activity.getString(R.string.cl_node_value_boolean);
            case GET_NUMBER: return activity.getString(R.string.cl_node_get_number);
            case SET_NUMBER: return activity.getString(R.string.cl_node_set_number);
            case GET_TEXT: return activity.getString(R.string.cl_node_get_text);
            case SET_TEXT: return activity.getString(R.string.cl_node_set_text);
            case GET_BOOLEAN: return activity.getString(R.string.cl_node_get_boolean);
            case SET_BOOLEAN: return activity.getString(R.string.cl_node_set_boolean);
            case INCREASE_VARIABLE: return activity.getString(R.string.cl_node_increase_variable);
            case DECREASE_VARIABLE: return activity.getString(R.string.cl_node_decrease_variable);
            case TOGGLE_VARIABLE: return activity.getString(R.string.cl_node_toggle_variable);
            case ADD: return activity.getString(R.string.cl_node_math_add);
            case SUBTRACT: return activity.getString(R.string.cl_node_math_subtract);
            case MULTIPLY: return activity.getString(R.string.cl_node_math_multiply);
            case DIVIDE: return activity.getString(R.string.cl_node_math_divide);
            case MODULO: return activity.getString(R.string.cl_node_math_modulo);
            case POWER: return activity.getString(R.string.cl_node_math_power);
            case EQUAL: case EQUAL_NUMBER: case EQUAL_BOOLEAN:
                return activity.getString(R.string.cl_node_logic_equal);
            case NOT_EQUAL: case NOT_EQUAL_NUMBER: case NOT_EQUAL_BOOLEAN:
                return activity.getString(R.string.cl_node_logic_not_equal);
            case GREATER: return activity.getString(R.string.cl_node_logic_greater);
            case LESS: return activity.getString(R.string.cl_node_logic_less);
            case GREATER_EQUAL: return activity.getString(R.string.cl_node_logic_greater_equal);
            case LESS_EQUAL: return activity.getString(R.string.cl_node_logic_less_equal);
            case AND: return activity.getString(R.string.cl_node_logic_and);
            case OR: return activity.getString(R.string.cl_node_logic_or);
            case NOT: return activity.getString(R.string.cl_node_logic_not);
            case IF: return activity.getString(R.string.cl_node_flow_if);
            case IF_ELSE: return activity.getString(R.string.cl_node_flow_if_else);
            case FOR: return activity.getString(R.string.cl_node_flow_for);
            case EXTERNAL_GET_NUMBER: return activity.getString(R.string.cl_node_external_get_number);
            case EXTERNAL_SET_NUMBER: return activity.getString(R.string.cl_node_external_set_number);
            case EXTERNAL_GET_TEXT: return activity.getString(R.string.cl_node_external_get_text);
            case EXTERNAL_SET_TEXT: return activity.getString(R.string.cl_node_external_set_text);
            case EXTERNAL_GET_BOOLEAN: return activity.getString(R.string.cl_node_external_get_boolean);
            case EXTERNAL_SET_BOOLEAN: return activity.getString(R.string.cl_node_external_set_boolean);
            case REQUIRE_MODULE: return activity.getString(R.string.cl_node_require_module);
            case CALL_FUNCTION: return activity.getString(R.string.cl_node_call_function);
            case CALL_FUNCTION_ARG: return activity.getString(R.string.cl_node_call_function_arg);
            case GRAPHICS_COLOR: return activity.getString(R.string.cl_node_graphics_color);
            case GRAPHICS_BACKGROUND: return activity.getString(R.string.cl_node_graphics_background);
            case GRAPHICS_RECTANGLE: return activity.getString(R.string.cl_node_graphics_rectangle);
            case GRAPHICS_CIRCLE: return activity.getString(R.string.cl_node_graphics_circle);
            case GRAPHICS_LINE: return activity.getString(R.string.cl_node_graphics_line);
            case GRAPHICS_PRINT: return activity.getString(R.string.cl_node_graphics_print);
            case GRAPHICS_WIDTH: return activity.getString(R.string.cl_node_graphics_width);
            case GRAPHICS_HEIGHT: return activity.getString(R.string.cl_node_graphics_height);
            case IMAGE_LOAD: return activity.getString(R.string.cl_node_image_load);
            case IMAGE_DRAW: return activity.getString(R.string.cl_node_image_draw);
            case AUDIO_LOAD: return activity.getString(R.string.cl_node_audio_load);
            case AUDIO_PLAY: return activity.getString(R.string.cl_node_audio_play);
            case AUDIO_PAUSE: return activity.getString(R.string.cl_node_audio_pause);
            case AUDIO_STOP: return activity.getString(R.string.cl_node_audio_stop);
            case AUDIO_LOOP: return activity.getString(R.string.cl_node_audio_loop);
            case AUDIO_VOLUME: return activity.getString(R.string.cl_node_audio_volume);
            case TABLE_CREATE: return activity.getString(R.string.cl_node_table_create);
            case TABLE_APPEND_NUMBER: case TABLE_APPEND_TEXT: case TABLE_APPEND_BOOLEAN:
                return activity.getString(R.string.cl_node_table_append);
            case TABLE_SET_NUMBER: case TABLE_SET_TEXT: case TABLE_SET_BOOLEAN:
                return activity.getString(R.string.cl_node_table_set);
            case TABLE_GET_NUMBER: case TABLE_GET_TEXT: case TABLE_GET_BOOLEAN:
                return activity.getString(R.string.cl_node_table_get);
            case TABLE_REMOVE: return activity.getString(R.string.cl_node_table_remove);
            case TABLE_LENGTH: return activity.getString(R.string.cl_node_table_length);
            case PHYSICS_WORLD: return activity.getString(R.string.cl_node_physics_world);
            case PHYSICS_STEP: return activity.getString(R.string.cl_node_physics_step);
            case PHYSICS_BODY: return activity.getString(R.string.cl_node_physics_body);
            case PHYSICS_VELOCITY: return activity.getString(R.string.cl_node_physics_velocity);
            case PHYSICS_IMPULSE: return activity.getString(R.string.cl_node_physics_impulse);
            case PHYSICS_X: return activity.getString(R.string.cl_node_physics_x);
            case PHYSICS_Y: return activity.getString(R.string.cl_node_physics_y);
            case PHYSICS_ANGLE: return activity.getString(R.string.cl_node_physics_angle);
            case PHYSICS_TOUCHING: return activity.getString(R.string.cl_node_physics_touching);
            case ANIMATION_CREATE: case ANIMATION_CREATE_SEQUENCE: return activity.getString(R.string.cl_node_animation_create);
            case ANIMATION_STEP: return activity.getString(R.string.cl_node_animation_step);
            case ANIMATION_DRAW: return activity.getString(R.string.cl_node_animation_draw);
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
            case VARIABLES: return R.string.cl_node_category_variables;
            case MATH: return R.string.cl_node_category_math;
            case COMPARISON: return R.string.cl_node_category_comparison;
            case LOGIC: return R.string.cl_node_category_logic;
            case FLOW: return R.string.cl_node_category_flow;
            case DEBUG: return R.string.cl_node_category_debug;
            case EXTERNAL: return R.string.cl_node_category_external;
            case GRAPHICS: return R.string.cl_node_category_graphics;
            case IMAGES: return R.string.cl_node_category_images;
            case AUDIO: return R.string.cl_node_category_audio;
            case TABLES: return R.string.cl_node_category_tables;
            case PHYSICS: return R.string.cl_node_category_physics;
            case ANIMATIONS: return R.string.cl_node_category_animations;
            default: throw new IllegalArgumentException("Unknown node category");
        }
    }

    private void showCatalog() {
        showCatalog(null, 0, 0, 0);
    }

    private NodeGraph.Kind compatibleCatalogVariant(NodeGraph current, NodeGraph.Node source,
            int output, NodeGraph.Kind family) {
        NodeGraph.Kind preferred = family == NodeGraph.Kind.EQUAL ? NodeGraph.Kind.EQUAL_NUMBER : family;
        if (source == null || current.newConnectionInput(source, output, preferred) != -2) return preferred;
        for (NodeGraph.Kind kind : NodeGraph.Kind.values())
            if (kind.catalogKind() == family && current.newConnectionInput(source, output, kind) != -2) return kind;
        return null;
    }

    private void showCatalog(NodeGraph.Node source, int output, float dropX, float dropY) {
        if (!canOpenNodeDialog()) return;
        final NodeGraph current = graph;
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        catalogDialog = dialog;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setBackground(surface(Workspace.COLOR_PANEL, 16));
        panel.setClipToOutline(true);
        panel.setFocusableInTouchMode(true);

        // Keep search and Close on one row so results remain reachable above the IME.
        LinearLayout searchRow = new LinearLayout(activity);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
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
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(0, dp(38), 1f);
        searchRow.addView(search, searchParams);
        CodeLoveDialogHeader.Action close = CodeLoveDialogHeader.closeAction(activity, android.R.string.cancel);
        close.setOnClickListener(v -> dialog.dismiss());
        searchRow.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
        panel.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));
        if (source != null) {
            TextView context = catalogText(activity.getString(R.string.cl_node_compatible_catalog),
                    12, Workspace.COLOR_FOLDER);
            context.setPadding(dp(4), dp(3), dp(4), dp(6));
            panel.addView(context);
        }
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) return false;
            android.view.inputmethod.InputMethodManager ime =
                    (android.view.inputmethod.InputMethodManager) activity.getSystemService(
                            android.content.Context.INPUT_METHOD_SERVICE);
            if (ime != null) ime.hideSoftInputFromWindow(search.getWindowToken(), 0);
            panel.requestFocus();
            return true;
        });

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
                    if (kind.category != group || kind.catalogKind() != kind
                            || compatibleCatalogVariant(current, source, output, kind) == null) continue;
                    boolean matched = familyTitle(kind).toLowerCase(Locale.ROOT).contains(query)
                            || category.toLowerCase(Locale.ROOT).contains(query);
                    if (!matched) for (NodeGraph.Kind variant : NodeGraph.Kind.values()) {
                        if (variant.catalogKind() == kind && (variant.title.toLowerCase(Locale.ROOT).contains(query)
                                || variantLabel(variant).toLowerCase(Locale.ROOT).contains(query))) {
                            matched = true;
                            break;
                        }
                    }
                    if (matched) matches.add(kind);
                }
                if (matches.isEmpty()) continue;
                any = true;
                boolean open = source != null || !query.isEmpty() || expanded.contains(group);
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
                header.setFocusable(source == null && query.isEmpty());
                if (source == null && query.isEmpty()) header.setOnClickListener(v -> {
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
                    TextView name = catalogText(familyTitle(kind), 13, Workspace.COLOR_TEXT);
                    row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
                    row.setFocusable(true);
                    row.setOnClickListener(view -> {
                        dialog.dismiss();
                        if (catalogDialog == dialog) catalogDialog = null;
                        if (graph != current || !landscapeAvailable || !isShown()) return;
                        NodeGraph.Kind chosen = compatibleCatalogVariant(current, source, output, kind);
                        if (chosen == null) return;
                        if (source == null) addNode(chosen);
                        else chooseConnectedInput(current, source, output, chosen, dropX, dropY);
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

    private void openNodeDialog(Dialog dialog, View panel, int widthDp, int heightDp,
                                Runnable onDismiss) {
        catalogDialog = dialog;
        dialog.setOnDismissListener(d -> {
            if (catalogDialog == dialog) {
                if (choiceDialog != null) choiceDialog.dismiss();
                catalogDialog = null;
            }
            if (onDismiss != null) onDismiss.run();
        });
        showDialogWindow(dialog, panel, widthDp, heightDp);
    }

    private void showDialogWindow(Dialog dialog, View panel, int widthDp, int heightDp) {
        dialog.setContentView(panel);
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
                    heightDp == WindowManager.LayoutParams.WRAP_CONTENT
                            ? WindowManager.LayoutParams.WRAP_CONTENT
                            : Math.min(dp(heightDp), Math.max(1, availableHeight - dp(24))));
        }
    }

    private boolean canOpenNodeDialog() {
        return landscapeAvailable && graph != null && catalogDialog == null && inlineEditor == null && isShown()
                && !activity.isFinishing() && !activity.isDestroyed();
    }


    private String inputLabel(NodeGraph.Node node, int port) {
        String name = node.kind.inputAt(port).name;
        switch (name) {
            case "value": return activity.getString(R.string.cl_node_value_input);
            case "amount": return activity.getString(R.string.cl_node_change_amount);
            case "path": return activity.getString(R.string.cl_node_media_path);
            case "index": return activity.getString(R.string.cl_node_table_index);
            case "gravityX": return activity.getString(R.string.cl_node_physics_gravity_x);
            case "gravityY": return activity.getString(R.string.cl_node_physics_gravity_y);
            case "dynamic": return activity.getString(R.string.cl_node_physics_dynamic);
            case "velocityX": case "impulseX": return "X";
            case "velocityY": case "impulseY": return "Y";
            case "otherBody": return activity.getString(R.string.cl_node_physics_other);
            case "sheet": return activity.getString(R.string.cl_node_animation_sheet);
            case "frameWidth": return activity.getString(R.string.cl_node_animation_frame_width);
            case "frameHeight": return activity.getString(R.string.cl_node_animation_frame_height);
            case "frames": return activity.getString(R.string.cl_node_animation_frames);
            case "frameSequence": return activity.getString(R.string.cl_node_animation_sequence);
            case "fps": return activity.getString(R.string.cl_node_animation_fps);
            case "angle": return activity.getString(R.string.cl_node_media_angle);
            case "scale": return activity.getString(R.string.cl_node_media_scale);
            case "stream": return activity.getString(R.string.cl_node_media_stream);
            case "loop": return activity.getString(R.string.cl_node_media_loop);
            case "volume": return activity.getString(R.string.cl_node_media_volume);
            case "A":
            case "B":
                if (node.kind.category == NodeGraph.Category.COMPARISON
                        && node.kind.inputAt(port).type == NodeGraph.ValueType.ANY
                        && node.dataSource(port) == null)
                    return activity.getString(R.string.cl_node_comparison_text_operand, name);
                return name;
            case "argument": return activity.getString(R.string.cl_node_external_argument);
            case "condition": return activity.getString(R.string.cl_node_flow_condition);
            case "count": return activity.getString(R.string.cl_node_flow_count);
            case "width": return activity.getString(R.string.cl_node_graphics_width_input);
            case "height": return activity.getString(R.string.cl_node_graphics_height_input);
            case "radius": return activity.getString(R.string.cl_node_graphics_radius_input);
            default: return name;
        }
    }

    private String executionLabel(NodeGraph.Kind kind, int port) {
        if (!kind.isFlow()) return activity.getString(R.string.cl_node_disconnect_action);
        if (port == 0) return activity.getString(R.string.cl_node_flow_after);
        if (port == 2) return activity.getString(R.string.cl_node_flow_false);
        return activity.getString(kind == NodeGraph.Kind.FOR
                ? R.string.cl_node_flow_body : R.string.cl_node_flow_true);
    }

    private String connectionNodeLabel(NodeGraph current, NodeGraph.Node node) {
        return nodeTitle(node.kind) + " #" + (current.nodes().indexOf(node) + 1);
    }

    private void showDisconnectOptions() {
        if (!canOpenNodeDialog() || selected == null) return;
        final NodeGraph current = graph;
        final NodeGraph.Node node = selected;
        List<NodeGraph.Connection> connections = current.connectionsOf(node);
        if (connections.isEmpty()) return;
        if (connections.size() == 1) {
            if (current.disconnectConnection(connections.get(0))) {
                pending = null;
                refreshContent();
            }
            return;
        }
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity,
                activity.getString(R.string.cl_node_disconnect), android.R.string.cancel,
                WorkspaceIconView.CHECK, R.string.cl_node_disconnect, false);
        heading.close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(heading);

        LinearLayout choices = new LinearLayout(activity);
        choices.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(choices, new ScrollView.LayoutParams(-1, -2));
        // Measure the actual rows, including wrapped labels. Keep the header fixed,
        // and scroll all selection controls together on short landscape displays.
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1f));

        java.util.ArrayList<android.widget.CheckBox> checks = new java.util.ArrayList<>();
        TextView selectAll = control();
        selectAll.setTextColor(Workspace.COLOR_TEXT);
        selectAll.setBackground(surface(Workspace.COLOR_FIELD, 8));
        TextView count = catalogText("", 12, Workspace.COLOR_MUTED);
        count.setPadding(0, dp(4), 0, 0);
        Runnable update = () -> {
            int selectedCount = 0;
            for (android.widget.CheckBox check : checks) if (check.isChecked()) selectedCount++;
            heading.primary.setEnabled(selectedCount > 0);
            selectAll.setText(selectedCount == connections.size()
                    ? R.string.cl_node_disconnect_clear : R.string.cl_node_disconnect_all);
            count.setText(activity.getString(R.string.cl_node_disconnect_count, selectedCount, connections.size()));
        };
        for (NodeGraph.Connection edge : connections) {
            boolean incoming = edge.to == node;
            NodeGraph.Node other = incoming ? edge.from : edge.to;
            String port = edge.port < 0 ? executionLabel(edge.from.kind, -1 - edge.port)
                    : inputLabel(edge.to, edge.port);
            String label = activity.getString(incoming ? R.string.cl_node_disconnect_incoming
                    : R.string.cl_node_disconnect_outgoing, port, connectionNodeLabel(current, other));
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(10), dp(2), dp(10), dp(2));
            row.setBackground(surface(Workspace.COLOR_FIELD, 8));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(6);
            choices.addView(row, params);
            checks.add(CodeLoveModal.checkboxRow(activity, row, label, false, update));
        }
        selectAll.setOnClickListener(v -> {
            boolean all = true;
            for (android.widget.CheckBox check : checks) all &= check.isChecked();
            for (android.widget.CheckBox check : checks) check.setChecked(!all);
        });
        choices.addView(selectAll, new LinearLayout.LayoutParams(-1, dp(40)));
        choices.addView(count);
        heading.primary.setOnClickListener(v -> {
            if (graph != current || !current.nodes().contains(node)) {
                dialog.dismiss();
                return;
            }
            for (int i = 0; i < checks.size(); i++)
                if (checks.get(i).isChecked()) current.disconnectConnection(connections.get(i));
            pending = null;
            dialog.dismiss();
            refreshContent();
        });
        update.run();
        openNodeDialog(dialog, panel, 460, WindowManager.LayoutParams.WRAP_CONTENT, null);
    }

    private void showNodeHelp(NodeGraph.Node node) {
        NodeGraph.Kind kind = node.kind;
        int detail;
        switch (kind.category) {
            case EVENTS: detail = R.string.cl_node_help_events; break;
            case VALUES: detail = R.string.cl_node_help_values; break;
            case VARIABLES: detail = kind.isVariableChange() ? R.string.cl_node_help_variable_change
                    : R.string.cl_node_help_variables; break;
            case MATH: detail = R.string.cl_node_help_math; break;
            case COMPARISON: detail = R.string.cl_node_help_comparison; break;
            case LOGIC: detail = R.string.cl_node_help_logic; break;
            case FLOW: detail = kind == NodeGraph.Kind.FOR ? R.string.cl_node_help_for : R.string.cl_node_help_condition; break;
            case EXTERNAL: detail = R.string.cl_node_context_external; break;
            case GRAPHICS: detail = R.string.cl_node_help_graphics; break;
            case IMAGES: detail = R.string.cl_node_help_images; break;
            case AUDIO: detail = R.string.cl_node_help_audio; break;
            case TABLES: detail = R.string.cl_node_help_tables; break;
            case PHYSICS: detail = R.string.cl_node_help_physics; break;
            case ANIMATIONS: detail = R.string.cl_node_help_animations; break;
            default: detail = R.string.cl_node_help_debug;
        }
        StringBuilder message = new StringBuilder(activity.getString(detail));
        if (kind.operator != null) message.append("\n\n").append(activity.getString(R.string.cl_node_help_operator, kind.operator));
        if (kind.input) message.append("\n\n").append(activity.getString(R.string.cl_node_help_execution_in));
        if (kind.hasExecutionOutput()) message.append("\n").append(activity.getString(R.string.cl_node_help_execution_out));
        if (kind.inputCount() > 0 || kind.isValue())
            message.append("\n").append(activity.getString(R.string.cl_node_help_data_ports));
        for (int port = 0; port < kind.inputCount(); port++)
            message.append("\n").append(inputLabel(node, port)).append(": ")
                    .append(valueTypeLabel(kind.inputAt(port).type));
        if (kind.isValue()) message.append("\n").append(activity.getString(R.string.cl_node_context_output))
                .append(": ").append(valueTypeLabel(kind.dataOutputType));
        if (kind.isFlow()) {
            for (int port = 1; port < kind.executionOutputCount(); port++)
                message.append("\n").append(executionLabel(kind, port));
            message.append("\n").append(executionLabel(kind, 0));
        }
        CodeLoveModal.message(activity, nodeTitle(kind), message.toString(), activity.getString(android.R.string.ok));
    }

    private String valueTypeLabel(NodeGraph.ValueType type) {
        switch (type) {
            case NUMBER: return activity.getString(R.string.cl_node_value_number);
            case TEXT: return activity.getString(R.string.cl_node_value_text);
            case BOOLEAN: return activity.getString(R.string.cl_node_value_boolean);
            default: return activity.getString(R.string.cl_node_context_any);
        }
    }

    private void showParameters() {
        if (!canOpenNodeDialog()) return;
        if (selectedAnnotation != null) {
            showGroupEditor(selectedAnnotation);
            return;
        }
        if (selected == null) return;
        NodeGraph current = graph;
        NodeGraph.Node node = selected;
        if (node.kind.isColor()) showColorParameters(current, node);
        else if (node.kind.isConfigurableVariant()) showVariantParameters(current, node);
        else showGenericParameters(current, node);
    }

    /** Shared compact form for configurable families; variants are detached until Apply. */
    private void showVariantParameters(NodeGraph current, NodeGraph.Node node) {
        final NodeGraph.Kind originalKind = node.kind;
        final String originalName = node.text();
        final boolean named = originalKind.hasNamedParameter();
        final boolean change = originalKind.isVariableChange();
        final boolean transport = originalKind.isAudioControl();
        final int count = originalKind.inputCount();
        final String[] originalInputs = new String[count];
        final NodeGraph.Node[] originalSources = new NodeGraph.Node[count];
        for (int i = 0; i < count; i++) {
            originalInputs[i] = node.inputText(i);
            originalSources[i] = node.dataSource(i);
        }
        final NodeGraph.Kind[] chosen = {originalKind};
        final NodeGraph.Node[] draftNode = {current.variantDraft(node, originalKind)};
        final String[][] values = {originalInputs.clone()};
        final String[] name = {originalName};
        final java.util.EnumMap<NodeGraph.Kind, String[]> remembered = new java.util.EnumMap<>(NodeGraph.Kind.class);
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity, familyTitle(originalKind),
                android.R.string.cancel, WorkspaceIconView.CHECK, R.string.cl_node_apply_parameter, false);
        TextView error = catalogText("", 12, Workspace.COLOR_DANGER);
        TextView result = catalogText("", 14, Workspace.COLOR_FOLDER);
        TextView variantTitle = catalogText("", 13, Workspace.COLOR_MUTED);
        LinearLayout choices = new LinearLayout(activity);
        choices.setOrientation(LinearLayout.VERTICAL);
        panel.addView(variantTitle);
        panel.addView(choices);
        LinearLayout equalityTypes = new LinearLayout(activity);
        equalityTypes.setOrientation(LinearLayout.VERTICAL);
        panel.addView(equalityTypes);
        LinearLayout fieldsBox = new LinearLayout(activity);
        fieldsBox.setOrientation(LinearLayout.VERTICAL);
        panel.addView(fieldsBox);
        panel.addView(result);
        TextView compatibility = catalogText(activity.getString(R.string.cl_node_variant_connected), 11, Workspace.COLOR_MUTED);
        panel.addView(compatibility);
        panel.addView(error);

        Runnable validate = () -> {
            NodeGraph.Kind kind = chosen[0];
            boolean valid = current.canChangeVariant(node, kind)
                    && (!named || NodeGraph.validatedParameter(kind, -1, name[0]) != null);
            for (int i = 0; i < kind.inputCount(); i++)
                if (NodeGraph.validatedParameter(kind, i, values[0][i]) == null) valid = false;
            heading.primary.setEnabled(valid);
            error.setVisibility(valid ? View.GONE : View.VISIBLE);
            error.setText(R.string.cl_node_invalid_parameter);
            if (!named) {
                String preview = kind.hasMathPreview() ? draftNode[0].previewMath(values[0])
                        : draftNode[0].previewBoolean(values[0]);
                result.setText(activity.getString(R.string.cl_node_math_result) + ": "
                        + (preview == null ? activity.getString(R.string.cl_node_math_unavailable) : preview));
            }
        };
        if (named) result.setVisibility(View.GONE);
        // Keep the same name field when the type changes.
        final EditText variableField;
        final FrameLayout variableList;
        if (named) {
            TextView label = catalogText(activity.getString(parameterNameLabel(originalKind)), 12, Workspace.COLOR_MUTED);
            panel.addView(label, 3);
            variableField = new EditText(activity);
            styleVariantField(variableField, NodeGraph.ValueType.TEXT, originalName, NodeGraph.MAX_VARIABLE_NAME_LENGTH);
            variableField.setContentDescription(label.getText());
            LinearLayout nameRow = new LinearLayout(activity);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);
            nameRow.addView(variableField, new LinearLayout.LayoutParams(0, -2, 1f));
            int chooserTitle = transport || originalKind.isTable()
                    ? R.string.cl_node_existing_resources : R.string.cl_node_existing_variables;
            variableList = pickerButton(WorkspaceIconView.CHEVRON_DOWN, chooserTitle);
            variableList.setOnClickListener(v -> showNamePicker(dialog, variableField,
                    existingNames(current, node, chosen[0]), chooserTitle));
            LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(dp(44), dp(44));
            listParams.leftMargin = dp(4);
            nameRow.addView(variableList, listParams);
            panel.addView(nameRow, 4, new LinearLayout.LayoutParams(-1, -2));
            variableField.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    name[0] = s.toString();
                    validate.run();
                }
                @Override public void afterTextChanged(Editable e) {}
            });
        } else {
            variableField = null;
            variableList = null;
        }

        Runnable renderFields = () -> {
            fieldsBox.removeAllViews();
            NodeGraph.Kind kind = chosen[0];
            if (variableField != null) {
                java.util.TreeSet<String> names = existingNames(current, node, kind);
                variableList.setVisibility(names.isEmpty() ? View.GONE : View.VISIBLE);
            }
            boolean pair = kind.category == NodeGraph.Category.MATH
                    || kind.category == NodeGraph.Category.COMPARISON;
            LinearLayout operandRow = new LinearLayout(activity);
            operandRow.setOrientation(LinearLayout.HORIZONTAL);
            if (pair) fieldsBox.addView(operandRow, new LinearLayout.LayoutParams(-1, -2));
            for (int i = 0; i < kind.inputCount(); i++) {
                LinearLayout cell = fieldsBox;
                if (pair) {
                    cell = new LinearLayout(activity);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
                    if (i > 0) params.leftMargin = dp(6);
                    operandRow.addView(cell, params);
                }
                final int index = i;
                NodeGraph.ValueType type = kind.inputAt(i).type;
                TextView label = catalogText(inputLabel(draftNode[0], i), 12, Workspace.COLOR_MUTED);
                cell.addView(label);
                if (draftNode[0].dataSource(i) != null) {
                    NodeGraph.Node source = draftNode[0].dataSource(i);
                    cell.addView(connectedParameter(nodeTitle(source.kind)
                            + (source.kind.hasNamedParameter() ? " · " + source.text() : ""), 13, false));
                    TextView fallback = catalogText(activity.getString(R.string.cl_node_value_fallback)
                            + ": " + values[0][i], 11, Workspace.COLOR_MUTED);
                    cell.addView(fallback);
                } else if (type == NodeGraph.ValueType.BOOLEAN) {
                    android.widget.RadioGroup group = new android.widget.RadioGroup(activity);
                    group.setOrientation(LinearLayout.HORIZONTAL);
                    int yes = View.generateViewId(), no = View.generateViewId();
                    for (boolean value : new boolean[]{true, false}) {
                        android.widget.RadioButton option = new android.widget.RadioButton(activity);
                        option.setId(value ? yes : no);
                        option.setText(Boolean.toString(value));
                        option.setTextColor(Workspace.COLOR_TEXT);
                        option.setButtonTintList(null);
                        option.setButtonDrawable(booleanRadioIndicator());
                        group.addView(option, new android.widget.RadioGroup.LayoutParams(0, dp(44), 1f));
                    }
                    group.check("true".equals(values[0][i]) ? yes : no);
                    group.setOnCheckedChangeListener((v, id) -> {
                        if (id == -1) return;
                        values[0][index] = id == yes ? "true" : "false";
                        validate.run();
                    });
                    cell.addView(group);
                } else {
                    EditText field = variantField(type, values[0][i], NodeGraph.MAX_TEXT_LENGTH);
                    if (type == NodeGraph.ValueType.TEXT) {
                        field.setSingleLine(false);
                        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
                        field.setMinLines(2);
                        field.setMaxLines(3);
                        field.setGravity(Gravity.TOP | Gravity.START);
                        field.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_NONE);
                    }
                    field.setContentDescription(label.getText());
                    cell.addView(field, new LinearLayout.LayoutParams(-1, -2));
                    field.addTextChangedListener(new TextWatcher() {
                        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                            values[0][index] = type == NodeGraph.ValueType.NUMBER
                                    ? s.toString().replace(',', '.') : s.toString();
                            validate.run();
                        }
                        @Override public void afterTextChanged(Editable e) {}
                    });
                }
            }
            validate.run();
        };
        Runnable[] renderChoices = new Runnable[1];
        java.util.function.Consumer<NodeGraph.Kind> changeVariant = kind -> {
            if (chosen[0] == kind) return;
            NodeGraph.Node next = current.variantDraft(node, kind);
            if (next == null) return;
            remembered.put(chosen[0], values[0].clone());
            String[] nextValues = remembered.get(kind);
            if (nextValues == null) {
                nextValues = new String[kind.inputCount()];
                for (int i = 0; i < nextValues.length; i++) {
                    String value = i < values[0].length ? values[0][i] : null;
                    nextValues[i] = next.dataSource(i) == null
                            && NodeGraph.validatedParameter(kind, i, value) != null
                            ? value : next.inputText(i);
                }
            }
            chosen[0] = kind;
            draftNode[0] = next;
            values[0] = nextValues;
            renderChoices[0].run();
            renderFields.run();
        };
        renderChoices[0] = () -> {
            choices.removeAllViews();
            equalityTypes.removeAllViews();
            variantTitle.setText(transport ? variantLabel(chosen[0]) : change
                    ? variantLabel(chosen[0]) + " · " + valueTypeLabel(chosen[0].variableType())
                    : named ? valueTypeLabel(chosen[0].variableType()) : variantLabel(chosen[0]));
            boolean blocked = false;
            for (NodeGraph.Kind candidate : NodeGraph.Kind.values())
                if (candidate.catalogKind() == originalKind.catalogKind()
                        && !current.canChangeVariant(node, candidate)) blocked = true;
            compatibility.setVisibility(blocked ? View.VISIBLE : View.GONE);
            LinearLayout row = null;
            int index = 0;
            for (NodeGraph.Kind base : NodeGraph.Kind.values()) {
                if (base.catalogKind() != originalKind.catalogKind()) continue;
                if (base.isEquality() && base != NodeGraph.Kind.EQUAL && base != NodeGraph.Kind.NOT_EQUAL) continue;
                NodeGraph.Kind option = base;
                if (base.isEquality()) {
                    NodeGraph.ValueType preferred = chosen[0].isEquality()
                            ? chosen[0].inputAt(0).type : NodeGraph.ValueType.NUMBER;
                    option = base.equalityVariant(preferred);
                    if (!current.canChangeVariant(node, option)) option = base;
                }
                final NodeGraph.Kind kind = option;
                if (index++ % 3 == 0) {
                    row = new LinearLayout(activity);
                    choices.addView(row, new LinearLayout.LayoutParams(-1, -2));
                }
                boolean active = named ? kind == chosen[0] : kind.operator.equals(chosen[0].operator);
                String label = change || transport ? variantLabel(kind)
                        : named ? valueTypeLabel(kind.variableType()) : kind.operator;
                addVariantChoice(row, label,
                        named && !change && !transport ? valueTypeLabel(kind.variableType()) : variantLabel(kind), active,
                        current.canChangeVariant(node, kind), () -> changeVariant.accept(kind));
            }
            if (chosen[0].isEquality()) {
                equalityTypes.addView(catalogText(activity.getString(R.string.cl_node_operand_type), 12, Workspace.COLOR_MUTED));
                LinearLayout types = new LinearLayout(activity);
                equalityTypes.addView(types);
                for (NodeGraph.ValueType type : new NodeGraph.ValueType[]{
                        NodeGraph.ValueType.NUMBER, NodeGraph.ValueType.ANY, NodeGraph.ValueType.BOOLEAN}) {
                    NodeGraph.Kind kind = chosen[0].equalityVariant(type);
                    String label = valueTypeLabel(type == NodeGraph.ValueType.ANY ? NodeGraph.ValueType.TEXT : type);
                    addVariantChoice(types, label, label, kind == chosen[0],
                            current.canChangeVariant(node, kind), () -> changeVariant.accept(kind));
                }
            }
        };
        heading.close.setOnClickListener(v -> dialog.dismiss());
        heading.primary.setOnClickListener(v -> {
            boolean unchanged = graph == current && current.nodes().contains(node)
                    && node.kind == originalKind && node.text().equals(originalName);
            for (int i = 0; unchanged && i < count; i++)
                unchanged = node.dataSource(i) == originalSources[i] && node.inputText(i).equals(originalInputs[i]);
            if (!unchanged || !current.setVariantParameters(node, chosen[0], named ? name[0] : null, values[0])) {
                CodeLoveNotice.show(activity, R.string.cl_node_invalid_parameter);
                return;
            }
            dialog.dismiss();
            refreshContent();
        });
        renderChoices[0].run();
        renderFields.run();
        openAdaptiveParameters(dialog, panel, heading, new View[0], new EditText[0], null);
    }

    private java.util.TreeSet<String> existingNames(NodeGraph current, NodeGraph.Node excluded,
            NodeGraph.Kind kind) {
        java.util.TreeSet<String> names = new java.util.TreeSet<>();
        for (NodeGraph.Node candidate : current.nodes()) {
            if (candidate == excluded) continue;
            if (kind.isPhysics()) {
                if (candidate.kind == NodeGraph.Kind.PHYSICS_BODY) names.add(candidate.text());
            } else if (kind.isAnimation()) {
                if (candidate.kind.isAnimationCreator()) names.add(candidate.text());
            } else if (kind.isTable()) {
                if (candidate.kind == NodeGraph.Kind.TABLE_CREATE) names.add(candidate.text());
            } else if (kind.isMedia()) {
                if (candidate.kind.isMediaLoad() && candidate.kind.category == kind.category)
                    names.add(candidate.text());
            } else if (kind.isVariable() && candidate.kind.isVariable() && candidate.kind.input
                    && candidate.kind.variableType() == kind.variableType()) names.add(candidate.text());
        }
        return names;
    }

    private FrameLayout pickerButton(int icon, int title) {
        FrameLayout button = iconControl(new WorkspaceIconView(activity, icon, Workspace.COLOR_FOLDER));
        button.setBackground(surface(Workspace.COLOR_FIELD, 8));
        labelControl(button, title);
        return button;
    }

    private LinearLayout pickerRow(EditText field, FrameLayout button) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(field, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(44), dp(44));
        params.leftMargin = dp(4);
        row.addView(button, params);
        return row;
    }

    private boolean pickerCurrent(Dialog parent, Dialog picker, NodeGraph current) {
        return parent == catalogDialog && parent.isShowing() && picker == choiceDialog
                && picker.isShowing() && graph == current && isShown() && landscapeAvailable;
    }

    private Dialog openPicker(Dialog parent, int title, LinearLayout content) {
        if (parent != catalogDialog || !parent.isShowing() || choiceDialog != null) return null;
        View focused = parent.getCurrentFocus();
        if (focused != null) {
            android.view.inputmethod.InputMethodManager ime =
                    (android.view.inputmethod.InputMethodManager) activity.getSystemService(
                            android.content.Context.INPUT_METHOD_SERVICE);
            if (ime != null) ime.hideSoftInputFromWindow(focused.getWindowToken(), 0);
            focused.clearFocus();
        }
        Dialog picker = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity, activity.getString(title),
                android.R.string.cancel, -1, 0, false);
        heading.close.setOnClickListener(v -> picker.dismiss());
        panel.addView(heading);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        choiceDialog = picker;
        picker.setOnDismissListener(d -> { if (choiceDialog == picker) choiceDialog = null; });
        showDialogWindow(picker, panel, 400, 270);
        Window window = picker.getWindow();
        if (window != null) window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        return picker;
    }

    private void pickerItem(LinearLayout list, String label, int icon, boolean selected, Runnable action) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(6), dp(10), dp(6));
        row.setMinimumHeight(dp(44));
        row.setBackground(surface(selected ? Workspace.actionBackground(Workspace.COLOR_FOLDER)
                : Workspace.COLOR_FIELD, 8));
        if (icon >= 0) {
            WorkspaceIconView image = new WorkspaceIconView(activity, icon, Workspace.COLOR_FOLDER);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(20), dp(20));
            params.rightMargin = dp(10);
            row.addView(image, params);
        }
        TextView text = catalogText(label, 14, selected ? Workspace.COLOR_FOLDER : Workspace.COLOR_TEXT);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setFocusable(true);
        row.setContentDescription(label);
        row.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(4);
        list.addView(row, params);
    }

    private LinearLayout pickerContent() {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        return content;
    }

    private void showNamePicker(Dialog parent, EditText field, java.util.Collection<String> names, int title) {
        if (names.isEmpty()) return;
        NodeGraph current = graph;
        LinearLayout list = pickerContent();
        Dialog picker = openPicker(parent, title, list);
        if (picker == null) return;
        for (String name : names) pickerItem(list, name, -1, name.contentEquals(field.getText()), () -> {
            if (pickerCurrent(parent, picker, current) && field.isAttachedToWindow()) field.setText(name);
            picker.dismiss();
        });
    }

    private LinearLayout resourceNameRow(Dialog dialog, EditText field, java.util.Collection<String> names) {
        if (names.isEmpty()) {
            LinearLayout row = pickerContent();
            row.addView(field, new LinearLayout.LayoutParams(-1, -2));
            return row;
        }
        FrameLayout button = pickerButton(WorkspaceIconView.CHEVRON_DOWN, R.string.cl_node_existing_resources);
        button.setOnClickListener(v -> showNamePicker(dialog, field, names, R.string.cl_node_existing_resources));
        return pickerRow(field, button);
    }

    private LinearLayout assetPathRow(Dialog parent, EditText field, NodeGraph.Kind kind) {
        FrameLayout button = pickerButton(WorkspaceIconView.FOLDER, R.string.cl_node_choose_asset);
        button.setEnabled(graphStorage != null);
        button.setOnClickListener(v -> {
            DirectSafStorage storage = graphStorage;
            NodeGraph current = graph;
            if (storage == null) return;
            LinearLayout list = pickerContent();
            Dialog picker = openPicker(parent, R.string.cl_node_choose_asset, list);
            if (picker != null) browseAssets(parent, picker, list, field, storage, current,
                    storage.getRoot(), kind == NodeGraph.Kind.IMAGE_LOAD);
        });
        return pickerRow(field, button);
    }

    private static boolean matchesAsset(String name, boolean image) {
        String lower = name.toLowerCase(Locale.ROOT);
        String[] extensions = image
                ? new String[]{".png", ".jpg", ".jpeg", ".bmp", ".tga", ".hdr", ".dds", ".ktx", ".pkm", ".astc"}
                : new String[]{".ogg", ".oga", ".wav", ".mp3", ".flac", ".mod", ".xm", ".s3m", ".it"};
        for (String extension : extensions) if (lower.endsWith(extension)) return true;
        return false;
    }

    private String assetPath(DirectSafStorage storage, File entry) {
        String root = storage.getRoot().getAbsolutePath() + File.separator;
        String path = entry.getAbsolutePath();
        return path.startsWith(root) ? path.substring(root.length()).replace(File.separatorChar, '/') : "";
    }

    private void browseAssets(Dialog parent, Dialog picker, LinearLayout list, EditText field,
            DirectSafStorage storage, NodeGraph current, File directory, boolean image) {
        list.removeAllViews();
        TextView loading = catalogText(activity.getString(R.string.cl_node_asset_loading), 13, Workspace.COLOR_MUTED);
        list.addView(loading);
        new Thread(() -> {
            java.util.List<DirectSafStorage.Entry> entries;
            try {
                entries = new java.util.ArrayList<>(storage.list(directory));
                entries.sort((a, b) -> a.directory != b.directory ? (a.directory ? -1 : 1)
                        : a.name.compareToIgnoreCase(b.name));
            } catch (java.io.IOException | RuntimeException e) {
                entries = null;
            }
            final java.util.List<DirectSafStorage.Entry> found = entries;
            activity.runOnUiThread(() -> {
                if (!pickerCurrent(parent, picker, current) || graphStorage != storage) return;
                list.removeAllViews();
                String path = assetPath(storage, directory);
                TextView location = catalogText(path.isEmpty() ? "/" : path, 12, Workspace.COLOR_MUTED);
                location.setPadding(0, 0, 0, dp(6));
                list.addView(location);
                if (!directory.equals(storage.getRoot()))
                    pickerItem(list, "..", WorkspaceIconView.FOLDER, false,
                            () -> browseAssets(parent, picker, list, field, storage, current,
                                    directory.getParentFile(), image));
                if (found == null) {
                    list.addView(catalogText(activity.getString(R.string.cl_node_asset_error), 13, Workspace.COLOR_DANGER));
                    return;
                }
                int count = 0;
                for (DirectSafStorage.Entry entry : found) {
                    if (NodeGraphStore.DIRECTORY.equals(entry.name)) continue;
                    if (!entry.directory && !matchesAsset(entry.name, image)) continue;
                    count++;
                    pickerItem(list, entry.name, entry.directory ? WorkspaceIconView.FOLDER : -1,
                            !entry.directory && assetPath(storage, entry.file).contentEquals(field.getText()), () -> {
                        if (!pickerCurrent(parent, picker, current) || graphStorage != storage) return;
                        if (entry.directory) {
                            browseAssets(parent, picker, list, field, storage, current, entry.file, image);
                        } else {
                            list.removeAllViews();
                            list.addView(catalogText(activity.getString(R.string.cl_node_asset_loading), 13, Workspace.COLOR_MUTED));
                            new Thread(() -> {
                                boolean valid;
                                try {
                                    storage.verifyExplorerDocument(entry.file, entry.documentId, false);
                                    valid = true;
                                } catch (java.io.IOException | RuntimeException e) { valid = false; }
                                final boolean verified = valid;
                                activity.runOnUiThread(() -> {
                                    if (!pickerCurrent(parent, picker, current) || graphStorage != storage) return;
                                    if (verified && field.isAttachedToWindow()) {
                                        String relative = assetPath(storage, entry.file);
                                        NodeGraph.Kind loadKind = image ? NodeGraph.Kind.IMAGE_LOAD : NodeGraph.Kind.AUDIO_LOAD;
                                        if (NodeGraph.validatedParameter(loadKind, 0, relative) != null) {
                                            field.setText(relative);
                                            picker.dismiss();
                                        } else {
                                            picker.dismiss();
                                            CodeLoveNotice.show(activity, R.string.cl_node_invalid_parameter);
                                        }
                                    } else browseAssets(parent, picker, list, field, storage, current, directory, image);
                                });
                            }, "CodeLove-asset-verify").start();
                        }
                    });
                }
                if (count == 0) list.addView(catalogText(activity.getString(R.string.cl_node_asset_empty), 13, Workspace.COLOR_MUTED));
            });
        }, "CodeLove-asset-list").start();
    }

    private void addVariantChoice(LinearLayout row, String label, String description,
            boolean active, boolean compatible, Runnable action) {
        TextView button = catalogText(label, 14, active ? Workspace.COLOR_FOLDER : Workspace.COLOR_TEXT);
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setEllipsize(android.text.TextUtils.TruncateAt.END);
        button.setBackground(surface(active ? Workspace.actionBackground(Workspace.COLOR_FOLDER)
                : Workspace.COLOR_FIELD, 8));
        button.setContentDescription(description);
        button.setSelected(active);
        button.setEnabled(compatible);
        button.setAlpha(compatible ? 1f : 0.45f);
        button.setFocusable(compatible);
        button.setOnClickListener(v -> { if (compatible) action.run(); });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(38), 1f);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        row.addView(button, params);
    }

    private EditText variantField(NodeGraph.ValueType type, String value, int maxLength) {
        EditText field = type == NodeGraph.ValueType.NUMBER ? new ScrubNumberField() : new EditText(activity);
        styleVariantField(field, type, value, maxLength);
        return field;
    }

    private void styleVariantField(EditText field, NodeGraph.ValueType type, String value, int maxLength) {
        boolean numeric = type == NodeGraph.ValueType.NUMBER;
        field.setSingleLine(true);
        field.setTextSize(14);
        field.setTextColor(Workspace.COLOR_TEXT);
        int padding = field instanceof ScrubNumberField ? 23 : 10;
        field.setPadding(dp(padding), dp(6), dp(padding), dp(6));
        if (field instanceof ScrubNumberField) {
            field.setGravity(Gravity.CENTER);
            field.setOnFocusChangeListener((v, focused) ->
                    ((ScrubNumberField) field).setScrubEnabled(!focused));
        }
        field.setMinHeight(dp(44));
        field.setBackground(surface(Workspace.COLOR_FIELD, 8));
        applyParameterSelectionAppearance(field);
        field.setInputType(numeric ? android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
                : android.text.InputType.TYPE_CLASS_TEXT);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(maxLength)});
        field.setText(value);
        field.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_DONE) return false;
            android.view.inputmethod.InputMethodManager ime =
                    (android.view.inputmethod.InputMethodManager) activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (ime != null) ime.hideSoftInputFromWindow(field.getWindowToken(), 0);
            field.clearFocus();
            return true;
        });
    }

    /** One draft panel for all non-color nodes, driven by their typed metadata. */
    private void showGenericParameters(NodeGraph current, NodeGraph.Node node) {
        final NodeGraph.Kind originalKind = node.kind;
        final NodeGraph.Kind[] draftKind = {originalKind};
        final boolean animationCreator = originalKind.isAnimationCreator();
        final boolean pairedLogic = originalKind == NodeGraph.Kind.AND || originalKind == NodeGraph.Kind.OR;
        final boolean compactMedia = animationCreator || originalKind == NodeGraph.Kind.PHYSICS_BODY
                || originalKind == NodeGraph.Kind.AUDIO_LOAD;
        boolean separate = node.kind.parameterType != null && node.kind != NodeGraph.Kind.PRINT;
        int count = node.kind.inputCount() + (separate ? 1 : 0);
        if (count == 0) return;
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity, nodeTitle(node.kind),
                android.R.string.cancel, WorkspaceIconView.CHECK, R.string.cl_node_apply_parameter, false);

        String originalText = node.text();
        String[] original = new String[count];
        String[] draft = new String[count];
        int[] ports = new int[count];
        String[] labels = new String[count];
        NodeGraph.Node[] sources = new NodeGraph.Node[count];
        NodeGraph.ValueType[] types = new NodeGraph.ValueType[count];
        View[] cells = new View[count];
        TextView[] fieldLabels = new TextView[count];
        EditText[] fields = new EditText[count];
        TextView error = catalogText("", 12, Workspace.COLOR_DANGER);
        error.setVisibility(View.GONE);
        FrameLayout apply = heading.primary;
        FrameLayout cancel = heading.close;
        for (int i = 0; i < count; i++) {
            int port = i - (separate ? 1 : 0);
            ports[i] = port;
            types[i] = port < 0 ? node.kind.parameterType : node.kind.inputAt(port).type;
            labels[i] = port < 0 ? activity.getString(node.kind.hasNamedParameter()
                    ? parameterNameLabel(node.kind) : R.string.cl_node_value_input) : inputLabel(node, port);
            original[i] = port < 0 ? originalText : node.inputText(port);
            draft[i] = original[i];
            sources[i] = port < 0 ? null : node.dataSource(port);
        }
        LinearLayout graphicPreview = node.kind.hasShapePreview() ? new LinearLayout(activity) : null;
        TextView previewStatus = graphicPreview == null ? null : catalogText("", 11, Workspace.COLOR_MUTED);
        TextView viewportStatus = graphicPreview == null ? null : catalogText("", 11, Workspace.COLOR_MUTED);
        GraphicParameterPreview graphic = graphicPreview == null ? null : new GraphicParameterPreview(node);
        PreviewReferenceDraft reference = graphic == null ? null : new PreviewReferenceDraft();
        LinearLayout previewDetails = graphicPreview == null ? null : new LinearLayout(activity);
        TextView positionLabel = graphicPreview == null ? null : catalogText("", 11, Workspace.COLOR_MUTED);
        TextView positionValue = graphicPreview == null ? null : catalogText("", 12, Workspace.COLOR_FOLDER);
        TextView dimensionLabel = graphicPreview == null ? null : catalogText("", 11, Workspace.COLOR_MUTED);
        TextView dimensionValue = graphicPreview == null ? null : catalogText("", 12, Workspace.COLOR_FOLDER);
        if (graphicPreview != null) {
            graphicPreview.setOrientation(LinearLayout.VERTICAL);
            graphicPreview.setPadding(dp(8), dp(6), dp(8), dp(6));
            graphicPreview.setBackground(surface(Workspace.COLOR_FIELD, 8));
            previewStatus.setText(activity.getString(R.string.cl_node_graphic_preview,
                    reference.width(), reference.height()));
            graphicPreview.addView(reference.choices, new LinearLayout.LayoutParams(-1, -2));
            LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(-1, -2);
            statusParams.topMargin = dp(5);
            graphicPreview.addView(previewStatus, statusParams);
            previewStatus.setContentDescription(activity.getString(R.string.cl_node_reference_note)
                    + " " + previewStatus.getText());
            LinearLayout previewBody = new LinearLayout(activity);
            previewBody.setGravity(Gravity.CENTER_VERTICAL);
            previewBody.addView(graphic, new LinearLayout.LayoutParams(0, dp(124), 1.65f));
            previewDetails.setOrientation(LinearLayout.VERTICAL);
            previewDetails.setPadding(dp(6), 0, 0, 0);
            // Long numeric literals must not make the preview taller than the form.
            positionValue.setMaxLines(2);
            positionValue.setEllipsize(android.text.TextUtils.TruncateAt.END);
            dimensionValue.setMaxLines(2);
            dimensionValue.setEllipsize(android.text.TextUtils.TruncateAt.END);
            previewDetails.addView(positionLabel);
            previewDetails.addView(positionValue);
            dimensionLabel.setPadding(0, dp(10), 0, 0);
            previewDetails.addView(dimensionLabel);
            previewDetails.addView(dimensionValue);
            previewBody.addView(previewDetails, new LinearLayout.LayoutParams(0, -2, 1f));
            graphicPreview.addView(previewBody, new LinearLayout.LayoutParams(-1, -2));
            graphicPreview.addView(viewportStatus, new LinearLayout.LayoutParams(-1, -2));
        }
        PhysicsParameterPreview physics = hasPhysicsParameterPreview(node.kind)
                ? new PhysicsParameterPreview(node.kind, sources, separate ? 1 : 0) : null;
        LinearLayout physicsPreview = physics == null ? null : new LinearLayout(activity);
        if (physicsPreview != null) {
            physicsPreview.setOrientation(LinearLayout.VERTICAL);
            physicsPreview.setPadding(dp(8), dp(6), dp(8), dp(6));
            physicsPreview.setBackground(surface(Workspace.COLOR_FIELD, 8));
            physicsPreview.addView(physics, new LinearLayout.LayoutParams(-1, dp(128)));
        }
        NodeAssetPreview assetPreview = node.kind.isMediaLoad() || animationCreator
                ? new NodeAssetPreview(activity, graphStorage, node.kind == NodeGraph.Kind.AUDIO_LOAD,
                        () -> graph == current && catalogDialog == dialog && dialog.isShowing()
                                && isShown() && landscapeAvailable, slider -> styleColorSlider(slider, Workspace.COLOR_FOLDER)) : null;
        LinearLayout resultPanel = node.kind.hasMathPreview() || node.kind.hasBooleanPreview()
                ? new LinearLayout(activity) : null;
        TextView resultValue = resultPanel == null ? null : catalogText("", 16, Workspace.COLOR_FOLDER);
        if (resultPanel != null) {
            resultPanel.setGravity(Gravity.CENTER_VERTICAL);
            resultPanel.setPadding(dp(10), dp(8), dp(10), dp(8));
            resultPanel.setBackground(surface(Workspace.COLOR_FIELD, 8));
            TextView resultLabel = catalogText(activity.getString(R.string.cl_node_math_result), 12,
                    Workspace.COLOR_MUTED);
            resultPanel.addView(resultLabel, new LinearLayout.LayoutParams(-2, -2));
            resultValue.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            resultValue.setTypeface(Typeface.DEFAULT_BOLD);
            resultValue.setPadding(dp(8), 0, 0, 0);
            resultPanel.addView(resultValue, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        Runnable validate = () -> {
            String problem = null;
            boolean editable = false;
            for (int i = 0; i < count; i++) {
                if (sources[i] != null) continue;
                editable = true;
                if (NodeGraph.validatedParameter(draftKind[0], ports[i], draft[i]) == null) {
                    int message = ports[i] < 0 && node.kind.isVariable() ? R.string.cl_node_invalid_variable_name
                            : ports[i] < 0 && node.kind.isExternal() ? R.string.cl_node_invalid_external_reference
                            : (ports[i] < 0 ? draftKind[0].parameterType : draftKind[0].inputAt(ports[i]).type)
                                == NodeGraph.ValueType.NUMBER ? R.string.cl_node_invalid_number
                            : R.string.cl_node_invalid_parameter;
                    problem = labels[i] + ": " + activity.getString(message);
                    break;
                }
            }
            error.setText(problem);
            error.setVisibility(problem == null ? View.GONE : View.VISIBLE);
            heading.primary.setEnabled((editable || (reference != null && reference.isChanged()))
                    && problem == null);
            if (physics != null) physics.setValues(draft);
            if (assetPreview != null) updateAssetPreview(assetPreview, current, draftKind[0], draft, sources,
                    separate ? 1 : 0);
            if (resultValue != null) {
                String result = node.kind.hasBooleanPreview() ? node.previewBoolean(draft) : node.previewMath(draft);
                resultValue.setText(result == null
                        ? activity.getString(R.string.cl_node_math_unavailable) : result);
                resultValue.setTextColor(result == null ? Workspace.COLOR_MUTED : Workspace.COLOR_FOLDER);
                resultValue.setContentDescription(activity.getString(R.string.cl_node_math_result)
                        + ": " + resultValue.getText());
            }
            if (graphic != null) {
                String[] values = node.previewGraphics(draft);
                graphic.setReference(reference.width(), reference.height());
                previewStatus.setText(activity.getString(R.string.cl_node_graphic_preview,
                        reference.width(), reference.height()));
                previewStatus.setContentDescription(activity.getString(R.string.cl_node_reference_note)
                        + " " + previewStatus.getText());
                boolean known = values != null;
                // Reserve the same area even for invalid drafts; the viewport must not zoom.
                previewDetails.setVisibility(known ? View.VISIBLE : View.INVISIBLE);
                graphic.setValues(values);
                viewportStatus.setText(graphic.statusResource());
                if (known) {
                    boolean text = node.kind == NodeGraph.Kind.GRAPHICS_PRINT;
                    boolean line = node.kind == NodeGraph.Kind.GRAPHICS_LINE;
                    positionLabel.setText(line ? R.string.cl_node_graphic_start : R.string.cl_node_graphic_position);
                    positionValue.setText(values[text ? 1 : 0] + ", " + values[text ? 2 : 1]);
                    dimensionLabel.setVisibility(text ? View.GONE : View.VISIBLE);
                    dimensionValue.setVisibility(text ? View.GONE : View.VISIBLE);
                    if (line) {
                        dimensionLabel.setText(R.string.cl_node_graphic_end);
                        dimensionValue.setText(values[2] + ", " + values[3]);
                    } else if (node.kind == NodeGraph.Kind.GRAPHICS_CIRCLE) {
                        dimensionLabel.setText(R.string.cl_node_graphics_radius_input);
                        dimensionValue.setText(values[2]);
                    } else if (!text) {
                        dimensionLabel.setText(R.string.cl_node_graphic_dimensions);
                        dimensionValue.setText(values[2] + " × " + values[3]);
                    }
                }
            }
        };

        if (reference != null) reference.changed = validate;
        LinearLayout row = null;
        for (int i = 0; i < count; i++) {
            final int index = i;
            int port = ports[i];
            NodeGraph.ValueType type = types[i];
            boolean numeric = type == NodeGraph.ValueType.NUMBER;
            boolean named = port < 0 && node.kind.hasNamedParameter();
            boolean pairable = numeric || pairedLogic
                    || (animationCreator && port == 3);
            boolean pair = pairable && row != null;
            if (!pair) {
                row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
            LinearLayout cell = new LinearLayout(activity);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setPadding(dp(4), dp(compactMedia ? 2 : 4), dp(4), dp(compactMedia ? 2 : 4));
            cells[i] = cell;
            row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView label = catalogText(labels[i], 12, Workspace.COLOR_MUTED);
            fieldLabels[i] = label;
            cell.addView(label, new LinearLayout.LayoutParams(-1, -2));

            if (sources[i] != null) {
                NodeGraph.Node source = sources[i];
                String name = nodeTitle(source.kind)
                        + (source.kind.parameterType == null ? "" : " · " + source.text());
                LinearLayout connected = connectedParameter(name, 13, false);
                cell.addView(connected, new LinearLayout.LayoutParams(-1, -2));
                TextView fallback = catalogText(activity.getString(R.string.cl_node_value_fallback)
                        + ": " + original[i], 11, Workspace.COLOR_MUTED);
                fallback.setMaxLines(2);
                fallback.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(fallback, new LinearLayout.LayoutParams(-1, -2));
            } else if (type == NodeGraph.ValueType.BOOLEAN) {
                android.widget.RadioGroup choices = new android.widget.RadioGroup(activity);
                boolean horizontalChoices = node.kind == NodeGraph.Kind.PHYSICS_BODY && port == 4;
                choices.setOrientation(horizontalChoices ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
                int trueId = View.generateViewId();
                int falseId = View.generateViewId();
                for (boolean selected : new boolean[]{true, false}) {
                    android.widget.RadioButton option = new android.widget.RadioButton(activity);
                    option.setId(selected ? trueId : falseId);
                    if (node.kind == NodeGraph.Kind.AUDIO_LOAD && port == 1) {
                        option.setText(selected ? R.string.cl_node_media_stream_option : R.string.cl_node_media_static_option);
                    } else if (node.kind == NodeGraph.Kind.PHYSICS_BODY && port == 4) {
                        option.setText(selected ? R.string.cl_node_body_dynamic_option : R.string.cl_node_body_static_option);
                    } else option.setText(Boolean.toString(selected));
                    option.setTextSize(14);
                    option.setTextColor(Workspace.COLOR_TEXT);
                    option.setButtonTintList(null);
                    option.setButtonDrawable(booleanRadioIndicator());
                    option.setBackgroundColor(Color.TRANSPARENT);
                    option.setGravity(Gravity.CENTER_VERTICAL);
                    option.setPadding(dp(4), 0, dp(4), 0);
                    choices.addView(option, horizontalChoices
                            ? new android.widget.RadioGroup.LayoutParams(0, -2, 1f)
                            : new android.widget.RadioGroup.LayoutParams(-1, dp(compactMedia ? 44 : 48)));
                    if (horizontalChoices) option.setMinHeight(dp(44));
                }
                choices.check("true".equals(draft[index]) ? trueId : falseId);
                choices.setOnCheckedChangeListener((group, checkedId) -> {
                    if (checkedId == -1) return;
                    draft[index] = checkedId == trueId ? "true" : "false";
                    validate.run();
                });
                cell.addView(choices, new LinearLayout.LayoutParams(-1, -2));
            } else {
                boolean multiline = !numeric && !named && !node.kind.isMedia()
                        && !node.kind.isPhysics() && !node.kind.isAnimation()
                        && node.kind.category != NodeGraph.Category.COMPARISON;
                boolean chooseReferenceInput = port >= 0
                        && ("sheet".equals(node.kind.inputAt(port).name)
                            || "otherBody".equals(node.kind.inputAt(port).name));
                boolean chooseResource = chooseReferenceInput || named && ((node.kind.isMedia() && !node.kind.isMediaLoad())
                        || (node.kind.isTable() && node.kind != NodeGraph.Kind.TABLE_CREATE)
                        || (node.kind.isNamedPhysics() && node.kind != NodeGraph.Kind.PHYSICS_BODY)
                        || (node.kind.isAnimation() && !node.kind.isAnimationCreator()));
                boolean chooseAsset = port == 0 && node.kind.isMediaLoad();
                boolean frameField = animationCreator && port == 3;
                EditText value = numeric && !frameField ? new ScrubNumberField() : new EditText(activity);
                fields[i] = value;
                value.setSingleLine(!multiline);
                value.setTextSize(14);
                value.setTextColor(Workspace.COLOR_TEXT);
                value.setGravity(numeric ? Gravity.CENTER : (compactMedia && !multiline ? Gravity.CENTER_VERTICAL : Gravity.TOP) | Gravity.START);
                int horizontalPadding = value instanceof ScrubNumberField ? 23 : 10;
                value.setPadding(dp(horizontalPadding), dp(6), dp(horizontalPadding), dp(6));
                value.setBackground(surface(Workspace.COLOR_FIELD, 8));
                applyParameterSelectionAppearance(value);
                value.setRawInputType(numeric
                        ? android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                            | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
                        : android.text.InputType.TYPE_CLASS_TEXT
                            | (multiline ? android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
                value.setImeOptions((multiline ? EditorInfo.IME_ACTION_NONE : EditorInfo.IME_ACTION_DONE)
                        | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
                int max = named ? node.kind.isVariable() || node.kind.isMedia() || node.kind.isTable() || node.kind.isNamedPhysics() || node.kind.isAnimation() ? NodeGraph.MAX_VARIABLE_NAME_LENGTH
                        : NodeGraph.MAX_REFERENCE_LENGTH : NodeGraph.MAX_TEXT_LENGTH;
                value.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
                value.setContentDescription(labels[i]);
                value.setText(original[i]);
                value.setMinHeight(dp(compactMedia ? 40 : 48));
                if (multiline) {
                    value.setMinLines(2);
                    value.setMaxLines(3);
                }
                if (chooseAsset) {
                    cell.addView(assetPathRow(dialog, value, node.kind), new LinearLayout.LayoutParams(-1, -2));
                } else if (chooseResource) {
                    java.util.Collection<String> names = existingNames(current, node, node.kind);
                    if (chooseReferenceInput && "sheet".equals(node.kind.inputAt(port).name))
                        names = existingNames(current, node, NodeGraph.Kind.IMAGE_DRAW);
                    cell.addView(resourceNameRow(dialog, value, names),
                            new LinearLayout.LayoutParams(-1, -2));
                } else cell.addView(value, new LinearLayout.LayoutParams(-1, -2));
                value.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                        boolean number = port < 0 ? draftKind[0].parameterType == NodeGraph.ValueType.NUMBER
                                : draftKind[0].inputAt(port).type == NodeGraph.ValueType.NUMBER;
                        draft[index] = number ? text.toString().replace(',', '.') : text.toString();
                        validate.run();
                    }
                    @Override public void afterTextChanged(Editable text) {}
                });
            }
            // Keep logical operands and animation frame/FPS fields paired, even for a custom sequence.
            row = pairable && !pair && i + 1 < count
                    && (types[i + 1] == NodeGraph.ValueType.NUMBER || pairedLogic
                        || (animationCreator && ports[i + 1] == 3))
                    ? row : null;
        }
        if (animationCreator && assetPreview != null) {
            final int frameIndex = (separate ? 1 : 0) + 3;
            if (fields[frameIndex] != null) assetPreview.setFrameSelectionListener(selection -> {
                if (graph != current || !current.nodes().contains(node) || node.kind != originalKind) return;
                NodeGraph.Kind next = selection == null ? NodeGraph.Kind.ANIMATION_CREATE
                        : NodeGraph.Kind.ANIMATION_CREATE_SEQUENCE;
                if (!current.canChangeVariant(node, next)) return;
                String value;
                if (selection == null) {
                    int[] previous = NodeGraph.frameSequence(draft[frameIndex]);
                    value = Integer.toString(previous == null ? 4 : previous.length);
                } else {
                    value = NodeGraph.validatedParameter(next, 3, selection);
                    if (value == null) {
                        CodeLoveNotice.show(activity, R.string.cl_node_invalid_parameter);
                        return;
                    }
                }
                draftKind[0] = next;
                boolean selected = next == NodeGraph.Kind.ANIMATION_CREATE_SEQUENCE;
                int labelId = selected ? R.string.cl_node_animation_sequence : R.string.cl_node_animation_frames;
                labels[frameIndex] = activity.getString(labelId);
                fieldLabels[frameIndex].setText(labelId);
                EditText field = fields[frameIndex];
                field.setContentDescription(labels[frameIndex]);
                field.setRawInputType(selected ? android.text.InputType.TYPE_CLASS_TEXT
                        : android.text.InputType.TYPE_CLASS_NUMBER);
                field.setText(value);
                validate.run();
            });
        }
        if (resultPanel != null) {
            LinearLayout.LayoutParams resultParams = new LinearLayout.LayoutParams(-1, -2);
            resultParams.setMargins(dp(4), dp(6), dp(4), dp(4));
            panel.addView(resultPanel, resultParams);
        }
        panel.addView(error);
        cancel.setOnClickListener(v -> dialog.dismiss());
        apply.setOnClickListener(v -> {
            if (graph != current || !current.nodes().contains(node) || node.kind != originalKind
                    || !node.text().equals(originalText)) {
                dialog.dismiss();
                CodeLoveNotice.show(activity, R.string.cl_node_invalid_parameter);
                return;
            }
            for (int i = 0; i < count; i++) {
                int port = ports[i];
                if (port >= 0 && (node.dataSource(port) != sources[i]
                        || !node.inputText(port).equals(original[i]))) {
                    dialog.dismiss();
                    CodeLoveNotice.show(activity, R.string.cl_node_invalid_parameter);
                    return;
                }
            }
            String[] inputs = new String[node.kind.inputCount()];
            System.arraycopy(draft, separate ? 1 : 0, inputs, 0, inputs.length);
            boolean applied = draftKind[0] == originalKind
                    ? current.setParameters(node, separate ? draft[0] : null, inputs)
                    : current.setVariantParameters(node, draftKind[0], separate ? draft[0] : null, inputs);
            if (!applied) {
                validate.run();
                return;
            }
            if (reference != null) reference.save();
            dialog.dismiss();
            refreshContent();
        });
        validate.run();
        openAdaptiveParameters(dialog, panel, heading, cells, fields,
                graphicPreview != null ? graphicPreview : physicsPreview != null ? physicsPreview : assetPreview);
    }

    /** Resolve only unconnected literal inputs; a preview never executes a graph. */
    private void updateAssetPreview(NodeAssetPreview preview, NodeGraph current, NodeGraph.Kind kind,
            String[] draft, NodeGraph.Node[] sources, int offset) {
        String relative = null;
        int w = 0, h = 0, count = 0;
        int[] sequence = null;
        double fps = 0;
        if (kind.isMediaLoad()) {
            if (sources[offset] == null)
                relative = NodeGraph.validatedParameter(kind, 0, draft[offset]);
        } else {
            boolean known = true;
            for (int i = 0; i < kind.inputCount(); i++) {
                if (sources[offset + i] != null
                        || NodeGraph.validatedParameter(kind, i, draft[offset + i]) == null) known = false;
            }
            if (known) {
                NodeGraph.Node load = null;
                for (NodeGraph.Node candidate : current.nodes()) {
                    if (candidate.kind != NodeGraph.Kind.IMAGE_LOAD || !candidate.text().equals(draft[offset]))
                        continue;
                    if (load != null) { load = null; break; } // Ambiguous runtime name.
                    load = candidate;
                }
                if (load != null && load.dataSource(0) == null) {
                    relative = NodeGraph.validatedParameter(load.kind, 0, load.inputText(0));
                    w = (int) Double.parseDouble(draft[offset + 1]);
                    h = (int) Double.parseDouble(draft[offset + 2]);
                    if (kind == NodeGraph.Kind.ANIMATION_CREATE_SEQUENCE) {
                        sequence = NodeGraph.frameSequence(draft[offset + 3]);
                        count = sequence == null ? 0 : sequence.length;
                    } else count = (int) Double.parseDouble(draft[offset + 3]);
                    fps = Double.parseDouble(draft[offset + 4]);
                }
            }
        }
        preview.setRequest(relative, w, h, count, fps, sequence, kind == NodeGraph.Kind.ANIMATION_CREATE_SEQUENCE);
    }

    private static boolean hasPhysicsParameterPreview(NodeGraph.Kind kind) {
        return kind == NodeGraph.Kind.PHYSICS_WORLD || kind == NodeGraph.Kind.PHYSICS_BODY
                || kind == NodeGraph.Kind.PHYSICS_VELOCITY || kind == NodeGraph.Kind.PHYSICS_IMPULSE;
    }

    /** Diagram of literal parameters only; does not simulate the game or read runtime bodies. */
    private final class PhysicsParameterPreview extends View {
        private final NodeGraph.Kind kind;
        private final NodeGraph.Node[] sources;
        private final int offset;
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String[] values;

        PhysicsParameterPreview(NodeGraph.Kind kind, NodeGraph.Node[] sources, int offset) {
            super(activity);
            this.kind = kind;
            this.sources = sources;
            this.offset = offset;
        }

        void setValues(String[] draft) {
            values = draft.clone();
            invalidate();
        }

        private double number(int input) {
            int index = offset + input;
            if (values == null || sources[index] != null) return Double.NaN;
            try {
                double value = Double.parseDouble(values[index]);
                return Double.isFinite(value) ? value : Double.NaN;
            } catch (NumberFormatException e) {
                return Double.NaN;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth(), height = getHeight();
            if (width <= 0 || height <= 0) return;
            float cx = width / 2, cy = height / 2;
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(dp(1));
            brush.setColor(Workspace.COLOR_BORDER);
            canvas.drawLine(dp(8), cy, width - dp(8), cy, brush);
            canvas.drawLine(cx, dp(8), cx, height - dp(8), brush);
            boolean body = kind == NodeGraph.Kind.PHYSICS_BODY;
            double a = number(body ? 2 : 0), b = number(body ? 3 : 1);
            if (!Double.isFinite(a) || !Double.isFinite(b) || (body && (a <= 0 || b <= 0))) {
                brush.setStyle(Paint.Style.FILL);
                brush.setColor(Workspace.COLOR_MUTED);
                brush.setTextSize(dp(11));
                brush.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(activity.getString(R.string.cl_node_graphic_unavailable), cx, cy - dp(10), brush);
                return;
            }
            brush.setColor(Workspace.COLOR_FOLDER);
            brush.setStrokeWidth(dp(2));
            if (body) {
                // Fit the collision rectangle without distorting its proportions.
                double largest = Math.max(a, b);
                float extent = Math.max(1, Math.min(width, height) / 2 - dp(14));
                float halfW = (float) (extent * (a / largest));
                float halfH = (float) (extent * (b / largest));
                boolean known = sources[offset + 4] == null && values != null;
                boolean moving = known && "true".equals(values[offset + 4]);
                brush.setColor(!known || moving ? Workspace.COLOR_FOLDER : Workspace.COLOR_MUTED);
                canvas.drawRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH, brush);
            } else {
                double largest = Math.max(Math.abs(a), Math.abs(b));
                if (largest > 0) {
                    double nx = a / largest, ny = b / largest;
                    double norm = Math.hypot(nx, ny);
                    float radius = Math.max(1, Math.min(width, height) / 2 - dp(12));
                    float dx = (float) (nx / norm * radius);
                    float dy = (float) (ny / norm * radius);
                    float ex = cx + dx, ey = cy + dy;
                    canvas.drawLine(cx, cy, ex, ey, brush);
                    float angle = (float) Math.atan2(dy, dx), head = dp(9);
                    canvas.drawLine(ex, ey, ex - head * (float)Math.cos(angle - 0.45),
                            ey - head * (float)Math.sin(angle - 0.45), brush);
                    canvas.drawLine(ex, ey, ex - head * (float)Math.cos(angle + 0.45),
                            ey - head * (float)Math.sin(angle + 0.45), brush);
                }
            }
            brush.setStyle(Paint.Style.FILL);
            canvas.drawCircle(cx, cy, dp(3), brush);
            brush.setTextSize(dp(11));
            brush.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(body ? values[offset + 2] + " × " + values[offset + 3]
                    : "X: " + values[offset] + "  Y: " + values[offset + 1], cx, height - dp(4), brush);
        }
    }

    /** Preserve native RadioGroup semantics while drawing CodeLove's own compact indicator. */
    private android.graphics.drawable.Drawable booleanRadioIndicator() {
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_checked}, radioCircle(true));
        states.addState(new int[0], radioCircle(false));
        return states;
    }

    private android.graphics.drawable.Drawable radioCircle(boolean checked) {
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setSize(dp(20), dp(20));
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(Math.max(1, dp(1.5f)), checked ? Workspace.COLOR_FOLDER : Workspace.COLOR_MUTED);
        android.graphics.drawable.Drawable indicator = ring;
        if (checked) {
            GradientDrawable dot = new GradientDrawable();
            dot.setShape(GradientDrawable.OVAL);
            dot.setColor(Workspace.COLOR_FOLDER);
            android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                    new android.graphics.drawable.Drawable[]{ring, dot});
            layers.setLayerInset(1, dp(5), dp(5), dp(5), dp(5));
            indicator = layers;
        }
        // Extra trailing space separates the circle from the label without a surrounding box.
        return new android.graphics.drawable.InsetDrawable(indicator, dp(3), dp(2), dp(9), dp(2));
    }

    /** Connected inputs are informational, not text fields. */
    private LinearLayout connectedParameter(String name, int textSize, boolean compact) {
        LinearLayout info = new LinearLayout(activity);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setMinimumHeight(dp(48));
        info.setPadding(dp(compact ? 2 : 6), dp(4), dp(compact ? 2 : 6), dp(4));
        WorkspaceIconView link = new WorkspaceIconView(activity, WorkspaceIconView.NODE_LINK,
                Workspace.COLOR_FOLDER);
        link.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(16), dp(16));
        iconParams.rightMargin = dp(6);
        info.addView(link, iconParams);
        TextView text = catalogText(activity.getString(R.string.cl_node_parameter_connected, name),
                textSize, Workspace.COLOR_MUTED);
        text.setMaxLines(2);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        return info;
    }

    private void applyParameterSelectionAppearance(EditText field) {
        field.setHighlightColor(Workspace.accent().selection(Workspace.isLightTheme()));
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.graphics.drawable.Drawable cursor = field.getTextCursorDrawable();
            if (cursor != null) {
                cursor = cursor.mutate();
                cursor.setTint(Workspace.COLOR_FOLDER);
                field.setTextCursorDrawable(cursor);
            }
            android.graphics.drawable.Drawable left = field.getTextSelectHandleLeft();
            if (left != null) {
                left = left.mutate();
                left.setTint(Workspace.COLOR_FOLDER);
                field.setTextSelectHandleLeft(left);
            }
            android.graphics.drawable.Drawable right = field.getTextSelectHandleRight();
            if (right != null) {
                right = right.mutate();
                right.setTint(Workspace.COLOR_FOLDER);
                field.setTextSelectHandleRight(right);
            }
            android.graphics.drawable.Drawable center = field.getTextSelectHandle();
            if (center != null) {
                center = center.mutate();
                center.setTint(Workspace.COLOR_FOLDER);
                field.setTextSelectHandle(center);
            }
        }
    }

    /** Tap to type; horizontal motion adjusts a detached numeric draft without opening the IME. */
    private final class ScrubNumberField extends EditText {
        private final Paint arrows = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int slop = android.view.ViewConfiguration.get(activity).getScaledTouchSlop();
        private boolean scrubEnabled = true, tracking, dragging;
        private float downX, downY;
        private String initial;

        ScrubNumberField() { super(activity); }

        void setScrubEnabled(boolean enabled) {
            scrubEnabled = enabled;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!scrubEnabled) return;
            arrows.setColor(Workspace.COLOR_FOLDER);
            arrows.setStyle(Paint.Style.STROKE);
            arrows.setStrokeCap(Paint.Cap.ROUND);
            arrows.setStrokeWidth(dp(1.5f));
            float y = getHeight() / 2f + getScrollY();
            float left = getScrollX() + dp(12);
            float right = getScrollX() + getWidth() - dp(12);
            float d = dp(3);
            canvas.drawLine(left + d, y - d, left, y, arrows);
            canvas.drawLine(left, y, left + d, y + d, arrows);
            canvas.drawLine(right - d, y - d, right, y, arrows);
            canvas.drawLine(right, y, right - d, y + d, arrows);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (!scrubEnabled && !tracking) return super.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    tracking = true;
                    dragging = false;
                    initial = getText().toString();
                    downX = event.getRawX();
                    downY = event.getRawY();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (!tracking) return true;
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                        dragging = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (dragging) {
                        long delta = Math.round(dx / getResources().getDisplayMetrics().density);
                        String adjusted = NodeGraph.scrubNumber(initial, delta);
                        if (adjusted != null && !adjusted.contentEquals(getText())) setText(adjusted);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    boolean tap = tracking && !dragging
                            && Math.abs(event.getRawX() - downX) <= slop
                            && Math.abs(event.getRawY() - downY) <= slop;
                    tracking = dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    if (tap) {
                        performClick();
                        requestFocus();
                        setSelection(length());
                        android.view.inputmethod.InputMethodManager ime =
                                (android.view.inputmethod.InputMethodManager) activity.getSystemService(
                                        android.content.Context.INPUT_METHOD_SERVICE);
                        if (ime != null) ime.showSoftInput(this, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    if (tracking && dragging && !initial.contentEquals(getText())) setText(initial);
                    tracking = dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default: return true;
            }
        }
    }

    /** Local display preferences scoped to the SAF project; never written to game files. */
    private final class PreviewReferenceDraft {
        private static final int HORIZONTAL = 0, VERTICAL = 1;
        private final android.content.SharedPreferences preferences = activity.getSharedPreferences(
                "node_preview_reference", android.content.Context.MODE_PRIVATE);
        private final String key = graphStorage.recoveryProject() + ":";
        private final int deviceShort, deviceLong, originalMode;
        private int mode;
        private final LinearLayout choices = new LinearLayout(activity);
        private final TextView[] options = new TextView[2];
        private Runnable changed;

        PreviewReferenceDraft() {
            android.util.DisplayMetrics metrics = new android.util.DisplayMetrics();
            activity.getWindowManager().getDefaultDisplay().getRealMetrics(metrics);
            // Estimate logical display dimensions; the game may use a different window or DPI policy.
            float density = metrics.density > 0 ? metrics.density : 1;
            int w = Math.max(1, Math.min(NodeGraph.GraphicViewport.MAX_DIMENSION,
                    Math.round(metrics.widthPixels / density)));
            int h = Math.max(1, Math.min(NodeGraph.GraphicViewport.MAX_DIMENSION,
                    Math.round(metrics.heightPixels / density)));
            deviceShort = Math.min(w, h);
            deviceLong = Math.max(w, h);
            // Previously saved custom mode is no longer offered.
            mode = preferences.getInt(key + "mode", HORIZONTAL) == VERTICAL ? VERTICAL : HORIZONTAL;
            originalMode = mode;
            choices.setOrientation(LinearLayout.HORIZONTAL);
            choices.setPadding(dp(2), dp(2), dp(2), dp(2));
            choices.setBackground(surface(Workspace.COLOR_PANEL, 8));
            int[] labels = {R.string.cl_node_reference_horizontal, R.string.cl_node_reference_vertical};
            for (int i = 0; i < options.length; i++) {
                final int option = i;
                TextView item = control();
                options[i] = item;
                item.setText(labels[i]);
                item.setTextSize(12);
                item.setSingleLine(true);
                item.setEllipsize(android.text.TextUtils.TruncateAt.END);
                item.setPadding(dp(4), 0, dp(4), 0);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(44), 1f);
                if (i != 0) p.leftMargin = dp(2);
                choices.addView(item, p);
                item.setOnClickListener(view -> {
                    if (mode == option) return;
                    mode = option;
                    update();
                });
            }
            update();
        }

        boolean isChanged() { return mode != originalMode; }
        int width() { return mode == HORIZONTAL ? deviceLong : deviceShort; }
        int height() { return mode == HORIZONTAL ? deviceShort : deviceLong; }
        private void update() {
            for (int i = 0; i < options.length; i++) {
                boolean selected = i == mode;
                options[i].setSelected(selected);
                options[i].setTextColor(selected ? Workspace.COLOR_FOLDER : Workspace.COLOR_TEXT);
                if (selected) {
                    GradientDrawable background = surface(Workspace.COLOR_FIELD, 7);
                    background.setStroke(Math.max(1, dp(1)), Workspace.COLOR_FOLDER);
                    options[i].setBackground(background);
                } else options[i].setBackgroundColor(Color.TRANSPARENT);
            }
            if (changed != null) changed.run();
        }
        void save() {
            preferences.edit().putInt(key + "mode", mode)
                    .remove(key + "width").remove(key + "height").apply();
        }
    }

    /** Local, automatically fitted shape sample; not a simulation of the game canvas. */
    private final class GraphicParameterPreview extends View {
        private final NodeGraph.Kind kind;
        private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.DashPathEffect guides =
                new android.graphics.DashPathEffect(new float[]{dp(3), dp(3)}, 0);
        private String[] values;
        private NodeGraph.GraphicViewport viewport;
        private NodeGraph.GraphicViewport.Visibility visibility;
        private int referenceWidth = NodeGraph.GraphicViewport.WIDTH;
        private int referenceHeight = NodeGraph.GraphicViewport.HEIGHT;
        private double viewHeight() { return (double) referenceHeight / referenceWidth; }
        void setReference(int width, int height) {
            referenceWidth = width;
            referenceHeight = height;
        }

        GraphicParameterPreview(NodeGraph.Node node) {
            super(activity);
            kind = node.kind;
            // Coordinate values and visibility are also available as accessible text.
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setValues(String[] values) {
            this.values = values;
            viewport = values == null ? null : new NodeGraph.GraphicViewport(kind, values, referenceWidth, referenceHeight);
            visibility = viewport == null ? NodeGraph.GraphicViewport.Visibility.UNAVAILABLE
                    : viewport.visibility();
            invalidate();
        }

        int statusResource() {
            switch (visibility) {
                case INSIDE:
                    return kind == NodeGraph.Kind.GRAPHICS_PRINT
                            ? R.string.cl_node_graphic_anchor_inside : R.string.cl_node_graphic_inside;
                case OUTSIDE:
                    return kind == NodeGraph.Kind.GRAPHICS_PRINT
                            ? R.string.cl_node_graphic_anchor_outside : R.string.cl_node_graphic_outside;
                case PARTIAL: return R.string.cl_node_graphic_partial;
                default: return R.string.cl_node_graphic_unavailable;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float margin = dp(4), topInset = dp(15), bottomInset = dp(14);
            float width = getWidth() - 2 * margin, height = getHeight() - topInset - bottomInset;
            if (width <= 0 || height <= 0) return;
            // Fit the selected reference screen into the view, never fit to the shape.
            float scale = Math.min(width, height / (float) viewHeight());
            float screenHeight = scale * (float) viewHeight();
            float left = margin + (width - scale) / 2, top = topInset + (height - screenHeight) / 2;
            float right = left + scale, bottom = top + screenHeight;
            brush.setStyle(Paint.Style.FILL);
            brush.setColor(Workspace.COLOR_OUTER);
            canvas.drawRect(left, top, right, bottom, brush);
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(dp(1));
            brush.setColor(Workspace.COLOR_BORDER);
            // Bound grid density for large reference sizes.
            int step = Math.max(100, ((Math.max(referenceWidth, referenceHeight) + 1199) / 1200) * 100);
            for (int grid = step; grid < referenceWidth; grid += step) {
                float x = left + scale * grid / referenceWidth;
                canvas.drawLine(x, top, x, bottom, brush);
            }
            for (int grid = step; grid < referenceHeight; grid += step) {
                float y = top + scale * grid / referenceWidth;
                canvas.drawLine(left, y, right, y, brush);
            }

            canvas.save();
            canvas.clipRect(left, top, right, bottom);
            if (viewport != null && visibility != NodeGraph.GraphicViewport.Visibility.UNAVAILABLE) {
                drawShape(canvas, left, top, right, scale);
            }
            canvas.restore();

            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(dp(1));
            brush.setColor(Workspace.COLOR_MUTED);
            canvas.drawRect(left, top, right, bottom, brush);
            brush.setStyle(Paint.Style.FILL);
            brush.setTextSize(dp(9));
            // One label per corner row; narrow portrait references must not overlap axis labels.
            brush.setTextAlign(Paint.Align.LEFT);
            canvas.drawText("0,0", Math.min(left, getWidth() - margin - brush.measureText("0,0")),
                    top - dp(3), brush);
            String end = referenceWidth + "," + referenceHeight;
            float endLeft = Math.max(margin, right - brush.measureText(end));
            canvas.drawText(end, endLeft, bottom + dp(10), brush);
        }

        private void drawShape(Canvas canvas, float left, float top, float right, float scale) {
            boolean anchorVisible = viewport.x >= 0 && viewport.x < 1
                    && viewport.y >= 0 && viewport.y < viewHeight();
            boolean text = kind == NodeGraph.Kind.GRAPHICS_PRINT;
            if (visibility == NodeGraph.GraphicViewport.Visibility.OUTSIDE && !text) return;
            // A negative text anchor can still leave illustrative text visible inside the clip.
            if (text && (viewport.x >= 1 || viewport.y >= viewHeight()
                    || viewport.x < -4 || viewport.y < -4)) return;
            // An offscreen rectangle anchor is not needed; its bounds are clipped below.
            boolean useAnchor = anchorVisible || kind != NodeGraph.Kind.GRAPHICS_RECTANGLE;
            float x = useAnchor ? left + (float) (viewport.x * scale) : left;
            float y = useAnchor ? top + (float) (viewport.y * scale) : top;
            if (anchorVisible) {
                brush.setStyle(Paint.Style.STROKE);
                brush.setStrokeWidth(dp(1));
                brush.setColor(Workspace.COLOR_FOLDER);
                brush.setPathEffect(guides);
                canvas.drawLine(left, y, x, y, brush);
                canvas.drawLine(x, top, x, y, brush);
                brush.setPathEffect(null);
            }
            brush.setStyle(Paint.Style.FILL);
            brush.setColor(Workspace.COLOR_FOLDER);
            if (kind == NodeGraph.Kind.GRAPHICS_RECTANGLE) {
                // Clip normalized rectangle bounds before converting to float, including huge dimensions.
                float x1 = left + (float) (Math.max(0, Math.min(1, viewport.minX)) * scale);
                float y1 = top + (float) (Math.max(0, Math.min(viewHeight(), viewport.minY)) * scale);
                float x2 = left + (float) (Math.max(0, Math.min(1, viewport.maxX)) * scale);
                float y2 = top + (float) (Math.max(0, Math.min(viewHeight(), viewport.maxY)) * scale);
                canvas.drawRect(x1, y1, x2, y2, brush);
            } else if (kind == NodeGraph.Kind.GRAPHICS_CIRCLE) {
                canvas.drawCircle(x, y, (float) (viewport.radius * scale), brush);
            } else if (kind == NodeGraph.Kind.GRAPHICS_LINE) {
                float ex = left + (float) (viewport.endX * scale), ey = top + (float) (viewport.endY * scale);
                brush.setStrokeWidth(dp(2));
                canvas.drawLine(x, y, ex, ey, brush);
                canvas.drawCircle(ex, ey, dp(2), brush);
            } else {
                // The text anchor is exact, but Android's sample font is not the LÖVE runtime font.
                brush.setTextSize(dp(11));
                android.text.StaticLayout layout = android.text.StaticLayout.Builder
                        .obtain(values[0], 0, values[0].length(), new android.text.TextPaint(brush),
                                Math.max(1, (int) (right - left)))
                        .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
                        .setMaxLines(3).setEllipsize(android.text.TextUtils.TruncateAt.END).build();
                canvas.save();
                canvas.translate(x, y);
                layout.draw(canvas);
                canvas.restore();
            }
            if (anchorVisible) {
                brush.setColor(Workspace.COLOR_TEXT);
                canvas.drawCircle(x, y, dp(2), brush);
            }
        }
    }

    /** Edit a detached RGBA draft. Only Apply changes the graph. */
    private void showColorParameters(NodeGraph current, NodeGraph.Node node) {
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity, nodeTitle(node.kind),
                android.R.string.cancel, WorkspaceIconView.CHECK, R.string.cl_node_apply_parameter, false);
        String[] original = new String[4];
        NodeGraph.Node[] sources = new NodeGraph.Node[4];
        for (int i = 0; i < 4; i++) {
            original[i] = node.inputText(i);
            sources[i] = node.dataSource(i);
        }
        String[] draft = original.clone();
        LinearLayout[] rows = new LinearLayout[4];
        EditText[] fields = new EditText[4];
        LinearLayout sample = new LinearLayout(activity);
        sample.setGravity(Gravity.CENTER_VERTICAL);
        TextView previewLabel = catalogText("", 13, Workspace.COLOR_MUTED);
        sample.addView(previewLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        View swatch = new View(activity) {
            private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas) {
                drawColorSwatch(canvas, brush, dp(1), dp(1),
                        getWidth() - dp(1), getHeight() - dp(1), node.previewColor(draft));
            }
        };
        swatch.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        sample.addView(swatch, new LinearLayout.LayoutParams(dp(90), dp(32)));
        panel.addView(sample, new LinearLayout.LayoutParams(-1, -2));

        TextView error = catalogText("", 12, Workspace.COLOR_DANGER);
        error.setPadding(0, dp(4), 0, dp(4));
        error.setVisibility(View.GONE);
        FrameLayout apply = heading.primary;
        FrameLayout cancel = heading.close;
        Runnable updatePreview = () -> {
            boolean valid = true;
            boolean editable = false;
            for (int i = 0; i < 4; i++) {
                if (sources[i] != null) continue;
                editable = true;
                if (!NodeGraph.validColorEdit(original[i], draft[i])) valid = false;
            }
            previewLabel.setText(!valid ? R.string.cl_node_color_range
                    : node.previewColor(draft) == null ? R.string.cl_node_color_dynamic
                    : R.string.cl_node_color_preview);
            error.setText(R.string.cl_node_color_range);
            error.setVisibility(valid ? View.GONE : View.VISIBLE);
            heading.primary.setEnabled(editable && valid);
            swatch.invalidate();
        };

        for (int i = 0; i < 4; i++) {
            final int port = i;
            NodeGraph.Node source = sources[i];
            String channel = inputLabel(node, i);
            LinearLayout row = new LinearLayout(activity);
            rows[i] = row;
            row.setGravity(Gravity.CENTER_VERTICAL);
            int tint = i == 0 ? 0xffd86b6b : i == 1 ? 0xff52aa7b
                    : i == 2 ? 0xff6699e8 : Workspace.COLOR_MUTED;
            TextView label = catalogText(channel, 14, Workspace.COLOR_TEXT);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(label, new LinearLayout.LayoutParams(dp(26), -2));
            SeekBar slider = new SeekBar(activity);
            slider.setMax(100);
            styleColorSlider(slider, tint);
            slider.setContentDescription(channel);
            row.addView(slider, new LinearLayout.LayoutParams(0, dp(48), 1f));
            if (source != null) {
                boolean literal = source.kind == NodeGraph.Kind.NUMBER;
                String name = literal ? source.text()
                        : source.kind.hasNamedParameter() ? source.text() : nodeTitle(source.kind);
                LinearLayout connected = connectedParameter(name, 12, true);
                row.addView(connected, new LinearLayout.LayoutParams(dp(132), -2));
                slider.setEnabled(false);
                slider.setAlpha(0.45f);
                slider.setContentDescription(channel + " — "
                        + activity.getString(R.string.cl_node_parameter_connected, name));
                if (literal) slider.setProgress(colorProgress(source.text()));
                else slider.setThumb(null);
            } else {
                EditText value = new EditText(activity);
                fields[i] = value;
                value.setSingleLine(true);
                value.setTextSize(14);
                value.setTextColor(Workspace.COLOR_TEXT);
                value.setGravity(Gravity.CENTER);
                value.setPadding(dp(6), 0, dp(6), 0);
                value.setBackground(surface(Workspace.COLOR_FIELD, 8));
                applyParameterSelectionAppearance(value);
                // Keep existing decimal/exponent literals intact while requesting a numeric keyboard.
                value.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER
                        | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                        | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
                value.setImeOptions(EditorInfo.IME_ACTION_DONE
                        | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
                value.setFilters(new android.text.InputFilter[]{
                        new android.text.InputFilter.LengthFilter(NodeGraph.MAX_TEXT_LENGTH)});
                value.setContentDescription(channel);
                value.setText(original[i]);
                row.addView(value, new LinearLayout.LayoutParams(dp(80), dp(48)));
                slider.setProgress(colorProgress(original[i]));
                value.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                        draft[port] = s.toString().trim().replace(',', '.');
                        if (NodeGraph.validColorEdit(original[port], draft[port]))
                            slider.setProgress(colorProgress(draft[port]));
                        updatePreview.run();
                    }
                    @Override public void afterTextChanged(Editable s) {}
                });
                slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                        if (fromUser) value.setText(String.format(Locale.ROOT, "%.2f", progress / 100.0));
                    }
                    @Override public void onStartTrackingTouch(SeekBar bar) {}
                    @Override public void onStopTrackingTouch(SeekBar bar) {}
                });
            }
            panel.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        panel.addView(error);
        cancel.setOnClickListener(v -> dialog.dismiss());
        apply.setOnClickListener(v -> {
            if (graph != current || !current.nodes().contains(node)) {
                dialog.dismiss();
                return;
            }
            for (int i = 0; i < 4; i++) {
                if (node.dataSource(i) != sources[i] || !node.inputText(i).equals(original[i])) {
                    dialog.dismiss();
                    CodeLoveNotice.show(activity, R.string.cl_node_invalid_parameter);
                    return;
                }
            }
            if (!current.setColorInputs(node, draft)) {
                updatePreview.run();
                return;
            }
            dialog.dismiss();
            refreshContent();
        });
        updatePreview.run();
        openAdaptiveParameters(dialog, panel, heading, rows, fields, null);
    }

    private void openAdaptiveParameters(Dialog dialog, LinearLayout panel, CodeLoveDialogHeader heading,
                                        View[] rows, EditText[] fields, View graphicPreview) {
        LinearLayout shell = new LinearLayout(activity);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackground(surface(Workspace.COLOR_PANEL, 16));
        shell.setClipToOutline(true);
        shell.setFocusableInTouchMode(true);
        // Keep actions outside the scrolling form, even with the keyboard visible.
        heading.setPadding(dp(12), dp(4), dp(8), dp(4));
        shell.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        // The shell owns the dialog surface; the inner form has no second border.
        panel.setBackground(null);
        panel.setClipToOutline(false);
        panel.setPadding(dp(12), dp(2), dp(12), dp(10));

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.HORIZONTAL);
        ScrollView scroll = new ScrollView(activity);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.setFocusableInTouchMode(true);
        if (graphicPreview == null) {
            shell.addView(body, new LinearLayout.LayoutParams(-1, -2, 1f));
            scroll.addView(panel, new ScrollView.LayoutParams(-1, -2));
            body.addView(scroll, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            // Scroll only when needed on unusually short displays. Both columns
            // share the same compact layout, with the fixed header outside it.
            body.setGravity(Gravity.CENTER_VERTICAL);
            body.addView(panel, new LinearLayout.LayoutParams(0, -2, 1f));
            scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
            shell.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1f));
        }
        if (graphicPreview != null) {
            LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(0, -2, 0.9f);
            previewParams.setMargins(0, dp(4), dp(12), dp(8));
            body.addView(graphicPreview, previewParams);
        }
        Runnable finishEditing = () -> {
            android.view.inputmethod.InputMethodManager ime =
                    (android.view.inputmethod.InputMethodManager) activity.getSystemService(
                            android.content.Context.INPUT_METHOD_SERVICE);
            if (ime != null && shell.getWindowToken() != null)
                ime.hideSoftInputFromWindow(shell.getWindowToken(), 0);
            // Remove focus only after the IME hide request; drafts remain untouched.
            shell.requestFocus();
        };

        // As in the workspace, use IME insets on current Android and the visible
        // window frame on older versions. Keep the same views and detached draft.
        android.graphics.Rect visible = new android.graphics.Rect();
        activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
        final int closedBottom = visible.bottom;
        final Runnable[] sync = new Runnable[1];
        final android.view.ViewTreeObserver.OnGlobalLayoutListener layout = () -> {
            if (sync[0] != null) sync[0].run();
        };
        openNodeDialog(dialog, shell, graphicPreview == null ? 460 : 720,
                WindowManager.LayoutParams.WRAP_CONTENT, () -> {
            if (dialog.getWindow() != null) {
                View decor = dialog.getWindow().getDecorView();
                if (decor.getViewTreeObserver().isAlive())
                    decor.getViewTreeObserver().removeOnGlobalLayoutListener(layout);
            }
            scroll.setOnApplyWindowInsetsListener(null);
            sync[0] = null;
        });
        Window window = dialog.getWindow();
        if (window == null) return;
        View decor = window.getDecorView();
        final int[] compactPort = {-1};
        sync[0] = () -> {
            if (!dialog.isShowing()) return;
            android.view.WindowInsets insets = decor.getRootWindowInsets();
            boolean keyboard;
            if (android.os.Build.VERSION.SDK_INT >= 30 && insets != null) {
                keyboard = insets.isVisible(android.view.WindowInsets.Type.ime());
            } else {
                decor.getWindowVisibleDisplayFrame(visible);
                keyboard = closedBottom - visible.bottom > dp(80);
            }
            // Keep the compact view until the keyboard is actually hidden, even
            // if the keyboard's Done action has moved focus away from the field.
            int active = keyboard ? compactPort[0] : -1;
            if (keyboard) {
                for (int i = 0; i < fields.length; i++) {
                    if (fields[i] != null && fields[i].hasFocus()) {
                        active = i;
                        break;
                    }
                }
            }
            if (compactPort[0] == active) return;
            compactPort[0] = active;
            boolean compact = active >= 0;
            // Reserve the reduced keyboard viewport for the focused field and fixed actions.
            if (graphicPreview != null) graphicPreview.setVisibility(compact ? View.GONE : View.VISIBLE);
            for (EditText field : fields) {
                if (field instanceof ScrubNumberField)
                    ((ScrubNumberField) field).setScrubEnabled(!compact);
            }
            for (int i = 0; i < rows.length; i++)
                rows[i].setVisibility(!compact || i == active ? View.VISIBLE : View.GONE);
            // Keep focus and draft values when switching the visible fields.
            scroll.post(() -> {
                if (dialog.isShowing()) scroll.scrollTo(0, 0);
            });
        };
        decor.getViewTreeObserver().addOnGlobalLayoutListener(layout);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            v.post(() -> { if (sync[0] != null) sync[0].run(); });
            return insets;
        });
        for (EditText field : fields) {
            if (field == null) continue;
            field.setOnFocusChangeListener((v, focused) ->
                    v.post(() -> { if (sync[0] != null) sync[0].run(); }));
            field.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId != EditorInfo.IME_ACTION_DONE) return false;
                finishEditing.run();
                return true;
            });
        }
        scroll.requestApplyInsets();
    }

    private void styleColorSlider(SeekBar slider, int tint) {
        GradientDrawable track = surface(Workspace.COLOR_BORDER, 5);
        GradientDrawable fill = surface(tint, 5);
        android.graphics.drawable.ClipDrawable progress =
                new android.graphics.drawable.ClipDrawable(fill, Gravity.LEFT,
                        android.graphics.drawable.ClipDrawable.HORIZONTAL);
        android.graphics.drawable.LayerDrawable layers =
                new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{track, progress});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        for (int i = 0; i < 2; i++) {
            layers.setLayerHeight(i, dp(8));
            layers.setLayerGravity(i, Gravity.FILL_HORIZONTAL | Gravity.CENTER_VERTICAL);
        }
        slider.setProgressDrawable(layers);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(tint);
        thumb.setSize(dp(20), dp(20));
        thumb.setStroke(dp(2), Workspace.COLOR_PANEL);
        slider.setThumb(thumb);
        slider.setThumbOffset(dp(10));
        slider.setPadding(dp(12), 0, dp(12), 0);
    }

    private static int colorProgress(String value) {
        return (int) Math.round(Math.max(0, Math.min(1, Double.parseDouble(value))) * 100);
    }

    private int parameterNameLabel(NodeGraph.Kind kind) {
        if (kind == NodeGraph.Kind.REQUIRE_MODULE) return R.string.cl_node_module_name;
        if (kind.isNamedPhysics()) return R.string.cl_node_physics_name;
        if (kind.isAnimation()) return R.string.cl_node_animation_name;
        if (kind.isTable()) return R.string.cl_node_table_name;
        if (kind.isMedia()) return R.string.cl_node_media_name;
        return kind.isExternal() ? R.string.cl_node_external_reference : R.string.cl_node_variable_name;
    }

    private void showPreview() {
        if (!canOpenNodeDialog()) return;
        NodeGraph.Preview result = graph.preview();
        if (result.tooLarge) {
            CodeLoveNotice.show(activity, R.string.cl_node_code_too_large);
            return;
        }
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity,
                activity.getString(R.string.cl_node_preview), R.string.cl_close,
                WorkspaceIconView.COPY, R.string.cl_node_copy_code, true);
        panel.addView(heading);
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
        CodeLoveDialogHeader.Action copy = heading.primary;
        copy.setEnabled(code != null);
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
        heading.close.setOnClickListener(v -> dialog.dismiss());
        openNodeDialog(dialog, panel, 520, 360, () -> { if (code != null) code.release(); });
        if (code != null) code.post(() -> {
            if (dialog.isShowing()) code.setEditorLanguage(new CodeLoveLuaLanguage());
        });
    }

    private void showOrganization() {
        if (!canOpenNodeDialog()) return;
        NodeGraph current = graph;
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity,
                activity.getString(R.string.cl_node_organize), android.R.string.cancel, -1, 0, false);
        heading.close.setOnClickListener(view -> dialog.dismiss());
        panel.addView(heading);
        int[] labels = {R.string.cl_node_add_group, R.string.cl_node_auto_arrange};
        int[] icons = {WorkspaceIconView.PLUS, WorkspaceIconView.NODE};
        for (int i = 0; i < labels.length; i++) {
            final int action = i;
            LinearLayout item = new LinearLayout(activity);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), 0, dp(12), 0);
            item.setBackground(surface(Workspace.COLOR_FIELD, 8));
            item.setFocusable(true);
            WorkspaceIconView icon = new WorkspaceIconView(activity, icons[i], Workspace.COLOR_FOLDER);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(20), dp(20));
            iconParams.rightMargin = dp(10);
            item.addView(icon, iconParams);
            TextView label = catalogText(activity.getString(labels[i]), 13, Workspace.COLOR_TEXT);
            item.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            item.setContentDescription(activity.getString(labels[i]));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(44));
            p.topMargin = dp(4);
            panel.addView(item, p);
            item.setOnClickListener(view -> {
                dialog.dismiss();
                post(() -> {
                    if (graph != current || !canOpenNodeDialog()) return;
                    if (action == 0) showGroupEditor(null);
                    else CodeLoveModal.confirm(activity, activity.getString(R.string.cl_node_auto_arrange),
                            activity.getString(R.string.cl_node_auto_arrange_detail),
                            activity.getString(R.string.cl_node_arrange_action), () -> {
                                if (graph != current) return;
                                if (!current.arrange(GridCanvas.W, grid::height)) {
                                    CodeLoveNotice.show(activity, R.string.cl_node_arrange_unavailable);
                                    return;
                                }
                                pending = null;
                                if (selected != null) grid.center(selected);
                                else if (!current.nodes().isEmpty()) grid.center(current.nodes().get(0));
                                refreshContent();
                            }, () -> {});
                });
            });
        }
        openNodeDialog(dialog, panel, 360, WindowManager.LayoutParams.WRAP_CONTENT, null);
    }

    private void showGroupEditor(NodeGraph.Annotation original) {
        if (!canOpenNodeDialog()) return;
        NodeGraph current = graph;
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        int title = original == null ? R.string.cl_node_add_group : R.string.cl_node_edit_group;
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity, activity.getString(title),
                android.R.string.cancel, WorkspaceIconView.CHECK, R.string.cl_node_apply_parameter, false);
        heading.close.setOnClickListener(view -> dialog.dismiss());
        View[] cells = new View[4];
        EditText[] fields = new EditText[3];
        EditText text = new EditText(activity);
        text.setTextSize(14);
        text.setTextColor(Workspace.COLOR_TEXT);
        text.setHintTextColor(Workspace.COLOR_MUTED);
        text.setHint(R.string.cl_node_group_name);
        text.setSingleLine(true);
        text.setImeOptions(EditorInfo.IME_ACTION_DONE
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        text.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        text.setPadding(dp(10), dp(6), dp(10), dp(6));
        text.setBackground(surface(Workspace.COLOR_FIELD, 8));
        applyParameterSelectionAppearance(text);
        text.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(NodeGraph.MAX_TEXT_LENGTH)});
        if (original != null) text.setText(original.text);
        cells[0] = fields[0] = text;
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, dp(48));
        nameParams.setMargins(dp(4), dp(4), dp(4), dp(4));
        panel.addView(text, nameParams);
        LinearLayout dimensions = new LinearLayout(activity);
        dimensions.setPadding(0, 0, 0, dp(4));
        EditText[] sizes = new EditText[2];
        for (int i = 0; i < 2; i++) {
            LinearLayout cell = new LinearLayout(activity);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setPadding(dp(4), dp(4), dp(4), dp(4));
            int label = i == 0 ? R.string.cl_node_graphics_width_input : R.string.cl_node_graphics_height_input;
            cell.addView(catalogText(activity.getString(label), 12, Workspace.COLOR_MUTED));
            EditText field = new EditText(activity);
            sizes[i] = field;
            fields[i + 1] = field;
            cells[i + 1] = cell;
            field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            field.setSingleLine(true);
            field.setImeOptions(EditorInfo.IME_ACTION_DONE
                    | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
            field.setTextSize(14);
            field.setTextColor(Workspace.COLOR_TEXT);
            field.setGravity(Gravity.CENTER);
            field.setBackground(surface(Workspace.COLOR_FIELD, 8));
            applyParameterSelectionAppearance(field);
            float initial = original != null ? (i == 0 ? original.width : original.height)
                    : i == 0 ? 420 : 320;
            field.setText(Integer.toString(Math.round(initial)));
            field.setContentDescription(activity.getString(label));
            cell.addView(field, new LinearLayout.LayoutParams(-1, dp(48)));
            dimensions.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        panel.addView(dimensions);
        cells[3] = catalogText(activity.getString(R.string.cl_node_group_hint), 12, Workspace.COLOR_MUTED);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.setMargins(dp(4), 0, dp(4), dp(4));
        panel.addView(cells[3], hintParams);
        TextView error = catalogText("", 12, Workspace.COLOR_DANGER);
        error.setVisibility(View.GONE);
        panel.addView(error);
        heading.primary.setOnClickListener(view -> {
            if (graph != current || (original != null && !current.annotations().contains(original))) {
                dialog.dismiss(); return;
            }
            float width, height;
            try {
                width = Integer.parseInt(sizes[0].getText().toString());
                height = Integer.parseInt(sizes[1].getText().toString());
            } catch (NumberFormatException invalid) {
                error.setText(R.string.cl_node_annotation_invalid);
                error.setVisibility(View.VISIBLE);
                return;
            }
            String value = text.getText().toString();
            if (original == null) {
                float x = selected != null ? selected.x - 20
                        : grid.worldX(grid.getWidth() / 2f) - width / 2f;
                float y = selected != null ? selected.y - 48
                        : grid.worldY(grid.getHeight() / 2f) - height / 2f;
                selectedAnnotation = current.addAnnotation(x, y, width, height, value);
                if (selectedAnnotation == null) {
                    error.setText(R.string.cl_node_annotation_invalid);
                    error.setVisibility(View.VISIBLE);
                    return;
                }
            } else if (!current.updateAnnotation(original, width, height, value)) {
                error.setText(R.string.cl_node_annotation_invalid);
                error.setVisibility(View.VISIBLE);
                return;
            }
            selected = pending = null;
            dialog.dismiss();
            refreshContent();
        });
        openAdaptiveParameters(dialog, panel, heading, cells, fields, null);
    }

    private void duplicateSelected() {
        if (graph == null || selected == null || selected.kind.isEvent()) return;
        NodeGraph.Node original = selected;
        float x = original.x + GridCanvas.W + 24f;
        float y = graph.freeNodeY(x, original.y + 24f, GridCanvas.W,
                grid.height(original), grid::height);
        if (Float.isNaN(y)) {
            CodeLoveNotice.show(activity, R.string.cl_node_placement_unavailable);
            return;
        }
        NodeGraph.Node copy = graph.duplicate(original, x, y);
        if (copy == null) CodeLoveNotice.show(activity, R.string.cl_node_add_unavailable);
        else {
            selected = copy;
            selectedAnnotation = null;
            pending = null;
            grid.center(copy);
        }
        refreshContent();
    }

    private void chooseConnectedInput(NodeGraph current, NodeGraph.Node source, int output,
            NodeGraph.Kind kind, float x, float y) {
        int first = current.newConnectionInput(source, output, kind);
        if (first == -2) return;
        if (first == -1) {
            addConnectedNode(current, source, output, kind, first, x, y);
            return;
        }
        java.util.ArrayList<Integer> ports = new java.util.ArrayList<>();
        for (int i = 0; i < kind.inputCount(); i++)
            if (kind.inputAt(i).type.accepts(source.kind.dataOutputType)) ports.add(i);
        if (ports.size() == 1) {
            addConnectedNode(current, source, output, kind, first, x, y);
            return;
        }
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        LinearLayout panel = dialogPanel();
        CodeLoveDialogHeader heading = new CodeLoveDialogHeader(activity,
                activity.getString(R.string.cl_node_choose_input), android.R.string.cancel, -1, 0, false);
        heading.close.setOnClickListener(v -> dialog.dismiss());
        panel.addView(heading);
        ScrollView scroll = new ScrollView(activity);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        NodeGraph.Node example = new NodeGraph.Node(kind, 0, 0);
        for (int port : ports) {
            TextView item = catalogText(inputLabel(example, port), 14, Workspace.COLOR_TEXT);
            item.setPadding(dp(12), 0, dp(12), 0);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setBackground(surface(Workspace.COLOR_FIELD, 8));
            item.setFocusable(true);
            item.setOnClickListener(v -> {
                dialog.dismiss();
                if (catalogDialog == dialog) catalogDialog = null;
                addConnectedNode(current, source, output, kind, port, x, y);
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(42));
            params.bottomMargin = dp(4);
            list.addView(item, params);
        }
        scroll.addView(list);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1f));
        openNodeDialog(dialog, panel, 340, WindowManager.LayoutParams.WRAP_CONTENT, null);
    }

    private void addConnectedNode(NodeGraph current, NodeGraph.Node source, int output,
            NodeGraph.Kind kind, int input, float x, float y) {
        if (graph != current || !canOpenNodeDialog()) return;
        float height = grid.height(kind);
        // Place the new node at the released cable, not over an existing card.
        float top = current.freeNodeY(x, y - GridCanvas.PORT_Y, GridCanvas.W, height, grid::height);
        if (Float.isNaN(top)) {
            CodeLoveNotice.show(activity, R.string.cl_node_placement_unavailable);
            return;
        }
        NodeGraph.Node node = current.addConnected(source, output, kind, input, x, top);
        if (node == null) CodeLoveNotice.show(activity, R.string.cl_node_invalid_connection);
        else {
            selected = node;
            selectedAnnotation = null;
            pending = null;
            grid.center(node);
        }
        refreshContent();
    }

    private void dismissInlineEditor() {
        if (inlineEditor != null) inlineEditor.dismiss();
        inlineEditor = null;
    }

    /** A small editor anchored over the tapped parameter; full Parameters stays available. */
    private void editInline(NodeGraph current, NodeGraph.Node node, int port, float px, float py) {
        if (graph != current || !canOpenNodeDialog() || !current.nodes().contains(node)) return;
        final NodeGraph.Kind kind = node.kind;
        if (port < -1 || port >= kind.inputCount() || (port < 0 && kind.parameterType == null)
                || (port >= 0 && node.dataSource(port) != null) || kind.isColor()) return;
        final String original = port < 0 ? node.text() : node.inputText(port);
        if (original.indexOf('\n') >= 0 || original.indexOf('\r') >= 0) {
            selected = node;
            showParameters();
            return;
        }
        final NodeGraph.ValueType type = port < 0 ? kind.parameterType : kind.inputAt(port).type;
        final String[] draft = {original};
        LinearLayout panel = dialogPanel();
        panel.setPadding(dp(8), dp(6), dp(8), dp(6));
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        panel.addView(row);
        String label = port < 0 ? activity.getString(kind.hasNamedParameter()
                ? parameterNameLabel(kind) : R.string.cl_node_value_input) : inputLabel(node, port);
        TextView title = catalogText(label, 12, Workspace.COLOR_MUTED);
        panel.addView(title, 0);
        EditText field = null;
        TextView error = catalogText("", 11, Workspace.COLOR_DANGER);
        error.setText(R.string.cl_node_invalid_parameter);
        error.setVisibility(View.GONE);
        final android.widget.PopupWindow popup = new android.widget.PopupWindow(panel,
                dp(252), android.view.ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setElevation(dp(8));
        popup.setInputMethodMode(android.widget.PopupWindow.INPUT_METHOD_NEEDED);
        popup.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        popup.setOnDismissListener(() -> { if (inlineEditor == popup) inlineEditor = null; });
        WorkspaceIconView ok = new WorkspaceIconView(activity, WorkspaceIconView.CHECK, Workspace.COLOR_FOLDER);
        WorkspaceIconView close = new WorkspaceIconView(activity, WorkspaceIconView.CLOSE, Workspace.COLOR_MUTED);
        FrameLayout accept = iconControl(ok), cancel = iconControl(close);
        labelControl(accept, R.string.cl_node_apply_parameter);
        labelControl(cancel, android.R.string.cancel);
        Runnable validate = () -> {
            boolean valid = NodeGraph.validatedParameter(kind, port, draft[0]) != null;
            accept.setEnabled(valid);
            accept.setAlpha(valid ? 1f : .45f);
            error.setVisibility(valid ? View.GONE : View.VISIBLE);
        };
        Runnable apply = () -> {
            if (graph != current || !isShown() || !current.nodes().contains(node) || node.kind != kind
                    || (port >= 0 && node.dataSource(port) != null)
                    || !original.equals(port < 0 ? node.text() : node.inputText(port))) {
                popup.dismiss();
                return;
            }
            boolean saved = port < 0 ? current.setText(node, draft[0])
                    : current.setInputText(node, port, draft[0]);
            if (!saved) { validate.run(); return; }
            popup.dismiss();
            refreshContent();
        };
        if (type == NodeGraph.ValueType.BOOLEAN) {
            android.widget.RadioGroup choices = new android.widget.RadioGroup(activity);
            choices.setOrientation(LinearLayout.HORIZONTAL);
            int yes = View.generateViewId(), no = View.generateViewId();
            for (boolean value : new boolean[]{true, false}) {
                android.widget.RadioButton option = new android.widget.RadioButton(activity);
                option.setId(value ? yes : no);
                option.setText(Boolean.toString(value));
                option.setTextSize(12);
                option.setTextColor(Workspace.COLOR_TEXT);
                option.setButtonTintList(null);
                option.setButtonDrawable(booleanRadioIndicator());
                choices.addView(option, new android.widget.RadioGroup.LayoutParams(0, dp(40), 1f));
            }
            choices.check("true".equals(original) ? yes : no);
            choices.setOnCheckedChangeListener((group, id) -> {
                if (id != -1) { draft[0] = id == yes ? "true" : "false"; validate.run(); }
            });
            row.addView(choices, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            // A quick field is deliberately single-line. Multiline values keep
            // their existing full parameter editor and are not flattened.
            field = new EditText(activity);
            styleVariantField(field, type, original, port < 0 && kind.hasNamedParameter()
                    ? kind.isVariable() || kind.isMedia() || kind.isTable() || kind.isNamedPhysics() || kind.isAnimation() ? NodeGraph.MAX_VARIABLE_NAME_LENGTH : NodeGraph.MAX_REFERENCE_LENGTH
                    : NodeGraph.MAX_TEXT_LENGTH);
            field.setContentDescription(label);
            field.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    draft[0] = type == NodeGraph.ValueType.NUMBER ? s.toString().replace(',', '.') : s.toString();
                    validate.run();
                }
                @Override public void afterTextChanged(Editable e) {}
            });
            field.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId != EditorInfo.IME_ACTION_DONE) return false;
                if (accept.isEnabled()) apply.run();
                return true;
            });
            row.addView(field, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        accept.setOnClickListener(v -> apply.run());
        cancel.setOnClickListener(v -> popup.dismiss());
        row.addView(accept, new LinearLayout.LayoutParams(dp(36), dp(44)));
        row.addView(cancel, new LinearLayout.LayoutParams(dp(36), dp(44)));
        panel.addView(error);
        validate.run();

        int[] location = new int[2];
        grid.getLocationOnScreen(location);
        android.graphics.Rect visible = new android.graphics.Rect();
        grid.getWindowVisibleDisplayFrame(visible);
        int width = Math.max(1, Math.min(dp(252), visible.width() - dp(12)));
        popup.setWidth(width);
        int left = Math.max(visible.left + dp(6),
                Math.min(location[0] + (int) px, visible.right - width - dp(6)));
        int top = Math.max(visible.top + dp(6),
                Math.min(location[1] + (int) py - dp(26), visible.bottom - dp(100)));
        inlineEditor = popup;
        popup.showAtLocation(grid, Gravity.TOP | Gravity.LEFT, left, top);
        if (field != null) {
            EditText input = field;
            input.requestFocus();
            input.selectAll();
            input.post(() -> {
                if (inlineEditor != popup || !popup.isShowing()) return;
                android.view.inputmethod.InputMethodManager ime =
                        (android.view.inputmethod.InputMethodManager) activity.getSystemService(
                                android.content.Context.INPUT_METHOD_SERVICE);
                if (ime != null) ime.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            });
        }
    }

    private void addNode(NodeGraph.Kind kind) {
        float x = grid.worldX(grid.getWidth() * 0.5f) - GridCanvas.W / 2f;
        float nodeHeight = grid.height(kind);
        float y = graph.freeNodeY(x, grid.worldY(grid.getHeight() * 0.5f) - nodeHeight / 2f,
                GridCanvas.W, nodeHeight, grid::height);
        if (Float.isNaN(y)) {
            CodeLoveNotice.show(activity, R.string.cl_node_placement_unavailable);
            return;
        }
        NodeGraph.Node n = graph.add(kind, x, y);
        if (n == null) CodeLoveNotice.show(activity, R.string.cl_node_add_unavailable);
        else {
            selected = n;
            selectedAnnotation = null;
            pending = null;
            grid.center(n);
        }
        refreshContent();
    }

    @Override protected void onDetachedFromWindow() {
        if (choiceDialog != null) choiceDialog.dismiss();
        if (catalogDialog != null) catalogDialog.dismiss();
        dismissInlineEditor();
        super.onDetachedFromWindow();
    }

    void applyAppearance() {
        hint.setTextColor(Workspace.COLOR_MUTED);
        addIcon.setAppearanceColor(Workspace.COLOR_FOLDER);
        deleteIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        unlinkIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        parametersIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        duplicateIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        helpIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        organizeIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        previewIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        saveStatus.setBackground(surface(Workspace.COLOR_FIELD, 8));
        updateSaveState();
        for (View control : new View[]{add, delete, unlink, parameters, duplicate, help, organize, preview, save, zoomReset})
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

    /** Checkerboard makes the alpha channel visible. Unknown runtime colors use a question mark. */
    static void drawColorSwatch(Canvas canvas, Paint paint, float left, float top,
                                float right, float bottom, Integer color) {
        paint.setStyle(Paint.Style.FILL);
        float midX = (left + right) / 2f, midY = (top + bottom) / 2f;
        paint.setColor(0xFFDDDDDD);
        canvas.drawRect(left, top, right, bottom, paint);
        paint.setColor(0xFF999999);
        canvas.drawRect(left, top, midX, midY, paint);
        canvas.drawRect(midX, midY, right, bottom, paint);
        if (color != null) {
            paint.setColor(color);
            canvas.drawRect(left, top, right, bottom, paint);
        } else {
            paint.setColor(Workspace.COLOR_FIELD);
            canvas.drawRect(left, top, right, bottom, paint);
            paint.setColor(Workspace.COLOR_MUTED);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize((bottom - top) * 0.72f);
            canvas.drawText("?", midX - paint.measureText("?") / 2f,
                    midY - (paint.ascent() + paint.descent()) / 2f, paint);
        }
        paint.setColor(Workspace.COLOR_BORDER);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f);
        canvas.drawRect(left, top, right, bottom, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private final class GridCanvas extends View {
        static final float W = 132f, H = 60f, PORT_Y = 43f, DATA_STEP = 33f;

        private boolean hasParameterRow(NodeGraph.Kind kind) {
            return kind.input || kind.hasNamedParameter();
        }

        private float dataY(NodeGraph.Node node, int port) {
            return PORT_Y + DATA_STEP * (port + (hasParameterRow(node.kind) ? 1 : 0));
        }

        private float outputY(NodeGraph.Kind kind, int port) {
            if (!kind.isFlow()) return PORT_Y;
            int row = port == 0 ? kind.executionOutputCount() - 1 : port - 1;
            return PORT_Y + DATA_STEP * (1 + kind.inputCount() + row);
        }

        private float height(NodeGraph.Kind kind) {
            if (kind.isFlow()) return outputY(kind, 0) + 18f;
            int count = kind.inputCount();
            return count == 0 ? H : Math.max(H,
                    PORT_Y + DATA_STEP * (count - 1 + (hasParameterRow(kind) ? 1 : 0)) + 18f);
        }

        private float height(NodeGraph.Node node) {
            return height(node.kind);
        }

        private int pendingOutput;
        private final class InputHit {
            final NodeGraph.Node node;
            final int port;
            InputHit(NodeGraph.Node node, int port) { this.node = node; this.port = port; }
        }
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path line = new Path();
        private final RectF rect = new RectF();
        private final ScaleGestureDetector pinch;
        private float zoom = 1f, offsetX, offsetY, lastX, lastY, startX, startY;
        private boolean panning, connecting, moved, multiTouch, editingTap;
        private NodeGraph.Node drag;
        private NodeGraph.Annotation dragAnnotation;
        private List<NodeGraph.Node> dragMembers = java.util.Collections.emptyList();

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
            dismissInlineEditor();
            zoom = 1f;
            offsetX = offsetY = 0f;
            drag = null;
            dragAnnotation = null;
            dragMembers = java.util.Collections.emptyList();
            panning = connecting = moved = multiTouch = editingTap = false;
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
            for (NodeGraph.Annotation annotation : graph.annotations())
                drawAnnotation(c, annotation);
            for (NodeGraph.Node n : graph.nodes())
                for (int port = 0; port < n.kind.executionOutputCount(); port++) {
                    NodeGraph.Node target = n.executionTarget(port);
                    if (target != null) edge(c, n.x + W, n.y + outputY(n.kind, port),
                            target.x, target.y + PORT_Y, Workspace.COLOR_MUTED);
                }
            for (NodeGraph.Node n : graph.nodes()) for (int i = 0; i < n.kind.inputCount(); i++) {
                NodeGraph.Node source = n.dataSource(i);
                if (source != null) edge(c, source.x + W, source.y + PORT_Y, n.x, n.y + dataY(n, i), dataColor());
            }
            if (pending != null && connecting)
                edge(c, pending.x + W, pending.y + outputY(pending.kind, pendingOutput), worldX(lastX), worldY(lastY),
                        pending.kind.isValue() ? dataColor() : Workspace.COLOR_FOLDER);
            for (NodeGraph.Node n : graph.nodes()) drawNode(c, n);
            c.restore();
        }

        private void drawAnnotation(Canvas c, NodeGraph.Annotation annotation) {
            float x = annotation.x, y = annotation.y;
            rect.set(x, y, x + annotation.width, y + annotation.height);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((Workspace.COLOR_FOLDER & 0x00ffffff) | 0x12000000);
            c.drawRoundRect(rect, 9, 9, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(annotation == selectedAnnotation ? 2f : 1f);
            paint.setColor(annotation == selectedAnnotation ? Workspace.COLOR_FOLDER : Workspace.COLOR_MUTED);
            c.drawRoundRect(rect, 9, 9, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(13);
            paint.setColor(Workspace.COLOR_FOLDER);
            c.save();
            c.clipRect(x + 8, y + 4, x + annotation.width - 8, y + 29);
            String title = annotation.text.split("\\n", 2)[0];
            c.drawText(title, x + 10, y + 20, paint);
            c.restore();
            paint.setTypeface(Typeface.DEFAULT);
        }

        private NodeGraph.Annotation hitAnnotation(float x, float y) {
            List<NodeGraph.Annotation> items = graph.annotations();
            for (int i = items.size() - 1; i >= 0; i--) {
                NodeGraph.Annotation annotation = items.get(i);
                if (x >= annotation.x && x <= annotation.x + annotation.width
                        && y >= annotation.y && y <= annotation.y + 30f)
                    return annotation;
            }
            return null;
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
            String title = nodeTitle(n.kind);
            c.drawText(title, x + 11, y + 17, paint);
            c.restore();
            paint.setTypeface(Typeface.DEFAULT);
            paint.setColor(Workspace.COLOR_MUTED);
            paint.setTextSize(10.5f);
            if (n.kind.inputCount() == 0 || hasParameterRow(n.kind)) {
                String detail = n.kind.category == NodeGraph.Category.GRAPHICS && n.kind.isValue()
                        ? n.kind.title + "()"
                        : n.kind.isValue() || n.kind.hasNamedParameter() ? n.text()
                        : activity.getString(n.kind.input ? R.string.cl_node_action : R.string.cl_node_event);
                c.save();
                c.clipRect(x + 10, y + 28, x + W - 10, y + 58);
                if (n.kind.isVariable() || n.kind.isTypedTableOperation())
                    detail += " · " + valueTypeLabel(n.kind.variableType());
                c.drawText(detail.replace('\n', ' ').replace('\r', ' ').replace('\t', ' '),
                        x + 11, y + 43, paint);
                c.restore();
                if (n == selected && n.kind.parameterType != null && n.kind != NodeGraph.Kind.PRINT
                        && !n.kind.isColor()) drawEditableMarker(c, x + W - 10, y + 42);
            }
            for (int i = 0; i < n.kind.inputCount(); i++) {
                NodeGraph.Node source = n.dataSource(i);
                String value = source == null ? n.inputText(i)
                        : source.kind.hasNamedParameter() ? source.text() : nodeTitle(source.kind);
                String label = inputLabel(n, i) + ": " + value;
                float rowY = dataY(n, i);
                // Drawing a port changes the paint to stroke; labels must always be filled.
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(dataColor());
                c.save();
                c.clipRect(x + 10, y + rowY - 14, x + W - 10, y + rowY + 10);
                c.drawText(label.replace('\n', ' ').replace('\r', ' ').replace('\t', ' '),
                        x + 11, y + rowY, paint);
                c.restore();
                if (n == selected && source == null && !n.kind.isColor())
                    drawEditableMarker(c, x + W - 10, y + rowY - 2);
                port(c, x, y + rowY, source != null, false, dataColor());
            }
            if (n.kind.input)
                executionPort(c, x, y + PORT_Y, graph.hasExecutionInput(n), false);
            if (n.kind.isValue())
                port(c, x + W, y + PORT_Y, graph.hasDataConsumers(n), n == pending, dataColor());
            else for (int output = 0; output < n.kind.executionOutputCount(); output++) {
                float rowY = outputY(n.kind, output);
                if (n.kind.isFlow()) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Workspace.COLOR_MUTED);
                    paint.setTextAlign(Paint.Align.RIGHT);
                    c.save();
                    c.clipRect(x + 9, y + rowY - 14, x + W - 9, y + rowY + 10);
                    c.drawText(executionLabel(n.kind, output), x + W - 11, y + rowY, paint);
                    c.restore();
                    paint.setTextAlign(Paint.Align.LEFT);
                }
                executionPort(c, x + W, y + rowY, n.executionTarget(output) != null,
                        n == pending && pendingOutput == output);
            }
            if (n.kind.isColor()) drawColorSwatch(c, paint, x + W - 40, y + 34,
                    x + W - 12, y + 48, n.previewColor());
        }

        private void executionPort(Canvas c, float x, float y, boolean linked, boolean active) {
            line.reset();
            line.moveTo(x - 4.5f, y - 5f);
            line.lineTo(x + 5.5f, y);
            line.lineTo(x - 4.5f, y + 5f);
            line.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(linked || active ? Workspace.COLOR_TEXT : Workspace.COLOR_OUTER);
            c.drawPath(line, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f);
            paint.setColor(active ? Workspace.COLOR_FOLDER : Workspace.COLOR_MUTED);
            c.drawPath(line, paint);
            paint.setStyle(Paint.Style.FILL);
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


        private int hitEditableParameter(NodeGraph.Node node, float x, float y) {
            if (node.kind.isColor() || x < node.x + 12 || x > node.x + W - 12) return -2;
            for (int i = 0; i < node.kind.inputCount(); i++)
                if (node.dataSource(i) == null && Math.abs(y - node.y - dataY(node, i)) <= 12f)
                    return i;
            if (node.kind.parameterType != null && node.kind != NodeGraph.Kind.PRINT
                    && Math.abs(y - node.y - PORT_Y) <= 12f) return -1;
            return -2;
        }

        private void drawEditableMarker(Canvas canvas, float x, float y) {
            paint.setColor(Workspace.COLOR_FOLDER);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            // Closed pencil silhouette, with a distinct tip and cap.
            Path pencil = line;
            pencil.reset();
            pencil.moveTo(x - 5, y + 4);
            pencil.lineTo(x - 4, y);
            pencil.lineTo(x + 1, y - 5);
            pencil.lineTo(x + 4, y - 2);
            pencil.lineTo(x - 1, y + 3);
            pencil.close();
            canvas.drawPath(pencil, paint);
            canvas.drawLine(x - 0.5f, y - 3.5f, x + 2.5f, y - 0.5f, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private InputHit hitInput(float x, float y) {
            if (graph == null || pending == null) return null;
            List<NodeGraph.Node> nodes = graph.nodes();
            float radius = Math.max(10, dp(16) / scale());
            for (int i = nodes.size() - 1; i >= 0; i--) {
                NodeGraph.Node n = nodes.get(i);
                if (pending.kind.isValue()) {
                    for (int port = 0; port < n.kind.inputCount(); port++)
                        if (Math.abs(y - n.y - dataY(n, port)) <= Math.min(15, radius)
                                && Math.hypot(x - n.x, y - n.y - dataY(n, port)) <= radius)
                            return new InputHit(n, port);
                } else if (n.kind.input && Math.abs(y - n.y - PORT_Y) <= Math.min(15, radius)
                        && Math.hypot(x - n.x, y - n.y - PORT_Y) <= radius) return new InputHit(n, -1);
            }
            return null;
        }

        private InputHit hitOutput(float x, float y) {
            List<NodeGraph.Node> nodes = graph.nodes();
            float radius = Math.max(10, dp(16) / scale());
            for (int i = nodes.size() - 1; i >= 0; i--) {
                NodeGraph.Node n = nodes.get(i);
                int count = n.kind.isValue() ? 1 : n.kind.executionOutputCount();
                for (int port = 0; port < count; port++) {
                    float dy = y - n.y - outputY(n.kind, port);
                    if (Math.abs(dy) <= Math.min(15, radius)
                            && Math.hypot(x - n.x - W, dy) <= radius) return new InputHit(n, port);
                }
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

        private void finishConnection(InputHit target) {
            if (pending != null && target != null) {
                boolean linked = pending.kind.isValue() ? graph.connectData(pending, target.node, target.port)
                        : graph.connect(pending, target.node, pendingOutput);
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
                    panning = connecting = moved = multiTouch = editingTap = false;
                    drag = null;
                    dragAnnotation = null;
                    dragMembers = java.util.Collections.emptyList();
                    selectedAnnotation = null;
                    float wx = worldX(x), wy = worldY(y);
                    InputHit input = hitInput(wx, wy);
                    InputHit output = hitOutput(wx, wy);
                    if (pending != null && input != null) finishConnection(input);
                    else if (output != null) {
                        selected = pending = output.node;
                        pendingOutput = output.port;
                        connecting = true;
                    } else {
                        pending = null;
                        NodeGraph.Node previouslySelected = selected;
                        selected = drag = hitNode(wx, wy);
                        editingTap = drag != null && drag == previouslySelected;
                        if (drag == null) {
                            selectedAnnotation = dragAnnotation = hitAnnotation(wx, wy);
                            if (dragAnnotation != null) dragMembers = graph.members(dragAnnotation);
                        }
                        panning = drag == null && dragAnnotation == null;
                    }
                    refreshContent();
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    multiTouch = true;
                    drag = pending = null;
                    dragAnnotation = null;
                    dragMembers = java.util.Collections.emptyList();
                    connecting = panning = false;
                    refreshContent();
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (!multiTouch && e.getPointerCount() == 1 && !pinch.isInProgress()) {
                        float dx = x - lastX, dy = y - lastY;
                        if (Math.abs(x - startX) + Math.abs(y - startY) > dp(4)) moved = true;
                        if (!connecting && drag != null && moved) {
                            graph.move(drag, drag.x + dx / scale(), drag.y + dy / scale());
                            if (!lastDirty && graph.isDirty()) updateSaveState();
                        }
                        else if (!connecting && dragAnnotation != null) {
                            graph.moveAnnotation(dragAnnotation, dragAnnotation.x + dx / scale(),
                                    dragAnnotation.y + dy / scale(), dragMembers);
                            if (!lastDirty && graph.isDirty()) updateSaveState();
                        }
                        else if (panning) { offsetX += dx; offsetY += dy; }
                        lastX = x; lastY = y;
                        invalidate();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (!connecting && editingTap && !moved && !multiTouch && drag != null) {
                        NodeGraph.Node node = drag;
                        int port = hitEditableParameter(node, worldX(x), worldY(y));
                        if (port != -2) {
                            NodeGraph current = graph;
                            float left = node.x * scale() + offsetX + dp(8);
                            post(() -> editInline(current, node, port, left, y));
                        }
                    }
                    if (connecting) {
                        InputHit target = hitInput(worldX(x), worldY(y));
                        if (target != null) finishConnection(target);
                        else if (moved) {
                            NodeGraph.Node source = pending;
                            int sourceOutput = pendingOutput;
                            float dropX = worldX(x), dropY = worldY(y);
                            pending = null;
                            if (source != null && x >= 0 && y >= 0 && x < getWidth() && y < getHeight()
                                    && hitNode(dropX, dropY) == null) {
                                final NodeGraph current = graph;
                                post(() -> {
                                    if (graph == current && canOpenNodeDialog())
                                        showCatalog(source, sourceOutput, dropX, dropY);
                                });
                            }
                        }
                    }
                    drag = null;
                    dragAnnotation = null;
                    dragMembers = java.util.Collections.emptyList();
                    panning = connecting = multiTouch = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    refreshContent();
                    break;
                case MotionEvent.ACTION_CANCEL:
                    drag = pending = null;
                    dragAnnotation = null;
                    dragMembers = java.util.Collections.emptyList();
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
