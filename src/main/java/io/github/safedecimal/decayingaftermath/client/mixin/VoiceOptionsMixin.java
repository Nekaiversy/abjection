package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.client.PlayerVoiceScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds an accessible entry to the vanilla sound settings without replacing its option list. */
@Mixin(OptionsSubScreen.class)
public abstract class VoiceOptionsMixin {
    @Shadow protected OptionsList list;

    @Inject(method = "addContents", at = @At("TAIL"))
    private void abjection$addVoiceOptionsButton(CallbackInfo ci) {
        if (!((Object) this instanceof SoundOptionsScreen)) return;
        list.addBig(Button.builder(Component.translatable("abjection.voice.button"), button ->
                        Minecraft.getInstance().gui.setScreen(new PlayerVoiceScreen((Screen) (Object) this)))
                .size(310, 20).build());
    }
}
