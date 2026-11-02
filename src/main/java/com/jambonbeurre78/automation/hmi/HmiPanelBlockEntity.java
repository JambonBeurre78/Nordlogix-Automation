package com.jambonbeurre78.automation.hmi;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.Config;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import com.jambonbeurre78.automation.scada.PlantData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The HMI panel: a node of the ME network. Panels side by side make one screen ({@link HmiLayout}); its master holds the
 * screens made in the HMI editor ({@link HmiConfig}), reads their tags and sends the face to the players nearby twice a
 * second, so the screen is live in the world without opening anything. Clicking an element on the face works it.
 */
public class HmiPanelBlockEntity extends GridBlockEntity {
    /** Players nearer than this see the screen live. */
    public static final double LIVE_RANGE = 48;
    public static final int TREND = 60;
    private final PlantData.History history = new PlantData.History();
    private int viewers;
    private CompoundTag config = HmiConfig.empty();
    private boolean configSent;
    private int screen;
    private String name = "";
    private final Map<Integer, float[]> trends = new HashMap<>();
    /** Momentary buttons to release: tag, release time. */
    private final List<Object[]> release = new ArrayList<>();
    /** Client: the last snapshot received. */
    public CompoundTag data = new CompoundTag();
    /** Client: tag values of the shown screen's elements (NaN = unknown tag), and trends by element. */
    public float[] vals = new float[0];
    /** The values of the elements as text by the data type of their tag (empty: a plain number). */
    public String[] fmts = new String[0];
    public final Map<Integer, float[]> clientTrends = new HashMap<>();

    public HmiPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.HMI_BE.get(), pos, state, "hmi_panel");
    }

    @Override
    protected Set<Direction> exposedSides() {
        return EnumSet.allOf(Direction.class);
    }

    public CompoundTag config() { return config; }

    public int screen() { return screen; }

    public String name() { return name; }

    public void setName(String n) {
        name = HmiConfig.text(n);
        configSent = false;
        setChanged();
        sync();
    }

    public HmiLayout layout() {
        return level == null ? new HmiLayout(worldPosition, Direction.NORTH, 1, 1) : HmiLayout.of(level, worldPosition);
    }

    /** The master of this panel's screen (itself when alone). */
    public HmiPanelBlockEntity master() {
        HmiLayout l = layout();
        return !l.isMaster(worldPosition) && level != null && level.getBlockEntity(l.master()) instanceof HmiPanelBlockEntity m ? m : this;
    }

    public void open(Player player) {
        HmiPanelBlockEntity m = master();
        if (player instanceof ServerPlayer sp)
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new HmiMenu(id, inv, m.worldPosition), Component.translatable("block.mcautomation.hmi_panel")),
                    buf -> buf.writeBlockPos(m.worldPosition));
        m.sync();
    }

    public void viewerAdded() { viewers++; }

    public void viewerRemoved() { viewers = Math.max(0, viewers - 1); }

    public void setConfig(CompoundTag cfg) {
        config = HmiConfig.sanitize(cfg);
        screen = Math.max(0, Math.min(screen, HmiConfig.screens(config).size() - 1));
        trends.clear();
        configSent = false;
        setChanged();
        sync();
    }

    public void showScreen(int s) {
        int n = HmiConfig.screens(config).size();
        if (s < 0 || s >= n || s == screen) return;
        screen = s;
        trends.clear();
        setChanged();
        sync();
    }

    private boolean watched() {
        if (viewers > 0 || level == null) return viewers > 0;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        for (Player p : level.players()) if (p.distanceToSqr(c) < LIVE_RANGE * LIVE_RANGE) return true;
        return false;
    }

    public void serverTick() {
        if (level == null) return;
        long now = level.getGameTime();
        HmiLayout lay = layout();
        if (!lay.isMaster(worldPosition)) return;
        // a screen grown or shrunk: the new master takes the screens of the old one
        if (now % 20 == 7 && isDefault())
            for (BlockPos p : lay.members())
                if (!p.equals(worldPosition) && level.getBlockEntity(p) instanceof HmiPanelBlockEntity o && !o.isDefault()) {
                    config = o.config;
                    name = o.name;
                    o.config = HmiConfig.empty();
                    o.name = "";
                    o.setChanged();
                    configSent = false;
                    setChanged();
                    break;
                }
        for (int i = release.size() - 1; i >= 0; i--) {
            Object[] r = release.get(i);
            if (now >= (long) r[1]) {
                ((HmiTags.Ref) r[0]).write(0);
                release.remove(i);
            }
        }
        // the face is rebuilt and sent while someone is near (values twice a second, the plant snapshot once a second);
        // nobody near: the trends and the alarm log still go on, every 5 s
        boolean w = now % Config.hmiSync() == 0 && watched();
        if (grid() != null && (now % 20 == 0 && (w || now % 100 == 0))) {
            data = PlantData.build(grid(), level, history);
            dataFresh = true;
        }
        if (now % 20 == 0 && grid() != null && hasTrends()) sampleTrends();
        if (w) sync();
    }

    /** The plant snapshot changed since the last packet (it goes once a second, the values twice). */
    private boolean dataFresh = true;

    private boolean hasTrends() {
        ListTag es = HmiConfig.elements(config, screen);
        for (int i = 0; i < es.size(); i++) if (es.getCompound(i).getInt("T") == HmiConfig.TREND) return true;
        return false;
    }

    private boolean isDefault() {
        return HmiConfig.screens(config).size() == 1 && HmiConfig.elements(config, 0).isEmpty() && name.isEmpty();
    }

    private void sampleTrends() {
        ListTag es = HmiConfig.elements(config, screen);
        HmiTags tags = grid() == null ? null : new HmiTags(grid());
        for (int i = 0; i < es.size(); i++) {
            if (es.getCompound(i).getInt("T") != HmiConfig.TREND || tags == null) continue;
            HmiTags.Ref r = tags.resolve(es.getCompound(i).getString("G"));
            float[] t = trends.computeIfAbsent(i, k -> {
                float[] a = new float[TREND];
                java.util.Arrays.fill(a, Float.NaN);
                return a;
            });
            System.arraycopy(t, 1, t, 0, TREND - 1);
            t[TREND - 1] = r == null ? Float.NaN : r.read();
        }
    }

    private float[] values() {
        ListTag es = HmiConfig.elements(config, screen);
        float[] v = new float[es.size()];
        fmts = new String[es.size()];
        java.util.Arrays.fill(fmts, "");
        HmiTags tags = grid() == null ? null : new HmiTags(grid());
        for (int i = 0; i < es.size(); i++) {
            CompoundTag e = es.getCompound(i);
            HmiTags.Ref r = tags == null || !HmiConfig.bound(e.getInt("T")) ? null : tags.resolve(e.getString("G"));
            v[i] = r == null ? Float.NaN : r.read();
            if (r != null) fmts[i] = r.text();
        }
        return v;
    }

    /** An operator touch at a pixel of the screen (server side): buttons, screen buttons, set points. */
    public boolean touch(Player player, float u, float v) {
        ListTag es = HmiConfig.elements(config, screen);
        for (int i = es.size() - 1; i >= 0; i--) {
            CompoundTag e = es.getCompound(i);
            int x = e.getInt("X"), y = e.getInt("Y"), w = e.getInt("W"), h = e.getInt("H"), t = e.getInt("T");
            if (u < x || v < y || u >= x + w || v >= y + h) continue;
            if (t == HmiConfig.NAV) {
                showScreen(e.getInt("K"));
                click();
                return true;
            }
            if (t != HmiConfig.BUTTON && t != HmiConfig.SETPOINT) continue;
            HmiTags.Ref r = grid() == null ? null : new HmiTags(grid()).resolve(e.getString("G"));
            if (r == null || !r.writable()) {
                player.displayClientMessage(Component.translatable("info.mcautomation.hmi.readonly", e.getString("G")), true);
                return true;
            }
            if (t == HmiConfig.BUTTON) switch (e.getInt("M")) {
                case HmiConfig.TOGGLE -> r.write(r.read() != 0 ? 0 : 1);
                case HmiConfig.SET -> r.write(1);
                case HmiConfig.RESET -> r.write(0);
                default -> {
                    r.write(1);
                    release.add(new Object[]{r, level.getGameTime() + 10});
                }
            }
            else {
                // left third: down a step, right third: up a step; the middle is typed on the GUI (setValue)
                float k = timeScale(r);
                float step = (e.getFloat("P") == 0 ? 1 : Math.abs(e.getFloat("P"))) * k;
                float val = r.read() + (u < x + w / 3f ? -step : u >= x + 2 * w / 3f ? step : 0);
                float lo = Math.min(e.getFloat("A"), e.getFloat("B")) * k, hi = Math.max(e.getFloat("A"), e.getFloat("B")) * k;
                r.write(Math.max(lo, Math.min(hi, val)));
            }
            click();
            sync();
            return true;
        }
        return false;
    }

    /** The step, range and typed values of a set point on a Time tag are in seconds (the tag holds milliseconds). */
    private static float timeScale(HmiTags.Ref r) {
        return r.type() == com.jambonbeurre78.automation.plc.TagType.TIME ? 1000f : 1f;
    }

    /**
     * A value typed by the operator into the set point i of the screen (12.5, 16#FF, or T#2s / 2s / 1500ms for a Time tag, so a
     * delay is changed from the HMI): written into the tag within the range of the element. Returns whether it was written.
     */
    public boolean setValue(Player player, int i, String text) {
        ListTag es = HmiConfig.elements(config, screen);
        if (i < 0 || i >= es.size() || es.getCompound(i).getInt("T") != HmiConfig.SETPOINT) return false;
        CompoundTag e = es.getCompound(i);
        HmiTags.Ref r = grid() == null ? null : new HmiTags(grid()).resolve(e.getString("G"));
        if (r == null || !r.writable()) {
            player.displayClientMessage(Component.translatable("info.mcautomation.hmi.readonly", e.getString("G")), true);
            return false;
        }
        var type = r.type() == null ? com.jambonbeurre78.automation.plc.TagType.REAL : r.type();
        Float v = com.jambonbeurre78.automation.plc.TagType.parseValue(text, type);
        if (v == null) {
            player.displayClientMessage(Component.translatable("info.mcautomation.hmi.bad_value", text), true);
            return false;
        }
        float k = timeScale(r);
        float lo = Math.min(e.getFloat("A"), e.getFloat("B")) * k, hi = Math.max(e.getFloat("A"), e.getFloat("B")) * k;
        r.write(Math.max(lo, Math.min(hi, v)));
        click();
        sync();
        return true;
    }

    /** A touch at a point of the world on the face. */
    public boolean touch(Player player, Vec3 hit) {
        float[] px = layout().pixel(hit);
        return px != null && touch(player, px[0], px[1]);
    }

    private void click() {
        if (level != null) level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.3f, 1.6f);
    }

    public void press(int plc, int op, boolean on) {
        if (grid() != null) PlantData.press(grid(), plc, op, on);
    }

    public void sync() {
        if (level == null || level.isClientSide) return;
        if (grid() != null && data.isEmpty()) data = PlantData.build(grid(), level, history);
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- save and sync
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Hmi", config);
        tag.putInt("Screen", screen);
        tag.putString("Name", name);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        if (tag.contains("Hmi")) config = HmiConfig.sanitize(tag.getCompound("Hmi"));
        screen = Math.max(0, Math.min(tag.getInt("Screen"), HmiConfig.screens(config).size() - 1));
        name = tag.getString("Name");
    }

    private CompoundTag live(boolean full) {
        CompoundTag t = new CompoundTag();
        if (full || dataFresh) t.put("Data", data);
        if (!full) dataFresh = false;
        t.putInt("Screen", screen);
        t.putString("Name", name);
        float[] v = values();
        int[] bits = new int[v.length];
        for (int i = 0; i < v.length; i++) bits[i] = Float.floatToIntBits(v[i]);
        t.putIntArray("Vals", bits);
        ListTag fm = new ListTag();
        for (String f : fmts) fm.add(net.minecraft.nbt.StringTag.valueOf(f));
        t.put("Fmts", fm);
        ListTag tr = new ListTag();
        for (var e : trends.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putInt("I", e.getKey());
            int[] b = new int[TREND];
            for (int i = 0; i < TREND; i++) b[i] = Float.floatToIntBits(e.getValue()[i]);
            c.putIntArray("V", b);
            tr.add(c);
        }
        t.put("Tr", tr);
        if (full || !configSent) {
            t.put("Config", config);
            if (!full) configSent = true;
        }
        return t;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        return live(true);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider reg) {
        read(tag);
    }

    private void read(CompoundTag tag) {
        if (tag.contains("Data")) data = tag.getCompound("Data");
        screen = tag.getInt("Screen");
        name = tag.getString("Name");
        if (tag.contains("Config")) config = tag.getCompound("Config");
        int[] bits = tag.getIntArray("Vals");
        var fm = tag.getList("Fmts", net.minecraft.nbt.Tag.TAG_STRING);
        fmts = new String[fm.size()];
        for (int i = 0; i < fmts.length; i++) fmts[i] = fm.getString(i);
        vals = new float[bits.length];
        for (int i = 0; i < bits.length; i++) vals[i] = Float.intBitsToFloat(bits[i]);
        clientTrends.clear();
        for (var c : tag.getList("Tr", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            CompoundTag ct = (CompoundTag) c;
            int[] b = ct.getIntArray("V");
            float[] f = new float[b.length];
            for (int i = 0; i < b.length; i++) f[i] = Float.intBitsToFloat(b[i]);
            clientTrends.put(ct.getInt("I"), f);
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this, (be, reg) -> ((HmiPanelBlockEntity) be).live(false));
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider reg) {
        read(pkt.getTag());
    }
}
