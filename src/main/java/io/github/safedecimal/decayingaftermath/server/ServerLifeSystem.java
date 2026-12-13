package io.github.safedecimal.decayingaftermath.server;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import net.minecraft.commands.arguments.IntegerArgument;
import io.github.safedecimal.decayingaftermath.network.LifeChoicePayload;
import io.github.safedecimal.decayingaftermath.network.LifeStatePayload;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import io.github.safedecimal.decayingaftermath.medical.BerserkEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

/** Global, persistent, server-authoritative life mode; integrated/LAN worlds never ban. */
public final class ServerLifeSystem {
    private static final String BAN_REASON = "Abjection: all lives lost. /pardon to restore access.";
    private static final Map<MinecraftServer, World> WORLDS = new WeakHashMap<>();
    private static final class World {
        LifeLedger data = new LifeLedger();
        final Path path;
        final Set<UUID> deaths = new HashSet<>();
        final Map<UUID, Long> pending = new HashMap<>(), setups = new HashMap<>();
        World(MinecraftServer server) {
            path = server.getWorldPath(LevelResource.DATA).resolve("abjection-lives.json");
            try { if (Files.exists(path)) data = LifeLedger.read(JsonParser.parseString(Files.readString(path)).getAsJsonObject()); }
            catch (Exception ex) { throw new IllegalStateException("Cannot read life ledger; refusing to erase existing lives: " + path, ex); }
        }
        void save() {
            try {
                Files.createDirectories(path.getParent()); Path temp = path.resolveSibling(path.getFileName()+".tmp");
                Files.writeString(temp,new GsonBuilder().setPrettyPrinting().create().toJson(data.json())+"\n",StandardCharsets.UTF_8);
                try { Files.move(temp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
                catch (AtomicMoveNotSupportedException ex) { Files.move(temp,path,StandardCopyOption.REPLACE_EXISTING); }
            } catch (Exception ex) { throw new IllegalStateException("Cannot persist life ledger: "+path,ex); }
        }
    }
    private ServerLifeSystem() {}
    private static World world(MinecraftServer server) { return WORLDS.computeIfAbsent(server,World::new); }
    private static MinecraftServer server(ServerPlayer player) { return player.level().getServer(); }
    private static NameAndId identity(ServerPlayer p) { return new NameAndId(p.getUUID(),p.getPlainTextName()); }
    private static boolean operator(ServerPlayer p) { return server(p).getPlayerList().isOp(identity(p)); }
    private static boolean mayConfigure(ServerPlayer p) {
        return Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)).test(p.createCommandSourceStack());
    }
    public static boolean exhausted(ServerPlayer p) {
        var d = world(server(p)).data; return d.enabled && d.player(p.getUUID()).remaining == 0;
    }
    public static boolean enabled(MinecraftServer server) { return world(server).data.enabled; }
    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(LifeStatePayload.TYPE,LifeStatePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(LifeChoicePayload.TYPE,LifeChoicePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LifeChoicePayload.TYPE,(packet,ctx) -> ctx.server().execute(() -> {
            ServerPlayer p=ctx.player(); World w=world(ctx.server());
            if (!mayConfigure(p) || w.data.enabled || !Objects.equals(w.setups.get(p.getUUID()),packet.revision())) return;
            if (packet.lives()==0) { w.setups.remove(p.getUUID()); return; }
            if (packet.lives()<1 || packet.lives()>100) return;
            w.setups.clear(); w.data.enabled=true; w.data.initial=packet.lives(); w.data.players.clear(); w.data.revision++;
            for (ServerPlayer online:ctx.server().getPlayerList().getPlayers()) remember(w,online);
            w.save(); broadcast(ctx.server(),2);
        }));
        ServerLifecycleEvents.SERVER_STARTED.register(ServerLifeSystem::world);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{World w=WORLDS.remove(s);if(w!=null)w.save();});
        ServerPlayerEvents.JOIN.register(p -> {
            World w=world(server(p)); boolean changed=false;
            if(w.data.enabled) {
                var e=remember(w,p);
                // Vanilla /pardon is the explicit dedicated-server escape hatch requested by the operator.
                if(e.remaining==0 && e.ownedBan && !server(p).getPlayerList().getBans().isBanned(identity(p))) {
                    e.remaining=e.capacity=w.data.initial; e.ownedBan=false;
                    w.data.released.put(p.getUUID(),e.returnMode);
                }
                changed=true;
            }
            if(w.data.player(p.getUUID()).berserkTicks==0&&p.hasEffect(BerserkEffects.MAXIMUM)){
                p.removeEffect(BerserkEffects.MAXIMUM);p.removeEffect(MobEffects.NIGHT_VISION);
            }
            if(changed)w.save(); sync(p,0,w.data.revision);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((old,p,alive) -> {world(server(p)).deaths.remove(p.getUUID());sync(p,0,world(server(p)).data.revision);});
        ServerPlayerEvents.LEAVE.register(p -> {
            World w=world(server(p));w.setups.remove(p.getUUID());w.deaths.remove(p.getUUID());
            w.save();
            if(w.data.enabled && exhausted(p) && server(p).isDedicatedServer() && !operator(p)) ban(p,w);
            w.pending.remove(p.getUUID());
        });
        ServerTickEvents.END_SERVER_TICK.register(ServerLifeSystem::tick);
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment) -> dispatcher.register(buildCommand()));
    }
    /** Build without installing lifecycle/network handlers, so startup argument compatibility can be verified. */
    static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> buildCommand() {
        var root=Commands.literal("modelifes").requires(Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER)))
                .executes(ctx -> {
                    ServerPlayer p=ctx.getSource().getPlayerOrException();World w=world(server(p));
                    if(w.data.enabled) {ctx.getSource().sendFailure(Component.translatable("abjection.lives.already"));return 0;}
                    long token=java.util.concurrent.ThreadLocalRandom.current().nextLong(); w.setups.put(p.getUUID(),token);sync(p,1,token);return 1;
                });
        root.then(Commands.literal("off").executes(ctx -> disable(ctx.getSource())));
        for(String action:List.of("activate","reset")){
            root.then(Commands.literal("berserk").then(Commands.literal(action)
                    .executes(ctx->berserkCommand(ctx.getSource(),List.of(identity(ctx.getSource().getPlayerOrException())),action))
                    .then(Commands.argument("targets",GameProfileArgument.gameProfile())
                            .executes(ctx->berserkCommand(ctx.getSource(),GameProfileArgument.getGameProfiles(ctx,"targets"),action)))));
        }
        root.then(Commands.literal("status").executes(ctx -> {
            var d=world(ctx.getSource().getServer()).data;
            ctx.getSource().sendSuccess(() -> Component.translatable("abjection.lives.status",d.enabled,d.initial),false); return 1;
        }));
        for(String action:List.of("set","add","remove","revive")) {
            root.then(Commands.literal(action)
                    .then(Commands.argument("count",IntegerArgument.integer(action.equals("revive")?1:0,100))
                            .executes(ctx -> change(ctx.getSource(),List.of(identity(ctx.getSource().getPlayerOrException())),action,IntegerArgument.getInteger(ctx,"count"))))
                    .then(Commands.argument("targets",GameProfileArgument.gameProfile())
                            .then(Commands.argument("count",IntegerArgument.integer(action.equals("revive")?1:0,100))
                                    .executes(ctx -> change(ctx.getSource(),GameProfileArgument.getGameProfiles(ctx,"targets"),action,IntegerArgument.getInteger(ctx,"count"))))));
        }
        return root;
    }
    private static LifeLedger.Entry remember(World w,ServerPlayer p) {
        var e=w.data.player(p.getUUID()); e.name=p.getPlainTextName(); return e;
    }
    public static boolean berserkActive(ServerPlayer p){return world(server(p)).data.player(p.getUUID()).berserkTicks>0;}
    public static boolean tryRefuseDeath(ServerPlayer p){
        World w=world(server(p));var e=remember(w,p);
        if(((ServerBodyOwner)(Object)p).decayingAftermath$isVanillaDead())return false;
        if(!w.data.enabled||e.remaining!=1||e.refusalUsed||e.berserkTicks>0||p.isCreative()||p.isSpectator())return false;
        if(!p.getRandom().nextBoolean())return false;
        activateBerserk(p,w,e);return true;
    }
    private static void activateBerserk(ServerPlayer p,World w,LifeLedger.Entry e){
        e.refusalUsed=true;e.berserkTicks=BerserkEffects.DURATION;e.adrenalineCrashTicks=0;
        w.pending.remove(p.getUUID());w.deaths.remove(p.getUUID());
        ServerSuicideSystem.cancel(p);p.closeContainer();p.stopUsingItem();
        ServerMedicalSystem.healFully(p);
        p.addEffect(new MobEffectInstance(BerserkEffects.MAXIMUM,e.berserkTicks,0,false,false,true));
        p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,e.berserkTicks,0,false,false,true));
        ServerMedicalSystem.get(p).survival().mental().setBerserkMood(true);
        ServerMedicalSystem.syncNow(p);
        w.data.revision++;w.save();sync(p,5,w.data.revision);
    }
    private static void clearBerserk(ServerPlayer p,LifeLedger.Entry e){
        boolean wasActive=e.berserkTicks>0||(p!=null&&p.hasEffect(BerserkEffects.MAXIMUM));
        e.berserkTicks=e.adrenalineCrashTicks=0;
        if(p!=null){p.removeEffect(BerserkEffects.MAXIMUM);if(wasActive)p.removeEffect(MobEffects.NIGHT_VISION);
            ServerMedicalSystem.get(p).survival().mental().setBerserkMood(false);ServerMedicalSystem.syncNow(p);}
    }
    private static int berserkCommand(CommandSourceStack source,Collection<NameAndId> targets,String action){
        World w=world(source.getServer());int changed=0;
        for(var target:targets){
            var e=w.data.player(target.id());e.name=target.name();var p=source.getServer().getPlayerList().getPlayer(target.id());
            if(action.equals("reset")){clearBerserk(p,e);e.refusalUsed=false;changed++;}
            else if(w.data.enabled&&e.remaining>0&&!e.refusalUsed&&p!=null&&p.isAlive()&&!p.isSpectator()&&!ServerAftermathSystem.active(p)){
                activateBerserk(p,w,e);changed++;
            }
        }
        w.save();int result=changed;
        if(changed==0)source.sendFailure(Component.translatable("abjection.berserk.unavailable"));
        else source.sendSuccess(()->Component.translatable("abjection.berserk."+action,result),true);
        return changed;
    }
    private static void tickBerserk(ServerPlayer p,World w,LifeLedger.Entry e){
        if(e.berserkTicks>0){
            if(!p.isAlive()||p.isSpectator()||ServerAftermathSystem.active(p)){clearBerserk(p,e);w.save();return;}
            int remaining=--e.berserkTicks;
            if(remaining==0){
                p.removeEffect(BerserkEffects.MAXIMUM);p.removeEffect(MobEffects.NIGHT_VISION);
                ServerMedicalSystem.get(p).survival().mental().setBerserkMood(false);
                e.adrenalineCrashTicks=60;p.closeContainer();p.stopUsingItem();
                ServerMedicalSystem.get(p).adrenalineCrash(false);ServerMedicalSystem.syncNow(p);
                sync(p, LifeStatePayload.BERSERK_END, ++w.data.revision);
                w.save();
            } else {
                var effect=p.getEffect(BerserkEffects.MAXIMUM);
                if(effect==null||effect.getDuration()<remaining)
                    p.addEffect(new MobEffectInstance(BerserkEffects.MAXIMUM,remaining,0,false,false,true));
                var night=p.getEffect(MobEffects.NIGHT_VISION);
                if(night==null||night.getDuration()<remaining)
                    p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,remaining,0,false,false,true));
                ServerMedicalSystem.get(p).sustainBerserk();
                if(remaining==200) {
                    p.sendOverlayMessage(Component.translatable("abjection.berserk.warning"));
                    sync(p, LifeStatePayload.BERSERK_WARNING, ++w.data.revision);
                }
                if(remaining%20==0)w.save();
            }
        } else if(e.adrenalineCrashTicks>0){
            if(!p.isAlive()){e.adrenalineCrashTicks=0;w.save();return;}
            boolean sleeping=--e.adrenalineCrashTicks==0;
            ServerMedicalSystem.get(p).adrenalineCrash(sleeping);
            p.setSprinting(false);p.stopUsingItem();ServerMedicalSystem.syncNow(p);
            if(sleeping)w.save();
        }
    }
    public static boolean onDeath(ServerPlayer p) {
        World w=world(server(p));if(!w.data.enabled||p.isAlive())return false;
        var e=remember(w,p);
        if(!w.deaths.add(p.getUUID()))return e.remaining==0;
        if(e.remaining>0) {
            if(e.berserkTicks>0||e.adrenalineCrashTicks>0)clearBerserk(p,e);
            e.returnMode=p.gameMode()==GameType.SPECTATOR?0:p.gameMode().getId();
            w.data.lose(p.getUUID());w.data.revision++;w.save();sync(p,3,w.data.revision);
        }
        if(e.remaining==0)w.pending.put(p.getUUID(),server(p).overworld().getGameTime()+150);
        return e.remaining==0;
    }
    private static void tick(MinecraftServer server) {
        World w=world(server);if(!w.data.enabled&&w.data.released.isEmpty())return;
        for(ServerPlayer original:new ArrayList<>(server.getPlayerList().getPlayers())) {
            ServerPlayer p=original;
            Integer release=w.data.released.remove(p.getUUID());
            if(release!=null) {
                p=ServerMedicalSystem.reviveNow(p);p.setGameMode(GameType.byId(release));
                w.save();sync(p,4,w.data.revision);
            }
            if(!w.data.enabled)continue;
            var e=w.data.player(p.getUUID());
            tickBerserk(p,w,e);
            if(e.remaining==0) {
                if(!p.isAlive()) {p=server.getPlayerList().respawn(p,false,Entity.RemovalReason.KILLED);ServerAftermathSystem.rebindConnection(p);}
                if(ServerAftermathSystem.active(p))ServerAftermathSystem.reviveNow(p);
                if(p.gameMode()!=GameType.SPECTATOR)p.setGameMode(GameType.SPECTATOR);
                // Every tick enforces elimination even after /heal, /revivenow or /gamemode.
                if(server.isDedicatedServer()&&!operator(p)&&server.overworld().getGameTime()>=w.pending.getOrDefault(p.getUUID(),0L)) {
                    ban(p,w);p.connection.disconnect(Component.translatable("abjection.lives.banned"));
                }
            } else if(e.berserkTicks==0&&e.remaining<=3 && server.overworld().getGameTime()%20==0 && p.isAlive() && !p.isSpectator()) {
                ServerMedicalSystem.get(p).survival().mental().applyLifePressure(e.remaining);
            }
        }
    }
    private static void ban(ServerPlayer p,World w) {
        var e=remember(w,p);var bans=server(p).getPlayerList().getBans();
        if(!bans.isBanned(identity(p))) {
            // Persist ownership first so a crash cannot turn this into an unmanageable ban.
            e.ownedBan=true;w.save();bans.add(new UserBanListEntry(identity(p),null,"Abjection",null,BAN_REASON));
        }
    }
    private static void removeOwnedBan(MinecraftServer server,UUID id,LifeLedger.Entry e) {
        if(!e.ownedBan)return;var who=new NameAndId(id,e.name);var bans=server.getPlayerList().getBans();
        var existing=bans.get(who);
        if(existing!=null && BAN_REASON.equals(existing.getReason()))bans.remove(who);
        e.ownedBan=false;
    }
    private static int disable(CommandSourceStack source) {
        MinecraftServer server=source.getServer();World w=world(server);
        w.data.players.forEach((id,e)->{
            clearBerserk(server.getPlayerList().getPlayer(id),e);e.refusalUsed=false;
            removeOwnedBan(server,id,e);if(e.remaining==0)w.data.released.put(id,e.returnMode);
        });
        w.data.enabled=false;w.data.revision++;w.pending.clear();w.setups.clear();w.save();
        for(ServerPlayer p:new ArrayList<>(server.getPlayerList().getPlayers())) {
            Integer mode=w.data.released.remove(p.getUUID());
            if(mode!=null) {p=ServerMedicalSystem.reviveNow(p);p.setGameMode(GameType.byId(mode));}
        }
        w.save();broadcast(server,0);source.sendSuccess(()->Component.translatable("abjection.lives.disabled"),true);return 1;
    }
    private static int change(CommandSourceStack source,Collection<NameAndId> targets,String action,int count) {
        World w=world(source.getServer());if(!w.data.enabled){source.sendFailure(Component.translatable("abjection.lives.inactive"));return 0;}
        for(NameAndId target:targets) {
            ServerPlayer p=source.getServer().getPlayerList().getPlayer(target.id());
            var e=w.data.player(target.id());e.name=target.name();int before=e.remaining;
            if(e.berserkTicks>0||e.adrenalineCrashTicks>0)clearBerserk(p,e);
            e.remaining=Math.clamp(switch(action){case "add"->before+count;case "remove"->before-count;default->count;},0,100);
            e.capacity=action.equals("set")||action.equals("revive")?Math.max(1,e.remaining):Math.max(e.capacity,e.remaining);
            if(e.remaining>0) {
                removeOwnedBan(source.getServer(),target.id(),e);w.pending.remove(target.id());
                if(before==0||action.equals("revive")) {
                    if(p!=null){p=ServerMedicalSystem.reviveNow(p);p.setGameMode(GameType.byId(e.returnMode));}
                    else w.data.released.put(target.id(),e.returnMode);
                }
            } else if(before>0) {
                if(p!=null)e.returnMode=p.gameMode()==GameType.SPECTATOR?0:p.gameMode().getId();
                w.pending.put(target.id(),source.getServer().overworld().getGameTime()+150);
            }
            w.data.revision++;w.save();if(p!=null)sync(p,e.remaining<before?3:4,w.data.revision);
            int amount=e.remaining;
            source.sendSuccess(()->Component.translatable("abjection.lives.changed",Component.literal(target.name()),amount),true);
        }
        return targets.size();
    }
    private static void broadcast(MinecraftServer server,int event) {for(ServerPlayer p:server.getPlayerList().getPlayers())sync(p,event,world(server).data.revision);}
    private static void sync(ServerPlayer p,int event,long revision) {
        if(!ServerPlayNetworking.canSend(p,LifeStatePayload.TYPE))return;var d=world(server(p)).data;var e=d.player(p.getUUID());
        ServerPlayNetworking.send(p,new LifeStatePayload(d.enabled,server(p).isDedicatedServer(),server(p).isDedicatedServer()&&!operator(p),e.remaining,e.capacity,event,revision));
    }
}
