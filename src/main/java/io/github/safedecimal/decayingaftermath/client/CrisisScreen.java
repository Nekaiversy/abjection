package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.CrisisConfirmation;
import io.github.safedecimal.decayingaftermath.network.CrisisClickPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDLMouse;

/** A transparent, non-pausing screen releases the mouse. Draw after the blackout in the final HUD pass. */
final class CrisisScreen extends Screen {
    private static boolean dismissed;
    private final CrisisButton button = new CrisisButton(System.nanoTime());
    private CrisisButton.Frame visible;
    private long frameTime;

    private CrisisScreen() { super(Component.translatable("abjection.crisis.suicide")); }

    private static boolean available(Minecraft client) {
        return client.player != null && client.level != null && client.player.isAlive()
                && !client.player.isCreative() && !client.player.isSpectator() && ClientMedicalState.received()
                && CrisisConfirmation.eligible(ClientMedicalState.snapshot()) && !BerserkClient.active()
                && !AftermathClient.active() && !SuicideClient.active() && !SelfHarmScreen.active()
                && ClientPlayNetworking.canSend(CrisisClickPayload.TYPE);
    }

    static void reset() { dismissed = false; }

    static void sync(Minecraft client, boolean intro) {
        if (intro || !available(client)) {
            reset();
            if (client.gui.screen() instanceof CrisisScreen) client.gui.setScreen(null);
        } else if (!dismissed && client.gui.screen() == null && client.isWindowActive()) {
            client.gui.setScreen(new CrisisScreen());
        }
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void extractBackground(GuiGraphicsExtractor g) {}
    @Override public void extractRenderState(GuiGraphicsExtractor g) {}

    @Override public void onClose() {
        dismissed = true; // Escape returns control until the next crisis.
        super.onClose();
    }

    @Override public boolean keyPressed(KeyEvent event) {
        var options = minecraft.options;
        if (options.keyInventory.matches(event) && !MedicalClient.blocksInventory(minecraft)) {
            minecraft.gui.setScreen(new InventoryScreen(minecraft.player));
            return true;
        }
        if (options.keyChat.matches(event) || options.keyCommand.matches(event)) {
            minecraft.gui.openChatScreen(options.keyCommand.matches(event)
                    ? ChatComponent.ChatMethod.COMMAND : ChatComponent.ChatMethod.MESSAGE);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != SDLMouse.SDL_BUTTON_LEFT || !minecraft.isWindowActive() || !available(minecraft)) return false;
        int step = button.press(visible, event.x(), event.y(), System.nanoTime());
        if (step == 0) return false;
        LifeSound.CRISIS_CLICK.play();
        ClientPlayNetworking.send(new CrisisClickPayload(step));
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() != SDLMouse.SDL_BUTTON_LEFT) return false;
        button.release();
        return true;
    }

    ConsciousnessLayout ring(int w, int h) {
        frameTime = System.nanoTime();
        return ConsciousnessLayout.aboveButton(w, h, button.rect(w, h, frameTime).y());
    }

    void extractButton(GuiGraphicsExtractor g) {
        if (!available(minecraft)) { visible = null; return; }
        long now = frameTime == 0 ? System.nanoTime() : frameTime;
        frameTime = 0;
        visible = button.frame(g.guiWidth(), g.guiHeight(), now);
        var r = visible.rect();
        int count = visible.count();
        boolean hovered = r.contains(g.mouseX(), g.mouseY());
        int x = r.x(), y = r.y(), w = r.width(), h = r.height();
        int accent = count == 2 ? 0xFFFF5656 : hovered ? 0xFFFFAD9D : 0xE1D77170;
        g.fill(x, y, x+w, y+h, hovered ? 0xAE581920 : 0x852D1017);
        g.outline(x, y, w, h, accent);
        int segment = Math.min(28, (w - 20) / 3);
        for (int i = 0; i < CrisisConfirmation.REQUIRED; i++) {
            int left = x + (w - segment * 3 - 8) / 2 + i * (segment + 4);
            g.fill(left, y+h-6, left+segment, y+h-4, i < count ? 0xFFFFE5DA : 0x607D595C);
        }
        String label = Component.translatable(button.label(now)).getString();
        float scale = Math.min(Math.min(2.4f, (h-13) / 9f), (w-16f) / Math.max(1, font.width(label)));
        g.pose().pushMatrix();
        g.pose().translate(x+w/2f, y+(h-5)/2f);
        g.pose().scale(scale, scale);
        g.centeredText(font, label, 0, -4, hovered ? 0xFFFFF4ED : 0xEAF1CBC8);
        g.pose().popMatrix();
    }
}
