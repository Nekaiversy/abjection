package io.github.safedecimal.decayingaftermath.client;

import com.mojang.authlib.GameProfile;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.coop.CoopSocialData;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundEngineAccessor;
import io.github.safedecimal.decayingaftermath.client.mixin.SoundManagerAccessor;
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
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.Minecraft;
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
        int originalScale = context.computeOnClient(c -> c.options.guiScale().get());
        String originalOptionLanguage = context.computeOnClient(c -> c.options.languageCode);
        String originalSelectedLanguage = context.computeOnClient(c -> c.getLanguageManager().getSelected());
        try {
        var languageLoad = context.computeOnClient(c -> {
            c.options.languageCode = "ru_ru";
            c.getLanguageManager().setSelected("ru_ru");
            return c.reloadResourcePacks();
        });
        context.waitFor(c -> languageLoad.isDone());
        languageLoad.join();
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
                io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem.join(target);
                ServerMedicalSystem.healFully(target);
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
                context.waitFor(c -> soundActive(c,"heartbeat"));
                world.getServer().runOnServer(server -> {
                    ServerMedicalSystem.get(patient).adminSetVitals(1,.2f,1,1);
                    ServerMedicalSystem.syncNow(patient);
                });
                context.waitFor(c -> CoopPatientScreen.snapshot().oxygen()<.5f);
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("jade")) {
                    context.waitFor(c -> JadeGameCheck.condition(c,patient.getId())<10);
                    context.runOnClient(c->JadeGameCheck.check(c,patient.getId(),true));
                }
                context.waitFor(c -> soundActive(c,"heartbeat_monitor"));
                patientReadoutTooltip(context);
                world.getServer().runOnServer(server -> ServerMedicalSystem.healFully(patient));
                context.waitFor(c -> CoopPatientScreen.snapshot().oxygen()>.9f);
                if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("jade")) {
                    context.waitFor(c -> JadeGameCheck.condition(c,patient.getId())>18);
                    context.runOnClient(c->JadeGameCheck.check(c,patient.getId(),false));
                }
                careLayoutAtScales(context);
                if ("1".equals(System.getenv("ABJECTION_PLAYER_PACK"))) context.runOnClient(c->{
                    if(!c.getResourcePackRepository().getSelectedIds().contains("file/FA+Player-v1.1.zip"))
                        throw new AssertionError("Patient test lost the player add-on");
                    System.out.println("ABJECTION_PLAYER_PACK_PASS field inspection under FA+Player");
                });
                context.takeScreenshot("coop-care-view-only");
                action(context, MedicalActionPayload.BEGIN, 0);
                context.waitTicks(10);
                action(context, MedicalActionPayload.APPLY, .05f);
                context.waitTicks(5);
                world.getServer().runOnServer(server -> assertSpray(server, patient, 1, false));
                world.getServer().runOnServer(server -> grant(server, patient, VIEW | CoopPermission.ANTISEPTIC.bit()));
                context.waitFor(c -> CoopPatientScreen.allowed(CoopPermission.ANTISEPTIC));
                openTreatmentWithMouse(context, false);
                openTreatmentWithMouse(context, true);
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
                    actor.inventoryMenu.getSlot(10).set(ItemStack.EMPTY);
                    actor.inventoryMenu.getSlot(11).set(ItemStack.EMPTY);
                    patient.getInventory().setItem(9, new ItemStack(Items.DIRT, 8));
                    actor.inventoryMenu.broadcastChanges(); patient.inventoryMenu.broadcastChanges();
                });
                context.runOnClient(c -> clickCare((CoopPatientScreen)c.gui.screen(),495,63));
                context.waitForScreen(CoopPatientInventoryScreen.class);
                context.waitFor(c -> c.player.containerMenu instanceof CoopInventoryMenu menu && menu.getSlot(0).getItem().getCount() == 8);
                inventoryAtScales(context);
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
                System.out.println("REAL_COOP_CARE_PASS: synthetic_ServerPlayer_patient;real_actor_packets;patient_heartbeat_audio;critical_patient_monitor_audio;RU_GUI_1_2_Auto;patient_torso_and_helper_supply_mouse_targets;native_patient_inventory_mouse_transfers;friendship_denied_without_VIEW;patient_only_antiseptic;helper_supply_1_of_20;per_action_revoke;stale_session_denied;native_inventory_take_put;quickmerge_denied_without_PUT;VIEW_revoke_closes;distance_closes;not_two_clients");
            } finally {
                context.runOnClient(c -> c.gui.setScreen(null));
                world.getServer().runOnServer(server -> {
                    var actor = server.getPlayerList().getPlayers().getFirst(); CoopCareNetwork.close(actor);
                    patient.remove(Entity.RemovalReason.DISCARDED); server.unpublishServer();
                });
            }
        }
        } finally {
            var restore = context.computeOnClient(c -> {
                c.options.guiScale().set(originalScale); c.resizeGui();
                c.options.languageCode = originalOptionLanguage;
                c.getLanguageManager().setSelected(originalSelectedLanguage);
                return c.reloadResourcePacks();
            });
            context.waitFor(c -> restore.isDone());
            restore.join();
        }
    }

    private static void careLayoutAtScales(ClientGameTestContext context) {
        for (int guiScale : new int[]{1, 2, 0}) {
            context.runOnClient(c -> { c.options.guiScale().set(guiScale); c.resizeGui(); });
            context.waitTicks(3);
            context.runOnClient(c -> {
                var screen = (CoopPatientScreen)c.gui.screen();
                boolean slim = CoopPatientScreen.patientSkin() != null
                        && CoopPatientScreen.patientSkin().model() == net.minecraft.world.entity.player.PlayerModelType.SLIM;
                if(field(screen,"field")==null||CoopPatientScreen.patient()==null||CoopPatientScreen.patient()==c.player)
                    throw new AssertionError("Expected remote patient in field view");
                var torso = FieldLayout.box(BodyPart.TORSO, slim);
                clickCare(screen, torso.x() + torso.width() / 2.0, torso.y() + torso.height() / 2.0);
                if (field(screen, "selected") != BodyPart.TORSO)
                    throw new AssertionError("Scaled patient torso target differs from self inventory anatomy");
                var supply = PatientField.supply(SUPPLY_SLOT);
                clickCare(screen, supply.x() + 8, supply.y() + 8);
                if ((int)field(screen, "sourceSlot") != SUPPLY_SLOT)
                    throw new AssertionError("Scaled helper supply target differs from self inventory grid");
                clickCare(screen, 410, 145);
            });
            context.getInput().setCursorPos(3, 3);
            context.waitTicks(2);
            context.takeScreenshot("coop-care-native-style-ru-scale-" + guiScale);
            System.out.println("REAL_COOP_CARE_LAYOUT_PASS: language=ru_ru;requested_gui_scale=" + guiScale
                    + ";self_inventory_anatomy_and_hotbar_mouse_targets;patient_torso_selected;field_inventory");
        }
    }

    private static void inventoryAtScales(ClientGameTestContext context) {
        for (int guiScale : new int[]{1, 2, 0}) {
            context.runOnClient(c -> { c.options.guiScale().set(guiScale); c.resizeGui(); });
            context.waitTicks(3);
            context.runOnClient(c -> {
                var screen = (CoopPatientInventoryScreen)c.gui.screen();
                if(field(screen,"field")==null)throw new AssertionError("Legacy transfer screen opened by default");
                double scale = ((Number)field(screen, "scale")).doubleValue();
                int x = (int)field(screen, "originX"), y = (int)field(screen, "originY");
                for (var slot : c.player.containerMenu.slots) {
                    if (x + (slot.x - 1) * scale < -1 || y + (slot.y - 1) * scale < -1
                            || x + (slot.x + 17) * scale > screen.width + 1
                            || y + (slot.y + 17) * scale > screen.height + 1)
                        throw new AssertionError("Patient/helper inventory slot clipped at GUI scale " + guiScale);
                }
            });
            inventoryClick(context, 0);
            context.waitFor(c -> c.player.containerMenu.getCarried().isEmpty()
                    && c.player.containerMenu.getSlot(0).getItem().getCount() == 8);
            inventoryClick(context, CoopInventoryMenu.PATIENT_SLOTS);
            context.waitFor(c -> c.player.containerMenu.getCarried().getCount() == 4);
            inventoryClick(context, CoopInventoryMenu.PATIENT_SLOTS + 1);
            context.waitFor(c -> c.player.containerMenu.getCarried().isEmpty()
                    && c.player.containerMenu.getSlot(CoopInventoryMenu.PATIENT_SLOTS + 1).getItem().getCount() == 4);
            inventoryClick(context, CoopInventoryMenu.PATIENT_SLOTS + 1);
            context.waitFor(c -> c.player.containerMenu.getCarried().getCount() == 4);
            inventoryClick(context, CoopInventoryMenu.PATIENT_SLOTS);
            context.waitFor(c -> c.player.containerMenu.getCarried().isEmpty()
                    && c.player.containerMenu.getSlot(CoopInventoryMenu.PATIENT_SLOTS).getItem().getCount() == 4);
            context.getInput().setCursorPos(3, 3);
            context.waitTicks(2);
            context.takeScreenshot("coop-inventory-native-style-ru-scale-" + guiScale);
            System.out.println("REAL_COOP_PATIENT_INVENTORY_LAYOUT_PASS: language=ru_ru;requested_gui_scale=" + guiScale
                    + ";all_native_slots_fit;patient_pickup_denied;helper_LMB_transfer_and_restore");
        }
    }

    private static void openTreatmentWithMouse(ClientGameTestContext context, boolean drag) {
        context.runOnClient(c -> {
            var screen = (CoopPatientScreen)c.gui.screen();
            var supply = PatientField.supply(SUPPLY_SLOT);
            boolean slim = CoopPatientScreen.patientSkin() != null
                    && CoopPatientScreen.patientSkin().model() == net.minecraft.world.entity.player.PlayerModelType.SLIM;
            var limb = FieldLayout.box(PART, slim);
            if (!drag) {
                clickCare(screen, supply.x() + 8, supply.y() + 8);
                clickCare(screen, limb.x() + limb.width() / 2.0, limb.y() + limb.height() / 2.0);
            } else {
                float scale = (float)field(screen, "scale");
                int x = (int)field(screen, "ox"), y = (int)field(screen, "oy");
                var press = new MouseButtonEvent(x + (supply.x() + 8) * scale,
                        y + (supply.y() + 8) * scale, new MouseButtonInfo(1, 0));
                var release = new MouseButtonEvent(x + (limb.x() + limb.width() / 2.0) * scale,
                        y + (limb.y() + limb.height() / 2.0) * scale, new MouseButtonInfo(1, 0));
                screen.mouseClicked(press, false);
                screen.mouseDragged(release, release.x() - press.x(), release.y() - press.y());
                screen.mouseReleased(release);
            }
        });
        context.waitForScreen(MedicalProcedureScreen.class);
        context.runOnClient(c -> {
            var procedure = (MedicalProcedureScreen)c.gui.screen();
            if (!procedure.isCareProcedure() || field(procedure, "part") != PART)
                throw new AssertionError("Patient mouse treatment opened self or wrong body part");
        });
        context.waitTicks(2);
        context.takeScreenshot(drag ? "coop-care-drag-to-treat" : "coop-care-click-to-treat");
        context.runOnClient(c -> c.gui.screen().onClose());
        context.waitForScreen(CoopPatientScreen.class);
        context.waitTicks(3);
    }

    private static void inventoryClick(ClientGameTestContext context, int slotIndex) {
        context.runOnClient(c -> {
            var screen = (CoopPatientInventoryScreen)c.gui.screen();
            var slot = c.player.containerMenu.getSlot(slotIndex);
            float scale = (float)field(screen, "scale");
            var event = new MouseButtonEvent((int)field(screen, "originX") + (slot.x + 8) * scale,
                    (int)field(screen, "originY") + (slot.y + 8) * scale, new MouseButtonInfo(1, 0));
            screen.mouseClicked(event, false);
            screen.mouseReleased(event);
        });
        context.waitTicks(3);
    }

    private static void patientReadoutTooltip(ClientGameTestContext context) {
        double[] pointer=context.computeOnClient(c->{
            var screen=(CoopPatientScreen)c.gui.screen();
            var panel=FieldLayout.fit(screen.width,screen.height).monitor();
            var readout=CuMedicalGeometry.READOUTS.stream().filter(r->r.field().equals("OxyText")).findFirst().orElseThrow();
            double x=readout.box().x()+readout.box().width()/2.0;
            double y=readout.box().y()+readout.box().height()/2.0;
            if(!"OxyText".equals(CuMedicalMonitor.hover(CoopPatientScreen.snapshot(),x,y)))
                throw new AssertionError("Patient oxygen readout has no hover target");
            return new double[]{(panel.x()+x*panel.scale())*c.getWindow().getScreenWidth()/screen.width,
                    (panel.y()+y*panel.scale())*c.getWindow().getScreenHeight()/screen.height};
        });
        context.getInput().setCursorPos(pointer[0],pointer[1]);
        context.waitTicks(4);
        context.takeScreenshot("coop-patient-oxygen-tooltip");
        context.getInput().setCursorPos(3,3);
        context.waitTicks(2);
    }

    private static void clickCare(CoopPatientScreen screen, double x, double y) {
        float scale = (float)field(screen, "scale");
        var event = new MouseButtonEvent((int)field(screen, "ox") + x * scale,
                (int)field(screen, "oy") + y * scale, new MouseButtonInfo(1, 0));
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }

    private static Object field(Object object, String name) {
        try {
            var field = object.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(object);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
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
    private static boolean soundActive(Minecraft client,String name) {
        var engine=((SoundManagerAccessor)client.getSoundManager()).decayingAftermath$engine();
        return ((SoundEngineAccessor)engine).decayingAftermath$channels().keySet().stream()
                .anyMatch(sound->sound.getIdentifier().equals(MedicalClient.id(name))&&engine.isActive(sound));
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
