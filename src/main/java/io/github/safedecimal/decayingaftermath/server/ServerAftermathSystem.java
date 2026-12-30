package io.github.safedecimal.decayingaftermath.server;

import io.github.safedecimal.decayingaftermath.afterlife.AshPlain;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy.Phase;
import io.github.safedecimal.decayingaftermath.medical.BodyModel;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.MedicalPhysiology;
import io.github.safedecimal.decayingaftermath.medical.SurvivalConfig;
import io.github.safedecimal.decayingaftermath.network.AftermathPayload;
import io.github.safedecimal.decayingaftermath.network.DeathBlackoutPayload;
import io.github.safedecimal.decayingaftermath.network.DefibNetwork;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import com.google.common.collect.MapMaker;
import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** One vanilla death, one replacement player and one reserve. Never respawn again to leave the plain. */
public final class ServerAftermathSystem {
    private static final String SAVE_KEY="abjection_afterlife";
    private static final AttachmentType<Boolean> NEXT_SURPRISE=AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("abjection","next_death_surprise"),b->b.persistent(Codec.BOOL).copyOnDeath());
    // Entity.hashCode() uses the network ID. Vanilla replaces that ID *after* COPY_FROM.
    // Guava weak keys use object identity, so the session survives the ID change, stays
    // available for the LEAVE save and cannot be inherited by another login or world.
    private static final Map<ServerPlayer,Session> SESSIONS=new MapMaker().weakKeys().makeMap();
    private static final Map<ServerPlayer,Float> LIVE_MOOD=new MapMaker().weakKeys().makeMap();
    private static boolean registered;
    private static final class Session {
        final long token;
        final ResourceKey<Level> dimension;
        final Vec3 anchor;
        final float yaw;
        final int corpseId;
        final GameType returnMode;
        final boolean depression, hardcore;
        Phase phase;
        int remainingTicks;
        boolean pendingRespawn, finishing;
        long blackoutStartNanos;
        boolean audioFinished, surprise;
        AfterlifeInventory reserve;
        BodyModel memory;

        Session(long token,ResourceKey<Level> dimension,Vec3 anchor,float yaw,int corpseId,GameType returnMode,
                boolean depression,boolean hardcore,Phase phase,int ticks,boolean pending) {
            this.token=token; this.dimension=dimension; this.anchor=anchor; this.yaw=yaw;
            this.corpseId=corpseId; this.returnMode=returnMode;
            this.depression=depression; this.hardcore=hardcore; this.phase=phase;
            remainingTicks=ticks; pendingRespawn=pending;
        }
        void isolate(ServerPlayer player,ServerPlayer old) {
            if (reserve==null) reserve=AfterlifeInventory.capture(player,old);
            if (memory==null) memory=ServerMedicalSystem.get(player);
            ((ServerBodyOwner)(Object)player).decayingAftermath$setBody(new BodyModel());
            AfterlifeInventory.isolate(player);
        }
    }
    private ServerAftermathSystem() {}

    public static void register() {
        if (registered) return;
        registered=true;
        PayloadTypeRegistry.clientboundPlay().register(AftermathPayload.TYPE,AftermathPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(DeathBlackoutPayload.TYPE,DeathBlackoutPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DeathBlackoutPayload.TYPE,DeathBlackoutPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DeathBlackoutPayload.TYPE,(p,ctx)->ctx.server().execute(()->{
            Session session=SESSIONS.get(ctx.player());
            if(session!=null && session.pendingRespawn && session.token==p.token()) session.audioFinished=true;
        }));
        ServerTickEvents.END_SERVER_TICK.register(ServerAftermathSystem::tick);
        ServerPlayerEvents.JOIN.register(player -> {
            Session session=SESSIONS.get(player);
            if (session!=null && session.pendingRespawn) {
                beginBlackout(player,session);
                return;
            }
            if (session!=null) {
                session.isolate(player,player);
                enforce(player,session);
                AfterlifeInventory.sync(player);
                ServerMedicalSystem.syncNow(player);
            }
            sync(player,session);
        });
        ServerPlayerEvents.COPY_FROM.register((old,player,alive) -> {
            Session session=SESSIONS.remove(old);
            if(session==null || session.finishing) return;
            SESSIONS.put(player,session);
            session.pendingRespawn=false;
            // The medical COPY_FROM listener has counted the death exactly once.
            session.isolate(player,old);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old,player,alive) -> {
            Session session=SESSIONS.get(player);
            if(session==null) return;
            rebindConnection(player);
            AfterlifeInventory.isolate(player);
            ServerMedicalSystem.restoreAfterDeath(player);
            enforce(player,session);
            AfterlifeInventory.sync(player);
            sync(player,session);
            sendHealth(player);
        });
        ServerPlayerEvents.LEAVE.register(LIVE_MOOD::remove);
        ServerLifecycleEvents.SERVER_STOPPED.register(server->{SESSIONS.clear(); LIVE_MOOD.clear();});
    }

    public static Phase phase(ServerPlayer player) {
        Session session=SESSIONS.get(player);
        if(session==null || session.finishing) return Phase.INACTIVE;
        return session.pendingRespawn?Phase.BLACKOUT:session.phase;
    }
    public static boolean active(ServerPlayer player) { return phase(player)!=Phase.INACTIVE; }
    public static boolean canMove(ServerPlayer player) {
        Session session=SESSIONS.get(player);
        return session!=null && !session.pendingRespawn && session.phase.free() && player.isAlive();
    }
    public static int remainingTicks(ServerPlayer player) {
        Session session=SESSIONS.get(player);
        return session==null?0:session.remainingTicks;
    }
    static BodyModel persistentBody(ServerPlayer player) {
        Session session=SESSIONS.get(player);
        return session!=null && session.memory!=null?session.memory:ServerMedicalSystem.get(player);
    }
    public static void rememberMood(ServerPlayer player,BodySnapshot body) {
        if(body.mode()!=BodySnapshot.Mode.DEAD && !active(player))
            LIVE_MOOD.put(player,MedicalPhysiology.mood(body)*100);
    }
    static void armSurprise(ServerPlayer player) { player.setAttached(NEXT_SURPRISE,true); }
    public static boolean surpriseArmed(ServerPlayer player) { return player.getAttachedOrElse(NEXT_SURPRISE,false); }

    public static void onDeath(ServerPlayer player,boolean lastLife) {
        if(player.isAlive() || active(player)) return;
        float mood=LIVE_MOOD.getOrDefault(player,MedicalPhysiology.mood(ServerMedicalSystem.get(player).snapshot())*100);
        boolean depression=AftermathPolicy.fromMood(mood)==AftermathPolicy.Cause.SEVERE_DEPRESSION;
        LIVE_MOOD.remove(player);
        var server=player.level().getServer();
        Session session=new Session(UUID.randomUUID().getMostSignificantBits(),player.level().dimension(),
                player.position(),player.getYRot(),player.getId(),player.gameMode(),depression,
                server.getWorldData().isHardcore() && !ServerLifeSystem.enabled(server),
                lastLife?Phase.DEPARTURE:Phase.WALK,lastLife?AftermathPolicy.DEPARTURE_TICKS:
                        AftermathPolicy.checkedSeconds(SurvivalConfig.get().deathAftermathSeconds)*20,true);
        // Consume only after all death vetoes. Save the result, so rejoining never rerolls it.
        session.surprise=Boolean.TRUE.equals(player.removeAttached(NEXT_SURPRISE))
                || player.getRandom().nextInt(AftermathPolicy.SURPRISE_ODDS)==0;
        SESSIONS.put(player,session);
        MedicalNetwork.cancelProcedures(player);
        DefibNetwork.cancelFor(player);
        beginBlackout(player,session);
    }

    private static void beginBlackout(ServerPlayer player,Session session) {
        // Keep the destination phase and its entire timer in the saved session.
        // Older clients cannot render the blackout or acknowledge the cue.
        if(ServerPlayNetworking.canSend(player,DeathBlackoutPayload.TYPE)) {
            session.blackoutStartNanos=System.nanoTime();
            ServerPlayNetworking.send(player,new DeathBlackoutPayload(session.token,session.surprise));
        } else sync(player,session);
    }

    /** Redirect the first spawn itself. A real respawn anchor is charged only on the return trip. */
    public static TeleportTransition destination(ServerPlayer player,TeleportTransition.PostTeleportTransition post) {
        Session session=SESSIONS.get(player);
        if(session==null || !session.pendingRespawn || !session.phase.inAsh()) return null;
        var level=player.level().getServer().getLevel(AshPlain.LEVEL);
        if(level==null) return null;
        return new TeleportTransition(level,AshPlain.arrival(session.token),Vec3.ZERO,0,8,post);
    }

    private static ServerPlayer respawn(ServerPlayer player,Session session) {
        if (!session.pendingRespawn && player.isAlive()) return player;
        session.pendingRespawn=true;
        return player.level().getServer().getPlayerList().respawn(player,false,Entity.RemovalReason.KILLED);
    }

    private static void tick(MinecraftServer server) {
        if(SESSIONS.isEmpty()) return;
        for(var old:new ArrayList<>(server.getPlayerList().getPlayers())) {
            Session session=SESSIONS.get(old);
            if(session==null || session.finishing) continue;
            if(session.pendingRespawn && session.blackoutStartNanos!=0 &&
                    !AftermathPolicy.blackoutComplete((System.nanoTime()-session.blackoutStartNanos)/1_000_000,
                            session.audioFinished)) continue;
            ServerPlayer player=respawn(old,session);
            boolean exhausted=ServerLifeSystem.exhausted(player);
            if(session.phase.finalLife() && !exhausted) {
                // The life ledger processes offline grants and mode shutdowns on
                // the first tick back. Let it restore the saved game mode and
                // reserve together, without running a second medical reset.
                if(!ServerLifeSystem.hasPendingRelease(player)) finish(player,session,true);
                continue;
            }
            if(session.phase==Phase.WALK && exhausted) {
                session.phase=Phase.DEPARTURE;
                session.remainingTicks=AftermathPolicy.DEPARTURE_TICKS;
                move(player,server.getLevel(AshPlain.LEVEL),AshPlain.arrival(session.token),0,8);
                sync(player,session);
            }
            if(session.phase.inAsh() && server.getLevel(AshPlain.LEVEL)==null) {
                // A removed data pack must never strand the player or destroy the reserve.
                if(exhausted) enterOverworld(player,session); else finish(player,session,true);
                continue;
            }
            enforce(player,session);
            if(session.phase==Phase.SPIRIT || !player.connection.hasClientLoaded()) continue;
            if (--session.remainingTicks>0) {
                if(session.remainingTicks%(session.phase.cinematic()?5:20)==0) sync(player,session);
                continue;
            }
            switch(session.phase) {
                case WALK -> finish(player,session,true);
                case DEPARTURE -> enterOverworld(player,session);
                case THOUGHT -> {
                    session.phase=Phase.SPIRIT;
                    sync(player,session);
                }
                default -> {}
            }
        }
    }

    private static void enforce(ServerPlayer player,Session session) {
        GameType mode=session.phase==Phase.WALK?GameType.ADVENTURE:GameType.SPECTATOR;
        if(player.gameMode()!=mode) player.setGameMode(mode);
        if(player.getCamera()!=player) player.setCamera(player);
        if(player.isPassenger()) player.stopRiding();
        if(player.isUsingItem()) player.stopUsingItem();
        if(player.containerMenu!=player.inventoryMenu) player.closeContainer();
        AfterlifeInventory.isolate(player);
        player.clearFire();
        player.setTicksFrozen(0);
        player.setAirSupply(player.getMaxAirSupply());
        player.resetFallDistance();
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5);
        if(session.phase.cinematic()) {
            player.setLastClientInput(Input.EMPTY);
            player.setDeltaMovement(Vec3.ZERO);
            player.setSprinting(false);
        }
        if(session.phase.inAsh()) {
            Vec3 start=AshPlain.arrival(session.token);
            if(!AshPlain.contains(player.level()) || player.getY()<1 || player.getY()>128
                    || session.phase==Phase.DEPARTURE && player.position().distanceToSqr(start)>.01)
                move(player,player.level().getServer().getLevel(AshPlain.LEVEL),start,0,8);
        } else if (!Level.OVERWORLD.equals(player.level().dimension())) {
            toSky(player,session);
        }
    }

    private static void move(ServerPlayer player,ServerLevel level,Vec3 at,float yaw,float pitch) {
        if(level==null) return;
        player.teleportTo(level,at.x,at.y,at.z,Set.of(),yaw,pitch,false);
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
    }
    private static void toSky(ServerPlayer player,Session session) {
        var sky=player.level().getServer().overworld();
        var at=Level.OVERWORLD.equals(session.dimension)?session.anchor:Vec3.atCenterOf(sky.getRespawnData().pos());
        int y=sky.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                (int)Math.floor(at.x),(int)Math.floor(at.z));
        move(player,sky,new Vec3(at.x,Math.min(sky.getMaxY()-2,Math.max(y,at.y)+9),at.z),session.yaw,32);
    }
    private static void enterOverworld(ServerPlayer player,Session session) {
        RagWorld.endDeath(player,session.corpseId);
        session.phase=Phase.THOUGHT;
        session.remainingTicks=AftermathPolicy.THOUGHT_TICKS;
        player.setGameMode(GameType.SPECTATOR);
        toSky(player,session);
        sync(player,session);
    }

    /** Administrative zero lives or migration of an old eliminated spectator. No fictional extra death. */
    static void spirit(ServerPlayer player,int mode) {
        if(active(player)) return;
        Session session=new Session(UUID.randomUUID().getMostSignificantBits(),player.level().dimension(),
                player.position(),player.getYRot(),-1,GameType.byId(mode),false,false,Phase.SPIRIT,0,false);
        SESSIONS.put(player,session);
        player.closeContainer();
        session.isolate(player,player);
        toSky(player,session);
        enforce(player,session);
        AfterlifeInventory.sync(player);
        ServerMedicalSystem.syncNow(player);
        sync(player,session);
    }

    /** A normal admin revive returns to the body. Released spirits need a safe living spawn. */
    public static ServerPlayer reviveNow(ServerPlayer player) {
        Session session=SESSIONS.get(player);
        if(session==null || session.finishing) return null;
        if(ServerLifeSystem.exhausted(player)) return player;
        player=respawn(player,session);
        finish(player,session,session.phase.finalLife());
        return player;
    }
    private static void finish(ServerPlayer player,Session session,boolean atSpawn) {
        session.finishing=true;
        RagWorld.endDeath(player,session.corpseId);
        player.setCamera(player);
        player.setLastClientInput(Input.EMPTY);
        var level=player.level().getServer().getLevel(session.dimension);
        if(atSpawn || level==null || AshPlain.contains(level)) {
            // An operator setting the life count to zero does not cause a death.
            boolean consumeAnchor=!session.hardcore && session.corpseId!=-1;
            var spawn=player.findRespawnPositionAndUseSpawnBlock(consumeAnchor,TeleportTransition.DO_NOTHING);
            move(player,spawn.newLevel(),spawn.position(),spawn.yRot(),spawn.xRot());
        } else move(player,level,session.anchor,session.yaw,0);
        SESSIONS.remove(player);
        LIVE_MOOD.remove(player);
        if(session.memory!=null) ((ServerBodyOwner)(Object)player).decayingAftermath$setBody(session.memory);
        ServerMedicalSystem.restoreAfterDeath(player);
        player.setGameMode(GameType.byId(AftermathPolicy.returnGameModeId(session.returnMode.getId(),session.hardcore)));
        if(session.reserve!=null) session.reserve.restore(player);
        player.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.CHANGE_GAME_MODE,player.gameMode().getId()));
        sendHealth(player);
        sync(player,null);
        player.connection.send(new ClientboundSetCameraPacket(player));
    }
    static void rebindConnection(ServerPlayer player) {
        player.connection.player=player;
        player.connection.resetPosition();
        ((io.github.safedecimal.decayingaftermath.mixin.AftermathConnectionAccessor)(Object)player.connection)
                .decayingAftermath$restartAfterRespawn();
    }
    private static void sendHealth(ServerPlayer player) {
        player.connection.send(new ClientboundSetHealthPacket(player.getHealth(),
                player.getFoodData().getFoodLevel(),player.getFoodData().getSaturationLevel()));
    }
    private static void sync(ServerPlayer player,Session session) {
        if(ServerPlayNetworking.canSend(player,AftermathPayload.TYPE))
            ServerPlayNetworking.send(player,session==null?AftermathPayload.NONE:
                    new AftermathPayload(session.phase,session.depression,session.remainingTicks,session.token));
    }

    public static void save(ServerPlayer player,ValueOutput output) {
        Session session=SESSIONS.get(player);
        if(session==null || session.finishing) return;
        ValueOutput node=output.child(SAVE_KEY);
        node.putLong("token",session.token); node.putString("dimension",session.dimension.identifier().toString());
        node.putDouble("x",session.anchor.x); node.putDouble("y",session.anchor.y); node.putDouble("z",session.anchor.z);
        node.putFloat("yaw",session.yaw); node.putInt("corpse_id",session.corpseId);
        node.putInt("return_mode",session.returnMode.getId()); node.putBoolean("depression",session.depression);
        node.putBoolean("hardcore",session.hardcore); node.putInt("remaining_ticks",session.remainingTicks);
        node.putString("phase",session.phase.name());
        node.putBoolean("pending",session.pendingRespawn);
        if(session.pendingRespawn) node.putBoolean("surprise",session.surprise);
        if(session.reserve!=null) session.reserve.save(node.child("reserve"));
    }
    public static void load(ServerPlayer player,ValueInput input) {
        var child=input.child(SAVE_KEY);
        if(child.isEmpty()) child=input.child("decaying_aftermath_afterlife");
        child.ifPresent(node->{
            int remaining=node.getIntOr("remaining_ticks",0);
            Identifier dimension=Identifier.tryParse(node.getStringOr("dimension","minecraft:overworld"));
            double x=node.getDoubleOr("x",0),y=node.getDoubleOr("y",64),z=node.getDoubleOr("z",0);
            float yaw=node.getFloatOr("yaw",0);
            Phase phase;
            try { phase=Phase.valueOf(node.getStringOr("phase","WALK")); }
            catch(IllegalArgumentException ignored) { phase=Phase.WALK; }
            if(phase==Phase.INACTIVE || phase==Phase.BLACKOUT || remaining<0 || remaining>72000 || dimension==null
                    || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(yaw)) return;
            var session=new Session(node.getLongOr("token",0),ResourceKey.create(Registries.DIMENSION,dimension),
                    new Vec3(x,y,z),yaw,node.getIntOr("corpse_id",-1),GameType.byId(node.getIntOr("return_mode",0)),
                    node.getBooleanOr("depression",false),node.getBooleanOr("hardcore",false),phase,remaining,
                    node.getBooleanOr("pending",!player.isAlive()));
            session.surprise=node.getBooleanOr("surprise",false);
            session.reserve=node.child("reserve").map(AfterlifeInventory::read).orElse(null);
            if(!session.pendingRespawn) {
                session.memory=ServerMedicalSystem.get(player);
                ((ServerBodyOwner)(Object)player).decayingAftermath$setBody(new BodyModel());
            }
            SESSIONS.put(player,session);
        });
    }
}
