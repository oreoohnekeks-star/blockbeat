package de.blockbeat.mc;

import com.mojang.blaze3d.platform.InputConstants;
import de.blockbeat.core.*;
import de.blockbeat.ui.BlockBeatUi;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BlockBeatClient implements ClientModInitializer {
    static Library library;
    static Player player;
    static BlockBeatUi ui;
    static KeyMapping openKey;

    @Override
    public void onInitializeClient() {
        library = new Library(FabricLoader.getInstance().getGameDir().resolve("blockbeat"));
        ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "BlockBeat-Decoder");
            thread.setDaemon(true);
            return thread;
        });
        player = new Player(library, track -> Decoders.decode(library.fileOf(track)), worker);
        ui = new BlockBeatUi(library, player, new McHost());

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("blockbeat", "main"));
        openKey = register("open", GLFW.GLFW_KEY_B, category);
        KeyMapping toggle = register("toggle", InputConstants.UNKNOWN.getValue(), category);
        KeyMapping next = register("next", InputConstants.UNKNOWN.getValue(), category);
        KeyMapping previous = register("previous", InputConstants.UNKNOWN.getValue(), category);
        KeyMapping stop = register("stop", InputConstants.UNKNOWN.getValue(), category);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) client.setScreen(new BlockBeatScreen());
            while (toggle.consumeClick()) player.toggle();
            while (next.consumeClick()) player.next();
            while (previous.consumeClick()) player.previous();
            while (stop.consumeClick()) player.stop();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> player.stop());
    }

    private static KeyMapping register(String name, int key, KeyMapping.Category category) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.blockbeat." + name, InputConstants.Type.KEYSYM, key, category));
    }
}
