package de.blockbeat.mc;

import de.blockbeat.ui.BlockBeatUi;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.util.Locale;

final class McHost implements BlockBeatUi.Host {
    @Override
    public void openMusicFolder() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String program = os.contains("win") ? "explorer.exe" : os.contains("mac") ? "open" : "xdg-open";
        try {
            new ProcessBuilder(program, BlockBeatClient.library.musicDir.toAbsolutePath().toString()).start();
        } catch (IOException ignored) {
            // Ordner liegt unter .minecraft/blockbeat/musik
        }
    }

    @Override
    public String clipboard() {
        return Minecraft.getInstance().keyboardHandler.getClipboard();
    }
}
