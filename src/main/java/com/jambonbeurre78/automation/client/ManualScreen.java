package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.manual.Manual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/** Nordlogix manual: chapter list on the left, the text (paged) and the example program of the chapter on the right. Sober grey style like the plan screen. */
public class ManualScreen extends Screen {
    private static final String K = "gui.mcautomation.manual.";
    private static final int W = 380, H = 220, LIST_W = 110, ROW = 12, VISIBLE = 15;
    private static final int PANEL = 0xFFC6CBD2, DARK = 0xFF373D45, LIGHT = 0xFFFFFFFF, INSET = 0xFF1E252E, TEXT = 0xFF303640, ACCENT = 0xFF2A5CAA, CODE = 0xFFB8E0B0, WHITE = 0xFFE6EAF0;

    private static int lastChapter;

    private int chapter = Math.min(lastChapter, Math.max(0, Manual.CHAPTERS.size() - 1));
    private int page;
    private int scroll;
    private boolean example;
    private int left, top;
    private List<FormattedCharSequence> lines = List.of();
    private Button prev, next, ex;

    private ManualScreen() {
        super(Component.translatable(K + "title"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new ManualScreen());
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        int tx = left + LIST_W + 16, tw = W - LIST_W - 24;
        prev = addRenderableWidget(Button.builder(Component.literal("<"), b -> { if (page > 0) page--; }).bounds(tx, top + H - 24, 20, 16).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), b -> page++).bounds(tx + 24, top + H - 24, 20, 16).build());
        ex = addRenderableWidget(Button.builder(Component.translatable(K + "example"), b -> { example = !example; page = 0; layout(); })
                .bounds(tx + tw - 80, top + H - 24, 80, 16).build());
        layout();
    }

    private int bodyLines() { return (H - 52) / 10; }

    /** Wraps the text of the chapter (or its example, unwrapped) into display lines. */
    private void layout() {
        var c = Manual.CHAPTERS.get(chapter);
        int tw = W - LIST_W - 32;
        List<FormattedCharSequence> out = new ArrayList<>();
        if (example && c.example()) {
            String st = Manual.example(c.id());
            if (st != null) for (String l : st.split("\n")) out.addAll(font.split(FormattedText.of(l.isEmpty() ? " " : l), 2000));
        } else {
            for (String p : Component.translatable(c.bodyKey()).getString().split("\n")) out.addAll(font.split(FormattedText.of(p), tw));
        }
        lines = out;
        page = Math.min(page, Math.max(0, (lines.size() - 1) / bodyLines()));
    }

    private int pages() { return Math.max(1, (lines.size() + bodyLines() - 1) / bodyLines()); }

    private void select(int i) {
        chapter = i;
        lastChapter = i;
        page = 0;
        if (!Manual.CHAPTERS.get(i).example()) example = false;
        layout();
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, DARK);
        g.fill(x, y, x + w - 1, y + h - 1, LIGHT);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
    }

    private static void inset(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, LIGHT);
        g.fill(x, y, x + w - 1, y + h - 1, DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, INSET);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        panel(g, left, top, W, H);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        var c = Manual.CHAPTERS.get(chapter);
        g.drawString(font, title, left + 8, top + 7, TEXT, false);
        inset(g, left + 8, top + 20, LIST_W, VISIBLE * ROW + 4);
        int n = Manual.CHAPTERS.size();
        scroll = Math.max(0, Math.min(Math.max(0, n - VISIBLE), scroll));
        for (int i = scroll; i < Math.min(n, scroll + VISIBLE); i++) {
            int y = top + 22 + (i - scroll) * ROW;
            boolean sel = i == chapter, hov = mx >= left + 9 && mx < left + 7 + LIST_W && my >= y && my < y + ROW;
            if (sel) g.fill(left + 9, y, left + 7 + LIST_W, y + ROW, ACCENT);
            else if (hov) g.fill(left + 9, y, left + 7 + LIST_W, y + ROW, 0xFF39424E);
            String t = Component.translatable(Manual.CHAPTERS.get(i).titleKey()).getString();
            if (font.width(t) > LIST_W - 8) t = font.plainSubstrByWidth(t, LIST_W - 8 - font.width("..")) + "..";
            g.drawString(font, t, left + 12, y + 2, WHITE, false);
        }
        int tx = left + LIST_W + 16, tw = W - LIST_W - 24;
        g.drawString(font, Component.translatable(c.titleKey()), tx, top + 7, TEXT, false);
        inset(g, tx - 4, top + 20, tw + 4, H - 48);
        int per = bodyLines(), from = page * per;
        for (int i = from; i < Math.min(lines.size(), from + per); i++)
            g.drawString(font, lines.get(i), tx, top + 25 + (i - from) * 10, example && c.example() ? CODE : WHITE, false);
        prev.active = page > 0;
        next.active = page + 1 < pages();
        ex.visible = c.example();
        g.drawString(font, Component.translatable(K + "page", page + 1, pages()), tx + 50, top + H - 20, TEXT, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (mx >= left + 9 && mx < left + 7 + LIST_W && my >= top + 22) {
            int i = scroll + (int) ((my - top - 22) / ROW);
            if (i >= scroll && i < Math.min(Manual.CHAPTERS.size(), scroll + VISIBLE)) { select(i); return true; }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx < left + LIST_W + 12) scroll -= (int) Math.signum(dy);
        else if (dy < 0 && page + 1 < pages()) page++;
        else if (dy > 0 && page > 0) page--;
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
