package c_y.meknh_core.client.render;

import c_y.meknh_core.MekNHCore;
import c_y.meknh_core.api.machine.MachineBlock;
import c_y.meknh_core.api.machine.MachineBlockEntity;
import c_y.meknh_core.api.machine.ShakingTableBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Local model coordinates use sixteenths of a block, with the wheel facing north. */
public final class ShakingTableRenderer implements BlockEntityRenderer<MachineBlockEntity> {
    private static final ModelResourceLocation DRY = part("deck");
    private static final ModelResourceLocation WET = part("deck_wet");
    private static final ModelResourceLocation WHEEL = part("wheel");
    private static final ModelResourceLocation ROD = part("rod");
    private static final double AXLE_X = 10.5, AXLE_Y = 5.125, CRANK = 0.75;
    private static final double SLIDER_X = 5, SLIDER_Y = 7;
    private static final double ROD_LENGTH = Math.hypot(AXLE_X - SLIDER_X, SLIDER_Y - AXLE_Y - CRANK);

    private static ModelResourceLocation part(String path) {
        return ModelResourceLocation.standalone(MekNHCore.rl("block/machine/shaking_table/" + path));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(DRY);
        event.register(WET);
        event.register(WHEEL);
        event.register(ROD);
    }

    @Override
    public void render(MachineBlockEntity machine, float partialTick, PoseStack poses, MultiBufferSource buffers,
                       int light, int overlay) {
        var level = machine.getLevel();
        BlockState state = machine.getBlockState();
        if (level == null || !(state.getBlock() instanceof ShakingTableBlock)) return;
        boolean running = state.getValue(MachineBlock.ACTIVE);
        double angle = running ? (level.getGameTime() % 20 + partialTick) * (Math.PI / 10) : 0;

        // The crank pin orbits the axle. The other bearing slides at a fixed height on the deck.
        double pinX = AXLE_X - CRANK * Math.sin(angle);
        double pinY = AXLE_Y + CRANK * Math.cos(angle);
        double dy = pinY - SLIDER_Y;
        double dx = Math.sqrt(ROD_LENGTH * ROD_LENGTH - dy * dy);
        double sliderX = pinX - dx;

        Minecraft client = Minecraft.getInstance();
        ModelManager models = client.getModelManager();
        ModelBlockRenderer renderer = client.getBlockRenderer().getModelRenderer();
        VertexConsumer vertices = buffers.getBuffer(RenderType.entityCutout(InventoryMenu.BLOCK_ATLAS));
        poses.pushPose();
        poses.translate(0.5, 0, 0.5);
        poses.mulPose(Axis.YP.rotationDegrees(180 - state.getValue(MachineBlock.FACING).toYRot()));
        poses.translate(-0.5, 0, -0.5);
        if (!state.getValue(ShakingTableBlock.EXTENDED)) poses.scale(1, 1, 0.5F);

        poses.pushPose();
        poses.translate((sliderX - SLIDER_X) / 16, 8.0 / 16, 1.5 / 16);
        poses.mulPose(Axis.XP.rotationDegrees(-10));
        renderer.renderModel(poses.last(), vertices, state, models.getModel(running ? WET : DRY), 1, 1, 1, light, overlay);
        poses.popPose();

        poses.pushPose();
        poses.translate(AXLE_X / 16, AXLE_Y / 16, 1.125 / 16);
        poses.mulPose(Axis.ZP.rotation((float) angle));
        renderer.renderModel(poses.last(), vertices, state, models.getModel(WHEEL), 1, 1, 1, light, overlay);
        poses.popPose();

        poses.translate(sliderX / 16, SLIDER_Y / 16, 0.375 / 16);
        poses.mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        renderer.renderModel(poses.last(), vertices, state, models.getModel(ROD), 1, 1, 1, light, overlay);
        poses.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(MachineBlockEntity machine) {
        BlockState state = machine.getBlockState();
        AABB bounds = new AABB(machine.getBlockPos());
        if (!state.getValue(ShakingTableBlock.EXTENDED)) return bounds;
        Direction back = state.getValue(MachineBlock.FACING).getOpposite();
        return bounds.expandTowards(back.getStepX(), 0, back.getStepZ());
    }
}
