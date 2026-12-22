package de.blockbeat.mc;

import de.blockbeat.core.Audio;
import de.maxhenkel.voicechat.api.mp3.Mp3Decoder;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.libc.LibCStdlib;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

final class Decoders {
    static Audio.Raw decode(Path file) throws IOException {
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".wav")) return Audio.readWav(file);
        if (name.endsWith(".ogg")) return ogg(file);
        return mp3(file);
    }

    private static Audio.Raw mp3(Path file) throws IOException {
        if (VoicePlugin.api == null) throw new IOException("Simple Voice Chat ist nicht bereit");
        try (InputStream in = Files.newInputStream(file)) {
            Mp3Decoder decoder = VoicePlugin.api.createMp3Decoder(in);
            if (decoder == null) throw new IOException("Kein MP3-Decoder verfügbar");
            short[] samples = decoder.decode();
            var format = decoder.getAudioFormat();
            return new Audio.Raw(samples, format.getChannels(), (int) format.getSampleRate());
        }
    }

    private static Audio.Raw ogg(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            data.put(bytes).flip();
            IntBuffer channels = stack.mallocInt(1);
            IntBuffer rate = stack.mallocInt(1);
            ShortBuffer pcm = STBVorbis.stb_vorbis_decode_memory(data, channels, rate);
            if (pcm == null) throw new IOException("Keine gültige OGG-Vorbis-Datei");
            try {
                short[] samples = new short[pcm.remaining()];
                pcm.get(samples);
                return new Audio.Raw(samples, channels.get(0), rate.get(0));
            } finally {
                LibCStdlib.free(pcm);
            }
        } finally {
            MemoryUtil.memFree(data);
        }
    }
}
