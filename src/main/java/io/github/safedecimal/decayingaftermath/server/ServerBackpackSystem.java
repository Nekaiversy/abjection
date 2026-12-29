package io.github.safedecimal.decayingaftermath.server;

import com.mojang.serialization.Codec;
import io.github.safedecimal.decayingaftermath.medical.BackpackPolicy;
import io.github.safedecimal.decayingaftermath.medical.SurvivalItems;
import io.github.safedecimal.decayingaftermath.network.BackpackActionPayload;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Missing attachment = new player, empty stack = already issued and lost.
 * While worn, the sole copy of the cargo lives in vanilla slots 9..35. Only a
 * detached pack carries a container component. Ordinary player saves, menus
 * and the mass calculator therefore always see exactly one copy of each stack.
 */
public final class ServerBackpackSystem {
    static final AttachmentType<ItemStack> WORN = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("abjection","worn_pack"), b -> b
            .persistent(ItemStack.OPTIONAL_CODEC).copyOnDeath()
            .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all()));
    public static final AttachmentType<Boolean> LEGACY = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("abjection","legacy_inventory"), b -> b
            .persistent(Codec.BOOL).copyOnDeath().syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly()));

    private ServerBackpackSystem() {}

    public static void register() {
        ServerPlayerEvents.JOIN.register(ServerBackpackSystem::join);
        PayloadTypeRegistry.serverboundPlay().register(BackpackActionPayload.TYPE, BackpackActionPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BackpackActionPayload.TYPE, (request, ctx) ->
                ctx.server().execute(() -> action(ctx.player(), request.slot())));
    }

    public static boolean hasBackpack(Player player) {
        return !player.getAttachedOrElse(WORN, ItemStack.EMPTY).isEmpty();
    }

    static float shellMass(Player player) {
        return InventoryMass.mass(player.getAttachedOrElse(WORN, ItemStack.EMPTY));
    }

    public static boolean locked(Player player) {
        return !player.hasInfiniteMaterials() && !hasBackpack(player);
    }

    public static void join(ServerPlayer player) {
        if (player.hasAttached(WORN)) return;
        ItemStack old = player.getItemBySlot(EquipmentSlot.CHEST);
        if (old.is(SurvivalItems.BACKPACK)) {
            player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            old.remove(DataComponents.EQUIPPABLE);
            player.setAttached(WORN, old);
        } else player.setAttached(WORN, new ItemStack(SurvivalItems.BACKPACK));
    }

    private static void action(ServerPlayer player, int slot) {
        if (player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || !ServerMedicalSystem.canAct(player) || player.isSpectator()) return;
        if (slot == -1 && hasBackpack(player)) {
            int free = player.getInventory().getFreeSlot();
            if (free >= 0 && free < 9) player.getInventory().setItem(free, detach(player));
            else player.sendSystemMessage(Component.translatable("abjection.backpack.space"));
        } else if (slot >= 36 && slot < 45) equip(player, player.inventoryMenu.getSlot(slot).getItem());
        player.inventoryMenu.broadcastChanges();
    }

    public static boolean equip(ServerPlayer player, ItemStack stack) {
        if (!stack.is(SurvivalItems.BACKPACK) || hasBackpack(player)
                || (ServerBriefcases.worn(player) & ServerBriefcases.BACK) != 0 || !ServerMedicalSystem.canAct(player)) return false;
        var inv = player.getInventory();
        for (int i = 9; i < 36; i++) if (!inv.getItem(i).isEmpty()) return false;
        var contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        if (contents.size() > BackpackPolicy.SLOT_COUNT) return false;
        var cargo = NonNullList.withSize(BackpackPolicy.SLOT_COUNT, ItemStack.EMPTY);
        contents.copyInto(cargo);
        ItemStack shell = stack.split(1);
        shell.remove(DataComponents.CONTAINER);
        shell.remove(DataComponents.EQUIPPABLE);
        player.setAttached(WORN, shell);
        for (int i = 0; i < cargo.size(); i++) inv.setItem(i + 9, cargo.get(i));
        inv.setChanged();
        return true;
    }

    private static ItemStack detach(ServerPlayer player) {
        ItemStack pack = player.getAttachedOrThrow(WORN).copy();
        var cargo = NonNullList.withSize(BackpackPolicy.SLOT_COUNT, ItemStack.EMPTY);
        for (int i = 0; i < cargo.size(); i++) cargo.set(i, player.getInventory().removeItemNoUpdate(i + 9));
        pack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(cargo));
        player.setAttached(WORN, ItemStack.EMPTY);
        player.getInventory().setChanged();
        return pack;
    }

    public static void dropOnDeath(ServerPlayer player) {
        // The backpack is kept in an attachment, so vanilla's death drop path
        // never sees it. Match vanilla's keepInventory decision before doing
        // the custom drop, otherwise a saved inventory still loses its pack.
        if (hasBackpack(player) && !keepsInventoryOnDeath(player))
            player.drop(detach(player), false, Prediction.SERVER_ONLY);
    }

    private static boolean keepsInventoryOnDeath(ServerPlayer player) {
        return player.isSpectator() || player.level().getGameRules().get(GameRules.KEEP_INVENTORY);
    }

    public static void tick(ServerPlayer player, float mass, float capacity) {
        if (player.hasInfiniteMaterials() || player.isSpectator()) return;
        if (locked(player)) {
            // Direct writes by other mods or a creative -> survival transition.
            for (int i = 9; i < 36; i++) if (!player.getInventory().getItem(i).isEmpty()) {
                var stack = player.getInventory().removeItemNoUpdate(i);
                player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
            }
        } else if (player.tickCount % 20 == 0 && BackpackPolicy.overloaded(mass, capacity)
                && BackpackPolicy.shouldTear(mass, capacity, player.getRandom().nextFloat())) {
            detach(player).get(DataComponents.CONTAINER).itemCopies().filter(s -> !s.isEmpty())
                    .forEach(s -> player.drop(s, false, Prediction.SERVER_ONLY));
            player.sendSystemMessage(Component.translatable("abjection.backpack.tear"));
            player.containerMenu.broadcastChanges();
        }
    }
}
