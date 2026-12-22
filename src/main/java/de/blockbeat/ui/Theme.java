package de.blockbeat.ui;

/** Farben und Zeichenhilfen. Rot auf Fast-Schwarz. */
final class Theme {
    static final int BACKDROP = 0xB0050203;
    static final int WINDOW = 0xFF100B0D;
    static final int SIDEBAR = 0xFF0A0708;
    static final int PANEL = 0xFF171012;
    static final int BAR = 0xFF1C1316;
    static final int HOVER = 0x18FFFFFF;
    static final int LINE = 0x14FFFFFF;
    static final int TEXT = 0xFFF7F0F1;
    static final int MUTED = 0xFFA8999C;
    static final int FAINT = 0xFF6E6164;
    static final int RED = 0xFFFF2D46;
    static final int RED_DARK = 0xFF8E0F24;
    static final int RED_SOFT = 0x2EFF2D46;

    private static final int[][] COVERS = {
            {0xFFFF5263, 0xFF7A0C1E}, {0xFFFF7A45, 0xFF8A1F12}, {0xFFE0245E, 0xFF4A0A2A},
            {0xFFFF3B30, 0xFF2A0608}, {0xFFC2185B, 0xFF5C0A14}, {0xFFFF8A80, 0xFFB3122C}};

    static int[] cover(String seed) {
        return COVERS[Math.floorMod(seed.hashCode(), COVERS.length)];
    }

    static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    /** Abstand vom Rand in Zeile "row" einer Ecke mit Radius r. */
    private static int inset(int row, int r) {
        double dy = r - row - 0.5;
        return (int) Math.round(r - Math.sqrt(r * r - dy * dy));
    }

    static void round(Gfx g, int x, int y, int w, int h, int r, int color) {
        gradientRound(g, x, y, w, h, r, color, color);
    }

    /** Abgerundetes Rechteck mit Verlauf von oben nach unten. */
    static void gradientRound(Gfx g, int x, int y, int w, int h, int r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        r = Math.min(r, Math.min(w, h) / 2);
        if (top == bottom) {
            for (int i = 0; i < r; i++) {
                int in = inset(i, r);
                g.fill(x + in, y + i, x + w - in, y + i + 1, top);
                g.fill(x + in, y + h - i - 1, x + w - in, y + h - i, top);
            }
            g.fill(x, y + r, x + w, y + h - r, top);
            return;
        }
        for (int i = 0; i < h; i++) {
            int edge = Math.min(i, h - 1 - i);
            int in = edge < r ? inset(edge, r) : 0;
            g.fill(x + in, y + i, x + w - in, y + i + 1, mix(top, bottom, h == 1 ? 0 : (float) i / (h - 1)));
        }
    }
}
