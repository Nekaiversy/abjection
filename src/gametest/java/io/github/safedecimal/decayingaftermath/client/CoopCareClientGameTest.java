package io.github.safedecimal.decayingaftermath.client;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialData;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.CoopInventoryMenu;
import io.github.safedecimal.decayingaftermath.medical.MedicalItems;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import io.github.safedecimal.decayingaftermath.network.CoopCareNetwork;
import io.github.safedecimal.decayingaftermath.network.CoopSocialNetwork;
import io.github.safedecimal.decayingaftermath.network.MedicalActionPayload;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Real actor packets/menus with one synthetic server-side patient, never a second external client. */
public final class CoopCareClientGameTest implements FabricClientGameTest {
    private static final int SUPPLY_SLOT = 36;
    private static final BodyPart PART = BodyPart.LEFT_ARM;
    private static final long VIEW = CoopPermission.INVENTORY_VIEW.bit();

    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received() && !c.player.isCreative());
            ServerPlayer patient = world.getServer().computeOnServer(server -> {
                if (!server.publishServer(MinecraftServer.MultiplayerScope.LAN, false, HttpUtil.getAvailablePort()))
                    throw new AssertionError("Cannot publish disposable care test world");
                ServerPlayer actor = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.healFully(actor);
                var profile = new GameProfile(UUID.randomUUID(), "CoopPatient");
                var target = new ServerPlayer(server, actor.level(), profile, ClientInformation.createDefault());
                target.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), target,
                        CommonListenerCookie.createInitial(profile, false));
                target.setPos(actor.getX() + 2, actor.getY(), actor.getZ()); target.setNoGravity(true);
                actor.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(target)));
                actor.level().addNewPlayer(target);
                var data = data(server);
                data.joined(target.getUUID(), "CoopPatient");
                if (data.request(target.getUUID(), actor.getPlainTextName()) != CoopSocialData.Result.REQUEST_SENT
                        || data.accept(actor.getUUID(), target.getUUID()) != CoopSocialData.Result.ACCEPTED)
                    throw new AssertionError("Cannot seed synthetic friend graph");
                actor.inventoryMenu.getSlot(SUPPLY_SLOT).set(new ItemStack(MedicalItems.ANTISEPTIC));
                actor.inventoryMenu.broadcastChanges();
                return target;
            });
            try {
                context.waitFor(c -> c.level.getEntity(patient.getId()) != null
                        && c.player.inventoryMenu.getSlot(SUPPLY_SLOT).getItem().is(MedicalItems.ANTISEPTIC));
                inspect(context, patient);
                context.waitTicks(8);
                world.getServer().runOnServer(server -> {
                    var actor = server.getPlayerList().getPlayers().getFirst();
                    if (CoopCareNetwork.patient(actor) != null) throw new AssertionError("Friendship without view permission opened care");
                });
                context.runOnClient(c -> {
                    if (CoopPatientScreen.active() || c.gui.screen() instanceof CoopPatientScreen)
                        throw new AssertionError("Denied inspect opened patient UI");
                });
                world.getServer().runOnServer(server -> grant(server, patient, VIEW));
                inspect(context, patient);
                context.waitForScreen(CoopPatientScreen.class);
                context.waitFor(c -> CoopPatientScreen.allowed(CoopPermission.INVENTORY_VIEW));
                context.takeScreenshot("coop-care-view-only");
                action(context, MedicalActionPayload.BEGIN, 0);
                context.waitTicks(10);
                action(context, MedicalActionPayload.APPLY, .05f);
                context.waitTicks(5);
                world.getServer().runOnServer(server -> assertSpray(server, patient, 1, false));
                world.getServer().runOnServer(server -> grant(server, patient, VIEW | CoopPermission.ANTISEPTIC.bit()));
                context.waitFor(c -> CoopPatientScreen.allowed(CoopPermission.ANTISEPTIC));
                action(context, MedicalActionPayload.BEGIN, 0);
                context.waitTicks(10);
                action(context, MedicalActionPayload.APPLY, .05f);
                context.waitFor(c -> CoopPatientScreen.snapshot().part(PART).disinfected()
                        && MedicalNetwork.remainingFill(c.player.inventoryMenu.getSlot(SUPPLY_SLOT).getItem()) < .96f);
                world.getServer().runOnServer(server -> assertSpray(server, patient, .95f, true));
                context.runOnClient(c -> {
                    if (ClientMedicalState.snapshot().part(PART).disinfected()) throw new AssertionError("Patient action incorrectly treated actor");
                });
                context.takeScreenshot("coop-care-patient-treated-helper-supply");
                world.getServer().runOnServer(server -> grant(server, patient, VIEW));
                context.waitFor(c -> !CoopPatientScreen.allowed(CoopPermission.ANTISEPTIC));
                action(context, MedicalActionPayload.APPLY, .05f);
                context.waitTicks(6);
                world.getServer().runOnServer(server -> assertSpray(server, patient, .95f, true));
                context.runOnClient(c -> ClientPlayNetworking.send(new CoopCareNetwork.Action(CoopPatientScreen.session() + 1000,
                        new MedicalActionPayload(MedicalActionPayload.APPLY, SUPPLY_SLOT, PART.ordinal(), TreatmentKind.ANTISEPTIC.ordinal(), .05f))));
                context.waitTicks(5);
                world.getServer().runOnServer(server -> {
                    assertSpray(server, patient, .95f, true);
                    var actor = server.getPlayerList().getPlayers().getFirst();
                    actor.inventoryMenu.getSlot(9).set(new ItemStack(Items.DIRT, 4));
                    actor.inventoryMenu.getSlot(11).set(ItemStack.EMPTY);
                    patient.getInventory().setItem(9, new ItemStack(Items.DIRT, 8));
                    actor.inventoryMenu.broadcastChanges(); patient.inventoryMenu.broadcastChanges();
                });
                context.runOnClient(c -> CoopPatientScreen.control(CoopCareNetwork.INVENTORY));
                context.waitForScreen(CoopPatientInventoryScreen.class);
                context.waitFor(c -> c.player.containerMenu instanceof CoopInventoryMenu menu && menu.getSlot(0).getItem().getCount() == 8);
                containerInput(context, 0, ContainerInput.PICKUP);
                world.getServer().runOnServer(server -> assertInventory(server, patient, 8, 4, 0, true));
                context.waitFor(c -> c.player.containerMenu.getCarried().isEmpty());
                // Inbound shift-click into a nonempty identical patient stack must still require PUT.
                containerInput(context, CoopInventoryMenu.PATIENT_SLOTS, ContainerInput.QUICK_MOVE);
                world.getServer().runOnServer(server -> assertInventory(server, patient, 8, 4, 0, true));
                context.takeScreenshot("coop-inventory-view-only-denied-transfers");
                world.getServer().runOnServer(server -> grant(server, patient, VIEW | CoopPermission.INVENTORY_TAKE.bit()));
                context.waitFor(c -> CoopPatientScreen.allowed(CoopPermission.INVENTORY_TAKE));
                containerInput(context, 0, ContainerInput.PICKUP);
                context.waitFor(c -> c.player.containerMenu.getCarried().is(Items.DIRT) && c.player.containerMenu.getCarried().getCount() == 8);
                containerInput(context, CoopInventoryMenu.PATIENT_SLOTS + 2, ContainerInput.PICKUP);
                context.waitFor(c -> c.player.containerMenu.getCarried().isEmpty());
                world.getServer().runOnServer(server -> assertInventory(server, patient, 0, 4, 8, true));
                world.getServer().runOnServer(server -> grant(server, patient, VIEW | CoopPermission.INVENTORY_PUT.bit()));
                context.waitFor(c -> CoopPatientScreen.allowed(CoopPermission.INVENTORY_PUT) && !CoopPatientScreen.allowed(CoopPermission.INVENTORY_TAKE));
                containerInput(context, CoopInventoryMenu.PATIENT_SLOTS, ContainerInput.PICKUP);
                context.waitFor(c -> c.player.containerMenu.getCarried().getCount() == 4);
                containerInput(context, 0, ContainerInput.PICKUP);
                context.waitFor(c -> c.player.containerMenu.getCarried().isEmpty());
                world.getServer().runOnServer(server -> assertInventory(server, patient, 4, 0, 8, true));
                containerInput(context, 0, ContainerInput.PICKUP);
                world.getServer().runOnServer(server -> assertInventory(server, patient, 4, 0, 8, true));
                context.waitFor(c -> c.player.containerMenu.getCarried().isEmpty());
                context.takeScreenshot("coop-inventory-directional-transfer");
                world.getServer().runOnServer(server -> grant(server, patient, 0));
                context.waitFor(c -> !CoopPatientScreen.active() && !(c.gui.screen() instanceof CoopPatientInventoryScreen));
                world.getServer().runOnServer(server -> {
                    var actor = server.getPlayerList().getPlayers().getFirst();
                    if (actor.containerMenu != actor.inventoryMenu || CoopCareNetwork.patient(actor) != null)
                        throw new AssertionError("View revocation did not close native container/session");
                    grant(server, patient, VIEW);
                });
                context.waitTicks(8);
                inspect(context, patient);
                context.waitForScreen(CoopPatientScreen.class);
                world.getServer().runOnServer(server -> {
                    var actor = server.getPlayerList().getPlayers().getFirst(); patient.setPos(actor.getX() + 20, actor.getY(), actor.getZ());
                });
                context.waitFor(c -> !CoopPatientScreen.active() && c.gui.screen() == null);
                world.getServer().runOnServer(server -> {
                    if (CoopCareNetwork.patient(server.getPlayerList().getPlayers().getFirst()) != null)
                        throw new AssertionError("Distance did not invalidate patient session");
                });
                System.out.println("REAL_COOP_CARE_PASS: synthetic_ServerPlayer_patient;real_actor_packets;friendship_denied_without_VIEW;patient_only_antiseptic;helper_supply_1_of_20;per_action_revoke;stale_session_denied;native_inventory_take_put;quickmerge_denied_without_PUT;VIEW_revoke_closes;distance_closes;not_two_clients");
            } finally {
                context.runOnClient(c -> c.gui.setScreen(null));
                world.getServer().runOnServer(server -> {
                    var actor = server.getPlayerList().getPlayers().getFirst(); CoopCareNetwork.close(actor);
                    patient.remove(Entity.RemovalReason.DISCARDED); server.unpublishServer();
                });
            }
        }
    }
    private static void inspect(ClientGameTestContext context, ServerPlayer patient) {
        context.runOnClient(c -> ClientPlayNetworking.send(new CoopCareNetwork.Inspect(patient.getId())));
    }
    private static void action(ClientGameTestContext context, int action, float amount) {
        context.runOnClient(c -> CoopPatientScreen.action(action, SUPPLY_SLOT, PART, TreatmentKind.ANTISEPTIC, amount));
    }
    private static void containerInput(ClientGameTestContext context, int index, ContainerInput input) {
        context.runOnClient(c -> c.gameMode.handleContainerInput(c.player.containerMenu.containerId, index, 0, input, c.player));
        context.waitTicks(6);
    }
    private static void assertSpray(MinecraftServer server, ServerPlayer patient, float fill, boolean treated) {
        var actor = server.getPlayerList().getPlayers().getFirst();
        if (Math.abs(MedicalNetwork.remainingFill(actor.inventoryMenu.getSlot(SUPPLY_SLOT).getItem()) - fill) > .0001f
                || ServerMedicalSystem.get(patient).snapshot().part(PART).disinfected() != treated
                || ServerMedicalSystem.get(actor).snapshot().part(PART).disinfected())
            throw new AssertionError("Wrong patient, permission check, or helper supply debit");
    }
    private static void assertInventory(MinecraftServer server, ServerPlayer patient, int patientDirt, int actorFirst, int actorTaken, boolean emptyCursor) {
        var actor = server.getPlayerList().getPlayers().getFirst();
        if (patient.getInventory().getItem(9).getCount() != patientDirt
                || actor.inventoryMenu.getSlot(9).getItem().getCount() != actorFirst
                || actor.inventoryMenu.getSlot(11).getItem().getCount() != actorTaken
                || emptyCursor && !actor.containerMenu.getCarried().isEmpty())
            throw new AssertionError("Server inventory transfer disagreed with directional rights");
    }
    private static void grant(MinecraftServer server, ServerPlayer patient, long mask) {
        var actor = server.getPlayerList().getPlayers().getFirst();
        if (data(server).setPermissions(patient.getUUID(), actor.getUUID(), mask) != CoopSocialData.Result.PERMISSIONS_SAVED)
            throw new AssertionError("Could not change synthetic patient's consent");
    }
    private static CoopSocialData data(MinecraftServer server) {
        try {
            var method = CoopSocialNetwork.class.getDeclaredMethod("world", MinecraftServer.class); method.setAccessible(true);
            Object state = method.invoke(null, server);
            var field = state.getClass().getDeclaredField("data"); field.setAccessible(true);
            return (CoopSocialData)field.get(state);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }
}
