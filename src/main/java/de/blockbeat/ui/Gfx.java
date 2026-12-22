package de.blockbeat.ui;

/** Alles, was die Oberfläche zum Zeichnen braucht. Farben sind ARGB. */
public interface Gfx {
    void fill(int x1, int y1, int x2, int y2, int color);
    void text(String text, int x, int y, int color);
    int textWidth(String text);
    void clip(int x1, int y1, int x2, int y2);
    void unclip();
}
