// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** A read-only diagram of the current parameter draft. No Lua is executed. */
final class NodeMathPreview extends LinearLayout {
    private final TextView result;
    private final Plot plot;
    private final Locale locale;

    NodeMathPreview(Activity activity, NodeEditorPresentation ui) {
        super(activity);
        locale = activity.getResources().getConfiguration().getLocales().get(0);
        setOrientation(VERTICAL);
        setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        setBackground(ui.surface(Workspace.COLOR_FIELD, 8));
        plot = new Plot(activity);
        addView(plot, new LayoutParams(-1, ui.dp(128)));
        result = ui.catalogText("", 15, Workspace.COLOR_FOLDER);
        result.setGravity(Gravity.CENTER);
        result.setPadding(0, ui.dp(6), 0, 0);
        addView(result, new LayoutParams(-1, -2));
    }

    void update(NodeGraph.Node node, NodeGraph.MathSample sample) {
        plot.sample = sample;
        if (sample != null && (node.kind == NodeGraph.Kind.MATH_LERP || node.kind == NodeGraph.Kind.MATH_CLAMP)) {
            double a = sample.inputs()[0], b = sample.inputs()[1];
            boolean swap = node.kind == NodeGraph.Kind.MATH_CLAMP && a > b;
            plot.startLabel = NodeGraph.MathSample.format(swap ? b : a, locale);
            plot.endLabel = NodeGraph.MathSample.format(swap ? a : b, locale);
            plot.inputLabel = NodeGraph.MathSample.format(sample.inputs()[2], locale);
        }
        plot.invalidate();
        result.setTextColor(sample == null ? Workspace.COLOR_MUTED : Workspace.COLOR_FOLDER);
        if (sample != null) {
            result.setText(getResources().getString(R.string.cl_node_math_result) + ": " + sample.label(locale));
            return;
        }
        boolean dynamic = false;
        for (int i = 0; i < node.kind.inputCount(); i++) {
            NodeGraph.Node source = node.dataSource(i);
            if (source != null && source.kind != NodeGraph.Kind.NUMBER) dynamic = true;
        }
        result.setText(dynamic ? R.string.cl_node_math_dynamic : R.string.cl_node_graphic_unavailable);
    }

    private static final class Plot extends View {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private NodeGraph.MathSample sample;
        private String startLabel, endLabel, inputLabel;

        Plot(Activity activity) {
            super(activity);
            density = getResources().getDisplayMetrics().density;
            pen.setTextAlign(Paint.Align.CENTER);
            pen.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth() / density, h = getHeight() / density;
            if (w < 64 || h < 64) return;
            c.save();
            c.scale(density, density);
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(Workspace.COLOR_OUTER);
            c.drawRoundRect(0, 0, w, h, 6, 6, pen);
            pen.setColor(Workspace.COLOR_BORDER);
            for (float x = w / 2 % 14 + 7; x < w - 5; x += 14)
                for (float y = 8; y < h - 5; y += 14) c.drawCircle(x, y, 0.9f, pen);
            if (sample != null) {
                switch (sample.kind()) {
                    case MATH_DISTANCE: distance(c, w, h); break;
                    case MATH_CLAMP: case MATH_LERP: range(c, w, h); break;
                    default: rotation(c, w, h);
                }
            }
            c.restore();
        }

        private void line(Canvas c, float x, float y, float u, float v, int color, float width) {
            pen.setColor(color);
            pen.setStrokeWidth(width);
            c.drawLine(x, y, u, v, pen);
        }

        private void dot(Canvas c, float x, float y, int color) {
            pen.setStyle(Paint.Style.FILL);
            pen.setColor(Workspace.COLOR_OUTER);
            c.drawCircle(x, y, 6, pen);
            pen.setColor(color);
            c.drawCircle(x, y, 4, pen);
        }

        private void text(Canvas c, String label, float x, float y, int color) {
            pen.setColor(color);
            pen.setStyle(Paint.Style.FILL);
            pen.setTextSize(11);
            c.drawText(label, x, y + 4, pen);
        }

        private float labelX(String label, float x, float width) {
            pen.setTextSize(11);
            float margin = Math.min(width / 2, pen.measureText(label) / 2 + 4);
            return Math.max(margin, Math.min(width - margin, x));
        }

        private void distance(Canvas c, float w, float h) {
            double[] a = sample.inputs();
            double length = sample.result();
            if (length == 0) {
                dot(c, w / 2, h / 2, Workspace.COLOR_FOLDER);
                text(c, "1 = 2", w / 2, h / 2 - 17, Workspace.COLOR_TEXT);
                return;
            }
            double dx = (a[2] - a[0]) / length, dy = (a[3] - a[1]) / length;
            double scale = Math.min((w - 48) / Math.abs(dx), (h - 48) / Math.abs(dy));
            float x = (float) ((w - dx * scale) / 2), y = (float) ((h - dy * scale) / 2);
            line(c, x, y, w - x, y, Workspace.COLOR_BORDER, 1);
            line(c, w - x, y, w - x, h - y, Workspace.COLOR_BORDER, 1);
            line(c, x, y, w - x, h - y, Workspace.COLOR_FOLDER, 2);
            dot(c, x, y, Workspace.COLOR_TEXT);
            dot(c, w - x, h - y, Workspace.COLOR_FOLDER);
            text(c, "1", x, y + (dy < 0 ? 14 : -14), Workspace.COLOR_TEXT);
            text(c, "2", w - x, h - y + (dy < 0 ? -14 : 14), Workspace.COLOR_FOLDER);
        }

        private void range(Canvas c, float w, float h) {
            double[] a = sample.inputs();
            boolean clamp = sample.kind() == NodeGraph.Kind.MATH_CLAMP;
            double start = clamp ? Math.min(a[0], a[1]) : a[0];
            double end = clamp ? Math.max(a[0], a[1]) : a[1];
            double marker = clamp ? a[2] : sample.result();
            double low = Math.min(marker, Math.min(start, end));
            double high = Math.max(marker, Math.max(start, end));
            float y = h / 2, span = w - 40;
            float left = 20 + span * (float) NodeGraph.MathSample.fraction(start, low, high);
            float right = 20 + span * (float) NodeGraph.MathSample.fraction(end, low, high);
            float input = 20 + span * (float) NodeGraph.MathSample.fraction(marker, low, high);
            float output = 20 + span * (float) NodeGraph.MathSample.fraction(sample.result(), low, high);
            line(c, 20, y, w - 20, y, Workspace.COLOR_BORDER, 3);
            line(c, left, y, right, y, Workspace.COLOR_MUTED, 3);
            line(c, left, y, output, y, Workspace.COLOR_FOLDER, 3);
            line(c, left, y - 7, left, y + 7, Workspace.COLOR_TEXT, 1.5f);
            line(c, right, y - 7, right, y + 7, Workspace.COLOR_TEXT, 1.5f);
            float ax = labelX(startLabel, left, w), bx = labelX(endLabel, right, w);
            float space = (pen.measureText(startLabel) + pen.measureText(endLabel)) / 2 + 6;
            text(c, startLabel, ax, y + 20, Workspace.COLOR_TEXT);
            if (start != end) text(c, endLabel, bx, y + (Math.abs(ax - bx) < space ? 36 : 20), Workspace.COLOR_TEXT);
            if (clamp && marker != sample.result()) {
                line(c, input, y - 20, input, y, Workspace.COLOR_MUTED, 1);
                line(c, input, y - 20, output, y - 20, Workspace.COLOR_MUTED, 1);
                line(c, output, y - 20, output, y, Workspace.COLOR_FOLDER, 1);
                dot(c, input, y - 20, Workspace.COLOR_TEXT);
                text(c, inputLabel, labelX(inputLabel, input, w), y - 36, Workspace.COLOR_TEXT);
            }
            dot(c, output, y, Workspace.COLOR_FOLDER);
        }

        private void rotation(Canvas c, float w, float h) {
            NodeGraph.Kind kind = sample.kind();
            boolean aim = kind == NodeGraph.Kind.MATH_ANGLE;
            boolean sine = kind == NodeGraph.Kind.MATH_SIN;
            boolean cosine = kind == NodeGraph.Kind.MATH_COS;
            // Screen coordinates point down. The unit circle has positive Y above the origin.
            double angle = aim ? Math.toRadians(sample.result())
                    : -(kind == NodeGraph.Kind.MATH_RAD ? sample.result() : sample.inputs()[0]);
            float cx = w / 2, cy = h / 2, r = Math.min(cx, cy) - 15;
            float dx = (float) Math.cos(angle), dy = (float) Math.sin(angle);
            float x = cx + r * dx, y = cy + r * dy;
            line(c, cx - r - 7, cy, cx + r + 7, cy, Workspace.COLOR_MUTED, 1);
            line(c, cx, cy - r - 7, cx, cy + r + 7, Workspace.COLOR_MUTED, 1);
            pen.setStyle(Paint.Style.STROKE);
            pen.setColor(Workspace.COLOR_BORDER);
            c.drawCircle(cx, cy, r, pen);
            if (aim && sample.inputs()[0] == sample.inputs()[2] && sample.inputs()[1] == sample.inputs()[3]) {
                dot(c, cx, cy, Workspace.COLOR_FOLDER);
                return;
            }
            float arc = r * 0.42f;
            pen.setColor(Workspace.COLOR_FOLDER);
            pen.setStrokeWidth(2);
            float sweep = aim ? (float) sample.result() : (float) Math.toDegrees(angle % (2 * Math.PI));
            c.drawArc(cx - arc, cy - arc, cx + arc, cy + arc, 0, sweep, false, pen);
            line(c, cx, cy, x, y, sine || cosine ? Workspace.COLOR_TEXT : Workspace.COLOR_FOLDER, 2);
            if (sine || cosine) {
                float px = sine ? cx : x, py = sine ? y : cy;
                line(c, x, y, px, py, Workspace.COLOR_MUTED, 1);
                line(c, cx, cy, px, py, Workspace.COLOR_FOLDER, 3);
                dot(c, x, y, Workspace.COLOR_TEXT);
                dot(c, px, py, Workspace.COLOR_FOLDER);
            } else {
                for (int sign = -1; sign <= 1; sign += 2)
                    line(c, x, y, x - 9 * dx + sign * 5 * dy, y - 9 * dy - sign * 5 * dx, Workspace.COLOR_FOLDER, 2);
                dot(c, cx, cy, Workspace.COLOR_TEXT);
            }
        }
    }
}
