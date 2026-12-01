package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public final class MedicalInjurySounds {
    public static final SoundEvent SCREAM = event("player_scream");
    public static final SoundEvent AMPUTATION = event("amputation");
    public static final SoundEvent IMPACT = event("ragdoll_impact");
    private static final Map<ServerPlayer, Integer> LAST_SCREAM = new WeakHashMap<>();

    private MedicalInjurySounds() {}

    public static void onTrauma(ServerPlayer player, float damage) {
        if (damage < 5 || player.tickCount - LAST_SCREAM.getOrDefault(player, -60) < 60) return;
        LAST_SCREAM.put(player, player.tickCount);
        play(player, SCREAM, Math.clamp(damage / 12, .45f, 1), .95f + player.getRandom().nextFloat() * .16f);
    }

    public static void play(ServerPlayer player, SoundEvent event, float volume, float pitch) {
        player.level().playSeededSound(null, player, Holder.direct(event), SoundSource.PLAYERS,
                volume, pitch, player.getRandom().nextLong());
    }

    private static SoundEvent event(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(DecayingAftermath.MOD_ID, name));
    }
}
