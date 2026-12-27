package io.github.safedecimal.decayingaftermath.anatomy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;

/** The server persists exact model paths. Two tentacles on the same side are separate limbs. */
public final class MobInjuries {
    enum Role { ARM, LEG, PAW, OTHER }
    record Loss(String name, BodyPart part, Role role, int keep) {
        static final Codec<Loss> CODEC=RecordCodecBuilder.create(i->i.group(
                Codec.string(1,96).fieldOf("bone").forGetter(Loss::name),
                Codec.intRange(2,5).xmap(v->BodyPart.values()[v],BodyPart::ordinal).fieldOf("part").forGetter(Loss::part),
                Codec.intRange(0,3).xmap(v->Role.values()[v],Role::ordinal).fieldOf("role").forGetter(Loss::role),
                Codec.intRange(0,15).fieldOf("keep").forGetter(Loss::keep)
        ).apply(i,Loss::new));
    }
    record State(List<Loss> losses,long downUntil) {
        static final State HEALTHY=new State(List.of(),0);
        static final Codec<State> CODEC=RecordCodecBuilder.create(i->i.group(
                Loss.CODEC.listOf(0,64).fieldOf("losses").forGetter(State::losses),
                Codec.LONG.fieldOf("down_until").forGetter(State::downUntil)
        ).apply(i,State::new));

        int count(Role role) {
            int n=0;
            for (var cut:losses) if (cut.role==role) n++;
            return n;
        }
        boolean missing(BodyPart part) {
            for (var cut:losses) if (cut.part==part && (cut.role==Role.ARM || cut.role==Role.LEG)) return true;
            return false;
        }
        boolean crawling() { return missing(BodyPart.LEFT_LEG) && missing(BodyPart.RIGHT_LEG); }
        boolean armless() { return missing(BodyPart.LEFT_ARM) && missing(BodyPart.RIGHT_ARM); }
        boolean prone(long now) { return crawling() || downUntil>now || count(Role.PAW)>=3; }
        double strength(boolean leftHanded) {
            if (armless()) return 0;
            if (missing(leftHanded?BodyPart.LEFT_ARM:BodyPart.RIGHT_ARM)) return .38;
            return count(Role.ARM)>0?.68:1;
        }
        double speed(long now) {
            if (crawling()) return armless()?0:count(Role.ARM)>0?.095:.18;
            if (downUntil>now || count(Role.PAW)>=4) return 0;
            if (count(Role.LEG)>0) return .42;
            return switch (count(Role.PAW)) {
                case 0 -> 1;
                case 1 -> .63;
                case 2 -> .31;
                default -> .1;
            };
        }
        State cut(Loss injury) {
            var updated=new ArrayList<>(losses);
            for (var old:losses) if (old.name.equals(injury.name)) {
                if (old.keep<=injury.keep) return this;
                updated.remove(old);
            }
            if (updated.size()>=64) return this;
            updated.add(injury);
            return new State(List.copyOf(updated),downUntil);
        }
    }

    private static final Identifier SPEED=Identifier.fromNamespaceAndPath("abjection","limb_support");
    private static final Identifier JUMP=Identifier.fromNamespaceAndPath("abjection","limb_jump");
    private static AttachmentType<State> injuries;
    private MobInjuries() {}

    public static void register() {
        injuries=AttachmentRegistry.create(Identifier.fromNamespaceAndPath("abjection","limb_injuries"),
                builder->builder.persistent(State.CODEC).syncWith(ByteBufCodecs.fromCodecWithRegistries(State.CODEC),
                        AttachmentSyncPredicate.all()));
    }
    static State state(LivingEntity e) {
        return injuries==null || !(e instanceof Mob) ? State.HEALTHY : e.getAttachedOrElse(injuries,State.HEALTHY);
    }
    public static boolean injured(LivingEntity e) { return !state(e).losses.isEmpty(); }
    public static boolean armless(Mob mob) { return state(mob).armless(); }
    public static float attackStrength(Mob mob) {
        return (float)state(mob).strength(mob.getMainArm()==HumanoidArm.LEFT);
    }
    public static boolean prone(Mob mob) {
        var state=state(mob);
        return !state.losses.isEmpty() && state.prone(mob.level().getGameTime());
    }
    public static EntityDimensions dimensions(Mob mob, Pose pose, EntityDimensions original) {
        if (pose!=Pose.STANDING || !prone(mob)) return original;
        float height=Math.min(original.height(), Math.max(original.width()*.83f,original.height()*.29f));
        return original.scale(1,height/original.height()).withEyeHeight(height*.76f);
    }

    static Role role(Mob mob, Segment s) {
        String name=ModelRig.leaf(s.name());
        if (name.contains("tentacle") || name.contains("wing") || name.contains("fin") || name.contains("flipper"))
            return Role.OTHER;
        return switch (Profiles.of(mob).shape()) {
            case CREEPER, QUADRUPED, HORSE, LONG_NECK, TURTLE, SPIDER -> Role.PAW;
            default -> s.part().isLeg()?Role.LEG:Role.ARM;
        };
    }

    static boolean cut(Mob mob, Segment root, int keep) {
        State old=state(mob);
        State updated=old.cut(new Loss(root.name(),root.part(),role(mob,root),keep));
        if (old==updated) return false;
        mob.setAttached(injuries,updated);
        apply(mob,updated,mob.level().getGameTime());
        mob.refreshDimensions();
        return true;
    }

    /** Independent of target acquisition, so wandering, fleeing and melee all use the same support. */
    public static void tick(Mob mob) {
        if (!(mob.level() instanceof ServerLevel level) || !mob.isAlive()) return;
        State state=state(mob);
        if (state.losses.isEmpty()) return;
        long now=level.getGameTime();
        if (!state.prone(now) && (state.count(Role.LEG)==1 || state.count(Role.PAW)>0)
                && mob.onGround() && !mob.isPassenger() && !mob.isInWater()
                && mob.getDeltaMovement().horizontalDistanceSqr()>.00012
                && Math.floorMod(now+mob.getId()*17L,67)==0) {
            state=new State(state.losses,now+16);
            mob.setAttached(injuries,state);
        }
        apply(mob,state,now);
    }

    /** Mob.setSpeed sets both the forward input and the speed used by travelInAir
     * for grounded acceleration. Applying the full penalty to each would square
     * the intended slowdown and put a crawl below the movement dead zone. */
    static double movementFactor(double speed,boolean groundNavigation) {
        return groundNavigation ? Math.sqrt(speed) : speed;
    }

    private static void apply(Mob mob,State state,long now) {
        double speed=state.speed(now);
        modifier(mob.getAttribute(Attributes.MOVEMENT_SPEED),SPEED,
                movementFactor(speed,mob.getNavigation() instanceof GroundPathNavigation));
        modifier(mob.getAttribute(Attributes.JUMP_STRENGTH),JUMP,speed==1?1:speed>.5?.5:0);
        if (speed<1) mob.setSprinting(false);
        if (speed==0) {
            mob.getNavigation().stop();
            mob.setSpeed(0);
            mob.setXxa(0);
            mob.setZza(0);
            mob.setJumping(false);
            // Keep gravity, currents and externally applied knockback.
        }
        if (state.armless()) {
            if (mob.getTarget()!=null) mob.setTarget(null);
            mob.setAggressive(false);
            if (mob.isUsingItem()) mob.stopUsingItem();
        }
    }

    private static void modifier(net.minecraft.world.entity.ai.attributes.AttributeInstance attr, Identifier id, double scale) {
        if (attr==null) return;
        var before=attr.getModifier(id);
        if (scale==1) {
            if (before!=null) attr.removeModifier(id);
        } else if (before==null || before.amount()!=scale-1) {
            attr.addOrUpdateTransientModifier(new AttributeModifier(id,scale-1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
