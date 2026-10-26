package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.menu.RackMenu;
import com.jambonbeurre78.automation.net.PlcActionPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The open cabinet: one column per section with its two DIN rails (2 x 2 slots each), the backplane budget and the
 * channels the cards open, and the way to the program.
 */
public class RackScreen extends AbstractContainerScreen<RackMenu> {
    private static final int W = 320, H = 224;

    public RackScreen(RackMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = W;
        imageHeight = H;
        inventoryLabelX = 80;
        inventoryLabelY = RackMenu.INV_Y - 11;
    }

    private Hardware hardware() {
        List<ItemStack> l = new ArrayList<>();
        for (int i = 0; i < menu.sections * SectionBlockEntity.SLOTS; i++) l.add(menu.slots.get(i).getItem());
        return new Hardware(l);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        renderBg(g, pt, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + W, y + H, 0xFFC6C6C6);
        g.fill(x, y, x + W, y + 2, 0xFFFFFFFF);
        g.fill(x, y, x + 2, y + H, 0xFFFFFFFF);
        g.fill(x, y + H - 2, x + W, y + H, 0xFF555555);
        g.fill(x + W - 2, y, x + W, y + H, 0xFF555555);
        int x0 = x + (W - menu.sections * RackMenu.COL_W) / 2;
        for (int s = 0; s < menu.sections; s++) {
            int cx = x0 + s * RackMenu.COL_W;
            // the section: grey frame, galvanised plate, two rails behind the modules
            g.fill(cx - 2, y + 16, cx + RackMenu.COL_W - 2, y + 106, 0xFF9DA0A4);
            g.fill(cx, y + 18, cx + RackMenu.COL_W - 4, y + 104, 0xFFB2A884);
            for (int rail : new int[]{0, 1}) {
                int ry = y + RackMenu.SLOT_Y0 + rail * 42 + 16;
                g.fill(cx, ry, cx + RackMenu.COL_W - 4, ry + 4, 0xFF92979E);
            }
            for (int j = 0; j < SectionBlockEntity.SLOTS; j++) {
                int sx = cx + 1 + (j % 2) * 18, sy = y + RackMenu.SLOT_Y0 - 1 + (j / 2) * 18 + (j >= 4 ? 6 : 0);
                g.fill(sx, sy, sx + 18, sy + 18, 0xFF373737);
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF8B8B8B);
            }
        }
        for (int r = 0; r < 4; r++)
            for (int c = 0; c < 9; c++) {
                int sx = x + 79 + c * 18, sy = y + RackMenu.INV_Y - 1 + r * 18 + (r == 3 ? 4 : 0);
                g.fill(sx, sy, sx + 18, sy + 18, 0xFF373737);
                g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF8B8B8B);
            }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, Component.translatable("screen.mcautomation.rack_title", menu.sections), 8, 5, 0xFF404040, false);
        g.fill(250, 3, 314, 15, 0xFF3A6E8C);
        g.drawCenteredString(font, Component.translatable("screen.mcautomation.to_program"), 282, 5, 0xFFFFFFFF);
        Hardware hw = hardware();
        int col = hw.ok() ? 0xFF207030 : 0xFFC02020;
        Component status = hw.ok()
                ? Component.translatable("screen.mcautomation.hw_ok", hw.draw, hw.supply, hw.inputs, hw.outputs, hw.drives.size())
                : Component.translatable("screen.mcautomation.fault." + hw.fault.name().toLowerCase());
        g.drawString(font, status, 8, 106, col, false);
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null && level.getBlockEntity(menu.head) instanceof SectionBlockEntity head) {
            boolean ok = head.fault() != Hardware.Fault.NO_POWER;
            g.drawString(font, ok ? Component.translatable("screen.mcautomation.power", head.energy(), com.jambonbeurre78.automation.Config.buffer(), head.usage())
                    : Component.translatable("screen.mcautomation.fault.no_power"), 8, 116, ok ? 0xFF505050 : 0xFFC02020, false);
        }
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        renderTooltip(g, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (mx >= leftPos + 250 && mx < leftPos + 314 && my >= topPos + 3 && my < topPos + 15) {
            PacketDistributor.sendToServer(new PlcActionPayload(menu.head, PlcActionPayload.OPEN_PROGRAM, 0, 0, 0));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
}
