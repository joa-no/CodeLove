// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Arrays;

/** Editor-only dialogs using the same colors, spacing and corners as CodeLove. */
final class CodeLoveModal {
    interface PasswordAction {
        /** The recipient must clear the char[] once finished. */
        void onPassword(char[] secret);
    }

    private CodeLoveModal() {}

    static void message(Activity activity, String title, String detail, String label) {
        if (notReady(activity)) return;
        LinearLayout body = body(activity, title, detail);
        TextView okay = button(activity, label, true);
        LinearLayout.LayoutParams buttonParams =
                new LinearLayout.LayoutParams(-1, dp(activity, 46));
        buttonParams.topMargin = dp(activity, 20);
        body.addView(okay, buttonParams);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.addView(body, new android.widget.FrameLayout.LayoutParams(-1, -2));
        scroll.setBackground(background(activity, Workspace.COLOR_PANEL, 18, false));
        scroll.setClipToOutline(true);
        Dialog dialog = show(activity, scroll);
        okay.setOnClickListener(v -> dialog.dismiss());
    }

    /** Shown only on entry to Node mode; opting out requires explicit acknowledgement. */
    static void nodeWarning(Activity activity, java.util.function.Consumer<Boolean> onConfirm) {
        if (notReady(activity)) return;
        LinearLayout panel = body(activity, activity.getString(R.string.cl_node_warning_title),
                activity.getString(R.string.cl_node_warning_body));
        LinearLayout caution = warningPanel(activity,
                "⚠  " + activity.getString(R.string.cl_node_warning_external_title),
                activity.getString(R.string.cl_node_warning_external_body));
        LinearLayout.LayoutParams cautionParams = new LinearLayout.LayoutParams(-1, -2);
        cautionParams.topMargin = dp(activity, 12);
        cautionParams.bottomMargin = dp(activity, 8);
        panel.addView(caution, cautionParams);
        CheckBox remember = checkboxRow(activity, panel, R.string.cl_node_warning_remember, false);

        LinearLayout actions = new LinearLayout(activity);
        TextView cancel = button(activity, activity.getString(R.string.cl_cancel), false);
        TextView okay = button(activity, activity.getString(R.string.cl_node_warning_acknowledge), true);
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(0, dp(activity, 46), 1f);
        cancelParams.rightMargin = dp(activity, 10);
        actions.addView(cancel, cancelParams);
        actions.addView(okay, new LinearLayout.LayoutParams(0, dp(activity, 46), 1f));
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(activity, 12);
        panel.addView(actions, actionParams);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setBackground(background(activity, Workspace.COLOR_PANEL, 18, false));
        scroll.setClipToOutline(true);
        scroll.addView(panel, new android.widget.ScrollView.LayoutParams(-1, -2));
        Dialog dialog = show(activity, scroll);
        cancel.setOnClickListener(v -> dialog.dismiss());
        okay.setOnClickListener(v -> {
            boolean suppress = remember.isChecked();
            dialog.dismiss();
            onConfirm.accept(suppress);
        });
    }

    /** Offline quick guide with a link to the full, version-matched online manual. */
    static void nodeHelp(Activity activity) {
        if (notReady(activity)) return;
        int[][] sections = {
                {R.string.cl_node_help_intro_title, R.string.cl_node_help_intro},
                {R.string.cl_node_help_start, R.string.cl_node_help_start_body},
                {R.string.cl_node_help_connections, R.string.cl_node_help_connections_body},
                {R.string.cl_node_help_edit, R.string.cl_node_help_edit_body},
                {R.string.cl_node_help_run, R.string.cl_node_help_run_body},
                {R.string.cl_node_help_external, R.string.cl_node_help_external_body}
        };
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 14));
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(activity, activity.getString(R.string.cl_node_help_title),
                18, Workspace.COLOR_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView manual = button(activity, activity.getString(R.string.cl_node_help_manual), false);
        manual.setTextSize(12);
        manual.setPadding(dp(activity, 8), 0, dp(activity, 8), 0);
        LinearLayout.LayoutParams manualParams = new LinearLayout.LayoutParams(-2, dp(activity, 44));
        manualParams.leftMargin = dp(activity, 8);
        manualParams.rightMargin = dp(activity, 4);
        header.addView(manual, manualParams);
        manual.setOnClickListener(v -> {
            // Keep the manual aligned with this release, including development builds.
            String url = "https://github.com/joa-no/CodeLove/blob/22d46750e6e3b816915176e16d615c1041f30575/docs/node-editor/"
                    + activity.getString(R.string.cl_node_help_manual_file);
            try {
                activity.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(url)));
            } catch (android.content.ActivityNotFoundException | SecurityException e) {
                CodeLoveNotice.error(activity, R.string.cl_settings_link_failed);
            }
        });
        View close = CodeLoveDialogHeader.closeAction(activity, R.string.cl_close);
        header.addView(close, new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44)));
        panel.addView(header);
        TextView progress = text(activity, "", 12, Workspace.COLOR_FOLDER);
        progress.setPadding(0, dp(activity, 6), 0, 0);
        panel.addView(progress);
        TextView heading = text(activity, "", 16, Workspace.COLOR_TEXT);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setPadding(0, dp(activity, 8), 0, dp(activity, 6));
        panel.addView(heading);
        LinearLayout illustration = new LinearLayout(activity);
        illustration.setOrientation(LinearLayout.VERTICAL);
        illustration.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
        illustration.setBackground(background(activity, Workspace.COLOR_OUTER, 10, true));
        illustration.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        panel.addView(illustration, new LinearLayout.LayoutParams(-1, -2));
        TextView detail = text(activity, "", 14, Workspace.COLOR_TEXT);
        detail.setLineSpacing(dp(activity, 2), 1f);
        detail.setPadding(0, dp(activity, 10), 0, dp(activity, 10));
        panel.addView(detail);

        LinearLayout actions = new LinearLayout(activity);
        TextView back = button(activity, activity.getString(R.string.cl_node_help_back), false);
        TextView next = button(activity, activity.getString(R.string.cl_node_help_next), true);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, dp(activity, 44), 1f);
        left.rightMargin = dp(activity, 8);
        actions.addView(back, left);
        actions.addView(next, new LinearLayout.LayoutParams(0, dp(activity, 44), 1f));
        panel.addView(actions);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setBackground(background(activity, Workspace.COLOR_PANEL, 18, false));
        scroll.setClipToOutline(true);
        scroll.addView(panel, new android.widget.ScrollView.LayoutParams(-1, -2));
        int[] page = {0};
        Runnable render = () -> {
            int index = page[0];
            progress.setText(activity.getString(R.string.cl_node_help_progress, index + 1, sections.length));
            heading.setText(sections[index][0]);
            detail.setText(sections[index][1]);
            illustration.removeAllViews();
            helpIllustration(activity, illustration, index);
            back.setEnabled(index > 0);
            back.setAlpha(index > 0 ? 1f : 0.45f);
            next.setText(index == sections.length - 1 ? R.string.cl_close : R.string.cl_node_help_next);
            scroll.scrollTo(0, 0);
        };
        render.run();
        Dialog dialog = show(activity, scroll);
        close.setOnClickListener(v -> dialog.dismiss());
        back.setOnClickListener(v -> { if (page[0] > 0) { page[0]--; render.run(); } });
        next.setOnClickListener(v -> {
            if (page[0] == sections.length - 1) dialog.dismiss();
            else { page[0]++; render.run(); }
        });
        Window window = dialog.getWindow();
        if (window != null) {
            int width = activity.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(Math.max(1, width - dp(activity, 32)), dp(activity, 600)),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    private static LinearLayout helpRow(Activity activity, LinearLayout parent) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(activity, 4);
        params.bottomMargin = dp(activity, 4);
        parent.addView(row, params);
        return row;
    }

    private static void helpTile(Activity activity, LinearLayout row, int icon, String label,
                                 String detail, int color) {
        LinearLayout tile = new LinearLayout(activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(activity, 5), dp(activity, 6), dp(activity, 5), dp(activity, 6));
        tile.setBackground(background(activity, Workspace.COLOR_FIELD, 8, true));
        WorkspaceIconView picture = new WorkspaceIconView(activity, icon, color);
        tile.addView(picture, new LinearLayout.LayoutParams(dp(activity, 23), dp(activity, 23)));
        TextView name = text(activity, label, 12, color);
        name.setGravity(Gravity.CENTER);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        tile.addView(name, new LinearLayout.LayoutParams(-1, -2));
        if (detail != null) {
            TextView value = text(activity, detail, 11, Workspace.COLOR_MUTED);
            value.setGravity(Gravity.CENTER);
            tile.addView(value, new LinearLayout.LayoutParams(-1, -2));
        }
        row.addView(tile, new LinearLayout.LayoutParams(0, -2, 1f));
    }

    private static void helpLink(Activity activity, LinearLayout row, int color) {
        helpLink(activity, row, color, false);
    }

    private static void helpLink(Activity activity, LinearLayout row, int color, boolean execution) {
        View link = new View(activity) {
            private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(android.graphics.Canvas c) {
                float y = getHeight() / 2f;
                float radius = dp(activity, 3);
                paint.setColor(color);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(dp(activity, 1.5f));
                c.drawLine(radius, y, getWidth() - radius, y, paint);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                if (execution) {
                    for (float x : new float[]{radius, getWidth() - radius}) {
                        android.graphics.Path triangle = new android.graphics.Path();
                        triangle.moveTo(x - radius, y - radius);
                        triangle.lineTo(x + radius, y);
                        triangle.lineTo(x - radius, y + radius);
                        triangle.close();
                        c.drawPath(triangle, paint);
                    }
                } else {
                    c.drawCircle(radius, y, radius, paint);
                    c.drawCircle(getWidth() - radius, y, radius, paint);
                }
            }
        };
        row.addView(link, new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 24)));
    }

    private static void helpIllustration(Activity activity, LinearLayout panel, int page) {
        int accent = Workspace.COLOR_FOLDER;
        int neutral = Workspace.COLOR_MUTED;
        LinearLayout row = helpRow(activity, panel);
        switch (page) {
            case 0:
                helpTile(activity, row, WorkspaceIconView.NODE, "Node Editor", "main.lua", accent);
                helpLink(activity, row, neutral);
                helpTile(activity, row, WorkspaceIconView.CODE, "Lua", "main.lua", Workspace.COLOR_TEXT);
                break;
            case 1:
                helpTile(activity, row, WorkspaceIconView.PLUS, activity.getString(R.string.cl_node_add), null, accent);
                helpLink(activity, row, neutral);
                helpTile(activity, row, WorkspaceIconView.NODE, "love.load", activity.getString(R.string.cl_node_event), Workspace.COLOR_TEXT);
                helpLink(activity, row, neutral);
                helpTile(activity, row, WorkspaceIconView.CONSOLE, "print", "Hello!", Workspace.COLOR_TEXT);
                break;
            case 2:
                helpTile(activity, row, WorkspaceIconView.NODE, "love.load", activity.getString(R.string.cl_node_event), neutral);
                helpLink(activity, row, neutral, true);
                helpTile(activity, row, WorkspaceIconView.CONSOLE, "print", activity.getString(R.string.cl_node_help_execution), neutral);
                row = helpRow(activity, panel);
                helpTile(activity, row, WorkspaceIconView.NODE, activity.getString(R.string.cl_node_value_number), "10", accent);
                helpLink(activity, row, accent);
                helpTile(activity, row, WorkspaceIconView.CONSOLE, "print", activity.getString(R.string.cl_node_value_input) + ": 10", accent);
                break;
            case 3:
                helpTile(activity, row, WorkspaceIconView.SETTINGS, activity.getString(R.string.cl_node_parameters), null, accent);
                helpLink(activity, row, neutral);
                helpTile(activity, row, WorkspaceIconView.PALETTE, activity.getString(R.string.cl_node_graphics_color), "R: 0.2  G: 0.7  B: 0.4  A: 1", Workspace.COLOR_TEXT);
                View swatch = new View(activity) {
                    private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                    @Override protected void onDraw(android.graphics.Canvas c) {
                        NodeEditorPresentation.drawColorSwatch(c, paint, dp(activity, 4), dp(activity, 4),
                                getWidth() - dp(activity, 4), getHeight() - dp(activity, 4), 0xFF33B366);
                    }
                };
                row.addView(swatch, new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 30)));
                break;
            case 4:
                helpTile(activity, row, WorkspaceIconView.SAVE, activity.getString(R.string.cl_node_save), null, accent);
                helpLink(activity, row, neutral);
                helpTile(activity, row, WorkspaceIconView.CODE, activity.getString(R.string.cl_node_preview), null, Workspace.COLOR_TEXT);
                helpLink(activity, row, neutral);
                helpTile(activity, row, WorkspaceIconView.PLAY, activity.getString(R.string.cl_node_help_play), null, accent);
                break;
            case 5:
                helpTile(activity, row, WorkspaceIconView.NODE, "main.lua", "Node Editor", accent);
                helpLink(activity, row, accent);
                helpTile(activity, row, WorkspaceIconView.CODE, "player.lua", "player:health", Workspace.COLOR_TEXT);
                break;
            default: break;
        }
    }

    /** The same caution surface is used for signing and visual-file warnings. */
    static LinearLayout warningPanel(Activity activity, String title, String detail) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 14), dp(activity, 14), dp(activity, 14), dp(activity, 14));
        GradientDrawable bg = background(activity, 0xFF30291D, 12, false);
        bg.setStroke(Math.max(1, dp(activity, 1)), 0xFFB78B42);
        panel.setBackground(bg);
        TextView heading = text(activity, title, 15, 0xFFFFCB78);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        panel.addView(heading);
        // The caution surface stays dark in both themes.
        TextView message = text(activity, detail, 14, 0xFFFFEED7);
        message.setPadding(0, dp(activity, 10), 0, 0);
        panel.addView(message);
        return panel;
    }

    /** Shared compact checkbox for export permissions and optional acknowledgement. */
    static CheckBox checkboxRow(Activity activity, LinearLayout body, int label,
                                          boolean enabled) {
        return checkboxRow(activity, body, activity.getString(label), enabled, null);
    }

    static CheckBox checkboxRow(Activity activity, LinearLayout body, String label,
                               boolean enabled, Runnable onChange) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(activity, 44));
        CheckBox check = new CheckBox(activity);
        check.setButtonDrawable(android.R.color.transparent);
        check.setPadding(0, 0, 0, 0);
        check.setMinWidth(0);
        check.setMinHeight(0);
        check.setContentDescription(label);
        GradientDrawable background = background(activity, Color.TRANSPARENT, 4, false);
        background.setStroke(Math.max(1, dp(activity, 1)), Workspace.COLOR_FOLDER);
        check.setBackground(background);
        FrameLayout frame = new FrameLayout(activity);
        frame.addView(check, new FrameLayout.LayoutParams(-1, -1));
        WorkspaceIconView mark = new WorkspaceIconView(activity, WorkspaceIconView.CHECK,
            Workspace.COLOR_ACCENT_TEXT);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(mark, new FrameLayout.LayoutParams(dp(activity, 16), dp(activity, 16), Gravity.CENTER));
        Runnable refresh = () -> {
            background.setColor(check.isChecked() ? Workspace.COLOR_FOLDER : Color.TRANSPARENT);
            mark.setVisibility(check.isChecked() ? View.VISIBLE : View.INVISIBLE);
        };
        check.setChecked(enabled);
        check.setOnCheckedChangeListener((button, checked) -> {
            refresh.run();
            if (onChange != null) onChange.run();
        });
        refresh.run();
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(dp(activity, 22), dp(activity, 22));
        checkParams.rightMargin = dp(activity, 12);
        row.addView(frame, checkParams);
        TextView text = new TextView(activity);
        text.setText(label);
        text.setTextSize(15);
        text.setTextColor(Workspace.COLOR_TEXT);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1f));
        row.setOnClickListener(v -> check.setChecked(!check.isChecked()));
        row.setFocusable(true);
        body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        return check;
    }

    static void confirm(Activity activity, String title, String detail,
                        String label, Runnable onConfirm, Runnable onCancel) {
        if (notReady(activity)) return;
        confirm(activity, title, detail, label, activity.getString(R.string.cl_cancel), onConfirm, onCancel);
    }

    static void confirm(Activity activity, String title, String detail,
                        String label, String negativeLabel, Runnable onConfirm, Runnable onCancel) {
        if (notReady(activity) || onConfirm == null || onCancel == null) return;
        LinearLayout body = body(activity, title, detail);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = button(activity, negativeLabel, false);
        TextView confirm = button(activity, label, true);
        LinearLayout.LayoutParams cancelParams =
                new LinearLayout.LayoutParams(0, dp(activity, 46), 1f);
        cancelParams.rightMargin = dp(activity, 10);
        actions.addView(cancel, cancelParams);
        actions.addView(confirm, new LinearLayout.LayoutParams(0, dp(activity, 46), 1f));
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, -2);
        actionsParams.topMargin = dp(activity, 20);
        body.addView(actions, actionsParams);

        Dialog dialog = show(activity, body);
        dialog.setOnCancelListener(d -> onCancel.run());
        cancel.setOnClickListener(v -> dialog.cancel());
        confirm.setOnClickListener(v -> {
            dialog.dismiss();
            onConfirm.run();
        });
    }

    static void choose(Activity activity, String title, String detail,
                       String firstLabel, Runnable firstAction,
                       String secondLabel, Runnable secondAction) {
        if (notReady(activity)) return;
        LinearLayout body = body(activity, title, detail);
        TextView first = button(activity, firstLabel, true);
        TextView second = button(activity, secondLabel, false);
        TextView cancel = button(activity, activity.getString(R.string.cl_cancel), false);
        for (TextView view : new TextView[]{first, second, cancel}) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(activity, 46));
            params.topMargin = dp(activity, 10);
            body.addView(view, params);
        }
        Dialog dialog = show(activity, body);
        first.setOnClickListener(v -> { dialog.dismiss(); firstAction.run(); });
        second.setOnClickListener(v -> { dialog.dismiss(); secondAction.run(); });
        cancel.setOnClickListener(v -> dialog.dismiss());
    }

    interface RecoveryAction {
        RecoveryItem run() throws java.io.IOException;
    }

    static final class RecoveryItem {
        final String path, detail, firstLabel, secondLabel;
        final RecoveryAction first, second;
        RecoveryItem(String path, String detail, String firstLabel, RecoveryAction first,
                     String secondLabel, RecoveryAction second) {
            this.path = path;
            this.detail = detail;
            this.firstLabel = firstLabel;
            this.first = first;
            this.secondLabel = secondLabel;
            this.second = second;
        }
    }

    /** One scrollable recovery window; actions update the corresponding row in place. */
    static void recoveryList(Activity activity, java.util.List<RecoveryItem> items) {
        if (notReady(activity) || items.isEmpty()) return;
        LinearLayout panel = body(activity, activity.getString(R.string.cl_recovery_title),
                activity.getString(R.string.cl_recovery_notice));
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(list, new android.widget.ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, -2, 1f);
        scrollParams.topMargin = dp(activity, 8);
        panel.addView(scroll, scrollParams);
        TextView later = button(activity, activity.getString(R.string.cl_close), false);
        LinearLayout.LayoutParams footer = new LinearLayout.LayoutParams(-1, dp(activity, 46));
        footer.topMargin = dp(activity, 12);
        panel.addView(later, footer);
        Dialog dialog = show(activity, panel);
        for (RecoveryItem item : items) addRecoveryItem(activity, dialog, list, item, list.getChildCount());
        later.setOnClickListener(v -> dialog.dismiss());
    }

    private static void addRecoveryItem(Activity activity, Dialog dialog, LinearLayout list,
                                        RecoveryItem item, int index) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        row.setBackground(background(activity, Workspace.COLOR_FIELD, 12, true));
        TextView path = text(activity, item.path, 14, Workspace.COLOR_TEXT);
        path.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(path);
        if (item.detail != null && !item.detail.isEmpty()) {
            TextView detail = text(activity, item.detail, 12, Workspace.COLOR_MUTED);
            detail.setPadding(0, dp(activity, 4), 0, 0);
            row.addView(detail);
        }
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        addRecoveryAction(activity, dialog, list, row, actions, item.firstLabel, item.first, true);
        if (item.second != null)
            addRecoveryAction(activity, dialog, list, row, actions, item.secondLabel, item.second, false);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(activity, 8);
        row.addView(actions, actionParams);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(activity, 8);
        list.addView(row, index, params);
    }

    private static void addRecoveryAction(Activity activity, Dialog dialog, LinearLayout list,
                                          LinearLayout row, LinearLayout actions, String label,
                                          RecoveryAction action, boolean primary) {
        TextView control = button(activity, label, primary);
        control.setTextSize(13);
        control.setMinHeight(dp(activity, 44));
        control.setPadding(dp(activity, 6), dp(activity, 6), dp(activity, 6), dp(activity, 6));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
        if (!primary) params.leftMargin = dp(activity, 8);
        actions.addView(control, params);
        control.setOnClickListener(v -> {
            try {
                RecoveryItem next = action.run();
                int index = list.indexOfChild(row);
                if (index < 0) return;
                list.removeViewAt(index);
                if (next != null) addRecoveryItem(activity, dialog, list, next, index);
                if (list.getChildCount() == 0) dialog.dismiss();
            } catch (java.io.IOException | RuntimeException error) {
                android.util.Log.w("CodeLove", "Recovery decision failed", error);
                CodeLoveNotice.error(activity, R.string.cl_recovery_failed);
            }
        });
    }

    // Keep the header and actions visible; only the release notes scroll.
    static Dialog updateOffer(Activity activity, String detail, String notes,
                              Runnable download, Runnable skip) {
        if (notReady(activity)) return null;
        android.graphics.Rect visible = new android.graphics.Rect();
        activity.getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
        android.util.DisplayMetrics metrics = activity.getResources().getDisplayMetrics();
        int width = visible.width() > 0 ? visible.width() : metrics.widthPixels;
        int height = visible.height() > 0 ? visible.height() : metrics.heightPixels;
        boolean landscape = width > height;
        int dialogWidth = Math.min(Math.max(dp(activity, 1), width - dp(activity, 24)),
            dp(activity, landscape ? 640 : 440));
        int dialogHeight = Math.min(Math.max(dp(activity, 1), height - dp(activity, 24)),
            dp(activity, 540));
        LinearLayout body = body(activity, activity.getString(R.string.cl_update_available), detail);
        if (landscape) {
            body.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 12));
            body.getChildAt(1).setPadding(0, dp(activity, 4), 0, 0);
        }

        TextView description = text(activity, "", 14, Workspace.COLOR_MUTED);
        description.setText(ReleaseNotes.format(notes));
        description.setLineSpacing(dp(activity, 2), 1f);
        description.setPadding(0, 0, dp(activity, 8), dp(activity, 4));
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.setFillViewport(false);
        scroll.addView(description, new android.widget.ScrollView.LayoutParams(-1, -2));
        LinearLayout.LayoutParams notesParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        notesParams.topMargin = dp(activity, 10);
        notesParams.bottomMargin = dp(activity, 8);
        body.addView(scroll, notesParams);

        TextView first = button(activity, activity.getString(R.string.cl_update_download), true);
        TextView second = button(activity, activity.getString(R.string.cl_update_skip), false);
        TextView later = button(activity, activity.getString(R.string.cl_update_later), false);
        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        int index = 0;
        for (TextView view : new TextView[]{first, second, later}) {
            view.setPadding(dp(activity, 4), 0, dp(activity, 4), 0);
            view.setTextSize(landscape ? 13 : 15);
            LinearLayout.LayoutParams params = landscape
                ? new LinearLayout.LayoutParams(0, dp(activity, 48), 1f)
                : new LinearLayout.LayoutParams(-1, dp(activity, 44));
            if (index++ > 0) {
                if (landscape) params.leftMargin = dp(activity, 6);
                else params.topMargin = dp(activity, 6);
            }
            actions.addView(view, params);
        }
        body.addView(actions, new LinearLayout.LayoutParams(-1, -2));
        Dialog dialog = show(activity, body);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setGravity(Gravity.CENTER);
            window.setLayout(dialogWidth, dialogHeight);
        }
        first.setOnClickListener(v -> { dialog.dismiss(); download.run(); });
        second.setOnClickListener(v -> { dialog.dismiss(); skip.run(); });
        later.setOnClickListener(v -> dialog.dismiss());
        return dialog;
    }

    static Dialog updateProgress(Activity activity, TextView status, Runnable cancel) {
        LinearLayout body = body(activity, activity.getString(R.string.cl_update_download), "");
        status.setTextColor(Workspace.COLOR_MUTED);
        status.setTextSize(14);
        body.addView(status);
        TextView stop = button(activity, activity.getString(R.string.cl_cancel), false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(activity, 46));
        params.topMargin = dp(activity, 16);
        body.addView(stop, params);
        Dialog dialog = show(activity, body);
        dialog.setCancelable(false);
        stop.setOnClickListener(v -> { cancel.run(); dialog.dismiss(); });
        return dialog;
    }

    static Dialog progress(Activity activity, String title, String detail) {
        LinearLayout content = body(activity, title, detail);
        Dialog dialog = show(activity, content);
        dialog.setCancelable(false);
        return dialog;
    }

    /** A real stage indicator, not a fabricated percentage of signing/assembly work. */
    static final class ExportProgress {
        private final Activity activity;
        private final Dialog dialog;
        private final TextView description;
        private final android.view.View bar;
        private final TextView counter;
        private float fraction;
        private final boolean savingFile;
        private volatile int stageLabel;

        ExportProgress(Activity activity, int stage, boolean savingFile) {
            this(activity, stage, savingFile, false);
        }

        ExportProgress(Activity activity, int stage, boolean savingFile, boolean bundle) {
            this.activity = activity;
            LinearLayout content = body(activity,
                activity.getString(bundle ? R.string.cl_export_aab_title : R.string.cl_export_title),
                activity.getString(stage));
            description = (TextView) content.getChildAt(1);
            description.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
            this.savingFile = savingFile;
            stageLabel = stage;
            bar = new android.view.View(activity) {
                private final android.graphics.Paint paint =
                    new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

                @Override protected void onDraw(android.graphics.Canvas canvas) {
                    super.onDraw(canvas);
                    float radius = getHeight() / 2f;
                    paint.setColor(Workspace.COLOR_FIELD);
                    canvas.drawRoundRect(0, 0, getWidth(), getHeight(), radius, radius, paint);
                    float fill = getWidth() * fraction;
                    if (fill > 0) {
                        paint.setColor(Workspace.COLOR_FOLDER);
                        canvas.drawRoundRect(0, 0, fill, getHeight(), radius, radius, paint);
                    }
                }
            };
            bar.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(activity, 8));
            params.topMargin = dp(activity, 18);
            content.addView(bar, params);
            counter = text(activity, "", 12, Workspace.COLOR_MUTED);
            counter.setPadding(0, dp(activity, 10), 0, 0);
            content.addView(counter);
            counter.setText(savingFile
                ? activity.getString(R.string.cl_export_progress_copy, 0)
                : activity.getString(R.string.cl_export_progress_steps, 1, 4));
            dialog = show(activity, content);
            dialog.setCancelable(false);
        }

        int currentStage() { return stageLabel; }

        void stage(int label, int completed) {
            stageLabel = label;
            activity.runOnUiThread(() -> {
                if (!dialog.isShowing() || notReady(activity)) return;
                description.setText(label);
                if (savingFile) {
                    // Verification starts only after all bytes have been copied.
                    fraction = 1f;
                    counter.setText(activity.getString(R.string.cl_export_progress_copy, 100));
                } else {
                    int done = Math.max(0, Math.min(4, completed));
                    fraction = done / 4f;
                    counter.setText(activity.getString(R.string.cl_export_progress_steps,
                        Math.min(4, done + 1), 4));
                }
                bar.invalidate();
            });
        }

        void saving(int percent) {
            activity.runOnUiThread(() -> {
                if (!dialog.isShowing() || notReady(activity)) return;
                fraction = Math.max(0, Math.min(100, percent)) / 100f;
                bar.invalidate();
                counter.setText(activity.getString(R.string.cl_export_progress_copy, percent));
            });
        }

        void close() {
            activity.runOnUiThread(() -> {
                if (dialog.isShowing()) dialog.dismiss();
            });
        }
    }

    static void exportError(Activity activity, String detail) {
        exportError(activity, detail, false);
    }

    static void exportError(Activity activity, String detail, boolean bundle) {
        if (notReady(activity)) return;
        LinearLayout content = body(activity, activity.getString(bundle
            ? R.string.cl_export_aab_error_title : R.string.cl_export_error_title), detail);
        TextView copy = button(activity, activity.getString(R.string.cl_export_error_copy), true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(activity, 46));
        params.topMargin = dp(activity, 18);
        content.addView(copy, params);
        TextView close = button(activity, activity.getString(R.string.cl_close), false);
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(-1, dp(activity, 46));
        closeParams.topMargin = dp(activity, 8);
        content.addView(close, closeParams);
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.addView(content, new android.widget.FrameLayout.LayoutParams(-1, -2));
        scroll.setBackground(background(activity, Workspace.COLOR_PANEL, 18, false));
        scroll.setClipToOutline(true);
        Dialog dialog = show(activity, scroll);
        copy.setOnClickListener(v -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("CodeLove", detail));
                // Android 13+ already provides clipboard confirmation.
                if (android.os.Build.VERSION.SDK_INT < 33) {
                    CodeLoveNotice.success(activity, R.string.cl_export_error_copied);
                }
            }
        });
        close.setOnClickListener(v -> dialog.dismiss());
    }

    static void password(Activity activity, String title, String detail,
                         String label, PasswordAction action) {
        if (notReady(activity) || action == null) return;
        LinearLayout body = body(activity, title, detail);
        EditText field = new EditText(activity);
        field.setSingleLine(true);
        field.setTextSize(15);
        field.setTextColor(Workspace.COLOR_TEXT);
        field.setHintTextColor(Workspace.COLOR_MUTED);
        field.setHint(activity.getString(R.string.cl_locale_sign_51));
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setPadding(dp(activity, 14), 0, dp(activity, 14), 0);
        field.setBackground(background(activity, Workspace.COLOR_FIELD, 12, true));
        LinearLayout.LayoutParams fieldParams =
                new LinearLayout.LayoutParams(-1, dp(activity, 52));
        fieldParams.topMargin = dp(activity, 14);
        body.addView(field, fieldParams);

        TextView error = text(activity, "", 12, Workspace.COLOR_DANGER);
        LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(-1, -2);
        errorParams.topMargin = dp(activity, 8);
        body.addView(error, errorParams);

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancel = button(activity, activity.getString(R.string.cl_cancel), false);
        TextView confirm = button(activity, label, true);
        LinearLayout.LayoutParams cancelParams =
                new LinearLayout.LayoutParams(0, dp(activity, 46), 1f);
        cancelParams.rightMargin = dp(activity, 10);
        actions.addView(cancel, cancelParams);
        actions.addView(confirm, new LinearLayout.LayoutParams(0, dp(activity, 46), 1f));
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, -2);
        actionsParams.topMargin = dp(activity, 16);
        body.addView(actions, actionsParams);
        Dialog dialog = show(activity, body);

        cancel.setOnClickListener(v -> { field.setText(""); dialog.dismiss(); });
        confirm.setOnClickListener(v -> {
            char[] secret = field.getText().toString().toCharArray();
            if (secret.length == 0) {
                error.setText(activity.getString(R.string.cl_locale_sign_52));
                Arrays.fill(secret, '\0');
                return;
            }
            field.setText("");
            dialog.dismiss();
            try {
                action.onPassword(secret);
            } catch (RuntimeException ex) {
                Arrays.fill(secret, '\0');
                throw ex;
            }
        });
    }

    private static boolean notReady(Activity activity) {
        return activity == null || activity.isDestroyed() || activity.isFinishing();
    }

    private static LinearLayout body(Activity activity, String title, String detail) {
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(activity, 20), dp(activity, 22),
                dp(activity, 20), dp(activity, 20));
        body.setBackground(background(activity, Workspace.COLOR_PANEL, 18, false));
        body.setClipToOutline(true);
        TextView heading = text(activity, title, 20, Workspace.COLOR_TEXT);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(heading);
        TextView description = text(activity, detail, 14, Workspace.COLOR_MUTED);
        description.setLineSpacing(dp(activity, 2), 1f);
        description.setPadding(0, dp(activity, 12), 0, 0);
        body.addView(description);
        return body;
    }

    private static Dialog show(Activity activity, android.view.View content) {
        Dialog dialog = new CodeLoveNotice.HostDialog(activity);
        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.65f);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            int width = activity.getResources().getDisplayMetrics().widthPixels;
            window.setLayout(Math.min(width - dp(activity, 32), dp(activity, 440)),
                    WindowManager.LayoutParams.WRAP_CONTENT);
        }
        return dialog;
    }

    private static TextView button(Activity activity, String name, boolean primary) {
        TextView view = text(activity, name, 15,
                primary ? Workspace.actionText(Workspace.COLOR_FOLDER) : Workspace.COLOR_TEXT);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setGravity(Gravity.CENTER);
        view.setBackground(background(activity,
                primary ? Workspace.actionBackground(Workspace.COLOR_FOLDER) : Workspace.COLOR_FIELD, 12, !primary));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    private static TextView text(Activity activity, String value, int size, int color) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(size);
        return view;
    }

    private static GradientDrawable background(Activity activity, int color,
                                               int radius, boolean border) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(activity, radius));
        if (border) bg.setStroke(Math.max(1, dp(activity, 1)), Workspace.COLOR_BORDER);
        return bg;
    }

    private static int dp(Activity activity, float size) {
        return Math.round(size * activity.getResources().getDisplayMetrics().density);
    }
}
