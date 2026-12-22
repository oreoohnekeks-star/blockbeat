package de.blockbeat.core;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.Executor;

/** Warteschlange und Abspielposition. Der Voice Chat holt alle 20 ms einen Block ab. */
public final class Player {
    public interface Decoder {
        Audio.Raw decode(Track track) throws IOException;
    }

    private final Library library;
    private final Decoder decoder;
    private final Executor executor;
    private final Random random = new Random();

    private List<Track> queue = List.of();
    private int index = -1;
    private short[] pcm;
    private int position;
    private boolean playing;
    private boolean loading;
    private int generation;
    private String error;
    private long lastPull;

    public Player(Library library, Decoder decoder, Executor executor) {
        this.library = library;
        this.decoder = decoder;
        this.executor = executor;
    }

    public synchronized void play(List<Track> list, int start) {
        if (start < 0 || start >= list.size()) return;
        queue = List.copyOf(list);
        load(start);
    }

    private void load(int i) {
        index = i;
        Track track = queue.get(i);
        int gen = ++generation;
        pcm = null;
        position = 0;
        loading = true;
        playing = true;
        error = null;
        executor.execute(() -> {
            short[] result = null;
            String problem = null;
            try {
                result = Audio.toVoiceFormat(decoder.decode(track));
                if (result.length == 0) problem = "Datei enthält keinen Ton";
            } catch (Throwable t) { // auch OutOfMemoryError bei riesigen Dateien
                problem = "Kann nicht abgespielt werden: " + track.title;
            }
            synchronized (this) {
                if (gen != generation) return; // inzwischen wurde ein anderer Song gewählt
                loading = false;
                if (problem != null) {
                    error = problem;
                    playing = false;
                } else {
                    pcm = result;
                    library.rememberDuration(track, result.length / Audio.RATE);
                }
            }
        });
    }

    /** Nächster Block mit 960 Samples in voller Lautstärke, oder null. */
    public synchronized short[] nextFrame() {
        lastPull = System.currentTimeMillis();
        if (!playing || pcm == null) return null;
        short[] frame = new short[Audio.FRAME];
        System.arraycopy(pcm, position, frame, 0, Math.min(Audio.FRAME, pcm.length - position));
        position += Audio.FRAME;
        if (position >= pcm.length) finished();
        return frame;
    }

    private void finished() {
        if (library.data.repeat == 2) position = 0;
        else if (!advance(1, library.data.repeat == 1)) {
            playing = false;
            position = 0;
        }
    }

    private boolean advance(int direction, boolean wrap) {
        if (queue.isEmpty()) return false;
        int next;
        if (library.data.shuffle && queue.size() > 1) {
            do next = random.nextInt(queue.size()); while (next == index);
        } else {
            next = index + direction;
            if (next < 0 || next >= queue.size()) {
                if (!wrap) return false;
                next = Math.floorMod(next, queue.size());
            }
        }
        load(next);
        return true;
    }

    public synchronized void toggle() {
        if (index < 0) return;
        if (pcm == null && !loading) load(index);
        else playing = !playing;
    }

    public synchronized void next() {
        advance(1, true);
    }

    public synchronized void previous() {
        if (position > Audio.RATE * 3) position = 0;
        else advance(-1, true);
    }

    public synchronized void stop() {
        generation++;
        playing = false;
        loading = false;
        pcm = null;
        position = 0;
        index = -1;
    }

    public synchronized void seek(double fraction) {
        if (pcm != null) position = (int) (Math.max(0, Math.min(0.999, fraction)) * pcm.length);
    }

    public synchronized void seekSeconds(double seconds) {
        if (pcm != null) position = (int) Math.max(0, Math.min(pcm.length - 1, seconds * Audio.RATE));
    }

    public synchronized Track current() {
        return index >= 0 && index < queue.size() ? queue.get(index) : null;
    }

    public synchronized boolean isPlaying() { return playing; }
    public synchronized boolean isLoading() { return loading; }
    public synchronized String error() { return error; }
    public synchronized double positionSeconds() { return (double) position / Audio.RATE; }
    public synchronized double durationSeconds() { return pcm == null ? 0 : (double) pcm.length / Audio.RATE; }
    /** true, wenn der Voice Chat gerade tatsächlich Blöcke abholt. */
    public synchronized boolean isConnected() { return System.currentTimeMillis() - lastPull < 1000; }

    public static short[] scaled(short[] frame, float volume) {
        short[] out = new short[frame.length];
        for (int i = 0; i < frame.length; i++) {
            out[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(frame[i] * volume)));
        }
        return out;
    }
}
