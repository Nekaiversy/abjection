package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.server.ServerSurvivalEnvironment;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Exercise real light propagation, collision shapes and hostile detection in a disposable room. */
public final class ShelterClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            var server = world.getServer();
            server.runCommand("difficulty normal");
            server.runCommand("time set midnight");
            server.runCommand("execute at @p run fill ~-3 199 ~-3 ~3 203 ~3 minecraft:stone hollow");
            server.runCommand("execute at @p run tp @p ~ 200 ~");
            server.runCommand("execute at @p run setblock ~3 201 ~ minecraft:glass");
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                door(player, false);
                var zombie = new Zombie(player.level());
                zombie.setNoAi(true);
                zombie.setNoGravity(true);
                zombie.setPos(player.getX() + 4, player.getY(), player.getZ());
                if (!player.level().addFreshEntity(zombie)) throw new AssertionError("Zombie spawn failed");
            });
            context.waitTicks(25);
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                check(player, "closed door and window", 0, false);
                var zombie = player.level().getEntitiesOfClass(Zombie.class, player.getBoundingBox().inflate(6)).getFirst();
                zombie.setPos(player.getX() + 1, player.getY(), player.getZ());
                check(player, "zombie inside", 1, true);
                zombie.setPos(player.getX() + 4, player.getY(), player.getZ());
                door(player, true);
            });
            context.waitTicks(20);
            server.runOnServer(s -> check(s.getPlayerList().getPlayers().getFirst(), "open door", 1, true));
            server.runCommand("execute at @p run setblock ~-1 200 ~ minecraft:candle[lit=true]");
            context.waitTicks(20);
            server.runOnServer(s -> {
                var player = s.getPlayerList().getPlayers().getFirst();
                check(player, "candle", 1, false);
                if (ServerSurvivalEnvironment.sample(player, 0).lightLevel() > 4)
                    throw new AssertionError("Expected only dim light");
            });
            System.out.println("SHELTER_NATIVE_PASS: closed door, glass, zombie inside, open door, candle");
        }
    }

    private static void door(ServerPlayer player, boolean open) {
        var pos = player.blockPosition().offset(0, 0, 3);
        var state = Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, open);
        player.level().setBlock(pos, state, 2);
        player.level().setBlock(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 2);
    }

    private static void check(ServerPlayer player, String label, int threats, boolean exposed) {
        var env = ServerSurvivalEnvironment.sample(player, 0);
        if (env.hostileMobsNearby() != threats || env.exposedToDarkness() != exposed)
            throw new AssertionError(label + " at " + player.blockPosition() + " " + env);
    }
}
