// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.view.Gravity;
import android.graphics.drawable.GradientDrawable;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.EditorReleaseEvent;
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticProvider;
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticRegion;

/** Debounced syntax-only analysis; one native parser job in flight per editor. */
final class CodeLoveLuaDiagnostics {
    private static final long IDLE_MS = 500L;
    private static final boolean NATIVE_AVAILABLE;
    static {
        boolean loaded;
        try {
            System.loadLibrary("codelove_diagnostics");
            loaded = true;
        } catch (LinkageError | SecurityException error) {
            Log.w("CodeLove", "Lua diagnostics library unavailable", error);
            loaded = false;
        }
        NATIVE_AVAILABLE = loaded;
    }

    private static native byte[] nativeCheck(byte[] source);

    private final Activity activity;
    private final io.github.rosemoe.sora.widget.CodeEditor editor;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "CodeLove-LuaDiagnostics");
        thread.setDaemon(true);
        return thread;
    });
    private final LinearLayout status;
    private final TextView statusText;
    private final WorkspaceIconView statusIcon;
    private final Runnable check = this::launch;
    private DiagnosticRegion region;
    private LuaDiagnostic displayed;
    private final DiagnosticProvider provider = container -> {
        if (region != null) container.addDiagnostic(region);
    };
    private boolean enabled, closed, running, waiting;
    private long revision;

    CodeLoveLuaDiagnostics(Activity activity, io.github.rosemoe.sora.widget.CodeEditor editor) {
        this.activity = activity;
        this.editor = editor;
        status = new LinearLayout(activity);
        status.setGravity(Gravity.CENTER_VERTICAL);
        status.setPadding(dp(10), dp(7), dp(10), dp(7));
        statusIcon = new WorkspaceIconView(activity, WorkspaceIconView.INFO, Workspace.COLOR_MUTED);
        statusIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(16), dp(16));
        iconParams.rightMargin = dp(8);
        status.addView(statusIcon, iconParams);
        statusText = new TextView(activity);
        statusText.setTextSize(12);
        statusText.setMaxLines(2);
        statusText.setEllipsize(TextUtils.TruncateAt.END);
        status.addView(statusText, new LinearLayout.LayoutParams(0, -2, 1f));
        status.setFocusable(true);
        status.setVisibility(View.GONE);
        status.setOnClickListener(v -> {
            if (displayed != null) {
                CodeLoveModal.message(activity, activity.getString(R.string.cl_lua_syntax_error),
                        diagnosticDetail(displayed), activity.getString(android.R.string.ok));
            }
        });
        applyAppearance();
        editor.registerDiagnosticProvider(provider);
        editor.subscribeAlways(ContentChangeEvent.class, event -> schedule());
        editor.subscribeAlways(EditorReleaseEvent.class, event -> close());
    }

    View getStatusView() { return status; }

    void applyLanguage() {
        if (closed || status.getVisibility() != View.VISIBLE) return;
        statusText.setText(displayed == null
                ? activity.getString(R.string.cl_lua_diagnostics_unavailable)
                : diagnosticText(displayed));
    }

    void applyAppearance() {
        int color = Workspace.isLightTheme() ? 0xFFB3261E : 0xFFFF8C86;
        statusText.setTextColor(color);
        statusIcon.setAppearanceColor(color);
        GradientDrawable background = new GradientDrawable();
        background.setColor(Workspace.COLOR_FIELD);
        background.setCornerRadius(dp(8));
        background.setStroke(dp(1), Workspace.COLOR_BORDER);
        status.setBackground(background);
    }

    void setEnabled(boolean value) {
        if (enabled == value || closed) return;
        enabled = value;
        schedule();
    }

    private void schedule() {
        if (closed) return;
        revision++;
        waiting = false;
        main.removeCallbacks(check);
        clear();
        if (enabled) main.postDelayed(check, IDLE_MS);
    }

    private void launch() {
        if (closed || !enabled) return;
        if (running) {
            waiting = true;
            return;
        }
        if (!NATIVE_AVAILABLE || editor.getText().length() > EditorRecoveryStore.MAX_BYTES) {
            unavailable();
            return;
        }
        final long version = revision;
        final String source = editor.getText().toString();
        running = true;
        worker.execute(() -> {
            LuaDiagnostic result = null;
            boolean failed = false;
            try {
                byte[] encoded = EditorTextCodec.encode(source);
                if (encoded.length > EditorRecoveryStore.MAX_BYTES) {
                    failed = true;
                } else {
                    byte[] error = nativeCheck(encoded);
                    if (error != null) result = LuaDiagnostic.parse(source, new String(error, StandardCharsets.UTF_8));
                }
            } catch (EditorTextCodec.InvalidEncodingException | RuntimeException | LinkageError error) {
                failed = true;
                Log.w("CodeLove", "Lua syntax analysis unavailable", error);
            }
            final LuaDiagnostic diagnostic = result;
            final boolean unavailable = failed;
            main.post(() -> finish(version, diagnostic, unavailable));
        });
    }

    private void finish(long version, LuaDiagnostic result, boolean failed) {
        running = false;
        if (closed) return;
        if (enabled && revision == version) {
            if (failed) unavailable();
            else if (result != null) apply(result);
        }
        if (waiting) {
            waiting = false;
            launch();
        }
    }

    private int dp(float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private String localizedMessage(String message) {
        java.util.regex.Matcher expected = java.util.regex.Pattern
                .compile("^(.+) expected near (.+)$").matcher(message);
        if (expected.matches())
            return activity.getString(R.string.cl_lua_expected_near, expected.group(1), expected.group(2));
        String[] prefixes = {"unexpected symbol near ", "malformed number near ",
                "unfinished string near ", "unfinished long string near ", "unfinished long comment near "};
        int[] labels = {R.string.cl_lua_unexpected_near, R.string.cl_lua_malformed_number,
                R.string.cl_lua_unfinished_string, R.string.cl_lua_unfinished_long_string,
                R.string.cl_lua_unfinished_long_comment};
        for (int i = 0; i < prefixes.length; i++)
            if (message.startsWith(prefixes[i]))
                return activity.getString(labels[i], message.substring(prefixes[i].length()));
        return message;
    }

    private String diagnosticText(LuaDiagnostic result) {
        String message = localizedMessage(result.message);
        if (result.hintLine > 0)
            return activity.getString(R.string.cl_lua_possible_line, result.hintLine, message);
        return result.line > 0
                ? activity.getString(R.string.cl_lua_syntax_line, result.line, message)
                : message;
    }

    private String diagnosticDetail(LuaDiagnostic result) {
        String detail = diagnosticText(result);
        if (result.hintLine > 0)
            detail += "\n" + activity.getString(R.string.cl_lua_detected_line, result.line);
        if (!localizedMessage(result.message).equals(result.message))
            detail += "\n\n" + result.message;
        return detail;
    }

    private void apply(LuaDiagnostic result) {
        displayed = result;
        if (result.hasRegion() && result.end <= editor.getText().length()) {
            // Keep Sora's underline. The status row owns the message and tap-for-details action.
            region = new DiagnosticRegion(result.start, result.end, DiagnosticRegion.SEVERITY_ERROR, 1L);
            editor.invalidateDiagnostics();
        }
        status.setVisibility(View.VISIBLE);
        applyLanguage();
    }

    private void unavailable() {
        clear();
        status.setVisibility(View.VISIBLE);
        applyLanguage();
    }

    private void clear() {
        displayed = null;
        status.setVisibility(View.GONE);
        if (region != null) {
            region = null;
            editor.invalidateDiagnostics();
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        enabled = false;
        waiting = false;
        main.removeCallbacks(check);
        region = null;
        displayed = null;
        editor.unregisterDiagnosticProvider(provider);
        worker.shutdownNow();
    }
}
