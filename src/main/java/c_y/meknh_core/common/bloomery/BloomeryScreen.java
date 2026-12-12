package c_y.meknh_core.common.bloomery;

import c_y.meknh_core.client.jei.MeknhJeiPlugin;
import c_y.meknh_core.common.gui.element.ProgressElement;
import c_y.meknh_core.common.gui.element.SecurityTabRenderer;
import c_y.meknh_core.common.gui.element.TabStrip;
import c_y.meknh_core.common.gui.layout.MachineGuiTextures;
import c_y.meknh_core.common.gui.render.BrickMachineNameplate;
import c_y.meknh_core.common.gui.render.MachineBackgroundMaterial;
import c_y.meknh_core.common.gui.render.MetalMachineBackground;
import c_y.meknh_core.common.security.SecurityMenuActions;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.fml.ModList;

public final class BloomeryScreen extends AbstractContainerScreen<BloomeryMenu> {
    private static final String KEY = "gui.meknh_core.bloomery.";
    private static final int IVORY = 0xFFF9E8C8, AMBER = 0xFFFFBE63;
    private static final Component IRON = Component.translatable(KEY + "iron");
    private static final Component FUEL = Component.translatable(KEY + "fuel");
    private static final Component BLOOM = Component.translatable(KEY + "bloom");
    private static final Component SLAG = Component.translatable(KEY + "slag");
    private static final Component OVERFLOW = Component.translatable(KEY + "overflow");
    private static final boolean HAS_JEI = ModList.get().isLoaded("jei");

    public BloomeryScreen(BloomeryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 177;
    }

    /** 实际炉窗和 JEI 使用同一套槽位、铭牌底板和物料标注。 */
    public static void drawChamber(GuiGraphics g, Font font, int x, int y) {
        g.fill(x + 5, y + 19, x + 171, y + 67, 0xFF281D18);
        g.fill(x + 6, y + 20, x + 170, y + 66, 0xFF503B2E);
        g.fill(x + 6, y + 20, x + 170, y + 21, 0xFFC59664);
        g.fill(x + 64, y + 23, x + 112, y + 63, 0xFF30241D);
        int input = x + BloomeryMenu.INPUT_X - 1;
        int output = x + BloomeryMenu.OUTPUT_X - 1;
        int top = y + BloomeryMenu.TOP_Y - 1;
        int bottom = y + BloomeryMenu.BOTTOM_Y - 1;
        g.blit(MachineGuiTextures.SLOT_INPUT, input, top, 0, 0, 18, 18, 18, 18);
        g.blit(MachineGuiTextures.SLOT_INPUT, input, bottom, 0, 0, 18, 18, 18, 18);
        g.blit(MachineGuiTextures.SLOT_OUTPUT, output, top, 0, 0, 18, 18, 18, 18);
        g.blit(MachineGuiTextures.SLOT_OUTPUT, output, bottom, 0, 0, 18, 18, 18, 18);
        g.drawCenteredString(font, IRON, x + 25, top + 5, IVORY);
        g.drawCenteredString(font, FUEL, x + 25, bottom + 5, IVORY);
        g.drawCenteredString(font, BLOOM, x + 151, top + 5, AMBER);
        g.drawCenteredString(font, SLAG, x + 151, bottom + 5, IVORY);
    }

    @Override protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        MetalMachineBackground.renderBase(g, leftPos, topPos, imageWidth, imageHeight,
                MachineBackgroundMaterial.PRIMITIVE_BRICK);
        drawChamber(g, font, leftPos, topPos);
        g.fill(leftPos + 6, topPos + 67, leftPos + 170, topPos + 92, 0xEE271C17);
        g.fill(leftPos + 6, topPos + 91, leftPos + 170, topPos + 92, 0xFFB68B5C);
        for (int i = 4; i < menu.slots.size(); i++) {
            Slot slot = menu.slots.get(i);
            g.blit(MachineGuiTextures.SLOT, leftPos + slot.x - 1, topPos + slot.y - 1, 0, 0, 18, 18, 18, 18);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        BrickMachineNameplate.render(g, font, title, imageWidth, titleLabelY);
        int total = menu.totalTicks();
        float ratio = total > 0 ? (float) menu.progress() / total : 0;
        g.drawCenteredString(font, (int) (ratio * 100) + "%", 88, 30, AMBER);
        ProgressElement.render(g, MachineGuiTextures.PROGRESS, ratio, 72, 46, 32, 8);
        g.drawString(font, Component.translatable(KEY + "status." + menu.status()), 10, 70, IVORY);
        if (total > 0) {
            String time = menu.progress() / 20 + " / " + total / 20 + " s";
            g.drawString(font, time, 166 - font.width(time), 70, AMBER);
        }
        Slot slag = menu.getSlot(3);
        boolean full = slag.hasItem() && slag.getItem().getCount() >= slag.getMaxStackSize();
        g.drawCenteredString(font, OVERFLOW, 88, 81, full ? AMBER : 0xFFCBB299);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        SecurityTabRenderer.render(g, font, leftPos, topPos, imageWidth, mouseX, mouseY, menu.securityMode(minecraft.player));
        TabStrip.renderAutoIo(g, leftPos, topPos, menu.autoEject());
        if (TabStrip.isOverAutoIo(mouseX, mouseY, leftPos, topPos)) {
            g.renderTooltip(font, Component.translatable(KEY + (menu.autoEject() ? "eject.on" : "eject.off")), mouseX, mouseY);
        } else if (overProgress(mouseX, mouseY)) {
            g.renderTooltip(font, Component.translatable(KEY + "recipes"), mouseX, mouseY);
        } else {
            renderTooltip(g, mouseX, mouseY);
        }
    }

    private boolean overProgress(double mouseX, double mouseY) {
        return HAS_JEI && isHovering(64, 23, 48, 40, mouseX, mouseY);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && overProgress(mouseX, mouseY) && MeknhJeiPlugin.openMultiblockRecipes(BloomeryRegistration.ID)) {
            return true;
        }
        if (button == 0 && TabStrip.isOverAutoIo(mouseX, mouseY, leftPos, topPos)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, BloomeryMenu.BUTTON_EJECT);
            return true;
        }
        if (SecurityTabRenderer.isClick(mouseX, mouseY, button, leftPos, topPos, imageWidth)) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, SecurityMenuActions.BUTTON_SECURITY);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
