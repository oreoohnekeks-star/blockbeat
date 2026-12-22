package de.blockbeat.core;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

/** Umwandlung nach 48 kHz Mono (das Format von Simple Voice Chat) und WAV-Leser. */
public final class Audio {
    public static final int RATE = 48_000;
    public static final int FRAME = 960; // 20 ms

    public record Raw(short[] samples, int channels, int rate) { }

    public static short[] toVoiceFormat(Raw raw) {
        int ch = Math.max(1, raw.channels());
        int frames = raw.samples().length / ch;
        short[] mono = new short[frames];
        for (int i = 0; i < frames; i++) {
            int sum = 0;
            for (int c = 0; c < ch; c++) sum += raw.samples()[i * ch + c];
            mono[i] = (short) (sum / ch);
        }
        if (raw.rate() == RATE || frames == 0) return mono;
        int outLen = (int) ((long) frames * RATE / raw.rate());
        short[] out = new short[outLen];
        double step = (double) raw.rate() / RATE;
        for (int i = 0; i < outLen; i++) {
            double p = i * step;
            int a = (int) p;
            int b = Math.min(a + 1, frames - 1);
            out[i] = (short) Math.round(mono[a] + (mono[b] - mono[a]) * (p - a));
        }
        return out;
    }

    /** PCM-WAV mit 8, 16, 24 oder 32 Bit (auch 32 Bit Float). */
    public static Raw readWav(Path file) throws IOException {
        ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(file)).order(ByteOrder.LITTLE_ENDIAN);
        if (b.remaining() < 12 || b.getInt(0) != 0x46464952 || b.getInt(8) != 0x45564157) throw new IOException("Keine WAV-Datei");
        int pos = 12, format = 0, channels = 0, rate = 0, bits = 0;
        while (pos + 8 <= b.limit()) {
            int id = b.getInt(pos);
            int len = b.getInt(pos + 4);
            int body = pos + 8;
            if (len < 0) throw new IOException("Beschädigte WAV-Datei");
            if (id == 0x20746d66 && body + 16 <= b.limit()) { // "fmt "
                format = b.getShort(body) & 0xFFFF;
                channels = b.getShort(body + 2);
                rate = b.getInt(body + 4);
                bits = b.getShort(body + 14);
                if (format == 0xFFFE && body + 26 <= b.limit()) format = b.getShort(body + 24);
            } else if (id == 0x61746164) { // "data"
                if (channels < 1 || rate < 1000 || (format != 1 && format != 3)
                        || (bits != 8 && bits != 16 && bits != 24 && bits != 32)) throw new IOException("WAV-Format nicht unterstützt");
                int bytes = bits / 8;
                int count = Math.min(len, b.limit() - body) / bytes;
                short[] out = new short[count];
                for (int i = 0; i < count; i++) {
                    int o = body + i * bytes;
                    out[i] = switch (bits) {
                        case 8 -> (short) (((b.get(o) & 0xFF) - 128) << 8);
                        case 16 -> b.getShort(o);
                        case 24 -> b.getShort(o + 1);
                        default -> format == 3
                                ? (short) (Math.max(-1f, Math.min(1f, b.getFloat(o))) * 32767)
                                : b.getShort(o + 2);
                    };
                }
                return new Raw(out, channels, rate);
            }
            pos = body + len + (len & 1);
        }
        throw new IOException("WAV ohne Audiodaten");
    }
}
