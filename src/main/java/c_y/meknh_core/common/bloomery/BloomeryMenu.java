package c_y.meknh_core.common.bloomery;

import c_y.meknh_core.common.blast.BlastProgressSync;
import c_y.meknh_core.common.security.SecurityMenuActions;
import mekanism.api.security.SecurityMode;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

/** 炉口和炉座都打开炉座的四个槽。自动化的单向限制不妨碍玩家取回原料。 */
public final class BloomeryMenu extends AbstractContainerMenu {
    public static final int BUTTON_EJECT = 0;
    public static final int INPUT_X = 44, OUTPUT_X = 116, TOP_Y = 24, BOTTOM_Y = 46;
    private static final int MACHINE_SLOTS = 4, DATA_SIZE = 6;
    private final BlockPos pos;
    @Nullable private final BloomeryBlockEntity furnace;
    private final boolean openedFormed;
    private final ContainerData data;

    public BloomeryMenu(int id, Inventory inventory, BloomeryBlockEntity furnace) {
        this(id, inventory, furnace.getBlockPos(), furnace, new FurnaceData(furnace));
    }

    public BloomeryMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), null, new SimpleContainerData(DATA_SIZE));
    }

    private BloomeryMenu(int id, Inventory inventory, BlockPos pos, @Nullable BloomeryBlockEntity furnace,
                         ContainerData data) {
        super(BloomeryRegistration.MENU.get(), id);
        this.pos = pos;
        this.furnace = furnace;
        this.openedFormed = furnace != null && furnace.isFormed();
        this.data = data;
        // Client slots are menu mirrors. Do not edit the client's block entity when predicting a click.
        ItemStackHandler items = furnace == null ? new ItemStackHandler(MACHINE_SLOTS) : furnace.ownItems();
        for (int i = 0; i < MACHINE_SLOTS; i++) {
            addSlot(new SlotItemHandler(items, i, i < 2 ? INPUT_X : OUTPUT_X, i % 2 == 0 ? TOP_Y : BOTTOM_Y) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return BloomeryBlockEntity.accepts(index, stack);
                }

                @Override public void setChanged() {
                    super.setChanged();
                    if (furnace != null) furnace.setChanged();
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, 95 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 8 + col * 18, 153));
        addDataSlots(data);
    }

    public int progress() { return BlastProgressSync.join(data.get(0), data.get(1)); }
    public int totalTicks() { return BlastProgressSync.join(data.get(2), data.get(3)); }
    public int status() { return data.get(4); }
    public boolean autoEject() { return data.get(5) != 0; }
    public SecurityMode securityMode(Player player) {
        return SecurityMenuActions.modeOf(player.level().getBlockEntity(pos));
    }

    @Override public boolean stillValid(Player player) {
        if (player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > 64) return false;
        // 已成型的炉体被拆开时关闭窗口。玩家仍可从单独的炉座重新开窗取回库存。
        return player.level().isClientSide || furnace != null && !furnace.isRemoved()
                && player.level().getBlockEntity(pos) == furnace && (!openedFormed || furnace.intact())
                && furnace.meknh_core$canAccess(player);
    }

    @Override public boolean clickMenuButton(Player player, int id) {
        if (furnace == null || !stillValid(player)) return false;
        if (id == BUTTON_EJECT) {
            furnace.toggleAutoEject();
            return true;
        }
        return id == SecurityMenuActions.BUTTON_SECURITY && SecurityMenuActions.cycle(player, furnace);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < MACHINE_SLOTS) {
            if (!moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, 2, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    private record FurnaceData(BloomeryBlockEntity furnace) implements ContainerData {
        @Override public int get(int index) {
            return switch (index) {
                case 0 -> BlastProgressSync.low(furnace.progress());
                case 1 -> BlastProgressSync.high(furnace.progress());
                case 2 -> BlastProgressSync.low(furnace.totalTicks());
                case 3 -> BlastProgressSync.high(furnace.totalTicks());
                case 4 -> furnace.status();
                case 5 -> furnace.autoEject() ? 1 : 0;
                default -> throw new IndexOutOfBoundsException(index);
            };
        }

        @Override public void set(int index, int value) { }
        @Override public int getCount() { return DATA_SIZE; }
    }
}
