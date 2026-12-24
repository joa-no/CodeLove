// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

/** Stable preference IDs. Color order follows the four LuaSyntax token kinds. */
enum LuaSyntaxPalette {
    DEFAULT("default", R.string.cl_syntax_default,
            new int[]{0xFFC4A5FF, 0xFFF2A65A, 0xFF7EE0B5, 0xFF6B7189},
            new int[]{0xFF6E47B9, 0xFFA45112, 0xFF16805A, 0xFF66738B}),
    OCEAN("ocean", R.string.cl_syntax_ocean,
            new int[]{0xFF70CAFF, 0xFFD3A8FF, 0xFF65E1DE, 0xFF96A9C4},
            new int[]{0xFF005DA3, 0xFF773CAA, 0xFF006864, 0xFF50637D}),
    SUNSET("sunset", R.string.cl_syntax_sunset,
            new int[]{0xFFFF92AE, 0xFFFFD477, 0xFFFFAC80, 0xFFBA9DAE},
            new int[]{0xFFA62255, 0xFF805500, 0xFFA43A0B, 0xFF705568}),
    FOREST("forest", R.string.cl_syntax_forest,
            new int[]{0xFF93DE89, 0xFF70D6FF, 0xFFE5D781, 0xFF98B4A3},
            new int[]{0xFF22632A, 0xFF005F86, 0xFF715B00, 0xFF49665A});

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
        for (LuaSyntaxPalette palette : values()) {
            if (palette.id.equals(id)) return palette;
        }
        return DEFAULT;
    }

    int color(int token, boolean lightMode) {
        return (lightMode ? light : dark)[token];
    }
}
