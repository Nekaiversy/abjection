package io.github.safedecimal.decayingaftermath.anatomy;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import static io.github.safedecimal.decayingaftermath.medical.BodyPart.*;

/** Shared dimension-relative rigs. Native dimensions already include age, size and attribute scale. */
final class MobPose {
    private final List<Segment> bones = new ArrayList<>(10);
    final LivingEntity entity;
    final float partial;
    private final Vec3 origin;
    private final Quaternionf frame;
    private final Quaternionf gaze;
    private final float headYawOffset, headPitch;
    private final double w, h;
    private final float step, phase;
    private final String id;

    static List<Segment> build(LivingEntity entity,float partial) {
        var pose = new MobPose(entity,partial);
        pose.build();
        var parts=List.copyOf(pose.bones);
        if (!MobInjuries.injured(entity)) return parts;
        return MobPosture.apply(parts,MobInjuries.state(entity),pose.origin,pose.frame,
                entity.level().getGameTime(),entity.tickCount+partial,pose.step,
                entity.getDeltaMovement().horizontalDistanceSqr()>.00001 || entity.walkAnimation.speed(partial)>.005);
    }

    private MobPose(LivingEntity entity,float partial) {
        this.entity = entity;
        this.partial = partial;
        origin = Anatomy.origin(entity,partial);
        float headYaw=Mth.rotLerp(partial,entity.yHeadRotO,entity.yHeadRot);
        float yaw=Anatomy.bodyYaw(entity,headYaw,partial);
        frame = new Quaternionf().rotationY((float)Math.toRadians(-yaw));
        headYawOffset = Mth.wrapDegrees(headYaw - yaw) * Mth.DEG_TO_RAD;
        headPitch = entity instanceof Sheep sheep ? sheep.getHeadEatAngleScale(partial)
                : entity.getXRot(partial) * Mth.DEG_TO_RAD;
        gaze = new Quaternionf(frame).rotateY(-headYawOffset).rotateX(headPitch);
        w = Math.max(.01,entity.getBbWidth());
        h = Math.max(.01,entity.getBbHeight());
        phase = (entity.tickCount+partial)*.32f;
        step = Anatomy.stride(entity,partial);
        id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
    }

    private void build() {
        if (entity instanceof EnderDragon dragon) { dragon(dragon); return; }
        boolean overridden = Profiles.overridden(entity);
        var nativeModel = overridden ? List.<Profiles.ModelPart>of() : Profiles.model(entity);
        if (!nativeModel.isEmpty()) {
            var gait = switch (id) {
                case "cow", "mooshroom", "pig", "sheep", "creeper", "goat", "polar_bear", "panda",
                        "llama", "trader_llama", "hoglin", "zoglin", "wolf" -> ModelRig.Gait.QUADRUPED;
                case "zombie", "zombie_villager", "husk", "drowned", "frostbite" -> ModelRig.Gait.ZOMBIE;
                case "skeleton", "stray", "bogged", "parched", "wither_skeleton", "giant",
                        "piglin", "piglin_brute", "zombified_piglin" -> ModelRig.Gait.HUMANOID;
                case "chicken" -> ModelRig.Gait.BIRD;
                case "spider", "cave_spider" -> ModelRig.Gait.SPIDER;
                case "enderman" -> ModelRig.Gait.ENDERMAN;
                case "iron_golem" -> ModelRig.Gait.IRON_GOLEM;
                case "villager", "wandering_trader", "witch" -> ModelRig.Gait.VILLAGER;
                case "warden" -> ModelRig.Gait.WARDEN;
                default -> ModelRig.Gait.GENERIC;
            };
            float headDrop = entity instanceof Sheep sheep
                    ? 9 * sheep.getHeadEatPositionScale(partial) * sheep.getAgeScale() : 0;
            float walkSpeed = entity.isPassenger() ? 0 : entity.walkAnimation.speed(partial);
            var motion = new ModelRig.Motion(headYawOffset, headPitch, headDrop,
                    entity.walkAnimation.position(partial), walkSpeed, entity.tickCount + partial,
                    entity instanceof net.minecraft.world.entity.Mob mob && mob.isAggressive(),entity.getSwingAnimation(partial));
            bones.addAll(ModelRig.segments(origin, nativeModel, frame, entity.getScale(), gait, motion,
                    AquaticPose.sample(entity, id, partial)));
            if (!bones.isEmpty()) return;
        }
        var profile = Profiles.of(entity);
        if (!profile.bones().isEmpty()) {
            for (var b : profile.bones()) {
                Vec3 c=b.center(), s=b.size(), r=b.rotation().scale(Math.PI/180);
                box(b.name(),b.part(),b.parent(),c.x,c.y,c.z,s.x,s.y,s.z,new Quaternionf(frame)
                        .rotateXYZ((float)r.x,(float)r.y,(float)r.z));
            }
            return;
        }
        if (!overridden && VanillaQuadruped.build(this)) return;
        var shape = profile.shape();
        if (shape==Profiles.Shape.AUTO)
            shape = h > w*1.6 ? Profiles.Shape.HUMANOID : h > w*.68 ? Profiles.Shape.QUADRUPED : Profiles.Shape.FISH;
        switch (shape) {
            case HUMANOID, VILLAGER, GOLEM -> humanoid(shape);
            case QUADRUPED, HORSE, LONG_NECK, CREEPER, TURTLE -> quadruped(shape);
            case SPIDER -> spider();
            case FLYER, BIRD, INSECT -> flying(shape);
            case FISH, GUARDIAN -> fish(shape==Profiles.Shape.GUARDIAN);
            case SQUID, GHAST, NAUTILUS -> tentacles(shape);
            case AUTO -> throw new IllegalStateException("Unknown rig");
            case CUBE -> {
                // The whole cube is hittable, split at its centre instead of adding an overlapping shell.
                box("body",TORSO,-1,0,.25,0,1,.5,1);
                box("head",HEAD,0,0,.75,0,1,.5,1);
            }
            case SHULKER -> {
                box("body",TORSO,-1,0,.22,0,1,.44,1);
                box("shell",TORSO,0,0,.75,0,1,.5,1);
                box("head",HEAD,0,0,.49,0,.48,.28,.48);
            }
            case WITHER -> {
                box("body",TORSO,-1,0,.52,0,1,.51,.66);
                head(0,.89,0,.9,.22,.82);
                for (int i : SIGNS) {
                    box(side(i)+"arm",arm(i),0,.83*i,.68,0,.94,.12,.39);
                    box(i>0?"head_left":"head_right",HEAD,bones.size()-1,1.26*i,.82,0,.68,.19,.72);
                }
                box("tail",TORSO,0,0,.18,-.12,.33,.36,.33);
            }
            case BLAZE -> {
                box("body",TORSO,-1,0,.49,0,.42,.38,.42);
                head(0,.83,0,.82,.31,.82);
                for (int i=0;i<12;i++) {
                    double a = i*Math.PI*.5+phase*(i<4?-.55:.4), r=i<4?.77:i<8?.53:.36;
                    box("rod_"+i,TORSO,0,r*Math.cos(a),.64-.21*(i/4)+.05*Math.sin(a),r*Math.sin(a),.18,.25,.18);
                }
            }
            case BREEZE -> {
                box("body",TORSO,-1,0,.42,0,.81,.39,.81);
                head(0,.81,0,.83,.35,.83);
                box("tail",TORSO,0,0,.12,0,.36,.24,.36);
            }
            case STRIDER -> {
                box("body",TORSO,-1,0,.61,0,.97,.59,.94);
                head(0,.65,.44,.9,.38,.22);
                for (int i : SIGNS) limb(side(i)+"leg",leg(i),.26*i,.34,0,.19,.34,.18,step*i);
            }
            case WORM -> {
                box("body",TORSO,-1,0,.5,0,.66,.92,.55);
                head(0,.47,.44,.64,.72,.38);
                for (int i=0;i<3;i++)
                    box("tail_"+i,TORSO,i==0?0:bones.size()-1,.07*Math.sin(phase+i),.39-i*.07,
                            -.37-i*.17,.54-.13*i,.7-.16*i,.22);
            }
            case SNOWMAN -> {
                box("body",TORSO,-1,0,.24,0,1,.48,1);
                box("chest",TORSO,0,0,.6,0,.78,.32,.78);
                head(1,.87,0,.8,.27,.8);
                for (int i : SIGNS)
                    box(side(i)+"arm",arm(i),1,.73*i,.6,0,.85,.06,.14,new Quaternionf(frame).rotateZ(.31f*i));
            }
        }
    }

    private static final int[] SIGNS={1,-1};
    private static BodyPart arm(int i) {return i>0?LEFT_ARM:RIGHT_ARM;}
    private static BodyPart leg(int i) {return i>0?LEFT_LEG:RIGHT_LEG;}
    private static String side(int i) {return i>0?"left_":"right_";}

    private void humanoid(Profiles.Shape shape) {
        boolean golem=shape==Profiles.Shape.GOLEM, villager=shape==Profiles.Shape.VILLAGER;
        boolean narrow=id.equals("enderman")||id.contains("skeleton")||id.equals("stray")||id.equals("bogged")||id.equals("parched");
        boolean fairy=id.equals("allay")||id.equals("vex");
        double head=entity.isBaby()||fairy?.39:golem?.21:narrow&&id.equals("enderman")?.16:.253;
        double legs=fairy?.12:golem?.32:head>.32?.31:.38;
        double width=golem?.79:villager?.87:.8;
        box("body",TORSO,-1,0,legs+(1-head-legs)*.5,0,width,1-head-legs,golem?.56:.44);
        head(0,1-head*.5,golem?.18:0,golem?.48:.82,head,golem?.49:.82);
        for (int i:SIGNS) {
            double girth=narrow?.19:golem?.27:.37;
            limb(side(i)+"leg",leg(i),i*width*.25,legs,0,girth,legs,girth,-1.4f*step*i);
            if (villager) box(side(i)+"arm",arm(i),0,i*.22,.56,.33,.44,.16,.32);
            else limb(side(i)+"arm",arm(i),i*(width+girth)*.5,1-head,0,girth,
                    id.equals("enderman")?.66:golem?.58:.39,girth,
                    id.contains("zombie") || entity.isUsingItem() ? -1.35f : step*i);
            if (fairy) wing(i,.58,-.2,.77);
        }
    }

    private void quadruped(Profiles.Shape shape) {
        boolean tall=shape==Profiles.Shape.HORSE||shape==Profiles.Shape.LONG_NECK;
        boolean creeper=shape==Profiles.Shape.CREEPER, turtle=shape==Profiles.Shape.TURTLE;
        double legs=creeper?.22:turtle?.24:tall?.43:.36;
        double depth=creeper?.46:tall?1.05:1.19;
        double bodyHeight=creeper?.5:tall?.32:turtle?.63:.48;
        box("body",TORSO,-1,0,legs+bodyHeight*.5,0,tall?.7:.83,bodyHeight,depth);
        if (tall) box("neck",TORSO,0,0,.78,.4,.35,.36,.34,new Quaternionf(frame).rotateX(.34f));
        head(tall?1:0,creeper?.86:tall?.918:turtle?.42:.76,creeper?0:tall?.62:.71,
                creeper?.84:tall?.38:turtle?.31:.55,creeper?.28:tall?.196:turtle?.58:.38,
                creeper?.84:tall?.45:.42);
        for (int i:SIGNS) for (int front:SIGNS) {
            double x=creeper?.2:turtle?.46:.237;
            limb(side(i)+(front>0?"front_leg":"hind_leg"),front>0?arm(i):leg(i),x*i,legs,front*depth*.35,
                    turtle?.44:creeper?.39:.235,legs,turtle?.22:creeper?.41:.24,1.4f*step*i*front);
        }
        if (tall || id.equals("wolf") || id.equals("cat") || id.equals("fox") || id.equals("ocelot"))
            box("tail",TORSO,0,0,legs+.09,-depth*.65,.14,.17,.43,new Quaternionf(frame).rotateX(-.43f));
    }

    private void spider() {
        box("body",TORSO,-1,0,.54,-.11,.44,.7,.63);
        head(0,.56,.29,.36,.57,.29);
        for (int i:SIGNS) for (int k=0;k<4;k++) {
            float turn=(k-1.5f)*.35f+.1f*step*i;
            Quaternionf q=new Quaternionf(frame).rotateY(turn*i).rotateZ(i*1.05f);
            box(side(i)+"leg_"+(k+1),k<2?arm(i):leg(i),0,.39*i,.36,(1.5-k)*.16,.087,.52*w/h,.09,q);
        }
    }

    private void flying(Profiles.Shape shape) {
        boolean bird=shape==Profiles.Shape.BIRD, bee=shape==Profiles.Shape.INSECT;
        box("body",TORSO,-1,0,bird?.51:.48,0,.67,bird?.45:.69,.77);
        head(0,bird?.815:.55,bird?.28:.47,.52,bird?.37:.53,.42);
        for (int i:SIGNS) {
            wing(i,bird?.54:.7,-.02,bird?.23:bee?.55:.79);
            if (bird) limb(side(i)+"leg",leg(i),.175*i,.29,0,.11,.29,.15,step*i);
            if (bee) for (int k=0;k<3;k++)
                limb(side(i)+"leg_"+(k+1),leg(i),.17*i,.26,(k-1)*.22,.05,.22,.065,step*i);
        }
    }

    private void wing(int i, double y, double z, double width) {
        box(side(i)+"wing",arm(i),0,(.32+width*.5)*i,y,z,width,width<.3?.4:.132,.55,
                new Quaternionf(frame).rotateZ(i*.48f*(float)Math.sin(phase*2)));
    }

    private void fish(boolean guardian) {
        box("body",TORSO,-1,0,.5,0,guardian?.9:.47,guardian?.99:.86,guardian?.87:.76);
        head(0,.52,.38,.45,.55,.35);
        box("tail",TORSO,0,0,.48,-.51,.15,.52,.41,new Quaternionf(frame).rotateY(.35f*(float)Math.sin(phase)));
        for (int i:SIGNS)
            box(i>0?"fin_left":"fin_right",arm(i),0,(guardian?.53:.32)*i,.46,0,.23,.14,.28);
    }

    private void tentacles(Profiles.Shape shape) {
        boolean ghast=shape==Profiles.Shape.GHAST, shell=shape==Profiles.Shape.NAUTILUS;
        box("body",TORSO,-1,0,ghast?.54:.67,0,ghast?1:.76,ghast?.88:.76,ghast?1:.81);
        if (shell) head(0,.41,.42,.49,.41,.45);
        int count=ghast?9:8;
        for(int i=0;i<count;i++) {
            double a=i*2*Math.PI/count;
            double x=ghast?(i%3-1)*.33:.254*Math.cos(a), z=ghast?(i/3-1)*.33:.254*Math.sin(a);
            double height=ghast?.3+i%3*.0625:.43;
            box("tentacle_"+i,x>0?LEFT_ARM:RIGHT_ARM,0,x,(ghast?.16:.33)-height*.5,z,.114,height,.12,
                    new Quaternionf(frame).rotateX(.22f*(float)Math.cos(phase+a)));
        }
    }

    // Model pivots and cube centers are separate: a turning head sweeps around the neck.
    void pixelBox(String name,BodyPart part,int parent,double x,double y,double z,double dx,double dy,double dz) {
        double pixel=entity.getScale()/16.;
        Vec3 c=origin.add(0,.001*entity.getScale(),0).add(Segment.transform(frame,new Vec3(x,y,z).scale(pixel),1));
        bones.add(new Segment(name,part,parent,c,new Vec3(dx,dy,dz).scale(pixel*.5),frame));
    }

    void pixelHead(double pivotY,double pivotZ,double dy,double dz,double width,double height,double depth) {
        double pixel=entity.getScale()/16.;
        Vec3 pivot=origin.add(0,.001*entity.getScale(),0).add(Segment.transform(frame,new Vec3(0,pivotY,pivotZ).scale(pixel),1));
        Vec3 center=pivot.add(Segment.transform(gaze,new Vec3(0,dy,dz).scale(pixel),1));
        bones.add(new Segment("head",HEAD,0,center,new Vec3(width,height,depth).scale(pixel*.5),gaze));
    }

    void pixelLegs(double spread,double pivotY,double frontZ,double hindZ,double width,double height,double depth) {
        double pixel=entity.getScale()/16.;
        for(int i:SIGNS)for(int front:SIGNS) {
            var q=new Quaternionf(frame).rotateX(1.4f*step*i*front);
            Vec3 offset=new Vec3(i*spread,pivotY,front>0?frontZ:hindZ).scale(pixel);
            Vec3 pivot=origin.add(0,.001*entity.getScale(),0).add(Segment.transform(frame,offset,1));
            Vec3 center=pivot.add(Segment.transform(q,new Vec3(0,-height*pixel*.5,0),1));
            bones.add(new Segment(side(i)+(front>0?"front_leg":"hind_leg"),front>0?arm(i):leg(i),0,center,
                    new Vec3(width,height,depth).scale(pixel*.5),q));
        }
    }

    private void limb(String name,BodyPart part,double x,double y,double z,double width,double length,
                      double depth,float angle) {
        var q=new Quaternionf(frame).rotateX(angle);
        Vec3 pivot=origin.add(Segment.transform(frame,new Vec3(x*w,y*h,z*w),1));
        Vec3 center=pivot.add(Segment.transform(q,new Vec3(0,-length*h*.5,0),1));
        bones.add(new Segment(name,part,0,center,new Vec3(width*w*.5,length*h*.5,depth*w*.5),q));
    }

    private void head(int parent, double y, double z, double xSize, double ySize, double zSize) {
        box("head",HEAD,parent,0,y,z,xSize,ySize,zSize,gaze);
    }

    private void box(String name, BodyPart part, int parent, double x, double y, double z, double dx, double dy, double dz) {
        box(name,part,parent,x,y,z,dx,dy,dz,frame);
    }

    private void box(String name, BodyPart part, int parent, double x, double y, double z,
                     double dx, double dy, double dz, Quaternionf q) {
        Vec3 center = origin.add(Segment.transform(frame,new Vec3(x*w,y*h,z*w),1));
        bones.add(new Segment(name,part,parent,center,new Vec3(dx*w*.5,dy*h*.5,dz*w*.5),q));
    }

    private void dragon(EnderDragon dragon) {
        EnderDragonPart[] p=dragon.getSubEntities();
        nativePart("body",TORSO,-1,p[2]);
        nativePart("neck",TORSO,0,p[1]);
        nativePart("head",HEAD,1,p[0]);
        for (int i=3;i<6;i++) nativePart("tail_"+(i-2),TORSO,i==3?0:i-1,p[i]);
        nativePart("left_wing",LEFT_ARM,0,p[6]);
        nativePart("right_wing",RIGHT_ARM,0,p[7]);
    }

    private void nativePart(String name, BodyPart part, int parent, EnderDragonPart nativePart) {
        var b=nativePart.getBoundingBox();
        Vec3 offset=Anatomy.origin(nativePart,partial).subtract(nativePart.position());
        bones.add(new Segment(name,part,parent,b.getCenter().add(offset),new Vec3(b.getXsize(),b.getYsize(),b.getZsize()).scale(.5),new Quaternionf()));
    }
}
