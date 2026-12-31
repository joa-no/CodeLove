// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.PublishSearchResultEvent;
import io.github.rosemoe.sora.event.SelectionChangeEvent;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorSearcher;

/** Temporary search controls. Sora owns matching, highlights, selection and single replacement. */
final class CodeLoveFindBar {
    private final Activity activity;
    private final CodeEditor editor;
    private final EditorSearcher searcher;
    private final long maxBytes;
    private final LinearLayout bar, replaceHeader, replaceRow;
    private final EditText query, replacement;
    private final TextView count, replaceLabel, replaceOne, replaceAll;
    private final IconButton toggle, previous, next, close;
    private final WorkspaceIconView expandIcon;
    private boolean available, editable, active, expanded, waiting, jumpOnResult;
    private int revision;

    CodeLoveFindBar(Activity activity, CodeEditor editor, long maxBytes) {
        this.activity = activity;
        this.editor = editor;
        this.searcher = editor.getSearcher();
        this.maxBytes = maxBytes;
        bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setVisibility(View.GONE);

        toggle = new IconButton(WorkspaceIconView.SEARCH, R.string.cl_find_open, () -> {
            if (active) closeFromUser();
            else open();
        });

        LinearLayout searchRow = row();
        query = field(EditorInfo.IME_ACTION_SEARCH);
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int old, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable value) { startSearch(); }
        });
        query.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            move(false);
            return true;
        });
        searchRow.addView(query, new LinearLayout.LayoutParams(0, dp(40), 1f));
        count = new TextView(activity);
        count.setTextSize(12);
        count.setGravity(Gravity.CENTER);
        count.setMinWidth(dp(38));
        count.setPadding(dp(4), 0, dp(4), 0);
        count.setSingleLine(true);
        searchRow.addView(count, new LinearLayout.LayoutParams(-2, dp(40)));
        previous = new IconButton(WorkspaceIconView.CHEVRON_UP, R.string.cl_find_previous, () -> move(true));
        next = new IconButton(WorkspaceIconView.CHEVRON_DOWN, R.string.cl_find_next, () -> move(false));
        close = new IconButton(WorkspaceIconView.CLOSE, R.string.cl_close, this::closeFromUser);
        for (IconButton button : new IconButton[]{previous, next, close})
            searchRow.addView(button, new LinearLayout.LayoutParams(dp(36), dp(40)));
        bar.addView(searchRow, new LinearLayout.LayoutParams(-1, -2));

        replaceHeader = row();
        expandIcon = new WorkspaceIconView(activity, WorkspaceIconView.CHEVRON_RIGHT, Workspace.COLOR_MUTED);
        expandIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        replaceHeader.addView(expandIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        replaceLabel = new TextView(activity);
        replaceLabel.setTextSize(13);
        replaceLabel.setGravity(Gravity.CENTER_VERTICAL);
        replaceHeader.addView(replaceLabel, new LinearLayout.LayoutParams(0, -1, 1f));
        replaceHeader.setFocusable(true);
        replaceHeader.setOnClickListener(v -> setExpanded(!expanded));
        bar.addView(replaceHeader, new LinearLayout.LayoutParams(-1, dp(34)));

        replaceRow = row();
        replacement = field(EditorInfo.IME_ACTION_DONE);
        replacement.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            hideInput();
            return true;
        });
        replaceRow.addView(replacement, new LinearLayout.LayoutParams(0, dp(40), 1f));
        replaceOne = action(R.string.cl_find_one, R.string.cl_find_replace_one, this::replaceSelected);
        replaceAll = action(R.string.cl_find_all, R.string.cl_find_replace_all, this::replaceEveryMatch);
        for (TextView button : new TextView[]{replaceOne, replaceAll}) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, dp(40));
            params.leftMargin = dp(4);
            replaceRow.addView(button, params);
        }
        bar.addView(replaceRow, new LinearLayout.LayoutParams(-1, -2));
        replaceRow.setVisibility(View.GONE);

        // Sora computes results asynchronously and re-runs the query after edits, undo and redo.
        editor.subscribeAlways(ContentChangeEvent.class, event -> {
            if (active && searcher.hasQuery()) {
                revision++;
                waiting = true;
                refresh();
            }
        });
        editor.subscribeAlways(PublishSearchResultEvent.class, event -> {
            int expected = revision;
            // PublishSearchResultEvent precedes the searcher's final thread cleanup.
            editor.post(() -> {
                if (!active || expected != revision || !searcher.hasQuery()) return;
                waiting = false;
                if (jumpOnResult) {
                    jumpOnResult = false;
                    if (!searcher.isMatchedPositionSelected()) keepInputFocus(searcher::gotoNext);
                }
                refresh();
            });
        });
        editor.subscribeAlways(SelectionChangeEvent.class, event -> {
            if (active && !waiting) refresh();
        });
        applyLanguage();
        applyAppearance();
        setAvailable(false, false);
    }

    View view() { return bar; }
    View button() { return toggle; }

    void setAvailable(boolean available, boolean editable) {
        this.available = available;
        this.editable = editable;
        toggle.setVisibility(available ? View.VISIBLE : View.GONE);
        if (!available) dismiss();
        else if (!editable) setExpanded(false);
        replaceHeader.setVisibility(editable ? View.VISIBLE : View.GONE);
        refresh();
    }

    private void open() {
        if (!available || active) return;
        active = true;
        bar.setVisibility(View.VISIBLE);
        applyAppearance();
        query.requestFocus();
        query.post(() -> {
            if (active && query.hasFocus()) {
                InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (keyboard != null) keyboard.showSoftInput(query, InputMethodManager.SHOW_IMPLICIT);
            }
        });
        refresh();
    }

    private void closeFromUser() {
        dismiss();
        if (available) editor.requestFocus();
    }

    boolean dismiss() {
        if (!active) return false;
        // Clear the result selection as well as the search highlight, without editing the file.
        if (!waiting && searcher.hasQuery() && searcher.isMatchedPositionSelected()) collapseSelection();
        active = false;
        revision++;
        waiting = false;
        jumpOnResult = false;
        if (searcher.hasQuery()) searcher.stopSearch();
        editor.invalidate();
        hideInput();
        bar.setVisibility(View.GONE);
        query.setText("");
        replacement.setText("");
        setExpanded(false);
        applyAppearance();
        return true;
    }

    private void hideInput() {
        View focused = query.hasFocus() ? query : replacement.hasFocus() ? replacement : null;
        if (focused == null) return;
        InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(focused.getWindowToken(), 0);
        focused.clearFocus();
    }

    private void collapseSelection() {
        var pos = editor.getCursor().left();
        editor.setSelection(pos.line, pos.column, false);
    }

    private void startSearch() {
        if (!active) return;
        String text = query.getText().toString();
        if (!waiting && searcher.hasQuery() && searcher.isMatchedPositionSelected()) collapseSelection();
        revision++;
        if (text.isEmpty()) {
            waiting = false;
            jumpOnResult = false;
            if (searcher.hasQuery()) searcher.stopSearch();
            editor.invalidate();
        } else {
            waiting = true;
            jumpOnResult = true;
            // Literal, case-sensitive search matches Lua identifiers and accepts punctuation.
            searcher.search(text, new EditorSearcher.SearchOptions(EditorSearcher.SearchOptions.TYPE_NORMAL, false));
        }
        refresh();
    }

    private void keepInputFocus(Runnable action) {
        if (!query.hasFocus() && !replacement.hasFocus()) {
            action.run();
            return;
        }
        // Sora requests focus when selecting a match. Prevent that request from
        // redirecting the IME while the user is typing in either search field.
        int focusability = editor.getFocusable();
        boolean touchFocusable = editor.isFocusableInTouchMode();
        editor.setFocusable(false);
        try {
            action.run();
        } finally {
            editor.setFocusableInTouchMode(touchFocusable);
            editor.setFocusable(focusability);
        }
    }

    private void move(boolean backwards) {
        if (!active || waiting || !searcher.hasQuery()) return;
        keepInputFocus(() -> {
            if (backwards) searcher.gotoPrevious();
            else searcher.gotoNext();
        });
        refresh();
    }

    private boolean canReplace() {
        return active && available && editable && editor.isEditable() && !waiting
                && searcher.hasQuery() && searcher.getMatchedPositionCount() > 0;
    }

    private void replaceSelected() {
        if (!canReplace()) return;
        if (!searcher.isMatchedPositionSelected() || query.getText().toString().equals(replacement.getText().toString())) {
            move(false);
            return;
        }
        jumpOnResult = true;
        keepInputFocus(() -> searcher.replaceCurrentMatch(replacement.getText().toString()));
    }

    private void replaceEveryMatch() {
        if (!canReplace()) return;
        // Avoid Sora's asynchronous, full-document native progress dialog:
        // the bounded literal transform is applied to this exact open Content on the UI thread.
        var content = editor.getText();
        String original = content.toString();
        final String updated;
        try {
            updated = EditorSearchReplace.all(original, query.getText().toString(),
                    replacement.getText().toString(), maxBytes);
        } catch (EditorSearchReplace.TooLarge tooLarge) {
            CodeLoveNotice.error(activity, R.string.cl_find_too_large);
            return;
        } catch (EditorTextCodec.InvalidEncodingException invalid) {
            CodeLoveNotice.error(activity, R.string.cl_invalid_utf8);
            return;
        }
        if (original.equals(updated)) return;
        int caret = editor.getCursor().getLeft();
        keepInputFocus(() -> {
            content.beginBatchEdit();
            try {
                content.replace(0, content.length(), updated);
            } finally {
                content.endBatchEdit();
            }
            var pos = content.getIndexer().getCharPosition(Math.min(caret, content.length()));
            editor.setSelection(pos.line, pos.column, true);
        });
    }

    private void setExpanded(boolean value) {
        expanded = value && editable;
        replaceRow.setVisibility(expanded ? View.VISIBLE : View.GONE);
        expandIcon.setKind(expanded ? WorkspaceIconView.CHEVRON_DOWN : WorkspaceIconView.CHEVRON_RIGHT);
        replaceHeader.setSelected(expanded);
        if (!expanded && replacement.hasFocus()) {
            hideInput();
            if (active) query.requestFocus();
        }
    }

    private void refresh() {
        boolean result = active && !waiting && searcher.hasQuery();
        int total = result ? searcher.getMatchedPositionCount() : 0;
        int index = total == 0 ? 0 : Math.max(0, searcher.getCurrentMatchedPositionIndex() + 1);
        count.setText(waiting ? "…" : result ? index + "/" + total : "");
        count.setContentDescription(waiting ? activity.getString(R.string.cl_find_searching)
                : activity.getString(R.string.cl_find_count, index, total));
        enabled(previous, total > 0);
        enabled(next, total > 0);
        enabled(replaceOne, total > 0 && editable && editor.isEditable());
        enabled(replaceAll, total > 0 && editable && editor.isEditable());
    }

    private void enabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        view.setAlpha(enabled ? 1f : .4f);
    }

    void applyLanguage() {
        query.setHint(R.string.cl_find_hint);
        replacement.setHint(R.string.cl_find_replace_hint);
        replaceLabel.setText(R.string.cl_find_replace);
        replaceOne.setText(R.string.cl_find_one);
        replaceAll.setText(R.string.cl_find_all);
        for (IconButton button : new IconButton[]{toggle, previous, next, close}) button.localize();
        replaceHeader.setContentDescription(activity.getString(R.string.cl_find_replace));
        label(replaceOne, R.string.cl_find_replace_one);
        label(replaceAll, R.string.cl_find_replace_all);
        refresh();
    }

    void applyAppearance() {
        for (EditText field : new EditText[]{query, replacement}) {
            CodeLoveEditText.applySelectionAppearance(field);
            field.setTextColor(Workspace.COLOR_TEXT);
            field.setHintTextColor(Workspace.COLOR_MUTED);
            field.setBackground(CodeLoveModal.background(activity, Workspace.COLOR_FIELD, 9, true));
        }
        count.setTextColor(Workspace.COLOR_MUTED);
        replaceLabel.setTextColor(Workspace.COLOR_MUTED);
        expandIcon.setAppearanceColor(Workspace.COLOR_MUTED);
        for (IconButton button : new IconButton[]{toggle, previous, next, close}) {
            boolean selected = button == toggle && active;
            button.setSelected(selected);
            button.icon.setAppearanceColor(selected ? Workspace.COLOR_FOLDER : Workspace.COLOR_TEXT);
            button.setBackground(CodeLoveModal.background(activity,
                    selected ? Workspace.actionBackground(Workspace.COLOR_FOLDER) : Workspace.COLOR_FIELD,
                    10, false));
        }
        for (TextView button : new TextView[]{replaceOne, replaceAll}) {
            button.setTextColor(Workspace.COLOR_FOLDER);
            button.setBackground(CodeLoveModal.background(activity, Workspace.COLOR_FIELD, 9, true));
        }
        refresh();
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private EditText field(int action) {
        EditText input = new CodeLoveEditText(activity);
        input.setSingleLine(true);
        input.setTextSize(14);
        input.setPadding(dp(9), 0, dp(9), 0);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(action | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        return input;
    }

    private TextView action(int text, int description, Runnable action) {
        TextView button = new TextView(activity);
        button.setText(text);
        button.setTextSize(13);
        button.setSingleLine(true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setFocusable(true);
        button.setOnClickListener(v -> action.run());
        label(button, description);
        return button;
    }

    private void label(View view, int label) {
        String text = activity.getString(label);
        view.setContentDescription(text);
        view.setTooltipText(text);
    }

    private int dp(float value) { return CodeLoveDialogHeader.dp(activity, value); }

    private final class IconButton extends FrameLayout {
        final WorkspaceIconView icon;
        final int labelId;
        IconButton(int kind, int labelId, Runnable action) {
            super(CodeLoveFindBar.this.activity);
            this.labelId = labelId;
            icon = new WorkspaceIconView(activity, kind, Workspace.COLOR_TEXT);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(icon, new LayoutParams(dp(20), dp(20), Gravity.CENTER));
            setFocusable(true);
            setOnClickListener(v -> action.run());
            localize();
        }
        void localize() { label(this, labelId); }
    }
}
