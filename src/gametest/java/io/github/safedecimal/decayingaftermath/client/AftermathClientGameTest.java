package io.github.safedecimal.decayingaftermath.client;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.afterlife.AshPlain;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.medical.AftermathPolicy.Phase;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
import io.github.safedecimal.decayingaftermath.server.*;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Exercises the production death hook, respawn packets, walking, renderer, automatic return and lives commands. */
public final class AftermathClientGameTest implements FabricClientGameTest {
    private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }
    private static void command(MinecraftServer server,String command) {
        server.getCommands().performPrefixedCommand(player(server).createCommandSourceStack(),command);
    }
    private static void check(boolean ok,String message) { if(!ok) throw new AssertionError(message); }

    private static void verifySave(ServerPlayer player) {
        var output=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,player.registryAccess());
        player.saveWithoutId(output);
        var tag=output.buildResult();
        var copy=new ServerPlayer(player.level().getServer(),player.level(),
                new GameProfile(UUID.randomUUID(),"AfterlifeSave"),ClientInformation.createDefault());
        ServerMedicalSystem.load(copy,TagValueInput.create(ProblemReporter.DISCARDING,player.registryAccess(),tag));
        check(ServerAftermathSystem.phase(copy)==ServerAftermathSystem.phase(player)
                && ServerAftermathSystem.remainingTicks(copy)==ServerAftermathSystem.remainingTicks(player),
                "Session changed during playerdata load");
        check(copy.getInventory().isEmpty() && ServerMedicalSystem.get(copy).discoveredChemRecipes()==ChemicalRecipeBook.STARTER_MASK,
                "Loaded inventory or progress leaked");
        var second=TagValueOutput.createWithContext(ProblemReporter.DISCARDING,player.registryAccess());
        ServerMedicalSystem.save(copy,second);
        check(tag.getCompoundOrEmpty("abjection_afterlife").equals(second.buildResult().getCompoundOrEmpty("abjection_afterlife")),
                "Reserve or phase changed on save/load/save");
    }

    private static ServerPlayer visitor(ServerPlayer actor) {
        var server=actor.level().getServer();
        var profile=new GameProfile(UUID.randomUUID(),"AshWalker");
        var guest=new ServerPlayer(server,server.overworld(),profile,ClientInformation.createDefault());
        guest.connection=new ServerGamePacketListenerImpl(server,new Connection(PacketFlow.SERVERBOUND),guest,
                CommonListenerCookie.createInitial(profile,false));
        var spawn=guest.level().getRespawnData().pos();
        guest.setPos(spawn.getX()+4.5,spawn.getY()+2,spawn.getZ()+.5);
        actor.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(guest)));
        guest.level().addNewPlayer(guest);
        guest.getInventory().setItem(3,new ItemStack(Items.IRON_NUGGET,11));
        guest.giveExperiencePoints(62);
        ServerMedicalSystem.killMedically(guest,guest.damageSources().genericKill());
        // Resolve a second real death through the respawn hook. The visitor
        // has a test connection, so it needs no second display or account.
        guest=server.getPlayerList().respawn(guest,false,Entity.RemovalReason.KILLED);
        check(guest.level()==actor.level() && ServerAftermathSystem.phase(guest)==Phase.WALK
                && guest.distanceToSqr(actor)<33 && guest.getInventory().isEmpty() && guest.totalExperience==0,
                "Second player did not reach the same clearing with a separate reserve");
        guest.snapTo(actor.getX()+1.6,actor.getY(),actor.getZ()+4.5,170,0);
        guest.setYHeadRot(170); guest.setYBodyRot(170);
        return guest;
    }
    private static void awaitPhase(ClientGameTestContext context,Phase phase) {
        awaitPhase(context,phase,phase.inAsh()?AshPlain.LEVEL:Level.OVERWORLD);
    }
    private static void awaitPhase(ClientGameTestContext context,Phase phase,net.minecraft.resources.ResourceKey<Level> level) {
        try {
            context.waitFor(c->c.player!=null && c.level!=null && c.gui.screen()==null && AftermathClient.phase()==phase
                    && level.equals(c.level.dimension()) && c.player.isAlive() && c.player.isSpectator()==phase.finalLife(),1200);
        } catch(AssertionError error) {
            throw new AssertionError("Expected "+phase+" in "+level+", got "+context.computeOnClient(c->
                    AftermathClient.phase()+" in "+(c.level==null?"no level":c.level.dimension())
                            +" screen="+c.gui.screen()+" player="+(c.player==null?"none":c.player.isSpectator()?"spectator":"living")
                            +" remaining="+AftermathClient.remainingSeconds()),error);
        }
        System.out.println("ABJECTION_AFTERLIFE_PHASE "+phase+" "+level.identifier());
    }

    static void awaitBlackout(ClientGameTestContext context) {
        awaitBlackout(context,false);
    }

    private static void awaitBlackout(ClientGameTestContext context,boolean forced) {
        context.waitFor(c->AftermathClient.blackedOut() && AftermathClient.locked() && c.gui.screen()==null,200);
        long start=System.nanoTime();
        if(forced) {
            context.waitTicks(3);
            context.takeScreenshot("death-blackout");
            context.waitFor(c->playing(c,"death_surprise"),2000);
            context.waitTicks(8);
            context.takeScreenshot("death-surprise");
            while(System.nanoTime()-start<19_500_000_000L) context.waitTicks(4);
            context.takeScreenshot("death-surprise-end");
            context.waitFor(c->!playing(c,"death_surprise") && playing(c,"death_music"),2000);
            check(context.computeOnClient(c->c.level.dimension()==Level.OVERWORLD && AftermathClient.blackedOut()),
                    "Transferred before the death score finished");
        }
        // Client game tests may tick many times faster than the actual Ogg stream.
        while(context.computeOnClient(c->AftermathClient.blackedOut())) {
            check(System.nanoTime()-start<45_000_000_000L,"Blackout never ended");
            context.waitTicks(3);
        }
        long millis=(System.nanoTime()-start)/1_000_000;
        check(millis>=AftermathPolicy.DEATH_MILLIS-500,"Death cue truncated at "+millis);
        System.out.println("ABJECTION_BLACKOUT_PASS duration_ms="+millis);
    }

    private static boolean playing(net.minecraft.client.Minecraft client,String cue) {
        var engine=((SoundManagerAccessor)client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor)engine).decayingAftermath$channels()
                .keySet().stream().anyMatch(sound->sound.getIdentifier().equals(MedicalClient.id(cue)));
    }

    @Override public void runTest(ClientGameTestContext context) {
        int original=SurvivalConfig.get().deathAftermathSeconds;
        double music=context.computeOnClient(c->c.options.getSoundSourceOptionInstance(SoundSource.MUSIC).get());
        TestWorldSave saved;
        // Both /modelifes and the server-side choice packet require a game master.
        // The dedicated test below drops operator rights before the last death.
        try(var world=context.worldBuilder().adjustSettings(settings->settings.setAllowCommands(true)).create()) {
            var server=world.getServer();
            context.waitFor(c->c.player!=null && c.level!=null && c.gui.screen()==null && ClientMedicalState.received());
            context.runOnClient(c->c.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(.2d));
            server.runOnServer(s->{
                var p=player(s);
                p.setGameMode(GameType.SURVIVAL);
                p.level().getGameRules().set(GameRules.KEEP_INVENTORY,true,s);
                SurvivalConfig.get().deathAftermathSeconds=15;
                check(s.getLevel(AshPlain.LEVEL)!=null,"Missing custom dimension");
                check(ServerBackpackSystem.hasBackpack(p),"No starting backpack");
                p.getInventory().setItem(3,new ItemStack(Items.EMERALD,7));
                p.getInventory().setSelectedSlot(3);
                p.getInventory().setItem(9,new ItemStack(Items.LAPIS_LAZULI,13));
                p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
                p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.SHIELD));
                p.giveExperiencePoints(123);
                ServerMedicalSystem.get(p).setDiscoveredChemRecipes(1<<8);
                command(s,"lalala");
                command(s,"lalala");
                check(ServerAftermathSystem.surpriseArmed(p),"Operator could not arm /lalala");
                ServerMedicalSystem.killMedically(p,p.damageSources().genericKill());
                check(!ServerAftermathSystem.surpriseArmed(p),"Next-death guarantee was not consumed");
                check(ServerAftermathSystem.phase(p)==Phase.BLACKOUT && !ServerAftermathSystem.canMove(p),
                        "Death skipped blackout");
                var bags=p.level().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(5),
                        item->item.getItem().is(SurvivalItems.BACKPACK));
                check(bags.isEmpty(),"Backpack dropped despite keepInventory");
            });
            context.waitFor(c->AftermathClient.blackedOut() && playing(c,"death_music"));
            server.runOnServer(s->{
                var p=player(s);
                check(p.level()==s.overworld() && !p.isAlive() && ServerAftermathSystem.remainingTicks(p)==300,
                        "Transferred early or consumed walking time");
            });
            awaitBlackout(context,true);
            awaitPhase(context,Phase.WALK);
            context.waitTicks(30);
            var other=server.computeOnServer(s->{
                var p=player(s);
                check(!ServerAftermathSystem.surpriseArmed(p),"Duplicate /lalala stacked");
                check(p.gameMode()==GameType.ADVENTURE && ServerMedicalSystem.canMove(p)
                        && !ServerMedicalSystem.canAct(p),"Invalid walking permissions");
                check(p.getInventory().isEmpty() && p.totalExperience==0 && !ServerBackpackSystem.hasBackpack(p)
                        && ServerMedicalSystem.get(p).discoveredChemRecipes()==ChemicalRecipeBook.STARTER_MASK,"Live progress leaked");
                verifySave(p);
                var stat=Stats.CUSTOM.get(Stats.WALK_ONE_CM);
                int before=p.getStats().getValue(stat);
                p.awardStat(stat,999);
                check(p.getStats().getValue(stat)==before,"Walk stat progressed");
                p.hurtServer(p.level(),p.damageSources().genericKill(),Float.MAX_VALUE);
                ServerMedicalSystem.killMedically(p,p.damageSources().genericKill());
                check(p.isAlive() && ServerAftermathSystem.phase(p)==Phase.WALK,"Died in the plain");
                p.getInventory().setItem(4,new ItemStack(Items.DIAMOND,60));
                p.giveExperiencePoints(999);
                ServerMedicalSystem.get(p).setDiscoveredChemRecipes(1<<9);
                return visitor(p);
            });
            context.waitFor(c->c.level.getEntity(other.getId())!=null,160);
            context.waitTicks(8);
            context.runOnClient(c->{
                check(AftermathClient.currentMusic().equals("none") && !AftermathClient.depression(),"Unexpected lobby music");
                check(!AftermathClient.locked() && !AftermathClient.directing() && AftermathCorpse.visible()>0,"No bodies or camera still locked");
                check(c.player.getInventory().isEmpty() && c.player.totalExperience==0,"Client inventory was not isolated");
            });
            context.takeScreenshot("afterlife-walk");
            context.getInput().holdKey(o->o.keyShift);
            context.waitFor(AftermathClient::guiding,40);
            context.waitTicks(14);
            context.takeScreenshot("afterlife-beacon");
            context.getInput().releaseKey(o->o.keyShift);
            context.waitFor(c->!AftermathClient.guiding(c),40);
            context.getInput().pressKey(o->o.keyInventory);
            context.waitTicks(3);
            context.runOnClient(c->check(c.gui.screen()==null,"Afterlife exposed living inventory"));
            var before=context.computeOnClient(c->c.player.position());
            context.getInput().holdKey(o->o.keyUp);
            context.getInput().holdKey(o->o.keyJump);
            context.waitTicks(18);
            context.getInput().releaseKey(o->o.keyJump);
            context.getInput().releaseKey(o->o.keyUp);
            context.waitTicks(5);
            server.runOnServer(s->{
                var p=player(s);
                check(p.position().distanceToSqr(before)>1 && p.getInventory().isEmpty() && p.totalExperience==0,
                        "Server movement or isolation failed "+p.position()+" from "+before);
                check(other.level()==p.level() && p.level().players().contains(other),"Separate worlds");
                var returned=ServerMedicalSystem.reviveNow(other);
                check(returned.level()==s.overworld() && returned.totalExperience==62
                        && returned.getInventory().getItem(3).is(Items.IRON_NUGGET)
                        && returned.getInventory().getItem(3).getCount()==11,
                        "Second player's reserve was lost or mixed with the first");
                check(ServerAftermathSystem.phase(p)==Phase.WALK && p.totalExperience==0 && p.getInventory().isEmpty(),
                        "Returning one player affected the other");
                s.getPlayerList().remove(returned);
            });
            context.takeScreenshot("afterlife-path");
            awaitPhase(context,Phase.INACTIVE);
            context.waitTicks(6);
            server.runOnServer(s->{
                var p=player(s);
                check(p.gameMode()==GameType.SURVIVAL && p.getInventory().getItem(3).getCount()==7
                        && p.getInventory().getSelectedSlot()==3 && p.getInventory().getItem(9).is(Items.LAPIS_LAZULI)
                        && p.getInventory().getItem(9).getCount()==13 && ServerBackpackSystem.hasBackpack(p)
                        && p.getInventory().getItem(4).isEmpty() && p.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                        && p.getOffhandItem().is(Items.SHIELD) && p.totalExperience==123,"Reserve not restored once");
                check(ServerMedicalSystem.get(p).discoveredChemRecipes()==(ChemicalRecipeBook.STARTER_MASK | 1<<8)
                        && ServerMedicalSystem.get(p).survival().mental().rememberedDeaths()==1,"Life memory changed");
                p.level().getGameRules().set(GameRules.KEEP_INVENTORY,false,s);
                SurvivalConfig.get().deathAftermathSeconds=10;
                p.teleportTo(p.getX()+60,p.getY()+40,p.getZ());
                ServerMedicalSystem.get(p).survival().setMental(new MentalHealthModel(-1,0,0,0,0,0,0,0,DepressionType.NONE,0));
                check(MedicalPhysiology.mood(ServerMedicalSystem.get(p).snapshot())==-1,"Mood fixture");
                ServerMedicalSystem.killMedically(p,p.damageSources().genericKill());
            });
            awaitBlackout(context);
            awaitPhase(context,Phase.WALK);
            context.waitFor(c->AftermathClient.currentMusic().equals("afterlife_depression"),100);
            context.waitTicks(79);
            context.runOnClient(c->{
                check(AftermathClient.depression() && !AftermathClient.locked() && AftermathClient.remainingSeconds()>0,
                        "Missing low mood walk");
                check(c.gameRenderer.getRequestedPostEffects().contains(MedicalClient.id("afterlife_monochrome")),"Missing shader");
            });
            context.takeScreenshot("afterlife-memory");
            awaitPhase(context,Phase.INACTIVE);
            server.runOnServer(s->{
                var p=player(s);
                check(p.totalExperience==0 && !p.getInventory().contains(Items.EMERALD.getDefaultInstance()),
                        "Dropped items or XP restored through the reserve");
                ServerMedicalSystem.healFully(p);
                command(s,"modelifes");
            });
            context.waitFor(c->c.gui.screen() instanceof LifeModeScreen);
            context.runOnClient(c->LifeClient.choose(1,((LifeModeScreen)c.gui.screen()).revision()));
            context.waitFor(c->c.gui.screen()==null);
            server.runOnServer(s->{
                var p=player(s);
                check(ServerLifeSystem.enabled(s),"Mode activation failed");
                // Spend the optional refusal before the fatal hit. No random branch in this regression.
                command(s,"modelifes berserk activate");
                check(ServerLifeSystem.berserkActive(p),"Missing forced berserk");
                ServerMedicalSystem.killMedically(p,p.damageSources().genericKill());
            });
            awaitBlackout(context);
            awaitPhase(context,Phase.DEPARTURE);
            context.waitTicks(41);
            context.takeScreenshot("afterlife-leaving");
            context.waitTicks(49);
            context.runOnClient(c->check(AftermathClient.directing() && AftermathClient.locked(),"Camera missing"));
            context.takeScreenshot("afterlife-soul");
            awaitPhase(context,Phase.THOUGHT);
            context.waitTicks(47);
            context.takeScreenshot("afterlife-final");
            awaitPhase(context,Phase.SPIRIT);
            server.runOnServer(s->{
                var p=player(s);
                check(p.isSpectator() && ServerLifeSystem.exhausted(p) && ServerMedicalSystem.canMove(p)
                        && !ServerMedicalSystem.canAct(p),"Spirit permissions");
                verifySave(p);
                ServerMedicalSystem.reviveNow(p);
                p.setGameMode(GameType.SURVIVAL);
            });
            context.waitTicks(10);
            double y=context.computeOnClient(c->c.player.getY());
            context.getInput().holdKey(o->o.keyJump);
            context.waitTicks(12);
            context.getInput().releaseKey(o->o.keyJump);
            server.runOnServer(s->{
                var p=player(s);
                check(p.isSpectator() && p.getY()>y+.3 && ServerLifeSystem.exhausted(p),"Spirit flight lost");
                command(s,"modelifes add 1");
            });
            awaitPhase(context,Phase.INACTIVE);
            server.runOnServer(s->{
                var p=player(s);
                check(!ServerLifeSystem.exhausted(p),"Life grant ignored");
                p.getInventory().clearContent();
                check(ServerBackpackSystem.equip(p,new ItemStack(SurvivalItems.BACKPACK)),"Cannot fit a new pack");
                p.getInventory().setItem(28,new ItemStack(Items.QUARTZ,27));
                p.getInventory().setItem(2,new ItemStack(Items.REDSTONE,17));
                p.getInventory().setSelectedSlot(2);
                p.giveExperiencePoints(67);
                command(s,"modelifes set 0");
            });
            awaitPhase(context,Phase.SPIRIT);
            server.runOnServer(s->check(player(s).getInventory().isEmpty() && player(s).totalExperience==0
                    && !ServerBackpackSystem.hasBackpack(player(s)),"Spirit kept a living pack"));
            saved=world.getWorldSave();
        } finally {
            SurvivalConfig.get().deathAftermathSeconds=original;
            context.runOnClient(c->c.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(music));
        }
        // A real integrated server stop clears the in-memory session and ledger.
        try(var reopened=saved.open()) {
            var server=reopened.getServer();
            awaitPhase(context,Phase.SPIRIT);
            server.runOnServer(s->check(ServerLifeSystem.exhausted(player(s)) && player(s).getInventory().isEmpty()
                    && !ServerBackpackSystem.hasBackpack(player(s)),"World reload exposed a spirit's reserve"));
            server.runOnServer(s->command(s,"modelifes off"));
            awaitPhase(context,Phase.INACTIVE);
            context.waitFor(c->BackpackClient.equipped() && c.player.getInventory().getItem(28).getCount()==27);
            server.runOnServer(s->{
                var p=player(s);
                check(!ServerLifeSystem.enabled(s) && p.gameMode()==GameType.SURVIVAL,
                        "Disabling life mode left a spirit behind");
                var inv=p.getInventory();
                check(ServerBackpackSystem.hasBackpack(p) && inv.getItem(28).is(Items.QUARTZ)
                        && inv.getItem(28).getCount()==27 && inv.getSelectedSlot()==2 && inv.getItem(2).is(Items.REDSTONE)
                        && inv.getItem(2).getCount()==17 && p.totalExperience==67,"Reserve changed across a full world restart");
            });
            System.out.println("ABJECTION_AFTERLIFE_PASS two reserves, walk, beacon, no damage, world restart, XP, equipment, both keep rules, -100, departure, flight, grant, off");
        }
        dedicatedReconnect(context);
    }

    private static final BlockPos ANCHOR=new BlockPos(8,105,8);

    private static void prepareNether(MinecraftServer server) {
        var nether=server.getLevel(Level.NETHER);
        nether.getGameRules().set(GameRules.KEEP_INVENTORY,true,server);
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++) for(int y=-1;y<=4;y++) {
            boolean wall=Math.abs(x)==3 || Math.abs(z)==3 || y==-1 || y==4;
            nether.setBlockAndUpdate(ANCHOR.offset(x,y,z),(wall?Blocks.STONE:Blocks.AIR).defaultBlockState());
        }
        nether.setBlockAndUpdate(ANCHOR,Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE,3));
        var p=player(server);
        p.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(Level.NETHER,ANCHOR,0,0),false),false);
        check(p.teleportTo(nether,9.5,105,8.5,Set.of(),0,0,false),"Could not enter the Nether");
    }
    private static void checkAnchor(MinecraftServer server,int expected) {
        int actual=server.getLevel(Level.NETHER).getBlockState(ANCHOR).getValue(RespawnAnchorBlock.CHARGE);
        check(actual==expected,"Unexpected anchor charge "+actual+" instead of "+expected);
    }

    private static void betweenConnections(TestDedicatedServerContext server) {
        server.waitFor(s->s.getPlayerList().getPlayers().isEmpty());
        if(!FabricLoader.getInstance().isModLoaded("forgeconfigapiport")) return;
        // Fabric's test client and its dedicated server share one JVM. The
        // client's disconnect unloads the shared SYNCED tracker, including
        // TaCZ's *server* file. Reload it on the now-empty server just as an
        // independent server process would have it, before the next TCP login.
        server.runOnServer(s->{
            String api="fuzs.forgeconfigapiport.fabric.";
            try {
                Class<?> type=Class.forName(api+"fml.config.ModConfig$Type");
                Object synced=type.getField("SYNCED").get(null);
                var configs=(Set<?>)Class.forName(api+"fml.config.ModConfigs")
                        .getMethod("getConfigSet",type).invoke(null,synced);
                var path=Class.forName(api+"fml.config.ModConfig").getMethod("getFullPath");
                for(var config:configs) if(path.invoke(config)==null) {
                    Class.forName(api+"impl.handler.ServerLifecycleHandler")
                            .getMethod("onServerStarting",MinecraftServer.class).invoke(null,s);
                    break;
                }
                for(var config:configs)
                    check(path.invoke(config) instanceof java.nio.file.Path file && java.nio.file.Files.isRegularFile(file),
                            "Missing server configuration before reconnect");
            } catch(ReflectiveOperationException ex) {
                throw new AssertionError("Could not restore the dedicated server's synced configuration",ex);
            }
        });
    }

    private static void dedicatedReconnect(ClientGameTestContext context) {
        int original=SurvivalConfig.get().deathAftermathSeconds;
        var properties=new java.util.Properties();
        properties.setProperty("level-name","afterlife-reconnect");
        properties.setProperty("view-distance","3");
        properties.setProperty("simulation-distance","4");
        properties.setProperty("server-ip","127.0.0.1");
        try(var server=context.worldBuilder().createServer(properties)) {
            int remaining;
            UUID id;
            String name;
            try(var connection=server.connect()) {
                context.waitFor(c->c.player!=null && c.gui.screen()==null && ClientMedicalState.received());
                id=server.computeOnServer(s->player(s).getUUID());
                name=server.computeOnServer(s->player(s).getPlainTextName());
                server.runOnServer(s->{
                    var p=player(s);
                    p.setGameMode(GameType.SURVIVAL);
                    p.level().getGameRules().set(GameRules.KEEP_INVENTORY,true,s);
                    p.getInventory().setItem(0,new ItemStack(Items.GOLD_INGOT,19));
                    p.giveExperiencePoints(91);
                    SurvivalConfig.get().deathAftermathSeconds=120;
                    ServerMedicalSystem.killMedically(p,p.damageSources().genericKill());
                });
                awaitBlackout(context);
                awaitPhase(context,Phase.WALK);
                context.waitTicks(26);
                remaining=server.computeOnServer(s->ServerAftermathSystem.remainingTicks(player(s)));
            }
            betweenConnections(server);
            context.waitTicks(12);
            try(var connection=server.connect()) {
                awaitPhase(context,Phase.WALK);
                server.runOnServer(s->{
                    var p=player(s);
                    int now=ServerAftermathSystem.remainingTicks(p);
                    check(id.equals(p.getUUID()) && p.getInventory().isEmpty() && p.totalExperience==0
                            && now>0 && now<=remaining && now>remaining-180,"Lost timer after reconnect "+remaining+" -> "+now);
                    ServerMedicalSystem.reviveNow(p);
                });
                awaitPhase(context,Phase.INACTIVE);
                server.runOnServer(s->{
                    var p=player(s);
                    check(p.getInventory().getItem(0).is(Items.GOLD_INGOT) && p.getInventory().getItem(0).getCount()==19
                            && p.totalExperience==91 && ServerBackpackSystem.hasBackpack(p),"Bad reserve after reconnect");
                });
                server.runCommand("op @a");
                server.runOnServer(s->command(s,"modelifes"));
                context.waitFor(c->c.gui.screen() instanceof LifeModeScreen);
                context.runOnClient(c->LifeClient.choose(1,((LifeModeScreen)c.gui.screen()).revision()));
                context.waitFor(c->c.gui.screen()==null);
                server.runCommand("modelifes berserk activate @a");
                server.runCommand("deop @a");
                server.runOnServer(AftermathClientGameTest::prepareNether);
                awaitPhase(context,Phase.INACTIVE,Level.NETHER);
                server.waitFor(s->player(s).connection.hasClientLoaded());
                server.runOnServer(s->{
                    var p=player(s);
                    check(ServerLifeSystem.berserkActive(p),"Dedicated setup failed");
                    command(s,"lalala");
                    check(!ServerAftermathSystem.surpriseArmed(p),"Non-operator could use /lalala");
                    checkAnchor(s,3);
                    ServerMedicalSystem.killMedically(p,p.damageSources().genericKill());
                });
                awaitBlackout(context);
                awaitPhase(context,Phase.DEPARTURE);
                context.waitTicks(37);
                context.runOnClient(c->check(MedicalClient.blocksPause(c),"Departure unlocked early"));
                server.runOnServer(s->checkAnchor(s,3));
            }
            context.runOnClient(c->check(c.level==null && c.gui.screen()!=null && !MedicalClient.blocksPause(c),
                    "Disconnect exposed in-game controls during a cutscene"));
            betweenConnections(server);
            try(var connection=server.connect()) {
                awaitPhase(context,Phase.DEPARTURE);
                awaitPhase(context,Phase.SPIRIT);
                context.waitTicks(10);
                server.runOnServer(s->{
                    var p=player(s);
                    check(p.isSpectator() && id.equals(p.getUUID()) && ServerLifeSystem.exhausted(p)
                            && !s.getPlayerList().getBans().isBanned(new net.minecraft.server.players.NameAndId(p.getGameProfile())),
                            "Elimination disconnected or banned a non-operator");
                });
            }
            betweenConnections(server);
            try(var connection=server.connect()) {
                awaitPhase(context,Phase.SPIRIT);
                server.runOnServer(s->checkAnchor(s,3));
                server.runCommand("modelifes add @a 1");
                awaitPhase(context,Phase.INACTIVE,Level.NETHER);
                server.runOnServer(s->{
                    var p=player(s);
                    checkAnchor(s,2);
                    check(ANCHOR.closerToCenterThan(p.position(),3),"Missed respawn anchor");
                    check(p.totalExperience==91 && p.getInventory().getItem(0).getCount()==19
                            && !ServerLifeSystem.exhausted(p),"Spirit lost items or failed to revive");
                });
                server.runCommand("modelifes set @a 0");
                awaitPhase(context,Phase.SPIRIT);
                server.runOnServer(s->{
                    checkAnchor(s,2);
                    check(player(s).getInventory().isEmpty() && player(s).totalExperience==0,"Spirit reserve exposed");
                });
            }
            betweenConnections(server);
            server.runCommand("modelifes add "+name+" 1");
            try(var connection=server.connect()) {
                awaitPhase(context,Phase.INACTIVE,Level.NETHER);
                context.waitFor(c->c.player.totalExperience==91 && c.player.getInventory().getItem(0).getCount()==19,160);
                server.runOnServer(s->{
                    var p=player(s);
                    checkAnchor(s,2);
                    check(p.getUUID().equals(id) && !ServerLifeSystem.exhausted(p) && p.gameMode()==GameType.SURVIVAL
                            && ANCHOR.closerToCenterThan(p.position(),3) && p.totalExperience==91
                            && p.getInventory().getItem(0).is(Items.GOLD_INGOT) && p.getInventory().getItem(0).getCount()==19,
                            "Offline life grant did not restore the original player, game mode and reserve");
                });
                server.runCommand("modelifes set @a 0");
                awaitPhase(context,Phase.SPIRIT);
                server.runCommand("modelifes off");
                awaitPhase(context,Phase.INACTIVE,Level.NETHER);
                server.runOnServer(s->checkAnchor(s,2));
            }
            System.out.println("ABJECTION_AFTERLIFE_REJOIN_PASS dedicated walk, departure, spirit, non-op rejoin, online and offline grants, Nether anchor charged once");
        } finally { SurvivalConfig.get().deathAftermathSeconds=original; }
    }
}
