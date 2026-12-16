package com.jambonbeurre78.automation.client;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.ModuleKind;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.robot.RobotConfig;
import com.jambonbeurre78.automation.robot.RobotProgram;
import com.jambonbeurre78.automation.robot.RobotSequence;
import com.jambonbeurre78.automation.station.LaptopBlockEntity;
import com.jambonbeurre78.automation.station.LaptopMenu;
import com.jambonbeurre78.automation.station.LaptopPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/**
 * NX Studio, the engineering tool of the Nordlogix laptop, laid out like the real thing: title bar (orange when online),
 * toolbar (compile, download, upload, go online, monitoring, RUN / STOP), project tree with the accessible devices,
 * the editor (program block in LAD or FBD, tag table, device configuration, online diagnostics), the instruction
 * palette and the inspector (properties, info). Drawn in immediate mode: every frame records its clickable areas.
 */
public class LaptopScreen extends AbstractContainerScreen<LaptopMenu> {
    /** Logical size of the tool: it takes the whole screen (at least 480 x 262, the layout stretches with it). */
    private int W = 480, H = 262;
    // panels
    private static final int TREE_X0 = 2, PANE_Y0 = 29, NET_Y0 = 52;
    private int TREE_X1 = 118, PANE_Y1 = 206, EX0 = 120, EX1 = 372, PAL_X0 = 374, PAL_X1 = 478, INSP_Y0 = 208, INSP_Y1 = 250;
    // colours
    private static final int BG = 0xFFD5DBE2, TITLE = 0xFF2B4A5E, TITLE_ON = 0xFFE07B00, BAR = 0xFFEEF1F4, WHITE = 0xFFFFFFFF,
            EDGE = 0xFF97A3AF, HEAD = 0xFFDCE3EA, TEXT = 0xFF1E2A35, GREY = 0xFF7D8892, SEL = 0xFFC3DDF5, INK = 0xFF1E1E1E,
            TRUE_C = 0xFF12B03A, FALSE_C = 0xFF2F6FD6, NET_HEAD = 0xFFE4E9EE, ORANGE = 0xFFE07B00, RED = 0xFFC62828;
    private static final int V_DEVICE = 0, V_DIAG = 1, V_MAIN = 2, V_TAGS = 3, V_FILES = 4, V_VALUES = 5, V_CC = 6, V_SCADA = 7, V_HMI = 8, V_DRIVES = 9, V_ROBOTS = 10, V_SENSORS = 11, V_SERVOS = 12, V_NET = 13, V_NETOV = 14;
    // palette tools
    private static final int T_NONE = 0, T_NO = 1, T_NC = 2, T_COIL = 3, T_SET = 4, T_RESET = 5, T_TON = 6, T_TOF = 7, T_CTU = 8,
            T_CRES = 9, T_AND = 10, T_OR = 11, T_XOR = 12, T_POS = 13, T_NEG = 14, T_TP = 15, T_CTD = 16, T_BOX = 17;
    private static final String[] TOOL_TEXT = {"", "-| |-", "-|/|-", "-( )-", "-(S)-", "-(R)-", "TON", "TOF", "CTU", "RES", "&", ">=1", "X",
            "-|P|-", "-|N|-", "TP", "CTD", "BOX"};
    private static final int[] CONTACT_AREAS = {Operand.I, Operand.Q, Operand.M, Operand.T, Operand.C, Operand.D, Operand.S, Operand.X};
    private static final int[] NUM_AREAS = {Operand.MW, Operand.IW, Operand.QW};
    private static final int[] DST_AREAS = {Operand.MW, Operand.QW};
    private static final int[] BIT_AREAS = {Operand.I, Operand.Q, Operand.M, Operand.T, Operand.C, Operand.D, Operand.S, Operand.X};
    private static final int[] COIL_AREAS = {Operand.Q, Operand.M, Operand.D, Operand.S};

    private float s = 1;
    private int ox, oy, mxl, myl;
    private int view = V_MAIN, tool = T_NONE;
    private boolean online, monitor;
    /** Selection: network and cell (0..11 contacts, 12 output), or a tag (selTag >= 0). */
    private int selNet = -1, selCell = -1, selTag = -1;
    private int scroll, tagScroll, devScroll, valScroll, ccScroll, methScroll;
    // programs saved on this computer (not in the world): <game dir>/mcautomation/programs/*.json
    private String saveName = "", saveMsg = "";
    private boolean saveErr;
    private int fileScroll, selFile = -1;
    private List<String> programs = List.of();
    // text editing
    private static final int E_TITLE = 1, E_TAG = 2, E_COMMENT = 3, E_SAVENAME = 4, E_PLCNAME = 5, E_PRESET = 6, E_BOX = 7, E_DRIVE = 8, E_ROBOT = 9, E_SENSOR = 10;
    private int editKind, editIndex;
    private final StringBuilder edit = new StringBuilder();
    // per frame
    private final List<Hit> hits = new ArrayList<>();
    @Nullable
    private Plc live;
    private CompoundTag liveSrc;
    private boolean equal;

    private record Hit(int x0, int y0, int x1, int y1, @Nullable IntConsumer click, @Nullable IntConsumer wheel, @Nullable List<Component> tip) {
        boolean in(int x, int y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    public LaptopScreen(LaptopMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = W;
        imageHeight = H;
    }

    @Override
    protected void init() {
        super.init();
        float availW = width - 4, availH = height - 4;
        float minW = 480f + Math.max(0, Plc.COLS - 6) * 30f;
        s = Math.min(1f, Math.min(availW / minW, availH / 262f));
        W = Math.max(Math.round(minW), Math.round(availW / s));
        H = Math.max(262, Math.round(availH / s));
        imageWidth = W;
        imageHeight = H;
        ox = Math.round((width - W * s) / 2);
        oy = Math.round((height - H * s) / 2);
        // panels: tree | editor | palette, properties and info under the editor, status bar at the bottom
        TREE_X1 = W >= 560 ? 150 : 118;
        EX0 = TREE_X1 + 2;
        PAL_X1 = W - 2;
        PAL_X0 = W - (W >= 640 ? 126 : 106);
        EX1 = PAL_X0 - 2;
        INSP_Y1 = H - 12;
        INSP_Y0 = INSP_Y1 - (H >= 330 ? 56 : 42);
        PANE_Y1 = INSP_Y0 - 2;
    }

    // ---- data
    @Nullable
    private LaptopBlockEntity be() {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockEntity(menu.pos) instanceof LaptopBlockEntity b ? b : null;
    }

    private void send(int action, int a, int b, int c, String text) {
        PacketDistributor.sendToServer(new LaptopPayload(menu.pos, action, a, b, c, text));
    }

    private void send(int action, int a, int b, int c) {
        send(action, a, b, c, "");
    }

    private List<BlockPos> stations(LaptopBlockEntity b) {
        List<BlockPos> out = new ArrayList<>();
        for (long l : b.online.getLongArray("Stations")) out.add(BlockPos.of(l));
        return out;
    }

    private boolean hasDevice(LaptopBlockEntity b) {
        return b.online.contains("Prog");
    }

    private void refreshLive(LaptopBlockEntity b) {
        if (b.online != liveSrc) {
            liveSrc = b.online;
            if (hasDevice(b)) {
                Plc p = new Plc();
                p.loadProgram(b.online.getCompound("Prog"));
                p.loadState(b.online.getCompound("State"));
                live = p;
            } else live = null;
        }
        if (live != null) live.select(b.project.active);   // the block shown is the one monitored
        if (live != null) equal = live.codeTag().equals(b.project.codeTag());   // same normalisation on both sides (titles of every block)
        else equal = false;
        if (live == null) online = monitor = false;
    }

    private String plcName(LaptopBlockEntity b) {
        return stationName(b, Math.min(b.target(), Math.max(0, stations(b).size() - 1)));
    }

    private static String stationName(LaptopBlockEntity b, int i) {
        var names = b.online.getList("Names", net.minecraft.nbt.Tag.TAG_STRING);
        return i >= 0 && i < names.size() ? names.getString(i) : "PLC_" + (i + 1);
    }

    // ---- drawing helpers (local coordinates)
    private void fill(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y1, c);
    }

    private void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int c) {
        g.fill(x0, y0, x1, y0 + 1, c);
        g.fill(x0, y1 - 1, x1, y1, c);
        g.fill(x0, y0, x0 + 1, y1, c);
        g.fill(x1 - 1, y0, x1, y1, c);
    }

    private void text(GuiGraphics g, String t, int x, int y, int c) {
        g.drawString(font, t, x, y, c, false);
    }

    private void text(GuiGraphics g, Component t, int x, int y, int c) {
        g.drawString(font, t, x, y, c, false);
    }

    /** Small text (3/4 size), left aligned or centred. */
    private void small(GuiGraphics g, String t, float x, float y, int c, boolean centre) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(font, t, centre ? -font.width(t) / 2 : 0, 0, c, false);
        g.pose().popPose();
    }

    /** A centred operand label: 3/4 size, smaller (down to 1/2) for a long tag name, cut only beyond that. */
    private void label(GuiGraphics g, String t, float cx, float y, int w, int c) {
        float k = Math.max(0.5f, Math.min(0.75f, w / (float) Math.max(1, font.width(t))));
        while (t.length() > 1 && font.width(t) * k > w) t = t.substring(0, t.length() - 1);
        g.pose().pushPose();
        g.pose().translate(cx, y + (0.75f - k) * 8, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, t, -font.width(t) / 2, 0, c, false);
        g.pose().popPose();
    }

    private int smallWidth(String t) {
        return Math.round(font.width(t) * 0.75f);
    }

    private String fit(String t, int px) {
        if (smallWidth(t) <= px) return t;
        while (t.length() > 1 && smallWidth(t + "..") > px) t = t.substring(0, t.length() - 1);
        return t + "..";
    }

    private void hit(int x0, int y0, int x1, int y1, @Nullable IntConsumer click, @Nullable IntConsumer wheel, @Nullable List<Component> tip) {
        hits.add(new Hit(x0, y0, x1, y1, click, wheel, tip));
    }

    private boolean hover(int x0, int y0, int x1, int y1) {
        return mxl >= x0 && mxl < x1 && myl >= y0 && myl < y1;
    }

    /** A toolbar style button; returns its right edge. */
    private int button(GuiGraphics g, int x, int y, String label, boolean enabled, boolean active, Runnable action) {
        return button(g, x, y, label, enabled, active, action, null);
    }

    private int button(GuiGraphics g, int x, int y, String label, boolean enabled, boolean active, Runnable action, @Nullable List<Component> tip) {
        int w = font.width(label) + 8;
        boolean h = enabled && hover(x, y, x + w, y + 12);
        fill(g, x, y, x + w, y + 12, active ? 0xFFB9D6F2 : h ? 0xFFDDE9F5 : 0xFFF7F8FA);
        frame(g, x, y, x + w, y + 12, active ? 0xFF3A7BC8 : 0xFFB5BEC8);
        text(g, label, x + 4, y + 2, enabled ? TEXT : 0xFFA8B0B8);
        if (enabled) hit(x, y, x + w, y + 12, b -> { if (b == 0) action.run(); }, null, tip);
        return x + w + 3;
    }

    private void scissor(GuiGraphics g, int x0, int y0, int x1, int y1) {
        g.enableScissor(ox + (int) Math.floor(x0 * s), oy + (int) Math.floor(y0 * s), ox + (int) Math.ceil(x1 * s), oy + (int) Math.ceil(y1 * s));
    }

    private static String addr(Plc p, int op) {
        String n = p.tagName(op);
        return n.isEmpty() ? Operand.address(op) : "\"" + n + "\"";
    }

    private List<Component> opTip(Plc p, int op) {
        List<Component> l = new ArrayList<>();
        String n = p.tagName(op);
        l.add(Component.literal((n.isEmpty() ? "" : "\"" + n + "\"  ") + p.tagAddress(op) + "  " + p.tagType(op).label));
        if (!p.tagComment(op).isEmpty()) l.add(Component.literal(p.tagComment(op)).withStyle(net.minecraft.ChatFormatting.GRAY));
        l.add(Component.translatable("nx.mcautomation.tip.operand").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        return l;
    }

    // ---- frame
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fill(0, 0, width, height, 0xA0101418);
        LaptopBlockEntity b = be();
        if (b == null) return;
        refreshLive(b);
        hits.clear();
        mxl = Math.round((mx - ox) / s);
        myl = Math.round((my - oy) / s);
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale(s, s, 1);
        fill(g, 0, 0, W, H, BG);
        frame(g, -1, -1, W + 1, H + 1, 0xFF0E1418);
        drawTitle(g, b);
        drawToolbar(g, b);
        drawTree(g, b);
        if (view == V_HMI) drawHmi(g, b);
        else if (view == V_DRIVES) drawDrives(g, b);
        else if (view == V_ROBOTS) drawRobots(g, b);
        else if (view == V_SENSORS) drawSensors(g, b);
        else if (view == V_SERVOS) drawServos(g, b);
        else {
            drawEditor(g, b);
            drawPalette(g, b);
            drawInspector(g, b);
        }
        drawStatus(g, b);
        drawLibrary(g, b);
        drawBoxDialog(g, b);
        drawPicker(g, b);
        drawTypeMenu(g, b);
        g.pose().popPose();
        // tooltip of the hovered area
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.in(mxl, myl)) {
                if (h.tip != null && editKind == 0 && picker == null) g.renderComponentTooltip(font, h.tip, mx, my);
                break;
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float pt, int mx, int my) {
    }

    private void drawTitle(GuiGraphics g, LaptopBlockEntity b) {
        boolean on = online && live != null;
        fill(g, 0, 0, W, 11, on ? TITLE_ON : TITLE);
        text(g, Component.translatable("nx.mcautomation.title"), 4, 2, WHITE);
        String pg = "Laptop #" + b.online.getInt("Id");
        text(g, pg, 4 + font.width(Component.translatable("nx.mcautomation.title")) + 10, 2, 0xFFB8C8D4);
        String right = on ? Component.translatable("nx.mcautomation.online_mode").getString() : "Nordlogix";
        text(g, right, W - 4 - font.width(right), 2, on ? WHITE : 0xFFB8C8D4);
    }

    private void drawToolbar(GuiGraphics g, LaptopBlockEntity b) {
        fill(g, 0, 11, W, 27, BAR);
        fill(g, 0, 26, W, 27, EDGE);
        boolean dev = live != null;
        int x = 3;
        x = button(g, x, 13, tr("nx.mcautomation.compile"), true, false, () -> send(LaptopBlockEntity.COMPILE, 0, 0, 0));
        x = button(g, x, 13, tr("nx.mcautomation.download"), dev, false, () -> send(LaptopBlockEntity.DOWNLOAD, 0, 0, 0));
        x = button(g, x, 13, tr("nx.mcautomation.upload"), dev, false, () -> send(LaptopBlockEntity.UPLOAD, 0, 0, 0));
        x = button(g, x, 13, tr("nx.mcautomation.save"), true, false, () -> saveProject(saveName.isEmpty() ? "project" : saveName));
        x += 4;
        x = button(g, x, 13, tr(online ? "nx.mcautomation.go_offline" : "nx.mcautomation.go_online"), dev, online, () -> {
            online = !online;
            if (!online) monitor = false;
        });
        x = button(g, x, 13, tr("nx.mcautomation.monitor"), dev && online, monitor, () -> monitor = !monitor);
        x += 4;
        boolean run = live != null && live.running;
        x = button(g, x, 13, "RUN", dev, run, () -> send(LaptopBlockEntity.RUN, 0, 0, 1), List.of(Component.translatable("nx.mcautomation.tip.run_warm")));
        x = button(g, x, 13, tr("nx.mcautomation.run_cold"), dev, false, () -> send(LaptopBlockEntity.RUN, 0, 0, 2), List.of(Component.translatable("nx.mcautomation.tip.run_cold")));
        x = button(g, x, 13, "STOP", dev, live != null && !run, () -> send(LaptopBlockEntity.RUN, 0, 0, 0));
        // CPU mode lamp
        if (dev) {
            fill(g, x + 4, 15, x + 12, 23, run ? TRUE_C : ORANGE);
            frame(g, x + 4, 15, x + 12, 23, 0xFF40484F);
        }
    }

    private static String tr(String k) {
        return Component.translatable(k).getString();
    }

    private void panel(GuiGraphics g, int x0, int y0, int x1, int y1, String title) {
        fill(g, x0, y0, x1, y1, WHITE);
        frame(g, x0, y0, x1, y1, EDGE);
        fill(g, x0 + 1, y0 + 1, x1 - 1, y0 + 11, online && live != null ? 0xFFF6D9B5 : HEAD);
        text(g, title, x0 + 4, y0 + 2, TEXT);
    }

    // ---- project tree
    private void drawTree(GuiGraphics g, LaptopBlockEntity b) {
        panel(g, TREE_X0, PANE_Y0, TREE_X1, INSP_Y1, tr("nx.mcautomation.tree"));
        // the tree scrolls with the wheel: a project with many blocks pushed Drives / Robots / Files out of the panel (registered first: items win)
        hit(TREE_X0 + 1, PANE_Y0 + 12, TREE_X1 - 1, INSP_Y1 - 1, null, d -> treeScroll -= d * 18, null);
        treeScroll = Math.max(0, Math.min(treeScroll, Math.max(0, treeEnd - (INSP_Y1 - 12))));
        int y = PANE_Y0 + 14 - treeScroll;
        String plc = plcName(b) + " [NX-1200]";
        y = treeItem(g, y, 0, "▾ " + tr("nx.mcautomation.project"), -1, -1, b);
        y = treeItem(g, y, 1, "▾ " + plc, -1, 0, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.device_config"), V_DEVICE, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.diagnostics"), V_DIAG, -1, b);
        if (b.online.getBoolean("NetOn")) {
            y = treeItem(g, y, 2, tr("nx.mcautomation.net"), V_NET, -1, b);
            y = treeItem(g, y, 2, tr("nx.mcautomation.nov"), V_NETOV, -1, b);
        }
        y = treeItem(g, y, 2, "▾ " + tr("nx.mcautomation.blocks"), -1, -1, b);
        for (int i = 0; i < b.project.blocks.size(); i++) {
            final int bi = i;
            String nm = (i == 0 ? "Main [OB1] " : b.project.blocks.get(i).name + " [FC" + i + (b.project.blocks.get(i).st != null ? " ST]" : "]"));
            boolean cur = b.project.active == i && view == V_MAIN;
            int yy = y;
            y = treeItem(g, y, 3, (cur ? "> " : "") + (i == 0 ? "Main [OB1]" : nm), cur ? V_MAIN : 1000, 0, b);   // only the open block is highlighted
            if (treeVis) hit(TREE_X0 + 2, yy - 1, TREE_X1 - 2, yy + 9, k -> {
                if (k == 1 && bi > 0 && selNet >= 0) send(LaptopBlockEntity.BLOCK_CALL, selNet, bi, 0);
                else if (k == 1 && bi > 0 && Screen.hasShiftDown()) send(LaptopBlockEntity.BLOCK_DEL, bi, 0, 0);
                else send(LaptopBlockEntity.BLOCK_SELECT, bi, 0, 0);
                view = V_MAIN;
            }, null, List.of(Component.translatable("ui.mcautomation.tree.block_hint")));
        }
        if (b.project.blocks.size() < b.project.maxBlocks) {
            int yy = y;
            y = treeItem(g, y, 3, "+ " + tr("nx.mcautomation.add_block"), -1, -1, b);
            if (treeVis) hit(TREE_X0 + 2, yy - 1, TREE_X1 - 2, yy + 9, k -> { send(LaptopBlockEntity.BLOCK_ADD, 0, 0, 0); view = V_MAIN; }, null, null);
            int ys = y;
            y = treeItem(g, y, 3, "+ " + tr("nx.mcautomation.add_st"), -1, -1, b);
            if (treeVis) hit(TREE_X0 + 2, ys - 1, TREE_X1 - 2, ys + 9, k -> { send(LaptopBlockEntity.BLOCK_ADD, 1, 0, 0); view = V_MAIN; },
                    null, List.of(Component.translatable("nx.mcautomation.tip.add_st")));
        }
        y = treeItem(g, y, 2, "▾ " + tr("nx.mcautomation.tags"), -1, -1, b);
        y = treeItem(g, y, 3, tr("nx.mcautomation.tag_table") + " [" + b.project.tags.size() + "]", V_TAGS, -1, b);
        y = treeItem(g, y, 3, tr("nx.mcautomation.values") + " [" + countValues(b.project) + "]", V_VALUES, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.cc") + " [" + b.project.binds.size() + "]", V_CC, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.scada"), V_SCADA, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.hmi_screens") + " [" + b.online.getList("Hmis", Tag.TAG_COMPOUND).size() + "]", V_HMI, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.drives") + " [" + b.online.getList("Drives", Tag.TAG_COMPOUND).size() + "]", V_DRIVES, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.robots") + " [" + b.online.getList("Robots", Tag.TAG_COMPOUND).size() + "]", V_ROBOTS, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.sensors") + " [" + b.online.getList("Sensors", Tag.TAG_COMPOUND).size() + "]", V_SENSORS, -1, b);
        y = treeItem(g, y, 2, tr("nx.mcautomation.servos") + " [" + servoCount(b) + "]", V_SERVOS, -1, b);
        y = treeItem(g, y, 1, tr("nx.mcautomation.files"), V_FILES, -1, b);
        // accessible devices on the bus
        y += 4;
        if (y >= PANE_Y0 + 12 && y <= INSP_Y1 - 12) {
            fill(g, TREE_X0 + 1, y, TREE_X1 - 1, y + 10, HEAD);
            text(g, tr("nx.mcautomation.accessible"), TREE_X0 + 4, y + 1, TEXT);
        }
        y += 12;
        List<BlockPos> st = stations(b);
        if (st.isEmpty()) {
            for (var line : font.split(Component.translatable("nx.mcautomation.no_device_tree"), 140)) {
                g.pose().pushPose();
                g.pose().translate(TREE_X0 + 4, y, 0);
                g.pose().scale(0.75f, 0.75f, 1);
                g.drawString(font, line, 0, 0, GREY, false);
                g.pose().popPose();
                y += 7;
            }
        }
        for (int i = 0; i < st.size(); i++) {
            if (y < PANE_Y0 + 12 || y >= INSP_Y1 - 10) {
                y += 11;
                continue;
            }
            BlockPos p = st.get(i);
            boolean t = i == Math.min(b.target(), st.size() - 1);
            if (t) fill(g, TREE_X0 + 2, y - 1, TREE_X1 - 2, y + 9, SEL);
            fill(g, TREE_X0 + 5, y + 2, TREE_X0 + 10, y + 7, t ? TRUE_C : 0xFF9AA4AE);
            final int idx = i;
            if (editKind == E_PLCNAME && editIndex == i) drawEditField(g, TREE_X0 + 12, y - 1, TREE_X1 - 4);
            else {
                text(g, fit(stationName(b, i), 60), TREE_X0 + 13, y, TEXT);
                small(g, p.getX() + " " + p.getY() + " " + p.getZ(), TREE_X0 + 72, y + 2, GREY, false);
            }
            // click: go to that PLC; right click: rename it (like F2 in TIA Portal)
            hit(TREE_X0 + 2, y - 1, TREE_X1 - 2, y + 9, k -> {
                if (k == 1) startEdit(E_PLCNAME, idx, stationName(b, idx));
                else send(LaptopBlockEntity.TARGET, idx, 0, 0);
            }, null, List.of(Component.translatable("nx.mcautomation.tip.target")));
            y += 11;
        }
        treeEnd = y + treeScroll;
    }

    /** One line of the tree; compare = draw the online / offline comparison dot. */
    private int treeScroll, treeEnd;
    private boolean treeVis = true;

    private int treeItem(GuiGraphics g, int y, int indent, String label, int target, int compare, LaptopBlockEntity b) {
        treeVis = y >= PANE_Y0 + 12 && y <= INSP_Y1 - 10;
        if (!treeVis) return y + 10;
        int x = TREE_X0 + 4 + indent * 7;
        boolean sel = target >= 0 && view == target;
        if (sel) fill(g, TREE_X0 + 2, y - 1, TREE_X1 - 2, y + 9, SEL);
        if (target >= 0 && hover(TREE_X0 + 2, y - 1, TREE_X1 - 2, y + 9) && !sel) fill(g, TREE_X0 + 2, y - 1, TREE_X1 - 2, y + 9, 0xFFE8F1FA);
        int room = TREE_X1 - x - (compare >= 0 ? 14 : 4);
        String l = label;
        // a long name shrinks (down to 3/4) before it is cut
        if (font.width(l) > room && font.width(l) * 0.75f <= room) {
            float k = room / (float) font.width(l);
            g.pose().pushPose();
            g.pose().translate(x, y + (1 - k) * 4, 0);
            g.pose().scale(k, k, 1);
            text(g, l, 0, 0, target >= 0 ? TEXT : 0xFF34404A);
            g.pose().popPose();
            l = null;
        } else if (font.width(l) > room) {
            while (l.length() > 1 && font.width(l + "..") * 0.75f > room) l = l.substring(0, l.length() - 1);
            small(g, l + "..", x, y + 1, target >= 0 ? TEXT : 0xFF34404A, false);
            l = null;
        }
        if (l != null) text(g, l, x, y, target >= 0 ? TEXT : 0xFF34404A);
        if (compare >= 0 && online && live != null) {
            int cx = TREE_X1 - 10;
            fill(g, cx, y + 1, cx + 6, y + 7, equal ? TRUE_C : ORANGE);
            if (!equal) fill(g, cx + 3, y + 1, cx + 6, y + 7, FALSE_C);
        }
        if (target >= 0) hit(TREE_X0 + 2, y - 1, TREE_X1 - 2, y + 9, k -> {
            commitEdit();
            switchView(target);
        }, null, null);
        return y + 10;
    }

    /** Changes the page. The network pages are only built by the server while they are open. */
    private void switchView(int target) {
        if (target == V_NET && view != V_NET) send(LaptopBlockEntity.NET_VIEW, 1, 0, 0);
        else if (target != V_NET && view == V_NET) send(LaptopBlockEntity.NET_VIEW, 0, 0, 0);
        if (target == V_NETOV && view != V_NETOV) send(LaptopBlockEntity.NET_OV_VIEW, 1, 0, 0);
        else if (target != V_NETOV && view == V_NETOV) send(LaptopBlockEntity.NET_OV_VIEW, 0, 0, 0);
        view = target;
        if (target == V_FILES) refreshPrograms();
    }

    // ---- editor
    private void drawEditor(GuiGraphics g, LaptopBlockEntity b) {
        String crumb = switch (view) {
            case V_DEVICE -> tr("nx.mcautomation.device_config");
            case V_DIAG -> tr("nx.mcautomation.diagnostics");
            case V_TAGS -> tr("nx.mcautomation.tags") + " > " + tr("nx.mcautomation.tag_table");
            case V_FILES -> tr("nx.mcautomation.files");
            case V_VALUES -> tr("nx.mcautomation.values");
            case V_CC -> tr("nx.mcautomation.cc");
            case V_SCADA -> tr("nx.mcautomation.scada");
            case V_HMI -> tr("nx.mcautomation.hmi_screens");
            case V_DRIVES -> tr("nx.mcautomation.drives");
            case V_ROBOTS -> tr("nx.mcautomation.robots");
            case V_SENSORS -> tr("nx.mcautomation.sensors");
            case V_SERVOS -> tr("nx.mcautomation.servos");
            case V_NET -> tr("nx.mcautomation.net");
            case V_NETOV -> tr("nx.mcautomation.net") + " > " + tr("nx.mcautomation.nov");
            default -> tr("nx.mcautomation.blocks") + " > " + (b.project.active == 0 ? "Main [OB1]" : b.project.blocks.get(b.project.active).name
                    + " [FC" + b.project.active + (stBlock(b) != null ? ", SCL/ST]" : "]"));
        };
        panel(g, EX0, PANE_Y0, EX1, PANE_Y1, fitBig(tr("nx.mcautomation.project") + " > " + plcName(b) + " > " + crumb, EX1 - EX0 - 8));
        switch (view) {
            case V_DEVICE -> drawDevice(g, b);
            case V_DIAG -> drawDiag(g, b);
            case V_TAGS -> drawTags(g, b);
            case V_FILES -> drawFiles(g, b);
            case V_VALUES -> drawValues(g, b);
            case V_CC -> drawCc(g, b);
            case V_SCADA -> drawScada(g, b);
            case V_NET -> drawNet(g, b);
            case V_NETOV -> drawNetOv(g, b);
            default -> drawMain(g, b);
        }
    }

    // ---- HMI screens: the panels of the network, and the screen editor of the chosen one (like WinCC in TIA Portal)
    private int hmiSel;
    private BlockPos hmiPos;
    private CompoundTag hmiLoaded;
    private final HmiEditor hmi = new HmiEditor(cfg -> {
        if (hmiPos != null) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.jambonbeurre78.automation.hmi.HmiConfigPayload(
                hmiPos, com.jambonbeurre78.automation.hmi.HmiConfigPayload.CONFIG, 0, 0, cfg));
    });

    private void drawHmi(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0, x1 = PAL_X1, y0 = PANE_Y0, y1 = INSP_Y1;
        panel(g, x0, y0, x1, y1, tr("nx.mcautomation.project") + " > " + tr("nx.mcautomation.hmi_screens"));
        ListTag hmis = b.online.getList("Hmis", Tag.TAG_COMPOUND);
        int y = y0 + 12;
        if (hmis.isEmpty()) {
            int ly = y + 4;
            for (var line : font.split(Component.translatable("nx.mcautomation.no_hmi"), x1 - x0 - 12)) {
                g.drawString(font, line, x0 + 6, ly, GREY, false);
                ly += 10;
            }
            return;
        }
        hmiSel = Math.min(hmiSel, hmis.size() - 1);
        // the panels: one chip each (name, size)
        int cx = x0 + 3;
        for (int i = 0; i < hmis.size(); i++) {
            CompoundTag h = hmis.getCompound(i);
            String n = h.getString("N") + "  " + h.getInt("Cols") + "x" + h.getInt("Rows");
            int w = font.width(n) + 8;
            boolean on = i == hmiSel;
            fill(g, cx, y, cx + w, y + 11, on ? SEL : WHITE);
            frame(g, cx, y, cx + w, y + 11, on ? FALSE_C : EDGE);
            text(g, n, cx + 4, y + 2, TEXT);
            final int idx = i;
            hit(cx, y, cx + w, y + 11, k -> { if (idx != hmiSel && !hmi.dirty()) { hmiSel = idx; hmiLoaded = null; } }, null,
                    List.of(Component.translatable("nx.mcautomation.tip.hmi")));
            cx += w + 3;
        }
        CompoundTag h = hmis.getCompound(hmiSel);
        BlockPos pos = BlockPos.of(h.getLong("Pos"));
        CompoundTag cfg = h.getCompound("Cfg");
        // a new panel, or its screens changed on the panel while nothing is being edited here
        if (!pos.equals(hmiPos) || hmiLoaded == null || (!hmi.dirty() && !cfg.equals(hmiLoaded))) {
            hmi.load(cfg, h.getInt("Cols"), h.getInt("Rows"));
            hmiPos = pos;
            hmiLoaded = cfg.copy();
        }
        hmi.setData(b.online.getCompound("Scada"));
        hmi.draw(g, font, x0 + 1, y + 13, x1 - 1, y1 - 1, mxl, myl);
    }

    // ---- drives (standalone variable speed drives on the bus): device tree entry and one config page per drive
    private int driveSel;

    @Nullable
    private CompoundTag driveTag(LaptopBlockEntity b) {
        ListTag l = b.online.getList("Drives", Tag.TAG_COMPOUND);
        return l.isEmpty() ? null : l.getCompound(Math.max(0, Math.min(driveSel, l.size() - 1)));
    }

    /** Edits the selected drive's parameters (checked on the server too), here at once so the page does not flicker. */
    private void driveSet(java.util.function.Consumer<com.jambonbeurre78.automation.drive.DriveConfig> f) {
        LaptopBlockEntity b = be();
        CompoundTag d = b == null ? null : driveTag(b);
        if (d == null) return;
        var c = new com.jambonbeurre78.automation.drive.DriveConfig();
        c.load(d.getCompound("Cfg"));
        f.accept(c);
        c.clamp();
        d.put("Cfg", c.save());
        PacketDistributor.sendToServer(new com.jambonbeurre78.automation.drive.DrivePayload(BlockPos.of(d.getLong("Pos")),
                com.jambonbeurre78.automation.drive.DrivePayload.CONFIG, 0, c.save()));
    }

    private void driveKey(int kind, int a) {
        LaptopBlockEntity b = be();
        CompoundTag d = b == null ? null : driveTag(b);
        if (d != null) PacketDistributor.sendToServer(new com.jambonbeurre78.automation.drive.DrivePayload(BlockPos.of(d.getLong("Pos")), kind, a, new CompoundTag()));
    }

    private static int parseInt(String t, int def) {
        try {
            return Integer.parseInt(t.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Field ids: 0 name, 1 device number, 2 min, 3 max, 4 accel, 5 decel, 10..25 presets, 30 keypad speed, 31 keypad preset. */
    private void driveCommit(int id, String t) {
        if (id == 0) driveSet(c -> c.name = t.trim());
        else if (id == 1) driveSet(c -> c.address = parseInt(t, c.address));
        else if (id == 2) driveSet(c -> c.minRpm = parseInt(t, c.minRpm));
        else if (id == 3) driveSet(c -> c.maxRpm = parseInt(t, c.maxRpm));
        else if (id == 4) driveSet(c -> c.accelTicks = parseInt(t, c.accelTicks));
        else if (id == 5) driveSet(c -> c.decelTicks = parseInt(t, c.decelTicks));
        else if (id >= 10 && id < 26) driveSet(c -> c.presets[id - 10] = parseInt(t, c.presets[id - 10]));
        else if (id == 40) driveSet(c -> c.unitsPerRev = parseInt(t, c.unitsPerRev));
        else if (id == 41) driveSet(c -> c.window = parseInt(t, c.window));
        else if (id == 42) driveSet(c -> c.followError = parseInt(t, c.followError));
        else if (id == 43) driveSet(c -> c.homeChannel = t.isBlank() ? -1 : parseInt(t, c.homeChannel));
        else if (id == 45) driveSet(c -> c.homeRpm = parseInt(t, c.homeRpm));
        else if (id == 46) driveSet(c -> c.homeOffset = parseInt(t, c.homeOffset));
        else if (id == 47) driveSet(c -> c.homeTimeout = parseInt(t, c.homeTimeout));
        else if (id == 50) servoTarget = parseInt(t, servoTarget);
        else if (id == 30) driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_RPM, parseInt(t, 0));
        else if (id == 31) driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_PRESET, parseInt(t, 0));
    }

    /** A value box of the drive page: click = type the value (Enter to apply), or cycle through the choices when `cycle` is given. */
    private void dfield(GuiGraphics g, int x, int y, int w, int id, String shown, String raw, @Nullable IntConsumer cycle, String tipKey) {
        if (editKind == E_DRIVE && editIndex == id) {
            drawEditField(g, x, y - 1, x + w);
            return;
        }
        field(g, x, y, w, shown, TEXT, false, k -> {
            if (cycle != null) cycle.accept(k == 1 ? -1 : 1);
            else startEdit(E_DRIVE, id, raw);
        }, null, List.of(Component.translatable(tipKey)));
    }

    private void drawDrives(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0, x1 = PAL_X1, y0 = PANE_Y0, y1 = INSP_Y1;
        panel(g, x0, y0, x1, y1, tr("nx.mcautomation.project") + " > " + tr("nx.mcautomation.drives"));
        ListTag drives = b.online.getList("Drives", Tag.TAG_COMPOUND);
        int y = y0 + 12;
        if (drives.isEmpty()) {
            int ly = y + 4;
            for (var line : font.split(Component.translatable("nx.mcautomation.no_drive"), x1 - x0 - 12)) {
                g.drawString(font, line, x0 + 6, ly, GREY, false);
                ly += 10;
            }
            return;
        }
        driveSel = Math.max(0, Math.min(driveSel, drives.size() - 1));
        int cx = x0 + 3;
        for (int i = 0; i < drives.size(); i++) {
            CompoundTag d = drives.getCompound(i);
            String n = d.getString("N") + (d.getInt("Slot") >= 0 ? "  #" + (d.getInt("Slot") + 1) : "");
            int w = font.width(n) + 8;
            boolean on = i == driveSel;
            fill(g, cx, y, cx + w, y + 11, on ? SEL : WHITE);
            frame(g, cx, y, cx + w, y + 11, on ? FALSE_C : EDGE);
            text(g, n, cx + 4, y + 2, TEXT);
            final int idx = i;
            hit(cx, y, cx + w, y + 11, k -> { commitEdit(); driveSel = idx; }, null, List.of(Component.translatable("nx.mcautomation.tip.drive_select")));
            cx += w + 3;
        }
        CompoundTag d = drives.getCompound(driveSel);
        var c = new com.jambonbeurre78.automation.drive.DriveConfig();
        c.load(d.getCompound("Cfg"));
        int st = d.getInt("Status");
        // live line: state, speed against target, current, resistor heat
        y += 15;
        String state = (st & com.jambonbeurre78.automation.drive.DriveLogic.S_FAULT) != 0 ? tr("nx.mcautomation.drive.state.overvoltage")
                : (st & 4) != 0 ? tr("nx.mcautomation.drive.state.at_speed") : (st & 2) != 0 ? tr("nx.mcautomation.drive.state.running")
                : (st & 1) != 0 ? tr("nx.mcautomation.drive.state.ready") : tr("nx.mcautomation.drive.state.not_ready");
        int col = (st & 8) != 0 ? RED : (st & 32) != 0 ? ORANGE : (st & 2) != 0 ? 0xFF108838 : TEXT;
        text(g, state + (  (st & 16) != 0 ? "  " + tr("nx.mcautomation.drive.state.braking") : "") + ((st & 32) != 0 ? "  " + tr("nx.mcautomation.drive.state.warning") : ""), x0 + 6, y, col);
        small(g, d.getInt("Speed") + " / " + d.getInt("Target") + " rpm   " + d.getInt("Cur") + " FE/t   " + tr("nx.mcautomation.drive.heat") + " " + d.getInt("Heat") + "%   "
                + d.getInt("Energy") + " FE   " + (d.getBoolean("Motor") ? tr("nx.mcautomation.drive.motor_ok") : tr("nx.mcautomation.drive.motor_none"))
                + (d.getBoolean("Res") ? "   " + tr("nx.mcautomation.drive.res_ok") : ""), x0 + 6, y + 11, GREY, false);
        // left column: the parameters
        y += 24;
        int lx = x0 + 6, fx = x0 + 78, fw = 76, ry = y;
        String[] labels = {"name", "address", "min", "max", "accel", "decel", "source", "brake", "motor_side"};
        String[] sideKeys = {"any", "down", "up", "north", "south", "west", "east"};
        for (int i = 0; i < labels.length; i++) small(g, tr("nx.mcautomation.drive.p." + labels[i]), lx, ry + 12 * i + 1, TEXT, false);
        dfield(g, fx, ry, fw, 0, c.name.isEmpty() ? "(" + d.getString("N") + ")" : c.name, c.name, null, "nx.mcautomation.tip.drive_name");
        dfield(g, fx, ry + 12, fw, 1, c.address == 0 ? tr("nx.mcautomation.drive.auto") : String.valueOf(c.address), String.valueOf(c.address), null, "nx.mcautomation.tip.drive_address");
        dfield(g, fx, ry + 24, fw, 2, c.minRpm + " rpm", String.valueOf(c.minRpm), null, "nx.mcautomation.tip.drive_min");
        dfield(g, fx, ry + 36, fw, 3, c.maxRpm + " rpm", String.valueOf(c.maxRpm), null, "nx.mcautomation.tip.drive_max");
        dfield(g, fx, ry + 48, fw, 4, c.accelTicks + " t  (" + secs(c.accelTicks) + ")", String.valueOf(c.accelTicks), null, "nx.mcautomation.tip.drive_ramp");
        dfield(g, fx, ry + 60, fw, 5, c.decelTicks + " t  (" + secs(c.decelTicks) + ")", String.valueOf(c.decelTicks), null, "nx.mcautomation.tip.drive_ramp");
        dfield(g, fx, ry + 72, fw, 6, tr("nx.mcautomation.drive.src." + c.source), "", dd -> driveSet(q -> q.source = Math.floorMod(q.source + dd, 6)), "nx.mcautomation.tip.drive_source");
        dfield(g, fx, ry + 84, fw, 7, tr("nx.mcautomation.drive.brake." + c.brake), "", dd -> driveSet(q -> q.brake = Math.floorMod(q.brake + dd, 3)), "nx.mcautomation.tip.drive_brake");
        dfield(g, fx, ry + 96, fw, 8, tr("nx.mcautomation.drive.side." + sideKeys[c.motorSide + 1]), "", dd -> driveSet(q -> q.motorSide = Math.floorMod(q.motorSide + 1 + dd, 7) - 1), "nx.mcautomation.tip.drive_side");
        // right column: the 16 preset speeds
        int px = x0 + 170;
        small(g, tr("nx.mcautomation.drive.presets"), px, ry - 11, GREY, false);
        for (int i = 0; i < 16; i++) {
            int bx = px + (i % 4) * 46, by = ry + (i / 4) * 12;
            small(g, "P" + i, bx, by + 1, GREY, false);
            dfield(g, bx + 12, by, 32, 10 + i, String.valueOf(c.presets[i]), String.valueOf(c.presets[i]), null, "nx.mcautomation.tip.drive_preset");
        }
        // keypad and process data
        int ky = ry + 112;
        small(g, tr("nx.mcautomation.drive.keypad"), lx, ky + 1, GREY, false);
        int bx = x0 + 44;
        bx = button(g, bx, ky - 2, tr(d.getBoolean("KRun") ? "nx.mcautomation.drive.stop" : "nx.mcautomation.drive.run"), true, d.getBoolean("KRun"),
                () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_RUN, d.getBoolean("KRun") ? 0 : 1), List.of(Component.translatable("nx.mcautomation.tip.drive_keyrun")));
        bx = button(g, bx, ky - 2, tr("nx.mcautomation.drive.reverse"), true, d.getBoolean("KRev"),
                () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_REVERSE, d.getBoolean("KRev") ? 0 : 1), null);
        bx = button(g, bx, ky - 2, tr("nx.mcautomation.drive.reset"), true, false, () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_RESET, 0), null);
        small(g, tr("nx.mcautomation.drive.key_preset"), bx + 4, ky + 1, GREY, false);
        dfield(g, bx + 40, ky - 1, 22, 31, "P" + d.getInt("KPre"), String.valueOf(d.getInt("KPre")), null, "nx.mcautomation.tip.drive_keypreset");
        small(g, tr("nx.mcautomation.drive.key_rpm"), bx + 66, ky + 1, GREY, false);
        dfield(g, bx + 94, ky - 1, 40, 30, d.getInt("KRpm") + " rpm", String.valueOf(d.getInt("KRpm")), null, "nx.mcautomation.tip.drive_keyrpm");
        int slot = d.getInt("Slot");
        int py = ky + 14;
        if (slot < 0) {
            small(g, b.online.getInt("NetSlots") <= 0 ? tr("nx.mcautomation.drive.no_card") : tr("nx.mcautomation.drive.no_slot"), lx, py, ORANGE, false);
        } else {
            small(g, tr("nx.mcautomation.drive.process") + "  " + "%QW" + com.jambonbeurre78.automation.drive.DriveBus.qwControl(slot) + " " + tr("nx.mcautomation.drive.w.control")
                    + ", %QW" + com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(slot) + " " + tr("nx.mcautomation.drive.w.setpoint"), lx, py, TEXT, false);
            small(g, "%IW" + com.jambonbeurre78.automation.drive.DriveBus.iwStatus(slot) + " " + tr("nx.mcautomation.drive.w.status")
                    + ", %IW" + com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(slot) + " " + tr("nx.mcautomation.drive.w.speed")
                    + ", %IW" + com.jambonbeurre78.automation.drive.DriveBus.iwCurrent(slot) + " " + tr("nx.mcautomation.drive.w.current"), lx, py + 9, TEXT, false);
            button(g, x0 + 250, py - 1, tr("nx.mcautomation.drive.make_tags"), true, false, () -> send(LaptopBlockEntity.DRIVE_TAGS, slot, 0, 0, d.getString("N")),
                    List.of(Component.translatable("nx.mcautomation.tip.drive_tags")));
        }
    }


    // ---- servos (VF-2 drives in position mode): one page per drive, the motion keypad and the PLC words
    private int servoTarget = 90;

    private static int servoCount(LaptopBlockEntity b) {
        int n = 0;
        ListTag l = b.online.getList("Drives", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) if (l.getCompound(i).getBoolean("Servo")) n++;
        return n;
    }

    private void drawServos(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0, x1 = PAL_X1, y0 = PANE_Y0, y1 = INSP_Y1;
        panel(g, x0, y0, x1, y1, tr("nx.mcautomation.project") + " > " + tr("nx.mcautomation.servos"));
        ListTag drives = b.online.getList("Drives", Tag.TAG_COMPOUND);
        int y = y0 + 12;
        if (drives.isEmpty()) {
            int ly = y + 4;
            for (var line : font.split(Component.translatable("nx.mcautomation.no_drive"), x1 - x0 - 12)) {
                g.drawString(font, line, x0 + 6, ly, GREY, false);
                ly += 10;
            }
            return;
        }
        driveSel = Math.max(0, Math.min(driveSel, drives.size() - 1));
        int cx = x0 + 3;
        for (int i = 0; i < drives.size(); i++) {
            CompoundTag d = drives.getCompound(i);
            String n = d.getString("N") + (d.getBoolean("Servo") ? " *" : "");
            int w = font.width(n) + 8;
            boolean on = i == driveSel;
            fill(g, cx, y, cx + w, y + 11, on ? SEL : WHITE);
            frame(g, cx, y, cx + w, y + 11, on ? FALSE_C : EDGE);
            text(g, n, cx + 4, y + 2, TEXT);
            final int idx = i;
            hit(cx, y, cx + w, y + 11, k -> { commitEdit(); driveSel = idx; }, null, List.of(Component.translatable("nx.mcautomation.tip.drive_select")));
            cx += w + 3;
        }
        CompoundTag d = drives.getCompound(driveSel);
        var c = new com.jambonbeurre78.automation.drive.DriveConfig();
        c.load(d.getCompound("Cfg"));
        boolean servo = c.mode == com.jambonbeurre78.automation.drive.DriveConfig.MODE_POSITION;
        int lx = x0 + 6, fx = x0 + 84, fw = 70;
        y += 15;
        small(g, tr("nx.mcautomation.servo.p.mode"), lx, y + 1, TEXT, false);
        dfield(g, fx, y, fw, 60, tr("nx.mcautomation.servo.mode." + c.mode), "", dd -> driveSet(q -> q.mode = Math.floorMod(q.mode + dd, 2)), "nx.mcautomation.tip.servo_mode");
        if (!servo) {
            int ly = y + 16;
            for (var line : font.split(Component.translatable("nx.mcautomation.servo.help"), x1 - x0 - 12)) {
                g.drawString(font, line, x0 + 6, ly, GREY, false);
                ly += 10;
            }
            return;
        }
        int st = d.getInt("Status");
        int code = st >> 8 & 0xFF;
        String state = code != 0 ? tr("nx.mcautomation.servo.fault." + code) : (st & 128) != 0 ? tr("nx.mcautomation.servo.state.homing")
                : (st & 2) != 0 ? tr("nx.mcautomation.servo.state.moving") : (st & 4) != 0 ? tr("nx.mcautomation.servo.state.in_position")
                : (st & 1) != 0 ? tr("nx.mcautomation.servo.state.ready") : tr("nx.mcautomation.servo.state.off");
        text(g, state + ((st & 16) != 0 ? "  " + tr("nx.mcautomation.servo.state.homed") : ""), fx + fw + 10, y + 1, code != 0 ? RED : (st & 2) != 0 ? 0xFF108838 : TEXT);
        small(g, tr("nx.mcautomation.servo.position") + " " + String.format(java.util.Locale.ROOT, "%.1f", d.getDouble("Pos")) + " / " + String.format(java.util.Locale.ROOT, "%.0f", d.getDouble("Goal"))
                + "   " + d.getInt("Speed") + " rpm   " + (d.getBoolean("Enc") ? tr("nx.mcautomation.servo.encoder_ok") : tr("nx.mcautomation.servo.encoder_none")), lx, y + 15, GREY, false);
        int ry = y + 28;
        String[] labels = {"address", "units", "window", "ferr", "max", "accel", "decel", "hch", "hdir", "hrpm", "hoff", "htime"};
        for (int i = 0; i < labels.length; i++) small(g, tr("nx.mcautomation.servo.p." + labels[i]), lx, ry + 11 * i + 1, TEXT, false);
        dfield(g, fx, ry, fw, 1, c.address == 0 ? tr("nx.mcautomation.drive.auto") : String.valueOf(c.address), String.valueOf(c.address), null, "nx.mcautomation.tip.drive_address");
        dfield(g, fx, ry + 11, fw, 40, c.unitsPerRev + " /rev", String.valueOf(c.unitsPerRev), null, "nx.mcautomation.tip.servo_units");
        dfield(g, fx, ry + 22, fw, 41, "+-" + c.window, String.valueOf(c.window), null, "nx.mcautomation.tip.servo_window");
        dfield(g, fx, ry + 33, fw, 42, String.valueOf(c.followError), String.valueOf(c.followError), null, "nx.mcautomation.tip.servo_ferr");
        dfield(g, fx, ry + 44, fw, 3, c.maxRpm + " rpm", String.valueOf(c.maxRpm), null, "nx.mcautomation.tip.drive_max");
        dfield(g, fx, ry + 55, fw, 4, c.accelTicks + " t", String.valueOf(c.accelTicks), null, "nx.mcautomation.tip.drive_ramp");
        dfield(g, fx, ry + 66, fw, 5, c.decelTicks + " t", String.valueOf(c.decelTicks), null, "nx.mcautomation.tip.drive_ramp");
        dfield(g, fx, ry + 77, fw, 43, c.homeChannel < 0 ? tr("nx.mcautomation.servo.none") : "I" + c.homeChannel, c.homeChannel < 0 ? "" : String.valueOf(c.homeChannel), null, "nx.mcautomation.tip.servo_hch");
        dfield(g, fx, ry + 88, fw, 44, c.homeDir < 0 ? "-" : "+", "", dd -> driveSet(q -> q.homeDir = -q.homeDir), "nx.mcautomation.tip.servo_hdir");
        dfield(g, fx, ry + 99, fw, 45, c.homeRpm + " rpm", String.valueOf(c.homeRpm), null, "nx.mcautomation.tip.servo_hrpm");
        dfield(g, fx, ry + 110, fw, 46, String.valueOf(c.homeOffset), String.valueOf(c.homeOffset), null, "nx.mcautomation.tip.servo_hoff");
        dfield(g, fx, ry + 121, fw, 47, c.homeTimeout + " t", String.valueOf(c.homeTimeout), null, "nx.mcautomation.tip.servo_htime");
        // right column: motion keypad
        int kx = x0 + 176, ky = ry;
        small(g, tr("nx.mcautomation.servo.keypad"), kx, ky - 1, GREY, false);
        int bx = kx;
        bx = button(g, bx, ky + 9, tr(d.getBoolean("KRun") ? "nx.mcautomation.servo.power_off" : "nx.mcautomation.servo.power_on"), true, d.getBoolean("KRun"),
                () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_RUN, d.getBoolean("KRun") ? 0 : 1), List.of(Component.translatable("nx.mcautomation.tip.servo_power")));
        button(g, bx, ky + 9, tr("nx.mcautomation.drive.reset"), true, false, () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_RESET, 0), null);
        small(g, tr("nx.mcautomation.servo.target"), kx, ky + 28, TEXT, false);
        dfield(g, kx + 40, ky + 27, 44, 50, String.valueOf(servoTarget), String.valueOf(servoTarget), null, "nx.mcautomation.tip.servo_target");
        bx = kx;
        bx = button(g, bx, ky + 41, tr("nx.mcautomation.servo.go_abs"), true, false, () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_MOVE, servoTarget),
                List.of(Component.translatable("nx.mcautomation.tip.servo_abs")));
        button(g, bx, ky + 41, tr("nx.mcautomation.servo.go_rel"), true, false, () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_MOVE_REL, servoTarget),
                List.of(Component.translatable("nx.mcautomation.tip.servo_rel")));
        bx = kx;
        bx = button(g, bx, ky + 55, tr("nx.mcautomation.servo.home"), true, (st & 16) != 0, () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_HOME, 0),
                List.of(Component.translatable("nx.mcautomation.tip.servo_home")));
        button(g, bx, ky + 55, tr("nx.mcautomation.servo.stop"), true, false, () -> driveKey(com.jambonbeurre78.automation.drive.DrivePayload.KEY_STOP, 0), null);
        int slot = d.getInt("Slot");
        int py = ky + 72;
        if (slot < 0) {
            small(g, b.online.getInt("NetSlots") <= 0 ? tr("nx.mcautomation.drive.no_card") : tr("nx.mcautomation.drive.no_slot"), kx, py, ORANGE, false);
        } else {
            small(g, "%QW" + com.jambonbeurre78.automation.drive.DriveBus.qwControl(slot) + " " + tr("nx.mcautomation.drive.w.control") + ", %QD"
                    + com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(slot) + " " + tr("nx.mcautomation.servo.w.setpoint"), kx, py, TEXT, false);
            small(g, "%IW" + com.jambonbeurre78.automation.drive.DriveBus.iwStatus(slot) + " " + tr("nx.mcautomation.drive.w.status") + ", %IW"
                    + com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(slot) + " rpm, %ID" + com.jambonbeurre78.automation.drive.DriveBus.iwCurrent(slot) + " "
                    + tr("nx.mcautomation.servo.position"), kx, py + 9, TEXT, false);
            button(g, kx, py + 20, tr("nx.mcautomation.drive.make_tags"), true, false, () -> send(LaptopBlockEntity.SERVO_TAGS, slot, 0, 0, d.getString("N")),
                    List.of(Component.translatable("nx.mcautomation.tip.servo_tags")));
        }
    }

    // ---- sensors and encoders: one page per sensor
    private int sensorSel;

    @Nullable
    private CompoundTag sensorTag(LaptopBlockEntity b) {
        ListTag l = b.online.getList("Sensors", Tag.TAG_COMPOUND);
        return l.isEmpty() ? null : l.getCompound(Math.max(0, Math.min(sensorSel, l.size() - 1)));
    }

    private void sensorSet(java.util.function.Consumer<com.jambonbeurre78.automation.sensor.SensorConfig> f) {
        LaptopBlockEntity b = be();
        CompoundTag d = b == null ? null : sensorTag(b);
        if (d == null) return;
        var kind = com.jambonbeurre78.automation.sensor.SensorKind.values()[Math.max(0, Math.min(d.getInt("Kind"), com.jambonbeurre78.automation.sensor.SensorKind.values().length - 1))];
        var c = new com.jambonbeurre78.automation.sensor.SensorConfig();
        c.load(kind, d.getCompound("Cfg"));
        f.accept(c);
        c.clamp(kind);
        d.put("Cfg", c.save());
        PacketDistributor.sendToServer(new com.jambonbeurre78.automation.sensor.SensorPayload(BlockPos.of(d.getLong("Pos")),
                com.jambonbeurre78.automation.sensor.SensorPayload.CONFIG, 0, c.save()));
    }

    /** Field ids: 0 name, 1 range, 2 invert, 3 limit, 4 low switch, 5 ppr, 6 reverse, 7 device number, 8 compare, 9 servo link, 10 zero angle. */
    private void sensorCommit(int id, String t) {
        if (id == 0) sensorSet(c -> c.name = t.trim());
        else if (id == 3) sensorSet(c -> c.limit = parseInt(t, c.limit));
        else if (id == 5) sensorSet(c -> c.ppr = parseInt(t, c.ppr));
        else if (id == 7) sensorSet(c -> c.address = parseInt(t, c.address));
        else if (id == 8) sensorSet(c -> c.cmp = parseInt(t, c.cmp));
        else if (id == 9) sensorSet(c -> c.link = parseInt(t, c.link));
        else if (id == 10) sensorSet(c -> c.zero = parseInt(t, c.zero));
    }

    private void sfield(GuiGraphics g, int x, int y, int w, int id, String shown, String raw, @Nullable IntConsumer cycle, String tipKey) {
        if (editKind == E_SENSOR && editIndex == id) {
            drawEditField(g, x, y - 1, x + w);
            return;
        }
        field(g, x, y, w, shown, TEXT, false, k -> {
            if (cycle != null) cycle.accept(k == 1 ? -1 : 1);
            else startEdit(E_SENSOR, id, raw);
        }, null, List.of(Component.translatable(tipKey)));
    }

    private void drawSensors(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0, x1 = PAL_X1, y0 = PANE_Y0, y1 = INSP_Y1;
        panel(g, x0, y0, x1, y1, tr("nx.mcautomation.project") + " > " + tr("nx.mcautomation.sensors"));
        ListTag list = b.online.getList("Sensors", Tag.TAG_COMPOUND);
        int y = y0 + 12;
        if (list.isEmpty()) {
            int ly = y + 4;
            for (var line : font.split(Component.translatable("nx.mcautomation.no_sensor"), x1 - x0 - 12)) {
                g.drawString(font, line, x0 + 6, ly, GREY, false);
                ly += 10;
            }
            return;
        }
        sensorSel = Math.max(0, Math.min(sensorSel, list.size() - 1));
        int bx = x0 + 4;
        bx = button(g, bx, y, "<", list.size() > 1, false, () -> { commitEdit(); sensorSel = Math.floorMod(sensorSel - 1, list.size()); }, null);
        bx = button(g, bx, y, ">", list.size() > 1, false, () -> { commitEdit(); sensorSel = Math.floorMod(sensorSel + 1, list.size()); }, null);
        CompoundTag d = list.getCompound(sensorSel);
        var kinds = com.jambonbeurre78.automation.sensor.SensorKind.values();
        var kind = kinds[Math.max(0, Math.min(d.getInt("Kind"), kinds.length - 1))];
        var c = new com.jambonbeurre78.automation.sensor.SensorConfig();
        c.load(kind, d.getCompound("Cfg"));
        text(g, (sensorSel + 1) + "/" + list.size() + "  " + tr("nx.mcautomation.sensor.kind." + kind.id), bx + 4, y + 2, TEXT);
        y += 15;
        int ch = d.getInt("Ch");
        String where = (kind.digital ? "%I" + ch / 8 + "." + ch % 8 : "") + (kind.analog && ch < 8 ? (kind.digital ? "  " : "") + "%IW" + ch : "");
        boolean on = d.getBoolean("On");
        String live = (kind.digital ? tr(on ? "nx.mcautomation.sensor.on" : "nx.mcautomation.sensor.off") : "")
                + (kind.analog ? "  " + String.format(java.util.Locale.ROOT, "%.1f", d.getFloat("Val")) + (kind == com.jambonbeurre78.automation.sensor.SensorKind.LEVEL ? " %"
                : kind == com.jambonbeurre78.automation.sensor.SensorKind.TEMPERATURE ? " C" : " deg") : "")
                + (kind.counter ? "  " + tr("nx.mcautomation.sensor.count") + " " + d.getLong("Count") + "  " + d.getInt("Rpm") + " rpm" : "");
        text(g, live, x0 + 6, y, on ? 0xFF108838 : TEXT);
        small(g, where + "   " + d.getString("N"), x0 + 6, y + 11, GREY, false);
        int ry = y + 26, lx = x0 + 6, fx = x0 + 84, fw = 76, row = 0;
        small(g, tr("nx.mcautomation.sensor.p.name"), lx, ry + 1, TEXT, false);
        sfield(g, fx, ry, fw, 0, c.name.isEmpty() ? "(" + d.getString("N") + ")" : c.name, c.name, null, "nx.mcautomation.tip.sensor_name");
        row++;
        if (kind.maxRange > 1) {
            small(g, tr("nx.mcautomation.sensor.p.range"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 1, c.range + " " + tr("nx.mcautomation.sensor.blocks"), "", dd -> sensorSet(q -> q.range = Math.floorMod(q.range - 1 + dd, kind.maxRange) + 1), "nx.mcautomation.tip.sensor_range");
            row++;
        }
        if (kind == com.jambonbeurre78.automation.sensor.SensorKind.LEVEL || kind == com.jambonbeurre78.automation.sensor.SensorKind.TEMPERATURE) {
            small(g, tr("nx.mcautomation.sensor.p.limit"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 3, c.limit + (kind == com.jambonbeurre78.automation.sensor.SensorKind.LEVEL ? " %" : " C"), String.valueOf(c.limit), null, "nx.mcautomation.tip.sensor_limit");
            row++;
            small(g, tr("nx.mcautomation.sensor.p.low"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 4, tr(c.low ? "nx.mcautomation.sensor.low" : "nx.mcautomation.sensor.high"), "", dd -> sensorSet(q -> q.low = !q.low), "nx.mcautomation.tip.sensor_low");
            row++;
        }
        if (kind == com.jambonbeurre78.automation.sensor.SensorKind.ROTARY || kind == com.jambonbeurre78.automation.sensor.SensorKind.LINEAR || kind == com.jambonbeurre78.automation.sensor.SensorKind.HALL) {
            small(g, tr("nx.mcautomation.sensor.p.ppr." + kind.id), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 5, String.valueOf(c.ppr), String.valueOf(c.ppr), null, "nx.mcautomation.tip.sensor_ppr");
            row++;
        }
        if (kind.shaft()) {
            small(g, tr("nx.mcautomation.sensor.p.reverse"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 6, tr(c.reverse ? "nx.mcautomation.sensor.reversed" : "nx.mcautomation.sensor.forward"), "", dd -> sensorSet(q -> q.reverse = !q.reverse), "nx.mcautomation.tip.sensor_reverse");
            row++;
        }
        if (kind == com.jambonbeurre78.automation.sensor.SensorKind.ANGLE) {
            small(g, tr("nx.mcautomation.sensor.p.zero"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 10, c.zero + " deg", String.valueOf(c.zero), null, "nx.mcautomation.tip.sensor_zero");
            row++;
        }
        if (kind.digital) {
            small(g, tr("nx.mcautomation.sensor.p.contact"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 2, tr(c.invert ? "nx.mcautomation.sensor.nc" : "nx.mcautomation.sensor.no"), "", dd -> sensorSet(q -> q.invert = !q.invert), "nx.mcautomation.tip.sensor_contact");
            row++;
        }
        if (kind.counter) {
            small(g, tr("nx.mcautomation.sensor.p.address"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 7, c.address == 0 ? tr("nx.mcautomation.drive.auto") : String.valueOf(c.address), String.valueOf(c.address), null, "nx.mcautomation.tip.sensor_address");
            row++;
            small(g, tr("nx.mcautomation.sensor.p.cmp"), lx, ry + 12 * row + 1, TEXT, false);
            sfield(g, fx, ry + 12 * row, fw, 8, c.cmp == 0 ? tr("nx.mcautomation.sensor.none") : String.valueOf(c.cmp), String.valueOf(c.cmp), null, "nx.mcautomation.tip.sensor_cmp");
            row++;
            if (kind != com.jambonbeurre78.automation.sensor.SensorKind.HALL) {
                small(g, tr("nx.mcautomation.sensor.p.link"), lx, ry + 12 * row + 1, TEXT, false);
                sfield(g, fx, ry + 12 * row, fw, 9, c.link == 0 ? tr("nx.mcautomation.drive.auto") : String.valueOf(c.link), String.valueOf(c.link), null, "nx.mcautomation.tip.sensor_link");
                row++;
            }
            int slot = d.getInt("Slot");
            int py = ry + 12 * row + 6;
            if (kind != com.jambonbeurre78.automation.sensor.SensorKind.HALL || c.address > 0) {
                if (slot < 0) {
                    small(g, b.online.getInt("HscCards") <= 0 ? tr("nx.mcautomation.sensor.no_card") : tr("nx.mcautomation.drive.no_slot"), lx, py, ORANGE, false);
                } else {
                    small(g, "%QW" + com.jambonbeurre78.automation.drive.DriveBus.qwControl(slot) + " " + tr("nx.mcautomation.drive.w.control") + ", %QD"
                            + com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(slot) + " " + tr("nx.mcautomation.sensor.w.preset"), lx, py, TEXT, false);
                    small(g, "%IW" + com.jambonbeurre78.automation.drive.DriveBus.iwStatus(slot) + " " + tr("nx.mcautomation.drive.w.status") + ", %IW"
                            + com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(slot) + " rpm, %ID" + com.jambonbeurre78.automation.drive.DriveBus.iwCurrent(slot) + " "
                            + tr("nx.mcautomation.sensor.count"), lx, py + 9, TEXT, false);
                    button(g, lx, py + 20, tr("nx.mcautomation.drive.make_tags"), true, false, () -> send(LaptopBlockEntity.HSC_TAGS, slot, 0, 0, d.getString("N")),
                            List.of(Component.translatable("nx.mcautomation.tip.sensor_tags")));
                }
            }
            button(g, x0 + 176, ry, tr("nx.mcautomation.sensor.reset_count"), true, false,
                    () -> PacketDistributor.sendToServer(new com.jambonbeurre78.automation.sensor.SensorPayload(BlockPos.of(d.getLong("Pos")),
                            com.jambonbeurre78.automation.sensor.SensorPayload.RESET_COUNT, 0, new CompoundTag())), List.of(Component.translatable("nx.mcautomation.tip.sensor_reset")));
        } else if (kind.digital || kind.analog) {
            small(g, tr("nx.mcautomation.sensor.wired_help"), lx, ry + 12 * row + 8, GREY, false);
        }
    }

    // ---- robots (industrial robot arms on the bus): one config page per robot
    private int robotSel, robotTab, robotProg;

    @Nullable
    private CompoundTag robotTag(LaptopBlockEntity b) {
        ListTag l = b.online.getList("Robots", Tag.TAG_COMPOUND);
        return l.isEmpty() ? null : l.getCompound(Math.max(0, Math.min(robotSel, l.size() - 1)));
    }

    /** Edits the selected robot's parameters (checked on the server too), here at once so the page does not flicker. */
    private void robotSet(java.util.function.Consumer<com.jambonbeurre78.automation.robot.RobotConfig> f) {
        LaptopBlockEntity b = be();
        CompoundTag d = b == null ? null : robotTag(b);
        if (d == null) return;
        var c = new com.jambonbeurre78.automation.robot.RobotConfig();
        c.load(d.getCompound("Cfg"));
        f.accept(c);
        c.clamp();
        d.put("Cfg", c.save());
        PacketDistributor.sendToServer(new com.jambonbeurre78.automation.robot.RobotPayload(BlockPos.of(d.getLong("Pos")),
                com.jambonbeurre78.automation.robot.RobotPayload.CONFIG, 0, c.save()));
    }

    private void robotKey(int kind, int a) {
        LaptopBlockEntity b = be();
        CompoundTag d = b == null ? null : robotTag(b);
        if (d != null) PacketDistributor.sendToServer(new com.jambonbeurre78.automation.robot.RobotPayload(BlockPos.of(d.getLong("Pos")), kind, a, new CompoundTag()));
    }

    /** Field ids: 0 name, 1 device number, 2 move ticks, 3 speed %; 100 + 10 point + (0 x, 1 y, 2 z); 300 + point = tool roll in degrees; 200 + 4 step + (1 argument, 2 filter, 3 count). */
    private void robotCommit(int id, String t) {
        LaptopBlockEntity b = be();
        CompoundTag d = b == null ? null : robotTag(b);
        if (d == null) return;
        BlockPos base = BlockPos.of(d.getLong("Pos"));
        if (id == 0) robotSet(c -> c.name = t.trim());
        else if (id == 1) robotSet(c -> c.address = parseInt(t, c.address));
        else if (id == 2) robotSet(c -> c.moveTicks = parseInt(t, c.moveTicks));
        else if (id == 3) robotSet(c -> c.overridePct = parseInt(t, c.overridePct));
        else if (id == 5000 || id == 5001) seqLine(id == 5000, t);
        else if (id >= 100 && id < 200) {
            int pt = (id - 100) / 10, axis = (id - 100) % 10;
            robotSet(c -> {
                var p = robotPoint(c, pt) != null ? robotPoint(c, pt) : new com.jambonbeurre78.automation.robot.RobotConfig.Point(base, com.jambonbeurre78.automation.robot.RobotConfig.GROUND);
                int x = p.pos().getX(), y = p.pos().getY(), z = p.pos().getZ();
                if (axis == 0) x = parseInt(t, x);
                else if (axis == 1) y = parseInt(t, y);
                else z = parseInt(t, z);
                robotSetPoint(c, pt, new com.jambonbeurre78.automation.robot.RobotConfig.Point(new BlockPos(x, y, z), p.side(), p.roll()));
            });
        } else if (id >= 300 && id < 310) {
            int pt = id - 300;
            robotSet(c -> {
                var p = robotPoint(c, pt);
                if (p != null) robotSetPoint(c, pt, new RobotConfig.Point(p.pos(), p.side(), parseInt(t, p.roll())));
            });
        } else if (id >= 200 && id < 264) {
            int st = (id - 200) / 4, f = (id - 200) % 4, pr = robotProg;
            robotSet(c -> {
                var step = c.program.steps[pr][st];
                if (f == 1) step.arg = parseInt(t, step.arg);
                else if (f == 2) step.filter = t.trim();
                else if (f == 3) step.count = parseInt(t, step.count);
            });
        }
    }

    private void rfield(GuiGraphics g, int x, int y, int w, int id, String shown, String raw, @Nullable IntConsumer cycle, String tipKey) {
        if (editKind == E_ROBOT && editIndex == id) {
            drawEditField(g, x, y - 1, x + w, true);
            return;
        }
        field(g, x, y, w, shown, TEXT, false, k -> {
            if (cycle != null) cycle.accept(k == 1 ? -1 : 1);
            else startEdit(E_ROBOT, id, raw);
        }, null, List.of(Component.translatable(tipKey)));
    }

    private void drawRobots(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0, x1 = PAL_X1, y0 = PANE_Y0, y1 = INSP_Y1;
        panel(g, x0, y0, x1, y1, tr("nx.mcautomation.project") + " > " + tr("nx.mcautomation.robots"));
        ListTag robots = b.online.getList("Robots", Tag.TAG_COMPOUND);
        int y = y0 + 12;
        if (robots.isEmpty()) {
            int ly = y + 4;
            for (var line : font.split(Component.translatable("nx.mcautomation.no_robot"), x1 - x0 - 12)) {
                g.drawString(font, line, x0 + 6, ly, GREY, false);
                ly += 10;
            }
            return;
        }
        robotSel = Math.max(0, Math.min(robotSel, robots.size() - 1));
        int cx = x0 + 3;
        for (int i = 0; i < robots.size(); i++) {
            CompoundTag d = robots.getCompound(i);
            String n = d.getString("N") + (d.getInt("Slot") >= 0 ? "  #" + (d.getInt("Slot") + 1) : "");
            int w = font.width(n) + 8;
            boolean on = i == robotSel;
            fill(g, cx, y, cx + w, y + 11, on ? SEL : WHITE);
            frame(g, cx, y, cx + w, y + 11, on ? FALSE_C : EDGE);
            text(g, n, cx + 4, y + 2, TEXT);
            final int idx = i;
            hit(cx, y, cx + w, y + 11, k -> { commitEdit(); robotSel = idx; }, null, List.of(Component.translatable("nx.mcautomation.tip.robot_select")));
            cx += w + 3;
        }
        CompoundTag d = robots.getCompound(robotSel);
        var c = new com.jambonbeurre78.automation.robot.RobotConfig();
        c.load(d.getCompound("Cfg"));
        BlockPos base = BlockPos.of(d.getLong("Pos"));
        int st = d.getInt("Status"), code = st >> 8 & 0xFF;
        // live line: state, step, program, held item, energy
        y += 14;
        String state = code != 0 ? tr("nx.mcautomation.robot.fault." + code) : (st & 4) != 0 ? tr("nx.mcautomation.robot.state.done")
                : (st & 16) != 0 ? tr("nx.mcautomation.robot.state.waiting") : (st & 2) != 0 ? tr("nx.mcautomation.robot.state.running") : tr("nx.mcautomation.robot.state.ready");
        text(g, state, x0 + 6, y, code != 0 ? RED : (st & 2) != 0 ? 0xFF108838 : TEXT);
        small(g, tr("nx.mcautomation.robot.step") + " " + d.getInt("Step") + "   " + tr("nx.mcautomation.robot.program") + " " + (d.getInt("Prog") + 1) + "   "
                + (d.getInt("Held") > 0 ? d.getInt("Held") + "x " + d.getString("HeldName") : tr("nx.mcautomation.robot.empty")) + "   " + d.getInt("Energy") + " FE   "
                + (d.getBoolean("Net") ? tr("nx.mcautomation.robot.plc") : tr("nx.mcautomation.robot.local")), x0 + 6 + font.width(state) + 8, y + 1, GREY, false);
        // sub pages
        y += 12;
        String[] tabs = {"setup", "points", "programs", "sequence"};
        int bx = x0 + 4;
        for (int i = 0; i < tabs.length; i++) {
            final int ti = i;
            bx = button(g, bx, y, tr("nx.mcautomation.robot.tab." + tabs[i]), true, robotTab == i, () -> { commitEdit(); robotTab = ti; }, null);
        }
        if (robotTab >= 2) {
            bx += 10;
            for (int i = 0; i < com.jambonbeurre78.automation.robot.RobotProgram.PROGRAMS; i++) {
                final int pi = i;
                bx = button(g, bx, y, "P" + (i + 1), true, robotProg == i, () -> { commitEdit(); robotProg = pi; }, List.of(Component.translatable("nx.mcautomation.tip.robot_prog")));
            }
        }
        y += 16;
        int lx = x0 + 6;
        if (robotTab == 0) {
            int fx = x0 + 90, fw = 90, ry = y;
            String[] labels = {"name", "address", "ticks", "speed", "control"};
            for (int i = 0; i < labels.length; i++) small(g, tr("nx.mcautomation.robot.p." + labels[i]), lx, ry + 12 * i + 1, TEXT, false);
            rfield(g, fx, ry, fw, 0, c.name.isEmpty() ? "(" + d.getString("N") + ")" : c.name, c.name, null, "nx.mcautomation.tip.robot_name");
            rfield(g, fx, ry + 12, fw, 1, c.address == 0 ? tr("nx.mcautomation.drive.auto") : String.valueOf(c.address), String.valueOf(c.address), null, "nx.mcautomation.tip.robot_address");
            rfield(g, fx, ry + 24, fw, 2, c.moveTicks + " t  (" + secs(c.moveTicks) + ")", String.valueOf(c.moveTicks), null, "nx.mcautomation.tip.robot_ticks");
            rfield(g, fx, ry + 36, fw, 3, c.overridePct + " %", String.valueOf(c.overridePct), null, "nx.mcautomation.tip.robot_speed");
            rfield(g, fx, ry + 48, fw, 4, tr("nx.mcautomation.robot.ctrl." + c.control), "", dd -> robotSet(q -> q.control = Math.floorMod(q.control + dd, 2)), "nx.mcautomation.tip.robot_control");
            int ky = ry + 66;
            small(g, tr("nx.mcautomation.robot.keypad"), lx, ky + 1, GREY, false);
            int kx = x0 + 44;
            kx = button(g, kx, ky - 2, tr(d.getBoolean("KRun") ? "nx.mcautomation.robot.stop" : "nx.mcautomation.robot.run"), true, d.getBoolean("KRun"),
                    () -> robotKey(com.jambonbeurre78.automation.robot.RobotPayload.KEY_RUN, d.getBoolean("KRun") ? 0 : 1), List.of(Component.translatable("nx.mcautomation.tip.robot_keyrun")));
            kx = button(g, kx, ky - 2, tr("nx.mcautomation.robot.do_step"), true, false, () -> robotKey(com.jambonbeurre78.automation.robot.RobotPayload.KEY_STEP, 0),
                    List.of(Component.translatable("nx.mcautomation.tip.robot_step")));
            kx = button(g, kx, ky - 2, tr("nx.mcautomation.drive.reset"), true, false, () -> robotKey(com.jambonbeurre78.automation.robot.RobotPayload.KEY_RESET, 0), null);
            kx = button(g, kx, ky - 2, tr("nx.mcautomation.robot.next_prog"), true, false, () -> robotKey(com.jambonbeurre78.automation.robot.RobotPayload.KEY_PROGRAM, d.getInt("Prog") + 1), null);
            button(g, kx, ky - 2, tr("nx.mcautomation.robot.home"), true, (st & 128) != 0, () -> robotKey(com.jambonbeurre78.automation.robot.RobotPayload.KEY_HOME, 0),
                    List.of(Component.translatable("nx.mcautomation.tip.robot_home")));
            int slot = d.getInt("Slot"), py = ky + 16;
            if (slot < 0) {
                small(g, b.online.getInt("NetSlots") <= 0 ? tr("nx.mcautomation.drive.no_card") : tr("nx.mcautomation.drive.no_slot"), lx, py, ORANGE, false);
            } else {
                small(g, tr("nx.mcautomation.drive.process") + "  %QW" + com.jambonbeurre78.automation.drive.DriveBus.qwControl(slot) + " " + tr("nx.mcautomation.drive.w.control")
                        + ", %QW" + com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(slot) + " " + tr("nx.mcautomation.robot.w.override"), lx, py, TEXT, false);
                small(g, "%IW" + com.jambonbeurre78.automation.drive.DriveBus.iwStatus(slot) + " " + tr("nx.mcautomation.drive.w.status")
                        + ", %IW" + com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(slot) + " " + tr("nx.mcautomation.robot.w.step")
                        + ", %IW" + com.jambonbeurre78.automation.drive.DriveBus.iwCurrent(slot) + " " + tr("nx.mcautomation.robot.w.held"), lx, py + 9, TEXT, false);
                button(g, x0 + 250, py - 1, tr("nx.mcautomation.drive.make_tags"), true, false, () -> send(LaptopBlockEntity.ROBOT_TAGS, slot, 0, 0, d.getString("N")),
                        List.of(Component.translatable("nx.mcautomation.tip.robot_tags")));
            }
            small(g, tr("nx.mcautomation.robot.setup_help"), lx, py + 24, GREY, false);
        } else if (robotTab == 1) {
            String[] sides = {"down", "up", "north", "south", "west", "east", "ground"};
            small(g, tr("nx.mcautomation.robot.points_help"), lx, y - 1, GREY, false);
            y += 9;
            for (int i = 0; i <= com.jambonbeurre78.automation.robot.RobotConfig.POINTS; i++) {
                int ry = y + i * 12;
                final int pi = i;
                var p = i < RobotConfig.POINTS ? c.points[i] : c.home;
                small(g, i < RobotConfig.POINTS ? "P" + (i + 1) : tr("nx.mcautomation.robot.home"), lx, ry + 1, i < RobotConfig.POINTS ? TEXT : ORANGE, false);
                String tip = i < RobotConfig.POINTS ? "nx.mcautomation.tip.robot_point" : "nx.mcautomation.tip.robot_home_point";
                rfield(g, x0 + 26, ry, 40, 100 + i * 10, p == null ? "-" : String.valueOf(p.pos().getX()), String.valueOf(p == null ? base.getX() : p.pos().getX()), null, tip);
                rfield(g, x0 + 69, ry, 30, 101 + i * 10, p == null ? "-" : String.valueOf(p.pos().getY()), String.valueOf(p == null ? base.getY() : p.pos().getY()), null, tip);
                rfield(g, x0 + 102, ry, 40, 102 + i * 10, p == null ? "-" : String.valueOf(p.pos().getZ()), String.valueOf(p == null ? base.getZ() : p.pos().getZ()), null, tip);
                rfield(g, x0 + 146, ry, 56, 1000 + i, p == null ? "-" : tr("nx.mcautomation.robot.side." + sides[p.side()]), "",
                        dd -> robotSet(q -> {
                            var pp = robotPoint(q, pi) != null ? robotPoint(q, pi) : new RobotConfig.Point(base, RobotConfig.GROUND);
                            robotSetPoint(q, pi, new RobotConfig.Point(pp.pos(), Math.floorMod(pp.side() + dd, 7), pp.roll()));
                        }), "nx.mcautomation.tip.robot_side");
                if (p != null) {
                    boolean ok = com.jambonbeurre78.automation.robot.RobotModel.byOrdinal(d.getInt("Model")).inReach(base, p.pos());
                    rfield(g, x0 + 206, ry, 28, 300 + i, p.roll() + "\u00b0", String.valueOf(p.roll()), null, "nx.mcautomation.tip.robot_roll");
                    int bx1 = button(g, x0 + 236, ry - 1, "<", true, false, () -> robotSet(q -> robotRoll(q, pi, -90)), List.of(Component.translatable("nx.mcautomation.tip.robot_roll")));
                    bx1 = button(g, bx1 - 1, ry - 1, ">", true, false, () -> robotSet(q -> robotRoll(q, pi, 90)), List.of(Component.translatable("nx.mcautomation.tip.robot_roll")));
                    int bx2 = button(g, bx1 - 1, ry - 1, "x", true, false, () -> robotSet(q -> robotSetPoint(q, pi, null)), List.of(Component.translatable("nx.mcautomation.tip.robot_clear")));
                    small(g, (p.pos().getX() - base.getX()) + ", " + (p.pos().getY() - base.getY()) + ", " + (p.pos().getZ() - base.getZ()) + "  "
                            + tr(ok ? "nx.mcautomation.robot.in_reach" : "nx.mcautomation.robot.out_reach"), bx2 + 4, ry + 1, ok ? 0xFF108838 : RED, false);
                } else if (i == RobotConfig.POINTS) {
                    small(g, tr("nx.mcautomation.robot.home_folded"), x0 + 210, ry + 1, GREY, false);
                }
                if (i == RobotConfig.POINTS)
                    button(g, x0 + 300, ry - 1, tr(c.homeDrop ? "nx.mcautomation.robot.home_drop" : "nx.mcautomation.robot.home_keep"), true, c.homeDrop,
                            () -> robotSet(q -> q.homeDrop = !q.homeDrop), List.of(Component.translatable("nx.mcautomation.tip.robot_home_drop")));
            }
        } else if (robotTab == 3) {
            drawSequence(g, d, c, base, x0, x1, y - 3, y1 - 2, st);
        } else {
            var prog = c.program.steps[robotProg];
            boolean live = d.getInt("Prog") == robotProg;
            for (int i = 0; i < com.jambonbeurre78.automation.robot.RobotProgram.STEPS; i++) {
                int ry = y + i * 10 - 3;
                var sp = prog[i];
                final int si = i;
                boolean cur = live && d.getInt("Pc") == i && (d.getInt("Step") > 0);
                if (cur) fill(g, x0 + 2, ry - 1, x0 + 17, ry + 9, SEL);
                small(g, (cur ? ">" : "") + (i + 1), lx - 2, ry + 1, cur ? TEXT : GREY, false);
                rfield(g, x0 + 20, ry, 76, 1100 + i, tr("nx.mcautomation.robot.op." + sp.op.name().toLowerCase(java.util.Locale.ROOT)), "",
                        dd -> robotSet(q -> {
                            var o = com.jambonbeurre78.automation.robot.RobotProgram.Op.values();
                            var step = q.program.steps[robotProg][si];
                            step.op = o[Math.floorMod(step.op.ordinal() + dd, o.length)];
                            if (step.arg == 0) step.arg = 1;
                            step.clamp();
                        }), "nx.mcautomation.tip.robot_op");
                String arg = switch (sp.op) {
                    case PICK, PLACE, PICK_SKIP -> "P" + sp.arg;
                    case WAIT_INPUT -> "in " + sp.arg;
                    case WAIT_TICKS -> sp.arg + " t";
                    case JUMP -> "-> " + sp.arg;
                    default -> "";
                };
                boolean hasArg = !arg.isEmpty();
                if (hasArg) rfield(g, x0 + 100, ry, 34, 200 + i * 4 + 1, arg, String.valueOf(sp.arg), null, "nx.mcautomation.tip.robot_arg");
                if (sp.op == com.jambonbeurre78.automation.robot.RobotProgram.Op.PICK || sp.op == com.jambonbeurre78.automation.robot.RobotProgram.Op.PICK_SKIP) {
                    rfield(g, x0 + 138, ry, 170, 200 + i * 4 + 2, sp.filter.isEmpty() ? tr("nx.mcautomation.robot.any") : sp.filter, sp.filter, null, "nx.mcautomation.tip.robot_filter");
                    rfield(g, x0 + 312, ry, 34, 200 + i * 4 + 3, sp.count == 0 ? tr("nx.mcautomation.robot.stack") : "x" + sp.count, String.valueOf(sp.count), null, "nx.mcautomation.tip.robot_count");
                }
            }
        }
    }

    // ---- robot programs as a chain of blocks (top to bottom, like a Grafcet / FBD sequence); the same data as the step list
    private int seqSel = -1, seqScroll, seqDragFrom = -1, seqPressX, seqPressY;
    @Nullable
    private RobotProgram.Op seqDragOp;
    private final List<int[]> seqRects = new ArrayList<>();
    private static final RobotProgram.Op[] SEQ_PALETTE = {RobotProgram.Op.PICK, RobotProgram.Op.PICK_SKIP, RobotProgram.Op.PLACE, RobotProgram.Op.WAIT_INPUT,
            RobotProgram.Op.WAIT_TICKS, RobotProgram.Op.HOME, RobotProgram.Op.JUMP, RobotProgram.Op.END};

    @Nullable
    private static RobotConfig.Point robotPoint(RobotConfig c, int i) { return i < RobotConfig.POINTS ? c.points[i] : c.home; }

    /** Turns the tool roll of a point by a step, snapping to a multiple of the step first (a typed 45 goes to 0 / 90). */
    private static void robotRoll(RobotConfig c, int i, int step) {
        var p = robotPoint(c, i);
        if (p == null) return;
        int r = Math.floorMod(Math.floorDiv(p.roll() + 45, 90) * 90 + step, 360);
        robotSetPoint(c, i, new RobotConfig.Point(p.pos(), p.side(), r));
    }

    private static void robotSetPoint(RobotConfig c, int i, @Nullable RobotConfig.Point p) {
        if (i < RobotConfig.POINTS) c.points[i] = p;
        else c.home = p;
    }

    /** The steps of the program being edited (a copy of the robot's config as the page last saw it). */
    @Nullable
    private RobotProgram.Step[] seqSteps() {
        LaptopBlockEntity b = be();
        CompoundTag d = b == null ? null : robotTag(b);
        if (d == null) return null;
        var c = new RobotConfig();
        c.load(d.getCompound("Cfg"));
        return c.program.steps[robotProg];
    }

    private void seqApply(java.util.function.Consumer<RobotProgram.Step[]> f) {
        robotSet(q -> f.accept(q.program.steps[robotProg]));
    }

    private boolean seqMoved() {
        return Math.abs(mxl - seqPressX) + Math.abs(myl - seqPressY) > 4;
    }

    /** Index of the block under the mouse (the empty slot after the last block counts), or -1. */
    private int seqAt(int x, int y) {
        for (int[] r : seqRects) if (x >= r[1] && x < r[3] && y >= r[2] && y < r[4]) return r[0];
        return -1;
    }

    private void seqInsert(RobotProgram.Op op, int at) {
        var st = seqSteps();
        if (st == null || !RobotSequence.canInsert(st)) return;
        int n = RobotSequence.length(st), idx = Math.max(0, Math.min(at, n));
        seqApply(q -> RobotSequence.insert(q, idx, RobotSequence.fresh(op)));
        seqSel = idx;
    }

    /** Mouse released: a block dragged onto another one moves, a palette button dropped on a block inserts above it, a click on the button inserts after the selection. */
    private void seqRelease() {
        var st = seqSteps();
        if (st == null) {
            seqDragFrom = -1;
            seqDragOp = null;
            return;
        }
        int n = RobotSequence.length(st), over = seqAt(mxl, myl);
        if (seqDragOp != null) {
            RobotProgram.Op op = seqDragOp;
            if (!seqMoved()) seqInsert(op, seqSel >= 0 && seqSel < n ? seqSel + 1 : n);
            else if (over >= 0) seqInsert(op, over);
        } else if (seqDragFrom >= 0 && seqMoved() && over >= 0 && over != seqDragFrom && seqDragFrom < n) {
            int to = Math.min(over, n - 1), from = seqDragFrom;
            seqApply(q -> RobotSequence.move(q, from, to));
            seqSel = to;
        }
        seqDragFrom = -1;
        seqDragOp = null;
    }

    private void seqLine(boolean replace, String text) {
        var st = seqSteps();
        var step = RobotSequence.parse(text);
        if (st == null || step == null) return;
        int n = RobotSequence.length(st);
        if (replace && seqSel >= 0 && seqSel < st.length) {
            int at = seqSel;
            seqApply(q -> q[at] = step);
        } else {
            int at = seqSel >= 0 && seqSel < n ? seqSel + 1 : n;
            seqApply(q -> RobotSequence.insert(q, at, step));
            seqSel = Math.min(at, RobotProgram.STEPS - 1);
        }
    }

    private boolean seqActive() {
        return view == V_ROBOTS && robotTab == 3 && editKind == 0 && picker == null && !libOpen;
    }

    /** Keys of the chain: arrows select, Alt + arrows move the block, Delete removes it, Enter edits it as a line of text, Insert adds a line. */
    private boolean seqKey(int key) {
        var st = seqSteps();
        if (st == null) return false;
        int n = RobotSequence.length(st), last = Math.min(RobotProgram.STEPS - 1, n);
        boolean alt = Screen.hasAltDown();
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            int d = key == GLFW.GLFW_KEY_UP ? -1 : 1, to = Math.max(0, Math.min(last, (seqSel < 0 ? (d > 0 ? -1 : last + 1) : seqSel) + d));
            if (alt && seqSel >= 0 && seqSel < n) {
                int from = seqSel, t2 = Math.min(to, n - 1);
                seqApply(q -> RobotSequence.move(q, from, t2));
                seqSel = t2;
            } else seqSel = to;
            return true;
        }
        if ((key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) && seqSel >= 0 && seqSel < n) {
            int at = seqSel;
            seqApply(q -> RobotSequence.delete(q, at));
            seqSel = Math.min(at, Math.max(0, n - 2));
            return true;
        }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && seqSel >= 0 && seqSel <= last) {
            startEdit(E_ROBOT, 5000, seqSel < n ? RobotSequence.text(st[seqSel]) : "");
            return true;
        }
        if (key == GLFW.GLFW_KEY_INSERT) {
            startEdit(E_ROBOT, 5001, "");
            return true;
        }
        return false;
    }

    /** Typing a letter adds a block after the selection (P pick, S pick-skip, L place, I wait input, W wait, J jump, H home, E end); a digit sets its argument. */
    private boolean seqChar(char c) {
        var st = seqSteps();
        if (st == null) return false;
        int n = RobotSequence.length(st);
        RobotProgram.Op op = switch (Character.toLowerCase(c)) {
            case 'p' -> RobotProgram.Op.PICK;
            case 's' -> RobotProgram.Op.PICK_SKIP;
            case 'l' -> RobotProgram.Op.PLACE;
            case 'i' -> RobotProgram.Op.WAIT_INPUT;
            case 'w' -> RobotProgram.Op.WAIT_TICKS;
            case 'j' -> RobotProgram.Op.JUMP;
            case 'h' -> RobotProgram.Op.HOME;
            case 'e' -> RobotProgram.Op.END;
            default -> null;
        };
        if (op != null) {
            seqInsert(op, seqSel >= 0 && seqSel < n ? seqSel + 1 : n);
            return true;
        }
        if (c >= '1' && c <= '9' && seqSel >= 0 && seqSel < n) {
            int at = seqSel, v = c - '0';
            seqApply(q -> {
                q[at].arg = v;
                q[at].clamp();
            });
            return true;
        }
        return false;
    }

    private void drawSequence(GuiGraphics g, CompoundTag d, RobotConfig c, BlockPos base, int x0, int x1, int y, int yEnd, int status) {
        var steps = c.program.steps[robotProg];
        int n = RobotSequence.length(steps);
        seqSel = Math.min(seqSel, Math.min(RobotProgram.STEPS - 1, n));
        int code = status >> 8 & 0xFF;
        // palette: click adds a block after the selection, drag drops it on the chain
        int bx = x0 + 4;
        for (RobotProgram.Op op : SEQ_PALETTE) {
            String label = tr("nx.mcautomation.robot.seq." + RobotSequence.opName(op));
            int w = font.width(label) + 8;
            boolean hv = hover(bx, y, bx + w, y + 12) || seqDragOp == op;
            fill(g, bx, y, bx + w, y + 12, seqBlockColor(op, hv ? 1 : 0));
            frame(g, bx, y, bx + w, y + 12, hv ? 0xFF3A7BC8 : 0xFFB5BEC8);
            text(g, label, bx + 4, y + 2, TEXT);
            final RobotProgram.Op o = op;
            hit(bx, y, bx + w, y + 12, k -> {
                if (k != 0) return;
                seqDragOp = o;
                seqPressX = mxl;
                seqPressY = myl;
            }, null, List.of(Component.translatable("nx.mcautomation.tip.seq.add"), Component.translatable("nx.mcautomation.robot.op." + RobotSequence.opName(op)).withStyle(net.minecraft.ChatFormatting.GRAY)));
            bx += w + 2;
        }
        bx += 6;
        if (seqSel >= 0 && seqSel < n) {
            final int at = seqSel;
            bx = button(g, bx, y, "^", at > 0, false, () -> {
                seqApply(q -> RobotSequence.move(q, at, at - 1));
                seqSel = at - 1;
            }, List.of(Component.translatable("nx.mcautomation.tip.seq.up")));
            bx = button(g, bx, y, "v", at < n - 1, false, () -> {
                seqApply(q -> RobotSequence.move(q, at, at + 1));
                seqSel = at + 1;
            }, List.of(Component.translatable("nx.mcautomation.tip.seq.down")));
            button(g, bx, y, "x", true, false, () -> {
                seqApply(q -> RobotSequence.delete(q, at));
                seqSel = Math.min(at, Math.max(0, n - 2));
            }, List.of(Component.translatable("nx.mcautomation.tip.seq.delete")));
        }
        // live line: held item / fault
        int ya = y + 14, detailH = 30, ye = yEnd - detailH;
        boolean live = d.getInt("Prog") == robotProg;
        int active = live && d.getInt("Step") > 0 ? d.getInt("Pc") : -1;
        String held = d.getInt("Held") > 0 ? d.getInt("Held") + "x " + d.getString("HeldName") : tr("nx.mcautomation.robot.empty");
        String info = (code != 0 ? tr("nx.mcautomation.robot.fault." + code) + "   " : "") + tr("nx.mcautomation.robot.holding") + ": " + held
                + ((status & 128) != 0 ? "   " + tr("nx.mcautomation.robot.at_home") : "");
        small(g, info, x0 + 6, ya, code != 0 ? RED : GREY, false);
        // the chain
        int bh = 11, gap = 3, cy0 = ya + 9, rows = Math.max(1, (ye - cy0 + gap) / (bh + gap));
        int cols = Math.max(2, (x1 - x0 - 8) / 190), cap = rows * cols, shown = Math.min(RobotProgram.STEPS, n + 1);
        if (seqSel >= 0 && seqSel < seqScroll) seqScroll = seqSel;
        if (seqSel >= seqScroll + cap) seqScroll = seqSel - cap + 1;
        seqScroll = Math.max(0, Math.min(seqScroll, Math.max(0, shown - cap)));
        int colW = (x1 - x0 - 8) / cols;
        seqRects.clear();
        int[] bad = new int[RobotProgram.STEPS];
        for (int[] p : RobotSequence.problems(steps)) bad[p[0]] = p[1];
        int jumpTarget = seqSel >= 0 && seqSel < n && steps[seqSel].op == RobotProgram.Op.JUMP ? steps[seqSel].arg - 1 : -1;
        scissor(g, x0, cy0 - 1, x1, ye + 1);
        for (int k = 0; k < cap && seqScroll + k < shown; k++) {
            int idx = seqScroll + k, col = k / rows, row = k % rows;
            int px = x0 + 4 + col * colW, py = cy0 + row * (bh + gap), pw = colW - 6;
            seqRects.add(new int[] {idx, px, py, px + pw, py + bh});
            final int fi = idx;
            hit(px, py, px + pw, py + bh, kb -> {
                commitEdit();
                seqSel = fi;
                if (kb == 0 && fi < n) {
                    seqDragFrom = fi;
                    seqPressX = mxl;
                    seqPressY = myl;
                } else if (kb == 1 && fi <= n) {
                    startEdit(E_ROBOT, 5000, fi < n ? RobotSequence.text(steps[fi]) : "");
                }
            }, null, List.of(Component.translatable("nx.mcautomation.tip.seq.block")));
            if (idx >= n) {   // the free slot after the last block
                frame(g, px, py, px + pw, py + bh, idx == seqSel ? 0xFF3A7BC8 : EDGE);
                small(g, "+ " + tr("nx.mcautomation.robot.seq.add"), px + 5, py + 2, GREY, false);
                continue;
            }
            var st = steps[idx];
            boolean cur = idx == active, sel = idx == seqSel;
            int fillC = seqBlockColor(st.op, 0), frameC = EDGE;
            if (cur) {
                fillC = code != 0 ? 0xFFF6C9C9 : (status & 16) != 0 ? 0xFFFFE0A3 : 0xFFC9F0CF;
                frameC = code != 0 ? RED : (status & 16) != 0 ? ORANGE : TRUE_C;
            }
            if (sel) frameC = FALSE_C;
            if (idx == jumpTarget) frameC = 0xFF8A3FD6;
            fill(g, px, py, px + pw, py + bh, fillC);
            frame(g, px, py, px + pw, py + bh, frameC);
            if (cur || sel) frame(g, px + 1, py + 1, px + pw - 1, py + bh - 1, frameC);
            small(g, String.valueOf(idx + 1), px + 3, py + 2, GREY, false);
            small(g, fit(RobotSequence.text(st), pw - 22), px + 14, py + 2, TEXT, false);
            if (bad[idx] != 0) small(g, "!", px + pw - 6, py + 2, RED, false);
            if (row + 1 < rows && seqScroll + k + 1 < shown && st.op != RobotProgram.Op.END && st.op != RobotProgram.Op.JUMP && idx + 1 < n) {   // the connector to the next block
                fill(g, px + 7, py + bh, px + 8, py + bh + gap, GREY);
                fill(g, px + 6, py + bh + gap - 1, px + 9, py + bh + gap, GREY);
            }
        }
        g.disableScissor();
        // drag feedback
        if (seqDragFrom >= 0 && seqMoved() || seqDragOp != null && seqMoved()) {
            int over = seqAt(mxl, myl);
            for (int[] r : seqRects) if (r[0] == over) frame(g, r[1] - 1, r[2] - 1, r[3] + 1, r[4] + 1, 0xFF3A7BC8);
            String ghost = seqDragOp != null ? tr("nx.mcautomation.robot.seq." + RobotSequence.opName(seqDragOp))
                    : seqDragFrom < n ? RobotSequence.text(steps[seqDragFrom]) : "";
            fill(g, mxl + 4, myl + 4, mxl + 8 + smallWidth(ghost), myl + 14, 0xE0FFFFFF);
            small(g, ghost, mxl + 6, myl + 6, TEXT, false);
        }
        // the details of the selected block: pickers for the point / input / step, filter and count, or the line editor
        int yd = ye + 3;
        if (editKind == E_ROBOT && (editIndex == 5000 || editIndex == 5001)) {
            small(g, tr("nx.mcautomation.robot.seq.line"), x0 + 6, yd, GREY, false);
            drawEditField(g, x0 + 4, yd + 8, x1 - 4, true);
            return;
        }
        if (seqSel < 0 || seqSel >= n) {
            small(g, tr("nx.mcautomation.robot.seq.help"), x0 + 6, yd + 2, GREY, false);
            small(g, tr("nx.mcautomation.robot.seq.keys"), x0 + 6, yd + 11, GREY, false);
            return;
        }
        var sel = steps[seqSel];
        final int at = seqSel;
        int px = x0 + 4;
        switch (sel.op) {
            case PICK, PLACE, PICK_SKIP -> {
                small(g, tr("nx.mcautomation.robot.seq.point"), px, yd + 2, GREY, false);
                px += 40;
                for (int i = 1; i <= RobotConfig.POINTS; i++) {
                    var pt = c.point(i);
                    boolean ok = pt != null && com.jambonbeurre78.automation.robot.RobotModel.byOrdinal(d.getInt("Model")).inReach(base, pt.pos());
                    String lb = "P" + i;
                    int w = font.width(lb) + 6, fi = i;
                    boolean on = sel.arg == i;
                    fill(g, px, yd, px + w, yd + 11, on ? 0xFFB9D6F2 : hover(px, yd, px + w, yd + 11) ? 0xFFDDE9F5 : 0xFFF7F8FA);
                    frame(g, px, yd, px + w, yd + 11, on ? 0xFF3A7BC8 : pt == null ? 0xFFD8A0A0 : ok ? 0xFF7CC08C : 0xFFE0B060);
                    text(g, lb, px + 3, yd + 2, pt == null ? GREY : TEXT);
                    hit(px, yd, px + w, yd + 11, k -> { if (k == 0) seqApply(q -> q[at].arg = fi); }, null,
                            List.of(Component.translatable(pt == null ? "nx.mcautomation.tip.seq.point_free" : ok ? "nx.mcautomation.tip.seq.point_ok" : "nx.mcautomation.tip.seq.point_far", "P" + i)));
                    px += w + 2;
                }
                if (sel.op != RobotProgram.Op.PLACE) {
                    rfield(g, px + 6, yd, 120, 200 + at * 4 + 2, sel.filter.isEmpty() ? tr("nx.mcautomation.robot.any") : sel.filter, sel.filter, null, "nx.mcautomation.tip.robot_filter");
                    rfield(g, px + 130, yd, 34, 200 + at * 4 + 3, sel.count == 0 ? tr("nx.mcautomation.robot.stack") : "x" + sel.count, String.valueOf(sel.count), null, "nx.mcautomation.tip.robot_count");
                }
            }
            case WAIT_INPUT -> {
                small(g, tr("nx.mcautomation.robot.seq.input"), px, yd + 2, GREY, false);
                px += 40;
                for (int i = 1; i <= 4; i++) {
                    String lb = tr("nx.mcautomation.robot.seq.in") + i + "  (" + (11 + i) + ")";
                    int w = font.width(lb) + 6, fi = i;
                    boolean on = sel.arg == i;
                    fill(g, px, yd, px + w, yd + 11, on ? 0xFFB9D6F2 : hover(px, yd, px + w, yd + 11) ? 0xFFDDE9F5 : 0xFFF7F8FA);
                    frame(g, px, yd, px + w, yd + 11, on ? 0xFF3A7BC8 : 0xFFB5BEC8);
                    text(g, lb, px + 3, yd + 2, TEXT);
                    hit(px, yd, px + w, yd + 11, k -> { if (k == 0) seqApply(q -> q[at].arg = fi); }, null, List.of(Component.translatable("nx.mcautomation.tip.seq.input")));
                    px += w + 2;
                }
            }
            case WAIT_TICKS -> {
                small(g, tr("nx.mcautomation.robot.seq.time"), px, yd + 2, GREY, false);
                px += 40;
                for (int v : new int[] {5, 10, 20, 40, 100, 200}) {
                    String lb = v + " t";
                    int w = font.width(lb) + 6;
                    boolean on = sel.arg == v;
                    fill(g, px, yd, px + w, yd + 11, on ? 0xFFB9D6F2 : hover(px, yd, px + w, yd + 11) ? 0xFFDDE9F5 : 0xFFF7F8FA);
                    frame(g, px, yd, px + w, yd + 11, on ? 0xFF3A7BC8 : 0xFFB5BEC8);
                    text(g, lb, px + 3, yd + 2, TEXT);
                    hit(px, yd, px + w, yd + 11, k -> { if (k == 0) seqApply(q -> q[at].arg = v); }, null, null);
                    px += w + 2;
                }
                rfield(g, px + 6, yd, 50, 200 + at * 4 + 1, sel.arg + " t  (" + secs(sel.arg) + ")", String.valueOf(sel.arg), null, "nx.mcautomation.tip.robot_arg");
            }
            case JUMP -> {
                small(g, tr("nx.mcautomation.robot.seq.to"), px, yd + 2, GREY, false);
                px += 40;
                for (int i = 1; i <= RobotProgram.STEPS; i++) {
                    String lb = String.valueOf(i);
                    int w = Math.max(13, font.width(lb) + 6), fi = i;
                    boolean on = sel.arg == i;
                    fill(g, px, yd, px + w, yd + 11, on ? 0xFFB9D6F2 : i > n ? 0xFFEFEFEF : hover(px, yd, px + w, yd + 11) ? 0xFFDDE9F5 : 0xFFF7F8FA);
                    frame(g, px, yd, px + w, yd + 11, on ? 0xFF3A7BC8 : 0xFFB5BEC8);
                    text(g, lb, px + (w - font.width(lb)) / 2, yd + 2, i > n ? GREY : TEXT);
                    hit(px, yd, px + w, yd + 11, k -> { if (k == 0) seqApply(q -> q[at].arg = fi); }, null, List.of(Component.translatable("nx.mcautomation.tip.seq.jump")));
                    px += w + 1;
                }
            }
            case HOME -> small(g, tr("nx.mcautomation.robot.seq.home_help"), px + 2, yd + 2, GREY, false);
            default -> small(g, tr("nx.mcautomation.robot.seq.end_help"), px + 2, yd + 2, GREY, false);
        }
        small(g, tr("nx.mcautomation.robot.seq.keys"), x0 + 6, yd + 14, GREY, false);
    }

    private static int seqBlockColor(RobotProgram.Op op, int hot) {
        int c = switch (op) {
            case PICK, PICK_SKIP, PLACE -> 0xFFE3EEFB;
            case WAIT_INPUT, WAIT_TICKS -> 0xFFFFF3D6;
            case HOME -> 0xFFE4F5E4;
            default -> 0xFFEAEAEA;
        };
        return hot == 0 ? c : 0xFFB9D6F2;
    }

    private boolean hmiEditing() {
        return view == V_HMI && hmiPos != null;
    }

    // ---- SCADA: every PLC of the network, the watched machines, trends and the alarm log (same drawing as the HMI panel)
    private final ProcessView scadaView = new ProcessView();

    private void drawScada(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0 + 2, y0 = PANE_Y0 + 12;
        scadaView.draw(new Canvas.Gui(g), font, b.online.getCompound("Scada"), x0, y0, EX1 - 2 - x0, PANE_Y1 - 2 - y0, true);
        hit(x0, y0, EX1 - 2, PANE_Y1 - 2, null, d -> scadaView.unitScroll -= d, null);
        for (ProcessView.Button bt : scadaView.buttons) {
            hit(bt.x0(), bt.y0(), bt.x1(), bt.y1(), k -> {
                if (bt.op() < 0) scadaView.plcSel = bt.plc();
                else net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                        new com.jambonbeurre78.automation.hmi.HmiPayload(menu.pos, bt.plc(), bt.op(), !bt.on()));
            }, null, null);
        }
    }

    private String fitBig(String t, int px) {
        if (font.width(t) <= px) return t;
        while (t.length() > 1 && font.width(".." + t) > px) t = t.substring(1);
        return ".." + t;
    }

    /** The program shown: the online one while monitoring an identical program, else the offline project. */
    private Plc shown(LaptopBlockEntity b) {
        return monitoring() ? live : b.project;
    }

    private boolean monitoring() {
        return monitor && online && live != null && equal;
    }

    private int netHeight(Plc p, int r) {
        return 12 + noteHeight(p, r) + contentHeight(p, r) + (p.outType[r] == Plc.BOX ? 4 + boxHeight(p, r) : 0);
    }

    /** Height of the contacts / gates of a network (without the notes and without the box under them). */
    private int contentHeight(Plc p, int r) {
        if (!p.isFbd(r)) return 42;
        return Math.max(42, 6 + boxH(fbdSlots(p, r, 0).size()) + 6 + boxH(fbdSlots(p, r, 1).size()) + 6);
    }

    private static int boxH(int n) {
        return 10 + 9 * n;
    }

    /** The input lines of an FBD box: the used cells of the row, then one free slot. */
    private static List<Integer> fbdSlots(Plc p, int r, int row) {
        List<Integer> l = new ArrayList<>();
        int free = -1;
        for (int c = 0; c < p.cols; c++) {
            int i = row * p.cols + c;
            if (Plc.kind(p.contacts[r][i]) != Plc.EMPTY) l.add(i);
            else if (free < 0) free = i;
        }
        if (free >= 0) l.add(free);
        return l;
    }

    private void drawMain(GuiGraphics g, LaptopBlockEntity b) {
        if (stBlock(b) != null) {
            drawSt(g, b);
            return;
        }
        Plc p = shown(b);
        // block header
        fill(g, EX0 + 1, PANE_Y0 + 11, EX1 - 1, NET_Y0 - 1, 0xFFF4F6F8);
        if (monitor && online && live != null && !equal) small(g, tr("nx.mcautomation.differ"), EX0 + 4, PANE_Y0 + 14, ORANGE, false);
        else small(g, tr("nx.mcautomation.block_title"), EX0 + 4, PANE_Y0 + 14, GREY, false);
        if (monitoring()) small(g, tr("nx.mcautomation.monitoring"), EX1 - 4 - smallWidth(tr("nx.mcautomation.monitoring")), PANE_Y0 + 14, TRUE_C, false);
        int total = 0;
        for (int r = 0; r < p.rungs; r++) total += netHeight(p, r);
        int view = PANE_Y1 - 1 - NET_Y0;
        scroll = Math.max(0, Math.min(scroll, total - view));
        hit(EX0 + 1, NET_Y0, EX1 - 1, PANE_Y1 - 1, null, d -> scroll -= d * 18, null);
        scissor(g, EX0 + 1, NET_Y0, EX1 - 1, PANE_Y1 - 1);
        int y = NET_Y0 - scroll;
        int hitsBefore = hits.size();
        for (int r = 0; r < p.rungs; r++) {
            int h = netHeight(p, r);
            if (y + h > NET_Y0 && y < PANE_Y1) drawNetwork(g, b, p, r, y);
            y += h;
        }
        g.disableScissor();
        // drop the areas scrolled out of the editor
        for (int i = hits.size() - 1; i >= hitsBefore; i--) {
            Hit h = hits.get(i);
            if (h.y1 <= NET_Y0 || h.y0 >= PANE_Y1 - 1) hits.remove(i);
            else if (h.y0 < NET_Y0 || h.y1 > PANE_Y1 - 1)
                hits.set(i, new Hit(h.x0, Math.max(h.y0, NET_Y0), h.x1, Math.min(h.y1, PANE_Y1 - 1), h.click, h.wheel, h.tip));
        }
        // scrollbar
        if (total > view) {
            int bh = Math.max(10, view * view / total);
            int by = NET_Y0 + (view - bh) * scroll / Math.max(1, total - view);
            fill(g, EX1 - 4, by, EX1 - 2, by + bh, 0xFFA9B4BF);
        }
    }

    private void drawNetwork(GuiGraphics g, LaptopBlockEntity b, Plc p, int r, int y) {
        // header: "Network n: title", language, clear
        fill(g, EX0 + 1, y, EX1 - 1, y + 11, NET_HEAD);
        String head = Component.translatable("nx.mcautomation.network", r + 1).getString() + ": ";
        text(g, head, EX0 + 4, y + 2, TEXT);
        int tx = EX0 + 4 + font.width(head);
        if (editKind == E_TITLE && editIndex == r) drawEditField(g, tx, y + 1, EX1 - 60);
        else {
            String t = p.titles[r].isEmpty() ? tr("nx.mcautomation.no_title") : p.titles[r];
            text(g, fitBig(t, EX1 - 64 - tx).replace("..", ""), tx, y + 2, p.titles[r].isEmpty() ? 0xFF9AA4AE : TEXT);
            hit(tx, y, EX1 - 60, y + 11, k -> startEdit(E_TITLE, r, b.project.titles[r]), null,
                    List.of(Component.translatable("nx.mcautomation.tip.title")));
        }
        boolean fbd = p.isFbd(r);
        int lx = EX1 - 56;
        for (int l = 0; l < 2; l++) {
            boolean on = (l == 1) == fbd;
            int x0 = lx + l * 22;
            fill(g, x0, y + 1, x0 + 21, y + 10, on ? 0xFF3A7BC8 : 0xFFF7F8FA);
            frame(g, x0, y + 1, x0 + 21, y + 10, 0xFFB5BEC8);
            small(g, l == 0 ? "LAD" : "FBD", x0 + 11, y + 3, on ? WHITE : TEXT, true);
            final int lang = l;
            hit(x0, y + 1, x0 + 21, y + 10, k -> send(LaptopBlockEntity.LANG, r, 0, lang), null, null);
        }
        fill(g, EX1 - 11, y + 1, EX1 - 3, y + 10, 0xFFF3D6D6);
        small(g, "x", EX1 - 7, y + 3, RED, true);
        hit(EX1 - 11, y + 1, EX1 - 3, y + 10, k -> send(LaptopBlockEntity.CLEAR_NET, r, 0, 0), null,
                List.of(Component.translatable("nx.mcautomation.tip.clear")));
        int cy = drawNotes(g, b, p, r, y + 12);
        if (fbd) drawFbd(g, b, p, r, cy);
        else drawLad(g, b, p, r, cy);
    }

    private boolean mon() {
        return monitoring() && live.running;
    }

    private void wire(GuiGraphics g, int x0, int x1, int y, boolean power, boolean mon) {
        int a = Math.min(x0, x1), z = Math.max(x0, x1);
        if (!mon) {
            fill(g, a, y, z, y + 1, INK);
            return;
        }
        if (power) fill(g, a, y, z, y + 2, TRUE_C);
        else for (int x = a; x < z; x += 4) fill(g, x, y, Math.min(z, x + 2), y + 1, FALSE_C);
    }

    private void vwire(GuiGraphics g, int x, int y0, int y1, boolean power, boolean mon) {
        int a = Math.min(y0, y1), z = Math.max(y0, y1);
        if (!mon) {
            fill(g, x, a, x + 1, z + 1, INK);
            return;
        }
        if (power) fill(g, x, a, x + 2, z + 1, TRUE_C);
        else for (int y = a; y <= z; y += 4) fill(g, x, y, x + 1, Math.min(z + 1, y + 2), FALSE_C);
    }

    private boolean selected(int r, int cell) {
        return selNet == r && selCell == cell;
    }

    // ---- LAD
    private static final int CELL_W = 30;

    private void drawLad(GuiGraphics g, LaptopBlockEntity b, Plc p, int r, int y) {
        boolean mon = mon();
        int x0 = EX0 + 6;
        int rowY0 = y + 14, rowY1 = y + 34;
        fill(g, x0, y + 2, x0 + 2, y + 40, mon ? TRUE_C : INK);
        boolean usedB = p.rowUsed(r, 1);
        int outX = x0 + 6 + p.cols * CELL_W;
        for (int row = 0; row < 2; row++) {
            int ry = row == 0 ? rowY0 : rowY1;
            boolean pw = true;
            int cx = x0 + 2;
            for (int c = 0; c < p.cols; c++) {
                int idx = row * p.cols + c;
                int cell = p.contacts[r][idx];
                int sx = x0 + 6 + c * CELL_W;
                int k = Plc.kind(cell);
                boolean ghost = row == 1 && !usedB;
                if (!ghost) wire(g, cx, sx + 10, ry, pw, mon);
                if (k == Plc.EMPTY) {
                    if (!ghost) wire(g, sx + 10, sx + 20, ry, pw, mon);
                    else fill(g, sx + 10, ry, sx + 20, ry + 1, 0xFFE1E5E9);
                } else {
                    boolean closed = mon && p.closed(cell);
                    if (closed) fill(g, sx + 11, ry - 4, sx + 19, ry + 5, 0xFFC8F0D2);
                    fill(g, sx + 10, ry - 4, sx + 11, ry + 5, INK);
                    fill(g, sx + 19, ry - 4, sx + 20, ry + 5, INK);
                    if (k == Plc.NC) for (int d = 0; d < 7; d++) fill(g, sx + 12 + d, ry + 3 - d, sx + 13 + d, ry + 4 - d, INK);
                    if (k == Plc.POS || k == Plc.NEG) small(g, k == Plc.POS ? "P" : "N", sx + 15, ry - 2, INK, true);
                    int op = Plc.op(cell);
                    label(g, addr(p, op), sx + 15, ry - 12, CELL_W - 1, mon && p.bit(op) ? TRUE_C : TEXT);
                    pw = pw && p.closed(cell);
                }
                if (selected(r, idx)) frame(g, sx + 1, ry - 13, sx + CELL_W - 1, ry + 7, 0xFF3A7BC8);
                final int fi = idx;
                hit(sx, ry - 13, sx + CELL_W, ry + 7, k2 -> clickContact(b, r, fi, k2), d -> wheelContact(b, r, fi, d),
                        k == Plc.EMPTY ? List.of(Component.translatable("nx.mcautomation.tip.empty")) : opTip(b.project, Plc.op(cell)));
                cx = sx + 20;
            }
            if (!(row == 1 && !usedB)) {
                wire(g, cx, outX, ry, pw && (mon), mon);
                if (row == 1) {
                    vwire(g, x0 + 2, rowY0, ry, true, mon);
                    vwire(g, outX, rowY0, ry, mon && pw, mon);
                }
            }
        }
        drawOutput(g, b, p, r, outX, rowY0, mon && p.rungPower(r), false);
        if (p.outType[r] == Plc.BOX) drawBoxArea(g, b, p, r, outX, rowY0, y + 44, mon && p.rungPower(r));
    }

    /** The output instruction (LAD coil or box, FBD assignment box) at (x, y = signal line). */
    private void drawOutput(GuiGraphics g, LaptopBlockEntity b, Plc p, int r, int x, int y, boolean power, boolean fbd) {
        boolean mon = mon();
        int t = p.outType[r];
        int op = p.outOp[r];
        int x1 = EX1 - 8;
        Runnable presetHit = null;   // the PT / PV field is registered after the cell: the last hit under the mouse wins
        if (t == Plc.BOX) {
            // the box itself is drawn under the contacts (drawBoxArea)
            wire(g, x, x + 6, y, power, mon);
            small(g, "v", x + 10, y - 3, mon && power ? TRUE_C : GREY, true);
            return;
        }
        if (t == Plc.NONE) {
            wire(g, x, x + 6, y, power, mon);
            fill(g, x + 6, y - 4, x + 30, y + 5, 0xFFF3F5F7);
            frame(g, x + 6, y - 4, x + 30, y + 5, 0xFFCBD2D9);
            small(g, "??", x + 18, y - 2, GREY, true);
        } else if (t <= Plc.RESET) {
            wire(g, x, x + 8, y, power, mon);
            boolean on = mon && p.bit(op);
            if (fbd) {
                fill(g, x + 8, y - 5, x + 28, y + 6, on ? 0xFFC8F0D2 : WHITE);
                frame(g, x + 8, y - 5, x + 28, y + 6, INK);
                small(g, t == Plc.COIL ? "=" : t == Plc.SET ? "S" : "R", x + 18, y - 2, INK, true);
            } else {
                if (on) fill(g, x + 10, y - 4, x + 26, y + 5, 0xFFC8F0D2);
                text(g, "(", x + 8, y - 4, INK);
                text(g, ")", x + 25, y - 4, INK);
                if (t != Plc.COIL) small(g, t == Plc.SET ? "S" : "R", x + 18, y - 2, INK, true);
                wire(g, x + 30, x1, y, power, mon);
                fill(g, x1, y - 10, x1 + 2, y + 26, mon ? TRUE_C : INK);
            }
            label(g, addr(p, op), x + 18, y - 12, 46, on ? TRUE_C : TEXT);
        } else {
            wire(g, x, x + 6, y, power, mon);
            int bx = x + 6, bw = 44;
            boolean q = mon && p.bit(op);
            fill(g, bx, y - 8, bx + bw, y + 22, power && mon ? 0xFFE3F6E7 : WHITE);
            frame(g, bx, y - 8, bx + bw, y + 22, INK);
            small(g, Plc.OUT_NAME[t], bx + bw / 2, y - 6, INK, true);
            small(g, fit(t == Plc.CALL ? p.blockName(op) : t == Plc.BOX ? p.boxes[r] : addr(p, op), 46), bx + bw / 2, y - 15, q ? TRUE_C : TEXT, true);
            int i = Operand.index(op);
            if (t == Plc.TON || t == Plc.TOF || t == Plc.TP) {
                small(g, "IN", bx + 2, y + 1, GREY, false);
                // PT like TIA: click it and type a duration (T#5s, 2s, 1500ms, T#1m30s) or the name of a Time tag
                if (editKind == E_PRESET && editIndex == r) drawEditField(g, bx + 1, y + 6, bx + bw - 1);
                else small(g, fit(presetText(p, r, true), bw - 4), bx + 2, y + 8, 0xFF2B4A5E, false);
                if (mon) small(g, fit("ET " + com.jambonbeurre78.automation.iec.IecTime.format(p.timerEt[Math.min(i, 15)]), bw - 4), bx + 2, y + 15, TRUE_C, false);
                else if (p.preset[r] < 0) small(g, fit("= " + com.jambonbeurre78.automation.iec.IecTime.format(p.presetNow(r)), bw - 4), bx + 2, y + 15, GREY, false);
                small(g, "Q", bx + bw - 6, y + 1, q ? TRUE_C : GREY, false);
                presetHit = () -> hit(bx, y + 6, bx + bw, y + 14, k -> startEdit(E_PRESET, r, presetEditText(b.project, r)), null,
                        List.of(Component.translatable("nx.mcautomation.tip.preset_time")));
            } else if (t == Plc.CTU || t == Plc.CTD) {
                small(g, t == Plc.CTD ? "CD" : "CU", bx + 2, y + 1, GREY, false);
                if (editKind == E_PRESET && editIndex == r) drawEditField(g, bx + 1, y + 6, bx + bw - 1);
                else small(g, fit(presetText(p, r, false), bw - 4), bx + 2, y + 8, 0xFF2B4A5E, false);
                if (mon) small(g, "CV " + p.counter[Math.min(i, 7)], bx + 2, y + 15, TRUE_C, false);
                else if (p.preset[r] < 0) small(g, fit("= " + p.presetNow(r), bw - 4), bx + 2, y + 15, GREY, false);
                small(g, "Q", bx + bw - 6, y + 1, q ? TRUE_C : GREY, false);
                presetHit = () -> hit(bx, y + 6, bx + bw, y + 14, k -> startEdit(E_PRESET, r, presetEditText(b.project, r)), null,
                        List.of(Component.translatable("nx.mcautomation.tip.preset_count")));
            } else if (t == Plc.BOX) {
                small(g, "EN", bx + 2, y + 1, GREY, false);
                String code = p.boxes[r];
                small(g, fit(code, bw - 4), bx + 2, y + 8, 0xFF2B4A5E, false);
                if (code.length() > 10) small(g, fit(code.substring(Math.min(code.length(), 9)), bw - 4), bx + 2, y + 15, 0xFF2B4A5E, false);
            } else {
                small(g, "R", bx + 2, y + 1, GREY, false);
            }
        }
        if (selected(r, 12)) frame(g, x + 2, y - 16, x + 54, y + 24, 0xFF3A7BC8);
        hit(x + 2, y - 16, x + 54, y + 24, k -> clickOutput(b, r, k), d -> wheelOutput(b, r, d),
                t == Plc.NONE ? List.of(Component.translatable("nx.mcautomation.tip.output")) : t == Plc.BOX
                        ? List.of(Component.translatable("nx.mcautomation.tip.box"), Component.literal(p.boxes[r]).withStyle(net.minecraft.ChatFormatting.GRAY)) : opTip(b.project, op));
        if (presetHit != null) presetHit.run();
    }

    /** "PT T#5s" / "PV 5", or "PT "Delay"" when a tag holds the preset. */
    private static String presetText(Plc p, int r, boolean timer) {
        int v = p.preset[r];
        String label = timer ? "PT " : "PV ";
        if (v < 0) return label + addr(p, Plc.presetOp(v));
        return label + (timer ? com.jambonbeurre78.automation.iec.IecTime.format(v) : Integer.toString(v));
    }

    /** What the PT / PV field starts with: the constant as typed in TIA (T#5s, 5) or the name of the bound tag. */
    private static String presetEditText(Plc p, int r) {
        int v = p.preset[r];
        boolean timer = p.outType[r] != Plc.CTU && p.outType[r] != Plc.CTD;
        if (v < 0) {
            int op = Plc.presetOp(v);
            String n = p.tagName(op);
            return n.isEmpty() ? Operand.address(op) : n;
        }
        return timer ? com.jambonbeurre78.automation.iec.IecTime.format(v) : Integer.toString(v);
    }

    /** The numeric cell a PT / PV field names: a tag of the table (Delay, "Delay") or an address (%MD10, %MW3, MW3); null when it is none. */
    @Nullable
    static Integer presetOperand(Plc p, String text) {
        String t = text.trim();
        if (t.length() > 1 && t.startsWith("\"") && t.endsWith("\"")) t = t.substring(1, t.length() - 1).trim();
        if (t.isEmpty()) return null;
        Integer op = p.findTag(t);
        if (op == null) {
            for (var ty : new com.jambonbeurre78.automation.plc.TagType[]{com.jambonbeurre78.automation.plc.TagType.TIME, com.jambonbeurre78.automation.plc.TagType.INT}) {
                int o = ty.parseAddress(t);
                if (o >= 0) {
                    op = o;
                    break;
                }
            }
        }
        if (op == null) {
            int o = Plc.parseAddress(t.toUpperCase(java.util.Locale.ROOT));
            if (o >= 0) op = o;
        }
        return op != null && Operand.valid(op) && Operand.numeric(op) ? op : null;
    }

    /** The PRESET value a PT / PV text means (ticks, counts, or a bound tag as Plc.presetBind), null when it means nothing. */
    @Nullable
    static Integer presetValue(Plc p, String text, boolean timer) {
        int v = timer ? com.jambonbeurre78.automation.iec.IecTime.parse(text) : parseCount(text);
        if (v >= 0) return Math.min(v, timer ? Plc.MAX_PT : Plc.MAX_PV);
        Integer op = presetOperand(p, text);
        return op == null ? null : Plc.presetBind(op);
    }

    private static String secs(int ticks) {
        return String.format(java.util.Locale.ROOT, "%.1fs", ticks / 20f);
    }

    // ---- FBD
    private void drawFbd(GuiGraphics g, LaptopBlockEntity b, Plc p, int r, int y) {
        boolean mon = mon();
        int lx = EX0 + 4;
        int bx0 = EX0 + 54, bx1 = bx0 + 26;
        int topA = y + 6;
        List<Integer> sa = fbdSlots(p, r, 0), sb = fbdSlots(p, r, 1);
        int topB = topA + boxH(sa.size()) + 6;
        int outA = drawGateBox(g, b, p, r, 0, sa, lx, bx0, bx1, topA, mon);
        int outB = drawGateBox(g, b, p, r, 1, sb, lx, bx0, bx1, topB, mon);
        boolean ua = p.rowUsed(r, 0), ub = p.rowUsed(r, 1);
        boolean va = mon && ua && p.rowValue(r, 0), vb = mon && ub && p.rowValue(r, 1);
        int cx0 = bx1 + 18, cx1 = cx0 + 24;
        int outY;
        boolean power = mon && p.rungPower(r);
        if (ua && ub) {
            // joining box
            int cTop = outA - 6, cBot = outB + 6;
            wire(g, bx1, cx0, outA, va, mon);
            wire(g, bx1, cx0, outB, vb, mon);
            fill(g, cx0, cTop, cx1, cBot, power ? 0xFFE3F6E7 : WHITE);
            frame(g, cx0, cTop, cx1, cBot, INK);
            small(g, Plc.GATE_NAME[p.gate(r, 2)], (cx0 + cx1) / 2f, cTop + 2, INK, true);
            boxHit(b, r, 2, cx0, cTop, cx1, cBot);
            outY = (outA + outB) / 2;
            wire(g, cx1, cx1 + 8, outY, power, mon);
            drawOutput(g, b, p, r, cx1 + 8, outY, power, true);
        } else {
            outY = ub ? outB : outA;
            wire(g, bx1, cx1 + 8, outY, power, mon);
            drawOutput(g, b, p, r, cx1 + 8, outY, power, true);
        }
        if (p.outType[r] == Plc.BOX) drawBoxArea(g, b, p, r, cx1 + 8, outY, y + contentHeight(p, r) + 2, power);
    }

    /** One gate box with its input lines; returns the y of its output. */
    private int drawGateBox(GuiGraphics g, LaptopBlockEntity b, Plc p, int r, int row, List<Integer> slots, int lx, int bx0, int bx1, int top, boolean mon) {
        int h = boxH(slots.size());
        boolean used = p.rowUsed(r, row);
        boolean val = mon && used && p.rowValue(r, row);
        fill(g, bx0, top, bx1, top + h, val ? 0xFFE3F6E7 : used ? WHITE : 0xFFF6F7F9);
        frame(g, bx0, top, bx1, top + h, used ? INK : 0xFFB9C1C9);
        small(g, Plc.GATE_NAME[p.gate(r, row)], (bx0 + bx1) / 2f, top + 2, used ? INK : GREY, true);
        boxHit(b, r, row, bx0, top, bx1, top + 9);
        for (int i = 0; i < slots.size(); i++) {
            int idx = slots.get(i);
            int cell = p.contacts[r][idx];
            int ly = top + 12 + i * 9;
            int k = Plc.kind(cell);
            if (k == Plc.EMPTY) {
                String t = "<??.?>";
                small(g, t, bx0 - 10 - smallWidth(t), ly - 3, 0xFFB0B8C0, false);
                fill(g, bx0 - 9, ly, bx0, ly + 1, 0xFFC5CCD3);
            } else {
                int op = Plc.op(cell);
                boolean bit = mon && p.bit(op);
                boolean in = mon && p.closed(cell);
                String label = fit(addr(p, op), bx0 - lx - 12);
                small(g, label, bx0 - 10 - smallWidth(label), ly - 3, bit ? TRUE_C : TEXT, false);
                wire(g, bx0 - 9, bx0, ly, in, mon);
                if (k == Plc.NC) {
                    frame(g, bx0 - 3, ly - 1, bx0 + 1, ly + 3, INK);
                    fill(g, bx0 - 2, ly, bx0, ly + 2, WHITE);
                }
            }
            if (selected(r, idx)) frame(g, lx - 1, ly - 5, bx0 + 2, ly + 5, 0xFF3A7BC8);
            final int fi = idx;
            hit(lx - 1, ly - 5, bx0 + 2, ly + 5, kk -> {
                // a click on the input stub flips the negation
                if (kk == 0 && tool == T_NONE && mxl >= bx0 - 9 && Plc.kind(b.project.contacts[r][fi]) != Plc.EMPTY) {
                    int c = b.project.contacts[r][fi];
                    send(LaptopBlockEntity.CONTACT, r, fi, Plc.cell(Plc.kind(c) == Plc.NO ? Plc.NC : Plc.NO, Plc.op(c)));
                } else clickContact(b, r, fi, kk);
            }, d -> wheelContact(b, r, fi, d), k == Plc.EMPTY ? List.of(Component.translatable("nx.mcautomation.tip.empty_fbd")) : fbdTip(b.project, Plc.op(cell)));
        }
        int outY = top + h / 2;
        return outY;
    }

    private List<Component> fbdTip(Plc p, int op) {
        List<Component> l = opTip(p, op);
        l.add(Component.translatable("nx.mcautomation.tip.negate").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        return l;
    }

    private void boxHit(LaptopBlockEntity b, int r, int which, int x0, int y0, int x1, int y1) {
        hit(x0, y0, x1, y1, k -> {
            int gate;
            if (tool >= T_AND) gate = tool - T_AND;
            else gate = (b.project.gate(r, which) + (k == 1 ? 2 : 1)) % 3;
            send(LaptopBlockEntity.GATE, r, which, gate);
        }, null, List.of(Component.translatable("nx.mcautomation.tip.gate")));
    }

    // ---- boxes: standard blocks, functions and the program's own blocks as LAD / FBD boxes with named, typed pins
    private static final int E_NOTE = 10, E_COND = 11, E_PIN = 12;
    private static final int BOX_PIN_H = 9;

    /** A box as the editor reads it: its entry in the library (null when unknown), its pins, and the text it came from. */
    private record BoxView(@Nullable com.jambonbeurre78.automation.iec.BlockCatalog.Entry entry, com.jambonbeurre78.automation.iec.BoxCall call) {}

    private List<com.jambonbeurre78.automation.iec.BlockCatalog.Entry> userEntries = List.of();
    private int userKey = Integer.MIN_VALUE;

    /** The function blocks and functions the program defines in its Structured Text blocks (cached until they change). */
    private List<com.jambonbeurre78.automation.iec.BlockCatalog.Entry> userBlocks(Plc p) {
        List<String> lib = p.stBridge().library();
        int key = lib.hashCode();
        if (key != userKey) {
            userKey = key;
            userEntries = com.jambonbeurre78.automation.iec.BlockCatalog.user(lib);
        }
        return userEntries;
    }

    @Nullable
    private com.jambonbeurre78.automation.iec.BlockCatalog.Entry entryFor(Plc p, String type) {
        for (var e : userBlocks(p)) if (e.name().equalsIgnoreCase(type)) return e;
        return com.jambonbeurre78.automation.iec.BlockCatalog.find(type);
    }

    /** The box of a text, or null when it is free Structured Text (several statements, positional arguments ...). */
    @Nullable
    private BoxView parseBox(Plc p, String text, boolean cond) {
        var c = com.jambonbeurre78.automation.iec.BoxCall.parse(text, cond, null);
        if (c == null && text.toUpperCase(java.util.Locale.ROOT).contains("MUX"))
            c = com.jambonbeurre78.automation.iec.BoxCall.parse(text, cond, com.jambonbeurre78.automation.iec.BlockCatalog.find("MUX"));
        if (c == null) return null;
        var e = entryFor(p, c.type);
        if (com.jambonbeurre78.automation.iec.BlockCatalog.positional(c.type)) {
            var c2 = com.jambonbeurre78.automation.iec.BoxCall.parse(text, cond, e);
            if (c2 != null) c = c2;
        }
        return new BoxView(e, c);
    }

    /** One row of a box: an input pin ('N'), an output pin ('O'), the result of a function ('R') or the instance name ('I'). */
    private record PinRow(char kind, String name, String type, String value) {}

    private List<PinRow> pinRows(BoxView v, boolean withInstance) {
        List<PinRow> rows = new ArrayList<>();
        var c = v.call();
        var e = v.entry();
        boolean fb = e != null ? e.kind() == com.jambonbeurre78.automation.iec.BlockCatalog.Kind.FB : !c.instance.isEmpty() || !c.out.isEmpty();
        if (withInstance && fb) rows.add(new PinRow('I', "instance", "", c.instance));
        java.util.LinkedHashSet<String> done = new java.util.LinkedHashSet<>();
        if (e != null) for (var pin : e.pins()) if (!pin.out()) {
            rows.add(new PinRow('N', pin.name(), pin.type(), c.in.getOrDefault(pin.name(), "")));
            done.add(pin.name());
        }
        for (var en : c.in.entrySet()) if (!done.contains(en.getKey())) {
            String t = e != null && !e.inputs().isEmpty() ? e.inputs().get(e.inputs().size() - 1).type() : "";
            rows.add(new PinRow('N', en.getKey(), t, en.getValue()));
        }
        done.clear();
        if (e != null) for (var pin : e.pins()) if (pin.out()) {
            if (fb) rows.add(new PinRow('O', pin.name(), pin.type(), c.out.getOrDefault(pin.name(), "")));
            else if (!c.cond) rows.add(new PinRow('R', pin.name(), pin.type(), c.target));
            done.add(pin.name());
        }
        for (var en : c.out.entrySet()) if (!done.contains(en.getKey())) rows.add(new PinRow('O', en.getKey(), "", en.getValue()));
        if (e == null && !fb && !c.cond) rows.add(new PinRow('R', "OUT", "", c.target));
        return rows;
    }

    /** The live value of a pin (monitoring): from the instance of a function block, else the expression evaluated now. */
    private String pinLive(Plc p, BoxView v, java.util.Map<String, String> vals, PinRow r) {
        var c = v.call();
        if (!c.instance.isEmpty() && r.kind() != 'R' && !r.name().isEmpty()) {
            String s = vals.get((c.instance + "." + r.name()).toUpperCase(java.util.Locale.ROOT));
            if (s != null) return s;
        }
        if (r.kind() == 'I' || r.value().isBlank()) return "";
        return p.evalPin(r.value(), r.type());
    }

    private int boxRowsCount(BoxView v) {
        int in = 0, out = 0;
        for (PinRow r : pinRows(v, false)) {
            if (r.kind() == 'N') in++;
            else out++;
        }
        return Math.max(in, Math.max(out, 1));
    }

    /** Height of the box drawn under the contacts of a BOX network. */
    private int boxHeight(Plc p, int r) {
        BoxView v = parseBox(p, p.boxes[r], false);
        return v == null ? 22 : 12 + BOX_PIN_H * (1 + boxRowsCount(v)) + 3;
    }

    /** Power (green) / no power (blue dashes) for a wire of the box area, like every other wire. */
    private void boxWires(GuiGraphics g, int feedX, int feedY, int bx0, int enY, int topY, boolean power, boolean mon) {
        // feed: from the end of the contacts down to the top of the box, left, down, then into EN
        int xl = bx0 - 7;
        vwire(g, feedX, feedY, topY, power, mon);
        wire(g, xl, feedX, topY, power, mon);
        vwire(g, xl, topY, enY, power, mon);
        wire(g, xl, bx0, enY, power, mon);
    }

    /** The box of a BOX network under its contacts: named pins left (inputs) and right (outputs), values while monitoring. */
    private void drawBoxArea(GuiGraphics g, LaptopBlockEntity b, Plc p, int r, int feedX, int feedY, int top, boolean power) {
        boolean mon = mon();
        int bx0 = EX0 + 14, bx1 = EX1 - 14, mid = (bx0 + bx1) / 2;
        BoxView v = parseBox(p, p.boxes[r], false);
        int h = boxHeight(p, r);
        int boxTop = top + 3;
        fill(g, bx0, boxTop, bx1, boxTop + h, power && mon ? 0xFFE9F7EC : WHITE);
        frame(g, bx0, boxTop, bx1, boxTop + h, INK);
        final int rr = r;
        if (v == null) {
            // free Structured Text
            boxWires(g, feedX, feedY, bx0, boxTop + 15, top, power, mon);
            small(g, "EN", bx0 + 3, boxTop + 12, GREY, false);
            small(g, "ST", bx0 + 3, boxTop + 3, 0xFF2B4A5E, false);
            small(g, fit(p.boxes[r].isBlank() ? tr("nx.mcautomation.box.empty") : p.boxes[r], bx1 - bx0 - 24), bx0 + 16, boxTop + 3, TEXT, false);
            hit(bx0, boxTop, bx1, boxTop + h, k -> clickBox(b, rr, k, -1), null, List.of(Component.translatable("nx.mcautomation.tip.box")));
            if (selected(r, 12)) frame(g, bx0 - 1, boxTop - 1, bx1 + 1, boxTop + h + 1, 0xFF3A7BC8);
            return;
        }
        var e = v.entry();
        var vals = mon ? p.boxValues(p.active, r) : java.util.Map.<String, String>of();
        // title: block name, instance, short description
        fill(g, bx0 + 1, boxTop + 1, bx1 - 1, boxTop + 10, 0xFFE4E9EE);
        String title = v.call().type + (v.call().instance.isEmpty() ? "" : "   " + v.call().instance);
        small(g, title, bx0 + 4, boxTop + 3, TEXT, false);
        if (e != null) small(g, fit(e.doc(), bx1 - bx0 - 12 - smallWidth(title) - 8), bx1 - 4 - smallWidth(fit(e.doc(), bx1 - bx0 - 12 - smallWidth(title) - 8)), boxTop + 3, GREY, false);
        // EN / ENO
        int enY = boxTop + 10 + BOX_PIN_H / 2 + 1;
        boxWires(g, feedX, feedY, bx0, enY, top, power, mon);
        small(g, "EN", bx0 + 3, boxTop + 11, GREY, false);
        small(g, "ENO", bx1 - 3 - smallWidth("ENO"), boxTop + 11, GREY, false);
        wire(g, bx1, EX1 - 8, enY, power, mon);
        fill(g, EX1 - 8, enY - 6, EX1 - 6, enY + 20, mon ? TRUE_C : INK);
        List<PinRow> rows = pinRows(v, false);
        int rowOff = pinRows(v, true).size() - rows.size();
        int ni = 0, no = 0;
        for (int ri = 0; ri < rows.size(); ri++) {
            PinRow row = rows.get(ri);
            boolean in = row.kind() == 'N';
            int idx = in ? ni++ : no++;
            int ry = boxTop + 10 + BOX_PIN_H * (1 + idx) + 1;
            int x0 = in ? bx0 : mid, x1 = in ? mid : bx1;
            String live = mon ? pinLive(p, v, vals, row) : "";
            boolean on = live.equals("TRUE");
            String name = row.name();
            int nw = 34;
            if (in) {
                small(g, name, x0 + 3, ry, 0xFF4A5560, false);
                String val = row.value().isBlank() ? "-" : row.value();
                small(g, fit(val, x1 - x0 - nw - 4 - (live.isEmpty() ? 0 : smallWidth(live) + 4)), x0 + 3 + nw, ry, row.value().isBlank() ? 0xFFB0B8C0 : TEXT, false);
                if (!live.isEmpty()) small(g, live, x1 - 3 - smallWidth(live), ry, on ? TRUE_C : live.equals("FALSE") ? FALSE_C : 0xFF8A4B00, false);
            } else {
                small(g, name, x1 - 3 - smallWidth(name), ry, 0xFF4A5560, false);
                String val = row.value().isBlank() ? "-" : row.value();
                small(g, fit(val, x1 - x0 - nw - 4 - (live.isEmpty() ? 0 : smallWidth(live) + 4)), x0 + 4 + (live.isEmpty() ? 0 : smallWidth(live) + 4), ry, row.value().isBlank() ? 0xFFB0B8C0 : TEXT, false);
                if (!live.isEmpty()) small(g, live, x0 + 3, ry, on ? TRUE_C : live.equals("FALSE") ? FALSE_C : 0xFF8A4B00, false);
            }
            final int pinIdx = ri + rowOff;
            hit(x0 + 1, ry - 1, x1 - 1, ry + BOX_PIN_H - 1, k -> clickBox(b, rr, k, pinIdx), null,
                    List.of(Component.literal(row.name() + (row.type().isEmpty() ? "" : "  " + row.type())),
                            Component.translatable("nx.mcautomation.tip.pin").withStyle(net.minecraft.ChatFormatting.DARK_GRAY)));
        }
        fill(g, mid, boxTop + 10, mid + 1, boxTop + h - 2, 0xFFE1E5E9);
        hit(bx0, boxTop, bx1, boxTop + 10, k -> clickBox(b, rr, k, -1), null,
                e == null ? List.of(Component.literal(v.call().type)) : List.of(Component.literal(e.name() + "  (" + e.category() + ")"), Component.literal(e.doc()).withStyle(net.minecraft.ChatFormatting.GRAY)));
        if (selected(r, 12)) frame(g, bx0 - 1, boxTop - 1, bx1 + 1, boxTop + h + 1, 0xFF3A7BC8);
    }

    /** A click on a box: left opens its pin editor (on the pin that was hit), right selects it only. */
    private void clickBox(LaptopBlockEntity b, int r, int button, int pin) {
        commitEdit();
        selNet = r;
        selCell = 12;
        selTag = -1;
        if (button == 1) return;
        if (parseBox(b.project, b.project.boxes[r], false) == null) {
            startEdit(E_BOX, r, b.project.boxes[r]);
            return;
        }
        openBoxDialog(r, false, pin);
    }

    // ---- notes of a network: condition and comment
    private static final int NOTE_GREEN = 0xFF4E7D4E;

    private List<String> wrap(String t, int px) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : t.split(" ", -1)) {
            String next = line.length() == 0 ? w : line + " " + w;
            if (smallWidth(next) > px && line.length() > 0) {
                out.add(line.toString());
                line.setLength(0);
                next = w;
            }
            while (smallWidth(next) > px && next.length() > 1) {
                int cut = next.length();
                while (cut > 1 && smallWidth(next.substring(0, cut)) > px) cut--;
                out.add(next.substring(0, cut));
                next = next.substring(cut);
            }
            line.setLength(0);
            line.append(next);
        }
        out.add(line.toString());
        return out;
    }

    private int condRowH(Plc p, int r) {
        return p.hasCond(r) || selNet == r || editKind == E_COND && editIndex == r ? 11 : 0;
    }

    private int commentH(Plc p, int r) {
        if (editKind == E_NOTE && editIndex == r) return 11;
        if (!p.comments[r].isEmpty()) return 3 + 7 * wrap(p.comments[r], EX1 - EX0 - 20).size();
        return selNet == r ? 11 : 0;
    }

    private int noteHeight(Plc p, int r) {
        return condRowH(p, r) + commentH(p, r);
    }

    /** Draws the condition and comment rows under the header of a network; returns the y where the contacts start. */
    private int drawNotes(GuiGraphics g, LaptopBlockEntity b, Plc p, int r, int y) {
        int x0 = EX0 + 6, x1 = EX1 - 6;
        int ch = condRowH(p, r);
        if (ch > 0) {
            boolean mon = mon();
            boolean has = p.hasCond(r);
            boolean on = mon && has && p.condValue(r);
            small(g, "IF", x0, y + 3, has ? 0xFF1F4FB5 : 0xFFB0B8C0, false);
            int fx0 = x0 + 12, fx1 = x1 - 24;
            if (editKind == E_COND && editIndex == r) drawEditField(g, fx0, y + 1, fx1, true);
            else {
                fill(g, fx0, y + 1, fx1, y + 10, has ? (on ? 0xFFE3F6E7 : 0xFFF4F6FA) : 0xFFFAFBFC);
                frame(g, fx0, y + 1, fx1, y + 10, has ? 0xFFB5BEC8 : 0xFFE1E5E9);
                small(g, fit(has ? p.conds[r] : tr("nx.mcautomation.cond.hint"), fx1 - fx0 - 4), fx0 + 2, y + 3, has ? (on ? TRUE_C : TEXT) : 0xFFB0B8C0, false);
                hit(fx0, y + 1, fx1, y + 10, k -> {
                    selNet = r;
                    selCell = 12;
                    startEdit(E_COND, r, b.project.conds[r]);
                }, null, List.of(Component.translatable("nx.mcautomation.tip.cond")));
            }
            // the condition as a library box (comparison): pin editor, when the text is one
            if (has && parseBox(b.project, b.project.conds[r], true) != null) {
                fill(g, fx1 + 2, y + 1, fx1 + 12, y + 10, 0xFFF7F8FA);
                frame(g, fx1 + 2, y + 1, fx1 + 12, y + 10, 0xFFB5BEC8);
                small(g, "...", fx1 + 7, y + 2, TEXT, true);
                hit(fx1 + 2, y + 1, fx1 + 12, y + 10, k -> {
                    selNet = r;
                    openBoxDialog(r, true, -1);
                }, null, List.of(Component.translatable("nx.mcautomation.tip.cond_pins")));
            }
            fill(g, fx1 + 14, y + 1, fx1 + 22, y + 10, 0xFFEAF1F9);
            frame(g, fx1 + 14, y + 1, fx1 + 22, y + 10, 0xFFB5BEC8);
            small(g, "f", fx1 + 18, y + 2, 0xFF1F4FB5, true);
            hit(fx1 + 14, y + 1, fx1 + 22, y + 10, k -> {
                selNet = r;
                openLibrary();
                libCat = "compare";
            }, null, List.of(Component.translatable("nx.mcautomation.tip.cond_lib")));
            y += ch;
        }
        int nh = commentH(p, r);
        if (nh > 0) {
            if (editKind == E_NOTE && editIndex == r) {
                drawEditField(g, x0, y + 1, x1, true);
            } else if (!p.comments[r].isEmpty()) {
                int ly = y + 2;
                for (String line : wrap(p.comments[r], EX1 - EX0 - 20)) {
                    small(g, line, x0 + 2, ly, NOTE_GREEN, false);
                    ly += 7;
                }
                hit(x0, y, x1, y + nh, k -> {
                    selNet = r;
                    startEdit(E_NOTE, r, b.project.comments[r]);
                }, null, List.of(Component.translatable("nx.mcautomation.tip.comment")));
            } else {
                small(g, tr("nx.mcautomation.comment.hint"), x0 + 2, y + 3, 0xFFB0B8C0, false);
                hit(x0, y, x1, y + nh, k -> {
                    selNet = r;
                    startEdit(E_NOTE, r, "");
                }, null, List.of(Component.translatable("nx.mcautomation.tip.comment")));
            }
            y += nh;
        }
        return y;
    }

    // ---- box library (searchable palette of every standard and user block)
    private boolean libOpen;
    private final StringBuilder libQ = new StringBuilder();
    private String libCat = "";
    private int libScroll, libSel;

    private void openLibrary() {
        commitEdit();
        picker = null;
        boxDlg = false;
        libOpen = true;
        libQ.setLength(0);
        libCat = "";
        libScroll = libSel = 0;
    }

    private List<com.jambonbeurre78.automation.iec.BlockCatalog.Entry> libEntries(Plc p) {
        List<com.jambonbeurre78.automation.iec.BlockCatalog.Entry> pool = new ArrayList<>(com.jambonbeurre78.automation.iec.BlockCatalog.standard());
        pool.addAll(userBlocks(p));
        List<com.jambonbeurre78.automation.iec.BlockCatalog.Entry> inCat = new ArrayList<>();
        for (var e : pool) if (libCat.isEmpty() || e.category().equals(libCat)) inCat.add(e);
        return com.jambonbeurre78.automation.iec.BlockCatalog.search(libQ.toString(), inCat);
    }

    private static String catName(String c) {
        return Component.translatable("nx.mcautomation.cat." + c).getString();
    }

    private static final int LIB_ROWS = 15;

    private void drawLibrary(GuiGraphics g, LaptopBlockEntity b) {
        if (!libOpen) return;
        Plc p = b.project;
        int dw = Math.min(W - 16, 400), dh = Math.min(H - 16, 12 + 14 + LIB_ROWS * 10 + 36);
        int x0 = (W - dw) / 2, y0 = (H - dh) / 2, x1 = x0 + dw, y1 = y0 + dh;
        hit(0, 0, W, H, k -> libOpen = false, d -> libScroll -= d * 2, null);
        hit(x0, y0, x1, y1, k -> { }, d -> libScroll -= d * 2, null);   // clicks inside do not close it
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        fill(g, x0 + 2, y0 + 2, x1 + 2, y1 + 2, 0x60000000);
        fill(g, x0, y0, x1, y1, WHITE);
        frame(g, x0, y0, x1, y1, 0xFF3A7BC8);
        fill(g, x0 + 1, y0 + 1, x1 - 1, y0 + 11, HEAD);
        text(g, tr("nx.mcautomation.lib.title"), x0 + 4, y0 + 2, TEXT);
        fill(g, x1 - 12, y0 + 1, x1 - 2, y0 + 10, 0xFFF3D6D6);
        small(g, "x", x1 - 7, y0 + 3, RED, true);
        hit(x1 - 12, y0 + 1, x1 - 2, y0 + 10, k -> libOpen = false, null, null);
        // search field
        small(g, tr("nx.mcautomation.lib.search"), x0 + 4, y0 + 16, GREY, false);
        fill(g, x0 + 42, y0 + 13, x1 - 4, y0 + 24, 0xFFFFFDE7);
        frame(g, x0 + 42, y0 + 13, x1 - 4, y0 + 24, 0xFF97A3AF);
        text(g, libQ + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : ""), x0 + 45, y0 + 14, TEXT);
        // categories
        int cy = y0 + 28;
        var cats = new ArrayList<String>();
        cats.add("");
        cats.addAll(com.jambonbeurre78.automation.iec.BlockCatalog.CATEGORIES);
        for (String c : cats) {
            boolean on = c.equals(libCat);
            if (on) fill(g, x0 + 2, cy - 1, x0 + 92, cy + 9, SEL);
            else if (hover(x0 + 2, cy - 1, x0 + 92, cy + 9)) fill(g, x0 + 2, cy - 1, x0 + 92, cy + 9, 0xFFE8F1FA);
            small(g, c.isEmpty() ? tr("nx.mcautomation.cat.all") : catName(c), x0 + 6, cy + 1, TEXT, false);
            hit(x0 + 2, cy - 1, x0 + 92, cy + 9, k -> {
                libCat = c;
                libScroll = libSel = 0;
            }, null, null);
            cy += 10;
        }
        // entries
        var list = libEntries(p);
        libSel = Math.max(0, Math.min(libSel, list.size() - 1));
        if (libSel < libScroll) libScroll = libSel;
        if (libSel >= libScroll + LIB_ROWS) libScroll = libSel - LIB_ROWS + 1;
        libScroll = Math.max(0, Math.min(libScroll, Math.max(0, list.size() - LIB_ROWS)));
        int ey = y0 + 28;
        for (int i = libScroll; i < list.size() && i < libScroll + LIB_ROWS; i++) {
            var e = list.get(i);
            boolean on = i == libSel;
            if (on) fill(g, x0 + 95, ey - 1, x1 - 3, ey + 9, SEL);
            else if (hover(x0 + 95, ey - 1, x1 - 3, ey + 9)) fill(g, x0 + 95, ey - 1, x1 - 3, ey + 9, 0xFFE8F1FA);
            int col = e.kind() == com.jambonbeurre78.automation.iec.BlockCatalog.Kind.FB ? 0xFF1F4FB5 : e.kind() == com.jambonbeurre78.automation.iec.BlockCatalog.Kind.COND ? 0xFF8E24AA : 0xFF2E7D32;
            fill(g, x0 + 98, ey + 2, x0 + 102, ey + 6, col);
            small(g, e.name(), x0 + 106, ey + 1, TEXT, false);
            small(g, fit(e.doc(), x1 - x0 - 95 - 80), x0 + 172, ey + 1, GREY, false);
            final int ii = i;
            hit(x0 + 95, ey - 1, x1 - 3, ey + 9, k -> {
                libSel = ii;
                placeBlock(list.get(ii));
            }, d -> libScroll -= d * 2, null);
            ey += 10;
        }
        if (list.isEmpty()) small(g, tr("nx.mcautomation.lib.none"), x0 + 100, y0 + 32, GREY, false);
        // description of the selected box
        int dy = y1 - 32;
        fill(g, x0 + 2, dy - 2, x1 - 2, dy - 1, EDGE);
        if (!list.isEmpty()) {
            var e = list.get(libSel);
            StringBuilder pins = new StringBuilder();
            for (var pin : e.pins()) {
                if (e.kind() == com.jambonbeurre78.automation.iec.BlockCatalog.Kind.COND && pin.out()) continue;
                pins.append(pin.out() ? " => " : " ").append(pin.name()).append(':').append(pin.type());
            }
            small(g, e.name() + "  (" + catName(e.category()) + ")", x0 + 4, dy, TEXT, false);
            small(g, fit(e.doc(), dw - 10), x0 + 4, dy + 8, GREY, false);
            small(g, fit(pins.toString().strip(), dw - 10), x0 + 4, dy + 16, 0xFF2B4A5E, false);
        }
        small(g, Component.translatable(selNet >= 0 ? "nx.mcautomation.lib.target_sel" : "nx.mcautomation.lib.target_free", selNet + 1).getString(), x0 + 4, y1 - 8, 0xFF8A949E, false);
        g.pose().popPose();
    }

    private boolean libKey(int key) {
        if (!libOpen) return false;
        Plc p = be() == null ? null : be().project;
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> libOpen = false;
            case GLFW.GLFW_KEY_UP -> libSel = Math.max(0, libSel - 1);
            case GLFW.GLFW_KEY_DOWN -> libSel++;
            case GLFW.GLFW_KEY_PAGE_UP -> libSel = Math.max(0, libSel - LIB_ROWS);
            case GLFW.GLFW_KEY_PAGE_DOWN -> libSel += LIB_ROWS;
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (libQ.length() > 0) libQ.setLength(libQ.length() - 1);
                libSel = 0;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (p != null) {
                    var list = libEntries(p);
                    if (!list.isEmpty()) placeBlock(list.get(Math.max(0, Math.min(libSel, list.size() - 1))));
                }
            }
            default -> { }
        }
        return true;
    }

    /** Puts a library box on the selected network (or the first network without an output) and opens its pins. */
    private void placeBlock(com.jambonbeurre78.automation.iec.BlockCatalog.Entry e) {
        LaptopBlockEntity b = be();
        if (b == null) return;
        Plc p = b.project;
        int r = selNet;
        boolean cond = e.kind() == com.jambonbeurre78.automation.iec.BlockCatalog.Kind.COND;
        if (r < 0) {
            for (int i = 0; i < p.rungs && r < 0; i++) if (p.outType[i] == Plc.NONE && p.boxes[i].isEmpty() && (cond ? p.conds[i].isEmpty() : true)) r = i;
            if (r < 0) return;
        }
        selNet = r;
        selCell = 12;
        selTag = -1;
        libOpen = false;
        var call = com.jambonbeurre78.automation.iec.BoxCall.of(e, r);
        if (cond) {
            for (var pin : e.inputs()) call.in.put(pin.name(), call.in.getOrDefault(pin.name(), "").isEmpty() ? "0" : call.in.get(pin.name()));
            String text = call.format(e);
            send(LaptopBlockEntity.COND_SET, r, 0, 0, text);
            p.conds[r] = text;
            openBoxDialog(r, true, -1);
            return;
        }
        String text = call.format(e);
        send(LaptopBlockEntity.OUTPUT, r, 0, Plc.cell(Plc.BOX, 0));
        send(LaptopBlockEntity.BOX_SET, r, 0, 0, text);
        p.outType[r] = Plc.BOX;
        p.outOp[r] = 0;
        p.boxes[r] = text;
        openBoxDialog(r, false, -1);
    }

    // ---- the pin editor of a box (or of a condition): one row per named, typed pin
    private boolean boxDlg, boxDlgCond;
    private int boxDlgNet = -1;
    /** Rows of the last frame of the pin editor (Tab moves from one to the next). */
    private int boxDlgRows;
    private int boxDlgFocus = -1;

    private void openBoxDialog(int r, boolean cond, int pin) {
        commitEdit();
        picker = null;
        libOpen = false;
        boxDlg = true;
        boxDlgCond = cond;
        boxDlgNet = r;
        boxDlgFocus = pin;
        pendingPin = pin;
    }

    /** A pin to start typing in on the next frame (the rows exist only once drawn). */
    private int pendingPin = -1;

    private String dlgText(Plc p) {
        return boxDlgCond ? p.conds[boxDlgNet] : p.boxes[boxDlgNet];
    }

    /** Writes the box text: to the server, and to the offline project at once (the server confirms). */
    private void sendBoxText(Plc p, String text) {
        if (boxDlgCond) {
            send(LaptopBlockEntity.COND_SET, boxDlgNet, 0, 0, text);
            p.conds[boxDlgNet] = text;
        } else {
            send(LaptopBlockEntity.BOX_SET, boxDlgNet, 0, 0, text);
            p.boxes[boxDlgNet] = text;
        }
    }

    private void applyPin(Plc p, int rowIdx, String value) {
        BoxView v = parseBox(p, dlgText(p), boxDlgCond);
        if (v == null) return;
        List<PinRow> rows = pinRows(v, true);
        if (rowIdx < 0 || rowIdx >= rows.size()) return;
        PinRow row = rows.get(rowIdx);
        var c = v.call();
        String val = value.strip();
        // a time pin takes 2s / 1500ms / 2.5 like the PT field of a timer: stored as the literal T#2s
        if (row.type().equals("TIME") && !val.isEmpty() && !val.startsWith("\"")) {
            long ms = com.jambonbeurre78.automation.iec.IecTime.parseMs(val);
            if (ms == Long.MIN_VALUE && val.matches("[0-9]+(\\.[0-9]+)?")) ms = Math.round(Double.parseDouble(val) * 1000);
            if (ms >= 0 && !val.toUpperCase(java.util.Locale.ROOT).startsWith("T#")) val = com.jambonbeurre78.automation.iec.IecTime.formatMs(ms);
        }
        switch (row.kind()) {
            case 'I' -> {
                if (val.isEmpty() || val.matches("[A-Za-z_][A-Za-z0-9_]*")) c.instance = val;
            }
            case 'N' -> c.in.put(row.name(), val);
            case 'O' -> c.out.put(row.name(), val);
            default -> c.target = val;
        }
        sendBoxText(p, c.format(v.entry()));
    }

    /** What a picked operand becomes in the text of a pin: its tag name between quotes, else its address. */
    private static String operandText(Plc p, int op) {
        String n = p.tagName(op);
        return n.isEmpty() ? Operand.address(op) : "\"" + n + "\"";
    }

    private static final int[] ALL_AREAS = {Operand.I, Operand.Q, Operand.M, Operand.T, Operand.C, Operand.D, Operand.S, Operand.MW, Operand.IW, Operand.QW, Operand.X};

    private void drawBoxDialog(GuiGraphics g, LaptopBlockEntity b) {
        if (!boxDlg) return;
        Plc p = b.project;
        if (boxDlgNet < 0 || boxDlgNet >= p.rungs) {
            boxDlg = false;
            return;
        }
        BoxView v = parseBox(p, dlgText(p), boxDlgCond);
        if (v == null) {
            boxDlg = false;
            return;
        }
        List<PinRow> rows = pinRows(v, true);
        boxDlgRows = rows.size();
        int nIn = 0, nOut = 0;
        for (PinRow r : rows) {
            if (r.kind() == 'N' || r.kind() == 'I') nIn++;
            else nOut++;
        }
        var e = v.entry();
        boolean variadic = e != null && e.variadic();
        int body = Math.max(nIn + (variadic ? 1 : 0), nOut + (boxDlgCond ? 1 : 0));
        int dw = Math.min(W - 12, 460), dh = Math.min(H - 12, 14 + 24 + 11 * body + 30);
        int x0 = (W - dw) / 2, y0 = (H - dh) / 2, x1 = x0 + dw, y1 = y0 + dh, mid = (x0 + x1) / 2;
        hit(0, 0, W, H, k -> closeBoxDialog(), null, null);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        fill(g, x0 + 2, y0 + 2, x1 + 2, y1 + 2, 0x60000000);
        fill(g, x0, y0, x1, y1, WHITE);
        frame(g, x0, y0, x1, y1, 0xFF3A7BC8);
        hit(x0, y0, x1, y1, k -> { }, null, null);
        fill(g, x0 + 1, y0 + 1, x1 - 1, y0 + 11, HEAD);
        text(g, Component.translatable(boxDlgCond ? "nx.mcautomation.box.dlg_cond" : "nx.mcautomation.box.dlg", boxDlgNet + 1, v.call().type).getString(), x0 + 4, y0 + 2, TEXT);
        fill(g, x1 - 12, y0 + 1, x1 - 2, y0 + 10, 0xFFF3D6D6);
        small(g, "x", x1 - 7, y0 + 3, RED, true);
        hit(x1 - 12, y0 + 1, x1 - 2, y0 + 10, k -> closeBoxDialog(), null, null);
        if (e != null) small(g, fit(e.doc(), dw - 10), x0 + 5, y0 + 14, GREY, false);
        // errors of the text
        String text = dlgText(p);
        if (!text.equals(boxChecked)) {
            boxChecked = text;
            var src = boxDlgCond ? Plc.condSource(text) : Plc.boxSource(text);
            var errs = com.jambonbeurre78.automation.iec.StProgram.compile(src, p.stBridge(p.blocks.get(p.active))).errors();
            boxError = errs.isEmpty() ? "" : Tx.st(errs.get(0));
        }
        boolean mon = monitoring() && live.running;
        Plc lp = mon ? live : null;
        var vals = mon ? lp.boxValues(lp.active, boxDlgNet) : java.util.Map.<String, String>of();
        int yIn = y0 + 25, yOut = y0 + 25;
        small(g, tr("nx.mcautomation.box.inputs"), x0 + 5, yIn - 1, 0xFF4A5560, false);
        small(g, tr(boxDlgCond ? "nx.mcautomation.box.result" : "nx.mcautomation.box.outputs"), mid + 5, yOut - 1, 0xFF4A5560, false);
        yIn += 8;
        yOut += 8;
        for (int i = 0; i < rows.size(); i++) {
            PinRow row = rows.get(i);
            boolean left = row.kind() == 'N' || row.kind() == 'I';
            int cx0 = left ? x0 + 4 : mid + 4, cx1 = left ? mid - 3 : x1 - 4;
            int ry = left ? yIn : yOut;
            if (left) yIn += 11;
            else yOut += 11;
            small(g, row.name(), cx0, ry + 2, row.kind() == 'I' ? 0xFF8A4B00 : TEXT, false);
            if (!row.type().isEmpty()) small(g, row.type(), cx0 + 34, ry + 2, GREY, false);
            int fx0 = cx0 + (row.kind() == 'I' ? 38 : 64), fx1 = cx1 - 12 - 38;
            String live = mon ? pinLive(lp, v, vals, row) : "";
            final int ri = i;
            if (editKind == E_PIN && editIndex == i) drawEditField(g, fx0, ry, fx1, true);
            else {
                boolean empty = row.value().isBlank();
                fill(g, fx0, ry, fx1, ry + 10, WHITE);
                frame(g, fx0, ry, fx1, ry + 10, boxDlgFocus == i ? 0xFF3A7BC8 : 0xFFB5BEC8);
                small(g, fit(empty ? "" : row.value(), fx1 - fx0 - 4), fx0 + 2, ry + 2, TEXT, false);
                hit(fx0, ry, fx1, ry + 10, k -> {
                    boxDlgFocus = ri;
                    startEdit(E_PIN, ri, row.value());
                }, null, List.of(Component.translatable("nx.mcautomation.tip.pin_field")));
            }
            if (row.kind() != 'I') {
                fill(g, fx1 + 1, ry, fx1 + 11, ry + 10, 0xFFF7F8FA);
                frame(g, fx1 + 1, ry, fx1 + 11, ry + 10, 0xFFB5BEC8);
                small(g, "...", fx1 + 6, ry + 2, TEXT, true);
                hit(fx1 + 1, ry, fx1 + 11, ry + 10, k -> {
                    openPicker(-1, ALL_AREAS, o -> {
                        applyPin(b.project, ri, operandText(b.project, o));
                        boxChecked = "";
                    });
                    picker.pin = row.type();   // only the tags whose data type fits the pin
                }, null, List.of(Component.translatable("nx.mcautomation.tip.pin_pick")));
            }
            if (!live.isEmpty()) small(g, fit(live, 36), fx1 + 14, ry + 2, live.equals("TRUE") ? TRUE_C : live.equals("FALSE") ? FALSE_C : 0xFF8A4B00, false);
        }
        if (boxDlgCond) {
            String res = mon ? lp.evalPin(text, "BOOL") : "";
            small(g, tr("nx.mcautomation.box.cond_is"), mid + 5, yOut + 3, GREY, false);
            if (!res.isEmpty()) small(g, res, mid + 5 + smallWidth(tr("nx.mcautomation.box.cond_is")) + 4, yOut + 3, res.equals("TRUE") ? TRUE_C : FALSE_C, false);
        }
        if (variadic) {
            int by = yIn;
            int bw = smallWidth(tr("nx.mcautomation.box.add_pin")) + 8;
            fill(g, x0 + 4, by, x0 + 4 + bw, by + 10, 0xFFF7F8FA);
            frame(g, x0 + 4, by, x0 + 4 + bw, by + 10, 0xFFB5BEC8);
            small(g, tr("nx.mcautomation.box.add_pin"), x0 + 8, by + 2, TEXT, false);
            hit(x0 + 4, by, x0 + 4 + bw, by + 10, k -> {
                var c = v.call();
                String last = e.inputs().get(e.inputs().size() - 1).type();
                c.in.put(com.jambonbeurre78.automation.iec.BlockCatalog.nextInput(new ArrayList<>(c.in.keySet())), com.jambonbeurre78.automation.iec.BlockCatalog.sample(last));
                sendBoxText(b.project, c.format(e));
                boxChecked = "";
            }, null, null);
        }
        // text of the box and its errors
        int ty = y1 - 24;
        fill(g, x0 + 2, ty - 2, x1 - 2, ty - 1, EDGE);
        small(g, fit(text, dw - 10), x0 + 5, ty + 1, 0xFF2B4A5E, false);
        if (!boxError.isEmpty()) small(g, fit(boxError, dw - 10), x0 + 5, ty + 9, RED, false);
        else small(g, tr("nx.mcautomation.box.keys"), x0 + 5, ty + 9, 0xFF8A949E, false);
        int bx = x1 - 4;
        String del = tr("nx.mcautomation.box.remove");
        int dwid = font.width(del) + 8;
        bx -= dwid;
        fill(g, bx, y1 - 14, bx + dwid, y1 - 3, 0xFFF3D6D6);
        frame(g, bx, y1 - 14, bx + dwid, y1 - 3, 0xFFD09A9A);
        text(g, del, bx + 4, y1 - 13, RED);
        hit(bx, y1 - 14, bx + dwid, y1 - 3, k -> {
            if (boxDlgCond) {
                send(LaptopBlockEntity.COND_SET, boxDlgNet, 0, 0, "");
                b.project.conds[boxDlgNet] = "";
            } else {
                send(LaptopBlockEntity.OUTPUT, boxDlgNet, 0, Plc.cell(Plc.NONE, 0));
                send(LaptopBlockEntity.BOX_SET, boxDlgNet, 0, 0, "");
                b.project.outType[boxDlgNet] = Plc.NONE;
                b.project.boxes[boxDlgNet] = "";
            }
            closeBoxDialog();
        }, null, null);
        String done = tr("nx.mcautomation.box.done");
        int dnw = font.width(done) + 8;
        bx -= dnw + 4;
        fill(g, bx, y1 - 14, bx + dnw, y1 - 3, 0xFFDDEBDD);
        frame(g, bx, y1 - 14, bx + dnw, y1 - 3, 0xFF6FA06F);
        text(g, done, bx + 4, y1 - 13, TEXT);
        hit(bx, y1 - 14, bx + dnw, y1 - 3, k -> closeBoxDialog(), null, null);
        if (pendingPin >= 0 && pendingPin < rows.size()) {
            startEdit(E_PIN, pendingPin, rows.get(pendingPin).value());
        }
        pendingPin = -1;
        g.pose().popPose();
    }

    private void closeBoxDialog() {
        commitEdit();
        boxDlg = false;
        boxDlgFocus = -1;
        boxChecked = "";
    }

    /** Enter / Tab on a pin: stores the text and, for Tab, goes on to the next pin. */
    private void commitPin(boolean next) {
        LaptopBlockEntity b = be();
        int row = editIndex;
        String value = edit.toString();
        editKind = 0;
        if (b == null) return;
        applyPin(b.project, row, value);
        boxChecked = "";
        if (next && row + 1 < boxDlgRows) {
            boxDlgFocus = row + 1;
            pendingPin = row + 1;
        }
    }

    // ---- operand picker: click an operand, type a tag name or an address, pick from the list (like TIA Portal)
    private static final int PICK_W = 190, PICK_ROWS = 9;

    private final class Picker {
        final int x, y, current;
        final int[] areas;
        final IntConsumer apply;
        final StringBuilder q = new StringBuilder();
        int sel, scroll;
        /** Rows of the last frame: operand to use (-1: create the typed tag), with their screen box. */
        final List<int[]> rows = new ArrayList<>();

        Picker(int x, int y, int current, int[] areas, IntConsumer apply) {
            this.x = x;
            this.y = y;
            this.current = current;
            this.areas = areas;
            this.apply = apply;
        }

        String error = "";
        /** The type of the pin being filled (a block), null for contacts, coils and values. */
        String pin;

        boolean allowed(int op) {
            for (int a : areas) if (Operand.area(op) == a) return true;
            return false;
        }

        /** Whether the data type of the tag fits the place: a contact or a coil takes a Bool, never a byte or a word. */
        boolean typeFits(Plc p, int op) {
            var t = p.tagType(op);
            if (pin != null && !pin.isEmpty()) return pin.equals("BOOL") == t.isBit();   // a pin of a block: BOOL pins take bits, the others values
            boolean hasBit = false, hasNum = false;
            for (int a : areas) {
                if (a >= Operand.MW && a <= Operand.QW) hasNum = true;
                else hasBit = true;
            }
            return hasBit && hasNum || (hasBit ? t.isBit() : t.isWord());
        }
    }

    @Nullable
    private Picker picker;

    private void openPicker(int current, int[] areas, IntConsumer apply) {
        commitEdit();
        int x = Math.max(2, Math.min(W - PICK_W - 2, mxl - 10)), y = Math.min(H - 14 - 12 * (PICK_ROWS + 1), myl + 6);
        picker = new Picker(x, Math.max(30, y), current, areas, apply);
    }

    /** What the picker offers for its text: matching tags of the allowed areas, the typed address, a new tag. */
    private List<Integer> pickChoices(Plc p, Picker k) {
        String q = k.q.toString().trim().toLowerCase(java.util.Locale.ROOT);
        List<Integer> out = new ArrayList<>(), later = new ArrayList<>();
        k.error = "";
        for (var e : p.tags.entrySet()) {
            int op = e.getKey();
            if (!k.allowed(op)) continue;
            if (!k.typeFits(p, op)) {
                if (e.getValue()[0].equalsIgnoreCase(k.q.toString().trim()))
                    k.error = Tx.t("pick.type", e.getValue()[0], p.tagType(op).label, p.tagAddress(op));
                continue;
            }
            String n = e.getValue()[0].toLowerCase(java.util.Locale.ROOT), a = Operand.address(op).toLowerCase(java.util.Locale.ROOT);
            if (q.isEmpty() || n.startsWith(q) || a.startsWith(q) || a.substring(1).startsWith(q)) out.add(op);
            else if (n.contains(q) || e.getValue()[1].toLowerCase(java.util.Locale.ROOT).contains(q)) later.add(op);
        }
        out.addAll(later);
        int addr = q.isEmpty() ? -1 : Plc.parseAddress(q.startsWith("%") ? q.substring(1) : q);
        if (addr >= 0 && k.allowed(addr) && !out.contains(addr)) out.add(0, addr);
        // a new tag: a name that is no address and no tag yet
        if (!q.isEmpty() && addr < 0 && q.matches("[a-z_][a-z0-9_]*") && p.findTag(k.q.toString().trim()) == null) out.add(-1);
        // nothing typed: the free addresses of the first allowed area come after the tags
        if (q.isEmpty())
            for (int a : k.areas)
                for (int i = 0; i < Operand.SIZE[a] && out.size() < 64; i++) {
                    int op = Operand.of(a, i);
                    if (!p.tags.containsKey(op) && (k.pin == null || k.pin.isEmpty() || k.pin.equals("BOOL") != Operand.numeric(op))) out.add(op);
                }
        return out;
    }

    /** The first address of the allowed areas that has no tag and is not used by the program. */
    private int freeAddress(Plc p, int[] areas) {
        for (int a : areas)
            for (int i = 0; i < Operand.SIZE[a]; i++) {
                int op = Operand.of(a, i);
                if (!p.tags.containsKey(op)) return op;
            }
        return Operand.of(areas[0], 0);
    }

    private void pickApply(Plc p, int op) {
        Picker k = picker;
        if (k == null) return;
        if (op == -1) {
            // TIA's "define tag": the typed name on the next free address
            op = freeAddress(p, k.areas);
            send(LaptopBlockEntity.TAG_NAME, op, 0, 0, k.q.toString().trim());
        }
        picker = null;
        k.apply.accept(op);
    }

    private void drawPicker(GuiGraphics g, LaptopBlockEntity b) {
        Picker k = picker;
        if (k == null) return;
        Plc p = b.project;
        List<Integer> ch = pickChoices(p, k);
        k.sel = Math.max(0, Math.min(k.sel, ch.size() - 1));
        if (k.sel < k.scroll) k.scroll = k.sel;
        if (k.sel >= k.scroll + PICK_ROWS) k.scroll = k.sel - PICK_ROWS + 1;
        k.scroll = Math.max(0, Math.min(k.scroll, Math.max(0, ch.size() - PICK_ROWS)));
        int x0 = k.x, y0 = k.y, x1 = x0 + PICK_W;
        int n = Math.min(PICK_ROWS, ch.size());
        int y1 = y0 + 14 + Math.max(1, n) * 12 + 11;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        fill(g, x0 + 2, y0 + 2, x1 + 2, y1 + 2, 0x60000000);
        fill(g, x0, y0, x1, y1, WHITE);
        frame(g, x0, y0, x1, y1, 0xFF3A7BC8);
        // the text field with its caret
        fill(g, x0 + 2, y0 + 2, x1 - 2, y0 + 13, 0xFFFFFDE7);
        frame(g, x0 + 2, y0 + 2, x1 - 2, y0 + 13, 0xFF97A3AF);
        String t = k.q + ((System.currentTimeMillis() / 400) % 2 == 0 ? "_" : "");
        if (k.q.isEmpty()) small(g, tr("nx.mcautomation.pick.hint"), x0 + 5, y0 + 5, GREY, false);
        else text(g, t, x0 + 5, y0 + 4, TEXT);
        k.rows.clear();
        int y = y0 + 15;
        for (int i = k.scroll; i < ch.size() && i < k.scroll + PICK_ROWS; i++) {
            int op = ch.get(i);
            boolean on = i == k.sel;
            if (on) fill(g, x0 + 1, y - 1, x1 - 1, y + 11, SEL);
            else if (hover(x0 + 1, y - 1, x1 - 1, y + 11)) fill(g, x0 + 1, y - 1, x1 - 1, y + 11, 0xFFE8F1FA);
            if (op == -1) {
                text(g, "+ " + tr("nx.mcautomation.pick.new") + " \"" + k.q.toString().trim() + "\"", x0 + 4, y + 1, 0xFF12803A);
                small(g, Operand.address(freeAddress(p, k.areas)), x1 - 4 - smallWidth(Operand.address(freeAddress(p, k.areas))), y + 2, GREY, false);
            } else {
                String nm = p.tagName(op);
                fill(g, x0 + 4, y + 2, x0 + 8, y + 6, Operand.numeric(op) ? 0xFF8A4B00 : 0xFF2F6FD6);
                text(g, fitBig(nm.isEmpty() ? "(" + tr("nx.mcautomation.pick.free") + ")" : nm, 92), x0 + 11, y + 1, nm.isEmpty() ? GREY : TEXT);
                small(g, p.tags.containsKey(op) ? p.tagAddress(op) + " " + p.tagType(op).label : Operand.address(op), x0 + 108, y + 2, 0xFF2B4A5E, false);
                String c = p.tagComment(op);
                if (!c.isEmpty()) small(g, fit(c, x1 - x0 - 142), x0 + 138, y + 2, GREY, false);
                if (op == k.current) small(g, "*", x1 - 8, y + 2, ORANGE, false);
            }
            k.rows.add(new int[]{op, x0 + 1, y - 1, x1 - 1, y + 11});
            y += 12;
        }
        if (!k.error.isEmpty()) small(g, fit(k.error, PICK_W - 8), x0 + 5, y + 2, RED, false);
        else if (ch.isEmpty()) small(g, tr("nx.mcautomation.pick.none"), x0 + 5, y + 2, GREY, false);
        small(g, tr("nx.mcautomation.pick.keys"), x0 + 4, y1 - 9, GREY, false);
        g.pose().popPose();
    }

    private boolean pickerKey(int key) {
        Picker k = picker;
        LaptopBlockEntity b = be();
        if (k == null || b == null) return false;
        List<Integer> ch = pickChoices(b.project, k);
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> picker = null;
            case GLFW.GLFW_KEY_UP -> k.sel = Math.max(0, k.sel - 1);
            case GLFW.GLFW_KEY_DOWN -> k.sel = Math.min(ch.size() - 1, k.sel + 1);
            case GLFW.GLFW_KEY_PAGE_UP -> k.sel = Math.max(0, k.sel - PICK_ROWS);
            case GLFW.GLFW_KEY_PAGE_DOWN -> k.sel = Math.min(ch.size() - 1, k.sel + PICK_ROWS);
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (!k.q.isEmpty()) k.q.setLength(k.q.length() - 1);
                k.sel = 0;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> {
                if (!ch.isEmpty()) pickApply(b.project, ch.get(Math.max(0, Math.min(k.sel, ch.size() - 1))));
            }
            default -> { }
        }
        return true;
    }

    // ---- editing from clicks
    private void clickContact(LaptopBlockEntity b, int r, int idx, int button) {
        commitEdit();
        Plc p = b.project;
        int cell = p.contacts[r][idx];
        int k = Plc.kind(cell);
        int op = k == Plc.EMPTY ? Operand.of(Operand.I, 0) : Plc.op(cell);
        if (button == 1) {
            if (k != Plc.EMPTY) send(LaptopBlockEntity.CONTACT, r, idx, Plc.cell(k, Operand.stepArea(op, Screen.hasShiftDown() ? -1 : 1, CONTACT_AREAS)));
            return;
        }
        if (tool == T_NO || tool == T_NC || tool == T_POS || tool == T_NEG) {
            int kind = tool == T_NO ? Plc.NO : tool == T_NC ? Plc.NC : tool == T_POS ? Plc.POS : Plc.NEG;
            send(LaptopBlockEntity.CONTACT, r, idx, Plc.cell(kind, op));
            selNet = r;
            selCell = idx;
            // like TIA: the new contact asks for its operand right away
            openPicker(op, CONTACT_AREAS, o -> send(LaptopBlockEntity.CONTACT, r, idx, Plc.cell(kind, o)));
            return;
        }
        selNet = r;
        selCell = idx;
        selTag = -1;
        if (k != Plc.EMPTY) openPicker(op, CONTACT_AREAS, o -> send(LaptopBlockEntity.CONTACT, r, idx, Plc.cell(k, o)));
    }

    private void wheelContact(LaptopBlockEntity b, int r, int idx, int d) {
        int cell = b.project.contacts[r][idx];
        if (Plc.kind(cell) == Plc.EMPTY) {
            scroll -= d * 18;
            return;
        }
        int op = Plc.op(cell);
        for (int n = 0; n < (Screen.hasShiftDown() ? 8 : 1); n++) op = Operand.stepIndex(op, -d);
        send(LaptopBlockEntity.CONTACT, r, idx, Plc.cell(Plc.kind(cell), op));
    }

    private void clickOutput(LaptopBlockEntity b, int r, int button) {
        commitEdit();
        Plc p = b.project;
        int t = p.outType[r], op = p.outOp[r];
        if (button == 1) {
            if (t != Plc.NONE && t != Plc.BOX) send(LaptopBlockEntity.OUTPUT, r, 0, Plc.cell(t, Operand.stepArea(op, Screen.hasShiftDown() ? -1 : 1, areasFor(t))));
            return;
        }
        if (tool == T_BOX) {
            // the BOX tool opens the library for this network
            tool = T_NONE;
            selNet = r;
            selCell = 12;
            selTag = -1;
            openLibrary();
            return;
        }
        if (t == Plc.BOX) {
            clickBox(b, r, 0, -1);
            return;
        }
        if (tool >= T_COIL && tool <= T_CRES || tool == T_TP || tool == T_CTD) {
            int nt = tool == T_TP ? Plc.TP : tool == T_CTD ? Plc.CTD : tool - 2;
            int dop = defaultOp(p, r, nt);
            send(LaptopBlockEntity.OUTPUT, r, 0, Plc.cell(nt, dop));
            if ((nt == Plc.TON || nt == Plc.TOF || nt == Plc.TP) && p.preset[r] <= 0) send(LaptopBlockEntity.PRESET, r, 0, 40);
            if ((nt == Plc.CTU || nt == Plc.CTD) && p.preset[r] <= 0) send(LaptopBlockEntity.PRESET, r, 0, 5);
            selNet = r;
            selCell = 12;
            openPicker(dop, areasFor(nt), o -> send(LaptopBlockEntity.OUTPUT, r, 0, Plc.cell(nt, o)));
            return;
        }
        selNet = r;
        selCell = 12;
        selTag = -1;
        if (t != Plc.NONE) openPicker(op, areasFor(t), o -> send(LaptopBlockEntity.OUTPUT, r, 0, Plc.cell(t, o)));
    }

    private static int[] areasFor(int t) {
        return t == Plc.TON || t == Plc.TOF || t == Plc.TP ? new int[]{Operand.T} : t == Plc.CTU || t == Plc.CTD || t == Plc.CRES ? new int[]{Operand.C} : COIL_AREAS;
    }

    private static int defaultOp(Plc p, int r, int t) {
        int op = p.outOp[r], a = Operand.area(op);
        int[] areas = areasFor(t);
        for (int x : areas) if (x == a && p.outType[r] != Plc.NONE) return op;
        if (t == Plc.TON || t == Plc.TOF || t == Plc.TP || t == Plc.CTU || t == Plc.CTD) {
            int area = areas[0];
            for (int i = 0; i < Operand.SIZE[area]; i++) {
                boolean used = false;
                for (int q = 0; q < p.rungs; q++) if (q != r && p.outOp[q] == Operand.of(area, i) && p.outType[q] >= Plc.TON) used = true;
                if (!used) return Operand.of(area, i);
            }
        }
        return Operand.of(areas[0], 0);
    }

    private void wheelOutput(LaptopBlockEntity b, int r, int d) {
        Plc p = b.project;
        if (p.outType[r] == Plc.NONE || p.outType[r] == Plc.BOX) {
            scroll -= d * 18;
            return;
        }
        int op = p.outOp[r];
        for (int n = 0; n < (Screen.hasShiftDown() ? 8 : 1); n++) op = Operand.stepIndex(op, -d);
        send(LaptopBlockEntity.OUTPUT, r, 0, Plc.cell(p.outType[r], op));
    }

    // ---- tag table (TIA Portal "PLC tags": name, data type, address, monitor value, retain, comment)
    private static final int[] TAG_COL = {0, 62, 94, 132, 178, 192};
    private static final int E_TADDR = 13, E_TVALUE = 14, E_TFILTER = 15, E_NETIP = 16, E_NOVQ = 17;
    private String tagFilter = "";
    private int tagSort;   // 0 address, 1 name, 2 data type
    private boolean tagDesc;
    private com.jambonbeurre78.automation.plc.TagType newTagType = com.jambonbeurre78.automation.plc.TagType.BOOL;
    /** The open data type list: the tag (-1: the type of the next new tag), its place, the highlighted row and the rows of the last frame. */
    private int typeMenuOp = -2, typeMenuX, typeMenuY, typeMenuSel;
    private final List<int[]> typeMenuRows = new ArrayList<>();

    private List<Integer> tagRows(Plc p) {
        String q = editKind == E_TFILTER ? edit.toString() : tagFilter;
        q = q.trim().toLowerCase(java.util.Locale.ROOT);
        List<Integer> ops = new ArrayList<>();
        for (int op : p.tags.keySet()) {
            if (!q.isEmpty()) {
                String hay = (p.tagName(op) + " " + p.tagAddress(op) + " " + p.tagType(op).label + " " + p.tagComment(op)).toLowerCase(java.util.Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            ops.add(op);
        }
        java.util.Comparator<Integer> c = tagSort == 1 ? java.util.Comparator.comparing((Integer o) -> p.tagName(o).toLowerCase(java.util.Locale.ROOT))
                : tagSort == 2 ? java.util.Comparator.comparing((Integer o) -> p.tagType(o).ordinal()).thenComparing(o -> o)
                : java.util.Comparator.<Integer>naturalOrder();
        ops.sort(tagDesc ? c.reversed() : c);
        return ops;
    }

    private void openTypeMenu(int op, int x, int y, com.jambonbeurre78.automation.plc.TagType cur) {
        commitEdit();
        typeMenuOp = op;
        typeMenuX = x;
        typeMenuY = Math.min(y, H - 14 - 10 * com.jambonbeurre78.automation.plc.TagType.values().length);
        typeMenuSel = cur.ordinal();
    }

    private void chooseType(LaptopBlockEntity b, int ordinal) {
        int op = typeMenuOp;
        typeMenuOp = -2;
        if (op == -1) newTagType = com.jambonbeurre78.automation.plc.TagType.byOrdinal(ordinal);
        else if (op >= 0) send(LaptopBlockEntity.TAG_TYPE, op, ordinal, 0);
    }

    private void drawTypeMenu(GuiGraphics g, LaptopBlockEntity b) {
        typeMenuRows.clear();
        if (typeMenuOp == -2) return;
        var all = com.jambonbeurre78.automation.plc.TagType.values();
        int w = 54, x0 = typeMenuX, y0 = typeMenuY, y1 = y0 + 2 + all.length * 10;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        fill(g, x0 + 2, y0 + 2, x0 + w + 2, y1 + 2, 0x60000000);
        fill(g, x0, y0, x0 + w, y1, WHITE);
        frame(g, x0, y0, x0 + w, y1, 0xFF3A7BC8);
        for (int i = 0; i < all.length; i++) {
            int ry = y0 + 1 + i * 10;
            boolean h = i == typeMenuSel || hover(x0, ry, x0 + w, ry + 10);
            if (h) fill(g, x0 + 1, ry, x0 + w - 1, ry + 10, SEL);
            small(g, all[i].label, x0 + 4, ry + 2, TEXT, false);
            small(g, all[i].isBit() ? "x.y" : all[i].isByte() ? "B" : all[i].size == 3 ? "D" : "W", x0 + w - 12, ry + 2, GREY, false);
            typeMenuRows.add(new int[]{i, x0, ry, x0 + w, ry + 10});
        }
        g.pose().popPose();
    }

    private boolean typeMenuKey(LaptopBlockEntity b, int key) {
        int n = com.jambonbeurre78.automation.plc.TagType.values().length;
        if (key == GLFW.GLFW_KEY_DOWN) typeMenuSel = (typeMenuSel + 1) % n;
        else if (key == GLFW.GLFW_KEY_UP) typeMenuSel = (typeMenuSel + n - 1) % n;
        else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) chooseType(b, typeMenuSel);
        else if (key == GLFW.GLFW_KEY_ESCAPE) typeMenuOp = -2;
        else if (key == GLFW.GLFW_KEY_TAB) {
            // Tab: take the type and go on to the address of the same tag
            int op = typeMenuOp;
            chooseType(b, typeMenuSel);
            if (op >= 0 && b != null) startEdit(E_TADDR, op, b.project.tags.containsKey(op) ? b.project.tagAddress(op) : "");
        }
        return true;
    }

    private boolean typeMenuChar(char c) {
        var all = com.jambonbeurre78.automation.plc.TagType.values();
        for (int k = 1; k <= all.length; k++) {
            int i = (typeMenuSel + k) % all.length;
            if (Character.toLowerCase(all[i].label.charAt(0)) == Character.toLowerCase(c)) {
                typeMenuSel = i;
                break;
            }
        }
        return true;
    }

    /** The row of the table after/before this one for the keyboard (Tab to the next field of the row, then the next row). */
    private void nextField(LaptopBlockEntity b, int kind, int op) {
        Plc p = b.project;
        commitEdit();
        if (!p.tags.containsKey(op)) return;
        switch (kind) {
            case E_TAG -> openTypeMenu(op, EX0 + 3 + TAG_COL[1], PANE_Y0 + 36, p.tagType(op));
            case E_TADDR -> startEdit(E_COMMENT, op, p.tagComment(op));
            default -> {
                List<Integer> rows = tagRows(p);
                int i = rows.indexOf(op);
                if (i >= 0 && i + 1 < rows.size()) {
                    selTag = rows.get(i + 1);
                    startEdit(E_TAG, selTag, p.tagName(selTag));
                }
            }
        }
    }

    private void drawTags(GuiGraphics g, LaptopBlockEntity b) {
        Plc p = b.project;
        int x = EX0 + 3, y = PANE_Y0 + 12;
        // filter line
        fill(g, EX0 + 1, y - 1, EX1 - 1, y + 9, 0xFFEEF2F6);
        small(g, tr("nx.mcautomation.tag_filter"), x + 2, y + 1, GREY, false);
        int fx0 = x + 4 + smallWidth(tr("nx.mcautomation.tag_filter")), fx1 = fx0 + 80;
        if (editKind == E_TFILTER) drawEditField(g, fx0, y - 1, fx1);
        else {
            fill(g, fx0, y - 1, fx1, y + 9, WHITE);
            frame(g, fx0, y - 1, fx1, y + 9, 0xFFB5BEC8);
            small(g, fit(tagFilter, 76), fx0 + 2, y + 1, TEXT, false);
            hit(fx0, y - 1, fx1, y + 9, k -> startEdit(E_TFILTER, 0, tagFilter), null, List.of(Component.translatable("nx.mcautomation.tip.tag_filter")));
        }
        small(g, Component.translatable("nx.mcautomation.tag_count", p.tags.size(), Plc.MAX_TAGS).getString(), fx1 + 6, y + 1, GREY, false);
        y += 11;
        fill(g, EX0 + 1, y, EX1 - 1, y + 10, 0xFFF4F6F8);
        String[] heads = {"nx.mcautomation.col.name", "nx.mcautomation.col.type", "nx.mcautomation.col.address", "nx.mcautomation.col.value", "nx.mcautomation.col.retain", "nx.mcautomation.col.comment"};
        int[] sortOf = {1, 2, 0, -1, -1, -1};
        for (int c = 0; c < heads.length; c++) {
            String head = tr(heads[c]) + (sortOf[c] == tagSort && sortOf[c] >= 0 ? (tagDesc ? " v" : " ^") : "");
            small(g, c == 4 ? "R" : head, x + TAG_COL[c] + 2, y + 2, 0xFF4A5560, false);
            if (sortOf[c] >= 0) {
                final int so = sortOf[c];
                hit(x + TAG_COL[c], y, x + TAG_COL[c + 1], y + 10, k -> {
                    if (tagSort == so) tagDesc = !tagDesc;
                    else {
                        tagSort = so;
                        tagDesc = false;
                    }
                }, null, List.of(Component.translatable("nx.mcautomation.tip.tag_sort")));
            }
        }
        fill(g, EX0 + 1, y + 10, EX1 - 1, y + 11, EDGE);
        hit(EX0 + 1, y + 11, EX1 - 1, PANE_Y1 - 1, null, d -> tagScroll -= d, null);
        List<Integer> ops = tagRows(p);
        int rowsShown = (PANE_Y1 - (y + 12)) / 10 - 1;
        tagScroll = Math.max(0, Math.min(tagScroll, ops.size() + 1 - rowsShown));
        int ry = y + 12;
        boolean mon = monitor && online && live != null;
        for (int i = tagScroll; i < ops.size() && ry < PANE_Y1 - 11; i++) {
            int op = ops.get(i);
            var ty = p.tagType(op);
            var clash = p.tagOverlaps(op, ty);
            if (selTag == op) fill(g, EX0 + 1, ry - 1, EX1 - 1, ry + 9, SEL);
            else if (i % 2 == 1) fill(g, EX0 + 1, ry - 1, EX1 - 1, ry + 9, 0xFFF7F9FB);
            // name
            if (editKind == E_TAG && editIndex == op) drawEditField(g, x + TAG_COL[0], ry - 1, x + TAG_COL[1] - 2);
            else small(g, fit(p.tagName(op), TAG_COL[1] - 4), x + TAG_COL[0] + 2, ry + 1, TEXT, false);
            final int rowY = ry;
            hit(x + TAG_COL[0], ry - 1, x + TAG_COL[1], ry + 9, k -> {
                selTag = op;
                selNet = -1;
                if (k == 0) startEdit(E_TAG, op, b.project.tagName(op));
            }, null, List.of(Component.translatable("nx.mcautomation.tip.tag_name")));
            // data type: a list
            small(g, ty.label, x + TAG_COL[1] + 2, ry + 1, 0xFF2B4A5E, false);
            small(g, "v", x + TAG_COL[2] - 8, ry + 1, GREY, false);
            hit(x + TAG_COL[1], ry - 1, x + TAG_COL[2], ry + 9, k -> {
                selTag = op;
                openTypeMenu(op, x + TAG_COL[1], rowY + 9, b.project.tagType(op));
            }, null, List.of(Component.translatable("nx.mcautomation.tip.tag_type")));
            // address: typed, checked against the data type
            if (editKind == E_TADDR && editIndex == op) drawEditField(g, x + TAG_COL[2], ry - 1, x + TAG_COL[3] - 2);
            else small(g, p.tagAddress(op), x + TAG_COL[2] + 2, ry + 1, clash.isEmpty() ? TEXT : RED, false);
            List<Component> addrTip = new ArrayList<>();
            addrTip.add(Component.translatable("nx.mcautomation.tip.tag_addr"));
            if (!clash.isEmpty()) addrTip.add(Component.translatable("info.mcautomation.tag_overlap", p.tagAddress(op), p.tagAddress(clash.get(0)), p.tagName(clash.get(0))).withStyle(net.minecraft.ChatFormatting.RED));
            hit(x + TAG_COL[2], ry - 1, x + TAG_COL[3], ry + 9, k -> {
                selTag = op;
                if (k == 0) startEdit(E_TADDR, op, b.project.tagAddress(op));
            }, null, addrTip);
            // monitor value, by type
            if (mon) {
                String v;
                int col;
                int idx = Operand.index(op);
                if (Operand.area(op) == Operand.T) {
                    v = secs(live.timerEt[Math.min(idx, 15)]) + "/" + secs(live.timerPt[Math.min(idx, 15)]);
                    col = live.bit(op) ? TRUE_C : TEXT;
                } else if (Operand.area(op) == Operand.C) {
                    v = live.counter[Math.min(idx, 7)] + "/" + live.counterPv[Math.min(idx, 7)];
                    col = live.bit(op) ? TRUE_C : TEXT;
                } else if (!ty.isBit()) {
                    v = ty.format(live.tagValue(op, ty));
                    col = 0xFF8A4B00;
                    if (Operand.area(op) == Operand.MW)
                        hit(x + TAG_COL[3], ry - 1, x + TAG_COL[4], ry + 9, k -> startEdit(E_TVALUE, op, ""), null,
                                List.of(Component.translatable("nx.mcautomation.tip.value_write")));
                } else {
                    v = live.bit(op) ? "TRUE" : "FALSE";
                    col = live.bit(op) ? TRUE_C : FALSE_C;
                }
                if (live.bit(op) && ty.isBit() && Operand.area(op) <= Operand.M) fill(g, x + TAG_COL[3] + 1, ry - 1, x + TAG_COL[4] - 1, ry + 9, 0xFFD8F3DE);
                if (editKind == E_TVALUE && editIndex == op) drawEditField(g, x + TAG_COL[3], ry - 1, x + TAG_COL[4] - 1);
                else small(g, fit(v, TAG_COL[4] - TAG_COL[3] - 3), x + TAG_COL[3] + 2, ry + 1, col, false);
                if (Operand.area(op) == Operand.M && ty.isBit())
                    hit(x + TAG_COL[3], ry - 1, x + TAG_COL[4], ry + 9, k -> send(LaptopBlockEntity.MODIFY, op, 0, live.bit(op) ? 0 : 1), null,
                            List.of(Component.translatable("nx.mcautomation.tip.modify")));
            } else small(g, "-", x + TAG_COL[3] + 2, ry + 1, 0xFFB0B8C0, false);
            // retain
            boolean ret = p.isRetain(op);
            boolean mem = Operand.area(op) == Operand.M || Operand.area(op) == Operand.MW;
            fill(g, x + TAG_COL[4] + 2, ry, x + TAG_COL[4] + 10, ry + 8, mem ? WHITE : 0xFFE6EAEE);
            frame(g, x + TAG_COL[4] + 2, ry, x + TAG_COL[4] + 10, ry + 8, 0xFF8E9AA6);
            if (ret) fill(g, x + TAG_COL[4] + 4, ry + 2, x + TAG_COL[4] + 8, ry + 6, 0xFF2F6FD6);
            hit(x + TAG_COL[4], ry - 1, x + TAG_COL[5], ry + 9, k -> {
                selTag = op;
                send(LaptopBlockEntity.TAG_RETAIN, op, ret ? 0 : 1, 0);
            }, null, List.of(Component.translatable("nx.mcautomation.tip.tag_retain")));
            // comment
            if (editKind == E_COMMENT && editIndex == op) drawEditField(g, x + TAG_COL[5], ry - 1, EX1 - 2);
            else small(g, fit(p.tagComment(op), EX1 - x - TAG_COL[5] - 6), x + TAG_COL[5] + 2, ry + 1, 0xFF4A5560, false);
            hit(x + TAG_COL[5], ry - 1, EX1 - 1, ry + 9, k -> {
                selTag = op;
                if (k == 0) startEdit(E_COMMENT, op, b.project.tagComment(op));
            }, null, List.of(Component.translatable("nx.mcautomation.tip.comment")));
            ry += 10;
        }
        // add row: the data type of the new tag, then the area
        if (ry < PANE_Y1 - 10) {
            small(g, tr("nx.mcautomation.add_tag"), x + 2, ry + 1, GREY, false);
            int bx = x + 4 + smallWidth(tr("nx.mcautomation.add_tag")) + 4;
            final int tx = bx, tyy = ry;
            fill(g, bx, ry - 1, bx + 36, ry + 8, 0xFFE8EEF4);
            frame(g, bx, ry - 1, bx + 36, ry + 8, 0xFFB5BEC8);
            small(g, newTagType.label + " v", bx + 2, ry + 1, 0xFF2B4A5E, false);
            hit(bx, ry - 1, bx + 36, ry + 8, k -> openTypeMenu(-1, tx, tyy + 9, newTagType), null, List.of(Component.translatable("nx.mcautomation.tip.tag_newtype")));
            bx += 38;
            for (int a : new int[]{Operand.I, Operand.Q, Operand.M, Operand.T, Operand.C, Operand.IW, Operand.QW, Operand.MW}) {
                int w = Operand.AREA[a].length() * 5 + 5;
                fill(g, bx, ry - 1, bx + w, ry + 8, 0xFFE8EEF4);
                frame(g, bx, ry - 1, bx + w, ry + 8, 0xFFB5BEC8);
                small(g, Operand.AREA[a], bx + w / 2f, ry + 1, TEXT, true);
                final int area = a;
                hit(bx, ry - 1, bx + w, ry + 8, k -> send(LaptopBlockEntity.TAG_ADD, area, newTagType.ordinal(), 0), null,
                        List.of(Component.translatable("nx.mcautomation.tip.tag_add")));
                bx += w + 2;
            }
        }
    }

    // ---- device configuration
    private static final String[] ARTICLE = {"NX-PS10", "NX-1200", "NX-DI8", "NX-DQ8", "NX-VF1", "NX-AI4", "NX-AQ4", "NX-NET4", "NX-HSC"};
    private static final int[] MOD_COL = {0xFF6B7782, 0xFF2E8B9A, 0xFF2FA052, 0xFFE07B00, 0xFF5B6A9A, 0xFFB0A02A, 0xFF8A5BC0, 0xFF3A8FD0, 0xFFC0407A};

    /** Colour / article of a module kind (index = ordinal), safe if a kind is added without its entry. */
    static int modCol(int k) { return k >= 0 && k < MOD_COL.length ? MOD_COL[k] : 0xFF808080; }

    static String article(int k) { return k >= 0 && k < ARTICLE.length ? ARTICLE[k] : "-"; }

    private void drawDevice(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0 + 4, y = PANE_Y0 + 14;
        if (!hasDevice(b)) {
            noDevice(g, b, y);
            return;
        }
        hit(EX0 + 1, PANE_Y0 + 11, EX1 - 1, PANE_Y1 - 1, null, d -> devScroll -= d, null);
        int[] rack = b.online.getIntArray("Rack");
        int secs = rack.length / 8;
        small(g, Component.translatable("nx.mcautomation.rack_title", plcName(b), secs).getString(), x0, y, TEXT, false);
        y += 8;
        if (b.online.getBoolean("NetOn")) y = drawNetAddress(g, b, x0, y);
        // graphic: one frame per section, 8 slots each
        int perRow = 3, sw = 78;
        for (int sct = 0; sct < secs; sct++) {
            int sx = x0 + (sct % perRow) * (sw + 4), sy = y + (sct / perRow) * 36;
            fill(g, sx, sy, sx + sw, sy + 32, 0xFF8E9AA6);
            fill(g, sx + 1, sy + 1, sx + sw - 1, sy + 31, 0xFFC9D1D9);
            small(g, Tx.t("rack.n", sct), sx + 2, sy + 2, 0xFF34404A, false);
            for (int k = 0; k < 8; k++) {
                int kind = rack[sct * 8 + k];
                int mx = sx + 3 + k * 9, my = sy + 9;
                if (kind > 0) {
                    fill(g, mx, my, mx + 8, my + 20, 0xFF2C3338);
                    fill(g, mx + 1, my + 1, mx + 7, my + 4, modCol(kind - 1));
                    fill(g, mx + 3, my + 8, mx + 5, my + 10, 0xFF58E070);
                    final int kk = kind - 1, slot = k, sec = sct;
                    hit(mx, my, mx + 8, my + 20, null, null, List.of(
                            Component.translatable("item.mcautomation.module_" + ModuleKind.values()[kk].id),
                            Component.literal(article(kk) + "   " + Tx.t("rack.slot", sec, slot)).withStyle(net.minecraft.ChatFormatting.GRAY)));
                } else {
                    fill(g, mx, my, mx + 8, my + 20, 0xFFB3BDC6);
                }
                small(g, String.valueOf(k), mx + 4, sy + 30 - 1, 0xFF5A6670, true);
            }
        }
        y += ((secs + perRow - 1) / perRow) * 36 + 2;
        // device overview
        fill(g, EX0 + 1, y, EX1 - 1, y + 9, 0xFFF4F6F8);
        String[] heads = {"nx.mcautomation.col.module", "nx.mcautomation.col.rack", "nx.mcautomation.col.slot", "nx.mcautomation.col.iaddr", "nx.mcautomation.col.qaddr", "nx.mcautomation.col.article"};
        int[] cols = {0, 70, 92, 112, 152, 192};
        for (int c = 0; c < heads.length; c++) small(g, heads[c].startsWith("nx.") ? tr(heads[c]) : heads[c], x0 + cols[c], y + 2, 0xFF4A5560, false);
        y += 11;
        int di = 0, dq = 0, dv = 0, ai = 0, aq = 0;
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < rack.length; i++) {
            int kind = rack[i];
            if (kind == 0) continue;
            ModuleKind mk = ModuleKind.values()[kind - 1];
            String ia = "", qa = "";
            if (mk == ModuleKind.DI8) ia = "%I" + di + ".0-" + di++ + ".7";
            if (mk == ModuleKind.DO8) qa = "%Q" + dq + ".0-" + dq++ + ".7";
            if (mk == ModuleKind.VFD) qa = "%D" + dv++;
            if (mk == ModuleKind.AI4) ia = "%IW" + 4 * ai + "-" + (4 * ai++ + 3);
            if (mk == ModuleKind.AQ4) qa = "%QW" + 4 * aq + "-" + (4 * aq++ + 3);
            rows.add(new String[]{Component.translatable("item.mcautomation.module_" + mk.id).getString(), String.valueOf(i / 8), String.valueOf(i % 8), ia, qa, article(kind - 1)});
        }
        int nd = dv, reserve = nd > 0 ? 22 + 11 * Math.min(nd, 4) : 0;
        int shown = (PANE_Y1 - y - 2 - reserve) / 9;
        devScroll = Math.max(0, Math.min(devScroll, rows.size() - shown));
        int ylim = PANE_Y1 - 9 - reserve;
        for (int i = devScroll; i < rows.size() && y < ylim; i++) {
            String[] rw = rows.get(i);
            if (i % 2 == 1) fill(g, EX0 + 1, y - 1, EX1 - 1, y + 8, 0xFFF7F9FB);
            for (int c = 0; c < rw.length; c++) small(g, fit(rw[c], (c + 1 < cols.length ? cols[c + 1] : 250) - cols[c] - 2), x0 + cols[c], y, TEXT, false);
            y += 9;
        }
        if (nd > 0) drawDriveParams(g, b, PANE_Y1 - reserve, Math.min(nd, 4));
    }

    /** Properties of the drives (VFD cards): speed 1, speed 2 and ramp, edited here and stored on the card. */
    private void drawDriveParams(GuiGraphics g, LaptopBlockEntity b, int y, int n) {
        int x0 = EX0 + 4;
        fill(g, EX0 + 1, y, EX1 - 1, y + 10, 0xFFE3EAF0);
        small(g, tr("nx.mcautomation.drive_props"), x0, y + 2, 0xFF2B4A5E, false);
        y += 12;
        int[] drv = b.online.getIntArray("Drv");
        String[] names = {tr("nx.mcautomation.drive.speed1"), tr("nx.mcautomation.drive.speed2"), tr("nx.mcautomation.drive.ramp")};
        for (int j = 0; j < 3; j++) small(g, names[j], x0 + 22 + j * 62, y, 0xFF7A8792, false);
        y += 10;
        for (int k = 0; k < n && k * 3 + 2 < drv.length; k++) {
            small(g, "%D" + k, x0, y + 1, TEXT, false);
            for (int j = 0; j < 3; j++) {
                final int kk = k, jj = j, cur = drv[k * 3 + j];
                int fx = x0 + 22 + j * 62;
                String txt = j == 2 ? secs(cur) : cur + " rpm";
                int lim = j == 2 ? 600 : 256, lo = j == 2 ? 0 : -256, unit = j == 2 ? 10 : 8;
                field(g, fx, y, 58, txt, TEXT, false,
                        btn -> send(LaptopBlockEntity.DRIVE_PARAM, kk, jj, Math.max(lo, Math.min(lim, cur + (btn == 1 ? -unit : unit)))),
                        d -> send(LaptopBlockEntity.DRIVE_PARAM, kk, jj, Math.max(lo, Math.min(lim, cur + d * (Screen.hasShiftDown() ? unit * 4 : Screen.hasControlDown() ? 1 : unit)))),
                        List.of(Component.translatable("nx.mcautomation.tip.drive_param")));
            }
            y += 11;
        }
    }

    private void noDevice(GuiGraphics g, LaptopBlockEntity b, int y) {
        int yy = y + 10;
        for (var line : font.split(Component.translatable("nx.mcautomation.no_device"), EX1 - EX0 - 16)) {
            g.drawString(font, line, EX0 + 8, yy, GREY, false);
            yy += 10;
        }
    }

    // ---- network level 1: the address of the PLC (device view) and the network page
    private static final int[] NET_COL = {0, 64, 116, 172, 210};

    private String netSelfIp(LaptopBlockEntity b) {
        return b.online.getCompound("NetSelf").getString("Ip");
    }

    /** "Network address" line of the device view: the fixed address of the PLC, or automatic. Returns the next y. */
    private int drawNetAddress(GuiGraphics g, LaptopBlockEntity b, int x0, int y) {
        CompoundTag me = b.online.getCompound("NetSelf");
        boolean fixed = me.getBoolean("Fixed"), conflict = me.contains("Conflict");
        small(g, tr("nx.mcautomation.net_addr"), x0, y + 2, TEXT, false);
        int fx = x0 + 74;
        if (editKind == E_NETIP && editIndex == 0) drawEditField(g, fx, y, fx + 74);
        else {
            String shown = fixed || conflict ? (conflict ? me.getString("Wanted") : me.getString("Ip")) : tr("nx.mcautomation.net_auto");
            field(g, fx + 0, y + 1, 74, shown, conflict ? RED : fixed ? TEXT : GREY, !fixed && !conflict, k -> startEdit(E_NETIP, 0, fixed ? me.getString("Ip") : ""), null,
                    List.of(Component.translatable("nx.mcautomation.tip.net_addr")));
        }
        if (me.contains("Mac")) small(g, me.getString("Mac"), fx + 80, y + 2, GREY, false);
        if (conflict) small(g, tr("nx.mcautomation.net_conflict"), x0, y + 11, RED, false);
        return y + (conflict ? 20 : 11);
    }

    private void netCommit(int index, String text) {
        LaptopBlockEntity b = be();
        if (b == null) return;
        if (index == 0) {
            send(LaptopBlockEntity.NET_ADDR, Math.min(b.target(), Math.max(0, stations(b).size() - 1)), 0, 0, text.trim());
            return;
        }
        ListTag dev = b.online.getCompound("Net").getList("Devices", Tag.TAG_COMPOUND);
        if (index - 1 < dev.size()) send(LaptopBlockEntity.NET_ADDR, -1, 0, 0, dev.getCompound(index - 1).getString("Id") + " " + text.trim());
    }

    private static final String[] NET_Q = {"pending", "good", "no_route", "stopped", "no_tag", "denied", "stale", "too_many"};

    private void drawNet(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0 + 4, y = PANE_Y0 + 14;
        CompoundTag net = b.online.getCompound("Net");
        ListTag dev = net.getList("Devices", Tag.TAG_COMPOUND);
        if (dev.isEmpty()) {
            for (var line : font.split(Component.translatable("nx.mcautomation.net_wait"), EX1 - EX0 - 16)) {
                g.drawString(font, line, EX0 + 8, y + 4, GREY, false);
                y += 10;
            }
            return;
        }
        fill(g, EX0 + 1, y, EX1 - 1, y + 9, 0xFFF4F6F8);
        String[] heads = {"nx.mcautomation.net_col.name", "nx.mcautomation.net_col.ip", "nx.mcautomation.net_col.mac", "nx.mcautomation.net_col.state", "nx.mcautomation.net_col.grid"};
        for (int c = 0; c < heads.length; c++) small(g, tr(heads[c]), x0 + NET_COL[c], y + 2, 0xFF4A5560, false);
        y += 11;
        int rows = Math.min(dev.size(), 11);
        for (int i = 0; i < rows; i++) {
            CompoundTag d = dev.getCompound(i);
            if (i % 2 == 1) fill(g, EX0 + 1, y - 1, EX1 - 1, y + 9, 0xFFF7F9FB);
            boolean self = d.getBoolean("Self"), conflict = d.contains("Conflict");
            String name = d.getString("Name");
            if (d.getString("Kind").equals("patch")) name = tr("nx.mcautomation.net_patch") + " " + shortPos(d.getLong("Pos"));
            small(g, fit(name, NET_COL[1] - NET_COL[0] - 2), x0 + NET_COL[0], y + 1, self ? TRUE_C : TEXT, false);
            final int idx = i + 1;
            final String ip = d.getString("Ip"), fixedIp = d.getBoolean("Fixed") ? ip : "";
            if (editKind == E_NETIP && editIndex == idx) drawEditField(g, x0 + NET_COL[1], y - 1, x0 + NET_COL[2] - 2);
            else {
                String shown = conflict ? d.getString("Wanted") : ip;
                small(g, fit(shown, NET_COL[2] - NET_COL[1] - 3), x0 + NET_COL[1], y + 1, conflict ? RED : d.getBoolean("Fixed") ? TEXT : GREY, false);
                hit(x0 + NET_COL[1] - 1, y - 1, x0 + NET_COL[2] - 2, y + 9, k -> startEdit(E_NETIP, idx, fixedIp), null,
                        List.of(Component.translatable("nx.mcautomation.tip.net_row" + (d.getBoolean("Fixed") ? "_fixed" : "_auto"))));
            }
            small(g, d.getString("Mac"), x0 + NET_COL[2], y + 1, GREY, false);
            String st = conflict ? "conflict" : d.getString("State");
            int col = conflict ? RED : st.equals("run") || st.equals("up") ? TRUE_C : st.equals("fault") || st.equals("down") ? RED : ORANGE;
            small(g, tr("nx.mcautomation.net_state." + st), x0 + NET_COL[3], y + 1, col, false);
            small(g, (d.getInt("Hops") == 0 ? "" : "> ") + (d.getInt("Seg") + 1) + (d.getBoolean("Up") ? "" : " !"), x0 + NET_COL[4], y + 1, d.getBoolean("Up") ? TEXT : RED, false);
            y += 10;
        }
        y += 3;
        // the remote tags the target PLC uses now, and how good they are
        fill(g, EX0 + 1, y, EX1 - 1, y + 9, 0xFFE3EAF0);
        small(g, tr("nx.mcautomation.net_links"), x0, y + 2, 0xFF2B4A5E, false);
        y += 11;
        ListTag links = net.getList("Links", Tag.TAG_COMPOUND);
        if (links.isEmpty()) small(g, tr("nx.mcautomation.net_nolinks"), x0, y, GREY, false);
        for (int i = 0; i < links.size() && y < PANE_Y1 - 10; i++) {
            CompoundTag l = links.getCompound(i);
            int q = Math.max(0, Math.min(l.getInt("Q"), NET_Q.length - 1)), w = Math.max(0, Math.min(l.getInt("W"), NET_Q.length - 1));
            boolean good = q == 1;
            String key = l.getString("Key").equals("*") ? "LINK_Q" : l.getString("Key");
            small(g, fit(l.getString("Unit") + "." + key, 110), x0, y, TEXT, false);
            small(g, num((float) l.getDouble("V")), x0 + 114, y, good ? TEXT : GREY, false);
            small(g, tr("nx.mcautomation.net_q." + NET_Q[q]) + (l.getBoolean("Wr") ? " / W " + tr("nx.mcautomation.net_q." + NET_Q[w]) : ""), x0 + 150, y, good ? TRUE_C : RED, false);
            y += 9;
        }
    }

    // ---- network overview: every device of the network and its sub-networks (data: the "NetOv" snapshot of the server)
    private int novMe = -1, novSub = -1, novScroll;
    private String novState = "", novQ = "", novSel = "";
    private long novKeyT = Long.MIN_VALUE;
    private int novKeyN = -1;
    private List<com.jambonbeurre78.automation.net.NetOverview.Row> novRows = List.of();

    private List<com.jambonbeurre78.automation.net.NetOverview.Row> novRows(CompoundTag ov) {
        long t = ov.getLong("T");
        ListTag l = ov.getList("Rows", Tag.TAG_COMPOUND);
        if (t != novKeyT || l.size() != novKeyN) {
            novRows = com.jambonbeurre78.automation.net.NetOverview.decode(l);
            novKeyT = t;
            novKeyN = l.size();
        }
        return novRows;
    }

    private String novLabel(com.jambonbeurre78.automation.net.NetOverview.Row r) {
        if (r.isPlc()) return r.name();
        String k = tr("nx.mcautomation.nov_kind." + r.kind());
        return r.kind().equals(com.jambonbeurre78.automation.net.NetOverview.MACHINE) && !r.name().isEmpty() ? k + " " + r.name()
                : k + " " + r.x() + "," + r.y() + "," + r.z();
    }

    private int novStateColor(String st) {
        return switch (com.jambonbeurre78.automation.net.NetOverview.bucket(st)) {
            case "run" -> TRUE_C;
            case "fault" -> RED;
            case "stop" -> ORANGE;
            default -> GREY;
        };
    }

    /** A small toggle chip; returns its right edge. */
    private int chip(GuiGraphics g, int x, int y, String label, boolean on, Runnable act, String tip) {
        int w = smallWidth(label) + 6;
        boolean h = hover(x, y, x + w, y + 10);
        fill(g, x, y, x + w, y + 10, on ? 0xFFB9D6F2 : h ? 0xFFDDE9F5 : 0xFFF7F8FA);
        frame(g, x, y, x + w, y + 10, on ? 0xFF3A7BC8 : 0xFFB5BEC8);
        small(g, label, x + 3, y + 2, TEXT, false);
        hit(x, y, x + w, y + 10, k -> act.run(), null, tip == null ? null : List.of(Component.translatable(tip)));
        return x + w + 2;
    }

    private void drawNetOv(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0 + 4, y = PANE_Y0 + 13;
        CompoundTag ov = b.online.getCompound("NetOv");
        if (!ov.contains("Rows")) {
            for (var line : font.split(Component.translatable("nx.mcautomation.net_wait"), EX1 - EX0 - 16)) {
                g.drawString(font, line, EX0 + 8, y + 4, GREY, false);
                y += 10;
            }
            return;
        }
        var rows = novRows(ov);
        int nMe = com.jambonbeurre78.automation.net.NetOverview.meCount(rows), nSub = com.jambonbeurre78.automation.net.NetOverview.subCount(rows);
        if (novMe >= nMe) novMe = -1;
        if (novSub >= nSub) novSub = -1;
        // filter line: state, ME grid, sub-network, search
        int x = x0;
        String[] st = {"", "run", "stop", "fault"};
        for (String sv : st) {
            final String f = sv;
            x = chip(g, x, y, tr("nx.mcautomation.nov_f." + (sv.isEmpty() ? "all" : sv)), novState.equals(sv), () -> { novState = f; novScroll = 0; }, "nx.mcautomation.tip.nov_state");
        }
        x += 3;
        x = chip(g, x, y, tr("nx.mcautomation.nov_me") + " " + (novMe < 0 ? tr("nx.mcautomation.nov_f.all") : String.valueOf(novMe + 1)), novMe >= 0,
                () -> { novMe = nMe <= 0 ? -1 : (novMe + 2 > nMe ? -1 : novMe + 1); novScroll = 0; }, "nx.mcautomation.tip.nov_me");
        x = chip(g, x, y, tr("nx.mcautomation.nov_sub") + " " + (novSub < 0 ? tr("nx.mcautomation.nov_f.all") : String.valueOf(novSub + 1)), novSub >= 0,
                () -> { novSub = nSub <= 0 ? -1 : (novSub + 2 > nSub ? -1 : novSub + 1); novScroll = 0; }, "nx.mcautomation.tip.nov_sub");
        x += 2;
        int fx1 = EX1 - 4;
        if (editKind == E_NOVQ) drawEditField(g, x, y, fx1);
        else {
            fill(g, x, y, fx1, y + 10, WHITE);
            frame(g, x, y, fx1, y + 10, 0xFFB5BEC8);
            small(g, novQ.isEmpty() ? tr("nx.mcautomation.nov_search") : fit(novQ, fx1 - x - 4), x + 2, y + 2, novQ.isEmpty() ? 0xFFA7B0B8 : TEXT, false);
            hit(x, y, fx1, y + 10, k -> startEdit(E_NOVQ, 0, novQ), null, List.of(Component.translatable("nx.mcautomation.tip.nov_search")));
        }
        y += 12;
        var filter = new com.jambonbeurre78.automation.net.NetOverview.Filter(novMe, novSub, novState, editKind == E_NOVQ ? edit.toString() : novQ);
        var lines = com.jambonbeurre78.automation.net.NetOverview.lines(rows, filter);
        var shown = com.jambonbeurre78.automation.net.NetOverview.filter(rows, filter);
        int[] c = com.jambonbeurre78.automation.net.NetOverview.counts(shown);
        small(g, Component.translatable("nx.mcautomation.nov_summary", shown.size(), rows.size(), c[0], c[1], c[2]).getString(), x0, y + 1, GREY, false);
        String every = Component.translatable("nx.mcautomation.nov_every", Math.max(1, ov.getInt("Every") / 20)).getString() + (ov.getBoolean("Cut") ? " " + tr("nx.mcautomation.nov_cut") : "");
        small(g, every, EX1 - 4 - smallWidth(every), y + 1, ov.getBoolean("Cut") ? RED : GREY, false);
        y += 10;
        // table header
        final int[] col = {0, 64, 118, 154, 188, 216};
        fill(g, EX0 + 1, y, EX1 - 1, y + 9, 0xFFF4F6F8);
        String[] heads = {"name", "ip", "cpu", "state", "scan", "tags"};
        for (int i = 0; i < heads.length; i++) small(g, tr("nx.mcautomation.nov_col." + heads[i]), x0 + col[i], y + 2, 0xFF4A5560, false);
        y += 10;
        int detailY = PANE_Y1 - 40;
        int visible = Math.max(1, (detailY - y) / 9);
        novScroll = Math.max(0, Math.min(novScroll, Math.max(0, lines.size() - visible)));
        hit(EX0 + 1, y, EX1 - 1, detailY, null, d -> novScroll = Math.max(0, novScroll - d * 2), null);
        com.jambonbeurre78.automation.net.NetOverview.Row sel = null;
        for (var l : lines) if (l.row() != null && l.row().id().equals(novSel)) sel = l.row();
        for (int i = 0; i < visible && novScroll + i < lines.size(); i++, y += 9) {
            var l = lines.get(novScroll + i);
            if (l.header()) {
                boolean meH = l.sub() == -2;
                fill(g, EX0 + 1, y, EX1 - 1, y + 9, meH ? 0xFFD3DEE8 : 0xFFE9EFF4);
                String t;
                if (meH) t = l.me() < 0 ? tr("nx.mcautomation.nov_noroute") : tr("nx.mcautomation.nov_me") + " " + (l.me() + 1);
                else t = l.sub() < 0 ? tr("nx.mcautomation.nov_out") : "  " + tr("nx.mcautomation.nov_sub_full") + " " + (l.sub() + 1);
                small(g, t + "  (" + l.count() + ")", x0, y + 2, 0xFF2B4A5E, false);
                if (!meH && l.sub() >= 0) {
                    final int sb = l.sub(), mm = l.me();
                    boolean on = novSub == sb;
                    small(g, tr(on ? "nx.mcautomation.nov_show_all" : "nx.mcautomation.nov_only"), EX1 - 6 - smallWidth(tr(on ? "nx.mcautomation.nov_show_all" : "nx.mcautomation.nov_only")), y + 2, 0xFF3A7BC8, false);
                    hit(EX0 + 1, y, EX1 - 1, y + 9, k -> { novSub = on ? -1 : sb; novScroll = 0; }, null, List.of(Component.translatable("nx.mcautomation.tip.nov_subrow")));
                }
                continue;
            }
            var r = l.row();
            boolean isSel = r.id().equals(novSel);
            if (isSel) fill(g, EX0 + 1, y, EX1 - 1, y + 9, SEL);
            else if (hover(EX0 + 1, y, EX1 - 1, y + 9)) fill(g, EX0 + 1, y, EX1 - 1, y + 9, 0xFFE8F1FA);
            small(g, fit(novLabel(r), col[1] - col[0] - 3), x0 + col[0] + 4, y + 2, r.inReach() ? TEXT : GREY, false);
            small(g, fit(r.ip().isEmpty() ? "-" : r.ip(), col[2] - col[1] - 3), x0 + col[1], y + 2, r.fixed() ? TEXT : GREY, false);
            small(g, fit(r.cpu().isEmpty() ? "-" : r.cpu(), col[3] - col[2] - 3), x0 + col[2], y + 2, GREY, false);
            small(g, fit(tr("nx.mcautomation.nov_state." + r.state()), col[4] - col[3] - 3), x0 + col[3], y + 2, novStateColor(r.state()), false);
            if (r.isPlc() && r.inReach()) {
                small(g, r.scanUs() < 1000 ? r.scanUs() + "us" : String.format(java.util.Locale.ROOT, "%.1fms", r.scanUs() / 1000f), x0 + col[4], y + 2, GREY, false);
                small(g, r.tags() + "/" + r.tagLimit(), x0 + col[5], y + 2, r.tags() >= r.tagLimit() ? RED : GREY, false);
            }
            final String id = r.id();
            hit(EX0 + 1, y, EX1 - 1, y + 9, k -> novSel = id.equals(novSel) ? "" : id, null, null);
        }
        if (lines.isEmpty()) small(g, tr("nx.mcautomation.nov_none"), x0, y + 2, GREY, false);
        // detail of the selected device
        fill(g, EX0 + 1, detailY, EX1 - 1, PANE_Y1 - 1, 0xFFF4F6F8);
        frame(g, EX0 + 1, detailY, EX1 - 1, PANE_Y1 - 1, 0xFFDDE3E8);
        if (sel == null) {
            small(g, tr("nx.mcautomation.nov_pick"), x0, detailY + 4, GREY, false);
            return;
        }
        int dy = detailY + 3;
        String addrText = sel.ip().isEmpty() ? tr("nx.mcautomation.net_auto") : sel.ip() + " (" + tr(sel.fixed() ? "nx.mcautomation.nov_fixed" : "nx.mcautomation.net_auto") + ")";
        small(g, novLabel(sel) + "  " + addrText + (sel.mac().isEmpty() ? "" : "  " + sel.mac()), x0, dy, TEXT, false);
        dy += 9;
        String sub = sel.inReach() ? tr("nx.mcautomation.nov_sub_full") + " " + (sel.sub() + 1) + (sel.me() >= 0 ? " / " + tr("nx.mcautomation.nov_me") + " " + (sel.me() + 1) : "")
                + (sel.hops() > 0 ? " > " + sel.hops() : "") + (sel.up() ? "" : " !") : tr("nx.mcautomation.nov_out");
        String fault = sel.fault().isEmpty() ? "" : "  " + tr("nx.mcautomation.nov_fault." + sel.fault());
        small(g, sub + "  " + tr("nx.mcautomation.nov_state." + sel.state()) + fault, x0, dy, sel.fault().isEmpty() ? GREY : RED, false);
        dy += 9;
        String dist = sel.dist() < 0 ? "" : "  " + sel.dist() + " m";
        String seen = sel.inReach() ? "" : "  " + tr("nx.mcautomation.nov_seen") + " " + (sel.seenAgo() / 20) + " s";
        small(g, sel.dim() + " " + sel.x() + " " + sel.y() + " " + sel.z() + dist + seen
                + (sel.owner().isEmpty() ? "" : "  " + sel.owner() + (sel.locked() ? " [" + tr("nx.mcautomation.nov_locked") + "]" : "")), x0, dy, GREY, false);
        dy += 10;
        // actions: open in the IDE (own sub-network PLCs), locate, run / stop (existing ownership rules, checked by the server)
        final var fs = sel;
        int idx = -1;
        List<BlockPos> st2 = stations(b);
        for (int i = 0; i < st2.size(); i++) if (st2.get(i).equals(new BlockPos(fs.x(), fs.y(), fs.z()))) idx = i;
        final int stIdx = idx;
        String me = Minecraft.getInstance().player == null ? "" : Minecraft.getInstance().player.getGameProfile().getName();
        boolean ctl = fs.isPlc() && fs.inReach() && (!fs.locked() || fs.owner().equalsIgnoreCase(me) || (Minecraft.getInstance().player != null && Minecraft.getInstance().player.hasPermissions(2)));
        int bx = x0;
        bx = chipButton(g, bx, dy, tr("nx.mcautomation.nov_open"), stIdx >= 0, () -> { send(LaptopBlockEntity.TARGET, stIdx, 0, 0); switchView(V_TAGS); },
                stIdx >= 0 ? "nx.mcautomation.tip.nov_open" : "nx.mcautomation.tip.nov_open_no");
        bx = chipButton(g, bx, dy, tr("nx.mcautomation.nov_locate"), true, () -> send(LaptopBlockEntity.NET_OV_ACT, LaptopBlockEntity.OV_LOCATE, 0, 0, fs.id()), "nx.mcautomation.tip.nov_locate");
        bx = chipButton(g, bx, dy, tr("nx.mcautomation.nov_run"), ctl, () -> send(LaptopBlockEntity.NET_OV_ACT, LaptopBlockEntity.OV_RUN, 0, 0, fs.id()), "nx.mcautomation.tip.nov_ctl");
        chipButton(g, bx, dy, tr("nx.mcautomation.nov_stop"), ctl, () -> send(LaptopBlockEntity.NET_OV_ACT, LaptopBlockEntity.OV_STOP, 0, 0, fs.id()), "nx.mcautomation.tip.nov_ctl");
    }

    private int chipButton(GuiGraphics g, int x, int y, String label, boolean enabled, Runnable act, String tip) {
        int w = smallWidth(label) + 8;
        boolean h = enabled && hover(x, y, x + w, y + 10);
        fill(g, x, y, x + w, y + 10, h ? 0xFFDDE9F5 : enabled ? 0xFFF7F8FA : 0xFFEEF0F2);
        frame(g, x, y, x + w, y + 10, enabled ? 0xFF3A7BC8 : 0xFFD0D6DC);
        small(g, label, x + 4, y + 2, enabled ? TEXT : 0xFFA8B0B8, false);
        hit(x, y, x + w, y + 10, enabled ? k -> { if (k == 0) act.run(); } : null, null, List.of(Component.translatable(tip)));
        return x + w + 3;
    }

    private static String shortPos(long p) {
        BlockPos b = BlockPos.of(p);
        return b.getX() + " " + b.getY() + " " + b.getZ();
    }

    // ---- numeric values: comparisons and calculations
    private static int countValues(Plc p) {
        int n = 0;
        for (int k = 0; k < Plc.CMPS; k++) if (p.cmpOp[k] != 0) n++;
        for (int k = 0; k < Plc.CALCS; k++) if (p.calcOp[k] != 0) n++;
        return n;
    }

    /** A small clickable value box. */
    private void field(GuiGraphics g, int x, int y, int w, String text, int col, boolean empty, IntConsumer click, IntConsumer wheel, List<Component> tip) {
        boolean h = hover(x, y - 1, x + w, y + 9);
        fill(g, x, y - 1, x + w, y + 9, empty ? 0xFFF4F6F8 : h ? 0xFFE3EEF9 : 0xFFF9FBFD);
        frame(g, x, y - 1, x + w, y + 9, empty ? 0xFFDDE3E8 : 0xFFB5BEC8);
        small(g, fit(text, w - 3), x + 2, y + 1, empty ? 0xFFA7B0B8 : col, false);
        hit(x, y - 1, x + w, y + 9, click, wheel, tip);
    }

    private static float step(boolean fine) {
        return Screen.hasControlDown() ? 0.1f : Screen.hasShiftDown() ? 10f : 1f;
    }

    private static String num(float v) {
        return Math.abs(v - Math.round(v)) < 0.005f ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.2f", v);
    }

    /** Text sent for a source: "r<operand>" or "c<constant>". */
    private static String srcText(int op, float val) {
        return op >= 0 ? "r" + op : "c" + val;
    }

    private String srcLabel(Plc p, int op, float val) {
        return op >= 0 ? addr(p, op) : num(val);
    }

    /** One source cell (operand or constant): click = switch kind, wheel = value / index, right click = area. */
    private void srcField(GuiGraphics g, int x, int y, int w, Plc p, int op, float val, java.util.function.BiConsumer<Integer, Float> set, Plc live) {
        String label = srcLabel(p, op, val);
        boolean mon = live != null;
        int col = op >= 0 ? (mon ? 0xFF108838 : TEXT) : 0xFF8A4B00;
        field(g, x, y, w, label, col, false, k -> {
            if (k == 1) set.accept(op >= 0 ? -1 : Operand.of(Operand.MW, 0), 0f);
            else openPicker(op >= 0 ? op : Operand.of(Operand.MW, 0), NUM_AREAS, o -> set.accept(o, 0f));
        }, d -> {
            if (op >= 0) {
                int o = op;
                for (int n = 0; n < (Screen.hasShiftDown() ? 4 : 1); n++) o = Operand.stepIndex(o, -d);
                set.accept(o, 0f);
            } else set.accept(-1, Math.max(-1e6f, Math.min(1e6f, val + d * step(false))));
        }, List.of(Component.translatable(op >= 0 ? "nx.mcautomation.tip.src_ref" : "nx.mcautomation.tip.src_const")));
    }

    private void drawValues(GuiGraphics g, LaptopBlockEntity b) {
        Plc p = b.project;
        Plc lv = monitor && online && live != null ? live : null;
        int x0 = EX0 + 4, y = PANE_Y0 + 14;
        hit(EX0 + 1, PANE_Y0 + 11, EX1 - 1, PANE_Y1 - 1, null, d -> valScroll = Math.max(0, valScroll - d), null);
        List<Runnable> rows = new ArrayList<>();
        int[] yy = new int[1];
        int usedC = -1, usedK = -1;
        for (int k = 0; k < Plc.CMPS; k++) if (p.cmpOp[k] != 0) usedC = k;
        for (int k = 0; k < Plc.CALCS; k++) if (p.calcOp[k] != 0) usedK = k;
        rows.add(() -> small(g, tr("nx.mcautomation.cmp.title"), x0, yy[0] + 2, 0xFF2B4A5E, false));
        for (int k = 0; k <= Math.min(Plc.CMPS - 1, usedC + 1); k++) {
            final int kk = k;
            rows.add(() -> cmpRow(g, b, p, lv, kk, x0, yy[0]));
        }
        rows.add(() -> small(g, tr("nx.mcautomation.calc.title"), x0, yy[0] + 4, 0xFF2B4A5E, false));
        for (int k = 0; k <= Math.min(Plc.CALCS - 1, usedK + 1); k++) {
            final int kk = k;
            rows.add(() -> calcRow(g, b, p, lv, kk, x0, yy[0]));
        }
        valScroll = Math.min(valScroll, Math.max(0, rows.size() - 4));
        yy[0] = y;
        for (int i = valScroll; i < rows.size() && yy[0] < PANE_Y1 - 10; i++) {
            rows.get(i).run();
            yy[0] += i == valScroll || rows.get(i) == null ? 11 : 11;
        }
    }

    private void cmpRow(GuiGraphics g, LaptopBlockEntity b, Plc p, Plc lv, int k, int x, int y) {
        int xo = Operand.of(Operand.X, k);
        boolean used = p.cmpOp[k] != 0;
        String nm = p.tagName(xo);
        small(g, nm.isEmpty() ? "%X" + k : nm, x, y + 1, used ? TEXT : 0xFF9AA4AE, false);
        int fx = x + 66;
        // A
        field(g, fx, y, 46, used ? addr(p, p.cmpA[k]) : "A", lv != null ? 0xFF108838 : TEXT, !used, kc -> {
            int a = used ? p.cmpA[k] : Operand.of(Operand.MW, 0);
            openPicker(a, NUM_AREAS, o -> sendCmp(k, used ? p.cmpOp[k] : Plc.GT, o, p.cmpB[k], p.cmpBVal[k]));
        }, d -> {
            if (!used) return;
            int a = p.cmpA[k];
            for (int n = 0; n < (Screen.hasShiftDown() ? 4 : 1); n++) a = Operand.stepIndex(a, -d);
            sendCmp(k, p.cmpOp[k], a, p.cmpB[k], p.cmpBVal[k]);
        }, List.of(Component.translatable("nx.mcautomation.tip.src_ref")));
        // operator
        field(g, fx + 48, y, 22, used ? Plc.CMP_NAME[p.cmpOp[k]] : "?", INK, !used, kc -> {
            if (!used) return;
            int o = Math.floorMod(p.cmpOp[k] - 1 + (kc == 1 ? -1 : 1), Plc.NE) + 1;
            sendCmp(k, o, p.cmpA[k], p.cmpB[k], p.cmpBVal[k]);
        }, null, List.of(Component.translatable("nx.mcautomation.tip.cmp_op")));
        if (used)
            srcField(g, fx + 72, y, 46, p, p.cmpB[k], p.cmpBVal[k], (op, v) -> sendCmp(k, p.cmpOp[k], p.cmpA[k], op, v), lv);
        else field(g, fx + 72, y, 46, "B", INK, true, null, null, null);
        if (used) {
            // clear
            field(g, fx + 120, y, 9, "x", RED, false, kc -> sendCmp(k, 0, p.cmpA[k], p.cmpB[k], p.cmpBVal[k]), null, List.of(Component.translatable("nx.mcautomation.tip.clear")));
            if (lv != null) {
                boolean r = lv.x[k];
                small(g, num(lv.value(p.cmpA[k])) + (p.cmpB[k] >= 0 ? " / " + num(lv.value(p.cmpB[k])) : ""), fx + 134, y + 1, GREY, false);
                int px = Math.min(EX1 - 36, fx + 200);
                fill(g, px, y, px + 30, y + 9, r ? 0xFFD8F3DE : 0xFFE7EEF8);
                small(g, r ? "TRUE" : "FALSE", px + 15, y + 1, r ? TRUE_C : FALSE_C, true);
            }
        }
    }

    private void sendCmp(int k, int kind, int a, int bop, float bval) {
        send(LaptopBlockEntity.CMP, k, kind, a, srcText(bop, bval));
    }

    private void calcRow(GuiGraphics g, LaptopBlockEntity b, Plc p, Plc lv, int k, int x, int y) {
        boolean used = p.calcOp[k] != 0;
        small(g, "#" + (k + 1), x, y + 1, used ? TEXT : 0xFF9AA4AE, false);
        int fx = x + 16;
        // enable
        int en = p.calcEn[k];
        field(g, fx, y, 34, used ? (en < 0 ? tr("nx.mcautomation.calc.always") : addr(p, en)) : "EN", INK, !used, kc -> {
            if (!used) return;
            sendCalc(k, p, p.calcOp[k], p.calcDst[k], p.calcA[k], p.calcAVal[k], p.calcB[k], p.calcBVal[k], en < 0 ? Operand.of(Operand.M, 0) : -1, p.calcP[k]);
        }, d -> {
            if (!used) return;
            int e = en;
            if (e < 0) e = d > 0 ? Operand.of(Operand.I, 0) : -1;
            else {
                int pos = e;
                e = Operand.step(pos, -d, BIT_AREAS);
                if (d < 0 && Operand.area(pos) == Operand.I && Operand.index(pos) == 0) e = -1;
            }
            sendCalc(k, p, p.calcOp[k], p.calcDst[k], p.calcA[k], p.calcAVal[k], p.calcB[k], p.calcBVal[k], e, p.calcP[k]);
        }, List.of(Component.translatable("nx.mcautomation.tip.calc_en")));
        // destination
        field(g, fx + 36, y, 38, used ? addr(p, p.calcDst[k]) : "dst", lv != null ? 0xFF108838 : TEXT, !used, kc -> {
            int dst = used ? p.calcDst[k] : Operand.of(Operand.MW, 0);
            openPicker(dst, DST_AREAS, o -> sendCalc(k, p, used ? p.calcOp[k] : Plc.MOVE, o, used ? p.calcA[k] : -1, used ? p.calcAVal[k] : 0,
                    p.calcB[k], p.calcBVal[k], p.calcEn[k], p.calcP[k]));
        }, d -> {
            if (!used) return;
            int dst = p.calcDst[k];
            for (int n = 0; n < (Screen.hasShiftDown() ? 4 : 1); n++) dst = Operand.stepIndex(dst, -d);
            sendCalc(k, p, p.calcOp[k], dst, p.calcA[k], p.calcAVal[k], p.calcB[k], p.calcBVal[k], p.calcEn[k], p.calcP[k]);
        }, List.of(Component.translatable("nx.mcautomation.tip.src_ref")));
        small(g, "=", fx + 76, y + 1, GREY, false);
        field(g, fx + 82, y, 34, used ? Plc.CALC_NAME[p.calcOp[k]] : "op", INK, !used, kc -> {
            if (!used) return;
            int o = Math.floorMod(p.calcOp[k] - 1 + (kc == 1 ? -1 : 1), Plc.SCALE) + 1;
            sendCalc(k, p, o, p.calcDst[k], p.calcA[k], p.calcAVal[k], p.calcB[k], p.calcBVal[k], p.calcEn[k], p.calcP[k]);
        }, null, List.of(Component.translatable("nx.mcautomation.tip.calc_op")));
        if (!used) return;
        int ax = fx + 118;
        srcField(g, ax, y, 40, p, p.calcA[k], p.calcAVal[k], (op, v) -> sendCalc(k, p, p.calcOp[k], p.calcDst[k], op, v, p.calcB[k], p.calcBVal[k], p.calcEn[k], p.calcP[k]), lv);
        int bx = ax + 42;
        if (p.calcOp[k] == Plc.SCALE) {
            for (int j = 0; j < 4; j++) {
                final int jj = j;
                field(g, bx + j * 24, y, 23, num(p.calcP[k][j]), 0xFF8A4B00, false, null, d -> {
                    float[] q = p.calcP[k].clone();
                    q[jj] += d * step(false);
                    sendCalc(k, p, p.calcOp[k], p.calcDst[k], p.calcA[k], p.calcAVal[k], p.calcB[k], p.calcBVal[k], p.calcEn[k], q);
                }, List.of(Component.translatable("nx.mcautomation.tip.scale")));
            }
            bx += 98;
        } else if (p.calcOp[k] != Plc.MOVE) {
            srcField(g, bx, y, 40, p, p.calcB[k], p.calcBVal[k], (op, v) -> sendCalc(k, p, p.calcOp[k], p.calcDst[k], p.calcA[k], p.calcAVal[k], op, v, p.calcEn[k], p.calcP[k]), lv);
            bx += 42;
        }
        field(g, bx, y, 9, "x", RED, false, kc -> send(LaptopBlockEntity.CALC, k, 0, p.calcDst[k], "A=c0"), null, List.of(Component.translatable("nx.mcautomation.tip.clear")));
        if (lv != null) small(g, "= " + num(lv.value(p.calcDst[k])), bx + 14, y + 1, TRUE_C, false);
    }

    private void sendCalc(int k, Plc p, int op, int dst, int a, float av, int bsrc, float bv, int en, float[] q) {
        String t = "A=" + srcText(a, av) + ";B=" + srcText(bsrc, bv) + ";E=" + (en < 0 ? "-" : String.valueOf(en))
                + ";P=" + q[0] + "," + q[1] + "," + q[2] + "," + q[3];
        send(LaptopBlockEntity.CALC, k, op, dst, t);
    }

    // ---- ComputerCraft peripherals and bindings
    private void drawCc(GuiGraphics g, LaptopBlockEntity b) {
        Plc p = b.project;
        int x0 = EX0 + 4, y = PANE_Y0 + 14;
        long age = b.online.contains("CcAge") ? b.online.getLong("CcAge") : -1;
        boolean alive = age >= 0 && age < 200;
        fill(g, x0, y, x0 + 6, y + 6, alive ? TRUE_C : 0xFF9AA4AE);
        small(g, alive ? Component.translatable("nx.mcautomation.cc.alive", age / 20).getString() : tr(hasDevice(b) ? "nx.mcautomation.cc.none" : "nx.mcautomation.no_device_short"), x0 + 9, y, alive ? TRUE_C : GREY, false);
        y += 10;
        var list = b.online.getList("Cc", net.minecraft.nbt.Tag.TAG_COMPOUND);
        int half = (EX1 - EX0) * 44 / 100;
        int split = EX0 + half;
        // peripherals
        fill(g, x0, y, split - 2, y + 9, 0xFFF4F6F8);
        small(g, tr("nx.mcautomation.cc.peripherals") + " (" + list.size() + ")", x0 + 2, y + 2, 0xFF4A5560, false);
        int listY = y + 11, rowsMax = Math.max(1, (PANE_Y1 - listY - 6 - 52) / 10);
        hit(x0, listY, split - 2, PANE_Y1 - 56, null, d -> ccScroll = Math.max(0, Math.min(Math.max(0, list.size() - rowsMax), ccScroll - d)), null);
        int sel = Math.max(0, list.size()) > 0 ? selectedCc(b, list) : -1;
        for (int i = ccScroll; i < list.size() && i < ccScroll + rowsMax; i++) {
            var c = list.getCompound(i);
            int ry = listY + (i - ccScroll) * 10;
            if (i == sel) fill(g, x0, ry - 1, split - 2, ry + 9, SEL);
            else if (hover(x0, ry - 1, split - 2, ry + 9)) fill(g, x0, ry - 1, split - 2, ry + 9, 0xFFE8F1FA);
            small(g, fit(c.getString("N"), half - 14), x0 + 2, ry + 1, TEXT, false);
            final int idx = i;
            hit(x0, ry - 1, split - 2, ry + 9, k -> {
                methScroll = 0;
                send(LaptopBlockEntity.CC_SELECT, idx, 0, 0);
            }, null, List.of(Component.literal(c.getString("N") + "  (" + c.getString("T") + ")")));
        }
        // methods of the selected one
        int mx = split + 2;
        fill(g, mx, y, EX1 - 4, y + 9, 0xFFF4F6F8);
        String title = sel >= 0 ? list.getCompound(sel).getString("N") + " (" + list.getCompound(sel).getString("T") + ")" : tr("nx.mcautomation.cc.methods");
        small(g, fit(title, EX1 - mx - 10), mx + 2, y + 2, 0xFF4A5560, false);
        if (sel >= 0) {
            var ms = list.getCompound(sel).getList("M", net.minecraft.nbt.Tag.TAG_STRING);
            hit(mx, listY, EX1 - 4, PANE_Y1 - 56, null, d -> methScroll = Math.max(0, Math.min(Math.max(0, ms.size() - rowsMax), methScroll - d)), null);
            if (ms.isEmpty()) small(g, tr("nx.mcautomation.cc.loading"), mx + 2, listY + 2, GREY, false);
            String per = list.getCompound(sel).getString("N");
            for (int i = methScroll; i < ms.size() && i < methScroll + rowsMax; i++) {
                int ry = listY + (i - methScroll) * 10;
                String m = ms.getString(i);
                if (hover(mx, ry - 1, EX1 - 4, ry + 9)) fill(g, mx, ry - 1, EX1 - 4, ry + 9, 0xFFE8F1FA);
                small(g, fit(m, EX1 - mx - 30), mx + 2, ry + 1, TEXT, false);
                small(g, "+", EX1 - 12, ry + 1, TRUE_C, true);
                hit(mx, ry - 1, EX1 - 4, ry + 9, k -> send(LaptopBlockEntity.BIND_ADD, 0, 0, 0, per + "|" + m),
                        null, List.of(Component.translatable("nx.mcautomation.tip.bind_add")));
            }
        }
        // bindings
        int by = PANE_Y1 - 52;
        fill(g, x0, by, EX1 - 4, by + 9, 0xFFE4E9EE);
        small(g, tr("nx.mcautomation.cc.bindings") + " (" + p.binds.size() + "/" + Plc.MAX_BINDS + ")", x0 + 2, by + 2, TEXT, false);
        Plc lv = monitor && online && live != null ? live : null;
        for (int i = 0; i < p.binds.size() && i < 4; i++) {
            String[] bd = p.binds.get(i);
            int ry = by + 11 + i * 10;
            final int idx = i;
            field(g, x0, ry, 22, bd[2].equals("in") ? "IN" : "OUT", bd[2].equals("in") ? 0xFF1F6FB5 : 0xFFB05A00, false,
                    k -> send(LaptopBlockEntity.BIND_DIR, idx, 0, 0), null, List.of(Component.translatable("nx.mcautomation.tip.bind_dir")));
            Integer op = com.jambonbeurre78.automation.station.ProjectFile.address(bd[3]);
            String tag = op == null ? bd[3] : addr(p, op);
            small(g, fit(bd[0] + " . " + bd[1], (EX1 - EX0) * 52 / 100), x0 + 26, ry + 1, TEXT, false);
            small(g, "->", x0 + 26 + (EX1 - EX0) * 52 / 100 + 2, ry + 1, GREY, false);
            small(g, fit(tag, 60), x0 + 26 + (EX1 - EX0) * 52 / 100 + 14, ry + 1, 0xFF8A4B00, false);
            if (lv != null && op != null)
                small(g, Operand.numeric(op) ? num(lv.value(op)) : (lv.bit(op) ? "TRUE" : "FALSE"), EX1 - 50, ry + 1, TRUE_C, false);
            field(g, EX1 - 16, ry, 9, "x", RED, false, k -> send(LaptopBlockEntity.BIND_DEL, idx, 0, 0), null, List.of(Component.translatable("nx.mcautomation.tip.clear")));
        }
    }

    private int selectedCc(LaptopBlockEntity b, net.minecraft.nbt.ListTag list) {
        for (int i = 0; i < list.size(); i++) if (list.getCompound(i).contains("M")) return i;
        return -1;
    }

    // ---- project files, for an editor or an AI assistant
    private void drawFiles(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0 + 6, y = PANE_Y0 + 16;
        int id = b.online.getInt("Id");
        text(g, Component.translatable("nx.mcautomation.files.title", id), x0, y, TEXT);
        y += 12;
        fill(g, x0 - 2, y - 2, EX1 - 4, y + 9, 0xFFF1F4F7);
        frame(g, x0 - 2, y - 2, EX1 - 4, y + 9, 0xFFC9D1D9);
        small(g, com.jambonbeurre78.automation.station.ProjectFiles.shown(id), x0, y, 0xFF2B4A5E, false);
        y += 13;
        String[][] files = {{"project.json", "nx.mcautomation.files.project"}, {"errors.txt", "nx.mcautomation.files.errors"},
                {"status.json", "nx.mcautomation.files.status"}, {"README.md", "nx.mcautomation.files.readme"}};
        for (String[] f : files) {
            small(g, f[0], x0, y, TEXT, false);
            small(g, tr(f[1]), x0 + 52, y, 0xFF4A5560, false);
            y += 8;
        }
        y += 4;
        String msg = b.online.getString("FileMsg");
        if (!msg.isEmpty()) {
            for (var line : font.split(Component.literal(msg), (int) ((EX1 - x0 - 8) / 0.75f))) {
                g.pose().pushPose();
                g.pose().translate(x0, y, 0);
                g.pose().scale(0.75f, 0.75f, 1);
                g.drawString(font, line, 0, 0, b.online.getBoolean("FileErr") ? RED : TRUE_C, false);
                g.pose().popPose();
                y += 7;
            }
            y += 3;
        }
        int x = x0;
        x = button(g, x, y, tr("nx.mcautomation.files.write"), true, false, () -> send(LaptopBlockEntity.FILE_WRITE, 0, 0, 0));
        x = button(g, x, y, tr("nx.mcautomation.files.reload"), true, false, () -> send(LaptopBlockEntity.FILE_RELOAD, 0, 0, 0));
        boolean auto = b.online.getBoolean("AutoDl");
        button(g, x, y, tr(auto ? "nx.mcautomation.files.auto_on" : "nx.mcautomation.files.auto_off"), true, auto,
                () -> send(LaptopBlockEntity.AUTO_DOWNLOAD, 0, 0, auto ? 0 : 1));
        y += 17;
        // programs saved on this computer
        fill(g, EX0 + 1, y, EX1 - 1, y + 10, HEAD);
        text(g, tr("nx.mcautomation.programs"), x0, y + 1, TEXT);
        y += 12;
        small(g, fit(programsDir().toString(), EX1 - x0 - 8), x0, y, GREY, false);
        y += 9;
        int listH = 5 * 10;
        fill(g, x0 - 2, y, EX1 - 6, y + listH, WHITE);
        frame(g, x0 - 2, y, EX1 - 6, y + listH, 0xFFC9D1D9);
        fileScroll = Math.max(0, Math.min(fileScroll, Math.max(0, programs.size() - 5)));
        hit(x0 - 2, y, EX1 - 6, y + listH, null, d -> fileScroll -= d, null);
        for (int i = 0; i < 5 && fileScroll + i < programs.size(); i++) {
            int idx = fileScroll + i;
            String n = programs.get(idx);
            int ry = y + i * 10;
            if (idx == selFile) fill(g, x0 - 1, ry + 1, EX1 - 7, ry + 10, SEL);
            else if (hover(x0 - 1, ry + 1, EX1 - 7, ry + 10)) fill(g, x0 - 1, ry + 1, EX1 - 7, ry + 10, 0xFFE8F1FA);
            small(g, n + (n.equals(saveName) ? "  *" : ""), x0 + 2, ry + 3, TEXT, false);
            hit(x0 - 1, ry + 1, EX1 - 7, ry + 10, k -> selFile = idx, null, List.of(Component.translatable("nx.mcautomation.tip.program_file")));
        }
        if (programs.isEmpty()) small(g, tr("nx.mcautomation.no_programs"), x0 + 2, y + 3, GREY, false);
        y += listH + 4;
        if (editKind == E_SAVENAME) {
            drawEditField(g, x0, y, x0 + 110);
            x = x0 + 114;
        } else x = x0;
        if (editKind != E_SAVENAME) {
            x = button(g, x, y, tr("nx.mcautomation.save"), true, false, () -> saveProject(saveName.isEmpty() ? "project" : saveName));
            x = button(g, x, y, tr("nx.mcautomation.save_as"), true, false, () -> startEdit(E_SAVENAME, 0, saveName));
            boolean sel = selFile >= 0 && selFile < programs.size();
            x = button(g, x, y, tr("nx.mcautomation.open"), sel, false, () -> openProject(programs.get(selFile)));
            button(g, x, y, tr("nx.mcautomation.delete"), sel, false, () -> deleteProject(programs.get(selFile)));
        }
        y += 14;
        if (!saveMsg.isEmpty()) {
            small(g, fit(saveMsg, EX1 - x0 - 8), x0, y, saveErr ? RED : TRUE_C, false);
            y += 9;
        }
        for (var line : font.split(Component.translatable("nx.mcautomation.files.how"), (int) ((EX1 - x0 - 8) / 0.75f))) {
            if (y > PANE_Y1 - 8) break;
            g.pose().pushPose();
            g.pose().translate(x0, y, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.drawString(font, line, 0, 0, 0xFF4A5560, false);
            g.pose().popPose();
            y += 7;
        }
    }

    // ---- online and diagnostics
    private void drawDiag(GuiGraphics g, LaptopBlockEntity b) {
        int x0 = EX0 + 6, y = PANE_Y0 + 16;
        if (!hasDevice(b)) {
            noDevice(g, b, y - 2);
            return;
        }
        Hardware.Fault fault = Hardware.Fault.values()[Math.max(0, Math.min(b.online.getInt("Fault"), Hardware.Fault.values().length - 1))];
        boolean run = live.running;
        text(g, plcName(b) + "  [NX-1200 CPU]", x0, y, TEXT);
        y += 13;
        // LEDs
        String[] leds = {"RUN/STOP", "ERROR", "MAINT"};
        int[] cols = {run ? TRUE_C : ORANGE, fault != Hardware.Fault.NONE ? RED : 0xFFB8C0C8, 0xFFB8C0C8};
        for (int i = 0; i < 3; i++) {
            fill(g, x0 + i * 52, y, x0 + i * 52 + 8, y + 8, cols[i]);
            frame(g, x0 + i * 52, y, x0 + i * 52 + 8, y + 8, 0xFF40484F);
            small(g, leds[i], x0 + i * 52 + 11, y + 2, TEXT, false);
        }
        y += 14;
        text(g, Component.translatable("nx.mcautomation.mode", run ? "RUN" : "STOP"), x0, y, run ? TRUE_C : ORANGE);
        y += 11;
        Component ft = fault == Hardware.Fault.NONE ? Component.translatable("nx.mcautomation.no_fault")
                : Component.translatable("screen.mcautomation.fault." + fault.name().toLowerCase());
        if (fault == Hardware.Fault.NONE && !run && b.online.getCompound("State").contains("FaultBlock"))
            ft = Component.translatable("screen.mcautomation.program_fault", b.online.getCompound("State").getString("FaultBlock"));
        text(g, ft, x0, y, ft.getString().equals(Component.translatable("nx.mcautomation.no_fault").getString()) ? TEXT : RED);
        y += 13;
        // energy
        int e = b.online.getInt("Energy"), cap = com.jambonbeurre78.automation.Config.buffer();
        small(g, Component.translatable("nx.mcautomation.energy", e, cap, b.online.getInt("Usage")).getString(), x0, y, TEXT, false);
        y += 7;
        fill(g, x0, y, x0 + 160, y + 6, 0xFF3A4148);
        fill(g, x0 + 1, y + 1, x0 + 1 + Math.round(158f * e / cap), y + 5, 0xFFE5B000);
        y += 10;
        int[] rack = b.online.getIntArray("Rack");
        List<ItemStack> stacks = new ArrayList<>();
        for (int k : rack) stacks.add(k == 0 ? ItemStack.EMPTY : new ItemStack(Automation.module(ModuleKind.values()[k - 1])));
        Hardware hw = new Hardware(stacks);
        small(g, Component.translatable("nx.mcautomation.budget", hw.draw, hw.supply, hw.inputs, hw.outputs, hw.drives.size()).getString(), x0, y, TEXT, false);
        y += 8;
        small(g, Component.translatable("nx.mcautomation.scans", live.scans).getString(), x0, y, TEXT, false);
        y += 11;
        // drives
        int[] drv = b.online.getIntArray("Drv");
        for (int k = 0; k < hw.drives.size() && y < PANE_Y1 - 8; k++) {
            int rpm = live.driveSpeed[k];
            fill(g, x0, y, x0 + 6, y + 6, live.driveRunning[k] ? TRUE_C : 0xFF8A949E);
            String sp = k * 3 + 2 < drv.length ? "  (" + drv[k * 3] + " / " + drv[k * 3 + 1] + " rpm, " + secs(drv[k * 3 + 2]) + ")" : "";
            small(g, "%D" + k + "  " + rpm + " rpm" + sp, x0 + 9, y, TEXT, false);
            y += 8;
        }
    }

    // ---- instructions palette
    private void drawPalette(GuiGraphics g, LaptopBlockEntity b) {
        panel(g, PAL_X0, PANE_Y0, PAL_X1, PANE_Y1, tr(view == V_MAIN ? "nx.mcautomation.instructions" : view == V_DEVICE ? "nx.mcautomation.catalog" : "nx.mcautomation.help"));
        int y = PANE_Y0 + 14;
        if (view == V_MAIN && stBlock(b) != null) {
            drawStPalette(g, y);
        } else if (view == V_MAIN) {
            y = palGroup(g, y, "nx.mcautomation.pal.bit", T_NO, T_NC, T_POS, T_NEG, T_COIL, T_SET, T_RESET);
            y = palGroup(g, y, "nx.mcautomation.pal.fbd", T_AND, T_OR, T_XOR);
            y = palGroup(g, y, "nx.mcautomation.pal.timer", T_TON, T_TOF, T_TP);
            y = palGroup(g, y, "nx.mcautomation.pal.counter", T_CTU, T_CTD, T_CRES);
            y = palGroup(g, y, "nx.mcautomation.pal.call", T_BOX);
            y = libraryButton(g, y);
            y += 2;
            for (var line : font.split(Component.translatable(tool == T_NONE ? "nx.mcautomation.pal.hint" : "nx.mcautomation.pal.hint_tool"), 130)) {
                if (y > PANE_Y1 - 8) break;
                g.pose().pushPose();
                g.pose().translate(PAL_X0 + 4, y, 0);
                g.pose().scale(0.75f, 0.75f, 1);
                g.drawString(font, line, 0, 0, GREY, false);
                g.pose().popPose();
                y += 7;
            }
        } else if (view == V_DEVICE) {
            for (int k = 0; k < ModuleKind.values().length; k++) {
                fill(g, PAL_X0 + 4, y + 1, PAL_X0 + 10, y + 7, modCol(k));
                small(g, fit(Component.translatable("item.mcautomation.module_" + ModuleKind.values()[k].id).getString(), PAL_X1 - PAL_X0 - 16), PAL_X0 + 13, y, TEXT, false);
                small(g, article(k), PAL_X0 + 13, y + 7, GREY, false);
                y += 16;
            }
        } else {
            for (var line : font.split(Component.translatable(view == V_TAGS ? "nx.mcautomation.help.tags" : view == V_FILES ? "nx.mcautomation.help.files" : view == V_VALUES ? "nx.mcautomation.help.values" : view == V_CC ? "nx.mcautomation.help.cc" : view == V_SCADA ? "nx.mcautomation.help.scada" : "nx.mcautomation.help.diag"), 130)) {
                if (y > PANE_Y1 - 8) break;
                g.pose().pushPose();
                g.pose().translate(PAL_X0 + 4, y, 0);
                g.pose().scale(0.75f, 0.75f, 1);
                g.drawString(font, line, 0, 0, 0xFF4A5560, false);
                g.pose().popPose();
                y += 7;
            }
        }
    }

    /** The button that opens the searchable library of boxes. */
    private int libraryButton(GuiGraphics g, int y) {
        int x0 = PAL_X0 + 3, x1 = PAL_X1 - 3;
        boolean h = hover(x0, y, x1, y + 12);
        fill(g, x0, y, x1, y + 12, h ? 0xFFDDE9F5 : 0xFFEAF1F9);
        frame(g, x0, y, x1, y + 12, 0xFF3A7BC8);
        text(g, tr("nx.mcautomation.lib.button"), x0 + 4, y + 2, 0xFF1F4FB5);
        hit(x0, y, x1, y + 12, k -> openLibrary(), null, List.of(Component.translatable("nx.mcautomation.tip.lib")));
        return y + 15;
    }

    private int palGroup(GuiGraphics g, int y, String key, int... tools) {
        small(g, "▾ " + tr(key), PAL_X0 + 4, y, 0xFF4A5560, false);
        y += 8;
        for (int t : tools) {
            boolean sel = tool == t;
            if (sel) fill(g, PAL_X0 + 2, y - 1, PAL_X1 - 2, y + 8, SEL);
            else if (hover(PAL_X0 + 2, y - 1, PAL_X1 - 2, y + 8)) fill(g, PAL_X0 + 2, y - 1, PAL_X1 - 2, y + 8, 0xFFE8F1FA);
            text(g, TOOL_TEXT[t], PAL_X0 + 10, y, t >= T_AND ? 0xFF2B4A5E : INK);
            small(g, tr("nx.mcautomation.tool." + t), PAL_X0 + 44, y + 1, GREY, false);
            final int tt = t;
            hit(PAL_X0 + 2, y - 1, PAL_X1 - 2, y + 8, k -> tool = tool == tt || k == 1 ? T_NONE : tt, null, null);
            y += 8;
        }
        return y + 1;
    }

    // ---- inspector and status bar
    private void drawInspector(GuiGraphics g, LaptopBlockEntity b) {
        int mid = EX0 + (PAL_X1 - EX0) * 55 / 100;
        panel(g, EX0, INSP_Y0, mid - 1, INSP_Y1, tr("nx.mcautomation.properties"));
        panel(g, mid + 1, INSP_Y0, PAL_X1, INSP_Y1, tr("nx.mcautomation.info"));
        Plc p = b.project;
        int x = EX0 + 4, y = INSP_Y0 + 14;
        if (view == V_MAIN && selNet >= 0) {
            String what;
            int op = -1;
            if (selCell == 12) {
                int t = p.outType[selNet];
                what = t == Plc.NONE ? tr("nx.mcautomation.no_instruction") : Plc.OUT_NAME[t];
                if (t != Plc.NONE) op = p.outOp[selNet];
            } else {
                int c = p.contacts[selNet][selCell];
                int k = Plc.kind(c);
                what = k == Plc.EMPTY ? tr("nx.mcautomation.no_instruction") : k == Plc.NO ? TOOL_TEXT[T_NO] : TOOL_TEXT[T_NC];
                if (k != Plc.EMPTY) op = Plc.op(c);
            }
            small(g, Component.translatable("nx.mcautomation.network", selNet + 1).getString() + "  -  " + what, x, y, TEXT, false);
            if (selCell == 12 && p.outType[selNet] == Plc.BOX) {
                // the Structured Text of a BOX output: click to edit, the end of the text stays in view
                small(g, tr("nx.mcautomation.box_code"), x, y + 8, GREY, false);
                int fx1 = mid - 6;
                final int rr = selNet;
                if (editKind == E_BOX && editIndex == selNet) drawEditField(g, x, y + 15, fx1, true);
                else {
                    fill(g, x, y + 15, fx1, y + 25, WHITE);
                    frame(g, x, y + 15, fx1, y + 25, EDGE);
                    small(g, fit(p.boxes[selNet], fx1 - x - 4), x + 2, y + 17, TEXT, false);
                    hit(x, y + 15, fx1, y + 25, k -> startEdit(E_BOX, rr, b.project.boxes[rr]), null, List.of(Component.translatable("nx.mcautomation.tip.box")));
                }
                op = -1;
                if (!p.boxes[selNet].equals(boxChecked)) {
                    boxChecked = p.boxes[selNet];
                    var errs = com.jambonbeurre78.automation.iec.StProgram.compile(Plc.boxSource(boxChecked), p.stBridge(p.blocks.get(p.active))).errors();
                    boxError = errs.isEmpty() ? "" : Tx.st(errs.get(0));
                }
                if (!boxError.isEmpty()) small(g, fit(boxError, mid - x - 6), x, y + 27, RED, false);
            }
            if (op >= 0) {
                small(g, p.tagAddress(op) + "   " + p.tagType(op).label + "   " + addr(p, op), x, y + 8, TEXT, false);
                if (!p.tagComment(op).isEmpty()) small(g, fit(p.tagComment(op), mid - x - 6), x, y + 15, GREY, false);
            }
            if (!(selCell == 12 && p.outType[selNet] == Plc.BOX)) small(g, tr("nx.mcautomation.prop_hint"), x, y + 23, 0xFF8A949E, false);
        } else if (view == V_TAGS && selTag >= 0 && p.tags.containsKey(selTag)) {
            small(g, "\"" + p.tagName(selTag) + "\"  " + p.tagAddress(selTag) + "  " + p.tagType(selTag).label + (p.isRetain(selTag) ? "  RETAIN" : ""), x, y, TEXT, false);
            small(g, fit(p.tagComment(selTag), mid - x - 6), x, y + 8, GREY, false);
            small(g, tr("nx.mcautomation.prop_hint_tag"), x, y + 23, 0xFF8A949E, false);
        } else {
            small(g, tr("nx.mcautomation.no_selection"), x, y, GREY, false);
        }
        // info: last message + comparison
        int ix = mid + 5;
        int iy = INSP_Y0 + 14;
        for (var line : font.split(b.messageText(), (int) ((PAL_X1 - ix - 4) / 0.75f))) {
            if (iy > INSP_Y1 - 16) break;
            g.pose().pushPose();
            g.pose().translate(ix, iy, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.drawString(font, line, 0, 0, b.messageIsError() ? RED : TEXT, false);
            g.pose().popPose();
            iy += 7;
        }
        if (online && live != null) {
            fill(g, ix, INSP_Y1 - 9, ix + 6, INSP_Y1 - 3, equal ? TRUE_C : ORANGE);
            small(g, tr(equal ? "nx.mcautomation.equal" : "nx.mcautomation.different"), ix + 9, INSP_Y1 - 9, TEXT, false);
        }
    }

    private void drawStatus(GuiGraphics g, LaptopBlockEntity b) {
        int sb = H - 10;
        fill(g, 0, sb, W, H, 0xFFE4E8EC);
        fill(g, 0, sb, W, sb + 1, EDGE);
        text(g, "◂ " + tr("nx.mcautomation.portal"), 4, sb + 1, 0xFF3A7BC8);
        String st;
        int col;
        if (live == null) {
            st = tr(stations(b).isEmpty() ? "nx.mcautomation.status.none" : "nx.mcautomation.status.offline");
            col = GREY;
        } else if (online) {
            st = Component.translatable("nx.mcautomation.status.online", plcName(b)).getString();
            col = ORANGE;
        } else {
            st = Component.translatable("nx.mcautomation.status.reachable", plcName(b)).getString();
            col = TEXT;
        }
        fill(g, 120, sb + 3, 126, sb + 9, live == null ? 0xFF9AA4AE : online ? ORANGE : TRUE_C);
        text(g, st, 130, sb + 1, col);
        String v = "NX Studio V1";
        text(g, v, W - 4 - font.width(v), sb + 1, GREY);
    }

    // ---- Structured Text blocks (SCL)
    private final StEditor st = new StEditor();
    private int stBlockShown = -1;
    private long stSent;
    @Nullable private com.jambonbeurre78.automation.iec.StProgram stCheck, stLive;
    private CompoundTag stLiveState;

    @Nullable
    private Plc.Block stBlock(LaptopBlockEntity b) {
        Plc.Block bl = b.project.blocks.get(Math.max(0, Math.min(b.project.active, b.project.blocks.size() - 1)));
        return bl.st != null ? bl : null;
    }

    private boolean stEditing() {
        LaptopBlockEntity b = be();
        return b != null && view == V_MAIN && stBlock(b) != null && st.focused;
    }

    /** Sends the edited text to the server (at most twice a second while typing, or now). */
    private void flushSt(boolean now) {
        LaptopBlockEntity b = be();
        if (b == null || !st.dirty || stBlockShown <= 0) return;
        if (!now && System.currentTimeMillis() - stSent < 500) return;
        String t = st.text();
        if (t.length() > Plc.MAX_ST) t = t.substring(0, Plc.MAX_ST);
        send(LaptopBlockEntity.ST_SET, stBlockShown, 0, 0, t);
        if (stBlockShown < b.project.blocks.size()) b.project.blocks.get(stBlockShown).st = t;   // shown at once, the server confirms
        stSent = System.currentTimeMillis();
        st.dirty = false;
    }

    private void drawSt(GuiGraphics g, LaptopBlockEntity b) {
        Plc.Block bl = stBlock(b);
        if (bl == null) return;
        if (stBlockShown != b.project.active) {
            flushSt(true);
            stBlockShown = b.project.active;
            st.setText(bl.st);
            st.dirty = false;
            stCheck = null;
        } else if (!st.dirty && !st.focused && !bl.st.equals(st.text())) st.setText(bl.st);   // changed elsewhere (file, upload)
        flushSt(false);
        String src = st.text();
        java.util.Set<String> peers = new java.util.HashSet<>();
        for (var n : b.online.getList("Names", net.minecraft.nbt.Tag.TAG_STRING)) peers.add(n.getAsString().toUpperCase(java.util.Locale.ROOT));
        java.util.Set<String> remotes = new java.util.HashSet<>();
        for (var n : b.online.getList("RemoteNames", net.minecraft.nbt.Tag.TAG_STRING)) remotes.add(n.getAsString().toUpperCase(java.util.Locale.ROOT));
        if (!peers.equals(b.project.peerNames) || !remotes.equals(b.project.remoteNames)) {
            b.project.peerNames = peers;
            b.project.remoteNames = remotes;
            stCheck = null;
        }
        if (live != null) {
            live.peerNames = peers;
            live.remoteNames = remotes;
        }
        if (stCheck == null || !stCheck.source.equals(src)) stCheck = com.jambonbeurre78.automation.iec.StProgram.compile(src, b.project.stBridge(bl));
        // live values: the online block compiled here with the online state, while monitoring the same program
        java.util.Map<String, String> liveMap = null;
        String fault = null;
        if (monitoring() && live != null) {
            int bi = live.blockIndex(bl.name);
            Plc.Block lb = bi >= 0 ? live.blocks.get(bi) : null;
            if (lb != null && lb.st != null) {
                if (stLive == null || !stLive.source.equals(lb.st)) stLive = com.jambonbeurre78.automation.iec.StProgram.compile(lb.st, live.stBridge(lb));
                CompoundTag stt = b.online.getCompound("State");
                java.util.Map<String, Object> m = new java.util.HashMap<>();
                for (var e : stt.getList("BlockState", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    CompoundTag c = (CompoundTag) e;
                    if (!c.getString("Block").equals(bl.name)) continue;
                    m = Plc.varsFromTag(c.getCompound("Vars"));
                    if (c.contains("Fault")) fault = Tx.stFault(c);
                }
                stLive.loadState(m);
                liveMap = new java.util.HashMap<>();
                CompoundTag ext = b.online.getCompound("Ext");
                for (String k : ext.getAllKeys()) {
                    float v = ext.getFloat(k);
                    String key = k.substring(k.indexOf('.') + 1);
                    liveMap.put(k, com.jambonbeurre78.automation.plc.Plc.BOOL_SIGNALS.contains(key) ? (v != 0 ? "TRUE" : "FALSE")
                            : v == Math.rint(v) ? Integer.toString((int) v) : String.format(java.util.Locale.ROOT, "%.1f", v));
                }
                liveMap.putAll(stLive.liveMap());
            }
        }
        // header: status of the text
        fill(g, EX0 + 1, PANE_Y0 + 11, EX1 - 1, NET_Y0 - 1, 0xFFF4F6F8);
        List<com.jambonbeurre78.automation.iec.StError> errs = new ArrayList<>(stCheck.errors());
        String head;
        int hc;
        if (fault != null) {
            head = Tx.t("st.fault", fault);
            hc = RED;
        } else if (!errs.isEmpty()) {
            head = Tx.t("st.errors", errs.size(), Tx.st(errs.get(0)));
            hc = RED;
        } else {
            head = Tx.t("st.ok", stCheck.vars().size(), stCheck.instances().size(), st.caretLine());
            hc = monitoring() ? TRUE_C : GREY;
        }
        if (monitor && online && live != null && !equal) {
            head = tr("nx.mcautomation.differ");
            hc = ORANGE;
        }
        // language mode of the block: IEC types, or the compatibility mode of the first versions (click to switch)
        String modeText = tr(bl.stLegacy ? "nx.mcautomation.st_legacy" : "nx.mcautomation.st_iec");
        int mw = smallWidth(modeText) + 8, mx1 = EX1 - 3, mx0 = mx1 - mw;
        fill(g, mx0, PANE_Y0 + 12, mx1, PANE_Y0 + 22, bl.stLegacy ? 0xFFF6D9B5 : 0xFFDDEBDD);
        frame(g, mx0, PANE_Y0 + 12, mx1, PANE_Y0 + 22, bl.stLegacy ? ORANGE : 0xFF6FA06F);
        small(g, modeText, mx0 + 4, PANE_Y0 + 15, TEXT, false);
        final int blockIdx = b.project.active;
        hit(mx0, PANE_Y0 + 12, mx1, PANE_Y0 + 22, k -> {
            send(LaptopBlockEntity.ST_MODE, blockIdx, 0, bl.stLegacy ? 2 : 1);
            bl.stLegacy = !bl.stLegacy;
            stCheck = null;
        }, null, List.of(Component.translatable(bl.stLegacy ? "nx.mcautomation.tip.st_legacy" : "nx.mcautomation.tip.st_iec")));
        small(g, fit(head, mx0 - EX0 - 10), EX0 + 4, PANE_Y0 + 14, hc, false);
        int ex0 = EX0 + 2, ey0 = NET_Y0, ex1 = EX1 - 2, ey1 = PANE_Y1 - 2;
        scissor(g, ex0, ey0, ex1, ey1);
        st.draw(g, font, ex0, ey0, ex1, ey1, errs, liveMap, mxl, myl);
        g.disableScissor();
        hit(ex0, ey0, ex1, ey1, k -> st.click(font, mxl, myl, Screen.hasShiftDown()), d -> st.scroll(d), null);
    }

    /** Snippets for the ST palette: label, text inserted at the caret. */
    private static final String[][][] ST_SNIPPETS = {
            {{"IF", "IF cond THEN\n  \nEND_IF"}, {"IF ELSE", "IF cond THEN\n  \nELSIF cond2 THEN\n  \nELSE\n  \nEND_IF"},
                    {"CASE", "CASE step OF\n  0: ;\n  1, 3: ;\n  10..19: ;\nELSE\n  ;\nEND_CASE"}, {"FOR", "FOR i := 1 TO 10 DO\n  \nEND_FOR"},
                    {"FOR BY", "FOR i := 10 TO 0 BY -2 DO\n  \nEND_FOR"},
                    {"WHILE", "WHILE cond DO\n  \nEND_WHILE"}, {"REPEAT", "REPEAT\n  \nUNTIL cond END_REPEAT"},
                    {"EXIT", "EXIT;"}, {"CONTINUE", "CONTINUE;"}, {"RETURN", "RETURN;"}},
            {{"VAR", "VAR\n  x : INT;\nEND_VAR"}, {"VAR RETAIN", "VAR RETAIN\n  total : DINT;\nEND_VAR"}, {"VAR CONSTANT", "VAR CONSTANT\n  size : INT := 10;\nEND_VAR"},
                    {"VAR_GLOBAL", "VAR_GLOBAL\n  g : INT;\nEND_VAR"}, {"ARRAY", "values : ARRAY[1..10] OF REAL;"}, {"ARRAY 2D", "grid : ARRAY[0..3, 0..3] OF INT;"},
                    {"STRING", "name : STRING[20] := 'text';"}, {"AT address", "lamp AT %Q0.0 : BOOL;"},
                    {"TYPE STRUCT", "TYPE Point :\nSTRUCT\n  x : INT;\n  y : INT;\nEND_STRUCT\nEND_TYPE"}, {"TYPE enum", "TYPE Mode : (OFF, MANUAL, AUTO);\nEND_TYPE"},
                    {"TYPE range", "TYPE Percent : INT(0..100);\nEND_TYPE"},
                    {"FUNCTION", "FUNCTION Scale : REAL\nVAR_INPUT\n  x : REAL;\nEND_VAR\n  Scale := x * 2.0;\nEND_FUNCTION"},
                    {"FUNCTION_BLOCK", "FUNCTION_BLOCK Pump\nVAR_INPUT\n  start : BOOL;\nEND_VAR\nVAR_OUTPUT\n  running : BOOL;\nEND_VAR\nVAR\n  t : TON;\nEND_VAR\n  t(IN := start, PT := T#2s);\n  running := t.Q;\nEND_FUNCTION_BLOCK"}},
            {{"TON", "t1(IN := , PT := T#5s);"}, {"TOF", "t2(IN := , PT := T#5s);"}, {"TP", "t3(IN := , PT := T#1s);"},
                    {"CTU", "c1(CU := , R := , PV := 10);"}, {"CTD", "c2(CD := , LD := , PV := 10);"}, {"CTUD", "c3(CU := , CD := , R := , LD := , PV := 10);"},
                    {"R_TRIG", "R_TRIG(CLK := )"}, {"F_TRIG", "F_TRIG(CLK := )"}, {"SR", "sr1(S1 := , R := );"}, {"RS", "rs1(S := , R1 := );"},
                    {"PID", "pid1(PV := , SP := , KP := 1.0, TI := 10.0, MIN := 0.0, MAX := 100.0);"}, {"BLINK", "bl1(ENABLE := , TIMEHIGH := T#500ms, TIMELOW := T#500ms);"},
                    {"DRIVE_CTRL", "drv1(RUN := , REVERSE := FALSE, RESET := FALSE, PRESET := 0, STATUS := %IW8);"},
                    {"ROBOT_CTRL", "rob1(RUN := , RESET := FALSE, PROGRAM := 0, STEP := FALSE, INPUTS := 0, STATUS := %IW8, STEPW := %IW9, HOME := FALSE);"},
                    {"ROBOT_START", "rs1(START := , PROGRAM := 0, CTRL_IN := 0);"}, {"ROBOT_HOME", "rh1(HOME := , CTRL_IN := 0);"},
                    {"ROBOT_FAULT_RESET", "rr1(RESET := , CTRL_IN := 0);"}, {"ROBOT_DONE", "rd1(STATUS := %IW8);"},
                    {"HSC_CTRL", "hsc1(ENABLE := TRUE, RESET := FALSE, PRESET := FALSE, INVERT := FALSE, STATUS := %IW8, COUNT := %ID10);"},
                    {"MC_POWER", "pw1(ENABLE := , CTRL_IN := 0, STATUS := %IW8);"}, {"MC_RESET", "rs2(EXECUTE := , CTRL_IN := 0, STATUS := %IW8);"},
                    {"MC_MOVEABSOLUTE", "mv1(EXECUTE := , POSITION := 90, OVERRIDE := 0, CTRL_IN := 0, SETPOINT_IN := 0, STATUS := %IW8);"},
                    {"MC_MOVERELATIVE", "mr1(EXECUTE := , DISTANCE := 45, OVERRIDE := 0, CTRL_IN := 0, SETPOINT_IN := 0, STATUS := %IW8);"},
                    {"MC_MOVEVELOCITY", "mj1(EXECUTE := , VELOCITY := 60, OVERRIDE := 0, CTRL_IN := 0, SETPOINT_IN := 0, STATUS := %IW8);"},
                    {"MC_HOME", "mh1(EXECUTE := , CTRL_IN := 0, SETPOINT_IN := 0, STATUS := %IW8);"}, {"MC_STOP", "ms1(EXECUTE := , CTRL_IN := 0, SETPOINT_IN := 0, STATUS := %IW8);"},
                    {"MC_STATUS", "mst1(STATUS := %IW8);"}},
            {{"AND OR XOR NOT", " AND "}, {"= <> < > <= >=", " >= "}, {"+ - * / MOD **", " MOD "}, {"ABS SQRT", "ABS()"}, {"SIN COS LN EXP", "SIN()"}, {"MIN MAX", "MAX(a, b)"},
                    {"LIMIT", "LIMIT(0, x, 100)"}, {"SEL MUX", "SEL(g, a, b)"}, {"SHL SHR", "SHL(x, 1)"}, {"ROL ROR", "ROL(x, 1)"},
                    {"GT LT chain", "LT(a, b, c)"}, {"NORM_X", "NORM_X(MIN := 0.0, VALUE := x, MAX := 100.0)"}, {"SCALE_X", "SCALE_X(MIN := 0.0, VALUE := x, MAX := 100.0)"},
                    {"INT_TO_REAL", "INT_TO_REAL()"}, {"REAL_TO_INT", "REAL_TO_INT()"}, {"TRUNC", "TRUNC()"}, {"BOOL_TO_INT", "BOOL_TO_INT()"},
                    {"x_TO_y", "DINT_TO_REAL()"}},
            {{"LEN", "LEN(s)"}, {"LEFT RIGHT", "LEFT(s, 3)"}, {"MID", "MID(s, 3, 2)"}, {"CONCAT", "CONCAT(a, b)"}, {"FIND", "FIND(s, 'x')"},
                    {"INSERT", "INSERT(s, 'x', 1)"}, {"DELETE", "DELETE(s, 1, 1)"}, {"REPLACE", "REPLACE(s, 'x', 1, 1)"},
                    {"T# time", "T#1m30s"}, {"D# DT#", "DT#2025-01-31-12:30:00"}, {"DAY_OF_WEEK", "DAY_OF_WEEK(d)"}, {"GAME_TOD", "GAME_TOD()"}}};
    private static final String[] ST_GROUPS = {"st.g_statements", "st.g_declarations", "st.g_blocks", "st.g_operators", "st.g_strings"};
    private static final int[] ST_GROUP_COLORS = {0xFF1F4FB5, 0xFF2E7D32, 0xFF00838F, 0xFF8E24AA, 0xFFB36B00};
    private int stPalScroll;

    private void drawStPalette(GuiGraphics g, int y) {
        // rows: a header (snippet == null) or a snippet; the wheel scrolls the list
        List<Object[]> rows = new ArrayList<>();
        for (int gi = 0; gi < ST_SNIPPETS.length; gi++) {
            rows.add(new Object[] {gi, null});
            for (String[] sn : ST_SNIPPETS[gi]) rows.add(new Object[] {gi, sn});
        }
        int fit = Math.max(1, (PANE_Y1 - 6 - y) / 7);
        stPalScroll = Math.max(0, Math.min(stPalScroll, rows.size() - fit));
        hit(PAL_X0 + 1, y - 2, PAL_X1 - 1, PANE_Y1 - 1, null, d -> stPalScroll -= d * 2, null);
        for (int i = stPalScroll; i < rows.size() && y <= PANE_Y1 - 8; i++) {
            int gi = (Integer) rows.get(i)[0];
            String[] sn = (String[]) rows.get(i)[1];
            if (sn == null) {
                small(g, "▾ " + Tx.t(ST_GROUPS[gi]), PAL_X0 + 4, y, 0xFF4A5560, false);
            } else {
                if (hover(PAL_X0 + 2, y - 1, PAL_X1 - 2, y + 7)) fill(g, PAL_X0 + 2, y - 1, PAL_X1 - 2, y + 7, 0xFFE8F1FA);
                small(g, sn[0], PAL_X0 + 8, y, ST_GROUP_COLORS[gi], false);
                hit(PAL_X0 + 2, y - 1, PAL_X1 - 2, y + 7, k -> {
                    st.focused = true;
                    st.insert(sn[1]);
                }, d -> stPalScroll -= d * 2, List.of(Component.literal(sn[1].replace("\n", " / "))));
            }
            y += 7;
        }
        if (stPalScroll > 0) small(g, "▲", PAL_X1 - 8, PANE_Y0 + 14, GREY, false);
        if (stPalScroll < rows.size() - fit) small(g, "▼", PAL_X1 - 8, PANE_Y1 - 8, GREY, false);
    }

    // ---- text editing
    // ---- programs folder on this computer
    private java.nio.file.Path programsDir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("mcautomation").resolve("programs");
    }

    private void refreshPrograms() {
        List<String> out = new ArrayList<>();
        try {
            java.nio.file.Path d = programsDir();
            if (java.nio.file.Files.isDirectory(d)) try (var st = java.nio.file.Files.list(d)) {
                st.filter(q -> q.getFileName().toString().endsWith(".json")).sorted().forEach(q -> {
                    String n = q.getFileName().toString();
                    out.add(n.substring(0, n.length() - 5));
                });
            }
        } catch (java.io.IOException e) {
            saveMsg = e.getMessage();
            saveErr = true;
        }
        programs = out;
    }

    private static String safeName(String n) {
        String c = n.replaceAll("[^A-Za-z0-9_ -]", "_").trim();
        return c.isEmpty() ? "project" : c;
    }

    private void saveProject(String name) {
        LaptopBlockEntity b = be();
        if (b == null) return;
        String n = safeName(name);
        try {
            java.nio.file.Path d = programsDir();
            java.nio.file.Files.createDirectories(d);
            java.nio.file.Files.writeString(d.resolve(n + ".json"), com.jambonbeurre78.automation.station.ProjectFile.write(b.project), java.nio.charset.StandardCharsets.UTF_8);
            saveName = n;
            saveMsg = Component.translatable("nx.mcautomation.saved", n + ".json").getString();
            saveErr = false;
        } catch (java.io.IOException e) {
            saveMsg = e.getMessage();
            saveErr = true;
        }
        refreshPrograms();
    }

    private void openProject(String name) {
        try {
            String txt = java.nio.file.Files.readString(programsDir().resolve(name + ".json"), java.nio.charset.StandardCharsets.UTF_8);
            if (txt.length() > com.jambonbeurre78.automation.station.LaptopProjectPayload.MAX) {
                saveMsg = tr("nx.mcautomation.too_big");
                saveErr = true;
                return;
            }
            PacketDistributor.sendToServer(new com.jambonbeurre78.automation.station.LaptopProjectPayload(menu.pos, txt));
            saveName = name;
            saveMsg = Component.translatable("nx.mcautomation.opened_file", name + ".json").getString();
            saveErr = false;
        } catch (java.io.IOException e) {
            saveMsg = e.getMessage();
            saveErr = true;
        }
    }

    private void deleteProject(String name) {
        try {
            java.nio.file.Files.deleteIfExists(programsDir().resolve(name + ".json"));
            if (name.equals(saveName)) saveName = "";
            selFile = -1;
            saveMsg = Component.translatable("nx.mcautomation.deleted", name + ".json").getString();
            saveErr = false;
        } catch (java.io.IOException e) {
            saveMsg = e.getMessage();
            saveErr = true;
        }
        refreshPrograms();
    }

    private void startEdit(int kind, int index, String current) {
        commitEdit();
        editKind = kind;
        editIndex = index;
        edit.setLength(0);
        edit.append(current);
        editFresh = kind == E_PRESET;   // like a selected field: the first key replaces the value, Backspace clears it
    }

    private boolean editFresh;

    private void commitEdit() {
        if (editKind == 0) return;
        if (editKind == E_SAVENAME) {
            editKind = 0;
            saveProject(edit.toString());
            return;
        }
        if (editKind == E_PRESET) {
            editKind = 0;
            LaptopBlockEntity b = be();
            if (b == null || editIndex < 0 || editIndex >= b.project.rungs) return;
            boolean timer = b.project.outType[editIndex] != Plc.CTU && b.project.outType[editIndex] != Plc.CTD;
            Integer v = presetValue(b.project, edit.toString(), timer);
            if (v != null) {
                send(LaptopBlockEntity.PRESET, editIndex, 0, v);
                if (v >= 0) b.project.preset[editIndex] = v;   // shown at once, the server answers with the same
                saveMsg = "";
            } else {
                saveMsg = tr(timer ? "nx.mcautomation.preset.bad_time" : "nx.mcautomation.preset.bad_count");
                saveErr = true;
            }
            return;
        }
        if (editKind == E_DRIVE) {
            editKind = 0;
            driveCommit(editIndex, edit.toString());
            return;
        }
        if (editKind == E_ROBOT) {
            editKind = 0;
            robotCommit(editIndex, edit.toString());
            return;
        }
        if (editKind == E_SENSOR) {
            editKind = 0;
            sensorCommit(editIndex, edit.toString());
            return;
        }
        if (editKind == E_PIN) {
            commitPin(false);
            return;
        }
        if (editKind == E_NOTE || editKind == E_COND) {
            int kind = editKind;
            editKind = 0;
            LaptopBlockEntity b = be();
            if (b == null || editIndex < 0 || editIndex >= b.project.rungs) return;
            if (kind == E_NOTE) {
                send(LaptopBlockEntity.COMMENT_SET, editIndex, 0, 0, edit.toString());
                b.project.comments[editIndex] = Plc.cleanNote(edit.toString());
            } else {
                String c = Plc.cleanBox(edit.toString()).replace('\n', ' ').strip();
                send(LaptopBlockEntity.COND_SET, editIndex, 0, 0, c);
                b.project.conds[editIndex] = c;
            }
            return;
        }
        if (editKind == E_BOX) {
            editKind = 0;
            send(LaptopBlockEntity.BOX_SET, editIndex, 0, 0, edit.toString());
            LaptopBlockEntity b = be();
            if (b != null && editIndex >= 0 && editIndex < b.project.rungs) b.project.boxes[editIndex] = Plc.cleanBox(edit.toString());
            return;
        }
        if (editKind == E_NOVQ) {
            editKind = 0;
            novQ = edit.toString().trim();
            novScroll = 0;
            return;
        }
        if (editKind == E_NETIP) {
            editKind = 0;
            netCommit(editIndex, edit.toString());
            return;
        }
        if (editKind == E_TADDR) {
            editKind = 0;
            send(LaptopBlockEntity.TAG_ADDR, editIndex, -1, 0, edit.toString());
            return;
        }
        if (editKind == E_TVALUE) {
            editKind = 0;
            LaptopBlockEntity b = be();
            Float v = com.jambonbeurre78.automation.plc.TagType.parseValue(edit.toString(), b == null ? com.jambonbeurre78.automation.plc.TagType.REAL : b.project.tagType(editIndex));
            if (v != null && b != null) send(LaptopBlockEntity.VALUE_WRITE, editIndex, 0, 0, String.valueOf(v));
            return;
        }
        if (editKind == E_TFILTER) {
            editKind = 0;
            tagFilter = edit.toString().trim();
            tagScroll = 0;
            return;
        }
        int action = editKind == E_TITLE ? LaptopBlockEntity.TITLE : editKind == E_TAG ? LaptopBlockEntity.TAG_NAME
                : editKind == E_PLCNAME ? LaptopBlockEntity.PLC_RENAME : LaptopBlockEntity.TAG_COMMENT;
        send(action, editIndex, 0, 0, edit.toString());
        editKind = 0;
    }

    private static int parseCount(String text) {
        try {
            return Math.max(0, Integer.parseInt(text.trim()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** The last BOX code checked in the inspector, and its first error. */
    private String boxChecked = "", boxError = "";

    private void drawEditField(GuiGraphics g, int x0, int y0, int x1) { drawEditField(g, x0, y0, x1, false); }

    /** tail: a long text shows its end (where the caret is). */
    private void drawEditField(GuiGraphics g, int x0, int y0, int x1, boolean tail) {
        fill(g, x0, y0, x1, y0 + 10, WHITE);
        frame(g, x0, y0, x1, y0 + 10, 0xFF3A7BC8);
        String t = edit.toString();
        boolean caret = (System.currentTimeMillis() / 400) % 2 == 0 && !editFresh;
        if (editFresh) fill(g, x0 + 1, y0 + 1, x0 + 3 + smallWidth(t), y0 + 9, 0xFFB9D6F2);
        String shown = t + (caret ? "_" : "");
        if (tail) while (shown.length() > 1 && smallWidth(shown) > x1 - x0 - 4) shown = shown.substring(1);
        small(g, shown, x0 + 2, y0 + 2, TEXT, false);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (typeMenuOp != -2) return typeMenuChar(c);
        if (picker != null) {
            if (c >= 32 && c != 127 && c != '"' && picker.q.length() < 24) {
                picker.q.append(c);
                picker.sel = 0;
            }
            return true;
        }
        if (libOpen) {
            if (c >= 32 && c != 127 && libQ.length() < 40) {
                libQ.append(c);
                libSel = 0;
            }
            return true;
        }
        if (stEditing() && st.charTyped(c)) return true;
        if (hmiEditing() && hmi.charTyped(c)) return true;
        if (seqActive() && seqChar(c)) return true;
        if (editKind != 0) {
            boolean free = editKind == E_BOX || editKind == E_PIN || editKind == E_COND || editKind == E_NOTE || editKind == E_TITLE;
            int cap = editKind == E_BOX || editKind == E_PIN || editKind == E_COND ? Plc.MAX_BOX : editKind == E_NOTE || editKind == E_TITLE ? Plc.MAX_NOTE : Plc.MAX_TEXT;
            if (c >= 32 && c != 127 && (c != '"' || free) && edit.length() < cap) {
                if (editFresh) edit.setLength(0);
                editFresh = false;
                edit.append(c);
            }
            return true;
        }
        if (boxDlg) return true;
        return super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (typeMenuOp != -2) return typeMenuKey(be(), key);
        if (picker != null && pickerKey(key)) return true;
        if (seqActive() && seqKey(key)) return true;
        if (libOpen && libKey(key)) return true;
        if (boxDlg) {
            if (editKind == E_PIN && key == GLFW.GLFW_KEY_TAB) {
                commitPin(true);
                return true;
            }
            if (editKind == 0) {
                if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) closeBoxDialog();
                return true;
            }
        }
        if (stEditing() && key != GLFW.GLFW_KEY_ESCAPE && st.keyPressed(key)) return true;
        if (hmiEditing() && editKind == 0) {
            boolean typing = hmi.typing();
            if (hmi.keyPressed(key) || typing) return true;
        }
        if (stEditing() && key == GLFW.GLFW_KEY_ESCAPE) {
            st.focused = false;
            return true;
        }
        if (editKind != 0) {
            if (key == GLFW.GLFW_KEY_TAB && (editKind == E_TAG || editKind == E_TADDR || editKind == E_COMMENT) && be() != null) {
                nextField(be(), editKind, editIndex);   // keyboard entry of the tag table: name, type, address, comment, next row
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE && edit.length() > 0) {
                edit.setLength(editFresh ? 0 : edit.length() - 1);
                editFresh = false;
            }
            else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) commitEdit();
            else if (key == GLFW.GLFW_KEY_ESCAPE) editKind = 0;
            return true;
        }
        if (view == V_TAGS && be() != null && editKind == 0) {
            LaptopBlockEntity tb = be();
            List<Integer> rows = tagRows(tb.project);
            int at = rows.indexOf(selTag);
            if (key == GLFW.GLFW_KEY_DOWN && !rows.isEmpty()) {
                selTag = rows.get(Math.min(rows.size() - 1, at + 1));
                return true;
            }
            if (key == GLFW.GLFW_KEY_UP && !rows.isEmpty()) {
                selTag = rows.get(Math.max(0, at - 1));
                return true;
            }
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_F2) && tb.project.tags.containsKey(selTag)) {
                startEdit(E_TAG, selTag, tb.project.tagName(selTag));
                return true;
            }
            if (key == GLFW.GLFW_KEY_INSERT) {
                send(LaptopBlockEntity.TAG_ADD, Operand.M, newTagType.ordinal(), 0);
                return true;
            }
            if (key == GLFW.GLFW_KEY_F && Screen.hasControlDown()) {
                startEdit(E_TFILTER, 0, tagFilter);
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_S && Screen.hasControlDown()) {
            saveProject(saveName.isEmpty() ? "project" : saveName);
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE || key == GLFW.GLFW_KEY_BACKSPACE) {
            LaptopBlockEntity b = be();
            if (b != null) {
                if (view == V_MAIN && selNet >= 0) {
                    if (selCell == 12) send(LaptopBlockEntity.OUTPUT, selNet, 0, Plc.cell(Plc.NONE, 0));
                    else if (selCell >= 0) send(LaptopBlockEntity.CONTACT, selNet, selCell, 0);
                } else if (view == V_TAGS && selTag >= 0) {
                    send(LaptopBlockEntity.TAG_DEL, selTag, 0, 0);
                    selTag = -1;
                }
            }
            return true;
        }
        if (key != GLFW.GLFW_KEY_ESCAPE && minecraft != null && minecraft.options.keyInventory.matches(key, scan)) return true;
        return super.keyPressed(key, scan, mods);
    }

    // ---- mouse
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int x = (int) Math.floor((mx - ox) / s), y = (int) Math.floor((my - oy) / s);
        if (typeMenuOp != -2) {
            for (int[] r : typeMenuRows)
                if (x >= r[1] && x < r[3] && y >= r[2] && y < r[4]) {
                    chooseType(be(), r[0]);
                    return true;
                }
            typeMenuOp = -2;   // a click elsewhere closes it
            return true;
        }
        if (picker != null) {
            Picker k = picker;
            LaptopBlockEntity b = be();
            for (int[] r : k.rows)
                if (x >= r[1] && x < r[3] && y >= r[2] && y < r[4]) {
                    if (b != null) pickApply(b.project, r[0]);
                    return true;
                }
            boolean inside = x >= k.x && x < k.x + PICK_W && y >= k.y && y < k.y + 14 + 12 * (PICK_ROWS + 1);
            if (inside) return true;
            picker = null;   // a click elsewhere closes it and goes on as usual
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.in(x, y) && h.click != null) {
                commitEdit();
                h.click.accept(button);
                return true;
            }
        }
        commitEdit();
        st.focused = false;
        if (hmiEditing()) hmi.mouseClicked(x, y, button);
        if (button == 1) tool = T_NONE;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (hmiEditing() && hmi.mouseDragged((mx - ox) / s, (my - oy) / s)) return true;
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (seqDragFrom >= 0 || seqDragOp != null) {
            mxl = (int) Math.round((mx - ox) / s);
            myl = (int) Math.round((my - oy) / s);
            seqRelease();
            return true;
        }
        if (hmiEditing() && hmi.mouseReleased()) return true;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int x = (int) Math.floor((mx - ox) / s), y = (int) Math.floor((my - oy) / s);
        int d = (int) Math.signum(sy);
        if (d == 0) return true;
        if (picker != null) {
            picker.sel = Math.max(0, picker.sel - d);
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.in(x, y) && h.wheel != null) {
                h.wheel.accept(d);
                return true;
            }
        }
        return true;
    }

    @Override
    public void onClose() {
        flushSt(true);
        commitEdit();
        super.onClose();
    }
}
