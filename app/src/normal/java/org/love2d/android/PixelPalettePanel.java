// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.Workspace.*;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Global editor preferences, independent of project storage and image undo history. */
final class PixelPalettePanel {
    private static final String DEFAULT = "default", RECENT = "recent", CUSTOM = "palette:";
    private final PixelEditorActivity host;
    private final PixelCanvas canvas;
    private final SharedPreferences prefs;
    private final List<Integer> recent;
    private final PixelPaletteTransfer transfer;
    private String active;
    private List<Integer> colors;
    private TextView selector;
    private HorizontalScrollView strip;
    private boolean wide;

    PixelPalettePanel(PixelEditorActivity host, PixelCanvas canvas, PixelPaletteTransfer transfer) {
        this.host = host;
        this.canvas = canvas;
        this.transfer = transfer;
        prefs = host.getSharedPreferences("pixel_palettes", android.content.Context.MODE_PRIVATE);
        recent = PixelPalette.decode(prefs.getString(RECENT, ""));
        canvas.color = prefs.getInt("current", canvas.color);
        String key = prefs.getString("selected", DEFAULT);
        select(prefs.contains(key) ? key : DEFAULT);
    }

    private int dp(int n) { return host.dp(n); }

    private String name(String key) {
        if (key.equals(DEFAULT)) return host.getString(R.string.px_default);
        if (key.equals(RECENT)) return host.getString(R.string.px_recent);
        return key.substring(CUSTOM.length());
    }

    private void select(String key) {
        active = key;
        colors = DEFAULT.equals(key) ? PixelPalette.DEFAULT : RECENT.equals(key) ? recent
                : PixelPalette.decode(prefs.getString(key, ""));
        prefs.edit().putString("selected", key).apply();
        if (selector != null) render(false);
    }

    void remember() {
        if (!PixelPalette.remember(recent, canvas.color)) return;
        prefs.edit().putInt("current", canvas.color).putString(RECENT, PixelPalette.encode(recent)).apply();
        if (selector != null && RECENT.equals(active)) render(false);
    }

    private void use(int color) {
        canvas.color = color;
        remember();
        host.update();
    }

    void addHeader(LinearLayout panel) {
        LinearLayout row = host.box(false);
        selector = host.text("", 14, true);
        selector.setTextColor(COLOR_FOLDER);
        row.addView(selector, new LayoutParams(0, -1, 1));
        row.addView(new WorkspaceIconView(host, WorkspaceIconView.CHEVRON_DOWN, COLOR_FOLDER), dp(16), dp(16));
        row.setOnClickListener(v -> menu(false));
        TextView add = host.text("+", 22, false);
        add.setTextColor(COLOR_FOLDER);
        add.setGravity(Gravity.CENTER);
        add.setContentDescription(host.getString(R.string.px_add_color));
        add.setTooltipText(add.getContentDescription());
        add.setOnClickListener(v -> {
            if (active.startsWith(CUSTOM)) addColor(active);
            else menu(true);
        });
        row.addView(add, dp(40), -1);
        panel.addView(row, -1, dp(36));
    }

    void addStrip(LinearLayout panel, boolean landscape) {
        wide = landscape;
        strip = new HorizontalScrollView(host);
        strip.setHorizontalScrollBarEnabled(false);
        strip.setFillViewport(true);
        panel.addView(strip, -1, wide ? dp(68) : dp(34));
        render(false);
    }

    private void render(boolean end) {
        selector.setText(name(active));
        selector.setTooltipText(name(active));
        strip.removeAllViews();
        LinearLayout pages = host.box(false);
        strip.addView(pages);
        if (colors.isEmpty()) {
            TextView hint = host.text(host.getString(active.equals(RECENT)
                    ? R.string.px_no_recent : R.string.px_no_colors), 12, false);
            hint.setTextColor(COLOR_MUTED);
            pages.addView(hint);
            return;
        }
        // Keep the original ten swatches per viewport, five per row in landscape.
        int columns = wide ? 5 : 10;
        for (int i = 0; i < colors.size(); i += 10) {
            LinearLayout page = host.box(true);
            page.setMinimumWidth(columns * dp(32));
            pages.addView(page, new LayoutParams(-2, -2, 1));
            for (int offset = 0; offset < 10; offset += columns) {
                LinearLayout row = host.box(false);
                page.addView(row, -1, dp(34));
                for (int j = 0; j < columns; j++) {
                    int index = i + offset + j;
                    View chip = new View(host);
                    if (index < colors.size()) {
                        int color = colors.get(index);
                        chip.setBackground(CodeLoveModal.background(host, color, 6, true));
                        chip.setContentDescription(PixelPalette.format(color));
                        chip.setOnClickListener(v -> use(color));
                        if (active.startsWith(CUSTOM)) chip.setOnLongClickListener(v -> {
                            colorMenu(index);
                            return true;
                        });
                    }
                    LayoutParams lp = new LayoutParams(0, dp(28), 1);
                    lp.setMargins(dp(2), 0, dp(2), 0);
                    row.addView(chip, lp);
                }
            }
        }
        strip.post(() -> {
            if (pages.getParent() == strip) strip.scrollTo(end ? pages.getWidth() : 0, 0);
        });
    }

    private final class Menu {
        private final LinearLayout options = host.box(true);
        private Dialog dialog;

        void option(String title, boolean marked, Runnable action) {
            TextView button = CodeLoveModal.button(host, title, marked);
            button.setOnClickListener(v -> { dialog.dismiss(); action.run(); });
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.topMargin = dp(5);
            button.setMinimumHeight(dp(44));
            options.addView(button, lp);
        }

        void show(String title) {
            LinearLayout body = host.box(true);
            body.setPadding(dp(12), dp(8), dp(12), dp(12));
            body.setBackground(CodeLoveModal.background(host, COLOR_PANEL, 16, true));
            CodeLoveDialogHeader header = new CodeLoveDialogHeader(host, title, R.string.cl_close, -1, 0, false);
            body.addView(header);
            ScrollView scroll = new ScrollView(host);
            scroll.addView(options);
            body.addView(scroll, new LayoutParams(-1, -2, 1));
            dialog = CodeLoveModal.show(host, body);
            header.close.setOnClickListener(v -> dialog.dismiss());
        }
    }

    private void menu(boolean adding) {
        canvas.cancelStroke();
        Menu menu = new Menu();
        menu.option(host.getString(R.string.px_new_palette), false, () ->
                prompt(null, adding ? Collections.singletonList(canvas.color) : Collections.emptyList()));
        if (!adding) {
            menu.option(name(DEFAULT), DEFAULT.equals(active), () -> select(DEFAULT));
            menu.option(name(RECENT), RECENT.equals(active), () -> select(RECENT));
            menu.option(host.getString(R.string.px_extract), false, this::extract);
            menu.option(host.getString(R.string.px_import), false, transfer::open);
            if (!colors.isEmpty()) menu.option(host.getString(R.string.px_export), false,
                    () -> transfer.save(name(active), PixelPalette.encode(colors)));
            if (active.startsWith(CUSTOM)) {
                menu.option(host.getString(R.string.cl_rename), false, () -> prompt(active, colors));
                menu.option(host.getString(R.string.cl_delete), false, () ->
                        CodeLoveModal.confirm(host, name(active), host.getString(R.string.px_delete_palette),
                                host.getString(R.string.cl_delete), () -> {
                                    prefs.edit().remove(active).apply();
                                    select(DEFAULT);
                                }, () -> {}));
            }
        }
        List<String> keys = new ArrayList<>(prefs.getAll().keySet());
        keys.sort(String.CASE_INSENSITIVE_ORDER);
        for (String key : keys) {
            if (!key.startsWith(CUSTOM)) continue;
            menu.option(name(key), key.equals(active), () -> {
                if (adding) addColor(key); else select(key);
            });
        }
        menu.show(host.getString(adding ? R.string.px_add_color : R.string.px_palettes));
    }

    private void addColor(String key) {
        if (!active.equals(key)) select(key);
        if (colors.contains(canvas.color)) {
            CodeLoveNotice.show(host, R.string.px_duplicate);
        } else if (colors.size() >= PixelPalette.LIMIT) {
            CodeLoveNotice.show(host, R.string.px_full);
        } else {
            colors.add(canvas.color);
            persist(true);
        }
    }

    private void persist(boolean end) {
        prefs.edit().putString(active, PixelPalette.encode(colors)).apply();
        render(end);
    }

    private void colorMenu(int index) {
        int color = colors.get(index);
        Menu menu = new Menu();
        menu.option(host.getString(R.string.px_edit_color), false, () ->
                host.colorDialog(color, edited -> {
                    if (edited != color && colors.contains(edited)) {
                        CodeLoveNotice.show(host, R.string.px_duplicate);
                        return false;
                    }
                    colors.set(index, edited);
                    persist(false);
                    use(edited);
                    return true;
                }));
        menu.option(host.getString(R.string.px_remove_color), false, () -> {
            colors.remove(index);
            persist(false);
        });
        menu.show(PixelPalette.format(color));
    }

    void prompt(String old, List<Integer> initial) {
        LinearLayout content = host.box(true);
        EditText input = host.field(content, old == null ? "" : name(old),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 32);
        input.setHint(R.string.px_palette_name);
        input.setHintTextColor(COLOR_MUTED);
        host.showForm(old == null ? R.string.px_new_palette : R.string.cl_rename, content, () -> {
            String title = input.getText().toString().trim();
            String key = CUSTOM + title;
            boolean invalid = title.isEmpty() || title.equalsIgnoreCase(name(DEFAULT))
                    || title.equalsIgnoreCase(name(RECENT));
            for (String existing : prefs.getAll().keySet())
                if (!existing.equals(old) && existing.equalsIgnoreCase(key)) invalid = true;
            if (invalid) {
                input.setError(host.getString(R.string.px_bad_name));
                return false;
            }
            SharedPreferences.Editor edit = prefs.edit();
            if (old != null) edit.remove(old);
            edit.putString(key, PixelPalette.encode(initial)).apply();
            select(key);
            return true;
        });
    }

    private void extract() {
        int[] snapshot = canvas.snapshot();
        Dialog progress = CodeLoveModal.progress(host, host.getString(R.string.px_extract),
                host.getString(R.string.px_extract_hint));
        new Thread(() -> {
            List<Integer> result = PixelPalette.extract(snapshot);
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                progress.dismiss();
                if (result.isEmpty()) CodeLoveNotice.show(host, R.string.px_empty_image);
                else prompt(null, result);
            });
        }, "CodeLove-PaletteExtract").start();
    }
}
