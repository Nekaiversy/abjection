package io.github.safedecimal.decayingaftermath.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The gender selection affects the requested voice, never a selectable male voice variant. */
public final class PlayerVoiceScreen extends Screen {
    private final Screen parent;
    private Button genderButton;

    public PlayerVoiceScreen(Screen parent) {
        super(Component.translatable("abjection.voice.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int buttonWidth = Math.min(240, width - 32);
        genderButton = addRenderableWidget(Button.builder(genderLabel(), button -> {
            PlayerVoiceSettings.setFemale(!PlayerVoiceSettings.isFemale());
            button.setMessage(genderLabel());
        }).bounds((width - buttonWidth) / 2, height / 2 - 10, buttonWidth, 20).build());

        int doneWidth = Math.min(160, width - 32);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds((width - doneWidth) / 2, height - 40, doneWidth, 20).build());
    }

    private static Component genderLabel() {
        return Component.translatable("abjection.voice.gender", Component.translatable(
                PlayerVoiceSettings.isFemale() ? "abjection.voice.gender.female" : "abjection.voice.gender.male"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        String key = PlayerVoiceSettings.isFemale()
                ? "abjection.voice.gender.female.info" : "abjection.voice.gender.male.info";
        var lines = font.split(Component.translatable(key), Math.max(80, width - 32));
        int y = height / 2 + 26;
        for (var line : lines) {
            graphics.text(font, line, width / 2 - font.width(line) / 2, y, 0xFFFFFFFF, false);
            y += font.lineHeight + 2;
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
