package io.github.safedecimal.decayingaftermath.compat;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/** Resolve the optional common API once, but never retain stack data or stale indices across a pack reload. */
public final class TaczMass {
    private TaczMass() {}
    private static final Api API = resolve();
    private static boolean warned;
    private record Api(Class<?> gun, Method id, Method index, Method data, Method weight) {}

    private static Api resolve() {
        if (!FabricLoader.getInstance().isModLoaded("tacz")) return null;
        try {
            var gun = Class.forName("com.tacz.guns.api.item.IGun");
            var data = Class.forName("com.tacz.guns.resource.pojo.data.gun.GunData");
            return new Api(gun, gun.getMethod("getGunId",ItemStack.class),
                    Class.forName("com.tacz.guns.api.TimelessAPI").getMethod("getCommonGunIndex",Identifier.class),
                    Class.forName("com.tacz.guns.resource.index.CommonGunIndex").getMethod("getGunData"),
                    Class.forName("com.tacz.guns.util.AttachmentDataUtils").getMethod("getWightWithAttachment",ItemStack.class,data));
        } catch (ReflectiveOperationException | LinkageError e) {
            warn(e);
            return null;
        }
    }

    private static void warn(Throwable error) {
        if (warned) return;
        warned = true;
        LoggerFactory.getLogger("abjection").warn("TaCZ weight unavailable, using ordinary item mass", error);
    }

    public static float unit(ItemStack stack, Map<String,Float> overrides, float fallback) {
        if (API == null || !API.gun.isInstance(stack.getItem())) return fallback;
        try {
            var id = (Identifier)API.id.invoke(stack.getItem(),stack);
            if (id == null) return fallback;
            Float custom = overrides.get(id.toString());
            if (custom != null && Float.isFinite(custom) && custom >= 0) return custom;
            var index = (Optional<?>)API.index.invoke(null,id);
            if (index.isEmpty()) return fallback;
            var data = API.data.invoke(index.get());
            float weight = ((Number)API.weight.invoke(null,stack,data)).floatValue();
            return Float.isFinite(weight) && weight > 0 ? Math.min(weight,1000) : fallback;
        } catch (ReflectiveOperationException | LinkageError e) {
            warn(e);
            return fallback;
        }
    }
}
