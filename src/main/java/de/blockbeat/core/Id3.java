package de.blockbeat.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Liest Titel, Künstler und eingebetteten Songtext aus ID3v2.2 bis 2.4. */
public final class Id3 {
    public String title;
    public String artist;
    public String lyrics;

    public static Id3 read(Path file) {
        Id3 tags = new Id3();
        try (InputStream in = Files.newInputStream(file)) {
            byte[] head = in.readNBytes(10);
            if (head.length < 10 || head[0] != 'I' || head[1] != 'D' || head[2] != '3') return tags;
            int version = head[3] & 0xFF;
            if (version < 2 || version > 4) return tags;
            int size = syncsafe(head, 6);
            if (size <= 0 || size > 16_000_000) return tags;
            tags.parse(in.readNBytes(size), version);
        } catch (IOException | RuntimeException ignored) {
            // kaputte Tags: Dateiname wird benutzt
        }
        return tags;
    }

    private void parse(byte[] d, int version) {
        int idLen = version == 2 ? 3 : 4;
        int headerLen = version == 2 ? 6 : 10;
        int pos = 0;
        while (pos + headerLen <= d.length && d[pos] != 0) {
            String id = new String(d, pos, idLen, StandardCharsets.ISO_8859_1);
            int len;
            if (version == 2) len = ((d[pos + 3] & 0xFF) << 16) | ((d[pos + 4] & 0xFF) << 8) | (d[pos + 5] & 0xFF);
            else if (version == 4) len = syncsafe(d, pos + 4);
            else len = ((d[pos + 4] & 0xFF) << 24) | ((d[pos + 5] & 0xFF) << 16) | ((d[pos + 6] & 0xFF) << 8) | (d[pos + 7] & 0xFF);
            pos += headerLen;
            if (len <= 0 || len > d.length - pos) return;
            switch (id) {
                case "TIT2", "TT2" -> title = text(d, pos, len);
                case "TPE1", "TP1" -> artist = text(d, pos, len);
                case "USLT", "ULT" -> lyrics = unsyncedLyrics(d, pos, len);
                default -> { }
            }
            pos += len;
        }
    }

    private static String text(byte[] d, int pos, int len) {
        if (len < 2) return null;
        String s = new String(d, pos + 1, len - 1, charset(d[pos]));
        int nul = s.indexOf('\0');
        if (nul >= 0) s = s.substring(0, nul);
        s = s.trim();
        return s.isEmpty() ? null : s;
    }

    private static String unsyncedLyrics(byte[] d, int pos, int len) {
        if (len < 5) return null;
        // 1 Byte Kodierung, 3 Byte Sprache, Beschreibung, 0, Text
        String s = new String(d, pos + 4, len - 4, charset(d[pos]));
        int nul = s.indexOf('\0');
        String body = (nul >= 0 ? s.substring(nul + 1) : s).replace("\uFEFF", "").replace("\0", "").trim();
        return body.isEmpty() ? null : body;
    }

    private static Charset charset(byte b) {
        return switch (b) {
            case 1 -> StandardCharsets.UTF_16;
            case 2 -> StandardCharsets.UTF_16BE;
            case 3 -> StandardCharsets.UTF_8;
            default -> StandardCharsets.ISO_8859_1;
        };
    }

    private static int syncsafe(byte[] b, int o) {
        return ((b[o] & 0x7F) << 21) | ((b[o + 1] & 0x7F) << 14) | ((b[o + 2] & 0x7F) << 7) | (b[o + 3] & 0x7F);
    }
}
