// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

/*
 * CodeLove - area de trabalho (painel lateral + area do jogo).
 *
 * Mostra, na MESMA tela do app, um painel lateral (abre/fecha e pode ficar
 * a esquerda ou a direita) com os arquivos do projeto em arvore, e deixa a
 * area do jogo do LOVE ocupar o espaco que sobra.
 *
 * Baseado no LOVE para Android (licenca zlib). Versao alterada.
 */

package org.love2d.android;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;

public final class Workspace {
    static final String TAG = "CodeLove";
    static final String PREF_WORKSPACE_ORIENTATION = "workspace_orientation";
    static final String PREF_APPEARANCE = "appearance_theme";
    private static final String PREF_ACCENT = "appearance_accent";
    private static final String PREF_SYNTAX = "editor_syntax_palette";
    static final String PREF_LANGUAGE = "workspace_language";
    private static final String PREF_PANEL_FRACTION = "landscape_panel_fraction";
    private static volatile Workspace currentInstance;

    /** Apenas caminhos: nenhuma Activity ou view e guardada na recriacao de tema. */
    private static final class ThemeSession {
        final String projectPath;
        final CodeEditor.ThemeTabs tabs;
        final boolean drawerOpen;

        ThemeSession(String projectPath, CodeEditor.ThemeTabs tabs,
                boolean drawerOpen) {
            this.projectPath = projectPath;
            this.tabs = tabs;
            this.drawerOpen = drawerOpen;
        }
    }
    private static ThemeSession pendingThemeSession;

    // Cores inspiradas no desenho de referencia (tema escuro).
    // Paleta ativa. O valor inicial mantem a aparencia aprovada na build #300.
    // Atualizada antes da criacao das views; nenhum jogo ou superficie SDL muda.
    static int COLOR_OUTER = 0xFF0D0F16;
    static int COLOR_PANEL = 0xFF151822;
    static int COLOR_FIELD = 0xFF1B1F2B;
    static int COLOR_BORDER = 0xFF272C3B;
    static int COLOR_TEXT = 0xFFE6E8EE;
    static int COLOR_MUTED = 0xFF8A8FA3;
    static int COLOR_FOLDER = 0xFFA78BFA;
    static int COLOR_LUA = 0xFF7AA2F7;
    static int COLOR_IMAGE = 0xFF5EEAD4;
    static int COLOR_OTHER = 0xFF9CA3AF;
    static int COLOR_DANGER = 0xFFFF7B8A;
    static int COLOR_ACCENT_TEXT = 0xFF0D0F16;
    private static boolean lightThemeActive;
    private static CodeLoveAccent activeAccent = CodeLoveAccent.PURPLE;

    static CodeLoveAccent accent() {
        return activeAccent;
    }

    static int actionBackground(int accent) {
        return CodeLoveAccent.actionBackground(lightThemeActive, accent);
    }

    static int actionText(int accent) {
        return CodeLoveAccent.actionText(lightThemeActive, accent);
    }

    /** Resolve a preferencia persistente com a configuracao real do Android. */
    static void configureTheme(Context context) {
        SharedPreferences appearancePrefs = context.getSharedPreferences("codelove", Context.MODE_PRIVATE);
        String selected = appearancePrefs.getString(PREF_APPEARANCE, "dark");
        activeAccent = CodeLoveAccent.fromId(appearancePrefs.getString(PREF_ACCENT, CodeLoveAccent.PURPLE.id));
        lightThemeActive = resolveLightTheme(selected, context);
        if (lightThemeActive) {
            COLOR_OUTER = 0xFFF3F5F9;
            COLOR_PANEL = 0xFFFFFFFF;
            COLOR_FIELD = 0xFFE9EDF5;
            COLOR_BORDER = 0xFFCAD3E1;
            COLOR_TEXT = 0xFF202638;
            COLOR_MUTED = 0xFF626C81;
            COLOR_LUA = 0xFF3457AA;
            COLOR_IMAGE = 0xFF0D8177;
            COLOR_OTHER = 0xFF5A6576;
            COLOR_DANGER = 0xFFB3263C;
            COLOR_ACCENT_TEXT = 0xFFFFFFFF;
        } else {
            COLOR_OUTER = 0xFF0D0F16;
            COLOR_PANEL = 0xFF151822;
            COLOR_FIELD = 0xFF1B1F2B;
            COLOR_BORDER = 0xFF272C3B;
            COLOR_TEXT = 0xFFE6E8EE;
            COLOR_MUTED = 0xFF8A8FA3;
            COLOR_LUA = 0xFF7AA2F7;
            COLOR_IMAGE = 0xFF5EEAD4;
            COLOR_OTHER = 0xFF9CA3AF;
            COLOR_DANGER = 0xFFFF7B8A;
            COLOR_ACCENT_TEXT = 0xFF0D0F16;
        }
        COLOR_FOLDER = activeAccent.color(lightThemeActive);
    }

    private static boolean resolveLightTheme(String selected, Context context) {
        boolean systemLight = (context.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        return "light".equals(selected) || ("auto".equals(selected) && systemLight);
    }

    static boolean isLightTheme() {
        return lightThemeActive;
    }

    private static final int PANEL_WIDTH_DP = 272;
    private static final int MARGIN_DP = 8;
    private static final int CONTROL_BUTTON_DP = 44;

    private final Activity activity;
    private final RelativeLayout root;
    private final File gamesDir;   // pasta onde ficam os projetos (pode ser nula)
    private final int panelWidth;
    private final int margin;

    private File activeProject = null; // identificador virtual do projeto aberto
    private volatile ProjectStorage activeProjectStorage = null; // selected project storage

    private OverlayUi ui;
    private SharedPreferences prefs;
    private CodeEditor editor;
    private View editorView;
    private View drawerScrim;
    private android.widget.FrameLayout splitDivider;
    private View splitGrip;
    private float landscapePanelFraction;
    private int displayedPanelWidth;
    private int splitPointerId = -1;
    private float splitDownX;
    private int splitStartWidth;
    private boolean splitStartOnLeft;
    private boolean fileDrawerOpen;
    // 0 = fora da tela; 1 = totalmente aberto durante a animacao do menu.
    private float drawerProgress;
    private ValueAnimator drawerAnimator;
    private LinearLayout panel;
    private View movePanelButton;
    private View projectExportButton;
    private View projectSettingsButton;
    private LinearLayout placeholder;
    private boolean nodeMode;
    private int orientationBeforeNode;
    private WorkspaceIconView nodeModeIcon;
    private LinearLayout nodeModeButton, sceneButton;
    private WorkspaceIconView headerPlayIcon;
    private WorkspaceIconView panelPlayIcon;
    private LinearLayout headerPlayButton;
    private LinearLayout panelPlayButton;
    private TextView projectTitle;
    private WorkspaceIconView saveIcon;
    private LinearLayout projectNotice;

    private boolean onLeft = true; // restaurado das preferencias no construtor
    private int insetLeft;
    private int insetTop;
    private int insetRight;
    private int insetBottom;     // barras do sistema (sem o teclado)
    private int insetBottomIme;  // barras do sistema + teclado
    private int reportedImeBottom;
    private final android.graphics.Rect visibleWindow = new android.graphics.Rect();
    private final int[] rootScreenLocation = new int[2];
    private final android.view.ViewTreeObserver.OnGlobalLayoutListener imeLayoutListener =
        this::refreshImeOcclusion;

    final WorkspaceSettings settings;
    final WorkspaceFiles files;
    final WorkspaceProjects projects;
    final WorkspacePlayback playback;

    private Workspace(Activity activity, RelativeLayout root, File gamesDir) {
        this.activity = activity;
        this.root = root;
        this.gamesDir = gamesDir;
        this.prefs = activity.getSharedPreferences("codelove", Context.MODE_PRIVATE);
        configureTheme(activity);
        this.onLeft = prefs.getBoolean("panel_left", true);
        this.panelWidth = dp(PANEL_WIDTH_DP);
        this.landscapePanelFraction = prefs.getFloat(PREF_PANEL_FRACTION, -1f);
        this.margin = dp(MARGIN_DP);
        settings = new WorkspaceSettings(this, activity, root, prefs);
        files = new WorkspaceFiles(this, activity, root, gamesDir);
        projects = new WorkspaceProjects(this, activity, root);
        playback = new WorkspacePlayback(this, activity);
    }

    /** Aplica a orientacao salva antes de montar a interface do ambiente de trabalho. */
    public static void applySavedOrientation(Activity activity) {
        if (activity == null) return;
        Workspace workspace = currentInstance;
        if (workspace != null && workspace.activity == activity && !workspace.disposed
                && workspace.nodeMode) {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
            return;
        }
        SharedPreferences preferences =
            activity.getSharedPreferences("codelove", Context.MODE_PRIVATE);
        String saved = preferences.getString(PREF_WORKSPACE_ORIENTATION, "");
        if ("portrait".equals(saved)) {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else if ("landscape".equals(saved)) {
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        // Sem escolha salva, preserva a orientacao inicial definida por GameActivity.
        // Nao liberar para o SDL, pois ele pode voltar a impor o formato horizontal.
    }

    /** Ambiente de edicao Java sem uma superficie SDL sob os paineis. */
    public static void attachEditor(Activity activity, RelativeLayout layout) {
        if (activity == null || layout == null) return;
        File games = activity.getExternalFilesDir("games");
        if (games != null && !games.isDirectory()) games.mkdirs();
        Workspace workspace = new Workspace(activity, layout, games);
        currentInstance = workspace;
        workspace.build();
        workspace.projects.importPreviouslyRegisteredProjects();
        workspace.restoreThemeSession();
        workspace.settings.showInitialOrientationChooser();
        workspace.root.post(() -> {
            if (!workspace.disposed && currentInstance == workspace)
                workspace.editor.showRecoveryNotice(workspace.activeProjectStorage);
        });
    }

    /** Restaura visual e abas na mesma posicao, sem animar a gaveta nem reler codigo. */
    private void restoreThemeSession() {
        if (pendingThemeSession == null) return;
        ThemeSession session = pendingThemeSession;
        pendingThemeSession = null;
        String projectPath = activeProject == null ? null : activeProject.getAbsolutePath();
        if (!java.util.Objects.equals(session.projectPath, projectPath)) return;

        // Ao recriar o layout, nao simular um clique no menu: mostrar diretamente
        // o painel na posicao final evita o efeito de fechar/abrir que o usuario viu.
        cancelDrawerAnimation();
        fileDrawerOpen = session.drawerOpen;
        drawerProgress = session.drawerOpen ? 1f : 0f;

        if (editor != null) {
            editor.restoreThemeTabs(session.tabs, activeProjectStorage);
        }
        applyLayout();
        files.renderTree();
        saveState();
    }

    /** Restaura o estado do editor ao voltar da execucao SDL. */
    public static void onHostResume(Activity activity) {
        Workspace workspace = currentInstance;
        if (workspace != null && workspace.activity == activity && !workspace.disposed) {
            workspace.playback.onResume();
            // Returning from any background activity can change window configuration.
            workspace.applyLayout();
            if (!workspace.files.isBatchInProgress()) {
                workspace.files.clearFileSelection();
                workspace.editor.reconcileExternalTabs();
                workspace.files.renderTree();
                workspace.saveState();
            }
        }
    }

    static void onHostConfigurationChanged(Activity activity) {
        Workspace workspace = currentInstance;
        if (workspace != null && workspace.activity == activity && !workspace.disposed)
            workspace.applyLayout();
    }

    static boolean dismissEditorSearch(Activity activity) {
        Workspace workspace = currentInstance;
        return workspace != null && workspace.activity == activity && !workspace.disposed
                && workspace.editor.dismissSearch();
    }

    static boolean exitNodeMode(Activity activity) {
        Workspace workspace = currentInstance;
        if (workspace == null || workspace.activity != activity || workspace.disposed
                || !workspace.nodeMode) return false;
        if (workspace.ui != null && workspace.ui.isShowing()) workspace.ui.dismiss();
        else if (workspace.files.isSelectionMode()) workspace.files.clearFileSelection();
        else if (workspace.fileDrawerOpen) workspace.setDrawerOpen(false);
        else workspace.setNodeMode(false);
        return true;
    }

    public static void onHostPause(Activity activity) {
        Workspace workspace = currentInstance;
        if (workspace != null && workspace.activity == activity && !workspace.disposed) {
            workspace.playback.onPause();
            workspace.editor.flushRecovery();
        }
    }

    public static void onHostDestroy(Activity activity) {
        Workspace workspace = currentInstance;
        if (workspace != null && workspace.activity == activity) {
            workspace.disposed = true;
            workspace.playback.cancelPendingPlayback();
            workspace.editor.disposeEditorHelpers();
            if (workspace.root.getViewTreeObserver().isAlive()) {
                workspace.root.getViewTreeObserver().removeOnGlobalLayoutListener(workspace.imeLayoutListener);
            }
            workspace.playback.deleteRuntimeProject();
            currentInstance = null;
        }
    }

    static boolean canPromptForUpdate(Activity activity) {
        Workspace w = currentInstance;
        return w != null && w.activity == activity && !w.disposed
            && !w.playback.isPlaying() && !w.playback.isPreparing() && !w.projects.isImporting() && !w.files.isBatchInProgress()
            && w.prefs.contains(PREF_WORKSPACE_ORIENTATION);
    }

    static boolean canInstallUpdate(Activity activity) {
        Workspace w = currentInstance;
        return canPromptForUpdate(activity) && w.editor != null
            && !w.editor.hasUnsavedTabs() && !w.editor.hasUnsavedNodeGraphs();
    }

    /** Contrato entre editor Android e executor SDL. */
    public static final String EXTRA_RUNTIME_ONLY = "org.love2d.android.RUNTIME_ONLY";
    public static final String EXTRA_RUNTIME_PROJECT = "org.love2d.android.RUNTIME_PROJECT";

    int dp(int value) {
        float density = activity.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    GradientDrawable box(int color, int radiusDp, boolean border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (border) {
            drawable.setStroke(Math.max(1, dp(1)), COLOR_BORDER);
        }
        return drawable;
    }

    // ------------------------------------------------------------------
    // Montagem da tela
    // ------------------------------------------------------------------

    private final ArrayList<Runnable> languageBindings = new ArrayList<Runnable>();
    void bindLanguage(Runnable update) {
        languageBindings.add(update);
        update.run();
    }

    private void refreshWorkspaceLanguage() {
        for (Runnable update : languageBindings) update.run();
        if (editor != null) editor.applyLanguage();
        files.refreshLanguage();
    }

    private final ArrayList<Runnable> appearanceBindings = new ArrayList<Runnable>();

    void bindAppearance(Runnable update) {
        appearanceBindings.add(update);
        update.run();
    }

    WorkspaceIconView appearanceIcon(int kind, java.util.function.IntSupplier color) {
        WorkspaceIconView icon = new WorkspaceIconView(activity, kind, color.getAsInt());
        bindAppearance(() -> icon.setAppearanceColor(color.getAsInt()));
        return icon;
    }

    private void refreshWorkspaceAppearance() {
        for (Runnable update : appearanceBindings) update.run();
        if (editor != null) editor.applyAppearance();
        files.refreshAppearance();
    }

    private void build() {
        bindAppearance(() -> root.setBackgroundColor(COLOR_OUTER));
        ui = new OverlayUi(activity, root);

        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        bindAppearance(() -> panel.setBackground(box(COLOR_PANEL, 0, false)));
        panel.setPadding(dp(12), dp(12), dp(12), dp(12));

        panel.addView(buildHeader(), new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(activity);
        bindAppearance(() -> divider.setBackgroundColor(COLOR_BORDER));
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dividerLp.setMargins(0, dp(10), 0, dp(10));
        panel.addView(divider, dividerLp);
        files.populatePanel(panel);


        // Play no topo do editor, inclusive com a area vazia e nenhum arquivo aberto.
        // A acao e a mesma do Play original, sem salvar arquivos automaticamente.
        headerPlayIcon = appearanceIcon(WorkspaceIconView.PLAY, () -> COLOR_TEXT);
        headerPlayButton = new LinearLayout(activity);
        headerPlayButton.setGravity(Gravity.CENTER);
        bindAppearance(() -> headerPlayButton.setBackground(box(COLOR_FIELD, 10, false)));
        headerPlayButton.addView(headerPlayIcon,
            new LinearLayout.LayoutParams(dp(20), dp(20)));
        bindLanguage(() -> setButtonHint(headerPlayButton, activity.getString(R.string.cl_run_project)));
        headerPlayButton.setOnClickListener(v -> playback.togglePlayback());

        placeholder = buildPlaceholder();

        saveIcon = appearanceIcon(WorkspaceIconView.SAVE, () -> COLOR_TEXT);
        LinearLayout saveButton = new LinearLayout(activity);
        saveButton.setGravity(Gravity.CENTER);
        bindAppearance(() -> saveButton.setBackground(box(COLOR_FIELD, 22, false)));
        saveButton.addView(saveIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        bindLanguage(() -> setButtonHint(saveButton, activity.getString(R.string.cl_save_codelove)));
        saveButton.setOnClickListener(v -> saveCurrentFile());

        editor = new CodeEditor(activity, ui, new CodeEditor.Listener() {
            @Override
            public void onEdited() {
                playback.cancelPendingPlayback();
                if (saveIcon != null) saveIcon.setKind(WorkspaceIconView.SAVE);
            }

            @Override
            public void onSaved(File file) {
                files.onFileSaved(file);
            }

            @Override
            public void onNodeMetadataChanged() {
                files.renderTree();
            }

            @Override
            public void onClosed() {
                cancelDrawerAnimation();
                fileDrawerOpen = false;
                drawerProgress = 0f;
                applyLayout();
                files.renderTree();
                saveState();
            }

            @Override
            public void onFilesRequested() {
                if (!nodeMode && !isVerticalEditor()) return;
                setDrawerOpen(!fileDrawerOpen);
            }

            @Override
            public void onActiveTabChanged() {
                applyLayout();
                files.renderTree();
                saveState();
            }
        });
        nodeModeIcon = appearanceIcon(WorkspaceIconView.NODE,
                () -> nodeMode ? COLOR_FOLDER : COLOR_TEXT);
        nodeModeButton = new LinearLayout(activity);
        nodeModeButton.setGravity(Gravity.CENTER);
        nodeModeButton.addView(nodeModeIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        bindAppearance(this::updateNodeModeButton);
        bindLanguage(this::updateNodeModeButton);
        nodeModeButton.setOnClickListener(v -> setNodeMode(!nodeMode));
        editor.addHeaderControl(nodeModeButton, 42, 8);
        sceneButton = new LinearLayout(activity);
        sceneButton.setGravity(Gravity.CENTER);
        sceneButton.addView(appearanceIcon(WorkspaceIconView.S3_BOX, () -> COLOR_TEXT),
                new LinearLayout.LayoutParams(dp(20), dp(20)));
        bindAppearance(() -> sceneButton.setBackground(box(COLOR_FIELD, 10, false)));
        bindLanguage(() -> setButtonHint(sceneButton, activity.getString(R.string.s3_editor)));
        sceneButton.setOnClickListener(v -> files.newProjectScene());
        editor.addHeaderControl(sceneButton, 42, 8);
        updateSceneButton();
        editor.addHeaderControl(headerPlayButton, 42, 8);
        editor.addFooterControl(saveButton, CONTROL_BUTTON_DP, 0);
        editorView = editor.getView();
        editorView.setVisibility(View.GONE);

        root.addView(placeholder);
        root.addView(editorView);
        drawerScrim = new View(activity);
        drawerScrim.setBackgroundColor(0x90000000);
        drawerScrim.setVisibility(View.GONE);
        drawerScrim.setOnClickListener(v -> setDrawerOpen(false));
        root.addView(drawerScrim);
        root.addView(panel);
        buildSplitDivider();

        // Keep the editor footer above the IME, independently of system bars.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                insetLeft = bars.left;
                insetTop = bars.top;
                insetRight = bars.right;
                insetBottom = bars.bottom;
                reportedImeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
            } else {
                insetLeft = insets.getSystemWindowInsetLeft();
                insetTop = insets.getSystemWindowInsetTop();
                insetRight = insets.getSystemWindowInsetRight();
                insetBottom = insets.getStableInsetBottom();
                reportedImeBottom = insets.getSystemWindowInsetBottom();
            }
            insetBottomIme = Math.max(insetBottom, reportedImeBottom);
            applyLayout();
            return insets;
        });
        // Older fullscreen windows may not dispatch an IME inset at all.
        root.getViewTreeObserver().addOnGlobalLayoutListener(imeLayoutListener);

        root.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if ((r - l) != (oldR - oldL) || (b - t) != (oldB - oldT)) {
                root.post(this::applyLayout);
            }
        });

        files.renderTree();
        applyLayout();
        updatePlayButton();
        root.requestApplyInsets();
        restoreState();
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        header.addView(appearanceIcon(WorkspaceIconView.FOLDER, () -> COLOR_FOLDER),
            new LinearLayout.LayoutParams(dp(22), dp(22)));

        TextView name = new TextView(activity);
        projectTitle = name;
        name.setText(activeProject != null ? activeProject.getName() : "CodeLove");
        bindAppearance(() -> name.setTextColor(COLOR_TEXT));
        name.setTextSize(15);
        // Do not push the project name to a second line when adding export.
        // Auto-fit the name on Android 8+; older devices retain ellipsis.
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            name.setAutoSizeTextTypeUniformWithConfiguration(
                11, 15, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        }
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nameLp.setMargins(dp(8), 0, dp(4), 0);
        header.addView(name, nameLp);

        // Single 40dp row: project title, Export and Settings.
        // Keep the sidebar's original header height and search position.
        LinearLayout exportButton = new LinearLayout(activity);
        projectExportButton = exportButton;
        exportButton.setGravity(Gravity.CENTER);
        exportButton.setPadding(dp(6), 0, dp(6), 0);
        // Subtle neutral style matching the Settings control.
        bindAppearance(() -> exportButton.setBackground(box(COLOR_FIELD, 10, false)));
        exportButton.addView(appearanceIcon(WorkspaceIconView.ANDROID, () -> COLOR_TEXT),
            new LinearLayout.LayoutParams(dp(22), dp(22)));
        TextView exportText = new TextView(activity);
        bindLanguage(() -> exportText.setText(activity.getString(R.string.cl_export_button)));
        bindAppearance(() -> exportText.setTextColor(COLOR_TEXT));
        exportText.setTextSize(13);
        exportText.setTypeface(Typeface.DEFAULT_BOLD);
        exportText.setSingleLine(true);
        LinearLayout.LayoutParams exportTextLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exportTextLp.leftMargin = dp(4);
        exportButton.addView(exportText, exportTextLp);
        bindLanguage(() -> setButtonHint(exportButton, activity.getString(R.string.cl_export_title)));
        exportButton.setClickable(true);
        exportButton.setFocusable(true);
        exportButton.setOnClickListener(v -> projects.showExportDialog());
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        header.addView(exportButton, exportLp);

        // Configuracoes permanece ao lado do botao Exportar.
        LinearLayout settingsButton = new LinearLayout(activity);
        projectSettingsButton = settingsButton;
        settingsButton.setGravity(Gravity.CENTER);
        bindAppearance(() -> settingsButton.setBackground(box(COLOR_FIELD, 10, false)));
        settingsButton.addView(appearanceIcon(WorkspaceIconView.SETTINGS, () -> COLOR_TEXT),
            new LinearLayout.LayoutParams(dp(20), dp(20)));
        bindLanguage(() -> setButtonHint(settingsButton, activity.getString(R.string.cl_settings)));
        settingsButton.setClickable(true);
        settingsButton.setFocusable(true);
        settingsButton.setOnClickListener(v -> settings.showSettings());
        LinearLayout.LayoutParams settingsLp = new LinearLayout.LayoutParams(dp(40), dp(40));
        settingsLp.leftMargin = dp(5);
        header.addView(settingsButton, settingsLp);


        return header;
    }

    void changeLanguage(String selected) {
        if (prefs.getString(PREF_LANGUAGE, "auto").equals(selected)) return;
        if (projectNotice == null && editor != null
                && activity instanceof EditorActivity) {
            prefs.edit().putString(PREF_LANGUAGE, selected).apply();
            ((EditorActivity) activity).updateLanguageResources(selected);
            refreshWorkspaceLanguage();
            return;
        }
        if (editor != null && editor.hasUnsavedTabs()) {
            toast(activity.getString(R.string.cl_save_tabs_language));
            return;
        }
        pendingThemeSession = new ThemeSession(
            activeProject == null ? null : activeProject.getAbsolutePath(),
            editor == null ? null : editor.captureThemeTabs(), fileDrawerOpen);
        prefs.edit().putString(PREF_LANGUAGE, selected).apply();
        if (activity.getWindow() != null) activity.getWindow().setWindowAnimations(0);
        activity.recreate();
    }

    void changeAppearance(String selected) {
        String previous = prefs.getString(PREF_APPEARANCE, "dark");
        if (previous.equals(selected)) return;

        // A preference change does not require a new Activity if the effective palette is unchanged.
        if (resolveLightTheme(selected, activity) == lightThemeActive) {
            prefs.edit().putString(PREF_APPEARANCE, selected).apply();
            return;
        }

        applyAppearancePreference(PREF_APPEARANCE, selected);
    }

    static LuaSyntaxPalette syntaxPalette(SharedPreferences prefs) {
        return LuaSyntaxPalette.fromId(prefs.getString(PREF_SYNTAX, LuaSyntaxPalette.DEFAULT.id));
    }

    void changeSyntaxPalette(LuaSyntaxPalette selected) {
        if (selected == syntaxPalette(prefs)) return;
        prefs.edit().putString(PREF_SYNTAX, selected.id).apply();
        if (editor != null) editor.applySoraAppearance();
    }

    void changeAccent(CodeLoveAccent selected) {
        if (selected == activeAccent) return;
        applyAppearancePreference(PREF_ACCENT, selected.id);
    }

    private void applyAppearancePreference(String key, String selected) {
        // The standalone editor can update its existing views and document in place.
        // Preserve the active notice fallback.
        if (projectNotice == null && editor != null) {
            prefs.edit().putString(key, selected).apply();
            configureTheme(activity);
            refreshWorkspaceAppearance();
            return;
        }

        // Nao recriar o editor caso alguma aba ainda tenha texto nao salvo.
        if (editor != null && editor.hasUnsavedTabs()) {
            toast(activity.getString(R.string.cl_save_tabs_theme));
            return;
        }
        pendingThemeSession = new ThemeSession(
            activeProject == null ? null : activeProject.getAbsolutePath(),
            editor == null ? null : editor.captureThemeTabs(),
            fileDrawerOpen);
        prefs.edit().putString(key, selected).apply();
        // Recria somente a Activity (a engine de jogo permanece isolada).
        // Sem animacao de janela adicional durante a mudanca de aparencia.
        if (activity.getWindow() != null) activity.getWindow().setWindowAnimations(0);
        activity.recreate();
    }

    LinearLayout footerIconButton(int kind, View.OnClickListener listener) {
        LinearLayout button = new LinearLayout(activity);
        button.setGravity(Gravity.CENTER);
        bindAppearance(() -> button.setBackground(box(COLOR_FIELD, 12, false)));
        button.addView(appearanceIcon(kind, () -> COLOR_TEXT),
            new LinearLayout.LayoutParams(dp(20), dp(20)));
        button.setOnClickListener(listener);
        return button;
    }

    private TextView footerGlyphButton(String glyph, View.OnClickListener listener) {
        TextView button = new TextView(activity);
        button.setText(glyph);
        button.setGravity(Gravity.CENTER);
        bindAppearance(() -> button.setTextColor(COLOR_TEXT));
        button.setTextSize(20);
        bindAppearance(() -> button.setBackground(box(COLOR_FIELD, 12, false)));
        button.setOnClickListener(listener);
        return button;
    }

    /** Dica visual por toque longo e descricao para leitores de tela. */
    void setButtonHint(View button, String hint) {
        button.setContentDescription(hint);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            button.setTooltipText(hint);
        }
    }

    LinearLayout.LayoutParams footerButtonParams(boolean first) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (!first) {
            lp.setMargins(dp(8), 0, 0, 0);
        }
        return lp;
    }

    // ------------------------------------------------------------------

    /** Animacao unica para o menu e o toque externo. */
    void setDrawerOpen(boolean opened) {
        if (!opened) files.clearFileSelection();
        if (opened && !fileDrawerOpen) {
            editor.setEditorPopupsSuppressed(true);
            InputMethodManager imm = (InputMethodManager)
                activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        }
        fileDrawerOpen = opened;
        animateDrawerTo(opened ? 1f : 0f);
    }

    private void cancelDrawerAnimation() {
        if (drawerAnimator != null) {
            ValueAnimator old = drawerAnimator;
            drawerAnimator = null;
            old.cancel();
        }
    }

    private float clampDrawer(float progress) {
        return Math.max(0f, Math.min(1f, progress));
    }

    private int currentDrawerWidth() {
        ViewGroup.LayoutParams params = panel.getLayoutParams();
        if (params != null && params.width > 0) return params.width;
        float width = root.getWidth() - insetLeft - insetRight;
        return Math.max(1, Math.min((int) (width * 0.86f), dp(340)));
    }

    /** Desloca o painel sem recalcular o layout nem interromper a rolagem. */
    private void updateDrawerProgress(float progress) {
        drawerProgress = clampDrawer(progress);
        if (!nodeMode && !isVerticalEditor()) return;
        int width = currentDrawerWidth();
        boolean visible = drawerProgress > 0.0001f;
        editor.setEditorPopupsSuppressed(visible || fileDrawerOpen);
        panel.setVisibility(visible ? View.VISIBLE : View.GONE);
        panel.setTranslationX((drawerProgress - 1f) * width);
        drawerScrim.setAlpha(drawerProgress);
        drawerScrim.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void animateDrawerTo(float target) {
        cancelDrawerAnimation();
        target = clampDrawer(target);
        if (Math.abs(drawerProgress - target) < 0.001f) {
            updateDrawerProgress(target);
            return;
        }
        final float destination = target;
        ValueAnimator animation = ValueAnimator.ofFloat(drawerProgress, destination);
        drawerAnimator = animation;
        animation.setInterpolator(new DecelerateInterpolator());
        animation.setDuration(Math.max(120L,
            Math.round(260f * Math.abs(drawerProgress - destination))));
        animation.addUpdateListener(a -> updateDrawerProgress((Float) a.getAnimatedValue()));
        animation.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (drawerAnimator == animation) {
                    drawerAnimator = null;
                    updateDrawerProgress(destination);
                }
            }
        });
        animation.start();
    }

    private void buildSplitDivider() {
        splitDivider = new android.widget.FrameLayout(activity);
        splitDivider.setVisibility(View.GONE);
        splitDivider.setFocusable(true);
        splitDivider.setClickable(true);
        bindLanguage(() -> splitDivider.setContentDescription(
            activity.getString(R.string.cl_resize_panel)));
        splitGrip = new View(activity);
        android.widget.FrameLayout.LayoutParams gripParams =
            new android.widget.FrameLayout.LayoutParams(dp(3), dp(36), Gravity.CENTER);
        splitDivider.addView(splitGrip, gripParams);
        bindAppearance(() -> splitGrip.setBackground(box(COLOR_MUTED, 2, false)));
        splitDivider.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                if (!canResizePanels()) return false;
                splitPointerId = event.getPointerId(0);
                splitDownX = event.getRawX();
                splitStartWidth = displayedPanelWidth;
                splitStartOnLeft = onLeft;
                v.getParent().requestDisallowInterceptTouchEvent(true);
                splitGrip.setBackground(box(COLOR_FOLDER, 2, false));
                return true;
            }
            if (splitPointerId == -1) return false;
            if (action == MotionEvent.ACTION_MOVE) {
                if (!canResizePanels() || splitStartOnLeft != onLeft
                    || event.getPointerCount() != 1) {
                    finishSplitResize();
                    return true;
                }
                float dx = event.getRawX() - splitDownX;
                resizePanelTo(splitStartWidth + Math.round(onLeft ? dx : -dx));
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                || action == MotionEvent.ACTION_POINTER_DOWN) {
                finishSplitResize();
                return true;
            }
            return true;
        });
        splitDivider.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != android.view.KeyEvent.ACTION_DOWN
                || !canResizePanels()) return false;
            int direction;
            if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) direction = -1;
            else if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) direction = 1;
            else return false;
            resizePanelTo(displayedPanelWidth + dp(16) * (onLeft ? direction : -direction));
            saveSplitFraction();
            return true;
        });
        root.addView(splitDivider);
    }

    private int availableSplitWidth() {
        return Math.max(0, root.getWidth() - insetLeft - insetRight - 2 * margin);
    }

    private boolean canResizePanels() {
        return root.getWidth() > 0 && root.getHeight() > 0
            && !nodeMode && !isVerticalEditor() && availableSplitWidth() > 1
            && splitDivider.getVisibility() == View.VISIBLE;
    }

    private int clampPanelWidth(int requested, int available) {
        if (available <= 1) return Math.max(0, available);
        // Preserve at least half of the usable width for the editor.
        int max = Math.min(available / 2, available - Math.min(dp(240), available / 2));
        int min = Math.min(max, Math.max(dp(220), Math.round(available * 0.20f)));
        return Math.max(min, Math.min(max, requested));
    }

    private void resizePanelTo(int requested) {
        int available = availableSplitWidth();
        if (available <= 1) return;
        int next = clampPanelWidth(requested, available);
        if (next == displayedPanelWidth) return;
        landscapePanelFraction = (float) next / available;
        applyLayout();
    }

    private void saveSplitFraction() {
        if (landscapePanelFraction >= 0f) {
            prefs.edit().putFloat(PREF_PANEL_FRACTION, landscapePanelFraction).apply();
        }
    }

    private void finishSplitResize() {
        splitPointerId = -1;
        splitGrip.setBackground(box(COLOR_MUTED, 2, false));
        splitDivider.getParent().requestDisallowInterceptTouchEvent(false);
        saveSplitFraction();
    }

    private void refreshImeOcclusion() {
        if (disposed || root.getHeight() <= 0) return;
        int next = Math.max(insetBottom, reportedImeBottom);
        if (android.os.Build.VERSION.SDK_INT < 30) {
            root.getWindowVisibleDisplayFrame(visibleWindow);
            root.getLocationOnScreen(rootScreenLocation);
            if (!visibleWindow.isEmpty()) {
                int covered = Math.max(0,
                    rootScreenLocation[1] + root.getHeight() - visibleWindow.bottom);
                // Use actual overlap on old Android, avoiding double subtraction
                // when adjustResize has already shortened the content view.
                next = Math.max(insetBottom, covered);
            }
        }
        if (next != insetBottomIme) {
            insetBottomIme = next;
            applyLayout();
        }
    }

    private void updateNodeModeButton() {
        if (nodeModeButton == null) return;
        nodeModeButton.setBackground(box(COLOR_FIELD, 10, nodeMode));
        nodeModeButton.setSelected(nodeMode);
        nodeModeIcon.setKind(nodeMode ? WorkspaceIconView.CODE : WorkspaceIconView.NODE);
        nodeModeIcon.setAppearanceColor(nodeMode ? COLOR_FOLDER : COLOR_TEXT);
        setButtonHint(nodeModeButton, activity.getString(nodeMode
                ? R.string.cl_node_exit : R.string.cl_node_enter));
    }

    void setNodeMode(boolean enabled) {
        setNodeMode(enabled, false);
    }

    void setNodeMode(boolean enabled, boolean warningAccepted) {
        setNodeMode(enabled, warningAccepted, null);
    }

    void setNodeMode(boolean enabled, boolean warningAccepted, Runnable afterSwitch) {
        if (disposed || editor == null
                || activity.isFinishing() || activity.isDestroyed()) return;
        if (files.isBatchInProgress() || playback.isPlaying() || playback.isPreparing() || projects.isImporting()) return;
        if (nodeMode == enabled) {
            if (afterSwitch != null) afterSwitch.run();
            return;
        }
        if (editor.hasUnsavedTabs() || editor.hasUnsavedNodeGraphs())
            editor.refreshMissingTabsBeforeSwitch();
        if (enabled && editor.hasUnsavedTabs()) {
            CodeLoveNotice.show(activity, R.string.cl_save_before_switch);
            return;
        }
        if (enabled && !warningAccepted && !prefs.getBoolean("node_warning_ownership_dismissed", false)) {
            CodeLoveModal.nodeWarning(activity, remember -> {
                if (disposed || nodeMode || playback.isPlaying() || playback.isPreparing() || projects.isImporting()
                        || activity.isFinishing() || activity.isDestroyed()) return;
                if (remember) prefs.edit().putBoolean("node_warning_ownership_dismissed", true).apply();
                setNodeMode(true, true, afterSwitch);
            });
            return;
        }
        if (!enabled && editor.hasUnsavedNodeGraphs()) {
            CodeLoveModal.confirm(activity, activity.getString(R.string.cl_node_unsaved),
                    activity.getString(R.string.cl_node_discard_warning),
                    activity.getString(R.string.cl_node_discard_exit), () -> {
                        if (!nodeMode || playback.isPlaying() || playback.isPreparing() || projects.isImporting()) return;
                        editor.discardNodeChanges();
                        setNodeMode(false, true, afterSwitch);
                    }, () -> {});
            return;
        }
        files.clearFileSelection();
        cancelDrawerAnimation();
        fileDrawerOpen = false;
        drawerProgress = 0f;
        if (enabled) {
            orientationBeforeNode = activity.getRequestedOrientation();
            nodeMode = true;
            editor.setNodeMode(true);
            activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } else {
            nodeMode = false;
            editor.setNodeMode(false);
            activity.setRequestedOrientation(orientationBeforeNode);
        }
        updateNodeModeButton();
        updateProjectActionsForMode();
        applyLayout();
        if (afterSwitch != null) afterSwitch.run();
    }

    private void updateProjectActionsForMode() {
        for (View action : new View[]{projectExportButton, projectSettingsButton}) {
            if (action == null) continue;
            action.setEnabled(!nodeMode);
            action.setClickable(!nodeMode);
            action.setFocusable(!nodeMode);
            action.setAlpha(nodeMode ? 0.4f : 1f);
        }
    }

    boolean isVerticalEditor() {
        // IME resizing can make a portrait content area wider than it is tall.
        // Use configuration, not the temporary dimensions of the editor.
        int orientation = activity instanceof EditorActivity
                ? ((EditorActivity) activity).windowOrientation()
                : activity.getResources().getConfiguration().orientation;
        if (orientation == Configuration.ORIENTATION_PORTRAIT) return true;
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) return false;
        return "portrait".equals(prefs.getString(PREF_WORKSPACE_ORIENTATION, ""));
    }

    void applyLayout() {
        if (disposed) return;
        boolean verticalMode = isVerticalEditor();
        boolean overlayDrawer = verticalMode || nodeMode;
        if (editor != null) {
            // As abas funcionam em ambas as orientacoes do editor Java;
            // o menu hamburguer e exclusivo do vertical.
            editor.setTabsOrientation(verticalMode);
            editor.setNodeLandscapeAvailable(!verticalMode);
        }
        if (!overlayDrawer) {
            fileDrawerOpen = false;
            cancelDrawerAnimation();
            drawerProgress = 0f;
            editor.setEditorPopupsSuppressed(false);
        }
        boolean panelShown = !overlayDrawer || fileDrawerOpen;
        if (movePanelButton != null) {
            movePanelButton.setVisibility(overlayDrawer ? View.GONE : View.VISIBLE);
        }

        int sideInset = onLeft ? insetLeft : insetRight;
        if (ui != null) {
            ui.topInset = insetTop;
            ui.updateTextViewportInsets(insetLeft, insetTop, insetRight, insetBottomIme);
        }

        float baseW = root.getWidth() - insetLeft - insetRight;

        // Horizontal: keep the original default until the user resizes.
        // Portrait: keep the existing overlaid file drawer.
        int available = availableSplitWidth();
        int effectivePanelWidth = panelWidth;
        if (!overlayDrawer && available > 1) {
            int requested = landscapePanelFraction >= 0f
                ? Math.round(available * landscapePanelFraction) : panelWidth;
            effectivePanelWidth = clampPanelWidth(requested, available);
            displayedPanelWidth = effectivePanelWidth;
        }
        int cursor = sideInset;
        int panelOffset = 0;
        int editorOffset = 0;
        int reserved = 0;

        if (panelShown && !overlayDrawer) {
            panelOffset = cursor + margin;
            cursor += margin + effectivePanelWidth + margin;
            reserved = cursor - sideInset;
        }

        int editorWidth = ViewGroup.LayoutParams.MATCH_PARENT;
        if (overlayDrawer) {
            editorOffset = 0;
            editorWidth = baseW > 0f
                ? Math.max(0, (int) baseW)
                : ViewGroup.LayoutParams.MATCH_PARENT;
        } else {
            editorOffset = panelShown ? cursor : sideInset;
            if (baseW > 0f) {
                editorWidth = Math.max(0,
                    (int) baseW - (editorOffset - sideInset));
            }
        }

        RelativeLayout.LayoutParams placeholderLp = new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        placeholderLp.topMargin = insetTop;
        placeholderLp.bottomMargin = insetBottomIme;
        placeholderLp.leftMargin = insetLeft + (!overlayDrawer && onLeft ? reserved : 0);
        placeholderLp.rightMargin = insetRight + (!overlayDrawer && !onLeft ? reserved : 0);
        placeholder.setLayoutParams(placeholderLp);

        if (overlayDrawer) {
            int drawerWidth = Math.max(0, Math.min((int) (baseW * 0.86f), dp(340)));
            RelativeLayout.LayoutParams panelLp = new RelativeLayout.LayoutParams(
                drawerWidth, ViewGroup.LayoutParams.MATCH_PARENT);
            panelLp.addRule(RelativeLayout.ALIGN_PARENT_LEFT);
            panelLp.leftMargin = insetLeft;
            panelLp.rightMargin = insetRight;
            panelLp.topMargin = insetTop;
            panelLp.bottomMargin = insetBottomIme;
            panel.setLayoutParams(panelLp);
        } else {
            RelativeLayout.LayoutParams panelLp = new RelativeLayout.LayoutParams(
                effectivePanelWidth, ViewGroup.LayoutParams.MATCH_PARENT);
            panelLp.addRule(onLeft
                ? RelativeLayout.ALIGN_PARENT_LEFT : RelativeLayout.ALIGN_PARENT_RIGHT);
            panelLp.topMargin = insetTop;
            panelLp.bottomMargin = insetBottomIme;
            if (onLeft) {
                panelLp.leftMargin = panelOffset - margin;
            } else {
                panelLp.rightMargin = panelOffset - margin;
            }
            panel.setLayoutParams(panelLp);
        }
        // O painel da Activity de edicao vertical e posicionado por translacao.
        // Nao alternar a visibilidade aqui durante o arraste.
        if (!overlayDrawer) {
            panel.setTranslationX(0f);
            panel.setVisibility(panelShown ? View.VISIBLE : View.GONE);
        }
        RelativeLayout.LayoutParams scrimLp = new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        scrimLp.leftMargin = insetLeft;
        scrimLp.rightMargin = insetRight;
        scrimLp.topMargin = insetTop;
        scrimLp.bottomMargin = insetBottomIme;
        drawerScrim.setLayoutParams(scrimLp);
        if (overlayDrawer) {
            updateDrawerProgress(drawerProgress);
        } else {
            drawerScrim.setAlpha(1f);
            drawerScrim.setVisibility(View.GONE);
        }

        RelativeLayout.LayoutParams editorLp = new RelativeLayout.LayoutParams(
            editorWidth, ViewGroup.LayoutParams.MATCH_PARENT);
        editorLp.addRule(overlayDrawer || onLeft
            ? RelativeLayout.ALIGN_PARENT_LEFT : RelativeLayout.ALIGN_PARENT_RIGHT);
        editorLp.topMargin = insetTop;
        editorLp.bottomMargin = insetBottomIme;
        if (overlayDrawer || onLeft) {
            editorLp.leftMargin = overlayDrawer ? insetLeft + editorOffset : editorOffset;
        } else {
            editorLp.rightMargin = editorOffset;
        }
        editorView.setLayoutParams(editorLp);
        editorView.setVisibility(View.VISIBLE);

        if (overlayDrawer || available <= 1) {
            if (splitPointerId != -1) finishSplitResize();
            splitDivider.setVisibility(View.GONE);
        } else {
            RelativeLayout.LayoutParams splitLp = new RelativeLayout.LayoutParams(
                2 * margin, ViewGroup.LayoutParams.MATCH_PARENT);
            splitLp.addRule(onLeft ? RelativeLayout.ALIGN_PARENT_LEFT
                : RelativeLayout.ALIGN_PARENT_RIGHT);
            splitLp.topMargin = insetTop;
            splitLp.bottomMargin = insetBottomIme;
            if (onLeft) splitLp.leftMargin = insetLeft + effectivePanelWidth;
            else splitLp.rightMargin = insetRight + effectivePanelWidth;
            splitDivider.setLayoutParams(splitLp);
            splitDivider.setVisibility(View.VISIBLE);
        }

    }

    // ------------------------------------------------------------------
    // Arvore de arquivos
    // ------------------------------------------------------------------

    static boolean sameFile(File a, File b) {
        return a.getAbsolutePath().equals(b.getAbsolutePath());
    }

    void toast(String message) {
        CodeLoveNotice.show(activity, message);
    }

    /**
     * Aviso persistente do CodeLove para erros de selecao de projeto.
     * O texto pode ter qualquer tamanho pratico: a area central rola quando
     * ultrapassa a altura disponivel do painel.
     */
    void showProjectNotice(String message) {
        showNotice(activity.getString(R.string.cl_project_add_failure), message);
    }

    private void showNotice(String titleText, String message) {
        if (projectNotice != null) {
            root.removeView(projectNotice);
            projectNotice = null;
        }

        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(box(COLOR_PANEL, 18, true));
        sheet.setPadding(dp(16), dp(14), dp(16), dp(12));
        sheet.setElevation(dp(12));

        TextView title = new TextView(activity);
        title.setText(titleText);
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        sheet.addView(title, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView messageScroll = new ScrollView(activity);
        messageScroll.setFillViewport(false);
        messageScroll.setVerticalScrollBarEnabled(true);
        TextView body = new TextView(activity);
        body.setText(message == null ? activity.getString(R.string.cl_unexpected_error) : message);
        body.setTextColor(COLOR_MUTED);
        body.setTextSize(13);
        body.setLineSpacing(dp(2), 1.0f);
        body.setTextIsSelectable(true);
        body.setPadding(0, dp(9), dp(4), dp(9));
        messageScroll.addView(body, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams messageLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        messageLp.setMargins(0, dp(2), 0, dp(10));
        sheet.addView(messageScroll, messageLp);

        View divider = new View(activity);
        divider.setBackgroundColor(COLOR_BORDER);
        sheet.addView(divider, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0, dp(10), 0, 0);

        TextView retry = new TextView(activity);
        retry.setText(activity.getString(R.string.cl_select_again));
        retry.setTextColor(actionText(COLOR_FOLDER));
        retry.setTextSize(13);
        retry.setGravity(Gravity.CENTER);
        retry.setBackground(box(actionBackground(COLOR_FOLDER), 10, false));
        retry.setPadding(dp(12), 0, dp(12), 0);
        actions.addView(retry, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));
        retry.setOnClickListener(v -> {
            dismissProjectNotice();
            projects.addExistingProject();
        });
        sheet.addView(actions);

        // Comeca com largura disponivel e ajusta a largura final depois que
        // o layout raiz tiver sido medido (root.getWidth() pode ser zero no inicio).
        RelativeLayout.LayoutParams sheetLp = new RelativeLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sheetLp.addRule(RelativeLayout.CENTER_IN_PARENT);
        sheetLp.setMargins(dp(16), dp(12), dp(16), dp(12));
        projectNotice = sheet;
        root.addView(sheet, sheetLp);
        sheet.bringToFront();
        root.post(() -> {
            if (projectNotice != sheet) return;
            int rootWidth = root.getWidth();
            if (rootWidth <= 0) {
                rootWidth = activity.getWindow().getDecorView().getWidth();
            }
            if (rootWidth <= 0) {
                rootWidth = activity.getResources().getDisplayMetrics().widthPixels;
            }
            int availableWidth = Math.max(dp(1), rootWidth - dp(32));
            int sheetWidth = Math.min(availableWidth, dp(360));
            RelativeLayout.LayoutParams measuredLp =
                (RelativeLayout.LayoutParams) sheet.getLayoutParams();
            measuredLp.width = sheetWidth;
            measuredLp.leftMargin = 0;
            measuredLp.rightMargin = 0;
            sheet.setLayoutParams(measuredLp);
        });
    }

    void dismissProjectNotice() {
        if (projectNotice != null) {
            root.removeView(projectNotice);
            projectNotice = null;
        }
    }

    static void handleActivityResult(Activity activity, int requestCode,
                                     int resultCode, Intent data) {
        if (requestCode == WorkspaceProjects.REQUEST_LEGACY_RECOVERY_TREE) {
            Workspace workspace = currentInstance;
            if (workspace != null && workspace.activity == activity && !workspace.disposed)
                workspace.projects.handleLegacyRecoveryResult(resultCode, data);
            return;
        }
        if (requestCode == WorkspaceProjects.REQUEST_STORAGE_SETTINGS) {
            handleStoragePermissionResult(activity);
            return;
        }
        if (requestCode == WorkspaceProjects.REQUEST_IMPORT_LOVE_FILE || requestCode == WorkspaceProjects.REQUEST_IMPORT_LOVE_DESTINATION) {
            Workspace workspace = currentInstance;
            if (workspace != null && workspace.activity == activity && !workspace.disposed) {
                workspace.projects.handleLoveImportResult(requestCode, resultCode, data);
            }
            return;
        }
        // Signing controls exist only in the editor flavor.
        if (!BuildConfig.FLAVOR.startsWith("embed")) {
            try {
                Class<?> type = Class.forName("org.love2d.android.GameSigningKeyUi");
                java.lang.reflect.Method handler = type.getDeclaredMethod(
                    "handleResult", Activity.class, int.class, int.class, Intent.class);
                handler.setAccessible(true);
                if ((Boolean) handler.invoke(null, activity, requestCode, resultCode, data)) {
                    return;
                }
            } catch (ReflectiveOperationException e) {
                Log.w(TAG, "Signing key result handler unavailable", e);
            }
        }
        if (GameExportDialog.handleIconResult(activity, requestCode, resultCode, data)) return;
        if (GameExportPackage.handleResult(activity, requestCode, resultCode, data)) return;
        if (!BuildConfig.FLAVOR.startsWith("embed")) {
            try {
                Class<?> type = Class.forName("org.love2d.android.GameExportApk");
                java.lang.reflect.Method handler = type.getDeclaredMethod(
                    "handleResult", Activity.class, int.class, int.class, Intent.class);
                handler.setAccessible(true);
                if ((Boolean) handler.invoke(null, activity, requestCode, resultCode, data)) {
                    return;
                }
            } catch (ReflectiveOperationException e) {
                Log.w(TAG, "APK result handler unavailable", e);
            }
        }
    }

    static void handleStoragePermissionResult(Activity activity) {
        Workspace workspace = currentInstance;
        if (workspace != null && workspace.activity == activity && !workspace.disposed)
            workspace.projects.storagePermissionResult();
    }

    static boolean isInside(File file, File dir) {
        String f = file.getAbsolutePath();
        String d = dir.getAbsolutePath();
        return f.equals(d) || f.startsWith(d + File.separator);
    }

    private void saveCurrentFile() {
        if (editor == null || !editor.isOpen() || !editor.saveNow()) return;
        if (saveIcon != null) saveIcon.setKind(WorkspaceIconView.CHECK);
    }

    /** Nunca gravar arquivos indiretamente ao executar ou reiniciar o jogo. */
    boolean editorChangesAreSaved(int messageId) {
        if (editor != null && editor.hasUnsavedTabs()) {
            toast(activity.getString(messageId));
            return false;
        }
        return true;
    }

    void updatePlayButton() {
        int kind = playback.isPlaying() ? WorkspaceIconView.PAUSE : WorkspaceIconView.PLAY;
        if (headerPlayIcon != null) headerPlayIcon.setKind(kind);
        if (panelPlayIcon != null) panelPlayIcon.setKind(kind);
        // Play sempre legivel e clicavel; sem projeto, o clique orienta
        // o usuario em vez de ficar escuro e ignorar o toque.
        if (headerPlayButton != null) {
            headerPlayButton.setEnabled(true);
            headerPlayButton.setAlpha(1f);
        }
        if (panelPlayButton != null) {
            panelPlayButton.setEnabled(true);
            panelPlayButton.setAlpha(1f);
        }
    }


    /** Guarda onde voce parou: projeto aberto, arquivo no editor e lado do painel. */
    void saveState() {
        prefs.edit()
            .putString("project", activeProject == null ? "" : activeProject.getAbsolutePath())
            .putString("file", (editor != null && editor.isOpen()) ? editor.getFile().getAbsolutePath() : "")
            .putBoolean("panel_left", onLeft)
            .apply();
    }

    /** Ao abrir o app, volta para o projeto e o arquivo em que voce estava. */
    private void restoreState() {
        String projectPath = prefs.getString("project", "");
        String filePath = prefs.getString("file", "");
        if (projectPath.isEmpty() || gamesDir == null) {
            return;
        }
        File project = new File(projectPath);
        if (!project.isDirectory() || sameFile(project, gamesDir) || !isInside(project, gamesDir)) {
            return;
        }
        projects.selectProject(project);
    }

    private volatile boolean disposed = false;

    /** Aviso que cobre a area do jogo enquanto nenhum projeto estiver aberto. */
    private LinearLayout buildPlaceholder() {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        bindAppearance(() -> box.setBackgroundColor(COLOR_OUTER));
        box.setClickable(true); // nao deixa o toque passar para o jogo escondido
        box.setVisibility(activeProject == null ? View.VISIBLE : View.GONE);

        TextView title = new TextView(activity);
        bindLanguage(() -> title.setText(activity.getString(R.string.cl_none_selected)));
        bindAppearance(() -> title.setTextColor(COLOR_TEXT));
        title.setTextSize(18);
        title.setGravity(Gravity.CENTER);
        box.addView(title);

        TextView hint = new TextView(activity);
        bindLanguage(() -> hint.setText(activity.getString(R.string.cl_select_project_hint)));
        bindAppearance(() -> hint.setTextColor(COLOR_MUTED));
        hint.setTextSize(14);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(6), 0, 0);
        box.addView(hint);
        return box;
    }


    View buildMovePanelButton() {
        movePanelButton = footerGlyphButton("\u21C4", v -> {
            onLeft = !onLeft;
            applyLayout();
            saveState();
        });
        bindLanguage(() -> setButtonHint(movePanelButton, activity.getString(R.string.cl_move_panel)));
        return movePanelButton;
    }

    File project() { return activeProject; }
    ProjectStorage storage() { return activeProjectStorage; }
    CodeEditor editor() { return editor; }
    OverlayUi overlay() { return ui; }
    boolean isDisposed() { return disposed; }
    boolean isCurrent() { return currentInstance == this; }
    boolean isNodeMode() { return nodeMode; }
    TextView projectTitle() { return projectTitle; }
    LinearLayout placeholder() { return placeholder; }
    WorkspaceIconView saveIcon() { return saveIcon; }
    void setProjectFile(File file) { activeProject = file; }
    private void updateSceneButton() {
        if (sceneButton != null) sceneButton.setVisibility(storage() != null && storage().isLocal()
                ? View.VISIBLE : View.GONE);
    }
    void setProjectStorage(ProjectStorage storage) {
        activeProjectStorage = storage;
        updateSceneButton();
    }
}
