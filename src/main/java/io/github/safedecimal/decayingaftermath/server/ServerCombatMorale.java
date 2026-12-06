package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.CombatConfidencePolicy;
import io.github.safedecimal.decayingaftermath.medical.SurvivalConfig;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;

/** Server-owned confidence from defeating monsters, never from harming players or passive animals. */
public final class ServerCombatMorale {
    private ServerCombatMorale() {}

    static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register(ServerCombatMorale::afterDeath);
    }

    private static void afterDeath(LivingEntity victim, DamageSource source) {
        if (!(victim instanceof Mob)
                || (!(victim instanceof Enemy) && victim.getType().getCategory() != MobCategory.MONSTER)
                || !(source.getEntity() instanceof ServerPlayer player)
                || player.isCreative() || player.isSpectator()
                || !SurvivalConfig.get().mentalHealth || !ServerMedicalSystem.canAct(player)) return;

        var body = ServerMedicalSystem.get(player);
        if (body.survival().mental().noteMonsterKill(isDarkNight(player), body.profile(),
                CombatConfidencePolicy.suffering(body.snapshot()))) {
            MedicalNetwork.thought(player, "abjection.thought.nyctophobia_overcome");
        }
        ServerMedicalSystem.syncNow(player);
    }

    static void observeSuffering(BodyModel body) {
        if (SurvivalConfig.get().mentalHealth)
            body.survival().mental().observeCombatSuffering(CombatConfidencePolicy.suffering(body.snapshot()));
    }

    private static boolean isDarkNight(ServerPlayer player) {
        var level = player.level();
        var dimension = level.dimensionType();
        BlockPos eyes = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        return isDarkNight(dimension.hasSkyLight(), dimension.hasFixedTime(),
                level.getDefaultClockTime(), level.getMaxLocalRawBrightness(eyes));
    }

    static boolean isDarkNight(boolean skyLight, boolean fixedTime, long clock, int localLight) {
        long time = Math.floorMod(clock, 24000L);
        return skyLight && !fixedTime && time >= 13000 && time < 23000 && localLight <= 4;
    }
}
