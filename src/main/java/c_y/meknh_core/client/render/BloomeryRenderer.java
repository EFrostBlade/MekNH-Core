package c_y.meknh_core.client.render;

import c_y.meknh_core.api.multiblock.MultiblockControllerBlock;
import c_y.meknh_core.api.multiblock.MultiblockControllerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;

/** 只在炉座正面的炉膛里显示一件可取的铁坯。 */
public final class BloomeryRenderer implements BlockEntityRenderer<MultiblockControllerBlockEntity> {
    private final ItemRenderer renderer;
    public BloomeryRenderer(BlockEntityRendererProvider.Context context) { renderer = context.getItemRenderer(); }

    @Override public void render(MultiblockControllerBlockEntity furnace, float partialTick, PoseStack poses,
                                 MultiBufferSource buffers, int light, int overlay) {
        var state = furnace.getBlockState();
        if (!state.getValue(MultiblockControllerBlock.FORMED)) return;
        var stack = furnace.ownItems().getStackInSlot(2);
        if (stack.isEmpty()) return;
        var front = state.getValue(MultiblockControllerBlock.FACING);
        poses.pushPose();
        poses.translate(.5, .44, .5);
        poses.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        poses.translate(0, 0, .47);
        poses.scale(.5F, .5F, .5F);
        // 炉座是不透明的整块，内部光照为零。熄火后取炉前空格的光照。
        int frontLight = state.getValue(MultiblockControllerBlock.ACTIVE) ? LightTexture.FULL_BRIGHT
                : LevelRenderer.getLightColor(furnace.getLevel(), furnace.getBlockPos().relative(front));
        renderer.renderStatic(stack, ItemDisplayContext.FIXED, frontLight, overlay, poses, buffers, furnace.getLevel(), 0);
        poses.popPose();
    }
}
