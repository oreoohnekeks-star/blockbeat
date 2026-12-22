package de.blockbeat.core;

/** Ein Song im Musikordner. "id" ist der Pfad relativ zum Ordner. */
public final class Track {
    public final String id;
    public final String title;
    public final String artist;
    public int durationSeconds; // 0 = noch unbekannt

    public Track(String id, String title, String artist) {
        this.id = id;
        this.title = title;
        this.artist = artist;
    }

    public boolean matches(String query) {
        String q = query.trim().toLowerCase();
        return q.isEmpty() || title.toLowerCase().contains(q) || artist.toLowerCase().contains(q);
    }
}
