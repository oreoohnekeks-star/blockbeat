package de.blockbeat.mc;

import de.blockbeat.ui.BlockBeatUi;
import de.blockbeat.ui.Gfx;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.List;

public class BlockBeatScreen extends Screen {
    public BlockBeatScreen() {
        super(Component.literal("BlockBeat"));
    }

    private BlockBeatUi ui() {
        return BlockBeatClient.ui;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // die Oberfläche dunkelt selbst ab
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        ui().render(new Gfx() {
            public void fill(int x1, int y1, int x2, int y2, int color) { graphics.fill(x1, y1, x2, y2, color); }
            public void text(String text, int x, int y, int color) { graphics.drawString(font, text, x, y, color, false); }
            public int textWidth(String text) { return font.width(text); }
            public void clip(int x1, int y1, int x2, int y2) { graphics.enableScissor(x1, y1, x2, y2); }
            public void unclip() { graphics.disableScissor(); }
        }, width, height, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return event.button() == 0 && ui().mouseDown(event.x(), event.y());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        ui().mouseDrag(event.x());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        ui().mouseUp();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        ui().scroll(mouseX, mouseY, vertical);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        boolean ctrl = (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
        if (!ui().isTyping() && BlockBeatClient.openKey.matches(event)) {
            onClose();
            return true;
        }
        return ui().key(event.key(), ctrl) || super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        ui().type(new String(Character.toChars(event.codepoint())));
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        ui().filesDropped(BlockBeatClient.library.importFiles(files));
    }

    @Override
    public void removed() {
        BlockBeatClient.library.save();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
