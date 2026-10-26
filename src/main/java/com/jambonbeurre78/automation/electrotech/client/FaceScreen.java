package com.jambonbeurre78.automation.electrotech.client;

import com.jambonbeurre78.automation.electrotech.CabinetBlockEntity;
import com.jambonbeurre78.automation.electrotech.Face;
import com.jambonbeurre78.automation.electrotech.FaceMenu;
import com.jambonbeurre78.automation.electrotech.FaceMode;
import com.jambonbeurre78.automation.electrotech.FacePayload;
import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.ComponentType;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * Face configuration of a cabinet, like Mekanism's side configuration: one row per outer face (colour = what it is wired to),
 * a button for the mode, one for the target device and one for the terminal. Left click goes forward, right click back.
 */
public class FaceScreen extends AbstractContainerScreen<FaceMenu> {
    private int sig = -1;

    public FaceScreen(FaceMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 320;
        imageHeight = 208;
        inventoryLabelY = 10000;
        titleLabelY = 6;
    }

    private CabinetBlockEntity be() {
        return minecraft.level.getBlockEntity(menu.pos) instanceof CabinetBlockEntity c ? c : null;
    }

    private int signature(CabinetBlockEntity be) {
        int h = be.comps.size();
        for (int i = 0; i < 6; i++) h = h * 31 + be.faceMode[i].ordinal() * 7 + be.faceComp[i] * 13 + be.faceTerm[i];
        return h;
    }

    /** The devices a face of that mode can target (0 = any, first). */
    private static List<Integer> targets(CabinetBlockEntity be, FaceMode m) {
        List<Integer> out = new ArrayList<>();
        if (m == FaceMode.FE_OUT || m == FaceMode.CONTROL) out.add(0);
        for (Comp c : be.comps) {
            ComponentType.Kind k = c.type.kind;
            boolean ok = switch (m) {
                case FE_OUT -> k == ComponentType.Kind.MOTOR || k == ComponentType.Kind.MOTOR6;
                case CONTROL -> k == ComponentType.Kind.CORES;
                case RS_IN, RS_OUT -> true;
                default -> false;
            };
            if (ok) out.add(c.id);
        }
        return out;
    }

    private static Component compName(CabinetBlockEntity be, int id) {
        Comp c = be.comp(id);
        return c == null ? Component.translatable("electrotech.screen.any") : Component.translatable("electrotech.component." + c.type.id).append(" #" + c.id);
    }

    private void send(CabinetBlockEntity be, int face, FaceMode m, int comp, int term) {
        PacketDistributor.sendToServer(new FacePayload(be.getBlockPos(), face, m.ordinal(), comp, term));
    }

    @Override
    protected void init() {
        super.init();
        CabinetBlockEntity be = be();
        if (be == null) return;
        sig = signature(be);
        for (Face f : Face.values()) {
            int i = f.ordinal(), y = topPos + 24 + i * 24;
            FaceMode m = be.mode(f);
            addRenderableWidget(new Button(leftPos + 96, y, 88, 20, Component.translatable("electrotech.mode." + m.name().toLowerCase()), b -> {}, s -> Component.empty()) {
                @Override
                public void onPress() {
                }

                @Override
                public boolean mouseClicked(double x, double yy, int button) {
                    if (!clicked(x, yy) || button > 1) return false;
                    FaceMode next = m.next(button == 0 ? 1 : -1);
                    List<Integer> t = targets(be, next);
                    int comp = next.needsTerminal() && !t.isEmpty() ? t.get(0) : 0;
                    send(be, i, next, next == FaceMode.FE_OUT || next == FaceMode.CONTROL ? 0 : comp, 0);
                    playDownSound(minecraft.getSoundManager());
                    return true;
                }
            });
            if (m == FaceMode.FE_OUT || m == FaceMode.CONTROL || m.needsTerminal()) {
                int cur = be.faceComp[i];
                addRenderableWidget(new Button(leftPos + 188, y, 76, 20, compName(be, cur), b -> {}, s -> Component.empty()) {
                    @Override
                    public boolean mouseClicked(double x, double yy, int button) {
                        if (!clicked(x, yy) || button > 1) return false;
                        List<Integer> t = targets(be, m);
                        if (t.isEmpty()) return true;
                        int at = Math.max(0, t.indexOf(cur));
                        send(be, i, m, t.get(Math.floorMod(at + (button == 0 ? 1 : -1), t.size())), 0);
                        playDownSound(minecraft.getSoundManager());
                        return true;
                    }
                });
            }
            Comp tc = be.comp(be.faceComp[i]);
            if (m.needsTerminal() && tc != null) {
                int cur = be.faceTerm[i];
                addRenderableWidget(new Button(leftPos + 268, y, 46, 20, Component.literal(tc.terminalName(Math.min(cur, tc.type.terms.length - 1))), b -> {}, s -> Component.empty()) {
                    @Override
                    public boolean mouseClicked(double x, double yy, int button) {
                        if (!clicked(x, yy) || button > 1) return false;
                        send(be, i, m, tc.id, Math.floorMod(cur + (button == 0 ? 1 : -1), tc.type.terms.length));
                        playDownSound(minecraft.getSoundManager());
                        return true;
                    }
                });
            }
        }
        addRenderableWidget(Button.builder(Component.translatable("electrotech.screen.reset"), b -> PacketDistributor.sendToServer(new FacePayload(be.getBlockPos(), -1, 0, 0, 0)))
                .bounds(leftPos + 8, topPos + imageHeight - 26, 120, 20).build());
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, title, 8, 8, 0xFFFFFF, false);
    }

    @Override
    protected void containerTick() {
        CabinetBlockEntity be = be();
        if (be != null && signature(be) != sig) rebuildWidgets();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xE0202428);
        g.renderOutline(leftPos, topPos, imageWidth, imageHeight, 0xFF8090A0);
        CabinetBlockEntity be = be();
        if (be == null) return;
        for (Face f : Face.values()) {
            int y = topPos + 24 + f.ordinal() * 24;
            g.fill(leftPos + 8, y, leftPos + 14, y + 20, 0xFF000000 | be.mode(f).color);
            g.drawString(font, Component.translatable("electrotech.face." + f.name().toLowerCase()), leftPos + 18, y + 6, 0xFFFFFF, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }
}
