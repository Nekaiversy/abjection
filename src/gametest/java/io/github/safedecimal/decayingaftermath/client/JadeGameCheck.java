package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/** Call the installed provider, read the resulting Jade health element, and verify vanilla HP is untouched. */
final class JadeGameCheck {
    private JadeGameCheck() {}
    static float condition(Minecraft client,int id) {
        return client.level.getEntity(id) instanceof LivingEntity patient
                ? MedicalVisualNetwork.visibleHealth(patient,Float.NaN) : Float.NaN;
    }
    private static Class<?> jade(String name) throws ClassNotFoundException {
        return Class.forName("snownee.jade."+name);
    }

    static void check(Minecraft client,int id,boolean critical) {
        var patient=(Player)client.level.getEntity(id);
        float before=patient.getHealth();
        float expected=condition(client,id);
        try {
            var builder=jade("impl.EntityAccessorImpl$Builder");
            var access=builder.getConstructor().newInstance();
            builder.getMethod("level",Level.class).invoke(access,client.level);
            builder.getMethod("player",Player.class).invoke(access,client.player);
            builder.getMethod("serverData",CompoundTag.class).invoke(access,new CompoundTag());
            builder.getMethod("entity",Supplier.class).invoke(access,(Supplier<Player>)()->patient);
            builder.getMethod("hit",Supplier.class).invoke(access,(Supplier<EntityHitResult>)()->new EntityHitResult(patient));
            var tooltip=jade("impl.Tooltip").getConstructor().newInstance();
            var config=jade("api.config.IWailaConfig");
            var plugin=config.getMethod("plugin").invoke(config.getMethod("get").invoke(null));
            var provider=jade("addon.vanilla.EntityHealthAndArmorProvider$Client");
            provider.getMethod("appendTooltip",jade("api.ITooltip"),jade("api.EntityAccessor"),jade("api.config.IPluginConfig"))
                    .invoke(provider.getField("INSTANCE").get(null),tooltip,builder.getMethod("build").invoke(access),plugin);
            var key=jade("api.JadeIds").getField("MC_ENTITY_HEALTH").get(null);
            var elements=(List<?>)tooltip.getClass().getMethod("get",Identifier.class).invoke(tooltip,key);
            var field=jade("impl.ui.HealthElement").getDeclaredField("health");
            field.setAccessible(true);
            float shown=field.getFloat(elements.getFirst());
            if(!Float.isFinite(shown)||Math.abs(shown-expected)>.001f||critical!=(shown<10)
                    ||shown<=1||patient.getHealth()!=before)throw new AssertionError("Jade showed "+shown+" expected "+expected);
            System.out.println("ABJECTION_JADE_PASS critical="+critical+" shown="+shown+" original="+before);
        } catch(ReflectiveOperationException e) {throw new AssertionError("Jade provider invocation failed",e);}
    }
}
