// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

/*
 * CodeLove - editor de codigo.
 *
 * Abre arquivos de texto, mostra numeros de linha e cores (Lua).
 * Usa o motor Sora; as gravacoes sao controladas pelo Workspace.
 *
 * Baseado no LOVE para Android (licenca zlib). Versao alterada.
 */

package org.love2d.android;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.content.res.ColorStateList;
import android.graphics.drawable.RippleDrawable;
import android.widget.ImageButton;

import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.Map;
import java.util.Locale;

import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

final class CodeEditor {
    interface Storage {
        String readText(File file, long maxBytes) throws IOException;
        boolean writeText(File file, String text);
    }

    interface Listener {
        /** Chamado quando o usuario altera o texto do editor. */
        void onEdited();

        /** Chamado depois que o arquivo foi gravado no disco. */
        void onSaved(File file);
        void onNodeMetadataChanged();

        /** Chamado quando o editor foi fechado. */
        void onClosed();
        void onFilesRequested();
        void onActiveTabChanged();

    }

    private static final String TAG = "CodeLove";
    private static final long MAX_BYTES = 512L * 1024L;

    private final Activity activity;
    private final OverlayUi ui;
    private final Listener listener;
    private final EditorRecoveryStore recovery;
    private boolean recoveryFailureNotified;
    private boolean draftScheduled;
    private final Runnable draftCheckpoint = () -> {
        draftScheduled = false;
        snapshotActiveTab();
    };
    private Storage storage;
    private final LinearLayout view;
    private final LinearLayout header;
    private final TextView title;
    private final TextView nodeExperimental;
    private final android.widget.FrameLayout nodeHelp;
    private final WorkspaceIconView nodeHelpIcon;
    private final LinearLayout emptyState;
    private final View footerDivider;
    private final CodeLoveFindBar findBar;
    private final View headerDivider;
    private final TextView closeButton;
    private final TextView emptyTitle;
    private final TextView filesMenuButton;
    private final HorizontalScrollView tabsScroller;
    private final LinearLayout tabsRow;
    private final LinkedHashMap<String, TabState> openTabs = new LinkedHashMap<>();
    private boolean verticalTabsLayout;
    private boolean tabsLayoutInitialized;
    private final TextView emptyHint;
    private final TextView readOnlyNotice;
    private final android.widget.ScrollView traditionalFilePanel;
    private final WorkspaceIconView traditionalFileIcon;
    private final TextView traditionalFileTitle, traditionalFileDetail, viewTraditionalCode;
    private boolean showingTraditionalCode;
    private boolean textReadOnly;
    private boolean editorPopupsSuppressed;
    private final io.github.rosemoe.sora.widget.CodeEditor soraInput;
    private final CodeLoveParameterHints soraParameterHints;
    private final CodeLoveLuaDiagnostics luaDiagnostics;
    private final CodeLoveLuaOutdent soraOutdent;
    private final CodeLovePairedDeletion soraPairedDeletion;
    private final CodeLoveClosingOvertype soraClosingOvertype;
    private final LinearLayout footer;
    private final View footerSpacer;
    private final android.widget.FrameLayout undoButton, redoButton;
    private final WorkspaceIconView undoIcon, redoIcon;
    private final Runnable refreshHistory = this::updateHistoryControls;
    private final NodeEditorView nodeEditor;
    private boolean nodeMode;

    /** Estado de uma aba enquanto outro arquivo e editado. */
    private static final class TabState {
        final File file;
        final Storage storage;
        final EditorRecoveryStore.Target recoveryTarget;
        String lastCheckpoint;
        String text;
        String original;
        boolean dirty;
        boolean hasNodeDiagram;
        boolean nodeMetadataUnavailable;
        int selection;
        int scrollY;
        TabState(File file, Storage storage, String text) {
            this.file = file;
            this.storage = storage;
            this.recoveryTarget = recoveryTargetFor(storage, file);
            this.text = text;
            this.original = text;
            if (storage instanceof ProjectStorage && file.getName().toLowerCase(Locale.ROOT).endsWith(".lua")) {
                hasNodeDiagram = ((ProjectStorage) storage).nodeDiagramNames(file.getParentFile())
                        .contains(file.getName());
            }
        }
    }

    /** Copia temporaria dos textos/cursores, sem referencia a Activity ou armazenamento anterior. */
    static final class ThemeTab {
        final File file;
        final String text;
        final String original;
        final int selection;
        final int scrollY;
        ThemeTab(TabState tab) {
            file = tab.file;
            text = tab.text;
            original = tab.original;
            selection = tab.selection;
            scrollY = tab.scrollY;
        }
    }

    static final class ThemeTabs {
        final ArrayList<ThemeTab> tabs;
        final File activeFile;
        ThemeTabs(ArrayList<ThemeTab> tabs, File activeFile) {
            this.tabs = tabs;
            this.activeFile = activeFile;
        }
    }

    private File file;           // arquivo aberto (nulo se nenhum)
    private String originalText; // conteudo lido na abertura, usado para detectar conflito externo
    private boolean dirty;       // tem alteracao ainda nao gravada no arquivo original
    private boolean saveFailureNotified; // evita repetir o mesmo aviso a cada tentativa
    private boolean loading;     // true enquanto trocamos o texto por codigo
    private boolean highlightLua; // arquivo .lua usa linguagem e ajudas especificas
    CodeEditor(Activity activity, OverlayUi ui, Listener listener) {
        this.activity = activity;
        this.ui = ui;
        this.listener = listener;
        this.recovery = new EditorRecoveryStore(new File(activity.getNoBackupFilesDir(), EditorRecoveryStore.DIRECTORY));

        view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        // O editor acompanha os paineis: superficie retangular, sem moldura
        // arredondada ou borda externa. O espacamento interno do conteudo permanece.
        view.setBackground(box(Workspace.COLOR_PANEL, 0, false));
        view.setPadding(dp(12), dp(12), dp(12), dp(12));

        // ---- cabecalho: nome do arquivo e controle de arquivos ----
        header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        filesMenuButton = new TextView(activity);
        filesMenuButton.setText("\u2630");
        filesMenuButton.setTextColor(Workspace.COLOR_TEXT);
        filesMenuButton.setTextSize(24);
        filesMenuButton.setGravity(Gravity.CENTER);
        filesMenuButton.setContentDescription(activity.getString(R.string.cl_open_files));
        filesMenuButton.setBackground(box(Workspace.COLOR_FIELD, 10, false));
        filesMenuButton.setVisibility(View.GONE);
        filesMenuButton.setOnClickListener(v -> listener.onFilesRequested());
        LinearLayout.LayoutParams menuLp = new LinearLayout.LayoutParams(dp(42), dp(40));
        menuLp.setMargins(0, 0, dp(10), 0);
        header.addView(filesMenuButton, menuLp);

        title = new TextView(activity);
        title.setTextColor(Workspace.COLOR_TEXT);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        // The weighted title leaves room for both mode and Play controls.
        nodeExperimental = new TextView(activity);
        nodeExperimental.setText(R.string.cl_node_session);
        nodeExperimental.setTextSize(10);
        nodeExperimental.setSingleLine(true);
        nodeExperimental.setTextColor(Workspace.COLOR_FOLDER);
        nodeExperimental.setPadding(dp(6), 0, dp(4), 0);
        nodeExperimental.setVisibility(View.GONE);
        header.addView(nodeExperimental, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        nodeHelp = new android.widget.FrameLayout(activity);
        nodeHelpIcon = new WorkspaceIconView(activity, WorkspaceIconView.INFO, Workspace.COLOR_TEXT);
        nodeHelpIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        nodeHelp.addView(nodeHelpIcon, new android.widget.FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        nodeHelp.setBackground(box(Workspace.COLOR_FIELD, 10, false));
        nodeHelp.setContentDescription(activity.getString(R.string.cl_node_help_title));
        nodeHelp.setFocusable(true);
        nodeHelp.setVisibility(View.GONE);
        nodeHelp.setOnClickListener(v -> CodeLoveModal.nodeHelp(activity));
        addHeaderControl(nodeHelp, 36, 4);

        // ---- rodape: expandir e fechar (ficam perto dos dedos) ----
        footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);

        // Reserva o espaco entre os controles do projeto e o botao de fechar.
        footerSpacer = new View(activity);
        footer.addView(footerSpacer, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        undoIcon = new WorkspaceIconView(activity, WorkspaceIconView.UNDO, Workspace.COLOR_TEXT);
        redoIcon = new WorkspaceIconView(activity, WorkspaceIconView.REDO, Workspace.COLOR_TEXT);
        undoButton = historyButton(undoIcon, R.string.cl_editor_undo);
        redoButton = historyButton(redoIcon, R.string.cl_editor_redo);
        undoButton.setOnClickListener(v -> runHistoryAction(false));
        redoButton.setOnClickListener(v -> runHistoryAction(true));
        undoButton.setEnabled(false);
        redoButton.setEnabled(false);
        footer.addView(undoButton, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout.LayoutParams redoParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        redoParams.leftMargin = dp(6);
        footer.addView(redoButton, redoParams);
        closeButton = new TextView(activity);
        TextView close = closeButton;
        close.setText("\u00D7");
        close.setGravity(Gravity.CENTER);
        close.setTextColor(Workspace.COLOR_TEXT);
        close.setTextSize(24);
        close.setBackground(box(Workspace.COLOR_FIELD, 12, false));
        close.setOnClickListener(v -> close());
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(dp(52), dp(44));
        closeParams.leftMargin = dp(6);
        footer.addView(close, closeParams);

        view.addView(header, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Abas representam apenas os arquivos abertos, nao todos de uma pasta.
        tabsRow = new LinearLayout(activity);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setGravity(Gravity.CENTER_VERTICAL);
        tabsScroller = new HorizontalScrollView(activity);
        tabsScroller.setHorizontalScrollBarEnabled(false);
        // Faixa de abas integrada ao painel, sem o preto quase absoluto.
        tabsScroller.setBackgroundColor(Workspace.isLightTheme()
            ? Workspace.COLOR_FIELD : 0xFF1B1E2A);
        tabsScroller.addView(tabsRow, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tabsScroller.setVisibility(View.GONE);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        tabsLp.setMargins(0, dp(8), 0, 0);
        view.addView(tabsScroller, tabsLp);
        headerDivider = new View(activity);
        View divider = headerDivider;
        divider.setBackgroundColor(Workspace.COLOR_BORDER);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        dividerLp.setMargins(0, dp(10), 0, dp(6));
        view.addView(divider, dividerLp);

        readOnlyNotice = new TextView(activity);
        readOnlyNotice.setTextSize(12);
        readOnlyNotice.setTextColor(Workspace.COLOR_MUTED);
        readOnlyNotice.setPadding(dp(6), 0, dp(6), dp(6));
        readOnlyNotice.setVisibility(View.GONE);
        view.addView(readOnlyNotice, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Sora gerencia a edicao, os numeros de linha, a selecao e a rolagem.
        soraInput = new io.github.rosemoe.sora.widget.CodeEditor(activity);
        // Keep blinking, but move the caret immediately with each edit.
        soraInput.setCursorAnimationEnabled(false);
        soraInput.setTypefaceText(Typeface.MONOSPACE);
        soraInput.setTextSize(13f);
        // Desativa apenas o zoom com dois dedos; rolagens seguem nativas.
        soraInput.setScalable(false);
        soraInput.setTabWidth(4);
        // Mantem o recuo em quatro espacos e permite apagar um nivel
        // por Backspace no inicio da linha. Sem TextWatcher legado.
        soraInput.getProps().autoIndent = true;
        soraInput.getProps().symbolPairAutoCompletion = true;
        soraInput.getProps().deleteMultiSpaces = 4;
        soraInput.getProps().deleteEmptyLineFast = false;
        soraInput.setWordwrap(false);
        soraInput.setLineNumberEnabled(true);
        // O Sora desenha um divisor vertical padrao ao lado da numeracao.
        // Remove somente essa linha, mantendo os numeros e sua coluna.
        soraInput.setDividerWidth(0f);
        soraInput.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        applySoraAppearance();
        // Restaura o design compacto do autocomplete do CodeLove sobre
        // o mecanismo de sugestoes do Sora, sem acionar o EditText legado.
        soraInput.replaceComponent(
            io.github.rosemoe.sora.widget.component.EditorAutoCompletion.class,
            new CodeLoveCompletionWindow(soraInput));
        soraParameterHints = new CodeLoveParameterHints(activity, soraInput);
        luaDiagnostics = new CodeLoveLuaDiagnostics(activity, soraInput);
        soraOutdent = new CodeLoveLuaOutdent(soraInput);
        soraPairedDeletion = new CodeLovePairedDeletion(soraInput);
        soraClosingOvertype = new CodeLoveClosingOvertype(soraInput);
        soraInput.subscribeAlways(io.github.rosemoe.sora.event.ContentChangeEvent.class,
            event -> {
                // Sora may update its history pointer after dispatching the text event.
                soraInput.removeCallbacks(refreshHistory);
                soraInput.post(refreshHistory);
                if (loading || file == null || event.getAction()
                    == io.github.rosemoe.sora.event.ContentChangeEvent.ACTION_SET_NEW_TEXT) {
                    return;
                }
                boolean firstDirty = !dirty;
                dirty = true;
                saveFailureNotified = false;
                if (firstDirty) renderTabStrip();
                listener.onEdited();
                if (!draftScheduled) {
                    draftScheduled = true;
                    soraInput.postDelayed(draftCheckpoint, 1000L);
                }
            });
        view.addView(soraInput, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        view.addView(luaDiagnostics.getStatusView(), new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Tela inicial do modo vertical, sem criar nenhum arquivo ficticio.
        emptyState = new LinearLayout(activity);
        emptyState.setOrientation(LinearLayout.VERTICAL);
        emptyState.setGravity(Gravity.CENTER);
        emptyState.setPadding(dp(24), dp(24), dp(24), dp(24));
        emptyTitle = new TextView(activity);
        emptyTitle.setText(activity.getString(R.string.cl_empty_open));
        emptyTitle.setTextColor(Workspace.COLOR_TEXT);
        emptyTitle.setTextSize(18);
        emptyTitle.setTypeface(Typeface.DEFAULT_BOLD);
        emptyTitle.setGravity(Gravity.CENTER);
        emptyState.addView(emptyTitle, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        emptyHint = new TextView(activity);
        emptyHint.setText(activity.getString(R.string.cl_empty_hint));
        emptyHint.setTextColor(Workspace.COLOR_MUTED);
        emptyHint.setTextSize(13);
        emptyHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams emptyHintLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        emptyHintLp.topMargin = dp(10);
        emptyState.addView(emptyHint, emptyHintLp);
        emptyState.setVisibility(View.GONE);
        view.addView(emptyState, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // An ordinary Lua has no visual graph. Explain ownership before showing its source.
        traditionalFilePanel = new android.widget.ScrollView(activity);
        traditionalFilePanel.setFillViewport(true);
        traditionalFilePanel.setVisibility(View.GONE);
        LinearLayout traditionalContent = new LinearLayout(activity);
        traditionalContent.setOrientation(LinearLayout.VERTICAL);
        traditionalContent.setGravity(Gravity.CENTER);
        traditionalContent.setPadding(dp(20), dp(10), dp(20), dp(10));
        traditionalFileIcon = new WorkspaceIconView(activity, WorkspaceIconView.CODE, Workspace.COLOR_MUTED);
        traditionalFileIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        traditionalContent.addView(traditionalFileIcon, new LinearLayout.LayoutParams(dp(34), dp(34)));
        traditionalFileTitle = new TextView(activity);
        traditionalFileTitle.setTextSize(17);
        traditionalFileTitle.setTypeface(Typeface.DEFAULT_BOLD);
        traditionalFileTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams traditionalTitleParams = new LinearLayout.LayoutParams(-1, -2);
        traditionalTitleParams.topMargin = dp(8);
        traditionalContent.addView(traditionalFileTitle, traditionalTitleParams);
        traditionalFileDetail = new TextView(activity);
        traditionalFileDetail.setTextSize(13);
        traditionalFileDetail.setGravity(Gravity.CENTER);
        traditionalFileDetail.setMaxWidth(dp(460));
        LinearLayout.LayoutParams traditionalDetailParams = new LinearLayout.LayoutParams(-2, -2);
        traditionalDetailParams.topMargin = dp(6);
        traditionalContent.addView(traditionalFileDetail, traditionalDetailParams);
        viewTraditionalCode = new TextView(activity);
        viewTraditionalCode.setTextSize(14);
        viewTraditionalCode.setGravity(Gravity.CENTER);
        viewTraditionalCode.setTypeface(Typeface.DEFAULT_BOLD);
        viewTraditionalCode.setPadding(dp(20), dp(8), dp(20), dp(8));
        viewTraditionalCode.setMinHeight(dp(44));
        viewTraditionalCode.setFocusable(true);
        viewTraditionalCode.setOnClickListener(v -> {
            showingTraditionalCode = true;
            updateEditingAccess();
        });
        LinearLayout.LayoutParams viewCodeParams = new LinearLayout.LayoutParams(-2, -2);
        viewCodeParams.topMargin = dp(12);
        traditionalContent.addView(viewTraditionalCode, viewCodeParams);
        traditionalFilePanel.addView(traditionalContent, new android.widget.ScrollView.LayoutParams(-1, -2));
        view.addView(traditionalFilePanel, new LinearLayout.LayoutParams(-1, 0, 1f));
        traditionalFileTitle.setText(R.string.cl_node_traditional_title);
        traditionalFileDetail.setText(R.string.cl_node_traditional_detail);
        viewTraditionalCode.setText(R.string.cl_node_view_source);
        applyTraditionalFileAppearance();

        nodeEditor = new NodeEditorView(activity, this::renderTabStrip, this::saveNodeDiagram);
        nodeEditor.setVisibility(View.GONE);
        view.addView(nodeEditor, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Rodape (expandir / fechar), logo acima do teclado quando ele esta aberto.
        footerDivider = new View(activity);
        footerDivider.setBackgroundColor(Workspace.COLOR_BORDER);
        LinearLayout.LayoutParams footerDividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        footerDividerLp.setMargins(0, dp(6), 0, dp(8));
        view.addView(footerDivider, footerDividerLp);
        findBar = new CodeLoveFindBar(activity, soraInput, MAX_BYTES);
        view.addView(findBar.view(), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams findButtonParams = new LinearLayout.LayoutParams(dp(44), dp(44));
        findButtonParams.leftMargin = dp(6);
        footer.addView(findBar.button(), footer.indexOfChild(footerSpacer), findButtonParams);
        view.addView(footer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updateHistoryControls();
    }

    private android.widget.FrameLayout historyButton(WorkspaceIconView icon, int label) {
        android.widget.FrameLayout button = new android.widget.FrameLayout(activity);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        button.addView(icon, new android.widget.FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        button.setBackground(box(Workspace.COLOR_FIELD, 12, false));
        button.setContentDescription(activity.getString(label));
        if (android.os.Build.VERSION.SDK_INT >= 26) button.setTooltipText(activity.getString(label));
        button.setFocusable(true);
        return button;
    }

    private void updateHistoryControls() {
        boolean editable = file != null && !nodeMode && !textReadOnly && soraInput.isEditable();
        boolean undo = editable && soraInput.canUndo();
        boolean redo = editable && soraInput.canRedo();
        undoButton.setEnabled(undo);
        redoButton.setEnabled(redo);
        undoButton.setAlpha(undo ? 1f : 0.4f);
        redoButton.setAlpha(redo ? 1f : 0.4f);
    }

    private void runHistoryAction(boolean redo) {
        if (file == null || nodeMode || textReadOnly || !soraInput.isEditable()) return;
        if (redo ? soraInput.canRedo() : soraInput.canUndo()) {
            if (redo) soraInput.redo();
            else soraInput.undo();
        }
        updateHistoryControls();
    }

    /** Refresh localized editor chrome without replacing the document. */
    void applyLanguage() {
        filesMenuButton.setContentDescription(activity.getString(R.string.cl_open_files));
        undoButton.setContentDescription(activity.getString(R.string.cl_editor_undo));
        redoButton.setContentDescription(activity.getString(R.string.cl_editor_redo));
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            undoButton.setTooltipText(activity.getString(R.string.cl_editor_undo));
            redoButton.setTooltipText(activity.getString(R.string.cl_editor_redo));
        }
        emptyTitle.setText(activity.getString(R.string.cl_empty_open));
        emptyHint.setText(activity.getString(verticalTabsLayout
            ? R.string.cl_empty_hint : R.string.cl_empty_hint_horizontal));
        luaDiagnostics.applyLanguage();
        findBar.applyLanguage();
        nodeEditor.applyLanguage();
        nodeHelp.setContentDescription(activity.getString(R.string.cl_node_help_title));
        traditionalFileTitle.setText(R.string.cl_node_traditional_title);
        traditionalFileDetail.setText(R.string.cl_node_traditional_detail);
        viewTraditionalCode.setText(R.string.cl_node_view_source);
        updateReadOnlyNotice();
        nodeExperimental.setText(R.string.cl_node_session);
        if (nodeMode) title.setText(R.string.cl_node_title);
        renderTabStrip();
    }

    void applyAppearance() {
        view.setBackground(box(Workspace.COLOR_PANEL, 0, false));
        filesMenuButton.setTextColor(Workspace.COLOR_TEXT);
        filesMenuButton.setBackground(box(Workspace.COLOR_FIELD, 10, false));
        title.setTextColor(Workspace.COLOR_TEXT);
        nodeExperimental.setTextColor(Workspace.COLOR_FOLDER);
        nodeHelpIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        nodeHelp.setBackground(box(Workspace.COLOR_FIELD, 10, false));
        closeButton.setTextColor(Workspace.COLOR_TEXT);
        closeButton.setBackground(box(Workspace.COLOR_FIELD, 12, false));
        undoIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        redoIcon.setAppearanceColor(Workspace.COLOR_TEXT);
        undoButton.setBackground(box(Workspace.COLOR_FIELD, 12, false));
        redoButton.setBackground(box(Workspace.COLOR_FIELD, 12, false));
        updateHistoryControls();
        tabsScroller.setBackgroundColor(Workspace.isLightTheme()
            ? Workspace.COLOR_FIELD : 0xFF1B1E2A);
        headerDivider.setBackgroundColor(Workspace.COLOR_BORDER);
        footerDivider.setBackgroundColor(Workspace.COLOR_BORDER);
        findBar.applyAppearance();
        emptyTitle.setTextColor(Workspace.COLOR_TEXT);
        emptyHint.setTextColor(Workspace.COLOR_MUTED);
        readOnlyNotice.setTextColor(Workspace.COLOR_MUTED);
        applyTraditionalFileAppearance();
        nodeEditor.applyAppearance();
        applySoraAppearance();
        renderTabStrip();
    }

    View getView() {
        return view;
    }

    /** Anexa um controle ao extremo direito do cabecalho, mesmo sem arquivo. */
    void addHeaderControl(View control, int widthDp, int gapDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            dp(widthDp), dp(40));
        if (gapDp > 0) params.leftMargin = dp(gapDp);
        header.addView(control, params);
    }

    /** Adiciona um controle na barra inferior, antes do espaco e do botao de fechar. */
    void addFooterControl(View control, int widthDp, int gapDp) {
        // Project controls (Save) precede the editor's search toggle.
        int index = footer.indexOfChild(footerSpacer);
        if (control != findBar.button()) {
            int search = footer.indexOfChild(findBar.button());
            if (search >= 0) index = search;
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            dp(widthDp), dp(44));
        if (gapDp > 0) {
            params.setMargins(dp(gapDp), 0, 0, 0);
        }
        footer.addView(control, index, params);
    }

    boolean isOpen() {
        return file != null;
    }

    File getFile() {
        return file;
    }

    /** Preserva o texto JA VISIVEL em cada aba, sem reler arquivos na troca de tema. */
    ThemeTabs captureThemeTabs() {
        snapshotActiveTab();
        ArrayList<ThemeTab> tabs = new ArrayList<>();
        for (TabState tab : openTabs.values()) {
            tabs.add(new ThemeTab(tab));
        }
        return new ThemeTabs(tabs, file);
    }

    /** Restaura as abas limpas na interface nova, mantendo foco e rolagem. */
    void restoreThemeTabs(ThemeTabs state, Storage newStorage) {
        if (state == null) return;
        openTabs.clear();
        for (ThemeTab saved : state.tabs) {
            TabState tab = new TabState(saved.file, newStorage, saved.text);
            tab.original = saved.original;
            tab.selection = saved.selection;
            tab.scrollY = saved.scrollY;
            reconcileCleanNodeMetadata(tab, tab.original);
            openTabs.put(saved.file.getAbsolutePath(), tab);
        }
        TabState active = state.activeFile == null ? null
            : openTabs.get(state.activeFile.getAbsolutePath());
        if (active == null && !openTabs.isEmpty()) {
            for (TabState tab : openTabs.values()) active = tab;
        }
        if (active != null) showTab(active);
        else renderTabStrip();
    }

    void setStorage(Storage storage) {
        this.storage = storage;
    }

    /** Abas nos dois formatos da EditorActivity; menu de arquivos so no vertical. */
    void setTabsOrientation(boolean vertical) {
        if (tabsLayoutInitialized && verticalTabsLayout == vertical) return;
        tabsLayoutInitialized = true;
        verticalTabsLayout = vertical;
        filesMenuButton.setVisibility(vertical || nodeMode ? View.VISIBLE : View.GONE);
        // Keep the title flexible in both orientations so the two header
        // actions remain visible on narrow phones.
        updateEmptyState();
        renderTabStrip();
    }

    /** Somente a apresentacao muda; o editor real continua fechado sem arquivo. */
    private void updateEmptyState() {
        boolean noFile = file == null;
        emptyHint.setText(activity.getString(verticalTabsLayout
            ? R.string.cl_empty_hint : R.string.cl_empty_hint_horizontal));
        emptyState.setVisibility(noFile && !nodeMode ? View.VISIBLE : View.GONE);
        footerDivider.setVisibility(!noFile && !nodeMode ? View.VISIBLE : View.GONE);
        footer.setVisibility(!noFile && !nodeMode ? View.VISIBLE : View.GONE);
        if (nodeMode) {
            TabState active = file == null ? null : openTabs.get(file.getAbsolutePath());
            if (active == null || !(active.storage instanceof ProjectStorage) || active.recoveryTarget == null)
                nodeEditor.setFile(null, null, null, null);
            else nodeEditor.setFile(active.file, active.recoveryTarget,
                    (ProjectStorage) active.storage, active.original);
        }
        updateEditingAccess();
        if (nodeMode) title.setText(R.string.cl_node_title);
        else title.setText(noFile ? "CodeLove" : file.getName());
    }

    private void updateReadOnlyNotice() {
        readOnlyNotice.setText(nodeMode ? R.string.cl_node_traditional_readonly
                : R.string.cl_node_generated_readonly);
    }

    private void applyTraditionalFileAppearance() {
        traditionalFileIcon.setAppearanceColor(Workspace.COLOR_MUTED);
        traditionalFileTitle.setTextColor(Workspace.COLOR_TEXT);
        traditionalFileDetail.setTextColor(Workspace.COLOR_MUTED);
        viewTraditionalCode.setTextColor(Workspace.COLOR_TEXT);
        viewTraditionalCode.setBackground(box(Workspace.COLOR_FIELD, 12, true));
    }

    /** The same Sora document is used for editing and read-only inspection. */
    private void updateEditingAccess() {
        TabState tab = file == null ? null : openTabs.get(file.getAbsolutePath());
        boolean showDiagram = nodeMode && (tab == null || nodeEditor.showsDiagram());
        boolean traditionalLua = nodeMode && tab != null && highlightLua && !showDiagram;
        if (!traditionalLua) showingTraditionalCode = false;
        boolean showExplanation = traditionalLua && !showingTraditionalCode;
        textReadOnly = tab != null && (nodeMode || tab.hasNodeDiagram || tab.nodeMetadataUnavailable);
        soraInput.setEditable(!textReadOnly);
        findBar.setAvailable(tab != null && !nodeMode, !textReadOnly);
        updateHistoryControls();
        soraInput.setVisibility(tab != null && !showDiagram && !showExplanation ? View.VISIBLE : View.GONE);
        traditionalFilePanel.setVisibility(showExplanation ? View.VISIBLE : View.GONE);
        nodeEditor.setVisibility(showDiagram ? View.VISIBLE : View.GONE);
        readOnlyNotice.setVisibility(tab != null && textReadOnly && !showDiagram && !showExplanation
                ? View.VISIBLE : View.GONE);
        updateReadOnlyNotice();
        boolean editableLua = tab != null && highlightLua && !textReadOnly;
        updateParameterHintsAccess();
        soraOutdent.setEnabled(editableLua);
        soraPairedDeletion.setEnabled(editableLua);
        soraClosingOvertype.setEnabled(editableLua);
        luaDiagnostics.setEnabled(editableLua);
    }

    /** Keep editor-owned floating windows behind an open file drawer. */
    void setEditorPopupsSuppressed(boolean suppressed) {
        if (editorPopupsSuppressed == suppressed) return;
        editorPopupsSuppressed = suppressed;
        if (suppressed) findBar.dismiss();
        var completion = soraInput.getComponent(
                io.github.rosemoe.sora.widget.component.EditorAutoCompletion.class);
        completion.setEnabled(!suppressed);
        if (!suppressed) completion.applyColorScheme();
        soraInput.getComponent(
                io.github.rosemoe.sora.widget.component.EditorTextActionWindow.class)
                .setEnabled(!suppressed);
        updateParameterHintsAccess();
    }

    private void updateParameterHintsAccess() {
        soraParameterHints.setEnabled(file != null && highlightLua && !textReadOnly
                && !editorPopupsSuppressed);
    }

    void setNodeMode(boolean enabled) {
        if (nodeMode == enabled) return;
        findBar.dismiss();
        showingTraditionalCode = false;
        if (enabled) {
            reconcileExternalTabs();
            snapshotActiveTab();
            soraInput.clearFocus();
            android.view.inputmethod.InputMethodManager keyboard =
                    (android.view.inputmethod.InputMethodManager) activity.getSystemService(
                            android.content.Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(soraInput.getWindowToken(), 0);
        }
        nodeMode = enabled;
        if (!enabled) {
            nodeEditor.clearSession();
            reconcileExternalTabs();
        }
        applyNodeChrome();
        renderTabStrip();
        filesMenuButton.setVisibility(verticalTabsLayout || enabled ? View.VISIBLE : View.GONE);
        updateEmptyState();
        if (enabled) nodeEditor.requestFocus();
    }

    /** Compact dimensions are applied only while Node mode is active. */
    private void applyNodeChrome() {
        int padding = dp(nodeMode ? 6 : 12);
        view.setPadding(padding, padding, padding, padding);
        nodeExperimental.setVisibility(nodeMode ? View.VISIBLE : View.GONE);
        nodeHelp.setVisibility(nodeMode ? View.VISIBLE : View.GONE);
        for (int i = 0; i < header.getChildCount(); i++) {
            View child = header.getChildAt(i);
            if (child == title || child == nodeExperimental) continue;
            LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) child.getLayoutParams();
            p.height = dp(nodeMode ? 36 : 40);
            child.setLayoutParams(p);
        }
        LinearLayout.LayoutParams tabs = (LinearLayout.LayoutParams) tabsScroller.getLayoutParams();
        tabs.height = dp(nodeMode ? 34 : 44);
        tabs.topMargin = dp(nodeMode ? 3 : 8);
        tabsScroller.setLayoutParams(tabs);
        LinearLayout.LayoutParams divider = (LinearLayout.LayoutParams) headerDivider.getLayoutParams();
        divider.topMargin = dp(nodeMode ? 4 : 10);
        divider.bottomMargin = dp(nodeMode ? 3 : 6);
        headerDivider.setLayoutParams(divider);
    }

    boolean hasUnsavedNodeGraphs() { return nodeEditor.hasDirtyGraphs(); }

    void discardNodeChanges() { nodeEditor.clearSession(); }

    private boolean graphIsDirty(TabState tab) {
        return nodeEditor.isDirty(tab.file, tab.recoveryTarget);
    }

    /** The Node Save action uses the same source tab, recovery journal and manual save path. */
    private void saveNodeDiagram(NodeGraph graph, String previousMetadata) {
        if (!nodeMode || file == null || !(storage instanceof ProjectStorage)
                || !nodeEditor.isCurrentGraph(graph)) return;
        if (dirty) {
            CodeLoveNotice.show(activity, R.string.cl_node_code_dirty);
            return;
        }
        if (refreshMissingTab(file.getAbsolutePath())) return;
        final File expectedFile = file;
        final ProjectStorage saf = (ProjectStorage) storage;
        final TabState tab = openTabs.get(file.getAbsolutePath());
        if (tab == null || tab.recoveryTarget == null || previousMetadata == null
                || nodeEditor.hasSourceConflict()) return;
        final String metadata;
        final String current;
        final NodeGraph.Preview preview = graph.preview();
        if (preview.functionIssue != null) {
            CodeLoveNotice.show(activity, NodeEditorPresentation.functionError(preview.functionIssue));
            return;
        }
        if (preview.invalidDeltaScope) {
            CodeLoveNotice.show(activity, R.string.cl_node_delta_scope);
            return;
        }
        try {
            metadata = NodeGraphStore.encode(graph);
            if (preview.tooLarge || EditorTextCodec.encode(preview.code).length > MAX_BYTES) {
                CodeLoveNotice.show(activity, R.string.cl_node_code_too_large);
                return;
            }
            if (!expectedFile.equals(saf.resolveRecoveryTarget(tab.recoveryTarget)))
                throw new IOException("Node source identity changed");
            if (saf.completePendingNodeSave(tab.recoveryTarget, preview.code, metadata)) {
                finishNodeEditorSave(graph, tab, preview.code, metadata);
                return;
            }
            current = saf.readText(expectedFile, MAX_BYTES);
            if (current == null) throw new IOException("Unreadable Lua source");
            NodeGraph.SourceBinding binding = nodeEditor.playbackBinding();
            if (!current.equals(tab.original) || binding == null
                    || !binding.matchesSource(current) || !binding.matchesMetadata(previousMetadata)) {
                CodeLoveNotice.show(activity, R.string.cl_node_run_conflict);
                reconcileExternalTabs();
                return;
            }
        } catch (ProjectStorage.InterruptedSaveException error) {
            offerNodeInterruptedWrite(saf, error);
            return;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot prepare Node save", error);
            CodeLoveNotice.error(activity, R.string.cl_node_save_failed);
            return;
        }
        Runnable commit = () -> {
            if (!nodeMode || dirty || !expectedFile.equals(file) || storage != saf
                    || openTabs.get(expectedFile.getAbsolutePath()) != tab
                    || !nodeEditor.isCurrentGraph(graph)) return;
            File sidecar = null;
            try {
                synchronized (saf) {
                    // Revalidate the graph, source and sidecar after any confirmation.
                    if (!metadata.equals(NodeGraphStore.encode(graph))
                            || !expectedFile.equals(saf.resolveRecoveryTarget(tab.recoveryTarget))
                            || !current.equals(saf.readText(expectedFile, MAX_BYTES)))
                        throw new IOException("Node source or graph changed during confirmation");
                    String latest = saf.readNodeMetadata(expectedFile);
                    if (!java.util.Objects.equals(previousMetadata, latest)) {
                        CodeLoveNotice.error(activity, R.string.cl_node_metadata_changed);
                        return;
                    }
                    sidecar = saf.nodeMetadata(expectedFile, false, false);
                    if (sidecar == null) throw new IOException("Cannot locate project diagram");
                    saf.prepareNodeSave(expectedFile, tab.recoveryTarget, sidecar, current,
                            latest, preview.code, metadata);
                    // Both writes and the final verification use the same paired recovery path.
                    saf.resolveNodeSave(tab.recoveryTarget, true);
                    finishNodeEditorSave(graph, tab, preview.code, metadata);
                }
            } catch (ProjectStorage.InterruptedSaveException error) {
                offerNodeInterruptedWrite(saf, error);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Cannot synchronize project Node diagram", error);
                CodeLoveNotice.error(activity, R.string.cl_node_save_failed);
            }
        };
        if (preview.disconnectedActions > 0) {
            CodeLoveModal.confirm(activity, activity.getString(R.string.cl_node_save),
                    activity.getString(R.string.cl_node_unconnected, preview.disconnectedActions),
                    activity.getString(R.string.cl_node_save), commit, () -> {});
        } else commit.run();
    }

    boolean hasActiveNodeDiagram() { return nodeMode && nodeEditor.showsDiagram(); }

    boolean hasOtherUnsavedNodeGraphs() { return nodeEditor.hasOtherDirtyGraphs(); }

    NodeGraph.Preview nodePlaybackPreview(EditorRecoveryStore.Target target) {
        return nodeMode ? nodeEditor.playbackPreview(target) : null;
    }

    /** Resolve the actual interrupted document, which may be the diagram rather than Lua. */
    private void offerNodeInterruptedWrite(ProjectStorage saf, ProjectStorage.InterruptedSaveException error) {
        try {
            File interrupted = saf.resolveRecoveryTarget(error.record.target);
            offerInterruptedSave(interrupted, saf, error, () -> null);
        } catch (IOException | RuntimeException unavailable) {
            CodeLoveNotice.error(activity, R.string.cl_recovery_failed);
        }
    }

    /** Publish editor state and workspace notification only after both files are verified. */
    private void finishNodeEditorSave(NodeGraph graph, TabState tab, String source, String metadata) {
        loading = true;
        try { soraInput.setText(source); }
        finally { loading = false; }
        originalText = source;
        tab.text = source;
        tab.original = source;
        tab.dirty = false;
        tab.lastCheckpoint = null;
        tab.hasNodeDiagram = true;
        tab.nodeMetadataUnavailable = false;
        dirty = false;
        saveFailureNotified = false;
        nodeEditor.metadataWritten(graph, metadata);
        nodeEditor.graphSaved(graph);
        renderTabStrip();
        listener.onNodeMetadataChanged();
        listener.onSaved(tab.file);
    }

    boolean nodeSourceConflict() { return nodeMode && nodeEditor.hasSourceConflict(); }

    NodeGraph.SourceBinding nodePlaybackBinding() {
        return nodeMode ? nodeEditor.playbackBinding() : null;
    }

    void setNodeLandscapeAvailable(boolean landscape) {
        nodeEditor.setLandscapeAvailable(landscape);
    }

    private void snapshotActiveTab() {
        if (file == null) return;
        TabState tab = openTabs.get(file.getAbsolutePath());
        if (tab == null) return;
        tab.text = soraInput.getText().toString();
        tab.original = originalText;
        tab.dirty = dirty;
        tab.selection = Math.max(0, soraInput.getCursor().getLeft());
        tab.scrollY = soraInput.getOffsetY();
        if (tab.dirty && tab.recoveryTarget != null && !java.util.Objects.equals(tab.lastCheckpoint, tab.text)) {
            tab.lastCheckpoint = tab.text;
            recovery.queueDraft(tab.recoveryTarget, tab.original, tab.text,
                    () -> activity.runOnUiThread(this::notifyRecoveryFailure));
        }
    }

    private static EditorRecoveryStore.Target recoveryTargetFor(Storage storage, File file) {
        if (storage instanceof ProjectStorage) {
            try {
                return ((ProjectStorage) storage).recoveryTarget(file);
            } catch (IOException error) {
                Log.w(TAG, "Cannot identify recovery document", error);
                return null;
            }
        }
        return new EditorRecoveryStore.Target("local", file.getAbsolutePath(), file.getAbsolutePath());
    }

    private void notifyRecoveryFailure() {
        if (activity.isFinishing() || activity.isDestroyed() || recoveryFailureNotified) return;
        recoveryFailureNotified = true;
        CodeLoveNotice.error(activity, R.string.cl_recovery_failed);
    }

    boolean dismissSearch() { return findBar.dismiss(); }

    void disposeEditorHelpers() {
        findBar.dismiss();
        soraInput.removeCallbacks(refreshHistory);
        soraInput.removeCallbacks(draftCheckpoint);
        luaDiagnostics.close();
        soraInput.release();
    }

    void flushRecovery() {
        soraInput.removeCallbacks(draftCheckpoint);
        draftScheduled = false;
        snapshotActiveTab();
        for (TabState tab : openTabs.values()) {
            if (!tab.dirty || tab.recoveryTarget == null) continue;
            try {
                recovery.checkpointDraft(tab.recoveryTarget, tab.original, tab.text);
                tab.lastCheckpoint = tab.text;
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Cannot checkpoint editor draft", error);
                notifyRecoveryFailure();
            }
        }
    }

    boolean hasPendingRecovery(ProjectStorage storage) {
        if (storage == null) return false;
        try {
            for (EditorRecoveryStore.Target target : storage.pendingRecoveryTargets()) {
                // A checkpoint for an ordinary open tab is not an abandoned draft.
                if (!hasRecoveryTab(target) || recovery.hasRecord(EditorRecoveryStore.NODE_SAVE, target))
                    return true;
            }
            return false;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot inspect recovery records", error);
            return false;
        }
    }

    void showRecoveryNotice(ProjectStorage projectStorage) {
        if (projectStorage == null || activity.isFinishing() || activity.isDestroyed()) return;
        try {
            ArrayList<CodeLoveModal.RecoveryItem> items = new ArrayList<>();
            boolean pairOpen = false;
            for (EditorRecoveryStore.Target target : projectStorage.pendingRecoveryTargets()) {
                if (hasRecoveryTab(target)) {
                    if (recovery.hasRecord(EditorRecoveryStore.NODE_SAVE, target)) pairOpen = true;
                    continue;
                }
                CodeLoveModal.RecoveryItem item = recoveryItem(projectStorage, target);
                if (item != null) items.add(item);
            }
            if (items.isEmpty() && pairOpen)
                CodeLoveNotice.show(activity, R.string.cl_recovery_close_pair_tab);
            else CodeLoveModal.recoveryList(activity, items);
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot list recovery records", error);
            notifyRecoveryFailure();
        }
    }

    private boolean hasRecoveryTab(EditorRecoveryStore.Target target) {
        for (TabState tab : openTabs.values())
            if (target.sameDocument(tab.recoveryTarget)) return true;
        return false;
    }

    private CodeLoveModal.RecoveryItem recoveryItem(ProjectStorage projectStorage, EditorRecoveryStore.Target target) throws IOException {
        return recoveryItem(projectStorage, target, null);
    }

    private CodeLoveModal.RecoveryItem recoveryItem(ProjectStorage projectStorage,
            EditorRecoveryStore.Target target, Runnable afterDraftDecision) throws IOException {
        EditorRecoveryStore.Record pair = recovery.load(EditorRecoveryStore.NODE_SAVE, target);
        if (projectStorage.isLocal()) {
            // A previous mount or an external move may have changed the recorded identity.
            // Show those records without attaching their bytes to a different document.
            try {
                if (pair != null) {
                    projectStorage.resolveRecoveryTarget(pair.target);
                    projectStorage.resolveRecoveryTarget(pair.companion);
                } else {
                    EditorRecoveryStore.Record saved = recovery.load(EditorRecoveryStore.SAVE, target);
                    projectStorage.resolveRecoveryTarget(saved == null ? target : saved.target);
                }
            } catch (IOException | RuntimeException unavailable) {
                if (pair != null) return detachedRecoveryItem(projectStorage, EditorRecoveryStore.NODE_SAVE, pair);
                EditorRecoveryStore.Record saved = recovery.load(EditorRecoveryStore.SAVE, target);
                if (saved != null) return detachedRecoveryItem(projectStorage, EditorRecoveryStore.SAVE, saved);
                if (recovery.isPendingNodeCompanion(target)) return null;
                EditorRecoveryStore.Record draft = recovery.load(EditorRecoveryStore.DRAFT, target);
                if (draft != null && projectStorage.deletedDraftSource(draft.target)) {
                    recovery.clearDraft(draft.target);
                    return null;
                }
                return draft == null ? null : detachedRecoveryItem(projectStorage, EditorRecoveryStore.DRAFT, draft);
            }
        }
        if (pair != null) {
            return new CodeLoveModal.RecoveryItem(pair.target.path,
                    activity.getString(R.string.cl_recovery_node_pair),
                    activity.getString(R.string.cl_recovery_review),
                    () -> reviewNodePair(projectStorage, pair.target),
                    activity.getString(R.string.cl_recovery_discard_record),
                    () -> confirmDiscardNodePair(projectStorage, pair));
        }
        if (recovery.hasRecord(EditorRecoveryStore.SAVE, target)) {
            return new CodeLoveModal.RecoveryItem(target.path,
                    activity.getString(R.string.cl_recovery_pending_save),
                    activity.getString(R.string.cl_recovery_review),
                    () -> reviewPendingSave(projectStorage, target), null, null);
        }
        if (!recovery.hasRecord(EditorRecoveryStore.DRAFT, target)
                || recovery.isPendingNodeCompanion(target)) return null;
        return draftRecoveryItem(target.path, () -> {
            CodeLoveModal.RecoveryItem next = recoverListedDraft(projectStorage, target);
            if (next == null && afterDraftDecision != null) afterDraftDecision.run();
            return next;
        }, () -> {
            // Never discard an unresolved save journal.
            if (recovery.hasRecord(EditorRecoveryStore.SAVE, target)
                    || recovery.hasRecord(EditorRecoveryStore.NODE_SAVE, target))
                return recoveryItem(projectStorage, target, afterDraftDecision);
            if (recovery.isPendingNodeCompanion(target)) return null;
            if (hasRecoveryTab(target)) throw new IOException("Document already open");
            recovery.clearDraft(target);
            if (afterDraftDecision != null) afterDraftDecision.run();
            return null;
        });
    }

    private CodeLoveModal.RecoveryItem draftRecoveryItem(String path,
            CodeLoveModal.RecoveryAction recover, CodeLoveModal.RecoveryAction discard) {
        return new CodeLoveModal.RecoveryItem(path, null,
                activity.getString(R.string.cl_recovery_restore_draft), recover,
                activity.getString(R.string.cl_recovery_discard_draft), discard);
    }

    private CodeLoveModal.RecoveryItem detachedRecoveryItem(ProjectStorage project, int kind,
                                                              EditorRecoveryStore.Record record) {
        return new CodeLoveModal.RecoveryItem(record.target.path,
                activity.getString(R.string.cl_recovery_detached),
                activity.getString(R.string.cl_recovery_review), () -> {
                    ArrayList<CodeLoveModal.RecoveryItem> versions = new ArrayList<>();
                    versions.add(recoveryCopyItem(record.target.path, record.after, true));
                    versions.add(recoveryCopyItem(record.target.path, record.before, false));
                    if (record.companion != null) {
                        versions.add(recoveryCopyItem(record.companion.path, record.companionAfter, true));
                        versions.add(recoveryCopyItem(record.companion.path, record.companionBefore, false));
                    }
                    CodeLoveModal.recoveryList(activity, versions);
                    return detachedRecoveryItem(project, kind, record);
                },
                activity.getString(R.string.cl_recovery_discard_record), () ->
                    new CodeLoveModal.RecoveryItem(record.target.path,
                        activity.getString(R.string.cl_recovery_discard_pair_warning),
                        activity.getString(R.string.cl_recovery_discard_record), () -> {
                            if (storage != project || hasRecoveryTab(record.target)
                                    || (record.companion != null && hasRecoveryTab(record.companion)))
                                throw new IOException("Close recovery documents before discarding");
                            recovery.discardDetachedRecord(kind, record);
                            listener.onNodeMetadataChanged();
                            return recoveryItem(project, record.target);
                        },
                        activity.getString(R.string.cl_cancel), () -> detachedRecoveryItem(project, kind, record)));
    }

    private CodeLoveModal.RecoveryItem recoveryCopyItem(String path, byte[] bytes, boolean edited) {
        return new CodeLoveModal.RecoveryItem(path,
                activity.getString(edited ? R.string.cl_recovery_edited_version : R.string.cl_recovery_previous_version),
                activity.getString(R.string.cl_recovery_copy_version), () -> {
                    android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                            activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    if (clipboard == null) throw new IOException("Clipboard unavailable");
                    String text = EditorTextCodec.decode(bytes, bytes.length);
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("CodeLove", text));
                    if (android.os.Build.VERSION.SDK_INT < 33)
                        CodeLoveNotice.success(activity, R.string.cl_recovery_version_copied);
                    return recoveryCopyItem(path, bytes, edited);
                }, null, null);
    }

    private CodeLoveModal.RecoveryItem reviewNodePair(ProjectStorage projectStorage,
                                                     EditorRecoveryStore.Target target) throws IOException {
        if (hasRecoveryTab(target)) throw new IOException("Document already open");
        if (!recovery.hasRecord(EditorRecoveryStore.NODE_SAVE, target)) return recoveryItem(projectStorage, target);
        if (recovery.hasRecord(EditorRecoveryStore.SAVE, target)) {
            // Review an individual interrupted source write before completing the pair.
            return reviewPendingSave(projectStorage, target);
        }
        return new CodeLoveModal.RecoveryItem(target.path,
                activity.getString(R.string.cl_recovery_node_pair),
                activity.getString(R.string.cl_recovery_node_finish), () -> {
                    if (hasRecoveryTab(target)) throw new IOException("Document already open");
                    projectStorage.resolveNodeSave(target, true);
                    listener.onNodeMetadataChanged();
                    return recoveryItem(projectStorage, target);
                },
                activity.getString(R.string.cl_recovery_node_previous), () -> {
                    if (hasRecoveryTab(target)) throw new IOException("Document already open");
                    projectStorage.resolveNodeSave(target, false);
                    listener.onNodeMetadataChanged();
                    return recoveryItem(projectStorage, target);
                });
    }

    private CodeLoveModal.RecoveryItem confirmDiscardNodePair(ProjectStorage projectStorage,
                                                             EditorRecoveryStore.Record pair) {
        return new CodeLoveModal.RecoveryItem(pair.target.path,
                activity.getString(R.string.cl_recovery_discard_pair_warning),
                activity.getString(R.string.cl_recovery_discard_record), () -> {
                    if (storage != projectStorage || hasRecoveryTab(pair.target) || hasRecoveryTab(pair.companion))
                        throw new IOException("Close recovery documents before discarding");
                    recovery.discardNodeSave(pair);
                    listener.onNodeMetadataChanged();
                    return recoveryItem(projectStorage, pair.target);
                },
                activity.getString(R.string.cl_cancel), () -> recoveryItem(projectStorage, pair.target));
    }

    private CodeLoveModal.RecoveryItem reviewPendingSave(ProjectStorage projectStorage,
                                                        EditorRecoveryStore.Target target) throws IOException {
        if (hasRecoveryTab(target)) throw new IOException("Document already open");
        if (!recovery.hasRecord(EditorRecoveryStore.SAVE, target)) return recoveryItem(projectStorage, target);
        File resolved = projectStorage.resolveRecoveryTarget(target);
        try {
            projectStorage.inspectInterruptedWrite(resolved);
            return recoveryItem(projectStorage, target);
        } catch (ProjectStorage.InterruptedSaveException error) {
            return interruptedSaveItem(resolved, projectStorage, error,
                    () -> recoveryItem(projectStorage, target));
        }
    }

    private CodeLoveModal.RecoveryItem recoverListedDraft(ProjectStorage projectStorage,
                                                         EditorRecoveryStore.Target target) throws IOException {
        if (hasRecoveryTab(target)) throw new IOException("Document already open");
        if (recovery.hasRecord(EditorRecoveryStore.SAVE, target))
            return reviewPendingSave(projectStorage, target);
        if (recovery.hasRecord(EditorRecoveryStore.NODE_SAVE, target)
                || recovery.isPendingNodeCompanion(target))
            return recoveryItem(projectStorage, target);
        File resolved = projectStorage.resolveRecoveryTarget(target);
        if (EditorTextCodec.isNonTextFilename(resolved.getName()))
            throw new IOException("Recovery document is not text-editable");
        String current;
        try {
            current = projectStorage.readText(resolved, MAX_BYTES);
        } catch (ProjectStorage.InterruptedSaveException error) {
            return reviewPendingSave(projectStorage, target);
        }
        if (current == null) throw new IOException("Recovery document is not editable");
        EditorRecoveryStore.Record draft = recovery.load(EditorRecoveryStore.DRAFT, target);
        if (draft == null) return null;
        String text = EditorTextCodec.decode(draft.after, draft.after.length);
        if (text.equals(current)) {
            recovery.clearDraft(target);
            return null;
        }
        TabState tab = new TabState(resolved, projectStorage, current);
        if (!target.sameDocument(tab.recoveryTarget)) throw new IOException("Recovery identity changed");
        activateRecoveredDraft(tab, draft, text);
        return null;
    }

    private void activateRecoveredDraft(TabState tab, EditorRecoveryStore.Record draft, String text)
            throws IOException {
        tab.original = EditorTextCodec.decode(draft.before, draft.before.length);
        tab.text = text;
        tab.dirty = true;
        tab.lastCheckpoint = text;
        activateTab(tab);
        listener.onEdited();
    }

    private void activateTab(TabState tab) {
        if (file != null && file.getAbsolutePath().equals(tab.file.getAbsolutePath())) return;
        snapshotActiveTab();
        openTabs.put(tab.file.getAbsolutePath(), tab);
        showTab(tab);
    }

    private void retryRecoveryOpen(File target, Storage requestedStorage) {
        try {
            storage = requestedStorage;
            if (!open(target)) CodeLoveNotice.error(activity, R.string.cl_file_unopenable);
        } catch (EditorTextCodec.InvalidEncodingException error) {
            CodeLoveNotice.error(activity, R.string.cl_invalid_utf8);
        }
    }

    private void offerInterruptedSave(File target, ProjectStorage projectStorage,
                                      ProjectStorage.InterruptedSaveException error,
                                      CodeLoveModal.RecoveryAction afterDecision) {
        CodeLoveModal.recoveryList(activity, java.util.Collections.singletonList(
                interruptedSaveItem(target, projectStorage, error, afterDecision)));
    }

    private CodeLoveModal.RecoveryItem interruptedSaveItem(File target, ProjectStorage projectStorage,
            ProjectStorage.InterruptedSaveException error, CodeLoveModal.RecoveryAction afterDecision) {
        return new CodeLoveModal.RecoveryItem(error.record.target.path,
                activity.getString(R.string.cl_recovery_save_detail, target.getName()),
                activity.getString(R.string.cl_recovery_restore_original),
                () -> resolveInterruptedSave(target, projectStorage, error, true, afterDecision),
                activity.getString(R.string.cl_recovery_keep_current),
                () -> resolveInterruptedSave(target, projectStorage, error, false, afterDecision));
    }

    private CodeLoveModal.RecoveryItem resolveInterruptedSave(File target, ProjectStorage projectStorage,
            ProjectStorage.InterruptedSaveException error, boolean restore,
            CodeLoveModal.RecoveryAction afterDecision) throws IOException {
        File checked = projectStorage.resolveRecoveryTarget(error.record.target);
        if (!target.equals(checked)) throw new IOException("Recovery document changed");
        projectStorage.resolveInterruptedSave(checked, error, restore);
        return afterDecision.run();
    }

    private boolean offerDraft(TabState tab) {
        if (tab.recoveryTarget == null) return false;
        try {
            EditorRecoveryStore.Record draft = recovery.load(EditorRecoveryStore.DRAFT, tab.recoveryTarget);
            if (draft == null) return false;
            String text = EditorTextCodec.decode(draft.after, draft.after.length);
            if (text.equals(tab.text)) {
                recovery.clearDraft(tab.recoveryTarget);
                return false;
            }
            CodeLoveModal.RecoveryItem item;
            if (tab.storage instanceof ProjectStorage) {
                ProjectStorage projectStorage = (ProjectStorage) tab.storage;
                item = recoveryItem(projectStorage, tab.recoveryTarget,
                        () -> retryRecoveryOpen(tab.file, tab.storage));
                if (item == null) {
                    showRecoveryNotice(projectStorage);
                    return true;
                }
            } else {
                // Older app-private files use the same layout without a project backend.
                item = draftRecoveryItem(tab.file.getName(), () -> {
                    if (hasRecoveryTab(tab.recoveryTarget))
                        throw new IOException("Document already open");
                    activateRecoveredDraft(tab, draft, text);
                    return null;
                }, () -> {
                    if (hasRecoveryTab(tab.recoveryTarget))
                        throw new IOException("Document already open");
                    recovery.clearDraft(tab.recoveryTarget);
                    retryRecoveryOpen(tab.file, tab.storage);
                    return null;
                });
            }
            CodeLoveModal.recoveryList(activity, java.util.Collections.singletonList(item));
            return true;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot read editor draft", error);
            notifyRecoveryFailure();
            return true; // Do not overwrite an unreadable recovery record.
        }
    }

    private void showTab(TabState tab) {
        findBar.dismiss();
        luaDiagnostics.setEnabled(false);
        soraParameterHints.setEnabled(false);
        soraOutdent.setEnabled(false);
        soraPairedDeletion.setEnabled(false);
        soraClosingOvertype.setEnabled(false);
        if (!tab.file.equals(file)) showingTraditionalCode = false;
        file = tab.file;
        storage = tab.storage;
        originalText = tab.original;
        highlightLua = file.getName().toLowerCase(Locale.ROOT).endsWith(".lua");
        // O novo analisador Sora substitui a recoloracao de spans do EditText.
        // Arquivos de outras extensoes usam linguagem vazia.
        soraInput.setEditorLanguage(highlightLua ? new CodeLoveLuaLanguage() : null);
        loading = true;
        try {
            soraInput.setText(tab.text);
            int position = Math.min(Math.max(0, tab.selection), soraInput.getText().length());
            io.github.rosemoe.sora.text.CharPosition cursor =
                soraInput.getText().getIndexer().getCharPosition(position);
            soraInput.setSelection(cursor.line, cursor.column, false);
        } finally {
            loading = false;
        }
        dirty = tab.dirty;
        saveFailureNotified = false;
        title.setText(file.getName());
        updateEmptyState();
        // Preserva a rolagem de cada aba independentemente da posicao do cursor.
        // Adia o reposicionamento ate o Sora concluir o novo layout, inclusive
        // quando o tema reconstroi toda a interface do editor.
        final var displayedContent = soraInput.getText();
        final int savedY = Math.max(0, tab.scrollY);
        renderTabStrip();
        listener.onActiveTabChanged();
        soraInput.post(() -> {
            // Evita uma restauracao antiga se o usuario ja mudou de aba.
            if (file == null || !file.equals(tab.file)
                || soraInput.getText() != displayedContent) return;
            int y = Math.min(savedY, soraInput.getScrollMaxY());
            var scroller = soraInput.getScroller();
            scroller.forceFinished(true);
            scroller.startScroll(0, y, 0, 0, 0);
            scroller.abortAnimation();
            soraInput.invalidate();
        });
    }

    private void renderTabStrip() {
        // A faixa de abas existe no vertical e no horizontal, mas desaparece
        // inteiramente quando nenhum arquivo estiver aberto.
        tabsScroller.setVisibility(!openTabs.isEmpty()
            ? View.VISIBLE : View.GONE);
        tabsRow.removeAllViews();
        for (TabState tab : openTabs.values()) {
            String key = tab.file.getAbsolutePath();
            boolean active = file != null && file.getAbsolutePath().equals(key);
            boolean unsaved = (active ? dirty : tab.dirty) || (nodeMode && graphIsDirty(tab));
            LinearLayout cell = new LinearLayout(activity);
            cell.setGravity(Gravity.CENTER_VERTICAL);
            cell.setOrientation(LinearLayout.HORIZONTAL);
            cell.setPadding(dp(9), 0, dp(7), 0);
            cell.setBackground(box(active ? Workspace.COLOR_FIELD : Workspace.COLOR_PANEL,
                8, active));

            // Icone da linguagem antes do nome, independente da pasta aberta.
            LanguageTabIcon icon = new LanguageTabIcon(activity, tab.file.getName());
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                dp(nodeMode ? 16 : 18), dp(nodeMode ? 16 : 18));
            iconLp.rightMargin = dp(nodeMode ? 5 : 7);
            cell.addView(icon, iconLp);
            cell.setOnClickListener(v -> activateTab(tab));

            TextView name = new TextView(activity);
            // Keep the filename and its ellipsis independent of the dirty indicator.
            name.setText(tab.file.getName());
            name.setContentDescription(tab.file.getName() + (tab.hasNodeDiagram
                ? ". " + activity.getString(R.string.cl_node_file_indicator) : "") + (unsaved
                ? ". " + activity.getString(R.string.cl_unsaved_mark) : ""));
            name.setTextSize(12);
            name.setTextColor(active ? Workspace.COLOR_TEXT : Workspace.COLOR_MUTED);
            name.setSingleLine(true);
            name.setMaxWidth(dp(130));
            name.setEllipsize(TextUtils.TruncateAt.END);
            cell.addView(name);
            name.setOnClickListener(v -> activateTab(tab));
            if (tab.hasNodeDiagram) {
                WorkspaceIconView marker = new WorkspaceIconView(activity,
                        WorkspaceIconView.NODE, Workspace.COLOR_FOLDER);
                marker.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams markerLp = new LinearLayout.LayoutParams(dp(13), dp(13));
                markerLp.leftMargin = dp(5);
                cell.addView(marker, markerLp);
            }
            // Reserve the same space for clean and dirty tabs.
            TextView dirtyMark = new TextView(activity);
            dirtyMark.setText("\u2022");
            dirtyMark.setTextSize(17.4f);
            dirtyMark.setGravity(Gravity.CENTER);
            dirtyMark.setTextColor(Workspace.isLightTheme() ? 0xFF303849 : 0xFFF1F3F8);
            dirtyMark.setVisibility(unsaved ? View.VISIBLE : View.INVISIBLE);
            dirtyMark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            cell.addView(dirtyMark, new LinearLayout.LayoutParams(dp(12), dp(nodeMode ? 30 : 36)));
            TextView close = new TextView(activity);
            close.setText("\u00D7");
            close.setTextSize(21);
            close.setGravity(Gravity.CENTER);
            close.setTextColor(Workspace.COLOR_MUTED);
            close.setContentDescription(activity.getString(R.string.cl_close_file, tab.file.getName()));
            cell.addView(close, new LinearLayout.LayoutParams(dp(30), dp(nodeMode ? 30 : 36)));
            close.setOnClickListener(v -> closeTab(key));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(nodeMode ? 32 : 38));
            lp.setMargins(0, 0, dp(6), 0);
            tabsRow.addView(cell, lp);
        }
    }

    /** Selecionar uma aba preserva texto nao salvo nas demais. */
    boolean open(File target) throws EditorTextCodec.InvalidEncodingException {
        if (target == null || EditorTextCodec.isNonTextFilename(target.getName())) return false;
        String key = target.getAbsolutePath();
        if (file != null && file.getAbsolutePath().equals(key)) return true;
        TabState next = openTabs.get(key);
        if (next == null) {
            String text;
            try {
                text = storage != null ? storage.readText(target, MAX_BYTES) : readText(target);
            } catch (ProjectStorage.InterruptedSaveException error) {
                ProjectStorage saf = (ProjectStorage) storage;
                offerInterruptedSave(target, saf, error, () -> {
                    Runnable reopen = () -> retryRecoveryOpen(target, saf);
                    // A recovered write may still leave a draft or diagram decision.
                    // Update the same row instead of opening another recovery dialog.
                    CodeLoveModal.RecoveryItem pendingItem = recoveryItem(saf, error.record.target, reopen);
                    if (pendingItem == null) reopen.run();
                    return pendingItem;
                });
                return true;
            } catch (EditorTextCodec.InvalidEncodingException error) {
                throw error;
            } catch (IOException error) {
                Log.w(TAG, "Falha ao ler " + target, error);
                return false;
            }
            if (text == null) return false;
            next = new TabState(target, storage, text);
            if (storage instanceof ProjectStorage && next.recoveryTarget != null && target.getName().toLowerCase(Locale.ROOT).endsWith(".lua")) {
                try {
                    ProjectStorage saf = (ProjectStorage) storage;
                    if (saf.hasPendingNodeSave(target)) {
                        showRecoveryNotice(saf);
                        return true;
                    }
                } catch (IOException | RuntimeException error) {
                    Log.w(TAG, "Cannot check pending diagram recovery", error);
                    notifyRecoveryFailure();
                    return true;
                }
            }
            if (offerDraft(next)) return true;
            reconcileCleanNodeMetadata(next, next.original);
        }
        activateTab(next);
        return true;
    }

    private void emptyEditor() {
        findBar.dismiss();
        luaDiagnostics.setEnabled(false);
        soraParameterHints.setEnabled(false);
        soraOutdent.setEnabled(false);
        soraPairedDeletion.setEnabled(false);
        soraClosingOvertype.setEnabled(false);
        showingTraditionalCode = false;
        file = null;
        originalText = null;
        dirty = false;
        loading = true;
        try { soraInput.setText(""); }
        finally { loading = false; }
        title.setText("");
        updateEmptyState();
        renderTabStrip();
        listener.onClosed();
    }

    /** The ordinary editor's reconciliation owns metadata cleanup in both modes. */
    private boolean reconcileCleanNodeMetadata(TabState tab, String current) {
        if (tab.dirty || graphIsDirty(tab) || !(tab.storage instanceof ProjectStorage)
                || tab.recoveryTarget == null || current == null
                || !tab.file.getName().toLowerCase(Locale.ROOT).endsWith(".lua")) return false;
        try {
            boolean exists = ((ProjectStorage) tab.storage)
                    .reconcileNodeMetadata(tab.file, tab.recoveryTarget, current) != null;
            boolean changed = tab.hasNodeDiagram != exists || tab.nodeMetadataUnavailable;
            tab.hasNodeDiagram = exists;
            tab.nodeMetadataUnavailable = false;
            return changed;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot reconcile Node metadata", error);
            boolean changed = !tab.nodeMetadataUnavailable;
            tab.nodeMetadataUnavailable = true;
            CodeLoveNotice.error(activity, R.string.cl_node_cleanup_failed);
            return changed;
        }
    }

    void reconcileExternalTabs() {
        snapshotActiveTab();
        String active = file == null ? null : file.getAbsolutePath();
        boolean changed = false;
        boolean conflict = false;
        boolean indicatorsChanged = false;
        String unavailableActive = null;
        // Each directory is queried at most once during this reconciliation.
        Map<ProjectStorage, Map<File, java.util.Set<String>>> nodeNames = new java.util.HashMap<>();
        for (String key : new ArrayList<>(openTabs.keySet())) {
            TabState tab = openTabs.get(key);
            if (!(tab.storage instanceof ProjectStorage)) continue;
            ProjectStorage projectStorage = (ProjectStorage) tab.storage;
            try {
                File resolved = projectStorage.resolveOpenDocument(tab.file, tab.recoveryTarget);
                if (resolved == null && projectStorage.confirmedLocalDeletion(tab.file, tab.recoveryTarget)) {
                    // Cancel queued checkpoints as well as the persisted draft. Never touch save journals.
                    recovery.clearDraft(tab.recoveryTarget);
                    openTabs.remove(key);
                    nodeEditor.forgetDeletedGraph(tab.file, tab.recoveryTarget);
                    changed = true;
                    continue;
                }
                if (resolved == null || !projectStorage.isFile(resolved)) {
                    if (tab.dirty || graphIsDirty(tab)) conflict = true;
                    else {
                        try { projectStorage.removeMissingNodeMetadata(tab.file, tab.recoveryTarget); }
                        catch (IOException | RuntimeException error) {
                            Log.w(TAG, "Cannot remove missing source metadata", error);
                            CodeLoveNotice.error(activity, R.string.cl_node_cleanup_failed);
                        }
                        nodeEditor.forgetCleanGraph(tab.file, tab.recoveryTarget);
                        openTabs.remove(key);
                        changed = true;
                    }
                    if (key.equals(active)) unavailableActive = key;
                    continue;
                }
                if (EditorTextCodec.isNonTextFilename(resolved.getName())) {
                    if (tab.dirty || graphIsDirty(tab)) conflict = true;
                    else {
                        nodeEditor.forgetCleanGraph(tab.file, tab.recoveryTarget);
                        openTabs.remove(key);
                        changed = true;
                    }
                    if (key.equals(active)) unavailableActive = key;
                    continue;
                }
                if (resolved.equals(tab.file) && tab.file.getName().toLowerCase(Locale.ROOT).endsWith(".lua")) {
                    java.util.Set<String> names = nodeNames.computeIfAbsent(projectStorage, ignored -> new java.util.HashMap<>())
                            .computeIfAbsent(tab.file.getParentFile(), projectStorage::nodeDiagramNames);
                    boolean hasDiagram = names.contains(tab.file.getName());
                    if (tab.hasNodeDiagram != hasDiagram) {
                        tab.hasNodeDiagram = hasDiagram;
                        indicatorsChanged = true;
                    }
                }
                String current = projectStorage.readText(resolved, MAX_BYTES);
                if (current == null) {
                    if (key.equals(active)) unavailableActive = key;
                    continue;
                }
                EditorRecoveryStore.Target resolvedTarget = projectStorage.recoveryTarget(resolved);
                boolean identityChanged = tab.recoveryTarget == null
                        || !tab.recoveryTarget.sameDocument(resolvedTarget);
                boolean moved = !resolved.equals(tab.file);
                boolean pending = tab.dirty || graphIsDirty(tab);
                if (pending && (moved || identityChanged)) {
                    // A path alone must never transfer unsaved work to another file.
                    if (!projectStorage.isLocal() || identityChanged || !current.equals(tab.original)
                            || openTabs.containsKey(resolved.getAbsolutePath())
                            || (graphIsDirty(tab) && !resolved.getName().toLowerCase(Locale.ROOT).endsWith(".lua"))) {
                        conflict = true;
                        if (key.equals(active)) unavailableActive = key;
                        continue;
                    }
                }
                if (tab.dirty && !moved) {
                    if (!current.equals(tab.original)) {
                        conflict = true;
                        if (key.equals(active)) unavailableActive = key;
                    }
                    continue;
                }
                if (moved || identityChanged) {
                    try {
                        if (!tab.dirty)
                            projectStorage.reconcileMovedNodeMetadata(tab.file, resolved, tab.recoveryTarget, resolvedTarget, current);
                    } catch (IOException | RuntimeException error) {
                        Log.w(TAG, "Cannot move associated Node metadata", error);
                        CodeLoveNotice.error(activity, R.string.cl_node_cleanup_failed);
                    }
                    TabState renamed = new TabState(resolved, tab.storage, current);
                    if (pending && !resolvedTarget.sameDocument(renamed.recoveryTarget)) {
                        conflict = true;
                        continue;
                    }
                    if (tab.dirty) {
                        // Draft keys use document identity. Replace its path without deleting the old record first.
                        recovery.checkpointDraft(resolvedTarget, tab.original, tab.text);
                        renamed.text = renamed.lastCheckpoint = tab.text;
                        renamed.dirty = true;
                    } else {
                        nodeEditor.forgetCleanGraph(tab.file, tab.recoveryTarget);
                        reconcileCleanNodeMetadata(renamed, current);
                    }
                    renamed.selection = tab.selection;
                    renamed.scrollY = tab.scrollY;
                    openTabs.remove(key);
                    String newKey = resolved.getAbsolutePath();
                    if (!openTabs.containsKey(newKey)) openTabs.put(newKey, renamed);
                    if (key.equals(active)) active = newKey;
                    changed = true;
                } else {
                    if (!current.equals(tab.original)) {
                        if (graphIsDirty(tab)) conflict = true;
                        tab.text = current;
                        tab.original = current;
                        changed = true;
                    }
                    if (!graphIsDirty(tab) && (tab.hasNodeDiagram || tab.nodeMetadataUnavailable)
                            && reconcileCleanNodeMetadata(tab, current)) indicatorsChanged = true;
                }
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Unable to reconcile open document", error);
                if (key.equals(active)) unavailableActive = key;
            }
        }
        if (changed) {
            TabState selected = active == null ? null : openTabs.get(active);
            if (selected == null && !openTabs.isEmpty()) {
                for (TabState tab : openTabs.values()) selected = tab;
            }
            if (selected == null) emptyEditor();
            else showTab(selected);
        } else if (indicatorsChanged) renderTabStrip();
        if (nodeMode && file != null) {
            TabState tab = openTabs.get(file.getAbsolutePath());
            if (file.getAbsolutePath().equals(unavailableActive)) nodeEditor.sourceUnavailable();
            else if (tab != null && tab.storage instanceof ProjectStorage && tab.recoveryTarget != null
                    && tab.file.getName().toLowerCase(Locale.ROOT).endsWith(".lua"))
                nodeEditor.reconcileFile(tab.file, tab.recoveryTarget, (ProjectStorage) tab.storage, tab.original);
        }
        updateEditingAccess();
        if (conflict) {
            ui.message(activity.getString(R.string.cl_file_changed_title),
                activity.getString(R.string.cl_file_changed_message), null,
                activity.getString(android.R.string.ok), () -> {});
        }
    }

    // Also handle deletion while Android keeps the editor resumed (e.g. split screen).
    void refreshMissingTabsBeforeSwitch() {
        for (String key : new ArrayList<>(openTabs.keySet())) {
            if (missingLocalPath(openTabs.get(key))) {
                reconcileExternalTabs();
                return;
            }
        }
    }

    private boolean missingLocalPath(TabState tab) {
        return tab != null && tab.storage instanceof ProjectStorage
                && ((ProjectStorage) tab.storage).isLocal()
                && java.nio.file.Files.notExists(tab.file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    private boolean refreshMissingTab(String key) {
        TabState tab = openTabs.get(key);
        if (!missingLocalPath(tab)) return false;
        reconcileExternalTabs();
        return openTabs.get(key) != tab;
    }

    private boolean closeTab(String key) {
        if (refreshMissingTab(key)) return true;
        snapshotActiveTab();
        TabState target = openTabs.get(key);
        if (target == null) return true;
        if (graphIsDirty(target)) {
            CodeLoveNotice.show(activity, R.string.cl_node_save_before_close);
            return false;
        }
        if (target.dirty) {
            // A recovered or externally superseded text draft can be inspected/copied,
            // but must never bypass the visual file's ownership lock.
            if (target.hasNodeDiagram || target.nodeMetadataUnavailable || nodeMode) {
                CodeLoveModal.confirm(activity, activity.getString(R.string.cl_recovery_title),
                        activity.getString(R.string.cl_node_discard_text_draft),
                        activity.getString(R.string.cl_recovery_discard_draft), () -> {
                            if (openTabs.get(key) != target || !target.dirty) return;
                            try {
                                if (target.recoveryTarget != null) recovery.clearDraft(target.recoveryTarget);
                                target.dirty = false;
                                target.text = target.original;
                                if (file != null && key.equals(file.getAbsolutePath())) showTab(target);
                                closeTab(key);
                            } catch (IOException error) {
                                Log.w(TAG, "Cannot discard read-only draft", error);
                                notifyRecoveryFailure();
                            }
                        }, () -> {});
            } else notifyUnsavedChanges();
            return false;
        }
        boolean activeRemoved = file != null && file.getAbsolutePath().equals(key);
        nodeEditor.forgetCleanGraph(target.file, target.recoveryTarget);
        openTabs.remove(key);
        if (activeRemoved) {
            if (openTabs.isEmpty()) emptyEditor();
            else {
                TabState last = null;
                for (TabState tab : openTabs.values()) last = tab;
                showTab(last);
            }
        } else renderTabStrip();
        return true;
    }

    /** O X do rodape fecha a aba atual. */
    boolean close() {
        if (file == null) return true;
        return closeTab(file.getAbsolutePath());
    }

    boolean hasUnsavedTabs() {
        if (dirty) return true;
        for (TabState tab : openTabs.values()) {
            if (tab.dirty) return true;
        }
        return false;
    }

    boolean closeAllTabs() {
        snapshotActiveTab();
        if (hasUnsavedNodeGraphs()) {
            CodeLoveNotice.show(activity, R.string.cl_node_save_before_close);
            return false;
        }
        if (hasUnsavedTabs()) {
            notifyUnsavedChanges();
            return false;
        }
        nodeEditor.clearSession();
        openTabs.clear();
        emptyEditor();
        return true;
    }

    /** Mantem exclusao, movimento e renomeacao seguros para todas as abas. */
    boolean closeTabsInside(File target) {
        return checkTabsInside(target, true);
    }

    boolean canCloseTabsInside(File target) {
        return checkTabsInside(target, false);
    }

    private boolean checkTabsInside(File target, boolean close) {
        if (target == null) return true;
        snapshotActiveTab();
        ArrayList<String> affected = new ArrayList<>();
        String prefix = target.getAbsolutePath();
        for (Map.Entry<String, TabState> entry : openTabs.entrySet()) {
            String path = entry.getKey();
            if (path.equals(prefix) || path.startsWith(prefix + File.separator)) {
                if (graphIsDirty(entry.getValue())) {
                    CodeLoveNotice.show(activity, R.string.cl_node_save_before_close);
                    return false;
                }
                if (entry.getValue().dirty) {
                    notifyUnsavedChanges();
                    return false;
                }
                affected.add(path);
            }
        }
        if (!close || affected.isEmpty()) return true;
        boolean activeRemoved = file != null && affected.contains(file.getAbsolutePath());
        for (String path : affected) {
            TabState tab = openTabs.remove(path);
            if (tab != null) nodeEditor.forgetCleanGraph(tab.file, tab.recoveryTarget);
        }
        if (activeRemoved) {
            if (openTabs.isEmpty()) emptyEditor();
            else {
                TabState last = null;
                for (TabState tab : openTabs.values()) last = tab;
                showTab(last);
            }
        } else renderTabStrip();
        return true;
    }

    boolean hasUnsavedChanges() {
        return dirty;
    }

    /** Grava agora, mas nunca sobrescreve silenciosamente uma alteracao externa. */
    boolean saveNow() {
        if (file == null || !dirty) {
            return true;
        }
        if (refreshMissingTab(file.getAbsolutePath())) return false;
        if (!canWriteTraditionalSource()) return false;
        if (textReadOnly) {
            CodeLoveNotice.show(activity, R.string.cl_node_generated_readonly);
            return false;
        }

        if (EditorTextCodec.isNonTextFilename(file.getName())) {
            CodeLoveNotice.show(activity, R.string.cl_file_not_text_editable);
            return false;
        }

        final String text = soraInput.getText().toString();
        final TabState expectedTab = openTabs.get(file.getAbsolutePath());
        final String current;
        try {
            requireTraditionalSaveTarget(expectedTab);
            current = storage != null ? storage.readText(file, MAX_BYTES) : readText(file);
        } catch (ProjectStorage.InterruptedSaveException error) {
            offerInterruptedSave(file, (ProjectStorage) storage, error, () -> null);
            return false;
        } catch (EditorTextCodec.InvalidEncodingException error) {
            CodeLoveNotice.error(activity, R.string.cl_invalid_utf8);
            return false;
        } catch (IOException e) {
            Log.w(TAG, "Nao foi possivel verificar o arquivo antes de salvar: " + file, e);
            notifySaveFailure();
            return false;
        }

        if (current == null) {
            notifySaveFailure();
            return false;
        }

        if (originalText == null || !originalText.equals(current)) {
            final File confirmedFile = file;
            final Storage confirmedStorage = storage;
            ui.message(activity.getString(R.string.cl_file_changed_title),
                activity.getString(R.string.cl_file_changed_message),
                activity.getString(R.string.cl_cancel),
                activity.getString(R.string.cl_overwrite), () -> {
                    if (!confirmedFile.equals(file) || storage != confirmedStorage
                        || openTabs.get(confirmedFile.getAbsolutePath()) != expectedTab
                        || !text.equals(soraInput.getText().toString())) return;
                    try {
                        requireTraditionalSaveTarget(expectedTab);
                        String latest = storage != null
                            ? storage.readText(file, MAX_BYTES) : readText(file);
                        if (latest == null) {
                            notifySaveFailure();
                        } else if (!current.equals(latest)) {
                            saveNow();
                        } else {
                            writeTextNow(text, latest);
                        }
                    } catch (IOException e) {
                        Log.w(TAG, "Falha ao verificar confirmacao de sobrescrita", e);
                        notifySaveFailure();
                    }
                });
            return false;
        }

        return writeTextNow(text, current);
    }

    private void requireTraditionalSaveTarget(TabState tab) throws IOException {
        if (!(storage instanceof ProjectStorage)) return;
        ProjectStorage saf = (ProjectStorage) storage;
        if (tab == null || tab.storage != saf || tab.recoveryTarget == null
                || !tab.file.equals(file) || !file.equals(saf.resolveRecoveryTarget(tab.recoveryTarget)))
            throw new IOException("SAF save target changed or is unavailable");
    }

    /** Recheck ownership on every textual save, including delayed confirmations. */
    private boolean canWriteTraditionalSource() {
        if (!(storage instanceof ProjectStorage) || file == null || !highlightLua) return true;
        try {
            ProjectStorage saf = (ProjectStorage) storage;
            if (saf.hasPendingNodeSave(file)) {
                CodeLoveNotice.show(activity, R.string.cl_recovery_close_pair_tab);
                return false;
            }
            String raw = saf.readNodeMetadata(file);
            if (raw == null) return true;
            String current = saf.readText(file, MAX_BYTES);
            if (current != null && NodeGraphStore.obsoleteForSource(raw, current)) return true;
            CodeLoveNotice.show(activity, R.string.cl_node_generated_readonly);
            return false;
        } catch (IOException | RuntimeException error) {
            Log.w(TAG, "Cannot verify textual ownership", error);
            notifySaveFailure();
            return false;
        }
    }

    private boolean writeTextNow(String text, String expectedCurrent) {
        if (file == null) return false;
        if (!canWriteTraditionalSource()) return false;
        if (nodeMode || textReadOnly) {
            CodeLoveNotice.show(activity, R.string.cl_node_generated_readonly);
            return false;
        }
        if (EditorTextCodec.isNonTextFilename(file.getName())) {
            CodeLoveNotice.show(activity, R.string.cl_file_not_text_editable);
            return false;
        }

        final byte[] encoded;
        try {
            encoded = EditorTextCodec.encode(text);
        } catch (EditorTextCodec.InvalidEncodingException error) {
            CodeLoveNotice.error(activity, R.string.cl_invalid_utf8);
            return false;
        }
        if (encoded.length > MAX_BYTES) {
            notifySaveFailure();
            return false;
        }
        TabState savingTab = openTabs.get(file.getAbsolutePath());
        if (savingTab != null && savingTab.recoveryTarget != null) {
            try {
                recovery.checkpointDraft(savingTab.recoveryTarget, originalText, text);
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Cannot checkpoint text before manual save", error);
                notifyRecoveryFailure();
            }
        }
        if (storage != null) {
            try {
                boolean saved;
                if (storage instanceof ProjectStorage) {
                    ProjectStorage saf = (ProjectStorage) storage;
                    if (savingTab == null || savingTab.recoveryTarget == null)
                        throw new IOException("Missing SAF save identity");
                    saved = saf.writeTextChecked(file, savingTab.recoveryTarget, expectedCurrent, text);
                } else saved = storage.writeText(file, text);
                if (!saved) {
                    notifySaveFailure();
                    return false;
                }
            } catch (ProjectStorage.InterruptedSaveException error) {
                offerInterruptedSave(file, (ProjectStorage) storage, error, () -> null);
                return false;
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "Cannot confirm save target", error);
                notifySaveFailure();
                return false;
            }
        } else {
            File parent = file.getParentFile();
            File temp = null;
            byte[] data = encoded;

            try {
                if (parent == null || !parent.isDirectory()) {
                    throw new IOException("A pasta do arquivo nao esta disponivel.");
                }

                temp = File.createTempFile("codelove-save-", ".tmp", parent);
                try (FileOutputStream out = new FileOutputStream(temp)) {
                    out.write(data);
                    out.flush();
                    out.getFD().sync();
                }

                if (!temp.renameTo(file)) {
                    throw new IOException("Nao foi possivel substituir o arquivo original.");
                }
            } catch (IOException e) {
                Log.w(TAG, "Falha ao salvar " + file, e);
                if (temp != null) temp.delete();
                notifySaveFailure();
                return false;
            }
        }

        originalText = text;
        dirty = false;
        saveFailureNotified = false;
        TabState tab = openTabs.get(file.getAbsolutePath());
        if (tab != null) {
            tab.text = text;
            tab.original = text;
            tab.dirty = false;
            tab.lastCheckpoint = null;
            if (tab.recoveryTarget != null) {
                try {
                    recovery.clearDraft(tab.recoveryTarget);
                } catch (IOException error) {
                    Log.w(TAG, "Cannot clear saved draft", error);
                    notifyRecoveryFailure();
                }
            }
        }
        if (tab != null && reconcileCleanNodeMetadata(tab, text))
            listener.onNodeMetadataChanged();
        renderTabStrip();
        listener.onSaved(file);
        return true;
    }

    private void notifyUnsavedChanges() {
        CodeLoveNotice.show(activity, activity.getString(R.string.cl_save_before_switch));
    }

    private void notifySaveFailure() {
        if (saveFailureNotified) {
            return;
        }
        saveFailureNotified = true;
        CodeLoveNotice.error(activity, activity.getString(R.string.cl_save_failure));
    }

    /** Le um arquivo de texto. Devolve nulo se for grande demais ou binario. */
    private static String readText(File target) throws EditorTextCodec.InvalidEncodingException {
        if (!target.isFile() || target.length() > MAX_BYTES) {
            return null;
        }
        try (FileInputStream in = new FileInputStream(target)) {
            byte[] data = new byte[(int) target.length()];
            int total = 0;
            while (total < data.length) {
                int read = in.read(data, total, data.length - total);
                if (read < 0) {
                    break;
                }
                total += read;
            }
            for (int i = 0; i < total; i++) {
                if (data[i] == 0) {
                    return null; // tem byte nulo: e binario
                }
            }
            return EditorTextCodec.decode(data, total);
        } catch (EditorTextCodec.InvalidEncodingException e) {
            throw e;
        } catch (IOException e) {
            return null;
        }
    }

    /** Read-only Node previews keep the original palette. */
    static EditorColorScheme createSoraColorScheme() {
        return createSoraColorScheme(LuaSyntaxPalette.DEFAULT);
    }

    private static EditorColorScheme createSoraColorScheme(LuaSyntaxPalette palette) {
        boolean light = Workspace.isLightTheme();
        int background = Workspace.COLOR_PANEL;
        int text = Workspace.COLOR_TEXT;
        int muted = Workspace.COLOR_MUTED;
        int accent = Workspace.COLOR_FOLDER;
        int popup = Workspace.COLOR_FIELD;
        int border = Workspace.COLOR_BORDER;
        int selection = Workspace.accent().selection(light);
        int matched = Workspace.accent().matchedText(light);
        int completionSelection = Workspace.accent().completionBackground(light);
        int scrollNormal = light ? 0xFF777777 : 0xFFAAAAAA;
        int scrollPressed = light ? 0xFF555555 : 0xFFCCCCCC;
        int actionIcon = light ? 0xFF596173 : 0xFFC9CEDA;

        EditorColorScheme colors = new EditorColorScheme();
        colors.setColor(EditorColorScheme.WHOLE_BACKGROUND, background);
        colors.setColor(EditorColorScheme.LINE_NUMBER_BACKGROUND, background);
        colors.setColor(EditorColorScheme.TEXT_NORMAL, text);
        colors.setColor(EditorColorScheme.LINE_NUMBER, muted);
        colors.setColor(EditorColorScheme.LINE_NUMBER_CURRENT, accent);
        colors.setColor(EditorColorScheme.SELECTION_INSERT, accent);
        colors.setColor(EditorColorScheme.SELECTION_HANDLE, accent);
        colors.setColor(EditorColorScheme.SELECTED_TEXT_BACKGROUND, selection);
        colors.setColor(EditorColorScheme.MATCHED_TEXT_BACKGROUND, Workspace.actionBackground(accent));
        colors.setColor(EditorColorScheme.MATCHED_TEXT_BORDER, accent);
        colors.setColor(EditorColorScheme.COMPLETION_WND_BACKGROUND, popup);
        colors.setColor(EditorColorScheme.COMPLETION_WND_CORNER, border);
        colors.setColor(EditorColorScheme.COMPLETION_WND_TEXT_PRIMARY, text);
        colors.setColor(EditorColorScheme.COMPLETION_WND_TEXT_SECONDARY, muted);
        colors.setColor(EditorColorScheme.COMPLETION_WND_TEXT_MATCHED, matched);
        colors.setColor(EditorColorScheme.COMPLETION_WND_ITEM_CURRENT, completionSelection);
        colors.setColor(EditorColorScheme.PROBLEM_ERROR, light ? 0xFFB3261E : 0xFFFF8C86);
        colors.setColor(EditorColorScheme.SCROLL_BAR_THUMB, scrollNormal);
        colors.setColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED, scrollPressed);
        colors.setColor(EditorColorScheme.SCROLL_BAR_TRACK, 0x00000000);
        colors.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_BACKGROUND, popup);
        colors.setColor(EditorColorScheme.TEXT_ACTION_WINDOW_ICON_COLOR, actionIcon);
        colors.setColor(CodeLoveLuaLanguage.KEYWORD_COLOR_ID, palette.color(LuaSyntax.KEYWORD, light, text));
        colors.setColor(CodeLoveLuaLanguage.NUMBER_COLOR_ID, palette.color(LuaSyntax.NUMBER, light, text));
        colors.setColor(CodeLoveLuaLanguage.STRING_COLOR_ID, palette.color(LuaSyntax.STRING, light, text));
        colors.setColor(CodeLoveLuaLanguage.COMMENT_COLOR_ID, palette.color(LuaSyntax.COMMENT, light, text));
        colors.setColor(CodeLoveLuaLanguage.IDENTIFIER_COLOR_ID, palette.color(LuaSyntax.IDENTIFIER, light, text));
        colors.setColor(CodeLoveLuaLanguage.FUNCTION_COLOR_ID, palette.color(LuaSyntax.FUNCTION, light, text));
        colors.setColor(CodeLoveLuaLanguage.OPERATOR_COLOR_ID, palette.color(LuaSyntax.OPERATOR, light, text));
        colors.setColor(CodeLoveLuaLanguage.API_COLOR_ID, palette.color(LuaSyntax.API, light, text));
        return colors;
    }

    void applySoraAppearance() {
        if (luaDiagnostics != null) luaDiagnostics.applyAppearance();
        LuaSyntaxPalette palette = Workspace.syntaxPalette(
            activity.getSharedPreferences("codelove", android.content.Context.MODE_PRIVATE));
        EditorColorScheme scheme = createSoraColorScheme(palette);
        soraInput.setColorScheme(scheme);
        final int scrollNormalColor = scheme.getColor(EditorColorScheme.SCROLL_BAR_THUMB);
        final int scrollPressedColor = scheme.getColor(EditorColorScheme.SCROLL_BAR_THUMB_PRESSED);
        // Mantem o scroll arrastavel do Sora, com indicador neutro arredondado.
        StateListDrawable scrollbarThumb = new StateListDrawable();
        scrollbarThumb.addState(new int[]{android.R.attr.state_pressed},
            thinScrollThumb(scrollPressedColor, true));
        scrollbarThumb.addState(new int[]{},
            thinScrollThumb(scrollNormalColor, true));
        soraInput.setVerticalScrollbarThumbDrawable(scrollbarThumb);
        StateListDrawable horizontalThumb = new StateListDrawable();
        horizontalThumb.addState(new int[]{android.R.attr.state_pressed},
            thinScrollThumb(scrollPressedColor, false));
        horizontalThumb.addState(new int[]{},
            thinScrollThumb(scrollNormalColor, false));
        soraInput.setHorizontalScrollbarThumbDrawable(horizontalThumb);
        // Reutiliza o painel de selecao do Sora: mesmos comandos e gestos,
        // somente a superficie e os botoes sao tematizados.
        io.github.rosemoe.sora.widget.component.EditorTextActionWindow selectionWindow =
            soraInput.getComponent(
                io.github.rosemoe.sora.widget.component.EditorTextActionWindow.class);
        GradientDrawable selectionBackground = box(Workspace.COLOR_FIELD, 14, true);
        selectionWindow.getView().setBackground(selectionBackground);
        selectionWindow.getView().setElevation(dp(7));
        styleSelectionActions(selectionWindow.getView());
    }

    private Drawable thinScrollThumb(int color, boolean vertical) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(2));
        // Sora retains its full 10dp touch rectangle; only the visible thumb
        // is inset to 3dp, near the outer edge like the file tree scrollbar.
        int inset = dp(6);
        int edge = dp(1);
        return vertical ? new InsetDrawable(drawable, inset, 0, edge, 0)
            : new InsetDrawable(drawable, 0, inset, 0, edge);
    }

    /** Tematiza os botoes existentes; nao recria suas acoes de edicao. */
    private void styleSelectionActions(View root) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) root;
        for (int i = 0; i < group.getChildCount(); i++) {
            View item = group.getChildAt(i);
            if (item instanceof ImageButton) {
                GradientDrawable pressed = box(
                    Workspace.accent().pressedBackground(Workspace.isLightTheme()), 10, false);
                RippleDrawable ripple = new RippleDrawable(
                    ColorStateList.valueOf(Workspace.accent().ripple(Workspace.isLightTheme())),
                    box(Workspace.COLOR_FIELD, 10, false), pressed);
                item.setBackground(ripple);
            } else if (item instanceof ViewGroup) {
                styleSelectionActions(item);
            }
        }
    }

    private int dp(int value) {
        float density = activity.getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }

    private GradientDrawable box(int color, int radiusDp, boolean border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        if (border) {
            drawable.setStroke(Math.max(1, dp(1)), Workspace.COLOR_BORDER);
        }
        return drawable;
    }
}
