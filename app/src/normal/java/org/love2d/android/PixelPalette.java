// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;

/** Ordered, unique ARGB colors. Saved palettes use the same alpha-first notation as the editor. */
final class PixelPalette {
    static final int LIMIT = 256;
    static final int RECENT_LIMIT = 20;
    static final List<Integer> DEFAULT = Collections.unmodifiableList(Arrays.asList(
            0xff000000, 0xffffffff, 0xff808080, 0xffff0000, 0xffff8000,
            0xffffff00, 0xff00ff00, 0xff00ffff, 0xff0000ff, 0xffff00ff));

    private PixelPalette() {}

    static String format(int color) {
        return (color >>> 24) == 255 ? String.format(Locale.ROOT, "#%06X", color & 0xffffff)
                : String.format(Locale.ROOT, "#%08X", color);
    }

    static String encode(List<Integer> colors) {
        StringBuilder out = new StringBuilder();
        for (int color : colors) out.append(format(color)).append('\n');
        return out.toString();
    }

    static List<Integer> decode(String text) {
        List<Integer> colors = new ArrayList<>();
        if (text.startsWith("\ufeff")) text = text.substring(1);
        for (String line : text.split("[\\r\\n]+")) {
            String digits = line.trim();
            if (digits.isEmpty()) continue;
            if (digits.startsWith("#")) digits = digits.substring(1);
            if (!digits.matches("[a-fA-F0-9]{6}([a-fA-F0-9]{2})?"))
                throw new IllegalArgumentException("Invalid palette color");
            int color = (int) Long.parseLong(digits, 16);
            if (digits.length() == 6) color |= 0xff000000;
            if (!colors.contains(color)) colors.add(color);
            if (colors.size() > LIMIT) throw new IllegalArgumentException("Palette too large");
        }
        return colors;
    }

    static boolean remember(List<Integer> recent, int color) {
        if (!recent.isEmpty() && recent.get(0) == color) return false;
        recent.remove(Integer.valueOf(color));
        recent.add(0, color);
        if (recent.size() > RECENT_LIMIT) recent.remove(recent.size() - 1);
        return true;
    }

    /** Sort an owned snapshot, then rank visible runs by frequency with bounded extra storage. */
    static List<Integer> extract(int[] snapshot) {
        Arrays.sort(snapshot);
        PriorityQueue<Long> top = new PriorityQueue<>();
        for (int i = 0; i < snapshot.length;) {
            int start = i, color = snapshot[i++];
            while (i < snapshot.length && snapshot[i] == color) i++;
            if ((color >>> 24) == 0) continue;
            long rank = ((long) (i - start) << 32) | (color & 0xffffffffL);
            if (top.size() == LIMIT && rank <= top.peek()) continue;
            if (top.size() == LIMIT) top.remove();
            top.add(rank);
        }
        List<Integer> result = new ArrayList<>();
        while (!top.isEmpty()) result.add(top.remove().intValue());
        Collections.reverse(result);
        return result;
    }
}
