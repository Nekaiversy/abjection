package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.SpeechImpairmentPolicy;
import net.fabricmc.fabric.api.message.v1.ServerMessageDecoratorEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Applies medical speech distortion as unsigned display content while retaining vanilla chat signatures. */
public final class SpeechImpairmentChatHook {
    private SpeechImpairmentChatHook() {}

    public static void register() {
        ServerMessageDecoratorEvent.EVENT.register(ServerMessageDecoratorEvent.CONTENT_PHASE,
                SpeechImpairmentChatHook::decorate);
    }

    private static Component decorate(ServerPlayer sender, Component message) {
        if (sender == null || message == null) return message;
        var body = ServerMedicalSystem.get(sender).snapshot();
        long seed = sender.getRandom().nextLong();
        String text = SpeechImpairmentPolicy.distort(message.getString(), body, seed, sender.isSleeping());
        return text.equals(message.getString()) ? message : Component.literal(text);
    }
}
