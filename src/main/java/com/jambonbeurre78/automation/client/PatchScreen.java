package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.net.bus.PatchMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** The patch cabinet: the ME uplink on top, the automation sub-network below it, the PLC cabinets in the order data flows. */
public class PatchScreen extends AbstractContainerScreen<PatchMenu> {
    private static final int W = 220, H = 190, INK = 0xFF303030, OK = 0xFF2E8B3E, BAD = 0xFFC02020, GREY = 0xFF707070;

    public PatchScreen(PatchMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = W;
        imageHeight = H;
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        int x = leftPos, y = topPos;
        g.fill(x, y, x + W, y + H, 0xFFC6C6C6);
        g.fill(x + 3, y + 3, x + W - 3, y + H - 3, 0xFF8B8B8B);
        g.fill(x + 4, y + 4, x + W - 4, y + H - 4, 0xFFF0F0F0);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        CompoundTag d = menu.data;
        g.drawString(font, title, 8, 7, INK, false);
        int y = 22;
        boolean up = d.getBoolean("UpOnline"), ctrl = d.getBoolean("UpController");
        line(g, 8, y, Tx.t("patch.uplink"), INK);
        line(g, 110, y, up ? Tx.t(ctrl ? "patch.nodes_ctrl" : "patch.nodes", d.getInt("UpNodes")) : Tx.t("patch.not_connected"), up ? OK : BAD);
        y += 12;
        g.fill(18, y, 20, y + 10, GREY);
        y += 12;
        var list = d.getList("Cabinets", Tag.TAG_COMPOUND);
        line(g, 8, y, Tx.t("patch.subnet"), INK);
        line(g, 110, y, Tx.t("patch.cabinets", list.size(), com.jambonbeurre78.automation.Config.maxPlc()), list.size() > com.jambonbeurre78.automation.Config.maxPlc() ? BAD : OK);
        y += 12;
        for (int i = 0; i < list.size(); i++) {
            CompoundTag c = list.getCompound(i);
            BlockPos p = BlockPos.of(c.getLong("Pos"));
            Hardware.Fault f = Hardware.Fault.values()[Math.max(0, Math.min(c.getInt("Fault"), Hardware.Fault.values().length - 1))];
            g.fill(18, y, 20, y + 12, GREY);
            g.fill(18, y + 5, 28, y + 7, GREY);
            line(g, 32, y + 2, Tx.t("patch.plc", i + 1, p.getX(), p.getY(), p.getZ()), INK);
            boolean run = c.getBoolean("Run");
            line(g, 130, y + 2, f != Hardware.Fault.NONE ? f.name() : run ? "RUN" : "STOP", f != Hardware.Fault.NONE ? BAD : run ? OK : GREY);
            y += 13;
            if (y > H - 60) break;
        }
        if (list.isEmpty()) line(g, 32, y + 2, Tx.t("patch.none"), GREY);
        y = Math.max(y + 8, 128);
        int[] n = d.getIntArray("Counts");
        if (n.length >= 7) {
            line(g, 8, y, Tx.t("patch.devices"), INK);
            y += 12;
            line(g, 14, y, Tx.t("patch.digital", n[0], n[1]), INK);
            y += 11;
            line(g, 14, y, Tx.t("patch.analog", n[2], n[3]), INK);
            y += 11;
            line(g, 14, y, Tx.t("patch.others", n[4], n[5], n[6]), INK);
        }
    }

    private void line(GuiGraphics g, int x, int y, String s, int col) {
        g.drawString(font, s, x, y, col, false);
    }
}
