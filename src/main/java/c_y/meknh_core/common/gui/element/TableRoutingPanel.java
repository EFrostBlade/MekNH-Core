package c_y.meknh_core.common.gui.element;

import c_y.meknh_core.common.gui.menu.MachineMenu;
import c_y.meknh_core.common.gui.render.MekButtonHover;
import c_y.meknh_core.common.machine.config.SideMode;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Item tab's second page. Keep the common destination visible on every page. */
final class TableRoutingPanel {
    private static final int PER_PAGE = 4;
    private static final int FIRST_Y = 35;
    private static final int ROW_HEIGHT = 16;
    private static final String PREFIX = "gui.meknh_core.routing.";
    private static final SideConfigPanel.RelSide[] SIDES = SideConfigPanel.RelSide.values();

    private final MachineMenu menu;
    private final List<ItemStack> icons;
    private int page;

    TableRoutingPanel(MachineMenu menu) {
        this.menu = menu;
        icons = menu.routeProducts().stream().map(id -> new ItemStack(BuiltInRegistries.ITEM.get(id))).toList();
    }

    private int index(int line) {
        return line == PER_PAGE ? icons.size() : page * PER_PAGE + line;
    }

    private Component name(int i) {
        if (i == icons.size()) return Component.translatable(PREFIX + "other");
        return icons.get(i).isEmpty() ? Component.literal(menu.routeProducts().get(i).toString()) : icons.get(i).getHoverName();
    }

    private static int relative(Direction side, Direction facing) {
        for (int i = 0; i < SIDES.length; i++) {
            if (SIDES[i].direction(facing) == side) return i;
        }
        return -1;
    }

    private static boolean blocked(SideConfigPanel.Context context, Direction side) {
        return side != null && !SideMode.byOrdinal(context.sideMode(0, side)).allowsExtract();
    }

    private static void button(GuiGraphics g, Font font, int x, int y, int width, Component text,
                               int color, int mouseX, int mouseY) {
        MekButtonHover.drawBase(g, x, y, width, 14, mouseX, mouseY, true);
        g.drawString(font, text, x + (width - font.width(text)) / 2, y + 3, color, true);
    }

    void render(GuiGraphics g, Font font, SideConfigPanel.Context context, int x, int y,
                int mouseX, int mouseY, int labelColor) {
        boolean on = menu.routingEnabled();
        button(g, font, x + 6, y + 20, 144, Component.translatable(PREFIX + (on ? "on" : "off")),
                on ? 0x9AFFA0 : 0xDDDDDD, mouseX, mouseY);
        for (int line = 0; line <= PER_PAGE; line++) {
            int i = index(line);
            if (line < PER_PAGE && i >= icons.size()) continue;
            int top = y + FIRST_Y + ROW_HEIGHT * line;
            if (i < icons.size()) g.renderItem(icons.get(i), x + 6, top);
            int left = i < icons.size() ? 24 : 8;
            String title = name(i).getString();
            if (font.width(title) > 92 - left) title = font.plainSubstrByWidth(title, 92 - left - font.width("…")) + "…";
            g.drawString(font, title, x + left, top + 4, labelColor, false);
            Direction side = menu.routeSide(i);
            Component target = side == null ? Component.translatable(PREFIX + (i == icons.size() ? "hold" : "default"))
                    : Component.translatable("gui.meknh_core.side.face." + SIDES[relative(side, context.facing())].key());
            boolean closed = blocked(context, side);
            button(g, font, x + 94, top + 1, 56, closed ? Component.literal("! ").append(target) : target,
                    closed ? 0xFF9782 : side == null ? 0xDDDDDD : 0xA6EAFF, mouseX, mouseY);
        }
        button(g, font, x + 26, y + 117, 104, Component.translatable(PREFIX + "back"), 0xFFFFFF, mouseX, mouseY);
        if (page > 0) button(g, font, x + 6, y + 117, 18, Component.literal("<"), 0xFFFFFF, mouseX, mouseY);
        if ((page + 1) * PER_PAGE < icons.size())
            button(g, font, x + 132, y + 117, 18, Component.literal(">"), 0xFFFFFF, mouseX, mouseY);
    }

    /** Returns true to return to the side diagram. */
    boolean clicked(SideConfigPanel.Context context, int x, int y, int button) {
        if (button != 0 && button != 1) return false;
        if (x >= 6 && x < 150 && y >= 20 && y < 34) {
            context.sendButton(MachineMenu.BUTTON_ROUTE_TOGGLE);
        } else if (y >= 117 && y < 131) {
            if (x >= 26 && x < 130) return true;
            if (x >= 6 && x < 24 && page > 0) page--;
            if (x >= 132 && x < 150 && (page + 1) * PER_PAGE < icons.size()) page++;
        } else if (x >= 94 && x < 150 && y >= FIRST_Y && y < FIRST_Y + ROW_HEIGHT * (PER_PAGE + 1)) {
            int line = (y - FIRST_Y) / ROW_HEIGHT;
            int i = index(line);
            if (line < PER_PAGE && i >= icons.size()) return false;
            context.sendButton(MachineMenu.routeButton(i, button == 1, Screen.hasShiftDown()));
        }
        return false;
    }

    void tooltip(GuiGraphics g, Font font, SideConfigPanel.Context context, int mx, int my, int x, int y) {
        if (x < 6 || x >= 150) return;
        if (y < FIRST_Y) {
            g.renderTooltip(font, Component.translatable(PREFIX + "help"), mx, my);
            return;
        }
        int line = (y - FIRST_Y) / ROW_HEIGHT;
        int i = index(line);
        if (line > PER_PAGE || (line < PER_PAGE && i >= icons.size())) return;
        Component help = Component.translatable(PREFIX + (blocked(context, menu.routeSide(i)) ? "closed"
                : i == icons.size() ? "catch_all" : "click"));
        g.renderComponentTooltip(font, List.of(name(i), help), mx, my);
    }
}
