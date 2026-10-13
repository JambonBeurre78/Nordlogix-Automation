package com.jambonbeurre78.automation.station;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.RackModuleItem;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.net.bus.BusNetwork;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * The engineering laptop: the offline project (a program with its tags and network titles) and the link to the
 * cabinets it reaches on the bus. While someone uses it, it sends them a snapshot of the target cabinet (program, live
 * state, hardware) so the engineering tool can compare, monitor and diagnose without the cabinet being in view.
 */
public class LaptopBlockEntity extends BlockEntity {
    public final Plc project = new Plc();
    private int target;
    private final List<BlockPos> stations = new ArrayList<>();
    private int viewers, timer;
    // last message of the Info tab
    private String msgKey = "info.mcautomation.ready";
    private String[] msgArgs = new String[0];
    private boolean msgError;
    /** Client: the snapshot of the target cabinet, as last received. */
    public CompoundTag online = new CompoundTag();
    // ---- the project files (world/mcautomation/laptops/<id>/)
    private int id;
    private boolean autoDownload, fileDirty = true;
    private long fileTime = -1, fileSize = -1;
    private String fileText = "", statusText = "";
    private String fileMsg = "";
    private boolean fileError;

    public int id() {
        return id;
    }

    public LaptopBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.LAPTOP_BE.get(), pos, state);
    }

    // ---- link
    public List<BlockPos> stations() {
        return stations;
    }

    public int target() {
        return target;
    }

    private void refreshStations() {
        if (level == null) return;
        stations.clear();
        stations.addAll(BusNetwork.stations(level, worldPosition));
    }

    @Nullable
    public SectionBlockEntity head() {
        if (level == null || stations.isEmpty()) return null;
        BlockPos p = stations.get(Math.min(Math.max(target, 0), stations.size() - 1));
        if (!level.hasChunkAt(p)) return null;
        return level.getBlockEntity(p) instanceof SectionBlockEntity be && be.isHead() ? be : null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide && id == 0 && level.getServer() != null) {
            id = LaptopIds.next(level.getServer());
            setChanged();
        }
    }

    public void serverTick() {
        if (level != null && (level.getGameTime() + worldPosition.hashCode()) % 40 == 0) syncFiles();
        if (viewers <= 0) return;
        if (timer % 20 == 0) refreshStations();
        if (++timer % 4 == 0) sync();
    }

    public void open(Player player) {
        refreshStations();
        if (player instanceof ServerPlayer sp)
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new LaptopMenu(id, inv, worldPosition), Component.translatable("block.mcautomation.laptop")),
                    buf -> buf.writeBlockPos(worldPosition));
        sync();
    }

    public void viewerAdded() {
        viewers++;
    }

    public void viewerRemoved() {
        viewers = Math.max(0, viewers - 1);
    }

    private void message(boolean error, String key, Object... args) {
        msgKey = key;
        msgError = error;
        msgArgs = new String[args.length];
        for (int i = 0; i < args.length; i++) msgArgs[i] = String.valueOf(args[i]);
    }

    public Component messageText() {
        return Component.translatable(msgKey, (Object[]) msgArgs);
    }

    public boolean messageIsError() {
        return msgError;
    }

    // ---- actions from the engineering tool
    public static final int CONTACT = 0, OUTPUT = 1, PRESET = 2, GATE = 3, LANG = 4, TITLE = 5, TAG_NAME = 6, TAG_COMMENT = 7,
            TAG_ADD = 8, TAG_DEL = 9, TAG_ADDR = 10, CLEAR_NET = 11, NEW_PROJECT = 12, TARGET = 13, DOWNLOAD = 14, UPLOAD = 15,
            RUN = 16, MODIFY = 17, COMPILE = 18, FILE_WRITE = 19, FILE_RELOAD = 20, AUTO_DOWNLOAD = 21;

    public void apply(ServerPlayer player, int action, int a, int b, int c, String text) {
        CompoundTag before = project.programTag();
        applyAction(player, action, a, b, c, text);
        if (!project.programTag().equals(before)) fileDirty = true;
    }

    private void applyAction(ServerPlayer player, int action, int a, int b, int c, String text) {
        Plc p = project;
        boolean rungOk = a >= 0 && a < Plc.RUNGS;
        switch (action) {
            case CONTACT -> {
                int k = Plc.kind(c), op = Plc.op(c);
                if (!rungOk || b < 0 || b >= 2 * Plc.COLS || k > Plc.NC || (k != Plc.EMPTY && !Operand.valid(op))) return;
                p.contacts[a][b] = k == Plc.EMPTY ? 0 : c;
            }
            case OUTPUT -> {
                int t = Plc.kind(c), op = Plc.op(c);
                if (!rungOk || t > Plc.CRES || !Operand.valid(op)) return;
                p.outType[a] = t;
                p.outOp[a] = op;
            }
            case PRESET -> {
                if (!rungOk) return;
                p.preset[a] = Math.max(0, Math.min(c, 20 * 3600));
            }
            case GATE -> {
                if (!rungOk || b < 0 || b > 2 || c < Plc.AND || c > Plc.XOR || !p.isFbd(a)) return;
                p.gates[a] = Plc.withGate(p.gates[a], b, c);
            }
            case LANG -> {
                if (!rungOk) return;
                if (c != 0) p.gates[a] |= 1;
                else if (p.ladCompatible(a)) p.gates[a] = 0;
                else {
                    message(true, "info.mcautomation.no_lad", a + 1);
                    break;
                }
            }
            case TITLE -> {
                if (!rungOk) return;
                p.titles[a] = Plc.clean(text);
            }
            case TAG_NAME -> {
                if (!Operand.valid(a)) return;
                String n = Plc.clean(text).replace(' ', '_');
                if (n.isEmpty()) {
                    p.tags.remove(a);
                    break;
                }
                Integer other = p.findTag(n);
                if (other != null && other != a) {
                    message(true, "info.mcautomation.tag_used", n);
                    break;
                }
                if (!p.tags.containsKey(a) && p.tags.size() >= Plc.MAX_TAGS) return;
                p.tags.put(a, new String[]{n, p.tagComment(a)});
            }
            case TAG_COMMENT -> {
                if (!Operand.valid(a) || !p.tags.containsKey(a)) return;
                p.tags.put(a, new String[]{p.tagName(a), Plc.clean(text)});
            }
            case TAG_ADD -> {
                if (a < 0 || a >= Operand.SIZE.length) return;
                for (int i = 0; i < Operand.SIZE[a]; i++) {
                    int op = Operand.of(a, i);
                    if (!p.tags.containsKey(op)) {
                        p.autoTag(op);
                        break;
                    }
                }
            }
            case TAG_DEL -> p.tags.remove(a);
            case TAG_ADDR -> {
                if (!p.tags.containsKey(a) || !Operand.valid(b) || p.tags.containsKey(b)) return;
                p.tags.put(b, p.tags.remove(a));
            }
            case CLEAR_NET -> {
                if (!rungOk) return;
                java.util.Arrays.fill(p.contacts[a], 0);
                p.outType[a] = Plc.NONE;
                p.outOp[a] = 0;
                p.preset[a] = 0;
                p.gates[a] = 0;
                p.titles[a] = "";
            }
            case NEW_PROJECT -> {
                p.clearProgram();
                message(false, "info.mcautomation.new_project");
            }
            case TARGET -> {
                refreshStations();
                if (a < 0 || a >= stations.size()) return;
                target = a;
            }
            case COMPILE -> {
                p.tidyTags();
                Compiler.Result r = Compiler.check(p);
                report(r);
            }
            case DOWNLOAD -> download(player);
            case UPLOAD -> {
                SectionBlockEntity h = head();
                if (h == null) {
                    message(true, "info.mcautomation.no_device");
                    break;
                }
                p.copyProgramFrom(h.plc);
                p.tidyTags();
                message(false, "info.mcautomation.uploaded", plcName());
                beep(1.6f);
            }
            case RUN -> {
                SectionBlockEntity h = head();
                if (h == null) {
                    message(true, "info.mcautomation.no_device");
                    break;
                }
                if (c != 0 && !h.hardware().ok()) {
                    message(true, "info.mcautomation.cannot_run");
                    break;
                }
                if (c != 0) h.plc.running = true;
                else h.plc.stop();
                h.sync();
                message(false, c != 0 ? "info.mcautomation.run" : "info.mcautomation.stop", plcName());
            }
            case FILE_WRITE -> {
                fileDirty = true;
                syncFiles();
            }
            case FILE_RELOAD -> {
                fileText = "";
                fileTime = -1;
                syncFiles();
            }
            case AUTO_DOWNLOAD -> autoDownload = c != 0;
            case MODIFY -> {
                SectionBlockEntity h = head();
                if (h == null || Operand.area(a) != Operand.M || !Operand.valid(a)) return;
                h.plc.mem[Operand.index(a)] = c != 0;
                h.sync();
                message(false, "info.mcautomation.modified", Operand.address(a), c != 0 ? "TRUE" : "FALSE");
            }
            default -> { return; }
        }
        setChanged();
        sync();
    }

    private void report(Compiler.Result r) {
        if (r.network < 0) message(false, "info.mcautomation.compiled", r.errors, r.warnings);
        else message(r.errors > 0, "info.mcautomation.compiled_detail", r.errors, r.warnings, r.network,
                Component.translatable(r.key, r.detail).getString());
    }

    // ---- files
    /**
     * Writes project.json when the project changed in the game, reloads it when someone else changed it (an editor, an
     * AI assistant), keeps status.json up to date. Every 2 seconds; never throws.
     */
    public void syncFiles() {
        if (level == null || level.getServer() == null || id == 0) return;
        refreshStations();
        try {
            java.nio.file.Path dir = ProjectFiles.folder(level.getServer(), id);
            ProjectFiles.ensure(dir);
            java.nio.file.Path f = dir.resolve("project.json");
            if (fileDirty || !java.nio.file.Files.exists(f)) {
                String txt = ProjectFile.write(project);
                ProjectFiles.write(f, txt);
                fileText = txt;
                fileDirty = false;
                fileTime = java.nio.file.Files.getLastModifiedTime(f).toMillis();
                fileSize = java.nio.file.Files.size(f);
            } else {
                long t = java.nio.file.Files.getLastModifiedTime(f).toMillis(), sz = java.nio.file.Files.size(f);
                if (t != fileTime || sz != fileSize) {
                    fileTime = t;
                    fileSize = sz;
                    String txt = sz > ProjectFiles.MAX_BYTES ? null : java.nio.file.Files.readString(f);
                    if (txt == null) report(dir, List.of("project.json is larger than " + ProjectFiles.MAX_BYTES + " bytes"));
                    else if (!txt.equals(fileText)) {
                        fileText = txt;
                        reload(dir, txt);
                    }
                }
            }
            SectionBlockEntity h = head();
            String st = ProjectFiles.status(id, h, plcName(), project);
            if (!st.equals(statusText)) {
                statusText = st;
                ProjectFiles.write(dir.resolve("status.json"), st);
            }
        } catch (Exception e) {
            fileMsg = "Files: " + e.getMessage();
            fileError = true;
        }
    }

    private void reload(java.nio.file.Path dir, String txt) throws java.io.IOException {
        Plc np;
        try {
            np = ProjectFile.read(txt);
        } catch (ProjectFile.Problems e) {
            report(dir, e.list);
            return;
        }
        project.copyProgramFrom(np);
        Compiler.Result r = Compiler.check(project);
        StringBuilder out = new StringBuilder("OK: project.json loaded into laptop " + id + ".\n");
        out.append("Compile: ").append(r.errors).append(" error(s), ").append(r.warnings).append(" warning(s)");
        if (r.network > 0) out.append(". First: network ").append(r.network).append(": ")
                .append(Component.translatable(r.key, r.detail).getString());
        out.append("\n");
        boolean down = autoDownload && r.errors == 0 && head() != null;
        if (down) {
            download(null);
            out.append("Downloaded to ").append(plcName()).append(" (auto download is on).\n");
        } else if (autoDownload) out.append("Not downloaded: ").append(r.errors > 0 ? "compile errors" : "no controller connected").append(".\n");
        ProjectFiles.write(dir.resolve("errors.txt"), out.toString());
        fileMsg = "project.json reloaded" + (down ? " and downloaded" : "") + " (" + r.errors + " errors, " + r.warnings + " warnings)";
        fileError = r.errors > 0;
        if (!down) message(r.errors > 0, "info.mcautomation.reloaded", id, r.errors, r.warnings);
        setChanged();
        sync();
    }

    private void report(java.nio.file.Path dir, List<String> problems) throws java.io.IOException {
        StringBuilder out = new StringBuilder("NOT LOADED: project.json has " + problems.size() + " problem(s); the laptop keeps its previous project.\n");
        for (String s : problems) out.append("- ").append(s).append("\n");
        ProjectFiles.write(dir.resolve("errors.txt"), out.toString());
        fileMsg = problems.size() + " problem(s): " + problems.get(0);
        fileError = true;
        message(true, "info.mcautomation.reload_failed", problems.size(), problems.get(0));
        sync();
    }

    private void download(ServerPlayer player) {
        SectionBlockEntity h = head();
        if (h == null) {
            message(true, "info.mcautomation.no_device");
            return;
        }
        project.tidyTags();
        setChanged();
        Compiler.Result r = Compiler.check(project);
        if (r.errors > 0) {
            report(r);
            return;
        }
        if (h.hardware().cpuSlot < 0) {
            message(true, "info.mcautomation.no_cpu");
            return;
        }
        boolean run = h.plc.running;
        h.plc.copyProgramFrom(project);
        h.plc.running = run;
        h.programChanged();
        message(false, "info.mcautomation.downloaded", plcName(), r.warnings);
        beep(1.2f);
    }

    private void beep(float pitch) {
        if (level != null) level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.3f, pitch);
    }

    private String plcName() {
        return "PLC_" + (Math.min(Math.max(target, 0), Math.max(0, stations.size() - 1)) + 1);
    }

    // ---- snapshot of the target, for the client
    private CompoundTag snapshot() {
        CompoundTag t = new CompoundTag();
        t.putLongArray("Stations", stations.stream().mapToLong(BlockPos::asLong).toArray());
        t.putInt("Id", id);
        t.putBoolean("AutoDl", autoDownload);
        t.putString("FileMsg", fileMsg);
        t.putBoolean("FileErr", fileError);
        SectionBlockEntity h = head();
        if (h == null) return t;
        t.put("Prog", h.plc.programTag());
        CompoundTag st = new CompoundTag();
        h.plc.saveState(st);
        t.put("State", st);
        t.putInt("Fault", h.fault().ordinal());
        t.putInt("Energy", h.energy());
        t.putInt("Usage", h.usage());
        List<ItemStack> rack = h.rack();
        int[] kinds = new int[rack.size()];
        for (int i = 0; i < kinds.length; i++)
            kinds[i] = rack.get(i).getItem() instanceof RackModuleItem m ? m.kind.ordinal() + 1 : 0;
        t.putIntArray("Rack", kinds);
        Hardware hw = new Hardware(rack);
        int[] drv = new int[hw.drives.size() * 3];
        for (int k = 0; k < hw.drives.size(); k++)
            for (int j = 0; j < 3; j++) drv[k * 3 + j] = Hardware.driveParam(rack.get(hw.drives.get(k)), j);
        t.putIntArray("Drv", drv);
        return t;
    }

    public void sync() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ---- NBT and item
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Project", project.programTag());
        tag.putInt("Target", target);
        tag.putInt("Id", id);
        tag.putBoolean("AutoDownload", autoDownload);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        if (tag.contains("Project")) project.loadProgram(tag.getCompound("Project"));
        target = tag.getInt("Target");
        if (tag.contains("Id")) id = tag.getInt("Id");
        autoDownload = tag.getBoolean("AutoDownload");
        if (tag.contains("Online")) online = tag.getCompound("Online");
        if (tag.contains("Msg")) {
            CompoundTag m = tag.getCompound("Msg");
            msgKey = m.getString("Key");
            msgError = m.getBoolean("Error");
            ListTag args = m.getList("Args", Tag.TAG_STRING);
            msgArgs = new String[args.size()];
            for (int i = 0; i < msgArgs.length; i++) msgArgs[i] = args.getString(i);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        saveAdditional(t, reg);
        t.put("Online", snapshot());
        CompoundTag m = new CompoundTag();
        m.putString("Key", msgKey);
        m.putBoolean("Error", msgError);
        ListTag args = new ListTag();
        for (String s : msgArgs) args.add(StringTag.valueOf(s));
        m.put("Args", args);
        t.put("Msg", m);
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** The project travels with the laptop item. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder b) {
        super.collectImplicitComponents(b);
        CompoundTag t = new CompoundTag();
        t.put("Project", project.programTag());
        t.putInt("Id", id);
        b.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput in) {
        super.applyImplicitComponents(in);
        CompoundTag t = in.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (t.contains("Project")) project.loadProgram(t.getCompound("Project"));
        if (t.getInt("Id") > 0) id = t.getInt("Id");
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Project");
        tag.remove("Id");
    }
}
