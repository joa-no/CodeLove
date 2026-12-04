package org.love2d.android;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.rosemoe.sora.event.ContentChangeEvent;
import io.github.rosemoe.sora.event.EditorReleaseEvent;
import io.github.rosemoe.sora.lang.diagnostic.DiagnosticDetail;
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
    private final TextView status;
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
        status = new TextView(activity);
        status.setTextSize(12);
        status.setMaxLines(2);
        status.setEllipsize(TextUtils.TruncateAt.END);
        int padding = Math.round(6 * activity.getResources().getDisplayMetrics().density);
        status.setPadding(padding, padding, padding, padding);
        status.setVisibility(View.GONE);
        status.setOnClickListener(v -> {
            if (displayed != null) {
                CodeLoveModal.message(activity, activity.getString(R.string.cl_lua_syntax_error),
                        diagnosticText(displayed), activity.getString(android.R.string.ok));
            }
        });
        applyAppearance();
        editor.registerDiagnosticProvider(provider);
        editor.subscribeAlways(ContentChangeEvent.class, event -> schedule());
        editor.subscribeAlways(EditorReleaseEvent.class, event -> close());
    }

    View getStatusView() { return status; }

    void applyAppearance() {
        status.setTextColor(Workspace.isLightTheme() ? 0xFFB3261E : 0xFFFF8C86);
        status.setBackgroundColor(Workspace.COLOR_FIELD);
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

    private String diagnosticText(LuaDiagnostic result) {
        return result.line > 0
                ? activity.getString(R.string.cl_lua_syntax_line, result.line, result.message)
                : result.message;
    }

    private void apply(LuaDiagnostic result) {
        displayed = result;
        if (result.hasRegion() && result.end <= editor.getText().length()) {
            region = new DiagnosticRegion(result.start, result.end, DiagnosticRegion.SEVERITY_ERROR,
                    1L, new DiagnosticDetail(activity.getString(R.string.cl_lua_syntax_error),
                            diagnosticText(result), null, null));
            editor.invalidateDiagnostics();
        }
        status.setText(diagnosticText(result));
        status.setVisibility(View.VISIBLE);
    }

    private void unavailable() {
        clear();
        status.setText(R.string.cl_lua_diagnostics_unavailable);
        status.setVisibility(View.VISIBLE);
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
