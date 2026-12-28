package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import io.github.safedecimal.decayingaftermath.medical.TreatmentKind;
import io.github.safedecimal.decayingaftermath.network.CoopCareNetwork;
import io.github.safedecimal.decayingaftermath.network.MedicalActionPayload;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.sdl.SDLMouse;

/** Momentum-based reduction adapted from CU's DislocationMinigame. */
public final class DislocationProcedureScreen extends Screen {
    private static final int VIRTUAL_SIZE = 1048;
    private final Screen previous;
    private FieldProcedureView fieldView;
    private final BodyPart part;
    private final DislocationMotion motion;
    private final boolean care;
    private float scale = 1;
    private int ox, oy;
    private double mouseX, mouseY, handX, handY, previousHandX, previousHandY, handVx, handVy;
    private boolean holding, started, ended;
    private int elapsed;

    public DislocationProcedureScreen(MedicalInventoryScreen previous, BodyPart part) {
        this((Screen) previous, part, ClientMedicalState.snapshot(), false);
    }

    public DislocationProcedureScreen(CoopPatientScreen previous, BodyPart part) {
        this((Screen) previous, part, CoopPatientScreen.snapshot(), true);
    }

    private DislocationProcedureScreen(Screen previous, BodyPart part, BodySnapshot body, boolean care) {
        super(Component.translatable("abjection.dislocation.title"));
        this.previous = previous;
        this.part = part;
        this.care = care;
        var injury = body.part(part);
        double timer = Math.max(3.0, injury.dislocationRecovery() * 100.0);
        double angle = ThreadLocalRandom.current().nextDouble(-Math.PI / 3, Math.PI / 3);
        this.motion = new DislocationMotion(timer, angle, body.pain() * 100.0);
    }

    private BodySnapshot patientSnapshot() {
        return care ? CoopPatientScreen.snapshot() : ClientMedicalState.snapshot();
    }

    public boolean isCareProcedure() { return care; }

    @Override public boolean isPauseScreen() { return false; }

    @Override protected void init() {
        if (previous instanceof FieldInventoryScreen field) {
            fieldView = new FieldProcedureView(field.layout());
            // DislocationMotion allows x in [-500,900], including a 500-unit initial displacement.
            scale = field.layout().scale()*240/1500;
            ox = Math.round(field.layout().sx(275) - (VIRTUAL_SIZE/2f+200)*scale);
            oy = Math.round(field.layout().sy(128) - VIRTUAL_SIZE/2f*scale);
        } else {
            scale = Math.max(.20f, Math.min(1f, Math.min((width - 24f) / VIRTUAL_SIZE, (height - 40f) / VIRTUAL_SIZE)));
            ox = (int) ((width - VIRTUAL_SIZE * scale) / 2);
            oy = (int) ((height - VIRTUAL_SIZE * scale) / 2);
        }
        if (!started) {
            started = true;
            send(MedicalActionPayload.BEGIN);
        }
    }

    private void send(int action) {
        if (care) CoopPatientScreen.action(action, -1, part, TreatmentKind.DISLOCATION_REDUCTION, 0);
        else if (ClientPlayNetworking.canSend(MedicalActionPayload.TYPE))
            ClientPlayNetworking.send(new MedicalActionPayload(action, -1, part.ordinal(),
                    TreatmentKind.DISLOCATION_REDUCTION.ordinal(), 0));
    }

    private boolean canContinue() {
        if (minecraft.player == null || !minecraft.player.isAlive() || minecraft.player.isSpectator()) return false;
        if (!patientSnapshot().part(part).dislocated()) return false;
        return !care || CoopPatientScreen.active() && CoopPatientScreen.allowed(CoopPermission.REDUCE_DISLOCATION);
    }

    @Override public void tick() {
        super.tick();
        if (!started || ended) return;
        elapsed++;
        if (!canContinue()) { closeWithoutFinish(); return; }
        previousHandX = handX; previousHandY = handY;
        double consciousness = Math.clamp(patientSnapshot().consciousness(), 0.05, 1.0);
        for (int i = 0; i < 3 && !motion.complete(); i++) {
            double targetVx = Math.clamp((mouseX - handX) * .25, -75, 75);
            double targetVy = Math.clamp((mouseY - handY) * .25, -75, 75);
            double blend = 4.0 * consciousness / 60.0;
            handVx += (targetVx - handVx) * blend;
            handVy += (targetVy - handVy) * blend;
            handVx *= 1.0 - 1.5 / 60.0;
            handVy *= 1.0 - 1.5 / 60.0;
            handX += handVx * 2.0;
            handY += handVy * 2.0;

            var bone = motion.bone();
            boolean overBone = Math.hypot(handX - bone.x(), handY - bone.y()) <= 34.0;
            boolean hit = motion.strike(overBone, holding, handVx, handVy,
                    ThreadLocalRandom.current().nextDouble(.7, 1.300001),
                    ThreadLocalRandom.current().nextDouble(15, 24.000001));
            if (hit) {
                var recoil = motion.handRecoil();
                handVx = recoil.x(); handVy = recoil.y(); holding = false;
            }
            motion.tick(1.0 / 60.0);
        }
        if (motion.complete()) finish();
    }

    @Override public void mouseMoved(double x, double y) {
        mouseX = Math.clamp((x - ox) / scale - VIRTUAL_SIZE / 2.0, -524, fieldView==null?524:924);
        mouseY = Math.clamp(VIRTUAL_SIZE / 2.0 - (y - oy) / scale, -524, 524);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        boolean shift=InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)||InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        return HandAxisRotation.shared().scroll(vertical,shift)||super.mouseScrolled(x,y,horizontal,vertical);
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        mouseMoved(event.x(),event.y());
        return holding;
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        mouseMoved(event.x(),event.y());
        if (event.button() == SDLMouse.SDL_BUTTON_LEFT) holding = true;
        return true;
    }

    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == SDLMouse.SDL_BUTTON_LEFT) holding = false;
        return true;
    }

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        if (fieldView==null) extractTransparentBackground(graphics);
    }

    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX=graphics.mouseX(), mouseY=graphics.mouseY(); float partialTick=minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (fieldView!=null) fieldView.clip(graphics);
        graphics.pose().pushMatrix();
        graphics.pose().translate(ox, oy);
        graphics.pose().scale(scale, scale);
        if (fieldView==null) {
            graphics.fill(110, 300, 938, 760, 0xE90B0D0F);
            graphics.outline(110, 300, 828, 460, 0xFF686D71);
            graphics.fill(111, 301, 937, 342, 0xFF17191B);
            graphics.text(font, Component.translatable("abjection.dislocation.title"), 132, 316, 0xFFF0F0F0, true);
            graphics.text(font, Component.translatable("abjection.dislocation.part", Component.translatable(part.translationKey())),
                    132, 353, 0xFFCACACA, false);
            graphics.text(font, Component.translatable("abjection.dislocation.guide"), 132, 378, 0xFFB8B8B8, false);
        }

        var finish = DislocationMotion.finish();
        double finishX = VIRTUAL_SIZE / 2.0 + finish.x();
        double finishY = VIRTUAL_SIZE / 2.0 - finish.y();
        drawBone(graphics, finishX, finishY, 0x765B6268);
        var bone = motion.bone();
        drawBone(graphics, VIRTUAL_SIZE / 2.0 + bone.x(), VIRTUAL_SIZE / 2.0 - bone.y(), 0xFFFFFFFF);
        graphics.outline((int) finishX - 36, (int) finishY - 20, 72, 40, 0x805B6268);

        int percent = (int) Math.round(motion.remainingPercent());
        if (fieldView!=null) {
            drawHand(graphics, VIRTUAL_SIZE / 2.0 + ProcedureToolPose.interpolate(previousHandX,handX,partialTick),
                VIRTUAL_SIZE / 2.0 - ProcedureToolPose.interpolate(previousHandY,handY,partialTick),holding);
            graphics.pose().popMatrix();
            graphics.disableScissor();
            fieldView.notes(graphics,font,getTitle(),part,Component.translatable("abjection.dislocation.guide"),
                    Component.translatable("abjection.dislocation.remaining",percent),1-percent/100f,
                    motion.pain()>DislocationMotion.MAX_PAIN?Component.translatable("abjection.procedure.guide.steady"):null,
                    Component.translatable("abjection.procedure.cancel"));
            return;
        }
        graphics.centeredText(font, Component.translatable("abjection.dislocation.remaining", percent).getString(), 524, 705,
                motion.pain() > DislocationMotion.MAX_PAIN ? 0xFFE47B7B : 0xFFE7E7E7);
        graphics.fill(300, 726, 748, 734, 0xFF303336);
        graphics.fill(300, 726, 300 + (int) (448 * (1 - percent / 100.0)), 734,
                motion.pain() > DislocationMotion.MAX_PAIN ? 0xFFC84A4A : 0xFFD6DADD);
        drawHand(graphics, VIRTUAL_SIZE / 2.0 + ProcedureToolPose.interpolate(previousHandX,handX,partialTick),
                VIRTUAL_SIZE / 2.0 - ProcedureToolPose.interpolate(previousHandY,handY,partialTick),holding);
        graphics.centeredText(font, Component.translatable("abjection.procedure.cancel").getString(), 524, 782, 0xFF9DA2A6);
        graphics.pose().popMatrix();
    }

    private static void drawBone(GuiGraphicsExtractor graphics, double x, double y, int color) {
        if (New3dSystem.enabled() && color==0xFFFFFFFF) {
            var group=new InventoryScene.Group();
            group.model(ProcedureModels.BONE,Backpack3dRenderer.ATLAS,50,32,0,96,-18,20,0);
            group.render(graphics,(float)x-50,(float)y-32,100,64);
            return;
        }
        graphics.fill((int) x - 27, (int) y - 7, (int) x + 27, (int) y + 7, color);
        graphics.fill((int) x - 36, (int) y - 15, (int) x - 18, (int) y + 15, color);
        graphics.fill((int) x + 18, (int) y - 15, (int) x + 36, (int) y + 15, color);
        graphics.fill((int) x - 31, (int) y - 21, (int) x - 21, (int) y - 12, color);
        graphics.fill((int) x + 21, (int) y - 21, (int) x + 31, (int) y - 12, color);
    }

    static void drawHand(GuiGraphicsExtractor graphics, double x, double y, boolean holding) {
        CuMedicalHand.extract(graphics,x,y,HandPositionPose.at(x,y,VIRTUAL_SIZE,VIRTUAL_SIZE,false),
                HandAxisRotation.shared().angle(),holding);
    }

    private void finish() {
        if (ended) return;
        ended = true;
        send(MedicalActionPayload.FINISH);
        leave();
    }

    private void leave() {
        if (previous instanceof FieldInventoryScreen field) field.endProcedure(this);
        else minecraft.gui.setScreen(previous);
    }
    private void closeWithoutFinish() {
        if (ended) return;
        cancel();
        leave();
    }
    private void cancel() {
        if (ended) return;
        ended = true;
        send(MedicalActionPayload.END);
    }

    @Override public void onClose() { closeWithoutFinish(); }
    @Override public void removed() { cancel(); super.removed(); }
}
