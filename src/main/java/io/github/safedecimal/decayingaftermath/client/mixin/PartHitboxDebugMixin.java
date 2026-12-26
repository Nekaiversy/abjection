package io.github.safedecimal.decayingaftermath.client.mixin;

import io.github.safedecimal.decayingaftermath.anatomy.Anatomy;
import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.ragdola.RagWorld;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.debug.DebugValueAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs only in the vanilla entity-hitbox debug pass. Lines use normal depth testing. */
@Mixin(EntityHitboxDebugRenderer.class)
abstract class PartHitboxDebugMixin {
    @Inject(method="showHitboxes",at=@At("HEAD"),cancellable=true)
    private void abjection$parts(Entity entity, float partial, boolean server, CallbackInfo ci) {
        if (entity instanceof EnderDragonPart) { ci.cancel(); return; }
        if (!(entity instanceof LivingEntity living)
                || !(Anatomy.segmented(entity) || entity instanceof EnderDragon)) return;
        ci.cancel();
        if (server || RagWorld.live(living)!=null || !living.isAlive()) return;
        abjection$draw(Anatomy.rest(living),entity.getPosition(partial).subtract(entity.position()));
    }

    // Ragdolls may have outlived their source entity or moved outside its original culling bounds.
    @Inject(method="emitGizmos",at=@At("TAIL"))
    private void abjection$bodies(double x,double y,double z,DebugValueAccess access,Frustum frustum,float partial,CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (mc.level==null) return;
        for (var body : RagWorld.bodies(mc.level)) {
            if (!frustum.isVisible(body.bounds())) continue;
            Entity source = mc.level.getEntity(body.appearance().entity());
            if (source!=null && source.getUUID().equals(body.owner()) && source.isInvisible()) continue;
            abjection$draw(body.renderPose(mc.level.getGameTime(),partial),Vec3.ZERO);
        }
    }

    @Unique private static void abjection$draw(List<Segment> bones, Vec3 offset) {
        Vec3[] vertices=new Vec3[8];
        for (int index=0;index<bones.size();index++) {
            Segment bone=bones.get(index);
            int color=abjection$color(bone,index);
            Vec3 h=bone.half();
            for (int i=0;i<8;i++) {
                Vec3 corner = new Vec3((i&1)==0?-h.x:h.x,(i&2)==0?-h.y:h.y,(i&4)==0?-h.z:h.z);
                vertices[i]=bone.toWorld(corner).add(offset);
                for (int bit=1;bit<=4;bit<<=1) if ((i&bit)!=0)
                    Gizmos.line(vertices[i^bit],vertices[i],color,1.7f).withEntityHitboxes();
            }
        }
    }

    @Unique private static int abjection$color(Segment bone, int index) {
        int rgb=switch (bone.part()) {
            case HEAD -> 0xff3535;
            case TORSO -> bone.name().equals("lower_torso") ? 0xffe018 : 0xff8b19;
            case LEFT_ARM -> 0x27e974;
            case RIGHT_ARM -> 0x298aff;
            case LEFT_LEG -> 0x9f53ff;
            case RIGHT_LEG -> 0xfe43b4;
        };
        float light = switch (bone.name()) {
            case "head","body","upper_torso","lower_torso","left_upper_arm","right_upper_arm","left_thigh","right_thigh" -> 0;
            case "left_lower_arm","right_lower_arm","left_shin","right_shin" -> .25f;
            case "left_hand","right_hand","left_foot","right_foot" -> .5f;
            default -> .55f*((index*23)%64)/64f;
        };
        int r=rgb>>16,g=rgb>>8&255,b=rgb&255;
        return 0xff000000 | (r+Math.round((255-r)*light))<<16 | (g+Math.round((255-g)*light))<<8 | b+Math.round((255-b)*light);
    }
}
