package c_y.meknh_core.api.machine;

import c_y.meknh_core.api.recipe.MachineProduct;
import c_y.meknh_core.common.recipe.MachineRecipeLookup;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** The two output slots are shared. A route belongs to the item, even after a feed change. */
public final class ShakingTableRoutes {
    private final Map<ResourceLocation, Direction> destinations = new HashMap<>();
    private boolean enabled;
    @Nullable private Direction other;

    public boolean enabled() {
        return enabled;
    }

    /** Null identifies the row for products with no individual destination. */
    public @Nullable Direction direction(@Nullable ResourceLocation item) {
        return item == null ? other : destinations.get(item);
    }

    boolean allows(ItemStack stack, Direction side) {
        return !enabled || destinations.getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()), other) == side;
    }

    void toggle() {
        enabled = !enabled;
    }

    void set(@Nullable ResourceLocation item, @Nullable Direction side) {
        if (item == null) other = side;
        else if (side == null) destinations.remove(item);
        else destinations.put(item, side);
    }

    // Snapshot only when opening a menu. Retain configured products even if a recipe was removed.
    public List<ResourceLocation> products(MachineBlockEntity table) {
        var ids = new TreeSet<>(destinations.keySet());
        for (var holder : MachineRecipeLookup.effectiveFor(table.getLevel().getRecipeManager(), table.definition().id())) {
            var recipe = holder.value();
            if (!recipe.matchesLevel(table.machineLevel().recipeTier())) continue;
            for (var product : recipe.outputs()) {
                if (product instanceof MachineProduct.ItemProduct item) ids.add(item.id());
            }
        }
        return List.copyOf(ids);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putBoolean("Enabled", enabled);
        if (other != null) tag.putString("Other", other.getName());
        var items = new CompoundTag();
        destinations.forEach((id, side) -> items.putString(id.toString(), side.getName()));
        tag.put("Items", items);
        return tag;
    }

    void load(CompoundTag tag) {
        enabled = tag.getBoolean("Enabled");
        other = Direction.byName(tag.getString("Other"));
        destinations.clear();
        var items = tag.getCompound("Items");
        for (String id : items.getAllKeys()) {
            set(ResourceLocation.parse(id), Direction.byName(items.getString(id)));
        }
    }
}
