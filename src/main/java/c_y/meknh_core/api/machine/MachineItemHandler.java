package c_y.meknh_core.api.machine;

import c_y.meknh_core.api.recipe.MachineProduct;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 机器的物品槽：前 {@code inputSlots} 个是输入（可插不可抽），其余是输出（可抽不可插）。
 *
 * <p>每个槽位的堆叠上限来自机器 JSON 的 {@code stack_limit}，
 * 不同槽位组可以有不同的上限。</p>
 */
public final class MachineItemHandler extends ItemStackHandler {

    private final int inputSlots;
    private final int[] limits;
    private final Runnable onChanged;

    public MachineItemHandler(List<Integer> inputLimits, List<Integer> outputLimits, Runnable onChanged) {
        super(inputLimits.size() + outputLimits.size());
        this.inputSlots = inputLimits.size();
        this.limits = new int[inputLimits.size() + outputLimits.size()];
        for (int slot = 0; slot < inputLimits.size(); slot++) {
            this.limits[slot] = Math.max(1, inputLimits.get(slot));
        }
        for (int slot = 0; slot < outputLimits.size(); slot++) {
            this.limits[this.inputSlots + slot] = Math.max(1, outputLimits.get(slot));
        }
        this.onChanged = onChanged;
    }

    /**
     * 输入槽数量。
     */
    public int inputSlots() {
        return this.inputSlots;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot >= 0 && slot < this.inputSlots;
    }

    @Override
    public int getSlotLimit(int slot) {
        return slot >= 0 && slot < this.limits.length ? this.limits[slot] : 64;
    }

    @Override
    protected int getStackLimit(int slot, ItemStack stack) {
        return this.getSlotLimit(slot);
    }

    /**
     * 对外（管道/漏斗）的能力视图：只允许往输入槽插入、只允许从输出槽抽取。
     *
     * <p>内部处理器本身允许抽取输入槽，这样玩家在 GUI 里能把自己放进去的物品拿回来；
     * 自动化靠这个包装视图限制。</p>
     */
    public net.neoforged.neoforge.items.IItemHandler externalView() {
        if (this.externalView == null) {
            this.externalView = new ExternalView(this);
        }
        return this.externalView;
    }

    private ExternalView externalView;

    /**
     * 某个面的视图：只开插入（INPUT）、只开抽取（OUTPUT）或两者（BOTH）。
     */
    public net.neoforged.neoforge.items.IItemHandler directionalView(boolean allowInsert, boolean allowExtract) {
        return new DirectionalView(this, allowInsert, allowExtract, null, null);
    }

    net.neoforged.neoforge.items.IItemHandler tableView(boolean allowInsert, Direction side, ShakingTableRoutes routes) {
        return new DirectionalView(this, allowInsert, true, side, routes);
    }

    private record DirectionalView(MachineItemHandler delegate, boolean allowInsert, boolean allowExtract,
                                   @Nullable Direction side, @Nullable ShakingTableRoutes routes)
            implements net.neoforged.neoforge.items.IItemHandler {

        @Override
        public int getSlots() {
            return this.delegate.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStack stack = this.delegate.getStackInSlot(slot);
            if (routes != null && slot >= delegate.inputSlots && !routes.allows(stack, side)) return ItemStack.EMPTY;
            return stack;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return this.allowInsert ? this.delegate.externalView().insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!allowExtract || slot < delegate.inputSlots || slot >= delegate.getSlots()) return ItemStack.EMPTY;
            if (routes != null && !routes.allows(delegate.getStackInSlot(slot), side)) return ItemStack.EMPTY;
            return delegate.extractItem(slot, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return this.delegate.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return this.allowInsert && this.delegate.isItemValid(slot, stack);
        }
    }

    /**
     * 把所有槽位清空并重置堆叠上限（用于反序列化后保持配置一致）。
     */
    public void resetContents() {
        for (int slot = 0; slot < this.getSlots(); slot++) {
            this.setStackInSlot(slot, ItemStack.EMPTY);
        }
    }

    /**
     * 往输出槽插入产物。
     *
     * <p>不能直接用 {@link #insertItem}：NeoForge 的 {@code ItemStackHandler#insertItem}
     * 会先检查 {@link #isItemValid}，而本类只允许输入槽通过校验，输出槽会被直接拒绝，
     * 导致机器永远「输出放不下」而不开工。这里改为直接操作输出槽。</p>
     *
     * @return 实际插入的数量
     */
    public int insertOutput(ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return 0;
        }
        int remaining = stack.getCount();
        for (int slot = this.inputSlots; slot < this.getSlots() && remaining > 0; slot++) {
            ItemStack existing = this.getStackInSlot(slot);
            int limit = this.getSlotLimit(slot);
            if (!existing.isEmpty()) {
                if (!ItemStack.isSameItemSameComponents(stack, existing)) {
                    continue;
                }
                limit -= existing.getCount();
            }
            if (limit <= 0) {
                continue;
            }
            int moved = Math.min(limit, remaining);
            if (!simulate) {
                ItemStack updated = existing.isEmpty() ? stack.copyWithCount(moved) : existing.copy();
                if (!existing.isEmpty()) {
                    updated.grow(moved);
                }
                this.setStackInSlot(slot, updated);
            }
            remaining -= moved;
        }
        return stack.getCount() - remaining;
    }

    /** 同一批的所有必定物品共享一次试排。先合并同类，再占用空槽，避免挤掉副产物。 */
    boolean insertBatch(List<MachineProduct> outputs, int multiplier, boolean simulate) {
        ItemStack[] slots = new ItemStack[this.getSlots() - this.inputSlots];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = this.getStackInSlot(this.inputSlots + i);
        }
        for (MachineProduct product : outputs) {
            if (!(product instanceof MachineProduct.ItemProduct item) || item.chance() < 1) continue;
            ItemStack stack = item.stack(item.count() * multiplier);
            if (stack.isEmpty()) return false;
            int remaining = stack.getCount();
            for (int pass = 0; pass < 2 && remaining > 0; pass++) {
                for (int i = 0; i < slots.length && remaining > 0; i++) {
                    ItemStack current = slots[i];
                    if (pass == 0 ? !ItemStack.isSameItemSameComponents(stack, current) : !current.isEmpty()) continue;
                    int space = this.getSlotLimit(this.inputSlots + i) - current.getCount();
                    if (space <= 0) continue;
                    int moved = Math.min(remaining, space);
                    slots[i] = stack.copyWithCount(current.getCount() + moved);
                    remaining -= moved;
                }
            }
            if (remaining > 0) return false;
        }
        if (!simulate) {
            for (int i = 0; i < slots.length; i++) {
                if (slots[i] != this.getStackInSlot(this.inputSlots + i)) {
                    this.setStackInSlot(this.inputSlots + i, slots[i]);
                }
            }
        }
        return true;
    }

    @Override
    protected void onContentsChanged(int slot) {
        if (this.onChanged != null) {
            this.onChanged.run();
        }
    }

    /**
     * 自动化视图：输入槽可插不可抽，输出槽可抽不可插。
     */
    private static final class ExternalView implements net.neoforged.neoforge.items.IItemHandler {

        private final MachineItemHandler handler;

        private ExternalView(MachineItemHandler handler) {
            this.handler = handler;
        }

        @Override
        public int getSlots() {
            return this.handler.getSlots();
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return this.handler.getStackInSlot(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot >= 0 && slot < this.handler.inputSlots ? this.handler.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot >= this.handler.inputSlots ? this.handler.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return this.handler.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return this.handler.isItemValid(slot, stack);
        }
    }
}
