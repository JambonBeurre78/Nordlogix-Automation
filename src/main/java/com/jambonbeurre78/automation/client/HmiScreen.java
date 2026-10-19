package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.hmi.HmiMenu;
import com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity;
import com.jambonbeurre78.automation.hmi.HmiPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/** The HMI panel's touch screen: the plant synoptic, the PLC tags (lamps, values, push buttons) and the alarm banner. */
public class HmiScreen extends AbstractContainerScreen<HmiMenu> {
    private final ProcessView view = new ProcessView();

    public HmiScreen(HmiMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
    }

    @Override
    protected void init() {
        imageWidth = Math.min(width - 20, 420);
        imageHeight = Math.min(height - 20, 250);
        super.init();
    }

    private CompoundTag data() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(menu.pos) instanceof HmiPanelBlockEntity be ? be.data : new CompoundTag();
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.fill(leftPos - 3, topPos - 3, leftPos + imageWidth + 3, topPos + imageHeight + 3, 0xFF101317);
        view.draw(g, font, data(), leftPos, topPos, imageWidth, imageHeight, false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) { }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        view.unitScroll -= (int) Math.signum(sy);
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        for (ProcessView.Button b : view.buttons)
            if (b.hit(x, y)) {
                if (b.op() < 0) view.plcSel = b.plc();
                else PacketDistributor.sendToServer(new HmiPayload(menu.pos, b.plc(), b.op(), !b.on()));
                return true;
            }
        return super.mouseClicked(x, y, button);
    }
}
