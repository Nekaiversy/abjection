package io.github.safedecimal.decayingaftermath.compat;

import io.github.safedecimal.decayingaftermath.DecayingAftermath;
import io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem;
import io.github.safedecimal.decayingaftermath.server.ServerBriefcases;
import io.github.safedecimal.decayingaftermath.server.ServerMedicalSystem;
import java.lang.reflect.Method;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** TaCZ Fabric 1.1.8. Resolve the optional API once. Ammo matching belongs to the gun pack. */
public final class TaczAmmo {
    private TaczAmmo() {}
    private record Api(Class<?> ammo, Method matches, Class<?> gun, Method id) {}
    private static Api api;
    private static AttachmentType<Identifier> reserve;
    private static boolean warned;

    public static void register() {
        if (!FabricLoader.getInstance().isModLoaded("tacz")) return;
        try {
            var ammo=Class.forName("com.tacz.guns.api.item.IAmmo");
            var gun=Class.forName("com.tacz.guns.api.item.IGun");
            api=new Api(ammo,ammo.getMethod("isAmmoOfGun",ItemStack.class,ItemStack.class),
                    gun,gun.getMethod("getGunId",ItemStack.class));
        } catch (ReflectiveOperationException | LinkageError error) {
            warn(error);
            return;
        }
        // The reload key checks availability locally. Share only the active gun id
        // with its owner, never the vault contents, keys or authority to debit them.
        reserve=AttachmentRegistry.create(Identifier.fromNamespaceAndPath("abjection","tacz_reserve"),
                b -> b.syncWith(Identifier.STREAM_CODEC,AttachmentSyncPredicate.targetOnly()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var player:server.getPlayerList().getPlayers()) {
                if ((player.tickCount & 3)!=0) continue;
                var gun=player.getMainHandItem();
                var id=gunId(gun);
                if (id!=null && ServerBriefcases.withdraw(player,s -> matches(gun,s),1,true)>0) {
                    if (!id.equals(player.getAttached(reserve))) player.setAttached(reserve,id);
                } else if (player.hasAttached(reserve)) player.removeAttached(reserve);
            }
        });
    }

    private static void warn(Throwable error) {
        if (!warned) DecayingAftermath.LOGGER.warn("TaCZ reserve ammo unavailable",error);
        warned=true;
    }

    private static Identifier gunId(ItemStack gun) {
        if (!api.gun.isInstance(gun.getItem())) return null;
        try {
            return (Identifier)api.id.invoke(gun.getItem(),gun);
        } catch (ReflectiveOperationException | LinkageError error) {
            warn(error);
            return null;
        }
    }

    private static boolean matches(ItemStack gun,ItemStack stack) {
        if (!api.ammo.isInstance(stack.getItem())) return false;
        try {
            return (boolean)api.matches.invoke(stack.getItem(),gun,stack);
        } catch (ReflectiveOperationException | LinkageError error) {
            warn(error);
            return false;
        }
    }

    public static boolean has(LivingEntity shooter,ItemStack gun) {
        if (api==null || !(shooter instanceof Player player)) return false;
        if (pack(player,gun,1,true)>0) return true;
        if (player instanceof ServerPlayer server)
            return ServerBriefcases.withdraw(server,s -> matches(gun,s),1,true)>0;
        var id=player.getAttached(reserve);
        return id!=null && id.equals(gunId(gun));
    }

    public static int take(LivingEntity shooter,ItemStack gun,int limit) {
        if (api==null || limit<=0 || !(shooter instanceof ServerPlayer player)
                || !player.isAlive() || player.isSpectator() || !ServerMedicalSystem.canAct(player)) return 0;
        int taken=pack(player,gun,limit,false);
        return taken+ServerBriefcases.withdraw(player,s -> matches(gun,s),limit-taken,false);
    }

    // Equipped packs use real inventory slots. Read the remaining stacks after
    // the original provider ran, including on servers with a hotbar-only provider.
    private static int pack(Player player,ItemStack gun,int limit,boolean simulate) {
        if (!ServerBackpackSystem.hasBackpack(player)) return 0;
        var inventory=player.getInventory();
        int taken=0;
        for (int i=9;i<36 && taken<limit;i++) {
            var stack=inventory.getItem(i);
            if (!matches(gun,stack)) continue;
            if (simulate) return 1;
            taken+=inventory.removeItem(i,limit-taken).getCount();
        }
        if (taken>0) inventory.setChanged();
        return taken;
    }
}
