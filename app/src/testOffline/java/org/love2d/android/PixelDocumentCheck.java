// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.util.Arrays;

public final class PixelDocumentCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    public static void main(String[] args) {
        PixelDocument d = new PixelDocument(5, 5, new int[25], false);
        check(d.dirty() && !d.canUndo());
        d.markSaved();
        d.begin();
        d.line(0, 0, 4, 4, 1, 1);
        d.finish(true);
        check(!d.dirty() && !d.canUndo());
        d.begin();
        d.line(4, 4, 0, 0, 1, 1);
        d.finish(false);
        for (int i = 0; i < 25; i++) check(d.pixels()[i] == (i % 6 == 0 ? 1 : 0));
        d.begin();
        d.fill(1, 0, 2);
        d.finish(false);
        check(d.pixels()[4] == 2 && d.pixels()[5] == 0 && d.pixels()[6] == 1);
        d.undo();
        d.undo();
        check(!d.dirty() && d.canRedo());
        d.redo();
        d.markSaved();
        d.begin();
        d.line(0, 0, 0, 0, 3, 0);
        d.finish(false);
        check(d.pixels()[0] == 0 && d.pixels()[6] == 0 && d.pixels()[12] == 1 && !d.canRedo());
        d.undo();
        check(!d.dirty());
        d.begin();
        d.fill(0, 0, 1);
        d.finish(false);
        check(!d.dirty() && d.canRedo());
        d.resize(10, 10);
        check(d.width() == 10 && d.pixels()[11] == 1 && d.pixels()[12] == 0);
        d.undo();
        check(d.height() == 5 && !d.dirty());
        d.redo();
        check(d.width() == 10 && d.dirty());
        d.resize(1, 1024);
        d.begin();
        d.fill(0, 0, 77);
        d.finish(false);
        check(d.pixels()[0] == 77);
        check(!PixelDocument.validSize(0, 1) && !PixelDocument.validSize(1025, 2));
        d = new PixelDocument(1024, 1024, new int[1024 * 1024], true);
        for (int i = 1; i <= 6; i++) {
            d.begin();
            d.fill(0, 0, i);
            d.finish(false);
        }
        check(Arrays.stream(d.pixels()).allMatch(p -> p == 6));
        for (int i = 0; i < 3; i++) d.undo();
        check(!d.canUndo() && d.pixels()[0] == 3);
        System.out.println("Pixel document checks passed");
    }
}
