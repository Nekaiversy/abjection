package io.github.safedecimal.decayingaftermath.client;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.DefibNetwork;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.network.CoopSocialNetwork;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialData;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialStore;
import io.github.safedecimal.decayingaftermath.server.ServerBodyOwner;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

/** Real client/server QA for the remaining antiseptic and defibrillator TODOs. */
public final class MedicalTodoClientGameTest implements FabricClientGameTest {
    private static final int SLOT = 36;
    private static final BodyPart PART = BodyPart.LEFT_ARM;

    @Override public void runTest(ClientGameTestContext context) {
        antiseptic(context);
        defibrillators(context);
    }

    private static void antiseptic(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received() && !c.player.isCreative());
            world.getServer().runCommand("give @a abjection:antiseptic");
            context.waitFor(c -> c.player.inventoryMenu.getSlot(SLOT).getItem().is(MedicalItems.ANTISEPTIC));
            var inventory = context.computeOnClient(c -> {
                var screen = new MedicalInventoryScreen(c.player);
                c.gui.setScreen(screen);
                var start = inventoryPoint(screen, 30, 234, 1);
                if (!screen.mouseClicked(start, false)) throw new AssertionError("Cannot pick up antiseptic in inventory");
                var target = inventoryPoint(screen, 148, 60, 1);
                screen.mouseDragged(target, target.x() - start.x(), target.y() - start.y());
                screen.mouseReleased(target);
                return screen;
            });
            context.waitForScreen(MedicalProcedureScreen.class);
            var procedure = context.computeOnClient(c -> (MedicalProcedureScreen)c.gui.screen());
            moveProcedure(context, procedure, 63, 106);
            context.runOnClient(c -> {
                if (!procedure.mouseClicked(procedurePoint(procedure, 63, 106, 1), false))
                    throw new AssertionError("Cannot grab antiseptic bottle");
            });
            moveProcedure(context, procedure, 128, 87);
            context.runOnClient(c -> procedure.mouseClicked(procedurePoint(procedure, 128, 87, 3), false));
            context.waitFor(c -> soundActive(c, "procedure_spray"), 40);
            context.waitFor(c -> ClientMedicalState.snapshot().part(PART).disinfected());
            context.runOnClient(c -> {
                float remaining = MedicalNetwork.remainingFill(c.player.inventoryMenu.getSlot(SLOT).getItem());
                if (Math.abs(remaining - .95f) > .0001f) throw new AssertionError("A spray did not cost 1/20: " + remaining);
                if (MedicalStatusIcons.disinfection(ClientMedicalState.snapshot().part(PART)) == null)
                    throw new AssertionError("Missing procedure protection icon");
            });
            context.waitFor(c -> Math.abs((float)field(procedure, "remaining") - .95f) < .0001f);
            context.takeScreenshot("todo-antiseptic-procedure-protected");
            context.waitTicks(24);
            context.runOnClient(c -> procedure.mouseClicked(procedurePoint(procedure, 128, 87, 3), false));
            context.waitFor(c -> MedicalNetwork.remainingFill(c.player.inventoryMenu.getSlot(SLOT).getItem()) < .91f);
            int refreshed = world.getServer().computeOnServer(s -> ServerMedicalSystem.get(s.getPlayerList().getPlayers().getFirst()).snapshot().part(PART).disinfectionTicks());
            if (refreshed < 4750 || refreshed > 4800) throw new AssertionError("Protection stacked or did not refresh: " + refreshed);
            context.runOnClient(c -> procedure.onClose());
            context.waitFor(c -> c.gui.screen() == inventory);
            context.takeScreenshot("todo-antiseptic-inventory-protected");
            long start = world.getServer().computeOnServer(s -> s.overworld().getGameTime());
            context.waitFor(c -> !ClientMedicalState.snapshot().part(PART).disinfected(), 5100);
            long elapsed = world.getServer().computeOnServer(s -> s.overworld().getGameTime()) - start;
            if (elapsed < 4650 || elapsed > 4900) throw new AssertionError("Wrong protection lifetime: " + elapsed);
            context.runOnClient(c -> {
                if (MedicalStatusIcons.disinfection(ClientMedicalState.snapshot().part(PART)) != null)
                    throw new AssertionError("Protection icon survived timer expiry");
            });
            context.takeScreenshot("todo-antiseptic-inventory-expired");
            context.runOnClient(c -> c.gui.setScreen(null));
            System.out.println("REAL_TODO_ANTISEPTIC_PASS: inventory_drag;LMB_grab;RMB_spray;live_sound_channel;one_twentieth_cost;refresh_not_stack;icon_present_then_expired;elapsed_server_ticks=" + elapsed);
        }
    }

    static void defibrillators(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received() && !c.player.isCreative());
            var patient = world.getServer().computeOnServer(s -> {
                if(!s.publishServer(net.minecraft.server.MinecraftServer.MultiplayerScope.LAN,false,net.minecraft.util.HttpUtil.getAvailablePort()))
                    throw new AssertionError("Could not publish disposable defibrillator consent fixture");
                var actor = s.getPlayerList().getPlayers().getFirst();
                var profile = new GameProfile(UUID.randomUUID(), "TodoPatient");
                var target = new ServerPlayer(s, actor.level(), profile, ClientInformation.createDefault());
                target.connection = new ServerGamePacketListenerImpl(s, new Connection(PacketFlow.SERVERBOUND), target,
                        CommonListenerCookie.createInitial(profile, false));
                target.setPos(actor.getX() + 2, actor.getY(), actor.getZ());
                actor.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(target)));
                actor.level().addNewPlayer(target);
                grantDefibConsent(s,target,actor);
                return target;
            });
            context.waitFor(c -> c.level.getEntity(patient.getId()) != null);
            try {
                for (boolean automatic : new boolean[]{true, false}) {
                    world.getServer().runOnServer(s -> {
                        var actor = s.getPlayerList().getPlayers().getFirst();
                        ServerMedicalSystem.healFully(actor);
                        actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(automatic ? MedicalItems.AED : MedicalItems.MANUAL_DEFIBRILLATOR));
                        actor.inventoryMenu.broadcastChanges();
                    });
                    context.waitFor(c -> c.player.getMainHandItem().is(automatic ? MedicalItems.AED : MedicalItems.MANUAL_DEFIBRILLATOR));
                    context.runOnClient(c -> c.gameMode.useItem(c.player, InteractionHand.MAIN_HAND));
                    context.waitForScreen(DefibScreen.class);
                    context.runOnClient(c -> {
                        if (state((DefibScreen)c.gui.screen()).automatic() != automatic) throw new AssertionError("Wrong device screen");
                        if (state((DefibScreen)c.gui.screen()).patientEntityId() != c.player.getId()) throw new AssertionError("Self device has wrong server patient");
                    });
                    context.takeScreenshot(automatic ? "todo-aed-self-air" : "todo-manual-self-air");
                    context.runOnClient(c -> c.gui.screen().mouseClicked(new MouseButtonEvent(0, 0, new MouseButtonInfo(3, 0)), false));
                    context.waitFor(c -> c.gui.screen() == null);
                    context.waitTicks(3);
                    world.getServer().runOnServer(s -> {
                        var base = new BodyModel().snapshot();
                        var body = BodyModel.restore(new BodySnapshot(1, 1, 1, 0, 0, 0, BodySnapshot.Mode.UNCONSCIOUS,
                                0, 1, 0, base.parts(), base.survival()).withCardiacTicks(-900));
                        ((ServerBodyOwner)(Object)patient).decayingAftermath$setBody(body);
                        ServerMedicalSystem.get(patient);
                    });
                    context.runOnClient(c -> {
                        var target = c.level.getEntity(patient.getId());
                        c.gameMode.interact(c.player, target, new EntityHitResult(target, target.position().add(0, .9, 0)), InteractionHand.MAIN_HAND);
                    });
                    context.waitForScreen(DefibScreen.class);
                    var screen = context.computeOnClient(c -> (DefibScreen)c.gui.screen());
                    context.runOnClient(c -> {
                        if(state(screen).patientEntityId()!=patient.getId()) throw new AssertionError("Remote device has wrong server patient");
                        try {
                            var method=DefibScreen.class.getDeclaredMethod("patientSkin");method.setAccessible(true);
                            var expected=((net.minecraft.client.player.AbstractClientPlayer)c.level.getEntity(patient.getId())).getSkin();
                            if(!expected.equals(method.invoke(screen))) throw new AssertionError("Remote chest preview uses another player's skin");
                        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
                    });
                    context.waitFor(c -> state(screen).cardiacTicks() < 0 && state(screen).bpm() == 0);
                    if (automatic) {
                        for (int pad : new int[]{1, 0}) {
                            var before = context.computeOnClient(c -> state(screen));
                            double x = pad == 0 ? before.pad0X() : before.pad1X(), y = pad == 0 ? before.pad0Y() : before.pad1Y();
                            moveDefib(context, screen, x, y);
                            context.runOnClient(c -> screen.mouseClicked(defibPoint(screen, x, y, 1), false));
                            context.waitFor(c -> state(screen).held() == pad);
                            double toX = pad == 0 ? -296 : 273, toY = pad == 0 ? 153 : -141;
                            moveDefib(context, screen, toX, toY);
                            context.runOnClient(c -> screen.mouseReleased(defibPoint(screen, toX, toY, 1)));
                            context.waitFor(c -> state(screen).held() == -1);
                        }
                        context.waitFor(c -> state(screen).stage() == DefibGame.Stage.READY.ordinal(), 150);
                        context.takeScreenshot("todo-aed-analysis-ready");
                        clickDefib(context, screen, 0, -421);
                    } else {
                        moveDefib(context, screen, -225, -174);
                        context.runOnClient(c -> screen.mouseClicked(defibPoint(screen, -225, -174, 1), false));
                        context.waitFor(c -> state(screen).held() == 2);
                        double x = -225 + Math.cos(Math.toRadians(-85)) * 60;
                        double y = -174 + Math.sin(Math.toRadians(-85)) * 60;
                        moveDefib(context, screen, x, y);
                        context.waitFor(c -> state(screen).desiredCharge() == 200);
                        context.runOnClient(c -> screen.mouseReleased(defibPoint(screen, x, y, 1)));
                        context.waitFor(c -> state(screen).held() == -1);
                        clickDefib(context, screen, 8, -174);
                        context.waitFor(c -> state(screen).currentCharge() == 200, 150);
                        context.takeScreenshot("todo-manual-charged");
                        clickDefib(context, screen, 234.3, -174);
                    }
                    context.waitFor(c -> state(screen).shocks() == 1 && state(screen).cardiacTicks() > 200 && state(screen).bpm() > 0, 150);
                    world.getServer().runOnServer(s -> {
                        var b = ServerMedicalSystem.get(patient).snapshot();
                        if (b.cardiacArrest() || b.bpm() <= 0 || b.blood() != 1 || b.oxygen() != 1)
                            throw new AssertionError("Shock failed to restore rhythm or changed reserves");
                    });
                    context.runOnClient(c -> {
                        var value = state(screen);
                        // Result is a one-packet event; the next periodic PROGRESS may already
                        // have arrived. Rhythm and shock count above are the durable outcome.
                        if (value.battery() >= .99f)
                            throw new AssertionError("Missing battery drain: " + value);
                    });
                    context.takeScreenshot(automatic ? "todo-aed-converted" : "todo-manual-converted");
                    context.runOnClient(c -> screen.onClose());
                    context.waitFor(c -> c.gui.screen() == null);
                    context.waitTicks(3);
                    System.out.println("REAL_TODO_DEFIB_PASS: automatic=" + automatic + ";self_air_use;entity_interaction;unconscious_server_patient;real_UI_controls;charge;shock;rhythm_recovered;battery_drained");
                }
            } finally {
                world.getServer().runOnServer(s -> {
                    DefibNetwork.cancelFor(patient);
                    patient.level().removePlayerImmediately(patient, Entity.RemovalReason.DISCARDED);
                });
            }
        }
    }
    private static void grantDefibConsent(net.minecraft.server.MinecraftServer server,ServerPlayer owner,ServerPlayer actor) {
        try {
            var method=CoopSocialNetwork.class.getDeclaredMethod("world",net.minecraft.server.MinecraftServer.class);
            method.setAccessible(true);Object state=method.invoke(null,server);
            var dataField=state.getClass().getDeclaredField("data");dataField.setAccessible(true);
            var data=(CoopSocialData)dataField.get(state);
            data.joined(owner.getUUID(),owner.getPlainTextName());data.joined(actor.getUUID(),actor.getPlainTextName());
            data.request(owner.getUUID(),actor.getPlainTextName());data.accept(actor.getUUID(),owner.getUUID());
            if(data.setPermissions(owner.getUUID(),actor.getUUID(),CoopPermission.AED.bit()|CoopPermission.MANUAL_DEFIB.bit())!=CoopSocialData.Result.PERMISSIONS_SAVED)
                throw new AssertionError("Could not grant explicit defibrillator consent in test fixture");
            var pathField=state.getClass().getDeclaredField("path");pathField.setAccessible(true);
            CoopSocialStore.save((java.nio.file.Path)pathField.get(state),data);
        } catch(Exception error) {throw new AssertionError(error);}
    }

    private static boolean soundActive(Minecraft client, String name) {
        var engine = ((SoundManagerAccessor)client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor)engine).decayingAftermath$channels().keySet().stream()
                .anyMatch(s -> s.getIdentifier().equals(MedicalClient.id(name)) && engine.isActive(s));
    }

    private static Object field(Object value, String name) {
        try {
            var field = value.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(value);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private static DefibNetwork.State state(DefibScreen screen) { return (DefibNetwork.State)field(screen, "state"); }

    private static MouseButtonEvent inventoryPoint(MedicalInventoryScreen screen, double x, double y, int button) {
        float scale = (float)field(screen, "scale");
        return new MouseButtonEvent((int)field(screen, "originX") + x * scale,
                (int)field(screen, "originY") + y * scale, new MouseButtonInfo(button, 0));
    }

    private static MouseButtonEvent procedurePoint(MedicalProcedureScreen screen, double x, double y, int button) {
        float scale = (float)field(screen, "scale");
        return new MouseButtonEvent((int)field(screen, "ox") + x * scale,
                (int)field(screen, "oy") + y * scale, new MouseButtonInfo(button, 0));
    }

    private static void moveProcedure(ClientGameTestContext context, MedicalProcedureScreen screen, double x, double y) {
        context.runOnClient(c -> {
            var event = procedurePoint(screen, x, y, 1);
            screen.mouseMoved(event.x(), event.y());
            screen.mouseDragged(event, 0, 0);
        });
        context.waitTicks(30);
    }

    private static MouseButtonEvent defibPoint(DefibScreen screen, double x, double y, int button) {
        float scale = (float)field(screen, "scale");
        return new MouseButtonEvent((int)field(screen, "ox") + (128 + x * .25) * scale,
                (int)field(screen, "oy") + (128 - y * .25) * scale, new MouseButtonInfo(button, 0));
    }

    private static void moveDefib(ClientGameTestContext context, DefibScreen screen, double x, double y) {
        context.runOnClient(c -> {
            var event = defibPoint(screen, x, y, 1);
            screen.mouseMoved(event.x(), event.y());
            screen.mouseDragged(event, 0, 0);
        });
        context.waitTicks(30);
    }

    private static void clickDefib(ClientGameTestContext context, DefibScreen screen, double x, double y) {
        moveDefib(context, screen, x, y);
        context.runOnClient(c -> {
            var event = defibPoint(screen, x, y, 1);
            screen.mouseClicked(event, false);
            screen.mouseReleased(event);
        });
    }
}
