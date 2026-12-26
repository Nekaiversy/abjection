package io.github.safedecimal.decayingaftermath.medical;

import io.github.safedecimal.decayingaftermath.server.ServerBriefcases;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

import static io.github.safedecimal.decayingaftermath.medical.BriefcaseCargo.SIZE;

/** The client sees a single page of item samples. Only the server moves the corresponding units. */
public final class BriefcaseMenu extends AbstractContainerMenu {
    public static final MenuType<BriefcaseMenu> TYPE = Registry.register(BuiltInRegistries.MENU,
            Identifier.fromNamespaceAndPath("abjection", "gman_briefcase"),
            new MenuType<>(BriefcaseMenu::new, FeatureFlags.VANILLA_SET));
    private final SimpleContainer samples = new SimpleContainer(SIZE);
    private final ContainerData data = new SimpleContainerData(SIZE + 4);
    private final Player owner;
    private final int source;
    private final String key;
    private BriefcaseCargo shown;

    public static void register() {}

    public BriefcaseMenu(int id, Inventory inventory) {
        this(id, inventory, 0, "");
    }

    public BriefcaseMenu(int id, Inventory inventory, int source, String key) {
        super(TYPE, id);
        owner = inventory.player;
        this.source = source;
        this.key = key;
        for (int i = 0; i < SIZE; i++) {
            addSlot(new Slot(samples, i, 8 + 18 * (i % 9), 26 + 18 * (i / 9), Slot.Section.CONTAINER) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
                @Override public boolean mayPickup(Player player) { return false; }
            });
        }
        addStandardInventorySlots(inventory, 8, 136);
        addDataSlots(data);
        if (owner instanceof ServerPlayer server) show(ServerBriefcases.read(server, key), 0);
    }

    public int count(int slot) { return data.get(slot); }
    public int page() { return getIndex(SIZE); }
    public int pageCount() { return Math.max(page(), getIndex(SIZE + 2)) + 1; }

    // Container data packets send 16-bit values. A large page index must survive a round trip.
    private int getIndex(int start) {
        return (data.get(start) & 0xffff) | (data.get(start + 1) << 16);
    }
    private void setIndex(int start, int value) {
        data.set(start, value & 0xffff);
        data.set(start + 1, value >>> 16);
    }

    private void show(BriefcaseCargo cargo, int number) {
        shown = cargo;
        setIndex(SIZE, number);
        setIndex(SIZE + 2, cargo.last());
        var cells = cargo.read(number);
        for (int i = 0; i < SIZE; i++) {
            var cell = cells[i];
            samples.setItem(i, cell == null ? ItemStack.EMPTY : cell.sample().copy());
            data.set(i, cell == null ? 0 : cell.count());
        }
    }

    @Override public boolean stillValid(Player player) {
        return player == owner && (!(player instanceof ServerPlayer server)
                || ServerBriefcases.accessible(server, source, key));
    }

    @Override public void broadcastChanges() {
        if (owner instanceof ServerPlayer server) {
            var cargo = ServerBriefcases.read(server, key);
            if (cargo != shown) show(cargo, page());
        }
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer server) || !stillValid(player)) return false;
        var cargo = ServerBriefcases.read(server, key);
        int next = switch (button) {
            case 0 -> 0;
            case 1 -> page() - 1;
            case 2 -> page() + 1;
            case 3 -> cargo.last();
            default -> -1;
        };
        if (next < 0 || next == Integer.MAX_VALUE) return false;
        show(cargo, next);
        broadcastChanges();
        return true;
    }

    private void save(ServerPlayer player, BriefcaseCargo cargo) {
        ServerBriefcases.save(player, key, cargo);
        show(cargo, page());
    }

    private void pickup(ServerPlayer player, int index, boolean single) {
        var cargo = ServerBriefcases.read(player, key);
        var cells = cargo.read(page());
        var cell = cells[index];
        var hand = getCarried();
        if (!hand.isEmpty()) {
            if (BriefcaseCargo.deposit(cells, index, hand, single ? 1 : hand.getCount()) == 0) return;
            if (hand.isEmpty()) setCarried(ItemStack.EMPTY);
        } else {
            if (cell == null) return;
            int amount = single ? 1 : Math.min(cell.count(), cell.sample().getMaxStackSize());
            setCarried(cell.sample().copyWithCount(amount));
            BriefcaseCargo.deduct(cells, index, amount);
        }
        save(player, cargo.replace(page(), cells));
    }

    @Override public void clicked(int index, int button, ContainerInput input, Player player) {
        if (!stillValid(player) || index >= slots.size()) return;
        if (input == ContainerInput.QUICK_MOVE) {
            quickMoveStack(player, index);
            return;
        }
        if (index >= 0 && index < SIZE) {
            if (player instanceof ServerPlayer server && input == ContainerInput.PICKUP && (button == 0 || button == 1))
                pickup(server, index, button == 1);
            return;
        }
        // Keep the shell in its original hand until the viewer closes this menu.
        if (index >= SIZE && getSlot(index).getItem().getItem() instanceof BriefcaseItem) return;
        if (input == ContainerInput.SWAP && (button >= 0 && button < 9 || button == 40)
                && player.getInventory().getItem(button).getItem() instanceof BriefcaseItem) return;
        super.clicked(index, button, input, player);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.index >= SIZE && slot.isActive(); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= SIZE && !(stack.getItem() instanceof BriefcaseItem) && slot.mayPickup(owner);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!(player instanceof ServerPlayer server) || !stillValid(player) || index < 0 || index >= slots.size())
            return ItemStack.EMPTY;
        var cargo = ServerBriefcases.read(server, key);
        var cells = cargo.read(page());
        if (index < SIZE) {
            var cell = cells[index];
            if (cell == null) return ItemStack.EMPTY;
            int remaining = cell.count();
            // Fill compatible stacks first, then empty slots. Respect locked backpack rows in both passes.
            for (int pass = 0; pass < 2 && remaining > 0; pass++) {
                for (int i = slots.size() - 1; i >= SIZE && remaining > 0; i--) {
                    var slot = getSlot(i);
                    if (!slot.isActive() || slot.hasItem() != (pass == 0) || !slot.mayPlace(cell.sample())) continue;
                    int amount = Math.min(remaining, cell.sample().getMaxStackSize());
                    var rest = slot.safeInsert(cell.sample().copyWithCount(amount));
                    remaining -= amount - rest.getCount();
                }
            }
            int moved = cell.count() - remaining;
            if (moved == 0) return ItemStack.EMPTY;
            BriefcaseCargo.deduct(cells, index, moved);
            save(server, cargo.replace(page(), cells));
            return cell.sample().copy();
        }

        var slot = getSlot(index);
        var stack = slot.getItem();
        if (!slot.isActive() || !slot.mayPickup(player) || stack.isEmpty() || stack.getItem() instanceof BriefcaseItem)
            return ItemStack.EMPTY;
        var before = stack.copy();
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = 0; i < SIZE && !stack.isEmpty(); i++) {
                if ((cells[i] != null) == (pass == 0)) BriefcaseCargo.deposit(cells, i, stack, stack.getCount());
            }
        }
        int current = page();
        if (before.getCount() != stack.getCount()) cargo = cargo.replace(current, cells);
        if (!stack.isEmpty() && cargo.last() < Integer.MAX_VALUE - 1) {
            // A full page can spill into a new one without overwriting another page.
            current = cargo.last() + 1;
            cells = cargo.read(current);
            BriefcaseCargo.deposit(cells, 0, stack, stack.getCount());
            cargo = cargo.replace(current, cells);
            setIndex(SIZE, current);
        }
        if (before.getCount() == stack.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, before.copyWithCount(before.getCount() - stack.getCount()));
        save(server, cargo);
        return before;
    }
}
