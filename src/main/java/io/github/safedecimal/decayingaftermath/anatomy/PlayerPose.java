package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.compat.ClientMedicalVisuals;
import io.github.safedecimal.decayingaftermath.compat.MedicalVisualPayload;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.medical.LimbState;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Ease;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Common R15 skin-pixel geometry. No model or camera state is needed on a dedicated server. */
final class PlayerPose {
    private final List<Segment> bones = new ArrayList<>(15);
    private final double pixel;
    private final boolean headMissing;
    private final Function<BodyPart,LimbState> injuries;

    private PlayerPose(Player player) {
        pixel = .9375 * player.getScale() / 16;
        var body = player instanceof ServerPlayer server && ServerMedicalSystem.isReady(server)
                ? ServerMedicalSystem.get(server) : null;
        headMissing = body != null && body.headBlownOff();
        if (body != null) {
            var snapshot = body.snapshot();
            injuries = part -> snapshot.part(part).limb();
        } else if (player.level().isClientSide()) {
            var visual = ClientMedicalVisuals.forLiving(player);
            injuries = part -> visual == null ? LimbState.HEALTHY : MedicalVisualPayload.limb(visual.flags(part.ordinal()));
        } else injuries = part -> LimbState.HEALTHY;
    }

    static List<Segment> build(Player player,float partial) { return new PlayerPose(player).segments(player,partial); }

    private Vec3 shift(Vec3 origin, Quaternionf frame, double x, double y, double z) {
        return origin.add(Segment.transform(frame, new Vec3(x*pixel,y*pixel,z*pixel),1));
    }

    private List<Segment> segments(Player player,float partial) {
        boolean sleeping = player.isSleeping();
        boolean flat = player.isVisuallySwimming() || player.isFallFlying() || sleeping;
        boolean crouch = player.isCrouching() && !flat;
        float headYaw = Mth.rotLerp(partial,player.yHeadRotO,player.yHeadRot);
        float yaw = sleeping && player.getBedOrientation()!=null ? player.getBedOrientation().toYRot()
                : Anatomy.bodyYaw(player,headYaw,partial);
        Quaternionf base = new Quaternionf().rotationY((float)Math.toRadians(-yaw));
        // AvatarRenderer offsets the entire crouching model before applying its .9375 scale.
        Vec3 origin = Anatomy.origin(player,partial).add(0,.016*pixel-(crouch ? player.getScale()/8. : 0),0);
        Vec3 hip = shift(origin,base,0,12,crouch ? -4 : 0);
        if (flat) {
            base.rotateX((float)(Math.PI*.5 + (player.isFallFlying() ? Math.toRadians(player.getXRot(partial)) : 0)));
            hip = shift(origin.add(0,5*pixel,0),base,0,-4,0);
        }
        var swing = player.getCurrentSwing();
        float progress = swing == null ? 0 : player.getSwingAnimation(partial);
        HumanoidArm active = swing == null ? null : swing.hand().asArm(player.getMainArm());
        float twist = Mth.sin(Mth.sqrt(progress)*Mth.TWO_PI)*(active==HumanoidArm.LEFT ? .2f : -.2f);
        Quaternionf shoulders = new Quaternionf(base).rotateY(twist);
        Quaternionf spine = new Quaternionf(shoulders).rotateX(crouch ? .5f : 0);
        // The body and head have independent pivots when the player sneaks.
        Vec3 top = crouch ? shift(origin,base,0,20.8,0) : shift(hip,base,0,12,0);
        Vec3 neck = crouch ? shift(top,base,0,-1,0) : top;
        add("lower_torso",BodyPart.TORSO,-1,shift(top,spine,0,-9,0),spine,8,6,4);
        add("upper_torso",BodyPart.TORSO,0,shift(top,spine,0,-3,0),spine,8,6,4);
        Quaternionf head = new Quaternionf(base);
        float pitch = flat ? -Mth.PI/4 : (float)Math.toRadians(player.getXRot(partial));
        if (!sleeping) head.rotateY((float)Math.toRadians(yaw-headYaw)).rotateX(pitch);
        // Skip the missing part before appending limb chains so their parent indices stay valid.
        if (!headMissing) add("head",BodyPart.HEAD,1,shift(neck,head,0,4,0),head,8,8,8);
        float stride = Anatomy.stride(player,partial);
        float age = player.tickCount+partial;
        for (int side=1;side>=-1;side-=2) {
            HumanoidArm arm = side>0 ? HumanoidArm.LEFT : HumanoidArm.RIGHT;
            var hand = arm==player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            float x = stride*side-(player.isPassenger() ? Mth.PI/5 : 0);
            if (player.isUsingItem() && player.getUsedItemHand()==hand) x=-1.28f;
            else if (!player.getItemInHand(hand).isEmpty()) x=x*.5f-Mth.PI/10;
            float y = twist, z = side*(Mth.cos(age*.09f)+1)*.05f;
            x += (crouch ? .4f : 0) - side*Mth.sin(age*.067f)*.05f - (side>0 ? twist : 0);
            if (arm==active && swing.animation().type()==SwingAnimationType.WHACK) {
                float arc = Mth.sin(progress*Mth.PI);
                x -= Mth.sin(Ease.outQuart(progress)*Mth.PI)*1.2f+arc*(.7f-pitch)*.75f;
                y += 2*twist;
                z += .4f*arc;
            }
            Quaternionf q = new Quaternionf(base).rotateZYX(z,y,x);
            Vec3 shoulder = shift(top,shoulders,5*side,-2,0);
            append(side>0 ? BodyPart.LEFT_ARM : BodyPart.RIGHT_ARM,1,shift(shoulder,q,side,2,0),q);
        }
        for (int side=1;side>=-1;side-=2) {
            var leg = new Quaternionf(base);
            if (player.isPassenger()) leg.rotateZYX(.07854f*side,.31416f*side,-1.41372f);
            else leg.rotateZYX(.005f*side,.005f*side,-stride*1.4f*side);
            append(side>0 ? BodyPart.LEFT_LEG : BodyPart.RIGHT_LEG,0,shift(hip,base,1.9*side,0,0),leg);
        }
        return List.copyOf(bones);
    }

    private void append(BodyPart part, int parent, Vec3 start, Quaternionf upper) {
        LimbState limb = injuries.apply(part);
        if (limb.retained()==0) return;
        boolean left = part==BodyPart.LEFT_ARM || part==BodyPart.LEFT_LEG;
        boolean arm = part.isArm();
        String prefix = left ? "left_" : "right_";
        add(prefix+(arm?"upper_arm":"thigh"),part,parent,shift(start,upper,0,-3,0),upper,4,6,4);
        if (limb.retained()==1) return;
        Vec3 hinge = shift(start,upper,0,-6,0);
        Quaternionf lower = upper;
        if ((limb.fractures() & LimbState.JOINT)!=0)
            lower = new Quaternionf(upper).rotateZ(arm==left ? .18f : -.18f).rotateX(arm ? -.85f : .75f);
        add(prefix+(arm?"lower_arm":"shin"),part,bones.size()-1,shift(hinge,lower,0,-2,0),lower,4,4,4);
        if (limb.retained()==3)
            add(prefix+(arm?"hand":"foot"),part,bones.size()-1,shift(hinge,lower,0,-5,0),lower,4,2,4);
    }

    private void add(String name, BodyPart part, int parent, Vec3 center, Quaternionf q, int w, int h, int d) {
        bones.add(new Segment(name,part,parent,center,new Vec3(w*pixel*.5,h*pixel*.5,d*pixel*.5),q));
    }
}
