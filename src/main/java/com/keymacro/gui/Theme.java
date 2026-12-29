package com.keymacro.gui;

import com.keymacro.MacroConfig;

/** Farben im Stil des Bauloo-Styles-Menüs: dunkle Glasflächen, ein Akzent. */
final class Theme {
    static final String[] NAMES = {"Amethyst", "Blau", "Cyan", "Grün", "Amber", "Crimson", "Sakura", "Mono"};
    static final int[] ACCENTS = {
        0xFFB388FF, 0xFF4F8CFF, 0xFF75D4FF, 0xFF73E0B0, 0xFFFFB547, 0xFFFF5A6E, 0xFFFF9CCF, 0xFFE8E8EA
    };

    static final int FRAME = 0xF0101116;
    static final int HEADER = 0xF016171C;
    static final int RAIL = 0xF0131316;
    static final int FOOTER = 0xF0131316;
    static final int SURFACE = 0xFF1B1C22;
    static final int SURFACE2 = 0xFF222228;
    static final int HOVER = 0xFF25262D;
    static final int BORDER = 0xFF33333A;
    static final int BORDER_DIM = 0xFF26272E;
    static final int TEXT = 0xFFF4F5F7;
    static final int SOFT = 0xFFBCC0CA;
    static final int DIM = 0xFF7C808C;
    static final int GOOD = 0xFF73E0B0;
    static final int GOLD = 0xFFFFCF5A;
    static final int RED = 0xFFFF5A6E;
    static final int ON_ACCENT = 0xFF0B0B0D;

    private Theme() {}

    static int accent() {
        return ACCENTS[Math.floorMod(MacroConfig.get().theme, ACCENTS.length)];
    }

    static int bright() {
        int c = accent();
        int r = Math.min(255, ((c >> 16) & 0xFF) + 36);
        int g = Math.min(255, ((c >> 8) & 0xFF) + 36);
        int b = Math.min(255, (c & 0xFF) + 36);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int tint(int alpha) {
        return (alpha << 24) | (accent() & 0xFFFFFF);
    }
}
