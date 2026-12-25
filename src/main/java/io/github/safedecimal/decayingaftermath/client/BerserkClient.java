package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BerserkEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;

/** The displayed over-100 mood never feeds back into physiological calculations. */
public final class BerserkClient {
    private BerserkClient(){}
    public static MobEffectInstance effect(){
        var player=Minecraft.getInstance().player;
        return player==null?null:player.getEffect(BerserkEffects.MAXIMUM);
    }
    public static boolean active(){return effect()!=null;}
    public static String mood(){
        var effect=effect();
        int elapsed=effect==null?0:Math.clamp(BerserkEffects.DURATION-effect.getDuration(),0,BerserkEffects.DURATION);
        return (100+elapsed/20)+"%";
    }
}
