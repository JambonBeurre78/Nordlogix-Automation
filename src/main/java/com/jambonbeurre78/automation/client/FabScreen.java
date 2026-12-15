package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.mfg.FabBlockEntity;
import com.jambonbeurre78.automation.mfg.FabMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** GUI of a part-making machine, drawn with plain fills (no texture): slots, a progress bar, FE and tool wear gauges, the status and the process value. */
public class FabScreen extends AbstractContainerScreen<FabMenu> {
    private static final int BODY = 0xFFC6C6C6, DARK = 0xFF373737, LIGHT = 0xFFFFFFFF, SLOT = 0xFF8B8B8B;

    public FabScreen(FabMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 176;
        imageHeight = 190;
        inventoryLabelY = 96;
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, DARK);
        g.fill(x, y, x + w - 1, y + h - 1, LIGHT);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BODY);
    }

    private static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, DARK);
        g.fill(x, y, x + 18, y + 18, LIGHT);
        g.fill(x, y, x + 17, y + 17, SLOT);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        int x = leftPos, y = topPos;
        panel(g, x, y, imageWidth, imageHeight);
        for (var s : menu.slots) slot(g, x + s.x, y + s.y);
        var d = menu.data;
        // progress
        int total = Math.max(1, d.get(1)), prog = Math.min(total, d.get(0));
        g.fill(x + 70, y + 38, x + 126, y + 46, DARK);
        g.fill(x + 71, y + 39, x + 71 + 54 * prog / total, y + 45, 0xFF3DBE5A);
        // energy (right), tool wear (left of the tool slot is the slot itself: bar under it)
        g.fill(x + 160, y + 20, x + 168, y + 90, DARK);
        int e = d.get(2) * 68 / 1000;
        g.fill(x + 161, y + 89 - e, x + 167, y + 89, 0xFFE8B422);
        int w = d.get(4) * 16 / 1000;
        g.fill(x + 26, y + 71, x + 42, y + 73, DARK);
        g.fill(x + 26, y + 71, x + 26 + w, y + 73, w > 4 ? 0xFF3DBE5A : 0xFFD23C32);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 6, 0x404040, false);
        g.drawString(font, playerInventoryTitle, 8, inventoryLabelY, 0x404040, false);
        var d = menu.data;
        int st = d.get(3);
        Component stc = Component.translatable("gui.mcautomation.fab.status." + st);
        g.drawString(font, stc, 70, 52, st == FabBlockEntity.ST_RUN ? 0x1E7A32 : st == FabBlockEntity.ST_IDLE ? 0x404040 : 0xA02020, false);
        if (d.get(5) > 0) g.drawString(font, Component.literal(d.get(5) + " " + menu.kind.unit), 70, 26, 0x404040, false);
        if (d.get(7) > 0) g.drawString(font, Component.literal(d.get(7) + " FE/t"), 70, 64, 0x404040, false);
        if (d.get(6) == 1) g.drawString(font, Component.translatable("gui.mcautomation.fab.plc"), 70, 76, 0x2A5CAA, false);
        g.drawString(font, Component.translatable("gui.mcautomation.fab.key"), 62, 56, 0x606060, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }
}
