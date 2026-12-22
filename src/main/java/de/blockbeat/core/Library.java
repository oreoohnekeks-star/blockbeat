package de.blockbeat.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/** Musikordner, Playlists und Einstellungen. */
public final class Library {
    /** Wird als JSON gespeichert. */
    public static final class Data {
        public LinkedHashMap<String, List<String>> playlists = new LinkedHashMap<>();
        public HashMap<String, Integer> durations = new HashMap<>();
        public Set<String> favorites = new LinkedHashSet<>();
        public float volumeOthers = 0.5f;
        public float volumeSelf = 0.5f;
        public boolean shuffle;
        public int repeat; // 0 aus, 1 alle, 2 einer
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public final Path root;
    public final Path musicDir;
    private final Path saveFile;
    private final List<Track> tracks = new ArrayList<>();
    public Data data = new Data();

    public Library(Path root) {
        this.root = root;
        this.musicDir = root.resolve("musik");
        this.saveFile = root.resolve("blockbeat.json");
        try {
            Files.createDirectories(musicDir);
            if (Files.exists(saveFile)) {
                Data loaded = GSON.fromJson(Files.readString(saveFile, StandardCharsets.UTF_8), Data.class);
                if (loaded != null) data = loaded;
            }
        } catch (IOException | RuntimeException e) {
            // Unlesbare Datei sichern, damit die Playlists nicht überschrieben werden
            try { Files.copy(saveFile, root.resolve("blockbeat.defekt.json"), StandardCopyOption.REPLACE_EXISTING); }
            catch (IOException ignored) { }
        }
        rescan();
    }

    public static boolean isAudio(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".mp3") || n.endsWith(".wav") || n.endsWith(".ogg");
    }

    private static boolean isLyrics(String name) {
        String n = name.toLowerCase();
        return n.endsWith(".lrc") || n.endsWith(".txt");
    }

    public synchronized void rescan() {
        tracks.clear();
        try (Stream<Path> files = Files.walk(musicDir, 4)) {
            files.filter(Files::isRegularFile)
                    .filter(f -> isAudio(f.getFileName().toString()))
                    .forEach(f -> tracks.add(describe(f)));
        } catch (IOException ignored) { }
        tracks.sort(Comparator.comparing((Track t) -> t.title.toLowerCase()));
    }

    private Track describe(Path file) {
        String id = musicDir.relativize(file).toString().replace('\\', '/');
        String name = baseName(file.getFileName().toString());
        String title = name, artist = "Unbekannt";
        int dash = name.indexOf(" - ");
        if (dash > 0) {
            artist = name.substring(0, dash).trim();
            title = name.substring(dash + 3).trim();
        }
        if (name.length() > 0 && file.toString().toLowerCase().endsWith(".mp3")) {
            Id3 tags = Id3.read(file);
            if (tags.title != null) title = tags.title;
            if (tags.artist != null) artist = tags.artist;
        }
        Track t = new Track(id, title, artist);
        t.durationSeconds = data.durations.getOrDefault(id, 0);
        return t;
    }

    static String baseName(String file) {
        int dot = file.lastIndexOf('.');
        return dot > 0 ? file.substring(0, dot) : file;
    }

    public Path fileOf(Track t) {
        return musicDir.resolve(t.id);
    }

    public synchronized List<Track> all() {
        return new ArrayList<>(tracks);
    }

    /** Songs einer Playlist in ihrer Reihenfolge; gelöschte Dateien werden übersprungen. */
    public synchronized List<Track> playlist(String name) {
        Map<String, Track> byId = new HashMap<>();
        tracks.forEach(t -> byId.put(t.id, t));
        List<Track> out = new ArrayList<>();
        for (String id : data.playlists.getOrDefault(name, List.of())) {
            Track t = byId.get(id);
            if (t != null) out.add(t);
        }
        return out;
    }

    public synchronized List<Track> favorites() {
        return tracks.stream().filter(t -> data.favorites.contains(t.id)).toList();
    }

    public synchronized boolean createPlaylist(String name) {
        String n = name.trim();
        if (n.isEmpty() || data.playlists.containsKey(n)) return false;
        data.playlists.put(n, new ArrayList<>());
        save();
        return true;
    }

    public synchronized boolean renamePlaylist(String from, String to) {
        String n = to.trim();
        if (n.isEmpty() || data.playlists.containsKey(n) || !data.playlists.containsKey(from)) return false;
        LinkedHashMap<String, List<String>> next = new LinkedHashMap<>();
        data.playlists.forEach((k, v) -> next.put(k.equals(from) ? n : k, v));
        data.playlists = next;
        save();
        return true;
    }

    public synchronized void deletePlaylist(String name) {
        data.playlists.remove(name);
        save();
    }

    public synchronized void addToPlaylist(String name, Track t) {
        List<String> list = data.playlists.get(name);
        if (list != null && !list.contains(t.id)) {
            list.add(t.id);
            save();
        }
    }

    public synchronized void removeFromPlaylist(String name, Track t) {
        List<String> list = data.playlists.get(name);
        if (list != null && list.remove(t.id)) save();
    }

    public synchronized void toggleFavorite(Track t) {
        if (!data.favorites.remove(t.id)) data.favorites.add(t.id);
        save();
    }

    public synchronized void rememberDuration(Track t, int seconds) {
        t.durationSeconds = seconds;
        data.durations.put(t.id, seconds);
        save();
    }

    public synchronized void save() {
        try {
            Path tmp = root.resolve("blockbeat.json.tmp");
            Files.writeString(tmp, GSON.toJson(data), StandardCharsets.UTF_8);
            Files.move(tmp, saveFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ignored) { }
    }

    /** Kopiert hineingezogene Dateien in den Musikordner. Gibt die Anzahl zurück. */
    public int importFiles(List<Path> dropped) {
        int count = 0;
        for (Path p : dropped) {
            String name = p.getFileName().toString();
            if (Files.isDirectory(p)) {
                try (Stream<Path> inner = Files.list(p)) {
                    count += importFiles(inner.filter(Files::isRegularFile).toList());
                } catch (IOException ignored) { }
            } else if (isAudio(name) || isLyrics(name)) {
                Path target = musicDir.resolve(name);
                if (Files.exists(target)) continue;
                try {
                    Files.copy(p, target);
                    count++;
                } catch (IOException ignored) { }
            }
        }
        rescan();
        return count;
    }

    /** Sucht "Songname.lrc" oder ".txt" neben der Datei, sonst den Text aus den MP3-Tags. */
    public Lyrics lyricsOf(Track t) {
        Path file = fileOf(t);
        String base = baseName(file.getFileName().toString());
        for (String ext : new String[]{".lrc", ".txt"}) {
            Path p = file.resolveSibling(base + ext);
            if (!Files.isRegularFile(p)) continue;
            try {
                byte[] bytes = Files.readAllBytes(p);
                String s = new String(bytes, StandardCharsets.UTF_8);
                if (s.contains("\uFFFD")) s = new String(bytes, StandardCharsets.ISO_8859_1);
                return Lyrics.parse(s);
            } catch (IOException ignored) { }
        }
        String embedded = Id3.read(file).lyrics;
        return embedded == null ? null : Lyrics.parse(embedded);
    }
}
