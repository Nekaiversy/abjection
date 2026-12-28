package io.github.safedecimal.decayingaftermath.compat;

import io.github.safedecimal.decayingaftermath.medical.BodyPart;
import io.github.safedecimal.decayingaftermath.ragdola.*;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Lookup only. Lifetime and camera ownership belong to RAgDOLA and Aftermath. */
public final class ClientMedicalRagdolls {
    private ClientMedicalRagdolls(){}
    public static RagBody corpse(int id,UUID uuid){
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
}
