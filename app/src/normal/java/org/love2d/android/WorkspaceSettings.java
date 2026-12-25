// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.Workspace.*;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.SharedPreferences;
import android.net.Uri;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Settings and onboarding dialogs; preference changes remain coordinated by Workspace. */
final class WorkspaceSettings {
    private final Workspace host;
    private final Activity activity;
    private final RelativeLayout root;
    private final SharedPreferences prefs;
    private Dialog settingsDialog;

    WorkspaceSettings(Workspace host, Activity activity, RelativeLayout root, SharedPreferences prefs) {
        this.host = host;
        this.activity = activity;
        this.root = root;
        this.prefs = prefs;
    }

    /** Configuracoes nativas com a identidade visual do CodeLove. */
    void showSettings() {
        if (host.isNodeMode() || activity.isFinishing()) return;
        if (settingsDialog != null && settingsDialog.isShowing()) return;

        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(host.dp(20), host.dp(18), host.dp(20), host.dp(20));
        content.setBackground(host.box(COLOR_PANEL, 18, false));

        TextView brand = new TextView(activity);
        brand.setText("CODELOVE");
        brand.setTextColor(COLOR_FOLDER);
        brand.setTextSize(11);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setLetterSpacing(0.10f);
        content.addView(brand);

        LinearLayout heading = new LinearLayout(activity);
        heading.setOrientation(LinearLayout.HORIZONTAL);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headingLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headingLp.setMargins(0, host.dp(6), 0, host.dp(12));
        content.addView(heading, headingLp);

        TextView title = new TextView(activity);
        title.setText(activity.getString(R.string.cl_settings));
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(COLOR_TEXT);
        heading.addView(title, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        View close = CodeLoveDialogHeader.closeAction(activity, R.string.cl_settings_close);
        heading.addView(close, new LinearLayout.LayoutParams(host.dp(44), host.dp(44)));

        TextView explanation = new TextView(activity);
        explanation.setText(activity.getString(R.string.cl_settings_desc));
        explanation.setTextColor(COLOR_MUTED);
        explanation.setTextSize(13);
        LinearLayout.LayoutParams explanationLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        explanationLp.setMargins(0, 0, 0, host.dp(14));
        content.addView(explanation, explanationLp);

        String appearance = prefs.getString(PREF_APPEARANCE, "dark");
        String appearanceName = activity.getString("light".equals(appearance)
            ? R.string.cl_theme_light
            : ("auto".equals(appearance) ? R.string.cl_theme_auto_android
                : R.string.cl_theme_dark));
        LinearLayout appearanceRow = new LinearLayout(activity);
        appearanceRow.setGravity(Gravity.CENTER_VERTICAL);
        appearanceRow.addView(buildSettingsRow(
            WorkspaceIconView.PALETTE, activity.getString(R.string.cl_appearance),
            activity.getString(R.string.cl_theme_status, appearanceName),
            v -> {
                if (settingsDialog != null) settingsDialog.dismiss();
                showAppearanceChooser();
            }), new LinearLayout.LayoutParams(0, -2, 1f));

        LinearLayout accentButton = new LinearLayout(activity);
        accentButton.setGravity(Gravity.CENTER);
        accentButton.setBackground(host.box(COLOR_FIELD, 12, true));
        View swatch = new View(activity);
        GradientDrawable swatchBackground = new GradientDrawable();
        swatchBackground.setShape(GradientDrawable.OVAL);
        swatchBackground.setColor(COLOR_FOLDER);
        swatch.setBackground(swatchBackground);
        accentButton.addView(swatch, new LinearLayout.LayoutParams(host.dp(26), host.dp(26)));
        host.setButtonHint(accentButton, activity.getString(R.string.cl_accent_status,
            activity.getString(accent().label)));
        accentButton.setClickable(true);
        accentButton.setFocusable(true);
        accentButton.setOnClickListener(v -> {
            if (settingsDialog != null) settingsDialog.dismiss();
            CodeLoveAccentChooser.show(activity, accent(), host::changeAccent);
        });
        LinearLayout.LayoutParams accentLp = new LinearLayout.LayoutParams(host.dp(52), host.dp(52));
        accentLp.leftMargin = host.dp(8);
        appearanceRow.addView(accentButton, accentLp);
        content.addView(appearanceRow);

        View appearanceDivider = new View(activity);
        appearanceDivider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams appearanceDividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(1)));
        appearanceDividerLp.setMargins(0, host.dp(10), 0, host.dp(10));
        content.addView(appearanceDivider, appearanceDividerLp);

        content.addView(buildSettingsRow(
            WorkspaceIconView.CODE, activity.getString(R.string.cl_syntax_theme),
            activity.getString(syntaxPalette(prefs).label), v -> {
                if (settingsDialog != null) settingsDialog.dismiss();
                showSyntaxChooser();
            }));
        View syntaxDivider = new View(activity);
        syntaxDivider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams syntaxDividerLp = new LinearLayout.LayoutParams(-1, host.dp(1));
        syntaxDividerLp.setMargins(0, host.dp(10), 0, host.dp(10));
        content.addView(syntaxDivider, syntaxDividerLp);

        String language = prefs.getString(PREF_LANGUAGE, "auto");
        int languageNameId = "pt".equals(language) ? R.string.cl_language_pt
            : "en".equals(language) ? R.string.cl_language_en
            : "es".equals(language) ? R.string.cl_language_es
            : R.string.cl_language_auto_android;
        content.addView(buildSettingsRow(
            WorkspaceIconView.LANGUAGE, activity.getString(R.string.cl_language),
            activity.getString(R.string.cl_language_status,
                activity.getString(languageNameId)),
            v -> {
                if (settingsDialog != null) settingsDialog.dismiss();
                showLanguageChooser();
            }));
        View languageDivider = new View(activity);
        languageDivider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams languageDividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(1)));
        languageDividerLp.setMargins(0, host.dp(10), 0, host.dp(10));
        content.addView(languageDivider, languageDividerLp);

        content.addView(buildSettingsRow(
            WorkspaceIconView.ORIENTATION, activity.getString(R.string.cl_orientation),
            activity.getString(R.string.cl_orientation_desc), v -> {
                if (settingsDialog != null) settingsDialog.dismiss();
                showOrientationChooser(true);
            }));

        View divider = new View(activity);
        divider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(1)));
        dividerLp.setMargins(0, host.dp(10), 0, host.dp(10));
        content.addView(divider, dividerLp);

        String renderer = RuntimeRenderer.selected(activity);
        content.addView(buildSettingsRow(
            WorkspaceIconView.RENDERER, activity.getString(R.string.cl_renderer),
            activity.getString(R.string.cl_renderer_status,
                RuntimeRenderer.VULKAN.equals(renderer) ? "Vulkan" : "OpenGL"),
            v -> {
                if (settingsDialog != null) settingsDialog.dismiss();
                showRendererChooser();
            }));
        View rendererDivider = new View(activity);
        rendererDivider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams rendererDividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(1)));
        rendererDividerLp.setMargins(0, host.dp(10), 0, host.dp(10));
        content.addView(rendererDivider, rendererDividerLp);

        String currentFolderName = host.storage() != null
            ? host.storage().getDisplayName() : null;
        content.addView(buildSettingsRow(
            WorkspaceIconView.FOLDER, activity.getString(R.string.cl_main_folder),
            currentFolderName == null
                ? activity.getString(R.string.cl_main_folder_choose)
                : activity.getString(R.string.cl_main_folder_active, currentFolderName),
            v -> {
                if (settingsDialog != null) settingsDialog.dismiss();
                host.projects.addExistingProject();
            }));

        final ProjectStorage projectStorage = host.storage();
        if (host.editor().hasPendingRecovery(projectStorage)) {
            View recoveryRow = buildSettingsRow(
                WorkspaceIconView.UNDO, activity.getString(R.string.cl_recovery_title),
                activity.getString(R.string.cl_recovery_settings_hint), v -> {
                    if (settingsDialog != null) settingsDialog.dismiss();
                    if (!host.isDisposed() && host.storage() == projectStorage)
                        host.editor().showRecoveryNotice(projectStorage);
                });
            addProjectAction(content, recoveryRow);
        }
        final ProjectStorage previousProject = host.projects.pendingLegacyRecovery();
        if (previousProject != null) {
            View recoveryRow = buildSettingsRow(
                WorkspaceIconView.UNDO, activity.getString(R.string.cl_storage_legacy_recovery),
                previousProject.getDisplayName(), v -> {
                    if (settingsDialog != null) settingsDialog.dismiss();
                    host.projects.openLegacyRecovery(previousProject, true);
                });
            addProjectAction(content, recoveryRow);
        }

        View folderDivider = new View(activity);
        folderDivider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams folderDividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(1)));
        folderDividerLp.setMargins(0, host.dp(10), 0, host.dp(10));
        content.addView(folderDivider, folderDividerLp);

        content.addView(buildSettingsRow(
            WorkspaceIconView.RELOAD, activity.getString(R.string.cl_update_check),
            activity.getString(R.string.cl_update_current, BuildConfig.VERSION_NAME), v -> {
                if (settingsDialog != null) settingsDialog.dismiss();
                if (activity instanceof EditorActivity) ((EditorActivity) activity).checkForUpdates();
            }));
        View updateDivider = new View(activity);
        updateDivider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams updateDividerLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, host.dp(1)));
        updateDividerLp.setMargins(0, host.dp(10), 0, host.dp(10));
        content.addView(updateDivider, updateDividerLp);

        addSettingsFooter(content);

        // Uma ScrollView evita cortes em celulares no modo horizontal.
        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(content, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        settingsDialog = dialog;
        dialog.setContentView(scroll);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d -> {
            if (settingsDialog == dialog) settingsDialog = null;
        });
        close.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(android.graphics.Color.TRANSPARENT));
            int availableWidth = activity.getResources().getDisplayMetrics().widthPixels - host.dp(32);
            int dialogWidth = Math.max(host.dp(220), Math.min(host.dp(420), availableWidth));
            dialog.getWindow().setLayout(dialogWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void addSettingsFooter(LinearLayout content) {
        LinearLayout social = new LinearLayout(activity);
        social.setGravity(Gravity.CENTER);
        social.setOrientation(LinearLayout.HORIZONTAL);
        social.addView(settingsSocialButton(R.drawable.cl_social_discord, "Discord",
            "https://discord.gg/YGR2f76urQ"), new LinearLayout.LayoutParams(host.dp(48), host.dp(48)));
        LinearLayout.LayoutParams githubParams = new LinearLayout.LayoutParams(host.dp(48), host.dp(48));
        githubParams.leftMargin = host.dp(20);
        social.addView(settingsSocialButton(R.drawable.cl_social_github, "GitHub",
            "https://github.com/joa-no/CodeLove"), githubParams);
        content.addView(social, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout legal = new LinearLayout(activity);
        legal.setGravity(Gravity.CENTER);
        legal.setOrientation(LinearLayout.HORIZONTAL);
        TextView terms = settingsFooterLink(R.string.cl_settings_terms, () ->
            openSettingsLink("https://github.com/joa-no/CodeLove/blob/66ef26cecb9dfc2f6e687f830d53668931eb68b1/TERMS.md"));
        TextView credits = settingsFooterLink(R.string.cl_settings_licenses_credits, () -> {
            if (settingsDialog != null) settingsDialog.dismiss();
            showAbout();
        });
        legal.addView(terms, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView separator = new TextView(activity);
        separator.setText("·");
        separator.setTextColor(COLOR_MUTED);
        separator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        legal.addView(separator, new LinearLayout.LayoutParams(-2, -2));
        legal.addView(credits, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams legalParams = new LinearLayout.LayoutParams(-1, -2);
        legalParams.topMargin = host.dp(4);
        content.addView(legal, legalParams);

        TextView version = new TextView(activity);
        version.setText("CodeLove " + BuildConfig.VERSION_NAME);
        version.setTextSize(12);
        version.setTextColor(COLOR_MUTED);
        version.setGravity(Gravity.CENTER);
        content.addView(version, new LinearLayout.LayoutParams(-1, -2));
    }

    private View settingsSocialButton(int drawable, String name, String url) {
        LinearLayout button = new LinearLayout(activity);
        button.setGravity(Gravity.CENTER);
        button.setBackground(host.box(COLOR_FIELD, 12, false));
        android.widget.ImageView image = new android.widget.ImageView(activity);
        image.setImageResource(drawable);
        image.setColorFilter(COLOR_FOLDER);
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        button.addView(image, new LinearLayout.LayoutParams(host.dp(25), host.dp(25)));
        host.setButtonHint(button, name);
        button.setFocusable(true);
        button.setOnClickListener(v -> openSettingsLink(url));
        return button;
    }

    private TextView settingsFooterLink(int label, Runnable action) {
        TextView link = new TextView(activity);
        link.setText(label);
        link.setTextSize(12);
        link.setTextColor(COLOR_MUTED);
        link.setGravity(Gravity.CENTER);
        link.setMinHeight(host.dp(48));
        link.setPadding(host.dp(4), host.dp(4), host.dp(4), host.dp(4));
        link.setFocusable(true);
        link.setOnClickListener(v -> action.run());
        return link;
    }

    private void openSettingsLink(String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            CodeLoveNotice.error(activity, R.string.cl_settings_link_failed);
        }
    }

    private void addProjectAction(LinearLayout content, View row) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = host.dp(8);
        content.addView(row, lp);
    }

    private View buildSettingsRow(int iconKind, String name, String description,
        View.OnClickListener action) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(host.dp(12), host.dp(12), host.dp(12), host.dp(12));
        row.setBackground(host.box(COLOR_FIELD, 12, true));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(name + ". " + description);
        row.setOnClickListener(action);

        row.addView(new WorkspaceIconView(activity, iconKind, COLOR_FOLDER),
            new LinearLayout.LayoutParams(host.dp(22), host.dp(22)));

        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams labelsLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelsLp.setMargins(host.dp(12), 0, host.dp(10), 0);
        row.addView(labels, labelsLp);

        TextView heading = new TextView(activity);
        heading.setText(name);
        heading.setTextColor(COLOR_TEXT);
        heading.setTextSize(15);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        labels.addView(heading);

        TextView hint = new TextView(activity);
        hint.setText(description);
        hint.setTextColor(COLOR_MUTED);
        hint.setTextSize(12);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.setMargins(0, host.dp(4), 0, 0);
        labels.addView(hint, hintLp);

        row.addView(new WorkspaceIconView(activity, WorkspaceIconView.CHEVRON_RIGHT, COLOR_MUTED),
            new LinearLayout.LayoutParams(host.dp(18), host.dp(18)));
        return row;
    }

    /** Select the renderer for the next integrated game execution. */
    private void showRendererChooser() {
        if (activity.isFinishing()) return;
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(host.dp(20), host.dp(18), host.dp(20), host.dp(20));
        content.setBackground(host.box(COLOR_PANEL, 18, false));

        TextView brand = new TextView(activity);
        brand.setText("CODELOVE");
        brand.setTextColor(COLOR_FOLDER);
        brand.setTextSize(11);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(brand);

        TextView title = new TextView(activity);
        title.setText(R.string.cl_renderer);
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.setMargins(0, host.dp(8), 0, host.dp(12));
        content.addView(title, titleLp);

        String current = RuntimeRenderer.selected(activity);
        boolean vulkanSupported = RuntimeRenderer.supportsVulkan(activity);
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        String[] values = {RuntimeRenderer.OPENGL, RuntimeRenderer.VULKAN};
        String[] names = {"OpenGL", "Vulkan"};
        int[] descriptions = {R.string.cl_renderer_opengl_desc,
            vulkanSupported ? R.string.cl_renderer_vulkan_desc : R.string.cl_renderer_vulkan_unavailable};
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            final boolean selected = value.equals(current);
            final boolean enabled = i == 0 || vulkanSupported;
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(host.dp(14), host.dp(12), host.dp(12), host.dp(12));
            row.setBackground(host.box(selected ? COLOR_FIELD : COLOR_PANEL, 12, selected));
            LinearLayout labels = new LinearLayout(activity);
            labels.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(activity);
            name.setText(names[i]);
            name.setTextColor(enabled ? COLOR_TEXT : COLOR_MUTED);
            name.setTextSize(15);
            name.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            labels.addView(name);
            TextView description = new TextView(activity);
            description.setText(descriptions[i]);
            description.setTextColor(COLOR_MUTED);
            description.setTextSize(12);
            labels.addView(description);
            row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
            if (selected) {
                row.addView(new WorkspaceIconView(activity, WorkspaceIconView.CHECK, COLOR_FOLDER),
                    new LinearLayout.LayoutParams(host.dp(20), host.dp(20)));
            }
            row.setEnabled(enabled);
            row.setClickable(enabled);
            row.setFocusable(enabled);
            row.setContentDescription(names[i] + (selected ? activity.getString(R.string.cl_selected) : ""));
            if (enabled) row.setOnClickListener(v -> {
                RuntimeRenderer.select(activity, value);
                dialog.dismiss();
                showSettings();
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
            if (i != 0) rowLp.topMargin = host.dp(8);
            content.addView(row, rowLp);
        }

        TextView cancel = new TextView(activity);
        cancel.setText(R.string.cl_cancel);
        cancel.setTextColor(COLOR_MUTED);
        cancel.setTextSize(13);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(host.dp(12), host.dp(10), host.dp(12), host.dp(10));
        cancel.setBackground(host.box(COLOR_FIELD, 10, false));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(-2, -2);
        cancelLp.gravity = Gravity.END;
        cancelLp.topMargin = host.dp(14);
        content.addView(cancel, cancelLp);
        cancel.setOnClickListener(v -> dialog.dismiss());

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        dialog.setContentView(scroll);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
            int width = activity.getResources().getDisplayMetrics().widthPixels - host.dp(40);
            dialog.getWindow().setLayout(Math.min(host.dp(420), width), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** Seleciona o tema, sem inserir controles inativos no painel principal. */
    private void showAppearanceChooser() {
        if (activity.isFinishing()) return;
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(host.dp(20), host.dp(18), host.dp(20), host.dp(20));
        content.setBackground(host.box(COLOR_PANEL, 18, false));

        TextView brand = new TextView(activity);
        brand.setText("CODELOVE");
        brand.setTextColor(COLOR_FOLDER);
        brand.setTextSize(11);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        content.addView(brand);

        TextView title = new TextView(activity);
        title.setText(R.string.cl_appearance);
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.setMargins(0, host.dp(8), 0, host.dp(12));
        content.addView(title, titleLp);

        String current = prefs.getString(PREF_APPEARANCE, "dark");
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        String[] values = {"auto", "dark", "light"};
        String[] names = {activity.getString(R.string.cl_theme_auto),
            activity.getString(R.string.cl_theme_dark),
            activity.getString(R.string.cl_theme_light)};
        String[] descriptions = {
            activity.getString(R.string.cl_theme_auto_desc),
            activity.getString(R.string.cl_theme_dark_desc),
            activity.getString(R.string.cl_theme_light_desc)
        };
        for (int i = 0; i < values.length; i++) {
            final String value = values[i];
            final boolean selected = value.equals(current);
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(host.dp(14), host.dp(12), host.dp(12), host.dp(12));
            row.setBackground(host.box(selected ? COLOR_FIELD : COLOR_PANEL,
                12, selected));
            LinearLayout labels = new LinearLayout(activity);
            labels.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(activity);
            name.setText(names[i]);
            name.setTextColor(COLOR_TEXT);
            name.setTextSize(15);
            name.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            labels.addView(name);
            TextView description = new TextView(activity);
            description.setText(descriptions[i]);
            description.setTextColor(COLOR_MUTED);
            description.setTextSize(12);
            labels.addView(description);
            row.addView(labels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (selected) {
                row.addView(new WorkspaceIconView(activity, WorkspaceIconView.CHECK, COLOR_FOLDER),
                    new LinearLayout.LayoutParams(host.dp(20), host.dp(20)));
            }
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(names[i] + (selected ? activity.getString(R.string.cl_selected) : ""));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                host.changeAppearance(value);
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i != 0) rowLp.topMargin = host.dp(8);
            content.addView(row, rowLp);
        }

        TextView cancel = new TextView(activity);
        cancel.setText(activity.getString(R.string.cl_cancel));
        cancel.setTextColor(COLOR_MUTED);
        cancel.setTextSize(13);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(host.dp(12), host.dp(10), host.dp(12), host.dp(10));
        cancel.setBackground(host.box(COLOR_FIELD, 10, false));
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cancelLp.gravity = Gravity.END;
        cancelLp.topMargin = host.dp(14);
        content.addView(cancel, cancelLp);
        cancel.setOnClickListener(v -> dialog.dismiss());
        dialog.setContentView(content);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(android.graphics.Color.TRANSPARENT));
            int width = activity.getResources().getDisplayMetrics().widthPixels - host.dp(40);
            dialog.getWindow().setLayout(Math.min(host.dp(420), width),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /** Preview the same colors used by the traditional editor. */
    private void showSyntaxChooser() {
        LuaSyntaxPalette[] palettes = LuaSyntaxPalette.values();
        int[] names = new int[palettes.length];
        CharSequence[] previews = new CharSequence[palettes.length];
        String sample = "local x = 10 -- Lua\nprint(\"CodeLove\", x)\nlocal g = love.graphics";
        java.util.List<int[]> spans = LuaSyntax.scan(sample);
        for (int i = 0; i < palettes.length; i++) {
            LuaSyntaxPalette palette = palettes[i];
            names[i] = palette.label;
            android.text.SpannableString preview = new android.text.SpannableString(sample);
            for (int[] span : spans) {
                int color = palette.color(span[2], isLightTheme(), COLOR_TEXT);
                preview.setSpan(new android.text.style.ForegroundColorSpan(color),
                        span[0], span[1], android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            previews[i] = preview;
        }
        showChoices(R.string.cl_syntax_theme, names, previews, syntaxPalette(prefs).label,
                index -> host.changeSyntaxPalette(palettes[index]));
    }

    private void showLanguageChooser() {
        String[] values = {"auto", "pt", "en", "es"};
        int[] names = {R.string.cl_theme_auto, R.string.cl_language_pt,
            R.string.cl_language_en, R.string.cl_language_es};
        int[] descriptions = {R.string.cl_language_auto_desc, R.string.cl_language_pt_desc,
            R.string.cl_language_en_desc, R.string.cl_language_es_desc};
        String current = prefs.getString(PREF_LANGUAGE, "auto");
        CharSequence[] labels = new CharSequence[values.length];
        int selected = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) selected = i;
            labels[i] = activity.getString(descriptions[i]);
        }
        showChoices(R.string.cl_language, names, labels, names[selected],
                index -> host.changeLanguage(values[index]));
    }

    private void showChoices(int titleId, int[] names, CharSequence[] descriptions,
                             int selectedLabel, java.util.function.IntConsumer select) {
        if (activity.isFinishing()) return;

        // The header and Cancel stay anchored; only the options scroll.
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(host.box(COLOR_PANEL, 18, false));
        panel.setClipToOutline(true);

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(host.dp(20), host.dp(18), host.dp(20), host.dp(8));

        TextView brand = new TextView(activity);
        brand.setText("CODELOVE");
        brand.setTextColor(COLOR_FOLDER);
        brand.setTextSize(11);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(brand);

        TextView title = new TextView(activity);
        title.setText(activity.getString(titleId));
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.setMargins(0, host.dp(8), 0, host.dp(4));
        header.addView(title, titleLp);
        panel.addView(header, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout options = new LinearLayout(activity);
        options.setOrientation(LinearLayout.VERTICAL);
        options.setPadding(host.dp(20), host.dp(4), host.dp(20), host.dp(8));

        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        for (int i = 0; i < names.length; i++) {
            final int index = i;
            boolean selected = names[i] == selectedLabel;
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(host.dp(14), host.dp(12), host.dp(12), host.dp(12));
            row.setBackground(host.box(selected ? COLOR_FIELD : COLOR_PANEL, 12, selected));
            LinearLayout labels = new LinearLayout(activity);
            labels.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(activity);
            name.setText(activity.getString(names[i]));
            name.setTextSize(15);
            name.setTextColor(COLOR_TEXT);
            name.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            labels.addView(name);
            TextView description = new TextView(activity);
            description.setText(descriptions[i]);
            boolean code = titleId == R.string.cl_syntax_theme;
            description.setTextColor(COLOR_MUTED);
            description.setTextSize(12);
            if (code) {
                description.setTypeface(Typeface.MONOSPACE);
                description.setTextColor(COLOR_TEXT);
                description.setBackground(host.box(COLOR_PANEL, 8, false));
                description.setPadding(host.dp(8), host.dp(8), host.dp(8), host.dp(8));
                LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(-1, -2);
                previewLp.topMargin = host.dp(6);
                labels.addView(description, previewLp);
            } else {
                labels.addView(description);
            }
            row.addView(labels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (selected) {
                row.addView(new WorkspaceIconView(activity, WorkspaceIconView.CHECK, COLOR_FOLDER),
                    new LinearLayout.LayoutParams(host.dp(20), host.dp(20)));
            }
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(name.getText() +
                (selected ? activity.getString(R.string.cl_selected) : ""));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                select.accept(index);
            });
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i != 0) rowLp.topMargin = host.dp(8);
            options.addView(row, rowLp);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(options, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout footer = new LinearLayout(activity);
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        footer.setPadding(host.dp(20), host.dp(8), host.dp(20), host.dp(16));
        TextView cancel = new TextView(activity);
        cancel.setText(activity.getString(R.string.cl_cancel));
        cancel.setTextColor(COLOR_MUTED);
        cancel.setTextSize(13);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(host.dp(12), host.dp(10), host.dp(12), host.dp(10));
        cancel.setBackground(host.box(COLOR_FIELD, 10, false));
        cancel.setClickable(true);
        cancel.setFocusable(true);
        footer.addView(cancel, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        cancel.setOnClickListener(v -> dialog.dismiss());
        panel.addView(footer, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(panel);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(android.graphics.Color.TRANSPARENT));
            int width = activity.getResources().getDisplayMetrics().widthPixels - host.dp(40);
            int height = activity.getResources().getDisplayMetrics().heightPixels - host.dp(36);
            dialog.getWindow().setLayout(Math.min(host.dp(420), width), Math.min(host.dp(450), height));
        }
    }

    void showInitialOrientationChooser() {
        root.post(() -> {
            if (!prefs.contains(PREF_WORKSPACE_ORIENTATION) && !activity.isFinishing()) {
                showOrientationChooser(false);
            }
        });
    }

    void showOrientationChooser(boolean allowDismiss) {
        if (activity.isFinishing()) return;
        if (host.isNodeMode()) {
            host.toast(activity.getString(R.string.cl_node_orientation_locked));
            return;
        }

        // Janela desenhada com os mesmos componentes, cores e superficies do CodeLove.
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(host.dp(20), host.dp(18), host.dp(20), host.dp(16));
        content.setBackground(host.box(COLOR_PANEL, 18, false));

        TextView brand = new TextView(activity);
        brand.setText("CODELOVE");
        brand.setTextColor(COLOR_FOLDER);
        brand.setTextSize(11);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setLetterSpacing(0.10f);
        content.addView(brand);

        TextView title = new TextView(activity);
        title.setText(activity.getString(R.string.cl_orientation));
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleParams.setMargins(0, host.dp(5), 0, host.dp(5));
        content.addView(title, titleParams);

        TextView explanation = new TextView(activity);
        explanation.setText(activity.getString(R.string.cl_orientation_explanation));
        explanation.setTextColor(COLOR_MUTED);
        explanation.setTextSize(13);
        explanation.setPadding(0, 0, 0, host.dp(16));
        content.addView(explanation);

        View portraitOption = buildOrientationOption(true);
        LinearLayout.LayoutParams portraitParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        content.addView(portraitOption, portraitParams);

        View divider = new View(activity);
        divider.setBackgroundColor(COLOR_BORDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, host.dp(1));
        dividerParams.setMargins(0, host.dp(12), 0, host.dp(12));
        content.addView(divider, dividerParams);

        View landscapeOption = buildOrientationOption(false);
        content.addView(landscapeOption, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView cancel = null;
        if (allowDismiss) {
            cancel = new TextView(activity);
            cancel.setText(activity.getString(R.string.cl_cancel));
            cancel.setTextColor(COLOR_MUTED);
            cancel.setTextSize(13);
            cancel.setGravity(Gravity.CENTER);
            cancel.setPadding(host.dp(16), host.dp(10), host.dp(16), host.dp(10));
            cancel.setBackground(host.box(COLOR_FIELD, 10, false));
            cancel.setClickable(true);
            cancel.setFocusable(true);
            LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cancelParams.gravity = Gravity.END;
            cancelParams.setMargins(0, host.dp(14), 0, 0);
            content.addView(cancel, cancelParams);
        }

        // Usa Dialog simples em vez de AlertDialog: o AlertDialog envolve a view
        // em painéis internos do tema Android, que podem manter uma moldura quadrada
        // mesmo quando o background da janela é transparente.
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        dialog.setContentView(content);
        dialog.setCancelable(allowDismiss);
        dialog.setCanceledOnTouchOutside(allowDismiss);

        content.findViewWithTag("orientation_portrait").setOnClickListener(v -> {
            saveOrientationChoice(true);
            dialog.dismiss();
        });
        content.findViewWithTag("orientation_landscape").setOnClickListener(v -> {
            saveOrientationChoice(false);
            dialog.dismiss();
        });
        if (cancel != null) {
            cancel.setOnClickListener(v -> dialog.dismiss());
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                new ColorDrawable(android.graphics.Color.TRANSPARENT));
            int availableWidth = activity.getResources().getDisplayMetrics().widthPixels - host.dp(40);
            dialog.getWindow().setLayout(Math.min(host.dp(420), availableWidth),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private View buildOrientationOption(boolean portrait) {
        LinearLayout option = new LinearLayout(activity);
        option.setTag(portrait ? "orientation_portrait" : "orientation_landscape");
        option.setOrientation(LinearLayout.HORIZONTAL);
        option.setGravity(Gravity.CENTER_VERTICAL);
        option.setPadding(host.dp(12), host.dp(12), host.dp(12), host.dp(12));
        option.setBackground(host.box(COLOR_FIELD, 12, true));
        option.setClickable(true);
        option.setFocusable(true);

        OrientationPreviewView preview = new OrientationPreviewView(activity, portrait);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(host.dp(76), host.dp(76));
        previewParams.setMargins(0, 0, host.dp(14), 0);
        option.addView(preview, previewParams);

        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity);
        title.setText(portrait ? activity.getString(R.string.cl_portrait) : activity.getString(R.string.cl_landscape));
        title.setTextColor(COLOR_TEXT);
        title.setTextSize(16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        labels.addView(title);

        TextView description = new TextView(activity);
        description.setText(portrait
            ? activity.getString(R.string.cl_portrait_desc)
            : activity.getString(R.string.cl_landscape_desc));
        description.setTextColor(COLOR_MUTED);
        description.setTextSize(12);
        LinearLayout.LayoutParams descriptionParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descriptionParams.setMargins(0, host.dp(4), 0, 0);
        labels.addView(description, descriptionParams);
        option.addView(labels, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return option;
    }

    private void saveOrientationChoice(boolean portrait) {
        if (host.isNodeMode()) return;
        String value = portrait ? "portrait" : "landscape";
        prefs.edit().putString(PREF_WORKSPACE_ORIENTATION, value).apply();
        activity.setRequestedOrientation(portrait
            ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            : ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        host.applyLayout();
    }

    private void showAbout() {
        host.overlay().showAbout("joa-no", activity.getString(R.string.cl_credits_full),
            new String[] {"CodeLove / Sora Editor", "GPL-3.0-only", "Runtime / zlib", "LÖVE / ENet / LuaHTTPS", activity.getString(R.string.cl_license_native), activity.getString(R.string.cl_license_jvm), activity.getString(R.string.cl_license_kotlin), "Android NDK / LLVM"},
            new String[] {readAssetText("codelove-licenses.txt"),
                readAssetText("codelove-own-license.txt"), readAssetText("runtime-own-license.txt"),
                readAssetText("love-upstream-notices.txt"), readAssetText("native-license-notices.txt"),
                readAssetText("jvm-dependency-notices.txt") + "\n\n" + readAssetText("jvm-source-notices.txt"), readAssetText("kotlin-third-party-notices.txt"),
                readAssetText("ndk-runtime-notice.txt")});
    }

    /** Le um arquivo de texto de dentro do app (assets). */
    private String readAssetText(String name) {
        try (java.io.InputStream in = activity.getAssets().open(name)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return activity.getString(R.string.cl_license_fallback, name);
        }
    }

    /** Ilustracao simples do formato de tela na escolha inicial de orientacao. */
    private final class OrientationPreviewView extends View {
        private final boolean portrait;
        private final Paint previewPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        OrientationPreviewView(Context context, boolean portrait) {
            super(context);
            this.portrait = portrait;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth();
            float height = getHeight();
            float screenWidth = portrait ? width * 0.46f : width * 0.84f;
            float screenHeight = portrait ? height * 0.84f : height * 0.52f;
            float left = (width - screenWidth) / 2f;
            float top = (height - screenHeight) / 2f;
            float radius = host.dp(5);

            // Moldura e superficie representam a janela do editor CodeLove.
            previewPaint.setStyle(Paint.Style.FILL);
            previewPaint.setColor(COLOR_OUTER);
            canvas.drawRoundRect(left, top, left + screenWidth, top + screenHeight,
                radius, radius, previewPaint);

            previewPaint.setStyle(Paint.Style.STROKE);
            previewPaint.setStrokeWidth(Math.max(1f, host.dp(1)));
            previewPaint.setColor(COLOR_BORDER);
            canvas.drawRoundRect(left, top, left + screenWidth, top + screenHeight,
                radius, radius, previewPaint);

            previewPaint.setStyle(Paint.Style.FILL);
            previewPaint.setColor(COLOR_FIELD);
            float headerHeight = Math.max(host.dp(5), screenHeight * 0.16f);
            canvas.drawRoundRect(left + host.dp(1), top + host.dp(1),
                left + screenWidth - host.dp(1), top + headerHeight, radius, radius, previewPaint);

            float innerTop = top + headerHeight + host.dp(3);
            float innerBottom = top + screenHeight - host.dp(4);
            if (!portrait) {
                float sidebarRight = left + screenWidth * 0.29f;
                previewPaint.setColor(COLOR_PANEL);
                canvas.drawRect(left + host.dp(2), innerTop, sidebarRight, innerBottom, previewPaint);
                previewPaint.setColor(COLOR_LUA);
                canvas.drawRect(left + host.dp(5), innerTop + host.dp(4),
                    left + host.dp(8), innerTop + host.dp(7), previewPaint);
                drawCodeLine(canvas, left + host.dp(12), innerTop + host.dp(5),
                    sidebarRight - host.dp(4), COLOR_MUTED);
                drawCodeLine(canvas, sidebarRight + host.dp(5), innerTop + host.dp(5),
                    left + screenWidth - host.dp(6), COLOR_FOLDER);
                drawCodeLine(canvas, sidebarRight + host.dp(5), innerTop + host.dp(11),
                    left + screenWidth - host.dp(12), COLOR_MUTED);
                drawCodeLine(canvas, sidebarRight + host.dp(5), innerTop + host.dp(17),
                    left + screenWidth - host.dp(18), COLOR_MUTED);
            } else {
                drawCodeLine(canvas, left + host.dp(6), innerTop + host.dp(5),
                    left + screenWidth - host.dp(6), COLOR_FOLDER);
                drawCodeLine(canvas, left + host.dp(6), innerTop + host.dp(11),
                    left + screenWidth - host.dp(12), COLOR_MUTED);
                drawCodeLine(canvas, left + host.dp(6), innerTop + host.dp(17),
                    left + screenWidth - host.dp(9), COLOR_MUTED);
                drawCodeLine(canvas, left + host.dp(6), innerTop + host.dp(23),
                    left + screenWidth - host.dp(18), COLOR_MUTED);
            }
        }

        private void drawCodeLine(Canvas canvas, float start, float y, float end, int color) {
            if (end <= start) return;
            previewPaint.setColor(color);
            previewPaint.setStrokeWidth(Math.max(1f, host.dp(2)));
            previewPaint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(start, y, end, y, previewPaint);
        }
    }
}
