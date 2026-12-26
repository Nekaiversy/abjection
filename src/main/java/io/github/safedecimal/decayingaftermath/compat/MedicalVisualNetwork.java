package io.github.safedecimal.decayingaftermath.compat;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;

/** Optional cosmetic receivers are discovered with canSend; no native mod dependency is required. */
public final class MedicalVisualNetwork {
    private static boolean registered;
    private MedicalVisualNetwork() {}
    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.clientboundPlay().register(MedicalVisualPayload.TYPE, MedicalVisualPayload.CODEC);
    }
    public static void sync(ServerPlayer victim, BodySnapshot snapshot) {
        if (victim.getId() < 0) return;
        var parts = java.util.Arrays.stream(snapshot.parts()).map(BodySnapshot.PartSnapshot::bleeding).toList();
        var flags = flagsFor(snapshot);
        float bleeding = MedicalBleedOrigins.total(parts);
        var posture = MedicalCollapsePolicy.posture(snapshot, victim.isAlive(), victim.isSleeping(), victim.isCreative() || victim.isSpectator());
        boolean collapse = posture == MedicalCollapsePolicy.Posture.COLLAPSED || posture == MedicalCollapsePolicy.Posture.SLEEPING;
        var payload = new MedicalVisualPayload(victim.getId(), victim.getUUID(), Math.clamp(bleeding, 0, 6),
                snapshot.mode() == BodySnapshot.Mode.DEAD, parts,
                collapse && io.github.safedecimal.decayingaftermath.ragdola.RagWorld.live(victim)!=null ? io.github.safedecimal.decayingaftermath.ragdola.RagWorld.live(victim).id() : 0,
                posture.ordinal(), flags);
        var watchers = MedicalVisualAudience.select(PlayerLookup.tracking(victim), victim,
                watcher -> ServerPlayNetworking.canSend(watcher, MedicalVisualPayload.TYPE));
        for (ServerPlayer watcher : watchers) ServerPlayNetworking.send(watcher, payload);
    }

    public static java.util.List<Integer> flagsFor(BodySnapshot snapshot) {
        var list = new java.util.ArrayList<Integer>(6);
        for (var p : snapshot.parts()) {
            int f = 0;
            if (p.openWound()) f |= MedicalVisualPayload.FLAG_OPEN_WOUND;
            if (p.bleeding() > 0.002f) f |= MedicalVisualPayload.FLAG_BLEEDING;
            if (p.burn() >= 0.25f) f |= MedicalVisualPayload.FLAG_BURN;
            if (p.bandaged()) f |= MedicalVisualPayload.FLAG_BANDAGED;
            if (p.bandaged() && (p.bandageSoak() >= 0.12f || p.bleeding() > 0.002f)) f |= MedicalVisualPayload.FLAG_BANDAGE_SOAKED;
            if (p.bandaged() && p.bandageSoak() >= 0.50f) f |= MedicalVisualPayload.FLAG_BANDAGE_HEAVY_SOAK;
            if (p.splinted()) f |= MedicalVisualPayload.FLAG_SPLINTED;
            if (p.tourniquet()) f |= MedicalVisualPayload.FLAG_TOURNIQUET;
            if (p.amputated()) f |= MedicalVisualPayload.FLAG_AMPUTATED;
            if (!p.limb().equals(io.github.safedecimal.decayingaftermath.medical.LimbState.HEALTHY))
                f |= p.limb().packed() << 9;
            list.add(f);
        }
        return java.util.List.copyOf(list);
    }
}
