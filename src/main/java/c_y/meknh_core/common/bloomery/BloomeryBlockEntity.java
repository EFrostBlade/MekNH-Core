package c_y.meknh_core.common.bloomery;

import c_y.meknh_core.api.machine.MachineItemHandler;
import c_y.meknh_core.api.multiblock.MultiblockControllerBlockEntity;
import c_y.meknh_core.api.multiblock.MultiblockDefinition;
import c_y.meknh_core.api.recipe.MachineIngredient;
import c_y.meknh_core.api.recipe.MachineProduct;
import c_y.meknh_core.api.recipe.MachineRecipe;
import c_y.meknh_core.api.wrench.DismantleAware;
import c_y.meknh_core.common.blast.PrimitiveBlastFurnaceRegistration;
import c_y.meknh_core.common.data.voltage.MachineLevel;
import c_y.meknh_core.common.recipe.MachineRecipeLookup;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.PlayerMainInvWrapper;
import org.jetbrains.annotations.Nullable;

import static c_y.meknh_core.api.multiblock.MultiblockControllerBlock.*;

/** 炉座独占库存。木炭按批结算，不接通用蒸汽或电力处理。 */
public final class BloomeryBlockEntity extends MultiblockControllerBlockEntity implements DismantleAware {
    private static final ResourceLocation SAND = ResourceLocation.fromNamespaceAndPath("meknh_ores", "iron_sand");
    private static final ResourceLocation BRIQUETTE = ResourceLocation.fromNamespaceAndPath("meknh_ores", "iron_sand_briquette");
    private final MachineItemHandler items = new MachineItemHandler(List.of(64, 64), List.of(64, 64), this::inventoryChanged);
    private final BlockPos middle, mouth;
    private final Port input = new Port(0, null);
    private final Port bottom = new Port(3, Direction.DOWN);
    private boolean packed, visibleBloom, autoEject;
    private int ticks, duration, status;
    private ResourceLocation batchId;
    private MachineRecipe batch;

    public BloomeryBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
                               MultiblockDefinition definition, MachineLevel level) {
        super(type, pos, state, definition, level);
        middle = pos.above();
        mouth = pos.above(2);
    }

    @Override public MachineItemHandler ownItems() { return items; }
    @Override public int progress() { return ticks; }
    @Override public int totalTicks() { return duration; }
    @Override public boolean isRunning() { return status == 4; }
    public int status() { return status; }
    public boolean autoEject() { return autoEject; }
    public void toggleAutoEject() {
        autoEject = !autoEject;
        setChanged();
    }

    public static boolean accepts(int slot, ItemStack stack) {
        if (slot == 1) return stack.is(Items.CHARCOAL);
        if (slot != 0 || stack.isEmpty()) return false;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return SAND.equals(id) || BRIQUETTE.equals(id);
    }

    private void inventoryChanged() {
        setChanged();
        boolean hasBloom = !items.getStackInSlot(2).isEmpty();
        if (visibleBloom != hasBloom) {
            visibleBloom = hasBloom;
            if (level != null && !level.isClientSide)
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private void showCladding(boolean formed) {
        var state = level.getBlockState(middle);
        if (state.getBlock() instanceof FirebrickBlock && state.getValue(FirebrickBlock.BLOOMERY) != formed)
            level.setBlock(middle, state.setValue(FirebrickBlock.BLOOMERY, formed), Block.UPDATE_CLIENTS);
        var top = level.getBlockState(mouth);
        if (top.getBlock() instanceof BloomeryTopBlock && top.getValue(FORMED) != formed)
            level.setBlock(mouth, top.setValue(FORMED, formed), Block.UPDATE_CLIENTS);
    }

    @Override public void invalidateStructure() {
        super.invalidateStructure();
        // 即使拆段后同刻装回也要取消在制批次。正常读档仍由基类先复验。
        if (isFormed()) {
            boolean complete = intact();
            if (!complete) stop(0);
            showCladding(complete);
        }
    }

    @Override public void serverTick() {
        boolean wasFormed = isFormed();
        super.serverTick();
        if (!isFormed()) stop(0);
        if (wasFormed != isFormed()) {
            showCladding(isFormed());
            invalidateCapabilities();
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            level.updateNeighborsAt(mouth, level.getBlockState(mouth).getBlock());
        }
    }

    @Override public void clientTick() {
        if (getBlockState().getValue(ACTIVE)) {
            level.addParticle(ParticleTypes.SMOKE, mouth.getX() + .5, mouth.getY() + 1.02,
                    mouth.getZ() + .5, 0, .07, 0);
        }
    }

    private void stop(int reason) {
        status = reason;
        if (batchId != null) {
            ticks = duration = 0;
            batch = null;
            batchId = null;
            setChanged();
        }
        setActiveState(false);
    }

    @Override protected void tickRecipe(Level world) {
        if (autoEject && !items.getStackInSlot(2).isEmpty()) pushBlooms(world);
        ItemStack iron = items.getStackInSlot(0);
        if (iron.isEmpty()) {
            stop(1);
            return;
        }
        // 两个输入和两个输出分别占用固定槽。仅查本机配方，重载后不继续结算旧对象。
        var recipes = MachineRecipeLookup.allFor(world.getRecipeManager(), definition().id());
        for (int i = 0; i < recipes.size(); i++) {
            var holder = recipes.get(i);
            MachineRecipe recipe = holder.value();
            if (recipe.inputs().size() != 2 || recipe.outputs().size() != 2
                    || !(recipe.inputs().get(0) instanceof MachineIngredient.Item ore)
                    || !(recipe.inputs().get(1) instanceof MachineIngredient.Item fuel)
                    || !(recipe.outputs().get(0) instanceof MachineProduct.ItemProduct bloom)
                    || !(recipe.outputs().get(1) instanceof MachineProduct.ItemProduct slag)
                    || !ore.ingredient().test(iron) || iron.getCount() < ore.count()) continue;
            ItemStack coal = items.getStackInSlot(1);
            if (!fuel.ingredient().test(coal) || coal.getCount() < fuel.count()) {
                stop(2);
                return;
            }
            if (room(2, bloom) < bloom.count()) {
                stop(3);
                return;
            }
            if (!holder.id().equals(batchId) || batch != null && batch != recipe) ticks = 0;
            batchId = holder.id();
            batch = recipe;
            duration = recipe.time() > 0 ? recipe.time() : definition().time();
            status = 4;
            setActiveState(true);
            if (++ticks >= duration) {
                items.extractItem(0, ore.count(), false);
                items.extractItem(1, fuel.count(), false);
                deposit(2, bloom, bloom.count());
                // 满渣不影响铁坯。按出炉时的余量收集，溢出部分不落地、不补发。
                deposit(3, slag, Math.min(slag.count(), room(3, slag)));
                ticks = 0;
            }
            setChanged();
            return;
        }
        stop(1);
    }

    private int room(int slot, MachineProduct.ItemProduct product) {
        ItemStack stored = items.getStackInSlot(slot);
        var item = MachineProduct.findItem(product.id());
        if (item == null || !stored.isEmpty() && !stored.is(item)) return 0;
        return items.getSlotLimit(slot) - stored.getCount();
    }

    private void deposit(int slot, MachineProduct.ItemProduct product, int count) {
        if (count > 0) items.setStackInSlot(slot, product.stack(items.getStackInSlot(slot).getCount() + count));
    }

    private void pushBlooms(Level world) {
        Direction front = getBlockState().getValue(FACING);
        BlockPos target = worldPosition.relative(front.getOpposite());
        if (!world.isLoaded(target)) return;
        var handler = world.getCapability(Capabilities.ItemHandler.BLOCK, target, front);
        if (handler == null) return;
        ItemStack stack = items.getStackInSlot(2);
        var left = ItemHandlerHelper.insertItem(handler, stack.copy(), false);
        if (left.getCount() < stack.getCount()) items.setStackInSlot(2, left);
    }

    @Override public void invalidateCapabilities() {
        super.invalidateCapabilities();
        if (level != null) level.invalidateCapabilities(mouth);
    }

    // 包括同刻拆段和管道缓存的旧视图。上段不持有另一个方块实体。
    boolean intact() {
        return !isRemoved() && isFormed()
                && level.getBlockState(middle).is(PrimitiveBlastFurnaceRegistration.PRIMITIVE_BLAST_FURNACE_BRICKS.get())
                && level.getBlockState(mouth).is(BloomeryRegistration.TOP.get());
    }

    @Nullable IItemHandler feed() { return intact() ? input : null; }

    @Nullable public IItemHandler output(@Nullable Direction side) {
        if (side == null || !intact()) return null;
        if (side == Direction.DOWN) return bottom;
        return side == getBlockState().getValue(FACING).getOpposite() ? new Port(2, side) : null;
    }

    private final class Port implements IItemHandler {
        private final int first;
        private final Direction side;

        Port(int first, Direction side) {
            this.first = first;
            this.side = side;
        }

        private boolean available(int slot) {
            return slot >= 0 && slot < getSlots() && intact()
                    && (first != 2 || side == getBlockState().getValue(FACING).getOpposite());
        }

        @Override public int getSlots() { return first == 0 ? 2 : 1; }
        @Override public int getSlotLimit(int slot) { return items.getSlotLimit(first + slot); }
        @Override public ItemStack getStackInSlot(int slot) {
            return available(slot) ? items.getStackInSlot(first + slot) : ItemStack.EMPTY;
        }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return first == 0 && available(slot) && accepts(slot, stack);
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? items.insertItem(slot, stack, simulate) : stack;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return first != 0 && available(slot) ? items.extractItem(first, amount, simulate) : ItemStack.EMPTY;
        }
    }

    public boolean takeBloom(Player player, BlockHitResult hit) {
        Direction front = getBlockState().getValue(FACING);
        if (hit.getDirection() != front || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                || !visibleBloom || !intact()) return false;
        var local = hit.getLocation().subtract(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
        double along = front.getAxis() == Direction.Axis.X ? local.z : local.x;
        if (along < .25 || along > .75 || local.y < .25 || local.y > 11.0 / 16) return false;
        var left = ItemHandlerHelper.insertItemStacked(new PlayerMainInvWrapper(player.getInventory()),
                items.getStackInSlot(2).copy(), false);
        items.setStackInSlot(2, left);
        return true;
    }

    @Override public boolean openControllerGui(ServerPlayer player) {
        player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new BloomeryMenu(id, inventory, this),
                Component.translatable("multiblock.meknh_core.bloomery")), buf -> buf.writeBlockPos(worldPosition));
        return true;
    }

    @Override public void onDismantleSaved(ItemStack drop) {
        packed = true;
        // 逐段拆卸会结束这炉加工。保留未消耗的物料、已有产物和设置。
        CustomData.update(DataComponents.BLOCK_ENTITY_DATA, drop, tag -> {
            tag.remove("BloomRecipe");
            tag.remove("BloomTicks");
        });
    }

    @Override public void onControllerRemoved() {
        if (level != null && !level.isClientSide) showCladding(false);
        if (!packed && level != null && !level.isClientSide) {
            for (int slot = 0; slot < items.getSlots(); slot++) {
                var stack = items.extractItem(slot, items.getSlotLimit(slot), false);
                if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                        worldPosition.getZ(), stack);
            }
        }
        super.onControllerRemoved();
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("BloomeryItems", items.serializeNBT(registries));
        tag.putBoolean("EjectBlooms", autoEject);
        tag.putInt("BloomTicks", ticks);
        if (batchId != null) tag.putString("BloomRecipe", batchId.toString());
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.deserializeNBT(registries, tag.getCompound("BloomeryItems"));
        visibleBloom = !items.getStackInSlot(2).isEmpty();
        autoEject = tag.getBoolean("EjectBlooms");
        ticks = tag.getInt("BloomTicks");
        batchId = tag.contains("BloomRecipe") ? ResourceLocation.parse(tag.getString("BloomRecipe")) : null;
        batch = null;
    }
}
