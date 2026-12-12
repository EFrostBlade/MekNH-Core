package c_y.meknh_core.client.jei;

import c_y.meknh_core.api.recipe.MachineRecipe;
import c_y.meknh_core.common.bloomery.BloomeryMenu;
import c_y.meknh_core.common.bloomery.BloomeryScreen;
import c_y.meknh_core.common.gui.render.BrickMachineNameplate;
import c_y.meknh_core.common.gui.render.MachineBackgroundMaterial;
import c_y.meknh_core.common.gui.render.MetalMachineBackground;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** 配方按铁料、木炭和铁坯、炉渣的顺序定义，耗时按无动力炉的原始刻数显示。 */
final class BloomeryRecipeLayout implements MultiblockRecipeLayout, IDrawable {
    @Override public IDrawable background() { return this; }
    @Override public int getWidth() { return MultiblockRecipeCategory.WIDTH; }
    @Override public int getHeight() { return MultiblockRecipeCategory.HEIGHT; }

    @Override public void draw(GuiGraphics graphics, int x, int y) {
        MetalMachineBackground.renderBase(graphics, x, y, getWidth(), getHeight(),
                MachineBackgroundMaterial.PRIMITIVE_BRICK);
        BloomeryScreen.drawChamber(graphics, Minecraft.getInstance().font, x, y);
    }

    @Override public void setRecipe(IRecipeLayoutBuilder builder, MachineRecipe recipe) {
        MachineRecipeCategory.addIngredient(builder.addInputSlot(BloomeryMenu.INPUT_X, BloomeryMenu.TOP_Y),
                recipe.inputs().get(0));
        MachineRecipeCategory.addIngredient(builder.addInputSlot(BloomeryMenu.INPUT_X, BloomeryMenu.BOTTOM_Y),
                recipe.inputs().get(1));
        MachineRecipeCategory.addProduct(builder.addOutputSlot(BloomeryMenu.OUTPUT_X, BloomeryMenu.TOP_Y),
                recipe.outputs().get(0));
        MachineRecipeCategory.addProduct(builder.addOutputSlot(BloomeryMenu.OUTPUT_X, BloomeryMenu.BOTTOM_Y),
                recipe.outputs().get(1));
    }

    @Override public void draw(GuiGraphics graphics, MachineRecipe recipe, int time) {
        BrickMachineNameplate.render(graphics, Minecraft.getInstance().font,
                Component.translatable("jei.meknh_core.table.time", time / 20), getWidth(), 6);
        MultiblockRecipeCategory.drawProgress(graphics, 72, 39);
    }
}
