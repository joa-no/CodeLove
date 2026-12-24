// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

/** Independent editor themes; stable IDs preserve existing syntax preferences. */
enum LuaSyntaxPalette {
    DEFAULT("default", R.string.cl_syntax_default,
            new int[]{0xFFC4A5FF, 0xFFF2A65A, 0xFF7EE0B5, 0xFF6B7189},
            new int[]{0xFF6E47B9, 0xFFA45112, 0xFF16805A, 0xFF66738B},
            null, null),
    OCEAN("ocean", R.string.cl_syntax_ocean,
            new int[]{0xFF7DD3FC, 0xFFD8B4FE, 0xFF86EFAC, 0xFF93B0C7, 0xFFDCEEFF, 0xFFFFD68A, 0xFF9CC9E5, 0xFF5EEAD4},
            new int[]{0xFF005DA3, 0xFF773CAA, 0xFF006864, 0xFF50637D, 0xFF173A52, 0xFF805000, 0xFF365E7A, 0xFF00645C},
            new Surface(0xFF102537, 0xFFDCEEFF, 0xFF93B0C7, 0xFF173448, 0xFF7DD3FC, 0xFF214253, 0xFF183246, 0xFF35566D),
            new Surface(0xFFEAF5FC, 0xFF173A52, 0xFF50637D, 0xFFD8EBF8, 0xFF005DA3, 0xFFC5E1F4, 0xFFE0EFF9, 0xFFB4D1E4)),
    SUNSET("sunset", R.string.cl_syntax_sunset,
            new int[]{0xFFFFA3C1, 0xFFFFD477, 0xFFFFBE96, 0xFFC8A8B9, 0xFFFFE5E0, 0xFFF1B5FA, 0xFFE8B0AB, 0xFFFFCE9D},
            new int[]{0xFFA62255, 0xFF795000, 0xFF9D3500, 0xFF705568, 0xFF52303D, 0xFF85368C, 0xFF8A4745, 0xFF8C4000},
            new Surface(0xFF2C1D29, 0xFFFFE5E0, 0xFFC8A8B9, 0xFF3D2835, 0xFFFFAC80, 0xFF583849, 0xFF382530, 0xFF684958),
            new Surface(0xFFFFF1E9, 0xFF52303D, 0xFF705568, 0xFFFCE3D9, 0xFFA43A0B, 0xFFF3D1C6, 0xFFF9E6DD, 0xFFE6BDB3)),
    FOREST("forest", R.string.cl_syntax_forest,
            new int[]{0xFFA0E992, 0xFF86DFFF, 0xFFF0DF91, 0xFFA2BDA8, 0xFFE1F0DC, 0xFFCEEAA1, 0xFFA9D2BB, 0xFF7FE2C2},
            new int[]{0xFF22632A, 0xFF005F86, 0xFF715B00, 0xFF49665A, 0xFF284B35, 0xFF526900, 0xFF37614A, 0xFF006A51},
            new Surface(0xFF18291F, 0xFFE1F0DC, 0xFFA2BDA8, 0xFF24392A, 0xFFA0E992, 0xFF304935, 0xFF223629, 0xFF45624A),
            new Surface(0xFFF0F7E9, 0xFF284B35, 0xFF49665A, 0xFFE2EFD9, 0xFF22632A, 0xFFD2E8C7, 0xFFE6F1E0, 0xFFBDD5B7)),
    AMOLED("amoled", R.string.cl_syntax_amoled,
            new int[]{0xFFD4B8FF, 0xFFFFC875, 0xFFA4E8B5, 0xFFAAAAAA, 0xFFF0F0F0, 0xFF8AD8FF, 0xFFD0D0D0, 0xFF74E4D7},
            new int[]{0xFF6744A7, 0xFF875000, 0xFF166938, 0xFF606060, 0xFF171717, 0xFF005E95, 0xFF505050, 0xFF00645C},
            new Surface(0xFF000000, 0xFFF0F0F0, 0xFFAAAAAA, 0xFF181818, 0xFFFFFFFF, 0xFF353535, 0xFF101010, 0xFF444444),
            new Surface(0xFFFFFFFF, 0xFF171717, 0xFF606060, 0xFFF0F0F0, 0xFF303030, 0xFFDDDDDD, 0xFFF7F7F7, 0xFFCCCCCC)),
    DRACULA("dracula", R.string.cl_syntax_dracula,
            new int[]{0xFFFF92D0, 0xFFCDAEFF, 0xFFF5F5A5, 0xFFB0B8D5, 0xFFF8F8F2, 0xFF8DEB9F, 0xFFFFB5E0, 0xFF91EBF2},
            new int[]{0xFF9C246D, 0xFF6844A6, 0xFF6D6200, 0xFF575D80, 0xFF333047, 0xFF23692F, 0xFF8C3670, 0xFF006771},
            new Surface(0xFF292B3A, 0xFFF8F8F2, 0xFFB0B8D5, 0xFF383B4D, 0xFFFF92D0, 0xFF4D415E, 0xFF333647, 0xFF555872),
            new Surface(0xFFF5F1FF, 0xFF333047, 0xFF575D80, 0xFFE9E2F8, 0xFF9C246D, 0xFFE6DBF6, 0xFFEDE7F9, 0xFFC9BEDF));

    record Surface(int background, int text, int muted, int currentLine,
                   int accent, int selection, int popup, int border) {}

    final String id;
    final int label;
    private final int[] dark, light;
    private final Surface darkSurface, lightSurface;

    LuaSyntaxPalette(String id, int label, int[] dark, int[] light,
                     Surface darkSurface, Surface lightSurface) {
        this.id = id;
        this.label = label;
        this.dark = dark;
        this.light = light;
        this.darkSurface = darkSurface;
        this.lightSurface = lightSurface;
    }

    static LuaSyntaxPalette fromId(String id) {
        for (LuaSyntaxPalette palette : values()) {
            if (palette.id.equals(id)) return palette;
        }
        return DEFAULT;
    }

    Surface surface(boolean lightMode) {
        return lightMode ? lightSurface : darkSurface;
    }

    int color(int token, boolean lightMode, int normalText) {
        int[] colors = lightMode ? light : dark;
        return token >= 0 && token < colors.length ? colors[token] : normalText;
    }
}
