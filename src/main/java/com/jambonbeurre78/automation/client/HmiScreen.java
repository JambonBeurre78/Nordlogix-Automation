package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.hmi.HmiConfig;
import com.jambonbeurre78.automation.hmi.HmiConfigPayload;
import com.jambonbeurre78.automation.hmi.HmiLayout;
import com.jambonbeurre78.automation.hmi.HmiMenu;
import com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity;
import com.jambonbeurre78.automation.hmi.HmiPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The HMI panel full screen: what its face shows (the screens made in the editor, or the automatic plant overview), with
 * touch, and the "Edit screens" tab: the HMI editor right at the panel.
 */
public class HmiScreen extends AbstractContainerScreen<HmiMenu> {
    private final ProcessView view = new ProcessView();
    private final HmiEditor editor;
    private boolean editing, loaded;
    /** The set point being typed (index of its element, -1 none) and its text: click the middle of a set point, type, Enter. */
    private int typeEl = -1;
    private final StringBuilder typed = new StringBuilder();
    private float rx, ry, rs;

    public HmiScreen(HmiMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        editor = new HmiEditor(cfg -> PacketDistributor.sendToServer(new HmiConfigPayload(menu.pos, HmiConfigPayload.CONFIG, 0, 0, cfg)));
    }

    @Override
    protected void init() {
        imageWidth = Math.min(width - 20, editing ? 520 : 420);
        imageHeight = Math.min(height - 30, editing ? 300 : 250);
        super.init();
        topPos += 6;
    }

    private HmiPanelBlockEntity be() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(menu.pos) instanceof HmiPanelBlockEntity b ? b : null;
    }

    private CompoundTag data() {
        HmiPanelBlockEntity b = be();
        return b != null ? b.data : new CompoundTag();
    }

    private boolean custom() {
        HmiPanelBlockEntity b = be();
        return b != null && !HmiConfig.elements(b.config(), b.screen()).isEmpty();
    }

    private String tab() {
        return editing ? Tx.t("hmi.back") : Tx.t("hmi.edit");
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
        g.fill(leftPos - 3, topPos - 3, leftPos + imageWidth + 3, topPos + imageHeight + 3, 0xFF101317);
        HmiPanelBlockEntity b = be();
        int tw = font.width(tab()) + 10;
        g.fill(leftPos + imageWidth - tw + 3, topPos - 15, leftPos + imageWidth + 3, topPos - 3, editing ? 0xFF2F6FD6 : 0xFF2B4A5E);
        g.drawString(font, tab(), leftPos + imageWidth - tw + 8, topPos - 13, 0xFFFFFFFF, false);
        if (b == null) return;
        HmiLayout lay = HmiLayout.of(b.getLevel(), b.getBlockPos());
        if (editing) {
            if (!loaded) {
                editor.load(b.config(), lay.cols(), lay.rows());
                loaded = true;
            }
            editor.setData(b.data);
            editor.draw(g, font, leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, mx, my);
            return;
        }
        if (!custom()) {
            view.draw(new Canvas.Gui(g), font, data(), leftPos, topPos, imageWidth, imageHeight, false);
            return;
        }
        int w = lay.width(), h = lay.height();
        rs = Math.min(imageWidth / (float) w, imageHeight / (float) h);
        rx = leftPos + (imageWidth - w * rs) / 2;
        ry = topPos + (imageHeight - h * rs) / 2;
        g.pose().pushPose();
        g.pose().translate(rx, ry, 0);
        g.pose().scale(rs, rs, 1);
        HmiDraw.screen(new Canvas.Gui(g), font, b.config(), b.screen(), w, h, b.vals, b.fmts, b.clientTrends, b.data, b.name());
        var es = HmiConfig.elements(b.config(), b.screen());
        if (typeEl >= 0 && typeEl < es.size()) {
            CompoundTag e = es.getCompound(typeEl);
            int x = e.getInt("X"), y = e.getInt("Y"), ew = e.getInt("W"), eh = e.getInt("H");
            g.fill(x, y, x + ew, y + eh, 0xFFFFFFFF);
            g.renderOutline(x, y, ew, eh, 0xFF3A7BC8);
            String t = typed + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : "");
            float sc = Math.min(1f, (eh - 2) / 9f);
            g.pose().pushPose();
            g.pose().translate(x + 2, y + eh / 2f - 4 * sc, 0);
            g.pose().scale(sc, sc, 1);
            g.drawString(font, t, 0, 0, 0xFF1E2A35, false);
            g.pose().popPose();
        }
        g.pose().popPose();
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
        int tw = font.width(tab()) + 10;
        if (x >= leftPos + imageWidth - tw + 3 && x < leftPos + imageWidth + 3 && y >= topPos - 15 && y < topPos - 3) {
            editing = !editing;
            loaded = false;
            init(minecraft, width, height);
            return true;
        }
        if (editing) return editor.mouseClicked(x, y, button) || super.mouseClicked(x, y, button);
        if (custom()) {
            float u = (float) ((x - rx) / rs), v = (float) ((y - ry) / rs);
            typeEl = -1;
            HmiPanelBlockEntity pb = be();
            var es = pb == null ? new net.minecraft.nbt.ListTag() : HmiConfig.elements(pb.config(), pb.screen());
            for (int i = es.size() - 1; i >= 0; i--) {
                CompoundTag e = es.getCompound(i);
                int ex = e.getInt("X"), ey = e.getInt("Y"), ew = e.getInt("W"), eh = e.getInt("H");
                if (u < ex || v < ey || u >= ex + ew || v >= ey + eh) continue;
                if (e.getInt("T") == HmiConfig.SETPOINT && u >= ex + ew / 3f && u < ex + 2 * ew / 3f) {
                    // the middle of a set point: keyboard entry (T#2s, 2s, 1500ms for a Time tag), Enter writes it
                    typeEl = i;
                    typed.setLength(0);
                    return true;
                }
                break;
            }
            PacketDistributor.sendToServer(new HmiConfigPayload(menu.pos, HmiConfigPayload.TOUCH, Math.round(u), Math.round(v), new CompoundTag()));
            return true;
        }
        for (ProcessView.Button b : view.buttons)
            if (b.hit(x, y)) {
                if (b.op() < 0) view.plcSel = b.plc();
                else PacketDistributor.sendToServer(new HmiPayload(menu.pos, b.plc(), b.op(), !b.on()));
                return true;
            }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (editing && editor.mouseDragged(x, y)) return true;
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (editing && editor.mouseReleased()) return true;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (typeEl >= 0) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                CompoundTag v = new CompoundTag();
                v.putString("V", typed.toString());
                if (typed.length() > 0) PacketDistributor.sendToServer(new HmiConfigPayload(menu.pos, HmiConfigPayload.VALUE, typeEl, 0, v));
                typeEl = -1;
            } else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) typeEl = -1;
            else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE && typed.length() > 0) typed.setLength(typed.length() - 1);
            return true;
        }
        if (editing) {
            boolean typing = editor.typing();
            if (key != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE || typing) {
                if (editor.keyPressed(key) || typing) return true;
            } else if (editor.keyPressed(key)) return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (typeEl >= 0) {
            if (c >= 32 && c != 127 && typed.length() < 24) typed.append(c);
            return true;
        }
        if (editing && editor.charTyped(c)) return true;
        return super.charTyped(c, mods);
    }
}
