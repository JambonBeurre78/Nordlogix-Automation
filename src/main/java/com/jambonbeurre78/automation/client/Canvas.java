package com.jambonbeurre78.automation.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Where a HMI screen is drawn: a GUI (the panel's own screen, the editor) or the panel's face in the world. Coordinates
 * are screen pixels, x to the right and y down, like a GUI.
 */
public interface Canvas {
    void fill(float x0, float y0, float x1, float y1, int argb);

    void text(Font f, String s, float x, float y, int argb, float scale);

    default void text(Font f, String s, float x, float y, int argb) {
        text(f, s, x, y, argb, 1);
    }

    /** Clips the next draws to a rectangle (until {@link #unclip}); the world canvas ignores it (screens are drawn whole). */
    default void clip(int x0, int y0, int x1, int y1) { }

    default void unclip() { }

    /** A GUI: plain GuiGraphics calls. */
    final class Gui implements Canvas {
        private final GuiGraphics g;

        public Gui(GuiGraphics g) {
            this.g = g;
        }

        @Override
        public void fill(float x0, float y0, float x1, float y1, int argb) {
            if (x0 == (int) x0 && y0 == (int) y0 && x1 == (int) x1 && y1 == (int) y1) {
                g.fill((int) x0, (int) y0, (int) x1, (int) y1, argb);
                return;
            }
            g.pose().pushPose();
            g.pose().translate(x0, y0, 0);
            g.pose().scale((x1 - x0) / 64f, (y1 - y0) / 64f, 1);
            g.fill(0, 0, 64, 64, argb);
            g.pose().popPose();
        }

        @Override
        public void text(Font f, String s, float x, float y, int argb, float scale) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(f, s, 0, 0, argb, false);
            g.pose().popPose();
        }

        @Override
        public void clip(int x0, int y0, int x1, int y1) {
            g.enableScissor(x0, y0, x1, y1);
        }

        @Override
        public void unclip() {
            g.disableScissor();
        }
    }

    /**
     * The face of a panel in the world. The pose maps screen pixels onto the face (x to the viewer's right, y down, z towards
     * the viewer). Every draw sits one depth step above the draws it overlaps, so nothing fights in depth, and everything is
     * full bright like a lit screen.
     */
    final class World implements Canvas {
        private static final int LIGHT = 0xF000F0;
        private final PoseStack pose;
        private final MultiBufferSource buf;
        private final float step;
        private final List<float[]> drawn = new ArrayList<>();

        /** step: depth between two layers, in pose units along z. */
        public World(PoseStack pose, MultiBufferSource buf, float step) {
            this.pose = pose;
            this.buf = buf;
            this.step = step;
        }

        private float layer(float x0, float y0, float x1, float y1) {
            int lvl = 0;
            for (float[] r : drawn)
                if (r[0] < x1 && x0 < r[2] && r[1] < y1 && y0 < r[3]) lvl = Math.max(lvl, (int) r[4] + 1);
            drawn.add(new float[]{x0, y0, x1, y1, lvl});
            return lvl * step;
        }

        @Override
        public void fill(float x0, float y0, float x1, float y1, int argb) {
            if (x1 <= x0 || y1 <= y0) return;
            float z = layer(x0, y0, x1, y1);
            Matrix4f m = pose.last().pose();
            VertexConsumer vc = buf.getBuffer(RenderType.textBackground());
            vc.addVertex(m, x0, y0, z).setColor(argb).setLight(LIGHT);
            vc.addVertex(m, x0, y1, z).setColor(argb).setLight(LIGHT);
            vc.addVertex(m, x1, y1, z).setColor(argb).setLight(LIGHT);
            vc.addVertex(m, x1, y0, z).setColor(argb).setLight(LIGHT);
        }

        @Override
        public void text(Font f, String s, float x, float y, int argb, float scale) {
            if (s.isEmpty()) return;
            float z = layer(x, y, x + f.width(s) * scale, y + 8 * scale);
            Matrix4f m = new Matrix4f(pose.last().pose()).translate(x, y, z).scale(scale, scale, 1);
            f.drawInBatch(s, 0, 0, argb, false, m, buf, Font.DisplayMode.POLYGON_OFFSET, 0, LIGHT);
        }
    }
}
