package io.github.safedecimal.decayingaftermath.medical;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.item.ItemStack;

/** Only occupied cells are persisted. The native stack is a one-item sample, never an oversized stack. */
public final class BriefcaseCargo {
    public static final int SIZE = 45, LIMIT = 1000;
    public static final BriefcaseCargo EMPTY = new BriefcaseCargo(new TreeMap<>());

    public record Cell(int index, ItemStack sample, int count) {
        private static final Codec<Cell> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, SIZE - 1).fieldOf("slot").forGetter(Cell::index),
                ItemStack.CODEC.fieldOf("item").forGetter(Cell::sample),
                Codec.intRange(1, LIMIT).fieldOf("units").forGetter(Cell::count)
        ).apply(instance, Cell::new));
        public Cell {
            if (index < 0 || index >= SIZE || sample.isEmpty() || count < 1 || count > LIMIT)
                throw new IllegalArgumentException("Invalid briefcase cell");
            sample = sample.copyWithCount(1);
        }
    }
    private record Page(int number, List<Cell> items) {
        static final Codec<Page> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, Integer.MAX_VALUE - 1).fieldOf("page").forGetter(Page::number),
                Cell.CODEC.listOf().fieldOf("cells").forGetter(Page::items)
        ).apply(instance, Page::new));
    }
    public static final Codec<BriefcaseCargo> CODEC = Page.CODEC.listOf().xmap(BriefcaseCargo::load,
            cargo -> List.copyOf(cargo.pages.values()));

    private final NavigableMap<Integer, Page> pages;
    private BriefcaseCargo(NavigableMap<Integer, Page> pages) { this.pages = pages; }

    private static BriefcaseCargo load(List<Page> pages) {
        var result = new TreeMap<Integer, Page>();
        for (var page : pages) if (!page.items.isEmpty()) result.put(page.number, page);
        return new BriefcaseCargo(result);
    }

    public boolean isEmpty() { return pages.isEmpty(); }
    public int last() { return isEmpty() ? 0 : pages.lastKey(); }

    public record Withdrawal(BriefcaseCargo cargo,int count) {}

    /** Only visit occupied pages. A probe never changes a sample, count or page. */
    public Withdrawal withdraw(java.util.function.Predicate<ItemStack> matches,int limit,boolean simulate) {
        if (limit<=0) return new Withdrawal(this,0);
        int taken=0;
        TreeMap<Integer,Page> changed=null;
        for (var page:pages.values()) {
            Cell[] cells=null;
            for (var cell:page.items) {
                if (!matches.test(cell.sample)) continue;
                int amount=Math.min(limit-taken,cell.count);
                if (!simulate) {
                    if (cells==null) cells=read(page.number);
                    deduct(cells,cell.index,amount);
                }
                taken+=amount;
                if (taken==limit) break;
            }
            if (cells!=null) {
                if (changed==null) changed=new TreeMap<>(pages);
                var items=Arrays.stream(cells).filter(Objects::nonNull).toList();
                if (items.isEmpty()) changed.remove(page.number);
                else changed.put(page.number,new Page(page.number,items));
            }
            if (taken==limit) break;
        }
        return new Withdrawal(changed==null ? this : changed.isEmpty() ? EMPTY : new BriefcaseCargo(changed),taken);
    }

    public Cell[] read(int number) {
        Cell[] cells = new Cell[SIZE];
        var page = pages.get(number);
        if (page != null) for (var cell : page.items) cells[cell.index] = cell;
        return cells;
    }

    public BriefcaseCargo replace(int number, Cell[] cells) {
        var entries = Arrays.stream(cells).filter(Objects::nonNull).toList();
        var copy = new TreeMap<>(pages);
        if (entries.isEmpty()) copy.remove(number);
        else copy.put(number, new Page(number, entries));
        return copy.isEmpty() ? EMPTY : new BriefcaseCargo(copy);
    }

    /** All transfers compare complete item components, including damage, names and enchantments. */
    public static int deposit(Cell[] cells, int slot, ItemStack from, int requested) {
        if (from.isEmpty() || from.getItem() instanceof BriefcaseItem || requested <= 0) return 0;
        var old = cells[slot];
        if (old != null && !ItemStack.isSameItemSameComponents(old.sample, from)) return 0;
        int count = old == null ? 0 : old.count;
        int amount = Math.min(Math.min(requested, from.getCount()), LIMIT - count);
        if (amount > 0) {
            cells[slot] = new Cell(slot, from, count + amount);
            from.shrink(amount);
        }
        return amount;
    }

    public static void deduct(Cell[] cells, int slot, int amount) {
        var cell = cells[slot];
        if (amount <= 0 || amount > cell.count) throw new IllegalArgumentException("Invalid withdrawal");
        cells[slot] = cell.count == amount ? null : new Cell(slot, cell.sample, cell.count - amount);
    }
}
