// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.util.Arrays;

public final class PixelDocumentCheck {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    private static void checkPencilOpacity() {
        check(PixelDocument.pencilColor(0xff112233, 0) == 0x00112233);
        check(PixelDocument.pencilColor(0xff112233, 50) == 0x80112233);
        check(PixelDocument.pencilColor(0x80112233, 50) == 0x40112233);
        check(PixelDocument.pencilColor(0x80112233, 100) == 0x80112233);
        PixelDocument d = new PixelDocument(2, 1, new int[2], true);
        d.begin();
        int ink = PixelDocument.pencilColor(0xff112233, 50);
        d.line(0, 0, 1, 0, 1, ink);
        d.line(1, 0, 0, 0, 1, ink);
        check(d.finish(false) && d.pixels()[0] == ink && d.pixels()[1] == ink);
        d.undo();
        check(!d.dirty() && d.pixels()[1] == 0);
        d.redo();
        check(d.pixels()[1] == ink);
    }

    private static void checkCanvasResize() {
        int[] original = new int[32 * 32];
        for (int i = 0; i < original.length; i++) original[i] = 0x80100000 + i;
        PixelDocument sprite = new PixelDocument(32, 32, original.clone(), true);
        sprite.resize(64, 32);
        check(sprite.width() == 64 && sprite.height() == 32 && sprite.dirty());
        for (int y = 0; y < 32; y++)
            for (int x = 0; x < 64; x++)
                check(sprite.pixels()[64 * y + x] == (x < 32 ? original[32 * y + x] : 0));
        sprite.resize(64, 32);
        sprite.undo();
        check(!sprite.dirty() && !sprite.canUndo() && Arrays.equals(sprite.pixels(), original));
        sprite.redo();
        check(sprite.width() == 64 && sprite.pixels()[63] == 0);
        sprite.resize(2, 3);
        check(Arrays.equals(sprite.pixels(), new int[] {
                original[0], original[1], original[32], original[33], original[64], original[65]}));
        sprite.resize(1, 4);
        check(Arrays.equals(sprite.pixels(), new int[] {original[0], original[32], original[64], 0}));
        sprite.undo();
        sprite.undo();
        check(sprite.width() == 64 && sprite.pixels()[31 * 64 + 31] == original[1023]);
    }

    public static void main(String[] args) {
        checkPencilOpacity();
        checkCanvasResize();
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
