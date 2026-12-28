package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.medical.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.phys.AABB;

/** Biome/dimension and mental-health environment inputs sampled on the server, never trusted from a client packet. */
public final class ServerSurvivalEnvironment {
    private static final java.util.Map<ServerPlayer, MovementSample> MOVEMENT = new java.util.WeakHashMap<>();
    private record MovementSample(int sprintDistance,int walkDistance,int jumps) {}
    private ServerSurvivalEnvironment(){ }

    public static BodyEnvironment sample(ServerPlayer player,float mass) {
        SurvivalConfig config=SurvivalConfig.get();
        Level level = player.level();
        BlockPos pos = player.blockPosition();
        float ambient=20;
        if(config.temperature) {
            ambient=level.getBiome(pos).value().getBaseTemperature()*25;
            ambient-=Math.max(0,player.getY()-96)*.035f;
            if(Level.NETHER.equals(level.dimension()))ambient=48;
            if(player.isOnFire())ambient=75;
            if(player.isInPowderSnow)ambient=-25;
        }
        float insulation=.05f;
        for(EquipmentSlot slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}) {
            var gear=player.getItemBySlot(slot); if(gear.isEmpty())continue;
            insulation+=gear.is(Items.LEATHER_HELMET)||gear.is(Items.LEATHER_CHESTPLATE)
                    ||gear.is(Items.LEATHER_LEGGINGS)||gear.is(Items.LEATHER_BOOTS)?.18f:.07f;
        }
        // A backpack is attached to the player's back state, never treated as chest armor.
        float backpackBonus=ServerBackpackSystem.hasBackpack(player)?config.backpackCapacityBonus:0;
        float capacity=SurvivalMovementPolicy.carryingCapacityKg(ServerMedicalSystem.get(player).snapshot(),
                config.carryingCapacity,backpackBonus);
        boolean wet=player.isInWater()||level.isRainingAt(pos);
        // Stored breath belongs to vanilla AirSupply; no free recovery once that air is depleted.
        boolean breathable=!player.isUnderWater()||player.getAirSupply()>0;

        // Mental health environmental probes (sampled safely on server)
        BlockPos eyePos = BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        int lightLevel = Math.max(level.getMaxLocalRawBrightness(eyePos), level.getMaxLocalRawBrightness(pos));
        // Dim block light (e.g. a candle) is reassuring even below the night-sky threshold.
        boolean blockLight = level.getBrightness(LightLayer.BLOCK, eyePos) > 0
                || level.getBrightness(LightLayer.BLOCK, pos) > 0;
        int skyLight = level.getBrightness(LightLayer.SKY, eyePos);
        boolean hasSky = level.canSeeSky(eyePos) || skyLight >= 12;
        boolean overworld = Level.OVERWORLD.equals(level.dimension());
        boolean isDay = overworld && level.isBrightOutside();
        boolean daylightSurface = overworld && isDay && hasSky && !level.isThundering() && lightLevel >= 10;
        boolean undergroundCave = (!overworld || (skyLight == 0 && eyePos.getY() < 55)) && lightLevel <= 7;

        boolean nearCampfire = false;
        boolean nearLavaOrFire = player.isOnFire() || player.isInLava();
        boolean naturalGreenery = false;
        float jukeboxMood = 0;

        int minX = pos.getX() - 8, maxX = pos.getX() + 8;
        int minY = pos.getY() - 4, maxY = pos.getY() + 4;
        int minZ = pos.getZ() - 8, maxZ = pos.getZ() + 8;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int bx = minX; bx <= maxX; bx++) {
            for (int by = minY; by <= maxY; by++) {
                for (int bz = minZ; bz <= maxZ; bz++) {
                    cursor.set(bx, by, bz);
                    if (!level.isLoaded(cursor)) continue;
                    var state = level.getBlockState(cursor);
                    var block = state.getBlock();
                    if ((block == Blocks.CAMPFIRE || block == Blocks.SOUL_CAMPFIRE)
                            && state.getValueOrElse(CampfireBlock.LIT, false)
                            && cursor.distSqr(pos) <= 36) {
                        nearCampfire = true;
                        nearLavaOrFire = true;
                    } else if (!nearLavaOrFire && (block == Blocks.LAVA || block == Blocks.FIRE || block == Blocks.SOUL_FIRE)
                            && cursor.distSqr(pos) <= 20) {
                        nearLavaOrFire = true;
                    } else if (block == Blocks.JUKEBOX && level.getBlockEntity(cursor) instanceof JukeboxBlockEntity jukebox) {
                        if (jukebox.getSongPlayer().isPlaying()) {
                            ItemStack disc = jukebox.getTheItem();
                            if (disc.is(Items.MUSIC_DISC_11) || disc.is(Items.MUSIC_DISC_13)) {
                                jukeboxMood = -1.0f;
                            } else if (disc.has(DataComponents.JUKEBOX_PLAYABLE) && jukeboxMood >= 0) {
                                jukeboxMood = 1.0f;
                            }
                        }
                    } else if (!naturalGreenery && (block == Blocks.GRASS_BLOCK || block == Blocks.DANDELION
                            || block == Blocks.POPPY || block == Blocks.SUNFLOWER || block == Blocks.AZURE_BLUET
                            || block == Blocks.CORNFLOWER || block == Blocks.LILY_OF_THE_VALLEY)) {
                        if (cursor.distSqr(pos) <= 25) naturalGreenery = true;
                    }
                }
            }
        }

        AABB mobBox = player.getBoundingBox().inflate(12.0);
        var room = config.mentalHealth ? ShelterProbe.room(player, eyePos) : null;
        int hostileMobs = 0;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, mobBox)) {
            if (!mob.isAlive()) continue;
            if (mob instanceof Enemy || mob.getTarget() == player) {
                if (room != null && !room.contains(mob.blockPosition())
                        && !room.contains(BlockPos.containing(mob.getEyePosition()))) continue;
                hostileMobs++;
                if (hostileMobs >= 4) break;
            }
        }

        int timeSinceRest = Math.max(0, player.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)));
        boolean highAltitude = overworld && (player.getY() >= 120.0 || player.fallDistance >= 5.0);

        boolean sleeping = player.isSleeping() || ServerMedicalSystem.get(player).voluntarySleeping();
        int sprintDistance=player.getStats().getValue(Stats.CUSTOM.get(Stats.SPRINT_ONE_CM));
        int walkDistance=player.getStats().getValue(Stats.CUSTOM.get(Stats.WALK_ONE_CM));
        int jumps=player.getStats().getValue(Stats.CUSTOM.get(Stats.JUMP));
        var previous=MOVEMENT.put(player,new MovementSample(sprintDistance,walkDistance,jumps));
        boolean sprintMoved=previous!=null&&sprintDistance>previous.sprintDistance();
        boolean statMoved=sprintMoved||previous!=null&&walkDistance>previous.walkDistance();
        boolean jumping=previous!=null&&jumps>previous.jumps();
        return new BodyEnvironment(ambient,insulation,wet,breathable,sleeping,player.isSprinting()||sprintMoved,
                !player.isPassenger()&&(statMoved||player.getDeltaMovement().horizontalDistance()>.01
                        ||player.position().subtract(player.oldPosition()).horizontalDistance()>.01),
                config.encumbrance&&!player.isCreative()&&!player.isSpectator()?mass:0,capacity,config.metabolism,config.temperature,
                lightLevel,daylightSurface,nearCampfire,undergroundCave,naturalGreenery,
                hostileMobs,jukeboxMood,timeSinceRest,config.mentalHealth,nearLavaOrFire,highAltitude,jumping,
                blockLight || (room != null && hostileMobs == 0));
    }
}
