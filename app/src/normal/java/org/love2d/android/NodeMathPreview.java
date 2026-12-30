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

        Plot(Activity activity) {
            super(activity);
            density = getResources().getDisplayMetrics().density;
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

        // Keep a fixed scale through most of the plot, easing into the available margin.
        private static double fit(double value, double limit) {
            return fit(value, limit, limit * 0.65);
        }

        private static double fit(double value, double limit, double linear) {
            if (!Double.isFinite(value)) return Math.copySign(limit, value);
            if (Math.abs(value) <= linear) return value;
            double margin = limit - linear;
            double excess = Math.abs(value) - linear;
            return Math.copySign(linear + margin * (excess / (margin + excess)), value);
        }

        private void distance(Canvas c, float w, float h) {
            double[] a = sample.inputs();
            double dx = a[2] - a[0], dy = a[3] - a[1];
            float cx = w / 2, cy = h / 2;
            double length = Math.hypot(dx, dy);
            if (length == 0) {
                dot(c, cx, cy, Workspace.COLOR_FOLDER);
                return;
            }
            double ux = dx / length, uy = dy / length;
            double limit = Math.min((cx - 12) / Math.abs(ux), (cy - 12) / Math.abs(uy));
            double radius = fit(length, limit);
            float x = (float) (ux * radius), y = (float) (uy * radius);
            line(c, cx - x, cy - y, cx + x, cy + y, Workspace.COLOR_FOLDER, 2);
            if (radius < 6) {
                // Keep both colors visible when the endpoints nearly overlap.
                pen.setColor(Workspace.COLOR_TEXT);
                c.drawCircle(cx - x, cy - y, 4, pen);
                pen.setColor(Workspace.COLOR_FOLDER);
                c.drawCircle(cx + x, cy + y, 4, pen);
                return;
            }
            dot(c, cx - x, cy - y, Workspace.COLOR_TEXT);
            dot(c, cx + x, cy + y, Workspace.COLOR_FOLDER);
        }

        private void range(Canvas c, float w, float h) {
            double[] a = sample.inputs();
            float cx = w / 2, y = h / 2, radius = cx - 12;
            if (a[0] == a[1]) {
                dot(c, cx, y, Workspace.COLOR_FOLDER);
                return;
            }
            double low = Math.min(a[0], a[1]), high = Math.max(a[0], a[1]);
            double progress = sample.kind() == NodeGraph.Kind.MATH_LERP
                    ? (a[0] < a[1] ? a[2] : 1 - a[2])
                    : NodeGraph.MathSample.fraction(sample.result(), low, high);
            // Scale the interval like distance, reserving space beyond both endpoints.
            float span = (float) fit(high - low, radius * 0.8);
            double offset = (2.0 * span) * (progress - 0.5);
            float x = cx + (float) fit(offset, radius, span);
            float start = sample.kind() == NodeGraph.Kind.MATH_LERP && a[0] > a[1] ? cx + span : cx - span;
            line(c, cx - span, y, cx + span, y, Workspace.COLOR_MUTED, 2);
            line(c, start, y, x, y, Workspace.COLOR_FOLDER, 2);
            line(c, cx - span, y - 6, cx - span, y + 6, Workspace.COLOR_TEXT, 1.5f);
            line(c, cx + span, y - 6, cx + span, y + 6, Workspace.COLOR_TEXT, 1.5f);
            dot(c, x, y, Workspace.COLOR_FOLDER);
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
            if (sine) line(c, cx, cy - r, cx, cy + r, Workspace.COLOR_MUTED, 1);
            if (cosine) line(c, cx - r, cy, cx + r, cy, Workspace.COLOR_MUTED, 1);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(1);
            pen.setColor(Workspace.COLOR_BORDER);
            c.drawCircle(cx, cy, r, pen);
            if (aim && sample.inputs()[0] == sample.inputs()[2] && sample.inputs()[1] == sample.inputs()[3]) {
                dot(c, cx, cy, Workspace.COLOR_FOLDER);
                return;
            }
            line(c, cx, cy, x, y, sine || cosine ? Workspace.COLOR_MUTED : Workspace.COLOR_FOLDER, 2);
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
