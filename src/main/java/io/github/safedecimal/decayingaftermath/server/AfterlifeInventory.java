package io.github.safedecimal.decayingaftermath.server;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Capture only what survived vanilla death and the optional backpack drop. The live
 * inventory stays empty in the plain. The reserve lives in the same playerdata
 * write as the session, never in a second world file or a client attachment.
 */
record AfterlifeInventory(List<ItemStack> slots, List<ItemStack> mounts,
                          int selected, int level, int total, float progress, int score) {
    private static final List<AttachmentType<ItemStack>> WEARABLES=List.of(
            ServerBackpackSystem.WORN,ServerBriefcases.MOUNTS.get(0),
            ServerBriefcases.MOUNTS.get(1),ServerBriefcases.MOUNTS.get(2));

    static AfterlifeInventory capture(ServerPlayer player, ServerPlayer original) {
        // The dimension we have just entered may have different game rules from the
        // death site. Only the source world's keepInventory decision determines XP.
        boolean keep=player==original || original.isSpectator() || original.level().getGameRules()
                .get(net.minecraft.world.level.gamerules.GameRules.KEEP_INVENTORY);
        var inventory=original.getInventory();
        var slots=new ArrayList<ItemStack>(inventory.getContainerSize());
        for(int i=0;i<inventory.getContainerSize();i++) slots.add(keep?inventory.getItem(i).copy():ItemStack.EMPTY);
        // The COPY_FROM event and attachment copying can run in either order.
        var mounts=WEARABLES.stream().map(key->original.getAttachedOrElse(key,ItemStack.EMPTY).copy()).toList();
        return new AfterlifeInventory(List.copyOf(slots),mounts,inventory.getSelectedSlot(),
                keep?original.experienceLevel:0,keep?original.totalExperience:0,
                keep?original.experienceProgress:0,keep?original.getScore():0);
    }

    static void isolate(ServerPlayer player) {
        var inventory=player.getInventory();
        if (!inventory.isEmpty()) {
            inventory.clearContent();
            inventory.setChanged();
        }
        if (!player.inventoryMenu.getCarried().isEmpty()) player.inventoryMenu.setCarried(ItemStack.EMPTY);
        for(var key:WEARABLES) if (!player.getAttachedOrElse(key,ItemStack.EMPTY).isEmpty())
            player.setAttached(key,ItemStack.EMPTY);
        player.experienceLevel=0;
        player.totalExperience=0;
        player.experienceProgress=0;
        if(player.getScore()!=0) player.setScore(0);
    }

    void restore(ServerPlayer player) {
        isolate(player);
        var inventory=player.getInventory();
        for(int i=0;i<Math.min(slots.size(),inventory.getContainerSize());i++)
            if (!slots.get(i).isEmpty()) inventory.setItem(i,slots.get(i).copy());
        for(int i=0;i<Math.min(mounts.size(),WEARABLES.size());i++)
            player.setAttached(WEARABLES.get(i),mounts.get(i).copy());
        inventory.setSelectedSlot(selected);
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket(selected));
        inventory.setChanged();
        player.experienceLevel=level;
        player.totalExperience=total;
        player.experienceProgress=progress;
        player.setScore(score);
        sync(player);
    }

    static void sync(ServerPlayer player) {
        player.inventoryMenu.broadcastFullState();
        player.connection.send(new ClientboundSetExperiencePacket(
                player.experienceProgress,player.totalExperience,player.experienceLevel));
    }

    void save(ValueOutput node) {
        node.store("slots",ItemStack.OPTIONAL_CODEC.listOf(),slots);
        node.store("mounts",ItemStack.OPTIONAL_CODEC.listOf(),mounts);
        node.putInt("selected",selected);
        node.putInt("level",level);
        node.putInt("total",total);
        node.putFloat("progress",progress);
        node.putInt("score",score);
    }

    static AfterlifeInventory read(ValueInput node) {
        return new AfterlifeInventory(node.read("slots",ItemStack.OPTIONAL_CODEC.listOf()).orElseThrow(),
                node.read("mounts",ItemStack.OPTIONAL_CODEC.listOf()).orElseThrow(),
                Math.clamp(node.getIntOr("selected",0),0,8),node.getIntOr("level",0),
                node.getIntOr("total",0),node.getFloatOr("progress",0),node.getIntOr("score",0));
    }
}
