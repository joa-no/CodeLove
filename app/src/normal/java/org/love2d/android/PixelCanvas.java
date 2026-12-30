// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

final class PixelCanvas extends View {
    enum Tool { PENCIL, ERASER, FILL, PICK }
    Tool tool = Tool.PENCIL;
    int color = android.graphics.Color.BLACK, size = 1, opacity = 100;
    boolean grid = true;
    private final PixelEditorActivity host;
    private final PixelDocument doc;
    private final Paint checker = new Paint(), lines = new Paint(), sprite = new Paint();
    private final RectF area = new RectF();
    private final BitmapShader checkerShader;
    private final Matrix checkerTransform = new Matrix();
    private Bitmap bitmap;
    private float scale, left, top, focusX, focusY, span;
    private int lastX, lastY;
    private boolean navigating, drawing, customView;

    PixelCanvas(PixelEditorActivity host, PixelDocument doc) {
        super(host);
        this.host = host;
        this.doc = doc;
        // One checker square per image pixel, independent of device density.
        Bitmap pattern = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
        pattern.eraseColor(Workspace.isLightTheme() ? 0xffefefef : 0xff343844);
        int shade = Workspace.isLightTheme() ? 0xffd6d6d6 : 0xff444956;
        pattern.setPixel(0, 0, shade);
        pattern.setPixel(1, 1, shade);
        checkerShader = new BitmapShader(pattern, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        checker.setShader(checkerShader);
        checker.setFilterBitmap(false);
        lines.setColor(Workspace.isLightTheme() ? 0x44000000 : 0x44ffffff);
        sprite.setFilterBitmap(false);
        refresh();
    }

    int[] snapshot() { return doc.pixels().clone(); }

    void refresh() {
        boolean resize = bitmap == null || bitmap.getWidth() != doc.width() || bitmap.getHeight() != doc.height();
        if (resize) bitmap = Bitmap.createBitmap(doc.width(), doc.height(), Bitmap.Config.ARGB_8888);
        bitmap.setPixels(doc.pixels(), 0, doc.width(), 0, 0, doc.width(), doc.height());
        if (resize && getWidth() > 0) fit();
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        if (w <= 0 || h <= 0) return;
        if (!customView || oldW <= 0 || oldH <= 0) {
            fit();
            return;
        }
        // Keep the same sprite pixel under the center when the device rotates.
        float centerX = (oldW / 2f - left) / scale;
        float centerY = (oldH / 2f - top) / scale;
        scale = boundedScale(scale);
        left = w / 2f - centerX * scale;
        top = h / 2f - centerY * scale;
        constrainPan();
        reportZoom();
    }

    private float fitScale() {
        return Math.min(getWidth() / (float) doc.width(), getHeight() / (float) doc.height()) * .96f;
    }

    void fit() {
        customView = false;
        scale = fitScale();
        left = (getWidth() - doc.width() * scale) / 2;
        top = (getHeight() - doc.height() * scale) / 2;
        reportZoom();
        invalidate();
    }

    void reportZoom() {
        host.zoom.setText(Math.max(1, Math.round(scale * 100)) + "%");
    }

    @Override protected void onDraw(Canvas canvas) {
        if (scale <= 0) return;
        area.set(left, top, left + doc.width() * scale, top + doc.height() * scale);
        canvas.save();
        canvas.clipRect(area);
        // The checker, sprite and grid share the same image-space origin and scale.
        checkerTransform.setScale(scale, scale);
        checkerTransform.postTranslate(left, top);
        checkerShader.setLocalMatrix(checkerTransform);
        canvas.drawRect(area, checker);
        canvas.drawBitmap(bitmap, null, area, sprite);
        if (grid && scale >= host.dp(5)) {
            int firstX = Math.max(1, (int) (-left / scale));
            int firstY = Math.max(1, (int) (-top / scale));
            for (int i = firstX; i < doc.width() && left + i * scale < getWidth(); i++)
                canvas.drawLine(left + i * scale, top, left + i * scale, area.bottom, lines);
            for (int i = firstY; i < doc.height() && top + i * scale < getHeight(); i++)
                canvas.drawLine(left, top + i * scale, area.right, top + i * scale, lines);
        }
        canvas.restore();
    }

    private void point(float px, float py) {
        int x = (int) Math.floor((px - left) / scale), y = (int) Math.floor((py - top) / scale);
        if (!doc.inside(x, y)) { lastX = -1; return; }
        if (lastX < 0) { lastX = x; lastY = y; }
        int ink = tool == Tool.ERASER ? 0 : PixelDocument.pencilColor(color, opacity);
        if (tool == Tool.PENCIL && (ink >>> 24) == 0) return;
        doc.line(lastX, lastY, x, y, size, ink);
        lastX = x;
        lastY = y;
    }

    private float boundedScale(float value) {
        float fit = fitScale();
        return Math.max(fit / 2, Math.min(Math.max(host.dp(96), fit * 4), value));
    }

    private void constrainPan() {
        float w = doc.width() * scale, h = doc.height() * scale;
        float marginX = Math.min(host.dp(32), Math.min(w, getWidth()) / 2);
        float marginY = Math.min(host.dp(32), Math.min(h, getHeight()) / 2);
        left = Math.max(marginX - w, Math.min(getWidth() - marginX, left));
        top = Math.max(marginY - h, Math.min(getHeight() - marginY, top));
    }

    private void navigate(MotionEvent e, boolean start) {
        float x = (e.getX(0) + e.getX(1)) / 2, y = (e.getY(0) + e.getY(1)) / 2;
        float distance = Math.max(1f, (float) Math.hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0)));
        if (!start) {
            customView = true;
            float next = boundedScale(scale * distance / span);
            left = x - (focusX - left) * next / scale;
            top = y - (focusY - top) * next / scale;
            scale = next;
            constrainPan();
            reportZoom();
            invalidate();
        }
        focusX = x;
        focusY = y;
        span = distance;
    }

    void cancelStroke() {
        if (drawing) { doc.finish(true); refresh(); }
        drawing = false;
        navigating = false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!isEnabled() || scale <= 0) return false;
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            navigating = false;
            drawing = true;
            lastX = -1;
            if (tool == Tool.PENCIL || tool == Tool.ERASER) {
                doc.begin();
                point(e.getX(), e.getY());
                refresh();
            }
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
            cancelStroke();
            navigating = true;
            navigate(e, true);
        } else if (action == MotionEvent.ACTION_CANCEL) {
            cancelStroke();
        } else if (navigating) {
            if (action == MotionEvent.ACTION_MOVE && e.getPointerCount() == 2) navigate(e, false);
            if (action == MotionEvent.ACTION_UP) navigating = false;
        } else if (drawing && (action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_UP)) {
            if (tool == Tool.PENCIL || tool == Tool.ERASER) {
                for (int i = 0; i < e.getHistorySize(); i++)
                    point(e.getHistoricalX(i), e.getHistoricalY(i));
                point(e.getX(), e.getY());
                refresh();
            } else if (action == MotionEvent.ACTION_UP) {
                int x = (int) Math.floor((e.getX() - left) / scale);
                int y = (int) Math.floor((e.getY() - top) / scale);
                if (doc.inside(x, y)) {
                    if (tool == Tool.FILL) {
                        doc.begin();
                        doc.fill(x, y, color);
                        refresh();
                    } else {
                        color = doc.pixels()[y * doc.width() + x];
                        host.rememberColor();
                        tool = Tool.PENCIL;
                    }
                }
            }
            if (action == MotionEvent.ACTION_UP) {
                if (doc.finish(false) && tool != Tool.ERASER) host.rememberColor();
                drawing = false;
                host.update();
            }
        }
        return true;
    }
}
