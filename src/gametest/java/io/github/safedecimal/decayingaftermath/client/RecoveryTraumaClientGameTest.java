package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.compat.MedicalCollapsePolicy;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.storage.ServerLevelData;

/** Real player/zombie sources, enemy-visibility mixin and anatomical damage bridge in a disposable world. */
public final class RecoveryTraumaClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runCommand("difficulty normal");
            world.getServer().runCommand("time set midnight");
            context.waitFor(client -> client.player != null && !client.player.isCreative()
                    && client.gui.screen() == null && ClientMedicalState.received());
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var level = player.level();
                var zombie = new Zombie(level);
                zombie.setNoAi(true);
                zombie.setNoGravity(true);
                zombie.setPos(player.getX() + 3, player.getY(), player.getZ());
                if (!level.addFreshEntity(zombie)) throw new AssertionError("Could not spawn real regression zombie");
                try {
                    introBlocksMobAttacksButNotEnvironmentalDamage(player, zombie);
                    introEndsLyingAndTargetable(player, zombie);
                    exactStandingEscapeGrace(player, zombie);
                    acuteDamageUsesOneExternalEvent(player);
                } finally {
                    zombie.discard();
                    ServerMedicalSystem.healFully(player);
                }
            });
            context.waitFor(client -> ClientMedicalState.snapshot().mode() == BodySnapshot.Mode.CONSCIOUS
                    && ClientMedicalState.snapshot().condition() > .99f);
            System.out.println("RECOVERY_TRAUMA_NATIVE_PASS: zombie_intro_target_and_damage_denied;environment_not_invulnerable;"
                    + "intro_exits_lying_targetable;standing_grace_exact40ticks;player_damage_allowed;"
                    + "fall32_recoverable_fall40_fatal;huge_vital_hit_fatal;second_critical_hit_fatal");
        }
    }

    private static void introBlocksMobAttacksButNotEnvironmentalDamage(ServerPlayer player, Zombie zombie) {
        ServerMedicalSystem.healFully(player);
        zombie.setTarget(player);
        float delivered = ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().generic(), 32);
        if (delivered <= 0 || ServerMedicalSystem.get(player).mode() != BodySnapshot.Mode.LAST_STANDING)
            throw new AssertionError("Real damage bridge did not enter Last Standing");
        if (zombie.getTarget() != null || player.canBeSeenAsEnemy())
            throw new AssertionError("Zombie retained/acquired its Last Standing target");
        var before = ServerMedicalSystem.get(player).snapshot();
        player.setInvulnerableTime(0);
        player.hurtServer(player.level(), player.damageSources().mobAttack(zombie), 4);
        sameBody(before, ServerMedicalSystem.get(player).snapshot(), "Native zombie hurt changed protected intro body");
        if (ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().mobAttack(zombie), 4) != 0)
            throw new AssertionError("Last Standing delivered mob damage");
        // An actual new environmental hit is lethal in this already critical state; intro is no godmode.
        ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().generic(), .1f);
        dead(player, "Environmental damage was swallowed during protected intro");
        ServerMedicalSystem.healFully(player);
    }

    private static void introEndsLyingAndTargetable(ServerPlayer player, Zombie zombie) {
        ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().generic(), 32);
        var body = ServerMedicalSystem.get(player);
        for (int tick = 0; tick < BodyModel.LAST_STANDING_TICKS; tick++) body.tick(false, false);
        ServerMedicalSystem.syncNow(player);
        if (body.mode() != BodySnapshot.Mode.UNCONSCIOUS || !body.recoveringAfterLastStand()
                || !MedicalCollapsePolicy.cannotWalk(body.snapshot()))
            throw new AssertionError("The intro/heartbeat boundary stood the player up automatically");
        if (!player.canBeSeenAsEnemy() || ServerMedicalSystem.isCollapsedRagdoll(player))
            throw new AssertionError("Lying post-intro recovery is still hidden from mobs");
        if (ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().mobAttack(zombie), 1) <= 0)
            throw new AssertionError("Mob damage remained blocked after the intro");
        dead(player, "Repeated actual critical damage opened a slow dying countdown");
        ServerMedicalSystem.healFully(player);
    }

    private static void exactStandingEscapeGrace(ServerPlayer player, Zombie zombie) {
        var body = ServerMedicalSystem.get(player);
        body.adminSetMode(BodySnapshot.Mode.UNCONSCIOUS);
        if (!ServerMedicalSystem.isCollapsedRagdoll(player)) throw new AssertionError("Collapse was not tracked");
        body.adminSetMode(BodySnapshot.Mode.CONSCIOUS);
        long start = player.level().getGameTime();
        var time = (ServerLevelData) player.level().getLevelData();
        try {
            if (!ServerMedicalSystem.isCollapsedRagdoll(player) || player.canBeSeenAsEnemy())
                throw new AssertionError("Standing did not arm the escape grace");
            if (ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().mobAttack(zombie), 1) != 0)
                throw new AssertionError("Zombie hit entered the escape window");
            if (ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().generic(), .25f) <= 0)
                throw new AssertionError("Escape grace blocked environmental damage");
            if (ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().playerAttack(player), .25f) <= 0)
                throw new AssertionError("Escape grace blocked player-attributed damage");
            time.setGameTime(start + 39);
            if (player.canBeSeenAsEnemy()
                    || ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().mobAttack(zombie), 1) != 0)
                throw new AssertionError("Escape grace expired before tick40");
            time.setGameTime(start + 40);
            if (!player.canBeSeenAsEnemy()
                    || ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().mobAttack(zombie), 1) <= 0)
                throw new AssertionError("Escape grace lasted longer than exactly40 game ticks");
        } finally {
            ServerMedicalSystem.healFully(player);
            time.setGameTime(start);
        }
    }

    private static void acuteDamageUsesOneExternalEvent(ServerPlayer player) {
        ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().fall(), 32);
        if (ServerMedicalSystem.get(player).mode() == BodySnapshot.Mode.DEAD)
            throw new AssertionError("One recoverable fall was counted as several critical attacks");
        ServerMedicalSystem.healFully(player);
        ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().fall(), 40);
        dead(player, "Catastrophic actual fall did not die immediately");
        ServerMedicalSystem.healFully(player);
        ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().generic(), 60);
        dead(player, "Huge actual torso hit did not die immediately");
        ServerMedicalSystem.healFully(player);
        ServerMedicalSystem.get(player).adminSetMode(BodySnapshot.Mode.DYING);
        ServerMedicalSystem.applyIncomingHit(player, player.level(), player.damageSources().generic(), 1);
        dead(player, "Another actual hit while dying did not end the medical life");
        ServerMedicalSystem.healFully(player);
    }

    private static void dead(ServerPlayer player, String message) {
        var body = ServerMedicalSystem.get(player).snapshot();
        if (body.mode() != BodySnapshot.Mode.DEAD || body.bpm() != 0) throw new AssertionError(message + ": " + body.mode());
    }

    private static void sameBody(BodySnapshot a, BodySnapshot b, String message) {
        if (a.mode() != b.mode() || a.blood() != b.blood() || a.oxygen() != b.oxygen()
                || a.energy() != b.energy() || a.pain() != b.pain() || !java.util.Arrays.equals(a.parts(), b.parts()))
            throw new AssertionError(message);
    }
}
