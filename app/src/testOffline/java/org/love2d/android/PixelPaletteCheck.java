// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class PixelPaletteCheck {
    private static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }

    public static void main(String[] args) {
        List<Integer> colors = Arrays.asList(0x80123456, 0xffddbbcc, 0x00000000, 0xffffffff);
        check(PixelPalette.decode(PixelPalette.encode(colors)).equals(colors));
        check(PixelPalette.encode(colors).equals("#80123456\n#DDBBCC\n#00000000\n#FFFFFF\n"));
        check(PixelPalette.decode("\ufeff#ff0000\r\nFF0000\n\n").equals(Arrays.asList(0xffff0000)));
        check(PixelPalette.DEFAULT.size() == 10);
        check(PixelPalette.decode(PixelPalette.encode(PixelPalette.DEFAULT)).equals(PixelPalette.DEFAULT));
        List<Integer> recent = new ArrayList<>();
        for (int i = 0; i < 25; i++) check(PixelPalette.remember(recent, i));
        check(recent.size() == 20 && !recent.contains(4));
        check(!PixelPalette.remember(recent, 24));
        check(PixelPalette.remember(recent, 6) && recent.get(0) == 6 && recent.size() == 20);
        check(PixelPalette.decode(PixelPalette.encode(recent)).equals(recent));
        check(PixelPalette.extract(new int[]{0, 0x00ffffff}).isEmpty());
        check(PixelPalette.extract(new int[]{0x80123456, 0xff123456, 0x80123456, 0x00123456})
                .equals(Arrays.asList(0x80123456, 0xff123456)));
        int[] large = new int[1024 * 1024];
        for (int i = 0; i < large.length; i++) large[i] = 0xff000000 | i;
        large[1] = large[0];
        List<Integer> extracted = PixelPalette.extract(large);
        check(extracted.size() == 256 && extracted.get(0) == 0xff000000);
        for (String invalid : new String[]{"000000\n#12", "12345Z", "#0000000", "##123456",
                PixelPalette.encode(extracted) + "#70B1BE\n"}) {
            try {
                PixelPalette.decode(invalid);
                throw new AssertionError("Invalid palette accepted");
            } catch (IllegalArgumentException expected) {}
        }
        System.out.println("Pixel palette checks passed");
    }
}
