package de.blockbeat.ui;

import de.blockbeat.core.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

import static de.blockbeat.ui.Theme.*;

/** Die komplette Oberfläche. Kennt kein Minecraft, nur Gfx. */
public final class BlockBeatUi {
    public static final int KEY_ESCAPE = 256, KEY_ENTER = 257, KEY_BACKSPACE = 259, KEY_SPACE = 32, KEY_KP_ENTER = 335;

    /** Dinge, die nur Minecraft kann. */
    public interface Host {
        void openMusicFolder();
        String clipboard();
    }

    private enum View { ALL, FAVORITES, PLAYLIST, LYRICS }
    private enum Dialog { NONE, NEW_PLAYLIST, RENAME, DELETE }

    private record Area(int x, int y, int w, int h) {
        boolean has(double mx, double my) { return mx >= x && my >= y && mx < x + w && my < y + h; }
    }
    private record Hit(Area area, Runnable action, DoubleConsumer drag) { }

    private final Library library;
    private final Player player;
    private final Host host;
    private final List<Hit> hits = new ArrayList<>();

    private View view = View.ALL;
    private String playlist;
    private String search = "";
    private boolean searchFocused;
    private Dialog dialog = Dialog.NONE;
    private String input = "";
    private Track menuTrack;
    private int menuX, menuY, menuScroll;
    private int scroll, maxScroll, sideScroll, maxSideScroll;
    private DoubleConsumer dragging;
    private String toast;
    private long toastUntil;
    private String lyricsFor;
    private Lyrics lyrics;
    private int mx, my;
    private Area mainArea = new Area(0, 0, 0, 0), sideArea = mainArea, menuArea = mainArea;

    public BlockBeatUi(Library library, Player player, Host host) {
        this.library = library;
        this.player = player;
        this.host = host;
    }

    // ---------------------------------------------------------------- Zeichnen

    public void render(Gfx g, int width, int height, int mouseX, int mouseY) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        g.fill(0, 0, width, height, BACKDROP);

        int w = Math.min(width - 8, 620), h = Math.min(height - 8, 360);
        int x = (width - w) / 2, y = (height - h) / 2;
        round(g, x - 1, y - 1, w + 2, h + 2, 9, 0x50FF2D46);
        round(g, x, y, w, h, 8, WINDOW);

        int barH = 54;
        int sideW = Math.max(84, Math.min(140, w / 4));
        sidebar(g, x + 4, y + 4, sideW, h - barH - 8);
        main(g, x + sideW + 8, y + 4, w - sideW - 12, h - barH - 8);
        playerBar(g, x + 4, y + h - barH, w - 8, barH - 4);

        if (menuTrack != null) menu(g, width, height);
        if (dialog != Dialog.NONE) dialog(g, width, height);
        if (toast != null && System.currentTimeMillis() < toastUntil) {
            int tw = g.textWidth(toast) + 16;
            round(g, x + (w - tw) / 2, y + h - barH - 24, tw, 17, 8, RED);
            g.text(toast, x + (w - tw) / 2 + 8, y + h - barH - 19, TEXT);
        }
    }

    private void sidebar(Gfx g, int x, int y, int w, int h) {
        sideArea = new Area(x, y, w, h);
        round(g, x, y, w, h, 6, SIDEBAR);

        // Logo: drei Balken, die beim Abspielen tanzen
        equalizer(g, x + 9, y + 8, 11, RED, player.isPlaying());
        g.text("BlockBeat", x + 24, y + 10, TEXT);

        int cy = y + 26;
        cy = navItem(g, x, cy, w, "Alle Songs", view == View.ALL, () -> open(View.ALL, null));
        cy = navItem(g, x, cy, w, "Favoriten", view == View.FAVORITES, () -> open(View.FAVORITES, null));
        cy = navItem(g, x, cy, w, "Songtext", view == View.LYRICS, () -> open(View.LYRICS, null));
        g.fill(x + 8, cy + 3, x + w - 8, cy + 4, LINE);
        g.text("PLAYLISTS", x + 9, cy + 9, FAINT);
        Area plus = new Area(x + w - 19, cy + 6, 13, 13);
        round(g, plus.x, plus.y, plus.w, plus.h, 6, plus.has(mx, my) ? RED : 0x22FFFFFF);
        g.fill(plus.x + 3, plus.y + 6, plus.x + 10, plus.y + 7, TEXT);
        g.fill(plus.x + 6, plus.y + 3, plus.x + 7, plus.y + 10, TEXT);
        click(plus, () -> openDialog(Dialog.NEW_PLAYLIST, ""));
        cy += 22;

        int listH = y + h - cy - 4;
        List<String> names = new ArrayList<>(library.data.playlists.keySet());
        maxSideScroll = Math.max(0, names.size() * 15 - listH);
        sideScroll = Math.min(sideScroll, maxSideScroll);
        g.clip(x, cy, x + w, cy + listH);
        int py = cy - sideScroll;
        for (String name : names) {
            if (py + 14 > cy && py < cy + listH) {
                boolean active = view == View.PLAYLIST && name.equals(playlist);
                Area a = new Area(x + 4, py, w - 8, 14);
                if (active) round(g, a.x, a.y, a.w, a.h, 4, RED_SOFT);
                else if (a.has(mx, my)) round(g, a.x, a.y, a.w, a.h, 4, HOVER);
                cover(g, x + 8, py + 2, 10, name);
                g.text(fit(g, name, w - 30), x + 22, py + 3, active ? TEXT : MUTED);
                int top = Math.max(a.y, cy), bottom = Math.min(a.y + a.h, cy + listH);
                click(new Area(a.x, top, a.w, bottom - top), () -> open(View.PLAYLIST, name));
            }
            py += 15;
        }
        if (names.isEmpty()) g.text(fit(g, "Noch keine", w - 16), x + 9, cy + 2, FAINT);
        g.unclip();
    }

    private int navItem(Gfx g, int x, int y, int w, String label, boolean active, Runnable action) {
        Area a = new Area(x + 4, y, w - 8, 15);
        if (active) {
            round(g, a.x, a.y, a.w, a.h, 4, RED_SOFT);
            g.fill(a.x, a.y + 3, a.x + 2, a.y + a.h - 3, RED);
        } else if (a.has(mx, my)) round(g, a.x, a.y, a.w, a.h, 4, HOVER);
        g.text(fit(g, label, w - 20), x + 11, y + 4, active ? TEXT : MUTED);
        click(a, action);
        return y + 17;
    }

    private void main(Gfx g, int x, int y, int w, int h) {
        mainArea = new Area(x, y, w, h);
        round(g, x, y, w, h, 6, PANEL);
        // roter Schein hinter dem Kopfbereich
        for (int i = 0; i < 64 && i < h - 6; i++) {
            g.fill(x + 1, y + 3 + i, x + w - 1, y + 4 + i, mix(0x70B01230, 0x00B01230, i / 64f));
        }

        // Suchfeld
        Area box = new Area(x + 8, y + 7, Math.min(w - 16, 200), 16);
        if (searchFocused) round(g, box.x - 1, box.y - 1, box.w + 2, box.h + 2, 9, RED);
        round(g, box.x, box.y, box.w, box.h, 8, 0xFF241A1D);
        magnifier(g, box.x + 6, box.y + 4, MUTED);
        String shown = search.isEmpty() && !searchFocused ? "Songs oder Künstler suchen" : tail(g, search, box.w - 34);
        g.text(fit(g, shown, box.w - 28), box.x + 18, box.y + 4, search.isEmpty() ? FAINT : TEXT);
        if (searchFocused && blink()) {
            int cx = box.x + 18 + g.textWidth(search.isEmpty() ? "" : shown);
            g.fill(cx, box.y + 3, cx + 1, box.y + 13, TEXT);
        }
        click(box, () -> searchFocused = true);

        if (view == View.LYRICS) lyricsView(g, x, y + 30, w, h - 30);
        else trackList(g, x, y + 28, w, h - 28);
    }

    private List<Track> shownTracks() {
        List<Track> base = switch (view) {
            case FAVORITES -> library.favorites();
            case PLAYLIST -> library.playlist(playlist);
            default -> library.all();
        };
        return base.stream().filter(t -> t.matches(search)).toList();
    }

    private void trackList(Gfx g, int x, int y, int w, int h) {
        List<Track> tracks = shownTracks();
        String title = view == View.FAVORITES ? "Favoriten" : view == View.PLAYLIST ? playlist : "Alle Songs";

        cover(g, x + 8, y + 2, 34, title);
        g.text(fit(g, title, w - 56), x + 48, y + 7, TEXT);
        g.text(tracks.size() + (tracks.size() == 1 ? " Song" : " Songs"), x + 48, y + 20, MUTED);

        // Knöpfe
        int bx = x + 8, by = y + 41;
        bx = button(g, bx, by, "Abspielen", true, () -> player.play(shownTracks(), 0));
        if (view == View.PLAYLIST) {
            bx = button(g, bx, by, "Umbenennen", false, () -> openDialog(Dialog.RENAME, playlist));
            button(g, bx, by, "Löschen", false, () -> openDialog(Dialog.DELETE, ""));
        } else if (view == View.ALL) {
            bx = button(g, bx, by, "Ordner", false, host::openMusicFolder);
            button(g, bx, by, "Neu laden", false, () -> {
                library.rescan();
                toast("Musikordner neu geladen");
            });
        }

        int ly = y + 60, lh = y + h - ly - 4, rowH = 22;
        g.fill(x + 8, ly - 2, x + w - 8, ly - 1, LINE);
        maxScroll = Math.max(0, tracks.size() * rowH - lh);
        scroll = Math.min(scroll, maxScroll);

        if (tracks.isEmpty()) {
            String a = !search.isEmpty() ? "Nichts gefunden"
                    : view == View.ALL ? "Zieh MP3, WAV oder OGG ins Fenster"
                    : view == View.FAVORITES ? "Klick bei einem Song auf das Herz" : "Füge Songs mit + hinzu";
            g.text(fit(g, a, w - 16), x + (w - Math.min(w - 16, g.textWidth(a))) / 2, ly + lh / 2 - 4, MUTED);
            return;
        }

        g.clip(x, ly, x + w, ly + lh);
        Track current = player.current();
        for (int i = 0; i < tracks.size(); i++) {
            int ry = ly + i * rowH - scroll;
            if (ry + rowH <= ly || ry >= ly + lh) continue;
            Track t = tracks.get(i);
            boolean active = current != null && current.id.equals(t.id);
            boolean hover = my >= ly && my < ly + lh && new Area(x + 4, ry, w - 8, rowH - 1).has(mx, my);
            if (active) round(g, x + 4, ry, w - 8, rowH - 1, 5, RED_SOFT);
            else if (hover) round(g, x + 4, ry, w - 8, rowH - 1, 5, HOVER);

            if (active && player.isPlaying()) equalizer(g, x + 10, ry + 6, 10, RED, true);
            else if (hover) playIcon(g, x + 11, ry + 7, 7, TEXT);
            else {
                String n = String.valueOf(i + 1);
                g.text(n, x + 20 - g.textWidth(n), ry + 7, FAINT);
            }
            cover(g, x + 25, ry + 2, 17, t.title);
            int textW = w - 47 - 76;
            g.text(fit(g, t.title, textW), x + 47, ry + 2, active ? RED : TEXT);
            g.text(fit(g, t.artist, textW), x + 47, ry + 12, MUTED);
            String dur = t.durationSeconds > 0 ? time(t.durationSeconds) : "–:––";
            g.text(dur, x + w - 46 - g.textWidth(dur), ry + 7, FAINT);

            Area row = visible(x + 4, ry, w - 8, rowH - 1, ly, lh);
            int index = i;
            click(row, () -> player.play(tracks, index));

            boolean fav = library.data.favorites.contains(t.id);
            Area heart = visible(x + w - 40, ry + 3, 15, 15, ly, lh);
            heart(g, x + w - 36, ry + 7, fav ? RED : (hover ? MUTED : 0xFF493C40));
            click(heart, () -> library.toggleFavorite(t));

            Area more = visible(x + w - 22, ry + 3, 15, 15, ly, lh);
            if (more.has(mx, my)) round(g, more.x, more.y, more.w, more.h, 7, 0x30FFFFFF);
            g.fill(x + w - 18, ry + 10, x + w - 11, ry + 11, hover ? TEXT : FAINT);
            if (view != View.PLAYLIST) g.fill(x + w - 15, ry + 7, x + w - 14, ry + 14, hover ? TEXT : FAINT);
            click(more, () -> {
                if (view == View.PLAYLIST) library.removeFromPlaylist(playlist, t);
                else {
                    menuTrack = t;
                    menuX = mx;
                    menuY = my;
                    menuScroll = 0;
                }
            });
        }
        g.unclip();

        if (maxScroll > 0) {
            int thumb = Math.max(12, lh * lh / (lh + maxScroll));
            g.fill(x + w - 3, ly + (lh - thumb) * scroll / maxScroll, x + w - 1,
                    ly + (lh - thumb) * scroll / maxScroll + thumb, 0x60FFFFFF);
        }
    }

    private void lyricsView(Gfx g, int x, int y, int w, int h) {
        Track t = player.current();
        maxScroll = 0;
        if (t == null) {
            center(g, "Spiel einen Song ab", x, y + h / 2 - 4, w, MUTED);
            return;
        }
        if (!t.id.equals(lyricsFor)) {
            lyricsFor = t.id;
            lyrics = library.lyricsOf(t);
            scroll = 0;
        }
        cover(g, x + 8, y, 22, t.title);
        g.text(fit(g, t.title, w - 44), x + 36, y + 2, TEXT);
        g.text(fit(g, t.artist, w - 44), x + 36, y + 13, MUTED);
        int ly = y + 28, lh = y + h - ly - 4;
        if (lyrics == null) {
            center(g, "Kein Songtext vorhanden", x, ly + lh / 2 - 10, w, MUTED);
            center(g, "Leg eine .lrc- oder .txt-Datei", x, ly + lh / 2 + 3, w, FAINT);
            center(g, "mit gleichem Namen zum Song", x, ly + lh / 2 + 14, w, FAINT);
            return;
        }
        int lineH = 14;
        int active = lyrics.activeLine(player.positionSeconds());
        maxScroll = Math.max(0, lyrics.lines.size() * lineH - lh);
        // Zeiten mitscrollen, reiner Text wird von Hand gescrollt
        if (lyrics.synced) scroll = Math.max(0, Math.min(maxScroll, Math.max(0, active) * lineH - lh / 2 + lineH));
        scroll = Math.min(scroll, maxScroll);
        g.clip(x, ly, x + w, ly + lh);
        for (int i = 0; i < lyrics.lines.size(); i++) {
            int ry = ly + i * lineH - scroll;
            if (ry + lineH <= ly || ry >= ly + lh) continue;
            Lyrics.Line line = lyrics.lines.get(i);
            String s = fit(g, line.text(), w - 28);
            if (i == active) g.fill(x + 8, ry + 1, x + 10, ry + 11, RED);
            g.text(s, x + 16, ry + 2, i == active ? TEXT : !lyrics.synced ? MUTED : i < active ? FAINT : MUTED);
            if (lyrics.synced) click(visible(x + 4, ry, w - 8, lineH, ly, lh), () -> player.seekSeconds(line.seconds()));
        }
        g.unclip();
    }

    private void playerBar(Gfx g, int x, int y, int w, int h) {
        round(g, x, y, w, h, 6, BAR);
        Track t = player.current();
        int side = Math.max(86, Math.min(150, w / 4));

        // links: was läuft
        cover(g, x + 7, y + 8, 34, t == null ? "" : t.title);
        int textW = side - 48;
        g.text(fit(g, t == null ? "Nichts läuft" : t.title, textW), x + 47, y + 13, t == null ? MUTED : TEXT);
        String sub = player.error() != null ? "Fehler" : player.isLoading() ? "Lädt …" : t == null ? "" : t.artist;
        g.text(fit(g, sub, textW), x + 47, y + 26, player.error() != null ? RED : MUTED);

        // rechts: zwei Lautstärken
        int vx = x + w - side;
        slider(g, vx, y + 9, side - 8, "Andere", library.data.volumeOthers, v -> library.data.volumeOthers = (float) v);
        slider(g, vx, y + 27, side - 8, "Ich", library.data.volumeSelf, v -> library.data.volumeSelf = (float) v);

        // Mitte: Knöpfe und Fortschritt
        int cx = x + side + (w - side * 2) / 2;
        toggleText(g, cx - 52, y + 6, "⇄", library.data.shuffle, () -> {
            library.data.shuffle = !library.data.shuffle;
            library.save();
            toast(library.data.shuffle ? "Zufall an" : "Zufall aus");
        });
        Area prev = new Area(cx - 31, y + 5, 14, 14);
        skipIcon(g, prev.x + 3, prev.y + 3, prev.has(mx, my) ? TEXT : MUTED, true);
        click(prev, player::previous);
        Area play = new Area(cx - 11, y + 2, 21, 21);
        gradientRound(g, play.x, play.y, 21, 21, 10, play.has(mx, my) ? 0xFFFF6274 : RED, play.has(mx, my) ? RED : 0xFFC4112D);
        if (player.isPlaying()) {
            g.fill(cx - 4, y + 8, cx - 2, y + 17, TEXT);
            g.fill(cx + 1, y + 8, cx + 3, y + 17, TEXT);
        } else playIcon(g, cx - 3, y + 8, 9, TEXT);
        click(play, player::toggle);
        Area next = new Area(cx + 16, y + 5, 14, 14);
        skipIcon(g, next.x + 3, next.y + 3, next.has(mx, my) ? TEXT : MUTED, false);
        click(next, player::next);
        toggleText(g, cx + 38, y + 6, library.data.repeat == 2 ? "↻1" : "↻", library.data.repeat != 0, () -> {
            library.data.repeat = (library.data.repeat + 1) % 3;
            library.save();
            toast(new String[]{"Wiederholen aus", "Alle wiederholen", "Song wiederholen"}[library.data.repeat]);
        });

        int sx = x + side + 4, sw = w - side * 2 - 12;
        if (t != null && !player.isConnected()) {
            center(g, fit(g, "Voice Chat nicht verbunden", sw), sx, y + 32, sw, RED);
            return;
        }
        double dur = player.durationSeconds(), pos = player.positionSeconds();
        String a = time((int) pos), b = time((int) dur);
        g.text(a, sx, y + 33, FAINT);
        g.text(b, sx + sw - g.textWidth(b), y + 33, FAINT);
        int tx = sx + g.textWidth(a) + 5, tw = sw - g.textWidth(a) - g.textWidth(b) - 10;
        bar(g, tx, y + 35, tw, dur > 0 ? pos / dur : 0);
        drag(new Area(tx, y + 31, tw, 11), player::seek);
    }

    private void slider(Gfx g, int x, int y, int w, String label, float value, DoubleConsumer set) {
        g.text(label, x, y + 1, MUTED);
        int tx = x + 36, tw = w - 36;
        bar(g, tx, y + 3, tw, value);
        drag(new Area(tx - 3, y - 2, tw + 6, 13), v -> set.accept(Math.round(v * 100) / 100.0));
        if (new Area(tx - 3, y - 2, tw + 6, 13).has(mx, my)) toastNow(label + ": " + Math.round(value * 100) + " %");
    }

    private void bar(Gfx g, int x, int y, int w, double value) {
        round(g, x, y, w, 4, 2, 0xFF3A2B2F);
        int fill = (int) Math.round(w * Math.max(0, Math.min(1, value)));
        if (fill > 0) {
            for (int i = 0; i < fill; i++) g.fill(x + i, y, x + i + 1, y + 4, mix(RED_DARK, RED, (float) i / Math.max(1, w - 1)));
        }
        round(g, x + fill - 3, y - 1, 6, 6, 3, TEXT);
    }

    private void menu(Gfx g, int width, int height) {
        hits.clear(); // alles dahinter ist gesperrt
        click(new Area(0, 0, width, height), () -> menuTrack = null);
        List<String> names = new ArrayList<>(library.data.playlists.keySet());
        int rows = Math.min(8, names.size());
        int w = 130, h = 20 + rows * 14 + 16;
        int x = Math.max(2, Math.min(menuX - w, width - w - 2)), y = Math.max(2, Math.min(menuY, height - h - 2));
        menuArea = new Area(x, y, w, h);
        round(g, x - 1, y - 1, w + 2, h + 2, 6, 0x60FF2D46);
        round(g, x, y, w, h, 5, 0xFF221719);
        click(menuArea, () -> { });
        g.text("Zu Playlist hinzufügen", x + 7, y + 6, FAINT);
        menuScroll = Math.max(0, Math.min(menuScroll, names.size() - rows));
        int ry = y + 18;
        for (int i = menuScroll; i < menuScroll + rows; i++) {
            String name = names.get(i);
            Area a = new Area(x + 3, ry, w - 6, 14);
            if (a.has(mx, my)) round(g, a.x, a.y, a.w, a.h, 3, RED_SOFT);
            g.text(fit(g, name, w - 16), x + 8, ry + 3, TEXT);
            Track t = menuTrack;
            click(a, () -> {
                library.addToPlaylist(name, t);
                menuTrack = null;
                toast("Zu " + name + " hinzugefügt");
            });
            ry += 14;
        }
        Area neu = new Area(x + 3, ry, w - 6, 14);
        if (neu.has(mx, my)) round(g, neu.x, neu.y, neu.w, neu.h, 3, RED_SOFT);
        g.text("+ Neue Playlist", x + 8, ry + 3, RED);
        click(neu, () -> openDialog(Dialog.NEW_PLAYLIST, "")); // menuTrack bleibt gemerkt
    }

    private void dialog(Gfx g, int width, int height) {
        hits.clear();
        g.fill(0, 0, width, height, 0xA0000000);
        int w = 180, h = 78, x = (width - w) / 2, y = (height - h) / 2;
        round(g, x - 1, y - 1, w + 2, h + 2, 8, 0x80FF2D46);
        round(g, x, y, w, h, 7, 0xFF1E1417);
        String title = dialog == Dialog.DELETE ? "Playlist löschen?" : dialog == Dialog.RENAME ? "Playlist umbenennen" : "Neue Playlist";
        g.text(title, x + 10, y + 10, TEXT);
        if (dialog == Dialog.DELETE) {
            g.text(fit(g, playlist, w - 20), x + 10, y + 28, MUTED);
        } else {
            round(g, x + 10, y + 26, w - 20, 16, 4, 0xFF2C1F23);
            String s = tail(g, input, w - 34);
            g.text(s, x + 15, y + 30, TEXT);
            if (blink()) g.fill(x + 15 + g.textWidth(s), y + 29, x + 16 + g.textWidth(s), y + 39, TEXT);
        }
        int bx = button(g, x + 10, y + 54, dialog == Dialog.DELETE ? "Löschen" : "OK", true, this::confirm);
        button(g, bx, y + 54, "Abbrechen", false, this::closeDialog);
    }

    // ---------------------------------------------------------------- Bausteine

    private int button(Gfx g, int x, int y, String label, boolean primary, Runnable action) {
        int w = g.textWidth(label) + 14;
        Area a = new Area(x, y, w, 15);
        boolean hover = a.has(mx, my);
        if (primary) gradientRound(g, x, y, w, 15, 7, hover ? 0xFFFF6274 : RED, hover ? RED : 0xFFC4112D);
        else round(g, x, y, w, 15, 7, hover ? 0x38FFFFFF : 0x1CFFFFFF);
        g.text(label, x + 7, y + 4, TEXT);
        click(a, action);
        return x + w + 5;
    }

    private void toggleText(Gfx g, int x, int y, String label, boolean on, Runnable action) {
        Area a = new Area(x, y, 15, 13);
        g.text(label, x + 3, y + 3, on ? RED : a.has(mx, my) ? TEXT : MUTED);
        if (on) g.fill(x + 6, y + 13, x + 8, y + 15, RED);
        click(a, action);
    }

    private static void cover(Gfx g, int x, int y, int size, String seed) {
        int[] c = Theme.cover(seed);
        gradientRound(g, x, y, size, size, Math.max(2, size / 7), c[0], c[1]);
        // kleine Note
        int s = Math.max(1, size / 12);
        int nx = x + size / 2, ny = y + size / 4;
        g.fill(nx, ny, nx + s, ny + size / 2 - s, 0xD0FFFFFF);
        g.fill(nx, ny, nx + size / 5 + s, ny + s, 0xD0FFFFFF);
        round(g, nx - size / 5 + s, ny + size / 2 - 2 * s, size / 5 + s, Math.max(2, size / 7), s, 0xD0FFFFFF);
    }

    private static void equalizer(Gfx g, int x, int y, int h, int color, boolean moving) {
        double t = System.currentTimeMillis() / 130.0;
        for (int i = 0; i < 3; i++) {
            double level = moving ? 0.35 + 0.65 * Math.abs(Math.sin(t * (0.7 + i * 0.23) + i * 1.9)) : new double[]{0.6, 1, 0.45}[i];
            int bh = (int) Math.max(2, Math.round(h * level));
            g.fill(x + i * 4, y + h - bh, x + i * 4 + 2, y + h, color);
        }
    }

    private static void playIcon(Gfx g, int x, int y, int size, int color) {
        for (int i = 0; i < size; i++) {
            int len = size - Math.abs(2 * i - (size - 1));
            g.fill(x, y + i, x + Math.max(1, len * 4 / 5), y + i + 1, color);
        }
    }

    private static void skipIcon(Gfx g, int x, int y, int color, boolean back) {
        for (int i = 0; i < 7; i++) {
            int len = 4 - Math.abs(i - 3);
            if (back) g.fill(x + 7 - len, y + i, x + 7, y + i + 1, color);
            else g.fill(x + 1, y + i, x + 1 + len, y + i + 1, color);
        }
        g.fill(back ? x + 1 : x + 6, y, back ? x + 3 : x + 8, y + 7, color);
    }

    private static void heart(Gfx g, int x, int y, int color) {
        String[] rows = {".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."};
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < 7; c++) if (rows[r].charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
        }
    }

    private static void magnifier(Gfx g, int x, int y, int color) {
        String[] rows = {".###...", "#...#..", "#...#..", "#...#..", ".###...", "....#..", ".....#."};
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < 7; c++) if (rows[r].charAt(c) == '#') g.fill(x + c, y + r, x + c + 1, y + r + 1, color);
        }
    }

    private void center(Gfx g, String s, int x, int y, int w, int color) {
        String f = fit(g, s, w - 8);
        g.text(f, x + (w - g.textWidth(f)) / 2, y, color);
    }

    private static String fit(Gfx g, String s, int width) {
        if (g.textWidth(s) <= width) return s;
        while (!s.isEmpty() && g.textWidth(s + "…") > width) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static String tail(Gfx g, String s, int width) {
        while (!s.isEmpty() && g.textWidth(s) > width) s = s.substring(1);
        return s;
    }

    static String time(int seconds) {
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    private static boolean blink() {
        return System.currentTimeMillis() / 500 % 2 == 0;
    }

    private static Area visible(int x, int y, int w, int h, int top, int height) {
        int a = Math.max(y, top), b = Math.min(y + h, top + height);
        return new Area(x, a, w, Math.max(0, b - a));
    }

    private void click(Area a, Runnable action) {
        hits.add(new Hit(a, action, null));
    }

    private void drag(Area a, DoubleConsumer onValue) {
        hits.add(new Hit(a, null, mouseX -> onValue.accept(Math.max(0, Math.min(1, (mouseX - a.x - (a.w > 6 ? 3 : 0)) / Math.max(1, a.w - 6))))));
    }

    private void open(View v, String name) {
        view = v;
        playlist = name;
        scroll = 0;
    }

    private void toast(String s) {
        toast = s;
        toastUntil = System.currentTimeMillis() + 1800;
    }

    private void toastNow(String s) {
        toast = s;
        toastUntil = System.currentTimeMillis() + 80;
    }

    private void openDialog(Dialog d, String text) {
        dialog = d;
        input = text;
        searchFocused = false;
        if (d != Dialog.NEW_PLAYLIST) menuTrack = null;
    }

    private void closeDialog() {
        dialog = Dialog.NONE;
        menuTrack = null;
    }

    private void confirm() {
        switch (dialog) {
            case NEW_PLAYLIST -> {
                String name = input.trim();
                if (!library.createPlaylist(name)) {
                    toast("Name leer oder schon vergeben");
                    return;
                }
                if (menuTrack != null) library.addToPlaylist(name, menuTrack);
                else open(View.PLAYLIST, name);
            }
            case RENAME -> {
                String name = input.trim();
                if (!name.equals(playlist) && !library.renamePlaylist(playlist, name)) {
                    toast("Name leer oder schon vergeben");
                    return;
                }
                playlist = name;
            }
            case DELETE -> {
                library.deletePlaylist(playlist);
                open(View.ALL, null);
            }
            default -> { }
        }
        closeDialog();
    }

    // ---------------------------------------------------------------- Eingaben

    public boolean mouseDown(double x, double y) {
        searchFocused = false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (!hit.area.has(x, y)) continue;
            if (hit.drag != null) {
                dragging = hit.drag;
                dragging.accept(x);
            } else hit.action.run();
            return true;
        }
        return false;
    }

    public void mouseDrag(double x) {
        if (dragging != null) dragging.accept(x);
    }

    public void mouseUp() {
        if (dragging != null) library.save();
        dragging = null;
    }

    public void scroll(double x, double y, double amount) {
        int delta = (int) Math.round(-amount * 22);
        if (menuTrack != null) menuScroll -= (int) Math.signum(amount);
        else if (sideArea.has(x, y)) sideScroll = Math.max(0, Math.min(maxSideScroll, sideScroll + delta));
        else if (mainArea.has(x, y)) scroll = Math.max(0, Math.min(maxScroll, scroll + delta));
    }

    /** @return true, wenn die Taste verbraucht wurde */
    public boolean key(int key, boolean ctrl) {
        boolean typing = dialog != Dialog.NONE || searchFocused;
        if (key == KEY_ESCAPE) {
            if (dialog != Dialog.NONE) closeDialog();
            else if (menuTrack != null) menuTrack = null;
            else if (searchFocused) searchFocused = false;
            else return false;
            return true;
        }
        if (typing) {
            if (key == KEY_BACKSPACE) erase(ctrl);
            else if (key == KEY_ENTER || key == KEY_KP_ENTER) {
                if (dialog != Dialog.NONE) confirm();
                else searchFocused = false;
            } else if (ctrl && key == 'V') type(host.clipboard());
            return true;
        }
        if (key == KEY_SPACE) {
            player.toggle();
            return true;
        }
        return false;
    }

    public boolean isTyping() {
        return dialog != Dialog.NONE || searchFocused;
    }

    private void erase(boolean all) {
        if (dialog == Dialog.DELETE) return;
        if (dialog != Dialog.NONE) input = all || input.isEmpty() ? "" : input.substring(0, input.length() - 1);
        else {
            search = all || search.isEmpty() ? "" : search.substring(0, search.length() - 1);
            scroll = 0;
        }
    }

    public void type(String s) {
        String clean = s.replaceAll("\\p{Cntrl}", "");
        if (dialog == Dialog.NEW_PLAYLIST || dialog == Dialog.RENAME) {
            input = limit(input + clean, 40);
        } else if (dialog == Dialog.NONE && searchFocused) {
            search = limit(search + clean, 60);
            scroll = 0;
            if (view == View.LYRICS) view = View.ALL;
        }
    }

    private static String limit(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    public void filesDropped(int added) {
        toast(added == 0 ? "Nichts Neues importiert" : added + (added == 1 ? " Datei" : " Dateien") + " importiert");
    }
}
