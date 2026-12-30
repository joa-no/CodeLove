// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.Workspace.*;

import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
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
    private String active;
    private List<Integer> colors;
    private TextView selector;
    private HorizontalScrollView strip;
    private boolean wide;

    PixelPalettePanel(PixelEditorActivity host, PixelCanvas canvas) {
        this.host = host;
        this.canvas = canvas;
        prefs = host.getSharedPreferences("pixel_palettes", android.content.Context.MODE_PRIVATE);
        recent = PixelPalette.decode(prefs.getString(RECENT, ""));
        canvas.color = prefs.getInt("current", canvas.color);
        String key = prefs.getString("selected", DEFAULT);
        select(DEFAULT.equals(key) || RECENT.equals(key) || (key.startsWith(CUSTOM) && prefs.contains(key))
                ? key : DEFAULT);
    }

    private int dp(int n) { return host.dp(n); }

    private String name(String key) {
        if (key.equals(DEFAULT)) return host.getString(R.string.px_default);
        if (key.equals(RECENT)) return host.getString(R.string.px_recent);
        return key.substring(CUSTOM.length());
    }

    private List<Integer> paletteColors(String key) {
        return DEFAULT.equals(key) ? PixelPalette.DEFAULT : RECENT.equals(key) ? recent
                : PixelPalette.decode(prefs.getString(key, ""));
    }

    private void select(String key) {
        active = key;
        colors = paletteColors(key);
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
        LinearLayout picker = host.box(false);
        picker.addView(selector, new LayoutParams(0, -1, 1));
        LayoutParams arrow = new LayoutParams(dp(24), dp(24));
        arrow.setMarginStart(dp(12));
        arrow.setMarginEnd(dp(12));
        picker.addView(new WorkspaceIconView(host, WorkspaceIconView.CHEVRON_DOWN, COLOR_FOLDER), arrow);
        picker.setFocusable(true);
        picker.setOnClickListener(v -> menu(false));
        row.addView(picker, new LayoutParams(0, -1, 1));

        FrameLayout add = new FrameLayout(host);
        add.addView(new WorkspaceIconView(host, WorkspaceIconView.PLUS, COLOR_FOLDER),
                new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        add.setFocusable(true);
        add.setContentDescription(host.getString(R.string.px_add_color));
        add.setTooltipText(add.getContentDescription());
        add.setOnClickListener(v -> {
            if (active.startsWith(CUSTOM)) addColor(active);
            else menu(true);
        });
        LayoutParams addParams = new LayoutParams(dp(48), -1);
        addParams.setMarginStart(dp(4));
        row.addView(add, addParams);
        panel.addView(row, -1, dp(44));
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

        void option(int label, int icon, Runnable action) {
            boolean destructive = label == R.string.cl_delete || label == R.string.px_remove_color;
            LinearLayout button = host.box(false);
            button.setFocusable(true);
            button.setPadding(dp(14), dp(10), dp(14), dp(10));
            button.setBackground(CodeLoveModal.background(host, COLOR_FIELD, 12, true));
            WorkspaceIconView symbol = new WorkspaceIconView(host, icon,
                    destructive ? COLOR_DANGER : COLOR_FOLDER);
            symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            button.addView(symbol, dp(20), dp(20));
            TextView title = CodeLoveModal.text(host, host.getString(label), 15,
                    destructive ? COLOR_DANGER : COLOR_TEXT);
            title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            LayoutParams text = new LayoutParams(0, -2, 1);
            text.setMarginStart(dp(12));
            button.addView(title, text);
            button.setOnClickListener(v -> { dialog.dismiss(); action.run(); });
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.topMargin = dp(5);
            button.setMinimumHeight(dp(48));
            options.addView(button, lp);
        }

        void card(String key, boolean adding) {
            boolean custom = key.startsWith(CUSTOM);
            boolean selected = key.equals(active);
            List<Integer> preview = paletteColors(key);
            LinearLayout card = host.box(true);
            card.setPadding(dp(9), 0, dp(9), dp(10));
            GradientDrawable border = CodeLoveModal.background(host, COLOR_OUTER, 10, true);
            if (selected) border.setStroke(host.dp(1.25f), COLOR_FOLDER);
            card.setBackground(border);
            card.setSelected(selected);
            card.setFocusable(true);
            card.setOnClickListener(v -> {
                dialog.dismiss();
                if (adding) addColor(key); else select(key);
            });

            LinearLayout row = host.box(false);
            TextView label = host.text(name(key), 15, true);
            if (selected) label.setTextColor(COLOR_FOLDER);
            row.addView(label, new LayoutParams(0, -2, 1));
            if (selected) {
                row.addView(new WorkspaceIconView(host, WorkspaceIconView.CHECK, COLOR_FOLDER), dp(20), dp(20));
            } else if (RECENT.equals(key)) {
                row.addView(new View(host) {
                    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    @Override protected void onDraw(Canvas canvas) {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(host.dp(1.5f));
                        paint.setStrokeCap(Paint.Cap.ROUND);
                        paint.setColor(COLOR_MUTED);
                        float center = getWidth() / 2f;
                        canvas.drawCircle(center, center, center * .8f, paint);
                        canvas.drawLine(center, center, center, center * .5f, paint);
                        canvas.drawLine(center, center, center * 1.4f, center * 1.2f, paint);
                    }
                }, dp(20), dp(20));
            }
            if (custom && !adding) {
                TextView more = host.text("⋮", 22, true);
                more.setTextColor(COLOR_MUTED);
                more.setGravity(Gravity.CENTER);
                more.setContentDescription(host.getString(R.string.px_palette_actions, name(key)));
                more.setOnClickListener(v -> {
                    dialog.dismiss();
                    manage(key, preview);
                });
                LayoutParams action = new LayoutParams(dp(44), dp(44));
                action.rightMargin = -dp(9);
                row.addView(more, action);
            }
            row.setMinimumHeight(dp(44));
            card.addView(row, -1, -2);
            if (preview.isEmpty()) {
                TextView empty = host.text(host.getString(custom
                        ? R.string.px_no_colors : R.string.px_no_recent), 12, false);
                empty.setTextColor(COLOR_MUTED);
                card.addView(empty, -1, dp(28));
            } else {
                LinearLayout samples = host.box(false);
                for (int i = 0; i < 10; i++) {
                    View chip = new View(host);
                    if (i < preview.size()) {
                        chip.setBackground(CodeLoveModal.background(host, preview.get(i), 5, false));
                    }
                    LayoutParams slot = new LayoutParams(0, -1, 1);
                    if (i > 0) slot.leftMargin = dp(3);
                    samples.addView(chip, slot);
                }
                card.addView(samples, -1, dp(28));
            }
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.topMargin = dp(9);
            options.addView(card, lp);
        }

        void show(String title) { show(title, false, null); }

        void show(String title, boolean picker, View sample) {
            LinearLayout body = host.box(true);
            body.setPadding(dp(10), dp(8), dp(10), dp(12));
            body.setBackground(CodeLoveModal.background(host, COLOR_PANEL, 16, true));
            CodeLoveDialogHeader header = new CodeLoveDialogHeader(host, title, R.string.cl_close,
                    picker ? WorkspaceIconView.PLUS : -1, R.string.px_new_palette, true);
            if (sample != null) {
                LayoutParams swatch = new LayoutParams(dp(24), dp(24));
                swatch.setMarginEnd(dp(10));
                header.addView(sample, 0, swatch);
            }
            if (picker) {
                header.primary.setBackground(null);
                header.primary.setOnClickListener(v -> {
                    dialog.dismiss();
                    createMenu();
                });
            }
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
        if (adding) {
            menu.option(R.string.px_new_palette, WorkspaceIconView.PLUS, () ->
                    prompt(null, Collections.singletonList(canvas.color)));
        } else {
            menu.card(DEFAULT, false);
            menu.card(RECENT, false);
        }
        List<String> keys = new ArrayList<>(prefs.getAll().keySet());
        keys.removeIf(key -> !key.startsWith(CUSTOM));
        keys.sort(String.CASE_INSENSITIVE_ORDER);
        if (!keys.isEmpty()) {
            TextView section = host.text(host.getString(R.string.px_my_palettes), 13, true);
            section.setTextColor(COLOR_MUTED);
            section.setPadding(dp(3), dp(12), 0, 0);
            menu.options.addView(section, -1, -2);
            for (String key : keys) menu.card(key, adding);
        }
        menu.show(host.getString(adding ? R.string.px_add_color : R.string.px_palettes), !adding, null);
    }

    private void createMenu() {
        Menu menu = new Menu();
        menu.option(R.string.px_new_palette, WorkspaceIconView.PLUS, () -> prompt(null, Collections.emptyList()));
        menu.option(R.string.px_extract, WorkspaceIconView.IMAGE, this::extract);
        menu.show(host.getString(R.string.px_palettes));
    }

    private void manage(String key, List<Integer> palette) {
        Menu menu = new Menu();
        menu.option(R.string.cl_rename, WorkspaceIconView.PENCIL, () -> prompt(key, palette));
        menu.option(R.string.cl_delete, WorkspaceIconView.NODE_DELETE, () ->
                CodeLoveModal.confirm(host, name(key), host.getString(R.string.px_delete_palette),
                        host.getString(R.string.cl_delete), () -> {
                            prefs.edit().remove(key).apply();
                            if (active.equals(key)) select(DEFAULT);
                        }, () -> {}));
        menu.show(name(key));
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
        menu.option(R.string.px_edit_color, WorkspaceIconView.PENCIL, () ->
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
        menu.option(R.string.px_remove_color, WorkspaceIconView.NODE_DELETE, () -> {
            colors.remove(index);
            persist(false);
        });
        menu.show(PixelPalette.format(color), false, PixelColorControls.swatch(host, color));
    }

    private void prompt(String old, List<Integer> initial) {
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
            if (old == null || active.equals(old)) select(key);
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
