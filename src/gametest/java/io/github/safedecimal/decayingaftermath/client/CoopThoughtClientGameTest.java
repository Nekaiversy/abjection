package io.github.safedecimal.decayingaftermath.client;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialData;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.*;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.HttpUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One real local client alternates between helper and patient; the other role is a server fixture. */
public final class CoopThoughtClientGameTest implements FabricClientGameTest {
    private static final int SLOT = 36;
    private static final BodyPart PART = BodyPart.LEFT_ARM;
    private static final String PERSONAL_AMPUTATION = "abjection.thought.amputated";
    private static final String OBSERVED_AMPUTATION = "abjection.coop.thought.amputation";
    private static final String OBSERVED_CHEMISTRY = "abjection.coop.thought.botched_injection";
    private static final String CAUSTIC_SYMPTOM = "Жгучая боль разливается по телу — состав разъедает ткани изнутри!";

    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            world.getServer().runCommand("execute at @a run fill ~-4 ~-1 ~-4 ~4 ~-1 ~4 minecraft:stone");
            context.waitFor(c -> c.player != null && c.gui.screen() == null && ClientMedicalState.received() && !c.player.isCreative());
            ServerPlayer fixture = world.getServer().computeOnServer(server -> {
                if (!server.publishServer(MinecraftServer.MultiplayerScope.LAN, false, HttpUtil.getAvailablePort()))
                    throw new AssertionError("Cannot publish disposable thought test world");
                var actor = server.getPlayerList().getPlayers().getFirst();
                ServerMedicalSystem.healFully(actor);
                var profile = new GameProfile(UUID.randomUUID(), "ThoughtPatient");
                var other = new ServerPlayer(server, actor.level(), profile, ClientInformation.createDefault());
                other.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), other,
                        CommonListenerCookie.createInitial(profile, false));
                other.setPos(actor.getX() + 2, actor.getY(), actor.getZ()); other.setNoGravity(true);
                actor.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(other)));
                actor.level().addNewPlayer(other);
                var graph = data(server); graph.joined(other.getUUID(), "ThoughtPatient");
                if (graph.request(other.getUUID(), actor.getPlainTextName()) != CoopSocialData.Result.REQUEST_SENT
                        || graph.accept(actor.getUUID(), other.getUUID()) != CoopSocialData.Result.ACCEPTED)
                    throw new AssertionError("Cannot seed thought test friendship");
                graph.setPermissions(other.getUUID(), actor.getUUID(), CoopPermission.ALL_MASK);
                graph.setPermissions(actor.getUUID(), other.getUUID(), CoopPermission.ALL_MASK);
                actor.inventoryMenu.getSlot(SLOT).set(new ItemStack(Items.IRON_SWORD));
                actor.inventoryMenu.broadcastChanges();
                return other;
            });
            try {
                context.waitFor(c -> c.level.getEntity(fixture.getId()) != null
                        && c.player.inventoryMenu.getSlot(SLOT).getItem().is(Items.IRON_SWORD));
                context.runOnClient(c -> ClientPlayNetworking.send(new CoopCareNetwork.Inspect(fixture.getId())));
                context.waitForScreen(CoopPatientScreen.class);
                context.waitFor(c -> CoopPatientScreen.allowed(CoopPermission.AMPUTATION));
                context.runOnClient(c -> ThoughtTyper.reset());
                action(context, MedicalActionPayload.BEGIN, TreatmentKind.AMPUTATION, 0);
                for (int i = 0; i < 10; i++) {
                    context.waitTicks(11);
                    action(context, MedicalActionPayload.APPLY, TreatmentKind.AMPUTATION, .1f);
                }
                action(context, MedicalActionPayload.FINISH, TreatmentKind.AMPUTATION, 0);
                context.waitFor(c -> CoopPatientScreen.snapshot().part(PART).amputated() && hasThought(OBSERVED_AMPUTATION));
                context.runOnClient(c -> {
                    assertThoughts(OBSERVED_AMPUTATION, PERSONAL_AMPUTATION);
                    if (ClientMedicalState.snapshot().part(PART).amputated()) throw new AssertionError("Helper lost patient's limb");
                });
                context.waitTicks(18);
                context.takeScreenshot("coop-thought-helper-amputation");

                world.getServer().runOnServer(server -> {
                    ServerMedicalSystem.healFully(fixture);
                    var actor = server.getPlayerList().getPlayers().getFirst();
                    actor.inventoryMenu.getSlot(SLOT).set(syringe()); actor.inventoryMenu.broadcastChanges();
                });
                context.waitFor(c -> c.player.inventoryMenu.getSlot(SLOT).getItem().is(MedicalItems.BOTCHED_SYRINGE));
                context.runOnClient(c -> ThoughtTyper.reset());
                action(context, MedicalActionPayload.BEGIN, TreatmentKind.BOTCHED_INJECTION, 0);
                for (int i = 0; i < 3; i++) {
                    context.waitTicks(13);
                    action(context, MedicalActionPayload.APPLY, TreatmentKind.BOTCHED_INJECTION, .1f);
                }
                context.waitFor(c -> hasThought(OBSERVED_CHEMISTRY));
                context.runOnClient(c -> {
                    assertThoughts(OBSERVED_CHEMISTRY, CAUSTIC_SYMPTOM);
                    if (ClientMedicalState.snapshot().part(PART).integrity() < .999f) throw new AssertionError("Helper received patient's injection damage");
                });
                action(context, MedicalActionPayload.END, TreatmentKind.BOTCHED_INJECTION, 0);

                // Reverse the roles: the real client is now the patient and must receive its own sensation.
                world.getServer().runOnServer(server -> {
                    var patient = server.getPlayerList().getPlayers().getFirst();
                    CoopCareNetwork.close(patient); ServerMedicalSystem.healFully(patient); ServerMedicalSystem.healFully(fixture);
                    fixture.inventoryMenu.getSlot(SLOT).set(new ItemStack(Items.IRON_SWORD));
                    CoopCareNetwork.inspect(fixture, patient.getId());
                    if (CoopCareNetwork.patient(fixture) != patient) throw new AssertionError("Synthetic helper cannot select real patient");
                });
                context.waitFor(c -> !CoopPatientScreen.active());
                context.runOnClient(c -> { c.gui.setScreen(null); ThoughtTyper.reset(); });
                world.getServer().runOnServer(server -> serverAction(server, fixture, MedicalActionPayload.BEGIN, TreatmentKind.AMPUTATION, 0));
                for (int i = 0; i < 10; i++) {
                    context.waitTicks(11);
                    world.getServer().runOnServer(server -> serverAction(server, fixture, MedicalActionPayload.APPLY, TreatmentKind.AMPUTATION, .1f));
                }
                world.getServer().runOnServer(server -> serverAction(server, fixture, MedicalActionPayload.FINISH, TreatmentKind.AMPUTATION, 0));
                context.waitFor(c -> ClientMedicalState.snapshot().part(PART).amputated() && hasThought(PERSONAL_AMPUTATION));
                context.runOnClient(c -> assertThoughts(PERSONAL_AMPUTATION, OBSERVED_AMPUTATION));

                world.getServer().runOnServer(server -> {
                    ServerMedicalSystem.healFully(server.getPlayerList().getPlayers().getFirst());
                    fixture.inventoryMenu.getSlot(SLOT).set(syringe());
                });
                context.waitFor(c -> !ClientMedicalState.snapshot().part(PART).amputated());
                context.runOnClient(c -> ThoughtTyper.reset());
                world.getServer().runOnServer(server -> serverAction(server, fixture, MedicalActionPayload.BEGIN, TreatmentKind.BOTCHED_INJECTION, 0));
                for (int i = 0; i < 3; i++) {
                    context.waitTicks(13);
                    world.getServer().runOnServer(server -> serverAction(server, fixture, MedicalActionPayload.APPLY, TreatmentKind.BOTCHED_INJECTION, .1f));
                }
                context.waitFor(c -> hasThought(CAUSTIC_SYMPTOM));
                context.runOnClient(c -> assertThoughts(CAUSTIC_SYMPTOM, OBSERVED_CHEMISTRY));
                System.out.println("REAL_COOP_THOUGHT_PASS: helper_patient_amputation_wording;patient_own_amputation_sensation;botched_symptoms_patient_only;helper_observation;one_per_procedure;real_ThoughtPayload_and_typer;synthetic_other_role;not_two_clients");
            } finally {
                context.runOnClient(c -> { c.gui.setScreen(null); ThoughtTyper.reset(); });
                world.getServer().runOnServer(server -> {
                    var player = server.getPlayerList().getPlayers().getFirst();
                    CoopCareNetwork.close(player); CoopCareNetwork.close(fixture);
                    MedicalNetwork.cancelProcedures(player); MedicalNetwork.cancelProcedures(fixture);
                    fixture.remove(Entity.RemovalReason.DISCARDED); server.unpublishServer();
                });
            }
        }
    }

    private static ItemStack syringe() {
        var item = new ItemStack(MedicalItems.BOTCHED_SYRINGE);
        BotchedChemistryItem.setError(item, ChemicalRecipeBook.ChemErrorType.CAUSTIC_BURN);
        return item;
    }
    private static void action(ClientGameTestContext context, int action, TreatmentKind kind, float amount) {
        context.runOnClient(c -> CoopPatientScreen.action(action, SLOT, PART, kind, amount));
    }
    private static void serverAction(MinecraftServer server, ServerPlayer actor, int action, TreatmentKind kind, float amount) {
        MedicalNetwork.handleCare(actor, server.getPlayerList().getPlayers().getFirst(),
                new MedicalActionPayload(action, SLOT, PART.ordinal(), kind.ordinal(), amount));
    }
    private static boolean hasThought(String key) { return thoughts().contains(Component.translatable(key).getString()); }
    private static void assertThoughts(String expected, String excluded) {
        var thoughts = thoughts(); String correct = Component.translatable(expected).getString();
        if (thoughts.stream().filter(correct::equals).count() != 1) throw new AssertionError("Missing or repeated thought: " + correct + " / " + thoughts);
        if (thoughts.contains(Component.translatable(excluded).getString())) throw new AssertionError("Wrong character owns thought: " + excluded);
    }
    private static List<String> thoughts() {
        try {
            var result = new ArrayList<String>();
            var active = ThoughtTyper.class.getDeclaredField("active"); active.setAccessible(true);
            result.add((String)active.get(null));
            var queue = ThoughtTyper.class.getDeclaredField("QUEUE"); queue.setAccessible(true);
            for (Object entry : (Iterable<?>)queue.get(null)) {
                var message = entry.getClass().getDeclaredMethod("message"); message.setAccessible(true);
                result.add((String)message.invoke(entry));
            }
            return result;
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
    private static CoopSocialData data(MinecraftServer server) {
        try {
            var method = CoopSocialNetwork.class.getDeclaredMethod("world", MinecraftServer.class); method.setAccessible(true);
            Object state = method.invoke(null, server);
            var field = state.getClass().getDeclaredField("data"); field.setAccessible(true);
            return (CoopSocialData)field.get(state);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }
}
