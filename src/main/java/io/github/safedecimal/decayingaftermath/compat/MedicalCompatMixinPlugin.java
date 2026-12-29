package io.github.safedecimal.decayingaftermath.compat;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Gate before native class resolution; dedicated servers never resolve the client bridge. */
public final class MedicalCompatMixinPlugin implements IMixinConfigPlugin {
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (targetClassName.equals("com.tacz.guns.api.item.ammo.AmmoSourceRegistry")
                || targetClassName.equals("com.tacz.guns.entity.EntityKineticBullet")
                || targetClassName.equals("com.tacz.guns.util.EntityUtil")
                || targetClassName.equals("com.tacz.guns.resource.pojo.data.gun.GunData"))
            return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("tacz");
        if (targetClassName.equals("snownee.jade.addon.vanilla.EntityHealthAndArmorProvider$Client"))
            return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("jade");
        return (targetClassName.equals("com.raiiiden.cruor.network.CruorNetwork")
                || targetClassName.equals("com.raiiiden.cruor.client.body.BodyBlood"))
                && OptionalMedicalCompatibility.cruorSupported();
    }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
