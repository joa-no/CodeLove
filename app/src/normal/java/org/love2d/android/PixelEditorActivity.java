// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import static org.love2d.android.PixelPalette.format;
import static org.love2d.android.Workspace.*;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.IOException;

/** A standalone screen in the editor process. Returning resumes normal workspace reconciliation. */
public final class PixelEditorActivity extends Activity {
    private PixelPalettePanel palettes;
    private static final int[] TOOL_ICONS = {WorkspaceIconView.PENCIL, WorkspaceIconView.ERASER,
            WorkspaceIconView.FILL, WorkspaceIconView.PICK};
    private static final int[] TOOL_LABELS = {R.string.px_pencil, R.string.px_eraser,
            R.string.px_fill, R.string.px_pick};
    private final View[] tools = new View[TOOL_ICONS.length];
    private PixelFile file;
    private PixelDocument doc;
    private PixelCanvas canvas;
    private FrameLayout root;
    private View undo, redo, grid, save, swatch;
    private TextView title, hex, brush, sizeLabel, dimensions;
    private WorkspaceIconView sizeIcon;
    private LinearLayout opacityRow;
    private TextView smaller, larger;
    TextView zoom;
    private boolean busy, landscape, collapsed;
    private int width, height;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(CodeLoveLocale.wrap(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Workspace.configureTheme(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(COLOR_OUTER);
        root.setFitsSystemWindows(true);
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int w = r - l - root.getPaddingLeft() - root.getPaddingRight();
            int h = b - t - root.getPaddingTop() - root.getPaddingBottom();
            if (w <= 0 || h <= 0 || (w == width && h == height)) return;
            width = w;
            height = h;
            root.post(this::layoutEditor);
        });
        setContentView(root);
        android.widget.ProgressBar progress = new android.widget.ProgressBar(this);
        root.addView(progress, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
        new Thread(() -> {
            try {
                PixelFile opened = new PixelFile(this, getIntent());
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    file = opened;
                    doc = file.document;
                    canvas = new PixelCanvas(this, doc);
                    palettes = new PixelPalettePanel(this, canvas);
                    layoutEditor();
                    if (file.copy) CodeLoveNotice.show(this, getString(R.string.px_copy, file.output.getName()));
                });
            } catch (IOException | RuntimeException error) {
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    android.widget.Toast.makeText(this, R.string.px_open_error, android.widget.Toast.LENGTH_LONG).show();
                    finish();
                });
            }
        }, "CodeLove-PixelOpen").start();
    }

    int dp(float value) { return CodeLoveDialogHeader.dp(this, value); }

    LinearLayout box(boolean vertical) {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        result.setGravity(Gravity.CENTER_VERTICAL);
        return result;
    }

    TextView text(String name, int size, boolean bold) {
        TextView view = CodeLoveModal.text(this, name, size, COLOR_TEXT);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private View icon(LinearLayout row, int kind, int label, Runnable action) {
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(getString(label));
        button.setTooltipText(getString(label));
        button.setBackground(CodeLoveModal.background(this, COLOR_FIELD, 10, false));
        button.addView(new WorkspaceIconView(this, kind, COLOR_TEXT),
                new FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER));
        button.setOnClickListener(v -> { if (!busy) { canvas.cancelStroke(); action.run(); } });
        LayoutParams params = new LayoutParams(dp(44), dp(44));
        if (row.getOrientation() == LinearLayout.VERTICAL) params.bottomMargin = dp(6);
        else params.rightMargin = dp(4);
        row.addView(button, params);
        return button;
    }

    private void selected(View view, boolean active) {
        view.setSelected(active);
        view.setBackground(CodeLoveModal.background(this,
                active ? Workspace.actionBackground(COLOR_FOLDER) : COLOR_FIELD, 10, active));
        tintIcon(view, active ? Workspace.actionText(COLOR_FOLDER) : COLOR_TEXT);
    }

    private static void tintIcon(View button, int color) {
        ((WorkspaceIconView) ((FrameLayout) button).getChildAt(0)).setAppearanceColor(color);
    }

    private void layoutEditor() {
        if (canvas == null || width <= 0 || isDestroyed() || isFinishing()) return;
        canvas.cancelStroke();
        landscape = width > height;
        root.removeAllViews();
        if (canvas.getParent() != null) ((FrameLayout) canvas.getParent()).removeView(canvas);
        LinearLayout page = box(true);
        page.setGravity(Gravity.TOP);
        page.setPadding(dp(6), dp(3), dp(6), dp(5));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout header = box(false);
        page.addView(header, -1, dp(48));
        icon(header, WorkspaceIconView.BACK, R.string.cl_back_to_codelove, this::onBackPressed);
        boolean split = !landscape || width < dp(560);
        TextView editor = text(getString(R.string.px_editor), 17, true);
        header.addView(editor, new LayoutParams(split ? 0 : -2, -2, split ? 1 : 0));
        LinearLayout actions = header;
        if (split) {
            actions = box(false);
            page.addView(actions, -1, dp(48));
        }
        FrameLayout panelToggle = new FrameLayout(this);
        panelToggle.setContentDescription(getString(R.string.px_panel));
        panelToggle.setTooltipText(getString(R.string.px_panel));
        panelToggle.addView(new WorkspaceIconView(this, WorkspaceIconView.IMAGE, COLOR_FOLDER),
                new FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER));
        panelToggle.setOnClickListener(v -> {
            collapsed = !collapsed;
            layoutEditor();
        });
        actions.addView(panelToggle, dp(40), dp(44));
        title = text("", 14, false);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        actions.addView(title, new LayoutParams(0, -2, 1));
        undo = icon(actions, WorkspaceIconView.UNDO, R.string.cl_editor_undo, () -> history(false));
        redo = icon(actions, WorkspaceIconView.REDO, R.string.cl_editor_redo, () -> history(true));
        grid = icon(actions, WorkspaceIconView.GRID, R.string.px_grid, () -> {
            canvas.grid = !canvas.grid;
            canvas.invalidate();
            update();
        });
        save = icon(header, WorkspaceIconView.SAVE, R.string.px_save, this::saveImage);
        LinearLayout body = box(!landscape);
        page.addView(body, new LayoutParams(-1, 0, 1));
        FrameLayout stage = new FrameLayout(this);
        // Keep both fingers on the canvas if a pinch crosses a floating tool.
        stage.setMotionEventSplittingEnabled(false);
        body.addView(stage, landscape ? new LayoutParams(0, -1, 1) : new LayoutParams(-1, 0, 1));
        zoom = text("", 12, false);
        zoom.setGravity(Gravity.CENTER);
        zoom.setBackground(CodeLoveModal.background(this, COLOR_FIELD, 9, true));
        zoom.setOnClickListener(v -> canvas.fit());
        stage.addView(canvas, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout rail = box(true);
        for (int i = 0; i < tools.length; i++) {
            PixelCanvas.Tool tool = PixelCanvas.Tool.values()[i];
            tools[i] = icon(rail, TOOL_ICONS[i], TOOL_LABELS[i], () -> { canvas.tool = tool; update(); });
        }
        ScrollView railScroll = new ScrollView(this) {
            @Override public boolean onTouchEvent(android.view.MotionEvent event) {
                // Let touches in the gaps reach the canvas when all tools fit.
                return (canScrollVertically(-1) || canScrollVertically(1)) && super.onTouchEvent(event);
            }
        };
        railScroll.setBackgroundColor(Color.TRANSPARENT);
        railScroll.setVerticalScrollBarEnabled(false);
        railScroll.addView(rail);
        stage.addView(railScroll, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT));
        stage.addView(zoom, new FrameLayout.LayoutParams(dp(60), dp(32), Gravity.RIGHT | Gravity.BOTTOM));
        LinearLayout content = properties();
        View panel = content;
        if (landscape) {
            // Only short side panels need a vertical scroll fallback.
            ScrollView side = new ScrollView(this);
            side.addView(content);
            panel = side;
        }
        panel.setBackground(CodeLoveModal.background(this, COLOR_PANEL, 14, true));
        body.addView(panel, landscape ? new LayoutParams(Math.min(dp(224), width / 3), -1)
                : new LayoutParams(-1, -2));
        panel.setVisibility(collapsed ? View.GONE : View.VISIBLE);
        canvas.post(canvas::reportZoom);
        update();
    }

    private LinearLayout properties() {
        LinearLayout panel = box(true);
        panel.setGravity(Gravity.TOP);
        panel.setPadding(dp(10), dp(4), dp(10), dp(4));
        palettes.addHeader(panel);
        LinearLayout colorRow = box(false);
        swatch = new View(this);
        colorRow.addView(swatch, dp(36), dp(36));
        hex = text("", 14, false);
        hex.setGravity(Gravity.CENTER);
        hex.setBackground(CodeLoveModal.background(this, COLOR_FIELD, 8, true));
        LayoutParams hexParams = new LayoutParams(0, dp(36), 1);
        hexParams.leftMargin = dp(8);
        colorRow.addView(hex, hexParams);
        colorRow.setOnClickListener(v -> colorDialog(canvas.color, color -> {
            canvas.color = color;
            palettes.remember();
            return true;
        }));
        panel.addView(colorRow, -1, dp(44));
        boolean shortSide = landscape && height < dp(width < dp(560) ? 464 : 416);
        palettes.addStrip(panel, landscape && !shortSide);
        divider(panel);
        boolean narrow = landscape || width < dp(320) || getResources().getConfiguration().fontScale > 1.15f;
        boolean stacked = narrow && !shortSide;
        LinearLayout sizing = box(stacked);
        LinearLayout caption = box(false);
        sizeIcon = new WorkspaceIconView(this, WorkspaceIconView.PENCIL, COLOR_FOLDER);
        caption.addView(sizeIcon, dp(20), dp(20));
        sizeLabel = text("", 14, true);
        sizeLabel.setPadding(dp(8), 0, 0, 0);
        caption.addView(sizeLabel, new LayoutParams(0, -2, 1));
        sizeLabel.setVisibility(shortSide ? View.GONE : View.VISIBLE);
        sizing.addView(caption, stacked ? new LayoutParams(-1, dp(30))
                : shortSide ? new LayoutParams(dp(24), dp(42)) : new LayoutParams(0, dp(42), 1));
        LinearLayout step = box(false);
        brush = text("", 14, true);
        brush.setGravity(Gravity.CENTER);
        brush.setBackground(CodeLoveModal.background(this, COLOR_FIELD, 8, true));
        for (int delta : new int[]{-1, 1}) {
            TextView button = text(delta < 0 ? "−" : "+", 21, false);
            if (delta < 0) smaller = button; else larger = button;
            button.setGravity(Gravity.CENTER);
            button.setContentDescription(getString(delta < 0 ? R.string.px_smaller : R.string.px_larger));
            button.setOnClickListener(v -> {
                canvas.size = Math.max(1, Math.min(32, canvas.size + delta));
                update();
            });
            step.addView(button, dp(40), -1);
            if (delta < 0) step.addView(brush, new LayoutParams(0, dp(32), 1));
        }
        sizing.addView(step, shortSide ? new LayoutParams(0, dp(42), 1)
                : new LayoutParams(stacked ? -1 : dp(144), dp(42)));
        panel.addView(sizing, -1, -2);
        opacityRow = opacityControl(stacked, shortSide);
        panel.addView(opacityRow, -1, -2);
        divider(panel);
        LinearLayout image = box(false);
        image.addView(new WorkspaceIconView(this, WorkspaceIconView.IMAGE, COLOR_FOLDER), dp(20), dp(20));
        TextView imageName = text(getString(R.string.px_image), 14, true);
        imageName.setPadding(dp(8), 0, 0, 0);
        image.addView(imageName, new LayoutParams(0, -2, 1));
        dimensions = text("", 13, false);
        dimensions.setTextColor(COLOR_MUTED);
        dimensions.setPadding(0, 0, dp(6), 0);
        image.addView(dimensions);
        image.addView(new WorkspaceIconView(this, WorkspaceIconView.CHEVRON_RIGHT, COLOR_FOLDER), dp(18), dp(18));
        image.setOnClickListener(v -> resizeDialog());
        panel.addView(image, -1, dp(42));
        return panel;
    }

    private static void updateStep(TextView button, boolean enabled) {
        button.setEnabled(enabled);
        button.setTextColor(enabled ? COLOR_FOLDER : COLOR_TEXT);
        button.setAlpha(enabled ? 1f : .4f);
    }

    private LinearLayout opacityControl(boolean stacked, boolean shortSide) {
        LinearLayout row = box(stacked);
        LinearLayout caption = box(false);
        View halfCircle = new View(this) {
            private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c) {
                float mid = getWidth() / 2f, r = mid * .74f;
                ink.setColor(COLOR_FOLDER);
                ink.setStyle(Paint.Style.FILL);
                c.drawArc(mid - r, mid - r, mid + r, mid + r, 90, 180, true, ink);
                ink.setStyle(Paint.Style.STROKE);
                ink.setStrokeWidth(dp(1.5f));
                c.drawCircle(mid, mid, r, ink);
            }
        };
        caption.addView(halfCircle, dp(20), dp(20));
        if (!shortSide) {
            TextView label = text(getString(R.string.px_opacity), 14, true);
            label.setPadding(dp(8), 0, 0, 0);
            caption.addView(label, new LayoutParams(0, -2, 1));
        }
        row.addView(caption, stacked ? new LayoutParams(-1, dp(30))
                : shortSide ? new LayoutParams(dp(24), dp(40)) : new LayoutParams(0, dp(40), 1));
        LinearLayout controls = box(false);
        TextView value = text(canvas.opacity + "%", 13, true);
        value.setGravity(Gravity.CENTER);
        value.setBackground(CodeLoveModal.background(this, COLOR_FIELD, 8, true));
        // Draw a thin track independently of the device theme, retaining a full-height touch target.
        SeekBar slider = new SeekBar(this) {
            private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected synchronized void onDraw(Canvas c) {
                float start = getPaddingLeft(), end = getWidth() - getPaddingRight();
                float y = getHeight() / 2f;
                track.setStrokeWidth(dp(3));
                track.setStrokeCap(Paint.Cap.ROUND);
                track.setColor(COLOR_BORDER);
                c.drawLine(start, y, end, y, track);
                track.setColor(COLOR_FOLDER);
                c.drawLine(start, y, start + (end - start) * getProgress() / getMax(), y, track);
                super.onDraw(c);
            }
        };
        slider.setContentDescription(getString(R.string.px_opacity));
        slider.setMax(100);
        slider.setProgress(canvas.opacity);
        slider.setProgressDrawable(new ColorDrawable(Color.TRANSPARENT));
        slider.setBackground(null);
        slider.setThumbTintList(null);
        slider.setSplitTrack(false);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(COLOR_FOLDER);
        thumb.setSize(dp(14), dp(14));
        slider.setThumb(thumb);
        slider.setThumbOffset(dp(7));
        slider.setPadding(dp(10), 0, dp(10), 0);
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                canvas.opacity = progress;
                value.setText(progress + "%");
            }
        });
        controls.addView(slider, new LayoutParams(0, -1, 1));
        controls.addView(value, dp(52), dp(32));
        row.addView(controls, shortSide ? new LayoutParams(0, dp(40), 1)
                : new LayoutParams(stacked ? -1 : dp(144), dp(40)));
        return row;
    }

    private void divider(LinearLayout panel) {
        View line = new View(this);
        line.setBackgroundColor(COLOR_BORDER);
        panel.addView(line, -1, dp(1));
    }

    void rememberColor() { palettes.remember(); }

    void update() {
        String name = file.output.getName();
        android.text.SpannableString caption = new android.text.SpannableString(name + (doc.dirty() ? " •" : ""));
        if (doc.dirty()) caption.setSpan(new android.text.style.ForegroundColorSpan(COLOR_FOLDER),
                name.length(), caption.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        title.setText(caption);
        undo.setEnabled(doc.canUndo());
        redo.setEnabled(doc.canRedo());
        undo.setAlpha(doc.canUndo() ? 1 : .4f);
        redo.setAlpha(doc.canRedo() ? 1 : .4f);
        save.setEnabled(doc.dirty() && !busy);
        tintIcon(save, save.isEnabled() ? COLOR_FOLDER : COLOR_TEXT);
        save.setAlpha(save.isEnabled() ? 1 : .4f);
        for (int i = 0; i < tools.length; i++) selected(tools[i], i == canvas.tool.ordinal());
        selected(grid, canvas.grid);
        swatch.setBackground(CodeLoveModal.background(this, canvas.color, 8, true));
        hex.setText(format(canvas.color));
        brush.setText(canvas.size + " px");
        updateStep(smaller, canvas.size > 1);
        updateStep(larger, canvas.size < 32);
        boolean eraser = canvas.tool == PixelCanvas.Tool.ERASER;
        sizeIcon.setKind(eraser ? WorkspaceIconView.ERASER : WorkspaceIconView.PENCIL);
        sizeLabel.setText(eraser ? R.string.px_eraser_size : R.string.px_size);
        sizeIcon.setContentDescription(sizeLabel.getVisibility() == View.GONE ? sizeLabel.getText() : null);
        opacityRow.setVisibility(canvas.tool == PixelCanvas.Tool.PENCIL ? View.VISIBLE : View.GONE);
        dimensions.setText(doc.width() + " × " + doc.height() + " px");
    }

    private void history(boolean forward) {
        if (forward) doc.redo(); else doc.undo();
        canvas.refresh();
        update();
    }

    EditText field(LinearLayout panel, String value, int type, int max) {
        EditText input = new EditText(this);
        input.setSingleLine();
        input.setInputType(type);
        input.setTextColor(COLOR_TEXT);
        input.setPadding(dp(10), 0, dp(10), 0);
        input.setBackground(CodeLoveModal.background(this, COLOR_FIELD, 9, true));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        input.setText(value);
        input.setSelectAllOnFocus(true);
        panel.addView(input, -1, dp(44));
        return input;
    }

    void showForm(int label, LinearLayout content, java.util.function.BooleanSupplier apply) {
        canvas.cancelStroke();
        LinearLayout panel = box(true);
        panel.setPadding(dp(12), dp(8), dp(12), dp(12));
        panel.setBackground(CodeLoveModal.background(this, COLOR_PANEL, 16, true));
        CodeLoveDialogHeader header = new CodeLoveDialogHeader(this, getString(label), R.string.cl_cancel,
                WorkspaceIconView.CHECK, R.string.px_apply, false);
        panel.addView(header);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        panel.addView(scroll, new LayoutParams(-1, -2, 1));
        Dialog dialog = CodeLoveModal.show(this, panel);
        header.close.setOnClickListener(v -> dialog.dismiss());
        header.primary.setOnClickListener(v -> {
            if (apply.getAsBoolean()) { dialog.dismiss(); update(); }
        });
    }

    private void resizeDialog() {
        LinearLayout content = box(true);
        content.addView(text(getString(R.string.px_width), 14, false), -1, dp(28));
        EditText w = field(content, String.valueOf(doc.width()), InputType.TYPE_CLASS_NUMBER, 4);
        content.addView(text(getString(R.string.px_height), 14, false), -1, dp(28));
        EditText h = field(content, String.valueOf(doc.height()), InputType.TYPE_CLASS_NUMBER, 4);
        showForm(R.string.px_image, content, () -> {
            try {
                int x = Integer.parseInt(w.getText().toString()), y = Integer.parseInt(h.getText().toString());
                if (PixelDocument.validSize(x, y)) {
                    doc.resize(x, y);
                    canvas.refresh();
                    return true;
                }
            } catch (NumberFormatException ignored) {}
            CodeLoveNotice.error(this, R.string.px_limits);
            return false;
        });
    }

    void colorDialog(int initial, java.util.function.IntPredicate apply) {
        LinearLayout content = box(true);
        EditText input = field(content, format(initial), InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 9);
        PixelColorControls controls = new PixelColorControls(this, content, input, initial);
        showForm(R.string.px_color, content, () -> {
            if (input.getError() != null) return false;
            return apply.test(controls.color());
        });
    }

    private void saveImage() {
        if (busy || !doc.dirty()) return;
        busy = true;
        canvas.setEnabled(false);
        update();
        new Thread(() -> {
            int error = 0;
            try { file.save(); }
            catch (PixelFile.Changed conflict) { error = R.string.px_changed; }
            catch (IOException | RuntimeException failure) { error = R.string.cl_save_failure; }
            int result = error;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                canvas.setEnabled(true);
                if (result == 0) {
                    doc.markSaved();
                    CodeLoveNotice.success(this, R.string.px_saved);
                } else CodeLoveNotice.error(this, result);
                update();
            });
        }, "CodeLove-PixelSave").start();
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        return busy || super.dispatchTouchEvent(event);
    }

    @Override public void onBackPressed() {
        if (busy) return;
        if (canvas != null) canvas.cancelStroke();
        if (doc == null || !doc.dirty()) { finish(); return; }
        CodeLoveModal.confirm(this, file.output.getName(), getString(R.string.px_discard),
                getString(R.string.cl_recovery_discard_draft), this::finish, () -> {});
    }
}
