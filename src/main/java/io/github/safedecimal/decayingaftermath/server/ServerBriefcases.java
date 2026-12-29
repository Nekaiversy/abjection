package io.github.safedecimal.decayingaftermath.server;

import com.mojang.serialization.Codec;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.BriefcaseAction;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Only the shell and its persistent ID travel with the item. Cargo belongs to the world, never a client. */
public final class ServerBriefcases {
    public static final int BACK = 1, LEFT = 2, RIGHT = 4, MAIN = 8, OFF = 16;
    private static final String KEY = "abjection_briefcase_id";
    private static final AttachmentType<ItemStack> BACK_SLOT = wearable("case_back");
    private static final AttachmentType<ItemStack> LEFT_SLOT = wearable("case_left");
    private static final AttachmentType<ItemStack> RIGHT_SLOT = wearable("case_right");
    static final List<AttachmentType<ItemStack>> MOUNTS=List.of(BACK_SLOT,LEFT_SLOT,RIGHT_SLOT);
    private static final AttachmentType<Map<String, BriefcaseCargo>> VAULTS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("abjection","briefcase_storage"),
            b -> b.persistent(Codec.unboundedMap(Codec.STRING, BriefcaseCargo.CODEC)));

    private ServerBriefcases() {}
    private static AttachmentType<ItemStack> wearable(String id) {
        return AttachmentRegistry.create(Identifier.fromNamespaceAndPath("abjection", id), b -> b
                .persistent(ItemStack.OPTIONAL_CODEC).copyOnDeath()
                .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all()));
    }
    private static AttachmentType<ItemStack> slot(int mount) {
        return switch (mount) { case BACK -> BACK_SLOT; case LEFT -> LEFT_SLOT; case RIGHT -> RIGHT_SLOT; default -> null; };
    }
    private static ItemStack shell(Player player, int source) {
        if (source == MAIN || source == OFF)
            return player.getItemInHand(source == MAIN ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        var type = slot(source);
        return type == null ? ItemStack.EMPTY : player.getAttachedOrElse(type, ItemStack.EMPTY);
    }
    public static int worn(Player player) {
        return (shell(player,BACK).isEmpty() ? 0 : BACK) | (shell(player,LEFT).isEmpty() ? 0 : LEFT)
                | (shell(player,RIGHT).isEmpty() ? 0 : RIGHT);
    }
    private static String id(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr(KEY, "");
    }
    private static void identify(ItemStack stack) {
        if (id(stack).isEmpty())
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(KEY, UUID.randomUUID().toString()));
    }
    public static void register() {
        BriefcaseMenu.register();
        PayloadTypeRegistry.serverboundPlay().register(BriefcaseAction.TYPE, BriefcaseAction.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BriefcaseAction.TYPE, (request, ctx) ->
                ctx.server().execute(() -> action(ctx.player(), request)));
    }
    private static boolean available(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && ServerMedicalSystem.canAct(player);
    }
    private static boolean freeHands(ServerPlayer player) {
        return available(player) && player.containerMenu == player.inventoryMenu && player.inventoryMenu.getCarried().isEmpty();
    }
    private static void action(ServerPlayer player, BriefcaseAction request) {
        int mount = request.mount(), source = request.source();
        var target = slot(mount);
        if (target == null || !freeHands(player)) return;
        var worn = shell(player, mount);
        if (source == BriefcaseAction.OPEN) {
            open(player, mount);
            return;
        }
        if (source == BriefcaseAction.DETACH) {
            if (worn.isEmpty()) return;
            int free = player.getInventory().getFreeSlot();
            if (free < 0 || free >= 9) {
                player.sendSystemMessage(Component.translatable("abjection.briefcase.full"));
                return;
            }
            player.setAttached(target, ItemStack.EMPTY);
            player.getInventory().setItem(free, worn);
        } else {
            if (source < 36 || source > 44 || !worn.isEmpty()) return;
            var hotbar = player.inventoryMenu.getSlot(source);
            var stack = hotbar.getItem();
            if (!hotbar.mayPickup(player) || !stack.is(SurvivalItems.GMAN_BRIEFCASE)) return;
            if (mount == BACK && ServerBackpackSystem.hasBackpack(player)) return;
            if (mount != BACK && ServerMedicalSystem.get(player).snapshot()
                    .part(mount == LEFT ? BodyPart.LEFT_LEG : BodyPart.RIGHT_LEG).amputated()) return;
            ItemStack item = hotbar.remove(1);
            identify(item);
            player.setAttached(target, item);
        }
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }
    public static void open(ServerPlayer player, int source) {
        if (!freeHands(player)) return;
        var stack = shell(player, source);
        if (!stack.is(SurvivalItems.GMAN_BRIEFCASE)) return;
        identify(stack);
        String key = id(stack);
        player.getInventory().setChanged();
        player.openMenu(new SimpleMenuProvider((number, inventory, viewer) ->
                new BriefcaseMenu(number, inventory, source, key), stack.getHoverName()));
    }
    public static boolean accessible(ServerPlayer player, int source, String key) {
        var held = shell(player, source);
        return available(player) && held.is(SurvivalItems.GMAN_BRIEFCASE) && key.equals(id(held));
    }
    // Resolve shells from the authoritative inventory at the time of each reload.
    public static int withdraw(ServerPlayer player,java.util.function.Predicate<ItemStack> matches,
                               int limit,boolean simulate) {
        if (limit<=0 || !available(player)) return 0;
        Set<String> keys=new LinkedHashSet<>();
        for (var mount:MOUNTS) collectKey(keys,player.getAttachedOrElse(mount,ItemStack.EMPTY));
        collectKey(keys,player.getOffhandItem());
        int slots=ServerBackpackSystem.locked(player)?9:36;
        for(int i=0;i<slots;i++) collectKey(keys,player.getInventory().getItem(i));
        int total=0;
        for(String key:keys) {
            var result=read(player,key).withdraw(matches,limit-total,simulate);
            if (!simulate && result.count()>0) save(player,key,result.cargo());
            total+=result.count();
            if(total==limit) break;
        }
        return total;
    }

    private static void collectKey(Set<String> keys,ItemStack stack) {
        if(!stack.is(SurvivalItems.GMAN_BRIEFCASE)) return;
        String key=id(stack);
        if(!key.isEmpty()) keys.add(key);
    }

    public static BriefcaseCargo read(ServerPlayer player, String key) {
        return player.level().getServer().overworld().getAttachedOrElse(VAULTS, Map.of())
                .getOrDefault(key, BriefcaseCargo.EMPTY);
    }
    public static void save(ServerPlayer player, String key, BriefcaseCargo cargo) {
        var level = player.level().getServer().overworld();
        var updated = new HashMap<>(level.getAttachedOrElse(VAULTS, Map.of()));
        if (cargo.isEmpty()) updated.remove(key);
        else updated.put(key, cargo);
        level.setAttached(VAULTS, Map.copyOf(updated));
    }
}
