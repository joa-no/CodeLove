// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Straight ARGB pixels. One gesture is one undo step, including a drag across many cells. */
final class PixelDocument {
    static final int LIMIT = 1024;
    private static final int HISTORY_PIXELS = 3 * LIMIT * LIMIT;
    private static final int HISTORY_STEPS = 48;

    private static final class Frame {
        final int w, h;
        final int[] data;
        Frame(int w, int h, int[] data) {
            if (!validSize(w, h) || data.length != w * h) throw new IllegalArgumentException();
            this.w = w;
            this.h = h;
            this.data = data;
        }
    }

    private Frame current, before, saved;
    private final ArrayDeque<Frame> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

    PixelDocument(int width, int height, int[] pixels, boolean existing) {
        current = new Frame(width, height, pixels);
        if (existing) saved = current;
    }

    static boolean validSize(int w, int h) {
        return w > 0 && h > 0 && w <= LIMIT && h <= LIMIT;
    }

    int width() { return current.w; }
    int height() { return current.h; }
    int[] pixels() { return current.data; }
    boolean dirty() { return current != saved; }
    void markSaved() { saved = current; }
    boolean canUndo() { return !undo.isEmpty(); }
    boolean canRedo() { return !redo.isEmpty(); }
    boolean inside(int x, int y) { return x >= 0 && y >= 0 && x < width() && y < height(); }

    void begin() {
        if (before != null) return;
        before = current;
        current = new Frame(width(), height(), pixels().clone());
    }

    boolean finish(boolean cancel) {
        if (before == null) return false;
        if (cancel || (before.w == width() && before.h == height()
                && Arrays.equals(before.data, pixels()))) {
            current = before;
        } else {
            redo.clear();
            undo.addLast(before);
            int total = 0;
            for (Frame f : undo) total += f.data.length;
            while (undo.size() > HISTORY_STEPS || total > HISTORY_PIXELS)
                total -= undo.removeFirst().data.length;
        }
        boolean changed = current != before;
        before = null;
        return changed;
    }

    void undo() {
        if (!canUndo()) return;
        redo.addLast(current);
        current = undo.removeLast();
    }

    void redo() {
        if (!canRedo()) return;
        undo.addLast(current);
        current = redo.removeLast();
    }

    // Scale only alpha. The palette color and its RGB channels stay unchanged.
    static int pencilColor(int color, int opacity) {
        int alpha = ((color >>> 24) * opacity + 50) / 100;
        return (alpha << 24) | (color & 0x00ffffff);
    }

    void line(int x, int y, int endX, int endY, int size, int color) {
        if (!inside(x, y) || !inside(endX, endY) || size < 1) return;
        int dx = Math.abs(endX - x), dy = -Math.abs(endY - y);
        int sx = x < endX ? 1 : -1, sy = y < endY ? 1 : -1;
        int error = dx + dy;
        while (true) {
            int left = x - size / 2, top = y - size / 2;
            for (int row = Math.max(0, top); row < Math.min(height(), top + size); row++) {
                int base = row * width();
                Arrays.fill(pixels(), base + Math.max(0, left), base + Math.min(width(), left + size), color);
            }
            if (x == endX && y == endY) return;
            int twice = 2 * error;
            if (twice >= dy) { error += dy; x += sx; }
            if (twice <= dx) { error += dx; y += sy; }
        }
    }

    void fill(int x, int y, int color) {
        if (!inside(x, y)) return;
        int start = y * width() + x;
        int[] data = pixels();
        int old = data[start];
        if (old == color) return;
        int[] queue = new int[data.length];
        int tail = 0;
        queue[tail++] = start;
        data[start] = color;
        int[] offsets = {-1, 1, -width(), width()};
        for (int head = 0; head < tail; head++) {
            int p = queue[head];
            for (int i = 0; i < offsets.length; i++) {
                if ((i == 0 && p % width() == 0) || (i == 1 && p % width() == width() - 1)) continue;
                int q = p + offsets[i];
                if (q < 0 || q >= data.length || data[q] != old) continue;
                data[q] = color;
                queue[tail++] = q;
            }
        }
    }

    void resize(int w, int h) {
        if (!validSize(w, h) || (w == width() && h == height())) return;
        int[] result = new int[w * h];
        // Keep the top-left origin. New pixels remain transparent.
        int columns = Math.min(width(), w);
        int rows = Math.min(height(), h);
        for (int y = 0; y < rows; y++)
            System.arraycopy(pixels(), y * width(), result, y * w, columns);
        before = current;
        current = new Frame(w, h, result);
        finish(false);
    }
}
