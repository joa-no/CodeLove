// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.RelativeLayout;

/** Editor CodeLove independente da superficie SDL. */
public final class EditorActivity extends Activity {
    private Context originalLanguageContext;
    private android.content.res.Resources localizedResources;
    private CodeLoveUpdater updater;

    void updateLanguageResources(String selected) {
        localizedResources = CodeLoveLocale.forLanguage(originalLanguageContext, selected)
            .getResources();
    }

    @Override
    public android.content.res.Resources getResources() {
        return localizedResources != null ? localizedResources : super.getResources();
    }

    /** Layout decisions must use the host window, not a localized resource snapshot. */
    int windowOrientation() {
        return super.getResources().getConfiguration().orientation;
    }

    @Override
    protected void attachBaseContext(Context base) {
        // Aplica a escolha antes de qualquer view/Resources ser criada.
        originalLanguageContext = base;
        super.attachBaseContext(CodeLoveLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // The editor owns its insets; the SDL runtime keeps its existing window policy.
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        Workspace.applySavedOrientation(this);
        RelativeLayout root = new RelativeLayout(this);
        root.setFocusableInTouchMode(true);
        setContentView(root);
        Workspace.attachEditor(this, root);
        updater = new CodeLoveUpdater(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (localizedResources != null) {
            updateLanguageResources(getSharedPreferences("codelove", MODE_PRIVATE)
                    .getString("workspace_language", "auto"));
        }
        Workspace.applySavedOrientation(this);
        Workspace.onHostResume(this);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        // Refresh explicitly localized resources after a physical rotation.
        if (localizedResources != null) {
            updateLanguageResources(getSharedPreferences("codelove", MODE_PRIVATE)
                    .getString("workspace_language", "auto"));
        }
        Workspace.onHostConfigurationChanged(this);
    }

    @Override
    public void onBackPressed() {
        if (!Workspace.exitNodeMode(this)) super.onBackPressed();
    }

    void checkForUpdates() {
        if (updater != null) updater.check(true);
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && updater != null) updater.onEditorFocus();
    }

    /**
     * Ao detectar o deslize, envia CANCEL ao componente tocado para nao
     * disparar cliques ou selecao de texto por acidente.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int result = Workspace.handleEditorSwipe(this, event);
        if (result == 1) {
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            try {
                super.dispatchTouchEvent(cancel);
            } finally {
                cancel.recycle();
            }
            return true;
        }
        if (result == 2) return true;
        return super.dispatchTouchEvent(event);
    }

    @Override
    protected void onPause() {
        Workspace.onHostPause(this);
        super.onPause();
    }

    @Override
    protected void onStop() {
        CodeLoveNotice.clear(this);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        CodeLoveNotice.clear(this);
        if (updater != null) updater.close();
        Workspace.onHostDestroy(this);
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (updater != null && updater.onActivityResult(requestCode)) return;
        Workspace.handleActivityResult(this, requestCode, resultCode, data);
    }
}
