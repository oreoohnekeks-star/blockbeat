package de.blockbeat.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Songtext, entweder mit Zeitstempeln (.lrc) oder als reiner Text. */
public final class Lyrics {
    public record Line(double seconds, String text) { }

    private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");

    public final List<Line> lines;
    public final boolean synced;

    private Lyrics(List<Line> lines, boolean synced) {
        this.lines = lines;
        this.synced = synced;
    }

    public static Lyrics parse(String raw) {
        List<Line> timed = new ArrayList<>();
        List<Line> plain = new ArrayList<>();
        for (String line : raw.replace("\uFEFF", "").split("\r?\n", -1)) {
            Matcher m = STAMP.matcher(line);
            List<Double> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                double t = Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2));
                if (m.group(3) != null) t += Double.parseDouble("0." + m.group(3));
                times.add(t);
                end = m.end();
            }
            String text = line.substring(end).trim();
            for (double t : times) timed.add(new Line(t, text));
            if (times.isEmpty() && !line.matches("\\[[a-z]+:.*]")) plain.add(new Line(-1, line.trim()));
        }
        if (!timed.isEmpty()) {
            timed.sort(Comparator.comparingDouble(Line::seconds));
            return new Lyrics(timed, true);
        }
        return new Lyrics(plain, false);
    }

    /** Index der gerade gesungenen Zeile, -1 vor der ersten Zeile. */
    public int activeLine(double seconds) {
        int active = -1;
        if (!synced) return active;
        for (int i = 0; i < lines.size() && lines.get(i).seconds() <= seconds; i++) active = i;
        return active;
    }
}
