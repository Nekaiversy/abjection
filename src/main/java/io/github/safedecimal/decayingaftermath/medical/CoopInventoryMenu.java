package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import io.github.safedecimal.decayingaftermath.network.CoopCareNetwork;
import io.github.safedecimal.decayingaftermath.network.CoopSocialNetwork;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

/** Real player inventory slots. The client never supplies or owns the patient inventory. */
public final class CoopInventoryMenu extends AbstractContainerMenu {
    public static final int PATIENT_SLOTS=41;
    public static final MenuType<CoopInventoryMenu> TYPE=Registry.register(BuiltInRegistries.MENU,
            Identifier.fromNamespaceAndPath("abjection","coop_inventory"),new MenuType<>(CoopInventoryMenu::new,FeatureFlags.VANILLA_SET));
    private final ServerPlayer patient;
    private final Player actor;
    public static void register() {}
    public CoopInventoryMenu(int id,Inventory inventory) {this(id,inventory,null);}
    public CoopInventoryMenu(int id,Inventory inventory,ServerPlayer patient) {
        super(TYPE,id);this.patient=patient;actor=inventory.player;
        Container target=patient==null?new SimpleContainer(PATIENT_SLOTS):patient.getInventory();
        for(int i=0;i<27;i++)addPatientSlot(target,i+9,8+(i%9)*18,18+(i/9)*18);
        for(int i=0;i<9;i++)addPatientSlot(target,i,8+i*18,76);
        for(int i=36;i<41;i++)addPatientSlot(target,i,8+(i-36)*18,98);
        for(int i=0;i<27;i++)addSlot(new Slot(inventory,i+9,8+(i%9)*18,138+(i/9)*18,Slot.Section.INVENTORY));
        for(int i=0;i<9;i++)addSlot(new Slot(inventory,i,8+i*18,196,Slot.Section.HOTBAR));
    }
    private boolean right(CoopPermission permission) {
        return patient==null||actor instanceof ServerPlayer server&&CoopCareNetwork.validCare(server,patient)
                &&CoopSocialNetwork.allows(patient,server,permission);
    }
    private void addPatientSlot(Container container,int index,int x,int y) {
        final int inventoryIndex=index;
        final Slot nativeSlot=patient==null?null:patient.inventoryMenu.getSlot(index>=36?(index==40?45:44-index):index<9?36+index:index);
        addSlot(new Slot(container,index,x,y,Slot.Section.CONTAINER) {
            private boolean equipment(){return inventoryIndex>=36;}
            @Override public boolean isActive() {
                return nativeSlot==null || nativeSlot.isActive();
            }
            @Override public boolean mayPickup(Player player) {
                return right(CoopPermission.INVENTORY_TAKE)&&(!equipment()||right(CoopPermission.EQUIPMENT))
                        &&(nativeSlot==null||nativeSlot.mayPickup(player));
            }
            @Override public boolean mayPlace(ItemStack stack) {
                return right(CoopPermission.INVENTORY_PUT)&&(!equipment()||right(CoopPermission.EQUIPMENT))
                        &&(nativeSlot==null||nativeSlot.mayPlace(stack));
            }
            @Override public int getMaxStackSize(){return nativeSlot==null?super.getMaxStackSize():nativeSlot.getMaxStackSize();}
            @Override public void setChanged(){super.setChanged();if(patient!=null)patient.inventoryMenu.broadcastChanges();}
        });
    }
    @Override public boolean stillValid(Player player) {
        return patient==null||player==actor&&player instanceof ServerPlayer server
                &&CoopCareNetwork.patient(server)==patient&&CoopCareNetwork.validCare(server,patient);
    }
    @Override public void removed(Player player) {
        super.removed(player);
        if(patient!=null&&actor instanceof ServerPlayer helper)
            io.github.safedecimal.decayingaftermath.network.CoopActivityNetwork.resume(patient,helper);
    }
    @Override public void clicked(int slot,int button,ContainerInput input,Player player) {
        if(!stillValid(player))return;
        // Creative cloning would duplicate the patient's items; swaps can bypass the intended directional transfer.
        if(input==ContainerInput.CLONE||input==ContainerInput.SWAP)return;
        super.clicked(slot,button,input,player);
        if(patient!=null)patient.inventoryMenu.broadcastChanges();
    }
    @Override public boolean canDragTo(Slot slot){return slot.index>=PATIENT_SLOTS||slot.mayPlace(getCarried());}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){return slot.mayPickup(actor);}
    @Override public ItemStack quickMoveStack(Player player,int index) {
        if(!stillValid(player)||index<0||index>=slots.size())return ItemStack.EMPTY;
        Slot slot=slots.get(index);if(!slot.hasItem()||!slot.mayPickup(player))return ItemStack.EMPTY;
        ItemStack source=slot.getItem(),copy=source.copy();
        if(index<PATIENT_SLOTS) {
            if(!right(CoopPermission.INVENTORY_TAKE))return ItemStack.EMPTY;
            if(!moveItemStackTo(source,PATIENT_SLOTS,slots.size(),true))return ItemStack.EMPTY;
        } else {
            // Vanilla's merge phase may fill an existing stack without consulting Slot.mayPlace.
            if(!right(CoopPermission.INVENTORY_PUT))return ItemStack.EMPTY;
            int from=patient!=null&&io.github.safedecimal.decayingaftermath.server.ServerBackpackSystem.locked(patient)?27:0;
            if(!moveItemStackTo(source,from,36,false))return ItemStack.EMPTY;
        }
        if(source.isEmpty())slot.setByPlayer(ItemStack.EMPTY);else slot.setChanged();
        if(source.getCount()==copy.getCount())return ItemStack.EMPTY;
        slot.onTake(player,source);return copy;
    }
}
