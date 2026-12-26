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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Common R15 skin-pixel geometry. No model or camera state is needed on a dedicated server. */
final class PlayerPose {
    private final List<Segment> bones = new ArrayList<>(15);
    private final double pixel;
    private final Function<BodyPart,LimbState> injuries;

    private PlayerPose(Player player) {
        pixel = .9375 * player.getScale() / 16;
        if (player instanceof ServerPlayer server && ServerMedicalSystem.isReady(server)) {
            var snapshot = ServerMedicalSystem.get(server).snapshot();
            injuries = part -> snapshot.part(part).limb();
        } else if (player.level().isClientSide()) {
            var visual = ClientMedicalVisuals.forLiving(player);
            injuries = part -> visual == null ? LimbState.HEALTHY : MedicalVisualPayload.limb(visual.flags(part.ordinal()));
        } else injuries = part -> LimbState.HEALTHY;
    }

    static List<Segment> build(Player player, boolean corpse) { return new PlayerPose(player).segments(player, corpse); }

    private Vec3 shift(Vec3 origin, Quaternionf frame, double x, double y, double z) {
        return origin.add(Segment.transform(frame, new Vec3(x*pixel,y*pixel,z*pixel),1));
    }

    private List<Segment> segments(Player player, boolean corpse) {
        boolean sleeping = player.isSleeping();
        boolean flat = player.isVisuallySwimming() || player.isFallFlying() || sleeping;
        boolean crouch = player.isCrouching() && !flat;
        float yaw = sleeping && player.getBedOrientation()!=null ? player.getBedOrientation().toYRot() : player.yBodyRot;
        Quaternionf base = new Quaternionf().rotationY((float)Math.toRadians(-yaw));
        Vec3 hip = player.position().add(0,(crouch ? 10 : 12)*pixel,0);
        if (flat) {
            base.rotateX((float)(Math.PI*.5 + (player.isFallFlying() ? Math.toRadians(player.getXRot()) : 0)));
            hip = shift(player.position().add(0,5*pixel,0),base,0,-4,0);
        } else if (crouch) hip = shift(hip,base,0,0,-2);
        Quaternionf spine = new Quaternionf(base).rotateX(crouch ? .5f : 0);
        Vec3 neck = shift(hip,spine,0,12,0);
        add("lower_torso",BodyPart.TORSO,-1,shift(hip,spine,0,3,0),spine,8,6,4);
        add("upper_torso",BodyPart.TORSO,0,shift(hip,spine,0,9,0),spine,8,6,4);
        Quaternionf head = new Quaternionf(base);
        if (!sleeping) head.rotateY((float)Math.toRadians(yaw-player.yHeadRot))
                .rotateX(flat ? -1.1f : (float)Math.toRadians(player.getXRot()));
        if (!(corpse && player instanceof ServerPlayer server && ServerMedicalSystem.get(server).headBlownOff()))
            add("head",BodyPart.HEAD,1,shift(neck,head,0,4,0),head,8,8,8);
        float stride = (float)Math.cos(player.walkAnimation.position()*.6662f)*Math.min(1,player.walkAnimation.speed());
        boolean leftHand = player.getMainArm() == HumanoidArm.LEFT;
        float arm = player.isPassenger() ? -.63f : crouch ? .1f : 0;
        float leg = player.isPassenger() ? -1.36f : crouch ? -.18f : 0;
        float main = lift(player,InteractionHand.MAIN_HAND);
        float off = lift(player,InteractionHand.OFF_HAND);
        append(BodyPart.LEFT_ARM,1,shift(neck,base,6,0,0),
                new Quaternionf(base).rotateX(arm-stride+(leftHand ? main : off)));
        append(BodyPart.RIGHT_ARM,1,shift(neck,base,-6,0,0),
                new Quaternionf(base).rotateX(arm+stride+(leftHand ? off : main)));
        append(BodyPart.LEFT_LEG,0,shift(hip,base,2,0,0),new Quaternionf(base).rotateX(leg+stride*1.4f));
        append(BodyPart.RIGHT_LEG,0,shift(hip,base,-2,0,0),new Quaternionf(base).rotateX(leg-stride*1.4f));
        return List.copyOf(bones);
    }

    private static float lift(Player player, InteractionHand hand) {
        if (player.isUsingItem() && player.getUsedItemHand()==hand) return -1.28f;
        return player.getItemInHand(hand).isEmpty() ? 0 : -.27f;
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
            lower = new Quaternionf(upper).rotateX(arm ? -.85f : .75f).rotateZ(arm==left ? .18f : -.18f);
        add(prefix+(arm?"lower_arm":"shin"),part,bones.size()-1,shift(hinge,lower,0,-2,0),lower,4,4,4);
        if (limb.retained()==3)
            add(prefix+(arm?"hand":"foot"),part,bones.size()-1,shift(hinge,lower,0,-5,0),lower,4,2,4);
    }

    private void add(String name, BodyPart part, int parent, Vec3 center, Quaternionf q, int w, int h, int d) {
        bones.add(new Segment(name,part,parent,center,new Vec3(w*pixel*.5,h*pixel*.5,d*pixel*.5),q));
    }
}
