package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.MedicalItems;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Native input, screen extraction and 3D hand rendering in a disposable test world. */
public final class MedicalHandClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        float originalAngle = context.computeOnClient(client -> HandAxisRotation.shared().angle());
        boolean original3d = New3dSystem.enabled();
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(client -> client.player != null && !client.player.isCreative()
                    && client.gui.screen() == null && ClientMedicalState.received());
            world.getServer().runCommand("give @a abjection:antiseptic");
            context.waitFor(client -> client.player.inventoryMenu.getSlot(36).getItem().is(MedicalItems.ANTISEPTIC));
            var inventory = context.computeOnClient(client -> {
                New3dSystem.set(true);
                var screen = new MedicalInventoryScreen(client.player);
                client.gui.setScreen(screen);
                return screen;
            });
            context.getInput().setCursorPos(40, 40);
            context.getInput().holdShift();
            context.waitTick();
            context.getInput().scroll(1);
            context.waitTick();
            context.runOnClient(client -> closeDegrees(originalAngle, HandAxisRotation.shared().angle(), 5,
                    "Native inventory Shift+wheel did not rotate five degrees"));
            context.runOnClient(client -> {
                GuiRenderState state = extract(client, inventory, .1f);
                String debugTitle = Component.translatable("abjection.hand_debug.title").getString();
                String debugAngle = Component.translatable("abjection.hand_debug.axial",
                        String.format(Locale.ROOT, "%.1f", HandAxisRotation.shared().degrees())).getString();
                List<String> texts = new ArrayList<>();
                state.forEachText(text -> texts.add(text(text)));
                if (texts.contains(debugTitle) || texts.contains(debugAngle)
                        || texts.stream().anyMatch(value -> value.startsWith("abjection.hand_debug.")))
                    throw new AssertionError("Inventory hand debug must not be displayed: " + texts);
                assertInventoryPositionPose(client, inventory);
                assertMergedCarePositionPose(client,inventory.width,inventory.height);
            });
            context.runOnClient(client -> client.player.inventoryMenu.setCarried(
                    client.player.inventoryMenu.getSlot(36).getItem().copy()));
            context.takeScreenshot("medical-hand-inventory");
            context.runOnClient(client -> client.player.inventoryMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY));
            var procedure = context.computeOnClient(client -> {
                var screen = new MedicalProcedureScreen(inventory, 36, BodyPart.LEFT_ARM, TreatmentKind.ANTISEPTIC);
                client.gui.setScreen(screen);
                if (field(screen, "handRotation") != HandAxisRotation.shared())
                    throw new AssertionError("Procedure uses a separate wrist calibration");
                return screen;
            });
            context.getInput().scroll(1);
            context.waitTick();
            context.runOnClient(client -> closeDegrees(originalAngle, HandAxisRotation.shared().angle(), 10,
                    "Procedure Shift+wheel did not retain and advance the inventory angle"));
            context.getInput().releaseShift();
            context.waitTick();
            float calibrated = context.computeOnClient(client -> HandAxisRotation.shared().angle());
            context.getInput().scroll(1);
            context.waitTick();
            context.runOnClient(client -> {
                if (Math.abs(HandAxisRotation.shared().angle() - calibrated) > .0001f)
                    throw new AssertionError("Ordinary wheel unexpectedly rotated the wrist");
                assertFrameInterpolation(client, procedure);
                assertProcedurePositionPose(client, procedure);
            });
            context.takeScreenshot("medical-hand-procedure-calibration");
            context.runOnClient(client -> procedure.onClose());
            context.waitFor(client -> client.gui.screen() == inventory);
            context.runOnClient(client -> {
                closeDegrees(originalAngle, HandAxisRotation.shared().angle(), 10, "Returning to inventory reset calibration");
                client.gui.setScreen(new MedicalInventoryScreen(client.player));
                closeDegrees(originalAngle, HandAxisRotation.shared().angle(), 10, "Reopening inventory reset calibration");
                client.gui.setScreen(null);
            });
            System.out.println("MEDICAL_HAND_GPU_PASS: native_shift_wheel_5deg;shared_inventory_procedure_calibration;hand_debug_absent;actual_frame_partial_interpolation;ordinary_wheel_preserved;stopped_inventory_and_procedure_position_drives_tilt;held_injection_and_amputation_have_no_tilt_preset;pickup_does_not_move_palm;coop_and_dislocation_position_pose_and_calibration");
        } finally {
            context.getInput().releaseShift();
            context.runOnClient(client -> {
                var rotation = HandAxisRotation.shared();
                rotation.cancel();
                rotation.scroll(Math.toDegrees(originalAngle - rotation.angle()) / HandAxisRotation.DEGREES_PER_SCROLL, true);
                New3dSystem.set(original3d);
            });
        }
    }

    private static void assertFrameInterpolation(Minecraft client, MedicalProcedureScreen procedure) {
        Object timer = client.getDeltaTracker();
        float residual = (float) field(timer, "deltaTickResidual");
        float pausedResidual = (float) field(timer, "pausedDeltaTickResidual");
        boolean frozen = (boolean) field(timer, "frozen");
        Object hand = field(procedure, "hand");
        String[] names = {"previousX", "x", "previousY", "y", "vx", "vy"};
        double[] old = new double[names.length];
        for (int index = 0; index < names.length; index++) old[index] = (double) field(hand, names[index]);
        try {
            set(hand, "previousX", -200d); set(hand, "x", 200d);
            set(hand, "previousY", 0d); set(hand, "y", 0d); set(hand, "vx", 0d); set(hand, "vy", 0d);
            set(timer, "frozen", false);
            set(timer, "deltaTickResidual", .1f); set(timer, "pausedDeltaTickResidual", .1f);
            int early = lastHand(extract(client, procedure, .2f)).x0();
            set(timer, "deltaTickResidual", .9f); set(timer, "pausedDeltaTickResidual", .9f);
            int late = lastHand(extract(client, procedure, .2f)).x0();
            if (late - early < 10)
                throw new AssertionError("Hand used frame duration as interpolation: " + early + " -> " + late);
        } finally {
            for (int index = 0; index < names.length; index++) set(hand, names[index], old[index]);
            set(timer, "deltaTickResidual", residual); set(timer, "pausedDeltaTickResidual", pausedResidual);
            set(timer, "frozen", frozen);
        }
    }

    private static GuiRenderState extract(Minecraft client, net.minecraft.client.gui.screens.Screen screen, float frameDuration) {
        return extract(client,screen,40,40,frameDuration);
    }

    private static GuiRenderState extract(Minecraft client, net.minecraft.client.gui.screens.Screen screen,
            int mouseX,int mouseY,float frameDuration) {
        var state = new GuiRenderState();
        var graphics = new GuiGraphicsExtractor(client, state, mouseX, mouseY);
        screen.extractRenderState(graphics, mouseX, mouseY, frameDuration);
        return state;
    }

    private static void assertInventoryPositionPose(Minecraft client,MedicalInventoryScreen inventory) {
        var first=lastHand(extract(client,inventory,40,40,.1f));
        var second=lastHand(extract(client,inventory,inventory.width-40,inventory.height-40,.1f));
        assertNativePose(first,HandPositionPose.at(40,40,inventory.width,inventory.height,false));
        assertNativePose(second,HandPositionPose.at(inventory.width-40,inventory.height-40,inventory.width,inventory.height,false));
        if(Math.abs(first.rotationX()-second.rotationX())<1 || Math.abs(first.rotationY()-second.rotationY())<1)
            throw new AssertionError("Stopped inventory cursor retained a fixed pickup inclination");
        var carried=client.player.inventoryMenu.getCarried();
        try {
            client.player.inventoryMenu.setCarried(client.player.inventoryMenu.getSlot(36).getItem().copy());
            var holding=lastHand(extract(client,inventory,40,40,.1f));
            if(first.rotationX()!=holding.rotationX() || first.rotationY()!=holding.rotationY()
                    || first.x0()!=holding.x0() || first.y0()!=holding.y0() || first.scale()!=holding.scale())
                throw new AssertionError("Pickup applied an independent hand tilt, offset or scale animation");
        } finally {client.player.inventoryMenu.setCarried(carried);}
    }

    private static void assertMergedCarePositionPose(Minecraft client,int width,int height) {
        for(int[] point:new int[][]{{40,40},{width-40,height-40}}) {
            var state=new GuiRenderState();
            var graphics=new GuiGraphicsExtractor(client,state,point[0],point[1]);
            CoopPatientScreen.extractCursorHand(graphics,point[0],point[1],width,height,true);
            var hand=lastHand(state);
            assertNativePose(hand,HandPositionPose.at(point[0],point[1],width,height,false));
            assertAxialCalibration(hand);
        }
        for(double[] point:new double[][]{{260,320},{780,700}}) {
            var state=new GuiRenderState();
            var graphics=new GuiGraphicsExtractor(client,state,0,0);
            graphics.pose().scale(.2f,.2f);
            DislocationProcedureScreen.drawHand(graphics,point[0],point[1],true);
            var hand=lastHand(state);
            assertNativePose(hand,HandPositionPose.at(point[0],point[1],1048,1048,false));
            assertAxialCalibration(hand);
        }
    }

    private static void assertAxialCalibration(GuiSkinRenderState hand) {
        float axial=hand.playerModel().root().getChild("hand_pose").getChild("limb").yRot;
        if(Math.abs(axial-HandAxisRotation.shared().angle())>.0001f)
            throw new AssertionError("Merged care cursor ignored the shared wrist calibration");
    }

    private static void assertProcedurePositionPose(Minecraft client,MedicalProcedureScreen procedure) {
        var hand=(CuHandMotion)field(procedure,"hand");
        String[] names={"previousX","x","previousY","y","vx","vy"};
        double[] old=new double[names.length];
        for(int index=0;index<names.length;index++)old[index]=(double)field(hand,names[index]);
        var originalKind=field(procedure,"kind");
        boolean held=(boolean)field(procedure,"holding");
        double localX=(double)field(procedure,"gripLocalX"),localY=(double)field(procedure,"gripLocalY");
        try {
            set(hand,"previousX",-160d);set(hand,"x",-160d);set(hand,"previousY",-80d);set(hand,"y",-80d);
            set(hand,"vx",0d);set(hand,"vy",0d);
            var first=lastHand(extract(client,procedure,.1f));
            assertNativePose(first,HandPositionPose.at(88,108,256,256,false));
            set(hand,"previousX",160d);set(hand,"x",160d);set(hand,"previousY",80d);set(hand,"y",80d);
            var second=lastHand(extract(client,procedure,.1f));
            assertNativePose(second,HandPositionPose.at(168,148,256,256,false));
            if(Math.abs(first.rotationY()-second.rotationY())<1)
                throw new AssertionError("Stopped procedure hand inclination still depends on velocity");
            // Keep the actual grip identical while the tool category changes; no +65/+100 presets may reappear.
            set(procedure,"holding",true);
            double objectX=(double)field(procedure,"objectX"),objectY=(double)field(procedure,"objectY");
            for(var kind:new TreatmentKind[]{TreatmentKind.ANTISEPTIC,TreatmentKind.FENTANYL,TreatmentKind.AMPUTATION}) {
                set(procedure,"kind",kind);
                set(procedure,"gripLocalX",168-objectX-(kind.injection()?11.5:16));
                set(procedure,"gripLocalY",148-objectY-(kind.injection()?123:16));
                assertNativePose(lastHand(extract(client,procedure,.1f)),HandPositionPose.at(168,148,256,256,false));
            }
        } finally {
            for(int index=0;index<names.length;index++)set(hand,names[index],old[index]);
            set(procedure,"kind",originalKind);set(procedure,"holding",held);
            set(procedure,"gripLocalX",localX);set(procedure,"gripLocalY",localY);
        }
    }

    private static void assertNativePose(GuiSkinRenderState hand,HandPositionPose expected) {
        float roll=hand.playerModel().root().getChild("hand_pose").zRot;
        if(Math.abs(hand.rotationX()-expected.pitch())>.0001f || Math.abs(hand.rotationY()-expected.yaw())>.0001f
                || Math.abs(Math.IEEEremainder(roll-Math.PI-expected.roll(),Math.PI*2))>.0001)
            throw new AssertionError("Native hand pose does not follow the rendered palm: "+expected+", "+hand);
    }

    private static GuiSkinRenderState lastHand(GuiRenderState state) {
        List<GuiSkinRenderState> skins = new ArrayList<>();
        state.forEachPictureInPicture(picture -> {
            if (picture instanceof GuiSkinRenderState skin) skins.add(skin);
        });
        if (skins.isEmpty()) throw new AssertionError("No native 3D hand was extracted");
        return skins.getLast();
    }

    private static String text(GuiTextRenderState state) {
        var chars = (FormattedCharSequence) field(state, "text");
        var value = new StringBuilder();
        chars.accept((index, style, codePoint) -> { value.appendCodePoint(codePoint); return true; });
        return value.toString();
    }

    private static void closeDegrees(float start, float current, double expected, String message) {
        double actual = Math.toDegrees(Math.IEEEremainder(current - start, Math.PI * 2));
        if (Math.abs(actual - expected) > .01) throw new AssertionError(message + ": " + actual);
    }

    private static Object field(Object target, String name) {
        try {
            var field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }

    private static void set(Object target, String name, Object value) {
        try {
            var field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
    }
}
