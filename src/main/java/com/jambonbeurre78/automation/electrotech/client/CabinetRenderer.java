package com.jambonbeurre78.automation.electrotech.client;

import com.jambonbeurre78.automation.electrotech.CabinetBlockEntity;
import com.jambonbeurre78.automation.electrotech.CabinetKind;
import com.jambonbeurre78.automation.electrotech.Geometry;
import com.jambonbeurre78.automation.electrotech.WiringToolItem;
import com.jambonbeurre78.automation.electrotech.core.Comp;
import com.jambonbeurre78.automation.electrotech.core.Wire;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Draws what is on the plate of a cabinet: the devices (models of the module), the wires between terminals (lines), and while
 * the wiring tool is in hand the labels of the terminals. With the door closed only the operators on the door show (and the
 * whole plate through a window door).
 */
public class CabinetRenderer implements BlockEntityRenderer<CabinetBlockEntity> {
    private static final int[][] WIRE = {{36, 84, 210}, {208, 38, 34}, {40, 40, 44}, {240, 200, 30}};
    private final Font font;

    public CabinetRenderer(BlockEntityRendererProvider.Context ctx) {
        font = ctx.getFont();
    }

    @Override
    public AABB getRenderBoundingBox(CabinetBlockEntity be) {
        CabinetKind k = be.kind();
        return new AABB(be.getBlockPos()).inflate(k.bw + 1, k.bh + 1, k.bw + 1);
    }

    @Override
    public boolean shouldRenderOffScreen(CabinetBlockEntity be) {
        return true;
    }

    @Override
    public void render(CabinetBlockEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        CabinetKind k = be.kind();
        Direction f = be.facing();
        boolean open = be.isOpen(), all = open || k.window;
        BlockPos o = be.getBlockPos();
        float theta = (float) Math.atan2(f.getStepX(), f.getStepZ());
        var mgr = Minecraft.getInstance().getModelManager();
        var renderer = Minecraft.getInstance().getBlockRenderer().getModelRenderer();
        VertexConsumer solid = buffers.getBuffer(RenderType.solid());
        for (Comp c : be.comps) {
            if (!all && !c.type.panel) continue;
            double depth = all ? k.plateDepth() : 4.5;
            Vec3 p = Geometry.point(o, f, k, k.cellU(c.cx), k.levelV(c.level), depth).subtract(o.getX(), o.getY(), o.getZ());
            pose.pushPose();
            pose.translate(p.x, p.y, p.z);
            pose.mulPose(Axis.YP.rotation(theta));
            var model = mgr.getModel(ElectrotechClient.model(c.type, c.variant()));
            renderer.renderModel(pose.last(), solid, null, model, 1f, 1f, 1f, light, overlay, ModelData.EMPTY, RenderType.solid());
            pose.popPose();
        }
        if (holdsFaceTool()) overlay(be, pose, buffers.getBuffer(RenderType.lines()));
        if (!all) return;
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (Wire w : be.wires) if (w.hostA() == be.id()) drawWire(be, w, pose, lines);
        if (holdsTool() && be.getBlockPos().distToCenterSqr(Minecraft.getInstance().player.position()) < 36) labels(be, pose, buffers, light, theta);
        if (!be.highlight.isEmpty()) marks(be, pose, lines);
    }

    /** The configurator or the wiring tool in a hand: the faces show what they are mapped to. */
    private static boolean holdsFaceTool() {
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        for (var st : new net.minecraft.world.item.ItemStack[]{p.getMainHandItem(), p.getOffhandItem()})
            if (st.getItem() instanceof com.jambonbeurre78.automation.electrotech.ConfiguratorItem || st.getItem() instanceof WiringToolItem) return true;
        return false;
    }

    /** Coloured frames on the outer faces (like Mekanism's configurator overlay): the colour is what the face is wired to. */
    private void overlay(CabinetBlockEntity be, PoseStack pose, VertexConsumer lines) {
        BlockPos o = be.getBlockPos();
        for (var f : com.jambonbeurre78.automation.electrotech.Face.values()) {
            var m = be.mode(f);
            int[] col = {(m.color >> 16) & 255, (m.color >> 8) & 255, m.color & 255};
            for (Object[] c : be.contacts(f)) {
                BlockPos part = (BlockPos) c[0];
                Direction g = (Direction) c[2];
                Vec3 ctr = new Vec3(part.getX() - o.getX() + .5 + g.getStepX() * .505, part.getY() - o.getY() + .5 + g.getStepY() * .505, part.getZ() - o.getZ() + .5 + g.getStepZ() * .505);
                Vec3 a = g.getAxis() == Direction.Axis.Y ? new Vec3(.42, 0, 0) : new Vec3(0, .42, 0);
                Vec3 b = g.getAxis() == Direction.Axis.Y ? new Vec3(0, 0, .42) : new Vec3(g.getStepZ() * .42, 0, -g.getStepX() * .42);
                Vec3 p1 = ctr.add(a).add(b), p2 = ctr.add(a).subtract(b), p3 = ctr.subtract(a).subtract(b), p4 = ctr.subtract(a).add(b);
                line(pose, lines, p1, p2, col);
                line(pose, lines, p2, p3, col);
                line(pose, lines, p3, p4, col);
                line(pose, lines, p4, p1, col);
                if (m != com.jambonbeurre78.automation.electrotech.FaceMode.NONE) {
                    line(pose, lines, p1, p3, col);
                    line(pose, lines, p2, p4, col);
                }
            }
        }
    }

    private static boolean holdsTool() {
        var p = Minecraft.getInstance().player;
        return p != null && (p.getMainHandItem().getItem() instanceof WiringToolItem || p.getOffhandItem().getItem() instanceof WiringToolItem);
    }

    private static Vec3 terminal(CabinetBlockEntity be, Comp c, int t) {
        Vec3 p = Geometry.terminal(be.getBlockPos(), be.facing(), be.kind(), c, t);
        return p.subtract(be.getBlockPos().getX(), be.getBlockPos().getY(), be.getBlockPos().getZ());
    }

    private void drawWire(CabinetBlockEntity be, Wire w, PoseStack pose, VertexConsumer lines) {
        var level = be.getLevel();
        BlockPos other = BlockPos.of(w.hostB());
        CabinetBlockEntity ob = other.equals(be.getBlockPos()) ? be : level.getBlockEntity(other) instanceof CabinetBlockEntity c ? c : null;
        Comp ca = be.comp(w.compA()), cb = ob == null ? null : ob.comp(w.compB());
        if (ca == null || cb == null) return;
        Vec3 a = terminal(be, ca, w.termA());
        Vec3 b = terminal(ob, cb, w.termB()).add(other.getX() - be.getBlockPos().getX(), other.getY() - be.getBlockPos().getY(), other.getZ() - be.getBlockPos().getZ());
        Direction f = be.facing();
        Vec3 out = new Vec3(f.getStepX(), 0, f.getStepZ());
        double dist = a.distanceTo(b);
        boolean lit = be.highlight.contains((long) w.compA() << 8 | w.termA()) && ob.highlight.contains((long) w.compB() << 8 | w.termB());
        int[] col = lit ? new int[]{255, 255, 120} : WIRE[Math.floorMod(w.color(), 4)];
        Vec3 prev = a;
        int n = 14;
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n, s = Math.sin(Math.PI * t);
            Vec3 p = a.lerp(b, t).add(out.scale((0.03 + 0.05 * Math.min(1, dist)) * s + 0.02)).add(0, -0.08 * Math.min(dist, 3) * s * (dist > 1.2 ? 1 : 0), 0);
            int[] c = w.color() == Wire.EARTH && !lit ? ((i / 2) % 2 == 0 ? new int[]{240, 200, 30} : new int[]{50, 170, 60}) : col;
            line(pose, lines, prev, p, c);
            prev = p;
        }
    }

    private void line(PoseStack pose, VertexConsumer vc, Vec3 a, Vec3 b, int[] c) {
        Vec3 d = b.subtract(a);
        double len = Math.max(1e-6, d.length());
        float nx = (float) (d.x / len), ny = (float) (d.y / len), nz = (float) (d.z / len);
        vc.addVertex(pose.last(), (float) a.x, (float) a.y, (float) a.z).setColor(c[0], c[1], c[2], 255).setNormal(pose.last(), nx, ny, nz);
        vc.addVertex(pose.last(), (float) b.x, (float) b.y, (float) b.z).setColor(c[0], c[1], c[2], 255).setNormal(pose.last(), nx, ny, nz);
    }

    /** A small cross on every terminal of the circuit the tester lit. */
    private void marks(CabinetBlockEntity be, PoseStack pose, VertexConsumer lines) {
        Direction f = be.facing(), r = Geometry.right(f);
        double s = 0.045;
        for (long key : be.highlight) {
            Comp c = be.comp((int) (key >> 8));
            if (c == null || (int) (key & 255) >= c.type.terms.length) continue;
            Vec3 p = terminal(be, c, (int) (key & 255)).add(f.getStepX() * 0.02, 0, f.getStepZ() * 0.02);
            Vec3 h = new Vec3(r.getStepX() * s, 0, r.getStepZ() * s), v = new Vec3(0, s, 0);
            int[] col = {255, 255, 120};
            line(pose, lines, p.subtract(h).subtract(v), p.add(h).add(v), col);
            line(pose, lines, p.subtract(h).add(v), p.add(h).subtract(v), col);
        }
    }

    /** Terminal names, tiny, above each terminal. */
    private void labels(CabinetBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light, float theta) {
        CabinetKind k = be.kind();
        for (Comp c : be.comps)
            for (int i = 0; i < c.type.terms.length; i++) {
                Vec3 p = terminal(be, c, i);
                pose.pushPose();
                pose.translate(p.x, p.y + 0.045, p.z);
                pose.mulPose(Axis.YP.rotation(theta));
                pose.translate(0, 0, 0.03);
                float s = 0.0095f;
                pose.scale(s, -s, s);
                String name = c.terminalName(i);
                font.drawInBatch(name, -font.width(name) / 2f, -8, 0xFFFFFF, false, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0x80000000, light);
                pose.popPose();
            }
    }
}
