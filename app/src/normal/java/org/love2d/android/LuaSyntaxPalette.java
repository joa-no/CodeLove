// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

/** Syntax-only editor themes; stable IDs preserve existing preferences. */
enum LuaSyntaxPalette {
    DEFAULT("default", R.string.cl_syntax_default,
            new int[]{0xFFC4A5FF, 0xFFF2A65A, 0xFF7EE0B5, 0xFF6B7189},
            new int[]{0xFF6E47B9, 0xFFA45112, 0xFF16805A, 0xFF66738B}),
    OCEAN("ocean", R.string.cl_syntax_ocean,
            new int[]{0xFF7DD3FC, 0xFFD8B4FE, 0xFF86EFAC, 0xFF93B0C7, 0xFFDCEEFF, 0xFFFFD68A, 0xFF9CC9E5, 0xFF5EEAD4},
            new int[]{0xFF005DA3, 0xFF773CAA, 0xFF006864, 0xFF50637D, 0xFF173A52, 0xFF805000, 0xFF365E7A, 0xFF00645C}),
    SUNSET("sunset", R.string.cl_syntax_sunset,
            new int[]{0xFFFFA3C1, 0xFFFFD477, 0xFFFFBE96, 0xFFC8A8B9, 0xFFFFE5E0, 0xFFF1B5FA, 0xFFE8B0AB, 0xFFFFCE9D},
            new int[]{0xFFA62255, 0xFF795000, 0xFF9D3500, 0xFF705568, 0xFF52303D, 0xFF85368C, 0xFF8A4745, 0xFF8C4000}),
    FOREST("forest", R.string.cl_syntax_forest,
            new int[]{0xFFA0E992, 0xFF86DFFF, 0xFFF0DF91, 0xFFA2BDA8, 0xFFE1F0DC, 0xFFCEEAA1, 0xFFA9D2BB, 0xFF7FE2C2},
            new int[]{0xFF22632A, 0xFF005F86, 0xFF715B00, 0xFF49665A, 0xFF284B35, 0xFF526900, 0xFF37614A, 0xFF006A51}),
    HIGH_CONTRAST("contrast", R.string.cl_syntax_high_contrast,
            new int[]{0xFF8BE9FF, 0xFFFFD080, 0xFFCCF793, 0xFFBFC7D6, 0xFFF8FAFF, 0xFFFFB4E6, 0xFFE0E6F0, 0xFFFFF09A},
            new int[]{0xFF004285, 0xFF743400, 0xFF175500, 0xFF4D5564, 0xFF151922, 0xFF8B145F, 0xFF343B4B, 0xFF785000}),
    DRACULA("dracula", R.string.cl_syntax_dracula,
            new int[]{0xFFFF92D0, 0xFFCDAEFF, 0xFFF5F5A5, 0xFFB0B8D5, 0xFFF8F8F2, 0xFF8DEB9F, 0xFFFFB5E0, 0xFF91EBF2},
            new int[]{0xFF9C246D, 0xFF6844A6, 0xFF6D6200, 0xFF575D80, 0xFF333047, 0xFF23692F, 0xFF8C3670, 0xFF006771});

    final String id;
    final int label;
    private final int[] dark, light;

    LuaSyntaxPalette(String id, int label, int[] dark, int[] light) {
        this.id = id;
        this.label = label;
        this.dark = dark;
        this.light = light;
    }

    static LuaSyntaxPalette fromId(String id) {
        // The old black-background theme is now a high-contrast syntax palette.
        if ("amoled".equals(id)) return HIGH_CONTRAST;
        for (LuaSyntaxPalette palette : values()) {
            if (palette.id.equals(id)) return palette;
        }
        return DEFAULT;
    }

    int color(int token, boolean lightMode, int normalText) {
        int[] colors = lightMode ? light : dark;
        return token >= 0 && token < colors.length ? colors[token] : normalText;
    }
}
