package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.ModelRig;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.fish.Pufferfish;
import net.minecraft.world.entity.animal.squid.Squid;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Compare the real vanilla model's animated vertices to the independent common-side boxes. */
final class AquaticRenderCheck {
    private AquaticRenderCheck() {}

    static void run(Minecraft mc) {
        int count=0;
        int nextId=-31_000_000;
        for (var type:List.of(EntityTypes.SQUID,EntityTypes.GLOW_SQUID,EntityTypes.COD,
                EntityTypes.SALMON,EntityTypes.PUFFERFISH,EntityTypes.TROPICAL_FISH,
                EntityTypes.TADPOLE,EntityTypes.DOLPHIN)) {
            for (boolean wet:new boolean[]{false,true}) {
                Mob mob=type.create(mc.level,EntitySpawnReason.COMMAND);
                if (mob==null) throw new AssertionError("No aquatic model for "+type);
                // Client-only probes never enter the world, so the server doesn't assign their IDs.
                mob.setId(nextId--);
                mob.setPos(3.5,wet?186.2:180.2,3.5);
                mob.setOldPosAndRot();
                mob.baseTick();
                if (mob.isInWater()!=wet) throw new AssertionError("Incorrect water fixture for "+type);
                mob.tickCount=37;
                mob.yBodyRotO=-31;
                mob.yBodyRot=-15;
                mob.yHeadRotO=-27;
                mob.yHeadRot=-18;
                mob.setXRot(12);
                mob.setDeltaMovement(.12,.02,-.04);
                if (mob instanceof Squid squid) {
                    squid.xBodyRotO=-72;
                    squid.xBodyRot=14;
                    squid.zBodyRotO=28;
                    squid.zBodyRot=80;
                    squid.oldTentacleAngle=.15f;
                    squid.tentacleAngle=1.36f;
                }
                int variants=mob instanceof Pufferfish?3:mob instanceof Squid?2:1;
                for (int variant=0;variant<variants;variant++) {
                    if (mob instanceof Pufferfish fish) fish.setPuffState(variant);
                    if (mob instanceof Squid squid) squid.setBaby(variant==1);
                    for (float partial:new float[]{0,.43f,1}) count+=compare(mc,mob,partial);
                }
            }
        }
        System.out.println("ABJECTION_AQUATIC_MATCHED "+count+" animated boxes on land and in water");
        count=0;
        for(var type:List.of(EntityTypes.ZOMBIE,EntityTypes.SKELETON,EntityTypes.CREEPER,EntityTypes.SPIDER,
                EntityTypes.IRON_GOLEM,EntityTypes.WOLF,EntityTypes.COW,EntityTypes.CHICKEN,EntityTypes.ENDERMAN)) {
            Mob mob=type.create(mc.level,EntitySpawnReason.COMMAND);
            mob.setId(nextId--);
            mob.setPos(3.5,180.2,3.5);
            mob.setOldPosAndRot();
            mob.tickCount=52;
            mob.yBodyRotO=-34;
            mob.yBodyRot=22;
            mob.yHeadRotO=-18;
            mob.yHeadRot=35;
            mob.setXRot(18);
            mob.setAggressive(true);
            mob.walkAnimation.update(.85f,.9f,1);
            for(float partial:new float[]{0,.45f,1}) count+=compare(mc,mob,partial);
        }
        System.out.println("ABJECTION_LAND_MATCHED "+count+" animated boxes");
    }

    private static int compare(Minecraft mc,Mob mob,float partial) {
        var dispatch=mc.getEntityRenderDispatcher();
        var state=dispatch.extractEntity(mob,partial);
        var commands=new SubmitNodeStorage();
        dispatch.getRenderer(state).submit(state,new PoseStack(),commands,new CameraRenderState());
        Map<String,Segment> rig=new HashMap<>();
        for (var part:Anatomy.rest(mob,partial)) rig.put(part.name(),part);
        Set<String> matched=new HashSet<>();
        var origin=new Vec3(state.x,state.y,state.z);
        String label=mob.getType()+" wet="+mob.isInWater()+" baby="+mob.isBaby()+" partial="+partial;
        commands.drainPhases(phase->phase.sortInto((node,last)->{
            if (node instanceof ModelFeatureRenderer.Submit<?> draw && draw.model() instanceof EntityModel<?>
                    && !draw.renderType().isOutline()) compareLayer(draw,rig,origin,matched,label);
        }));
        rig.keySet().removeAll(matched);
        if (matched.isEmpty() || !rig.isEmpty()) throw new AssertionError(label+" unmatched "+rig.keySet());
        return matched.size();
    }

    private static <S> void compareLayer(ModelFeatureRenderer.Submit<S> draw,Map<String,Segment> rig,
                                         Vec3 origin,Set<String> matched,String label) {
        var model=draw.model();
        var matrices=new PoseStack();
        matrices.mulPose(draw.pose().pose());
        model.setupAnim(draw.state());
        try {
            model.root().visit(matrices,(stack,path,index,cube)->{
                String id=ModelRig.key(path,index);
                Segment part=rig.get(id);
                if (part==null || !matched.add(id)) return;
                var h=part.half();
                for (var polygon:cube.polygons) for (var vertex:polygon.vertices()) {
                    var v=stack.pose().transformPosition(vertex.worldX(),vertex.worldY(),vertex.worldZ(),new Vector3f());
                    var local=part.toLocal(origin.add(v.x,v.y,v.z));
                    // A zero-width fin is padded by the collision rig by 0.00625 blocks per side.
                    if (miss(local.x,h.x) || miss(local.y,h.y) || miss(local.z,h.z))
                        throw new AssertionError(label+" "+id+" vertex "+local+" outside corners "+h);
                }
            });
        } finally {
            model.resetPose();
        }
    }

    private static boolean miss(double point,double half) {
        return Math.abs(Math.abs(point)-half)>(half<=.0063?.0064:.0004);
    }
}
