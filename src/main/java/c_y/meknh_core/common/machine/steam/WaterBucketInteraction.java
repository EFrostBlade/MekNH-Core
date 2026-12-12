package c_y.meknh_core.common.machine.steam;

import c_y.meknh_core.common.security.SecurityInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public final class WaterBucketInteraction {
    private WaterBucketInteraction() {}

    public static ItemInteractionResult fill(Level level, BlockPos pos, Player player, InteractionHand hand,
                                             IFluidHandler tank) {
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!SecurityInteractions.checkAccess(level, pos, player)) return ItemInteractionResult.FAIL;

        FluidStack water = new FluidStack(Fluids.WATER, FluidType.BUCKET_VOLUME);
        if (tank.fill(water, IFluidHandler.FluidAction.SIMULATE) != water.getAmount()) {
            player.displayClientMessage(Component.translatable("gui.meknh_core.bucket.no_space"), true);
            return ItemInteractionResult.FAIL;
        }
        tank.fill(water, IFluidHandler.FluidAction.EXECUTE);
        player.setItemInHand(hand, BucketItem.getEmptySuccessItem(player.getItemInHand(hand), player));
        level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
        return ItemInteractionResult.CONSUME;
    }
}
