package io.github.safedecimal.decayingaftermath.compat;

import io.github.safedecimal.decayingaftermath.anatomy.Segment;
import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.ragdola.*;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Lookup only. Lifetime and camera ownership belong to RAgDOLA and Aftermath. */
public final class ClientMedicalRagdolls {
    private ClientMedicalRagdolls(){}
    private static RagBody corpse(int id,UUID uuid){
        var world=Minecraft.getInstance().level;
        if(world!=null)for(var b:RagWorld.bodies(world))
            if(b.dead()&&b.appearance().entity()==id&&b.owner().equals(uuid))return b;
        return null;
    }
    public static boolean pinDeath(int id,UUID uuid){return corpse(id,uuid)!=null;}
    public static Vec3 origin(LivingEntity entity,BodyPart part){
        for(var s:RagWorld.pose(entity))if(s.part()==part)return s.center();
        return null;
    }
    public static Vec3 deathOrigin(int id,UUID uuid,BodyPart part){
        var b=corpse(id,uuid);
        if(b!=null)for(var s:b.segments())if(s.part()==part)return s.center();
        return null;
    }
    private static Segment chest(int id,UUID uuid){
        var b=corpse(id,uuid);
        if(b!=null)for(var s:b.segments())if(s.name().equals("upper_torso"))return s;
        return null;
    }
    public static Vec3 neckOrigin(int id,UUID uuid) {
        var s=chest(id,uuid);
        return s==null?null:s.toWorld(new Vec3(0,s.half().y,0));
    }
    public static Vec3 neckDirection(int id,UUID uuid) {
        var s=chest(id,uuid);
        return s==null?new Vec3(0,1,0):s.rotate(new Vec3(0,1,0));
    }
}
