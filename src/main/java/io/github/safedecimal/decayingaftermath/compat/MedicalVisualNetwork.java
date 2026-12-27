package io.github.safedecimal.decayingaftermath.compat;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;

/** Optional cosmetic receivers are discovered with canSend; no native mod dependency is required. */
public final class MedicalVisualNetwork {
    // Tracking clients only need a rounded, non-persistent gauge. Never publish the medical chart.
    private static final AttachmentType<Integer> CONDITION = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("abjection", "visible_condition"),
            b -> b.syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    private static boolean registered;
    private MedicalVisualNetwork() {}
    public static void register() {
        if (registered) return;
        registered = true;
        PayloadTypeRegistry.clientboundPlay().register(MedicalVisualPayload.TYPE, MedicalVisualPayload.CODEC);
    }
    public static void sync(ServerPlayer victim, BodySnapshot snapshot) {
        if (victim.getId() < 0) return;
        int percent = snapshot.mode() == BodySnapshot.Mode.DEAD ? 0 : Math.round(snapshot.condition() * 100);
        if (victim.getAttachedOrElse(CONDITION, -1) != percent) victim.setAttached(CONDITION, percent);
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

    public static float visibleHealth(LivingEntity target, float vanilla) {
        if (!(target instanceof Player player) || !player.isAlive() || player.isCreative() || player.isSpectator())
            return vanilla;
        return displayHealth(player.getAttachedOrElse(CONDITION, -1), player.getMaxHealth(), vanilla);
    }

    static float displayHealth(int percent, float max, float vanilla) {
        if (percent < 0 || percent > 100 || !Float.isFinite(max) || max <= 0) return vanilla;
        return Math.min(max, Math.max(1, max * (percent / 100f)));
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
