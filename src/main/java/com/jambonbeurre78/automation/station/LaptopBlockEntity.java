package com.jambonbeurre78.automation.station;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.Hardware;
import com.jambonbeurre78.automation.cabinet.RackModuleItem;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import com.jambonbeurre78.automation.plc.Operand;
import com.jambonbeurre78.automation.plc.Plc;
import com.jambonbeurre78.automation.plc.TagType;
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
public class LaptopBlockEntity extends com.jambonbeurre78.automation.grid.GridBlockEntity {
    public final Plc project = new Plc();
    private final com.jambonbeurre78.automation.scada.PlantData.History scadaHistory = new com.jambonbeurre78.automation.scada.PlantData.History();
    private int target, ccSel = -1;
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
        super(Automation.LAPTOP_BE.get(), pos, state, "laptop");
    }

    // ---- link
    public List<BlockPos> stations() {
        return stations;
    }

    public int target() {
        return target;
    }

    @Override
    protected java.util.Set<net.minecraft.core.Direction> exposedSides() {
        return java.util.EnumSet.allOf(net.minecraft.core.Direction.class);
    }

    /** The cabinets reachable on the ME network: one entry per cabinet head, sorted by position. */
    public void refreshStations() {
        if (level == null) return;
        stations.clear();
        var g = grid();
        if (g == null) return;
        List<BlockPos> heads = new ArrayList<>();
        for (SectionBlockEntity be : g.getMachines(SectionBlockEntity.class))
            if (be.isHead()) heads.add(be.getBlockPos());
        heads.sort(java.util.Comparator.<BlockPos, BlockPos>comparing(p -> p));
        stations.addAll(heads);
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
        // the SCADA trend and alarm log run all the time (every 5 s; every second while someone looks at the laptop)
        if (level != null && level.getGameTime() % (viewers > 0 ? 20 : 100) == 0 && grid() != null)
            com.jambonbeurre78.automation.scada.PlantData.build(grid(), level, scadaHistory);
        if (level != null && (level.getGameTime() + worldPosition.hashCode()) % 40 == 0) syncFiles();
        if (viewers <= 0) return;
        if (timer % 20 == 0) refreshStations();
        if (++timer % com.jambonbeurre78.automation.Config.laptopSync() == 0) sync();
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
        if (viewers == 0) {
            netView = false;
            netOvView = false;
        }
    }

    // ---- network level 1: the address of the target PLC and the network page (only while the page is open)
    private boolean netView;
    private CompoundTag netPage = new CompoundTag();
    private long netPageAt = -100;
    // the network overview page: rebuilt on open, then every network.pageRefreshTicks
    private boolean netOvView;
    private CompoundTag netOv = new CompoundTag();
    private long netOvAt = Long.MIN_VALUE / 2;

    /** A fresh snapshot of the overview rows (what every action of the page is resolved against). */
    private java.util.List<com.jambonbeurre78.automation.net.NetOverview.Row> ovRows(@Nullable ServerPlayer viewer) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl) || grid() == null) return java.util.List.of();
        return com.jambonbeurre78.automation.net.NetOverviewBuilder.build(grid(), sl, viewer, worldPosition, level.getGameTime());
    }

    /** Locate / stop / run on a row of the overview. The row is found again server side by its id; its coordinates are never taken from the client. */
    private void netOvAct(ServerPlayer player, int action, String id) {
        if (level == null || player == null || !com.jambonbeurre78.automation.Config.netEnabled()) return;
        var rows = ovRows(player);
        var row = com.jambonbeurre78.automation.net.NetOverviewBuilder.find(rows, id);
        if (row == null) {
            message(true, "info.mcautomation.net_gone");
            return;
        }
        if (action == OV_LOCATE) {
            locate(player, row);
            return;
        }
        if (!row.isPlc() || !row.inReach()) {
            message(true, "info.mcautomation.ov_no_ctl");
            return;
        }
        var d = com.jambonbeurre78.automation.net.NetPage.find(com.jambonbeurre78.automation.net.NetPage.devices(grid(), level.getGameTime()), id);
        if (!(d instanceof SectionBlockEntity h)) {
            message(true, "info.mcautomation.net_gone");
            return;
        }
        if (!com.jambonbeurre78.automation.security.PlcAccess.mayControl(h, player)) {
            message(true, "info.mcautomation.locked", h.ownerName());
            return;
        }
        String nm = row.name();
        if (action == OV_RUN) {
            if (!h.hardware().ok()) {
                message(true, "info.mcautomation.cannot_run");
                return;
            }
            h.plc.start(false);
            message(false, "info.mcautomation.ov_run", nm);
        } else {
            h.plc.stop();
            message(false, "info.mcautomation.ov_stop", nm);
        }
        h.sync();
        netOvAt = Long.MIN_VALUE / 2;
    }

    /** A column of particles above the device (only for the player who asked) and a chat line with clickable coordinates. */
    private void locate(ServerPlayer player, com.jambonbeurre78.automation.net.NetOverview.Row row) {
        var pos = new BlockPos(row.x(), row.y(), row.z());
        String xyz = row.x() + " " + row.y() + " " + row.z();
        var dimKey = com.jambonbeurre78.automation.net.NetService.dimKey(row.dim());
        var text = Component.translatable("info.mcautomation.ov_locate", row.name().isEmpty() ? Component.translatable("nx.mcautomation.nov_kind." + row.kind()) : Component.literal(row.name()),
                Component.literal(xyz).withStyle(st -> st.withColor(0x3A7BC8).withUnderlined(true)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.COPY_TO_CLIPBOARD, xyz))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.translatable("info.mcautomation.ov_copy")))),
                row.dim());
        player.sendSystemMessage(text);
        if (level instanceof net.minecraft.server.level.ServerLevel sl && sl.dimension().equals(dimKey) && row.inReach())
            for (int i = 0; i < 40; i++)
                sl.sendParticles(player, net.minecraft.core.particles.ParticleTypes.END_ROD, true, pos.getX() + 0.5, pos.getY() + 0.5 + i * 0.5, pos.getZ() + 0.5, 1, 0.05, 0.1, 0.05, 0.0);
    }

    /** Sets the fixed address of a device (a = station index of a PLC, or -1 and "id address" in the text for any device of the page). */
    private void netAddr(ServerPlayer player, int a, String text) {
        if (level == null) return;
        if (!com.jambonbeurre78.automation.Config.netEnabled()) {
            message(true, "info.mcautomation.net_off");
            return;
        }
        com.jambonbeurre78.automation.net.NetDevice d = null;
        String ip = text;
        if (a >= 0) {
            if (a < stations.size() && level.hasChunkAt(stations.get(a)) && level.getBlockEntity(stations.get(a)) instanceof SectionBlockEntity s && s.isHead()) d = s;
        } else {
            int sp = text.indexOf(' ');
            String id = sp < 0 ? text : text.substring(0, sp);
            ip = sp < 0 ? "" : text.substring(sp + 1);
            d = com.jambonbeurre78.automation.net.NetPage.find(com.jambonbeurre78.automation.net.NetPage.devices(grid(), level.getGameTime()), id);
        }
        if (d == null) {
            message(true, "info.mcautomation.net_gone");
            return;
        }
        if (d instanceof SectionBlockEntity h && player != null && !com.jambonbeurre78.automation.security.PlcAccess.mayControl(h, player)) {
            message(true, "info.mcautomation.locked", h.ownerName());
            return;
        }
        if (d instanceof SectionBlockEntity h) h.ensureNet();
        var r = com.jambonbeurre78.automation.net.NetPage.setAddress(d, ip);
        switch (r.outcome()) {
            case OK -> message(false, ip.isBlank() ? "info.mcautomation.net_auto" : "info.mcautomation.net_set", ip.trim());
            case BAD_IP -> message(true, "info.mcautomation.net_bad", ip.trim());
            case DUPLICATE -> message(true, "info.mcautomation.net_dup", ip.trim(), r.holder());
            default -> message(true, "info.mcautomation.net_off");
        }
        netPageAt = -100;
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
            RUN = 16, MODIFY = 17, COMPILE = 18, FILE_WRITE = 19, FILE_RELOAD = 20, AUTO_DOWNLOAD = 21,
            CMP = 22, CALC = 23, BIND_ADD = 24, BIND_DEL = 25, BIND_DIR = 26, BIND_TAG = 27, VALUE_WRITE = 28, CC_SELECT = 29, DRIVE_PARAM = 30,
            BLOCK_SELECT = 31, BLOCK_ADD = 32, BLOCK_DEL = 33, BLOCK_RENAME = 34, BLOCK_CALL = 35,
            ST_SET = 36, PLC_RENAME = 37, BOX_SET = 38, ST_MODE = 39, DRIVE_TAGS = 40, ROBOT_TAGS = 41, COND_SET = 42, COMMENT_SET = 43, TAG_TYPE = 44, TAG_RETAIN = 45, HSC_TAGS = 46, SERVO_TAGS = 47,
            NET_ADDR = 48, NET_VIEW = 49, NET_OV_VIEW = 50, NET_OV_ACT = 51;
    /** Actions of the network overview (a of NET_OV_ACT). */
    public static final int OV_LOCATE = 0, OV_STOP = 1, OV_RUN = 2;

    public void apply(ServerPlayer player, int action, int a, int b, int c, String text) {
        CompoundTag before = project.programTag();
        applyAction(player, action, a, b, c, text);
        if (!project.programTag().equals(before)) fileDirty = true;
    }

    /**
     * Online change of a preset: the running controller takes the new value of network r of the block being edited at once,
     * without a download, when it holds the same network (same block, same output) and the player may command it.
     */
    private void pushPreset(@javax.annotation.Nullable ServerPlayer player, int r) {
        SectionBlockEntity h = head();
        Plc live = h == null ? null : h.plc;
        if (live == null || project.active >= live.blocks.size()) return;
        Plc.Block lb = live.blocks.get(project.active), pb = project.blocks.get(project.active);
        if (r >= lb.rungs || lb.outType[r] != pb.outType[r] || lb.outOp[r] != pb.outOp[r] || lb.outType[r] == Plc.NONE) return;
        if (player != null && !com.jambonbeurre78.automation.security.PlcAccess.mayControl(h, player)) return;
        lb.preset[r] = pb.preset[r];
        h.sync();
    }

    /** Actions that command the controller itself (the laptop's own project is anybody's). */
    private static boolean commandsController(int action) {
        return action == DOWNLOAD || action == RUN || action == DRIVE_PARAM || action == PLC_RENAME || action == VALUE_WRITE || action == MODIFY;
    }

    private void applyAction(ServerPlayer player, int action, int a, int b, int c, String text) {
        if (player != null && commandsController(action)) {
            SectionBlockEntity h = null;
            if (action == PLC_RENAME) {
                if (a >= 0 && a < stations.size() && level != null && level.hasChunkAt(stations.get(a)) && level.getBlockEntity(stations.get(a)) instanceof SectionBlockEntity s) h = s;
            } else h = head();
            if (h != null && !com.jambonbeurre78.automation.security.PlcAccess.mayControl(h, player)) {
                message(true, "info.mcautomation.locked", h.ownerName());
                player.displayClientMessage(Component.translatable("message.mcautomation.locked", h.ownerName()), true);
                sync();
                return;
            }
        }
        Plc p = project;
        boolean rungOk = a >= 0 && a < p.rungs;
        switch (action) {
            case CONTACT -> {
                int k = Plc.kind(c), op = Plc.op(c);
                if (!rungOk || b < 0 || b >= 2 * p.cols || k > Plc.NEG || (k != Plc.EMPTY && !Operand.valid(op))) return;
                p.contacts[a][b] = k == Plc.EMPTY ? 0 : c;
            }
            case OUTPUT -> {
                int t = Plc.kind(c), op = Plc.op(c);
                if (!rungOk || t > Plc.CRES && t != Plc.TP && t != Plc.CTD && t != Plc.BOX || !Operand.valid(op)) return;
                p.outType[a] = t;
                p.outOp[a] = op;
            }
            case PRESET -> {
                if (!rungOk) return;
                boolean timer = p.outType[a] == Plc.TON || p.outType[a] == Plc.TOF || p.outType[a] == Plc.TP;
                if (c < 0) {
                    // bound to a tag: a Time word of a timer, a number for a counter (a new tag gets the Time type)
                    int op = Plc.presetOp(c);
                    if (!Operand.valid(op) || !Operand.numeric(op)) return;
                    boolean fresh = !p.tags.containsKey(op);
                    p.autoTag(op);
                    if (fresh && timer) p.setTagType(op, com.jambonbeurre78.automation.plc.TagType.TIME);
                    p.preset[a] = c;
                } else p.preset[a] = Math.min(c, timer ? Plc.MAX_PT : Plc.MAX_PV);
                pushPreset(player, a);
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
                p.titles[a] = Plc.cleanNote(text);
            }
            case TAG_NAME -> {
                if (!Operand.valid(a)) return;
                String n = Plc.clean(text).replace(' ', '_');
                if (n.isEmpty()) {
                    p.removeTag(a);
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
                // a = area (the I, Q or M family for the sizes), b = data type (default: the type of the area)
                if (a < 0 || a >= Operand.SIZE.length) return;
                int base = Operand.of(a, 0), fam = TagType.family(base);
                TagType ty = TagType.byOrdinal(b);
                if (ty == null || Operand.numeric(base) && !ty.isWord()) ty = TagType.inferred(base);
                if (!ty.isBit() && fam < 0) ty = TagType.BOOL;
                int op = -1;
                if (ty.isBit()) {
                    for (int i = 0; i < Operand.SIZE[a] && op < 0; i++) {
                        int o = Operand.of(a, i);
                        if (!p.tags.containsKey(o) && p.tagOverlaps(o, ty).isEmpty()) op = o;
                    }
                } else op = p.nextFree(ty, fam);
                if (op < 0) {
                    message(true, "info.mcautomation.tag_no_free", ty.label);
                    break;
                }
                p.autoTag(op);
                if (!p.tags.containsKey(op)) {
                    message(true, "info.mcautomation.tag_full", Plc.MAX_TAGS);
                    break;
                }
                p.setTagType(op, ty);
                p.tagPinned.add(op);   // made by hand: a download must not tidy it away
            }
            case TAG_DEL -> p.removeTag(a);
            case TAG_ADDR -> {
                // a = the cell now, b = the cell wanted (-1 with a text: the address typed, validated against the data type)
                if (!p.tags.containsKey(a)) return;
                TagType ty = p.tagType(a);
                int to = b;
                if (text != null && !text.isBlank()) {
                    to = ty.parseAddress(text);
                    if (to < 0) {
                        message(true, "info.mcautomation.tag_addr_bad", text.trim(), ty.label, ty.address(Operand.of(ty.isWord() ? Operand.MW : Operand.M, 0)));
                        break;
                    }
                }
                if (!Operand.valid(to) || !ty.fits(to)) {
                    message(true, "info.mcautomation.tag_addr_bad", String.valueOf(text), ty.label, ty.address(Operand.of(ty.isWord() ? Operand.MW : Operand.M, 0)));
                    break;
                }
                if (to == a) break;
                if (p.tags.containsKey(to)) {
                    message(true, "info.mcautomation.tag_addr_used", ty.address(to), p.tagName(to));
                    break;
                }
                var clash = p.tagOverlaps(to, ty);
                p.tags.put(to, p.tags.remove(a));
                p.tagPinned.add(to);
                p.tagTypes.remove(a);
                p.setTagType(to, ty);
                if (p.tagRetain.remove(a)) p.tagRetain.add(to);
                if (!clash.isEmpty()) message(true, "info.mcautomation.tag_overlap", ty.address(to), p.tagAddress(clash.get(0)), p.tagName(clash.get(0)));
            }
            case TAG_TYPE -> {
                TagType ty = TagType.byOrdinal(b);
                if (ty == null || !p.tags.containsKey(a)) return;
                p.tagPinned.add(a);
                int op = a;
                if (!ty.fits(op)) {
                    // another size: the tag moves to the next free address of that size in the same family
                    int fam = TagType.family(op);
                    int to = fam < 0 ? -1 : p.nextFree(ty, fam);
                    if (to < 0) {
                        message(true, "info.mcautomation.tag_no_free", ty.label);
                        break;
                    }
                    p.tags.put(to, p.tags.remove(op));
                    p.tagPinned.add(to);
                    p.tagTypes.remove(op);
                    if (p.tagRetain.remove(op) && (Operand.area(to) == Operand.M || Operand.area(to) == Operand.MW)) p.tagRetain.add(to);
                    op = to;
                }
                p.setTagType(op, ty);
                var clash = p.tagOverlaps(op, ty);
                if (!clash.isEmpty()) message(true, "info.mcautomation.tag_overlap", p.tagAddress(op), p.tagAddress(clash.get(0)), p.tagName(clash.get(0)));
            }
            case TAG_RETAIN -> {
                if (!p.tags.containsKey(a)) return;
                if (Operand.area(a) != Operand.M && Operand.area(a) != Operand.MW) {
                    message(true, "info.mcautomation.tag_retain_na", p.tagName(a));
                    break;
                }
                if (b != 0) p.tagRetain.add(a);
                else p.tagRetain.remove(a);
            }
            case CLEAR_NET -> {
                if (!rungOk) return;
                java.util.Arrays.fill(p.contacts[a], 0);
                p.outType[a] = Plc.NONE;
                p.outOp[a] = 0;
                p.preset[a] = 0;
                p.gates[a] = 0;
                p.titles[a] = "";
                p.comments[a] = "";
                p.conds[a] = "";
                p.boxes[a] = "";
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
                if (c != 0) h.plc.start(c == 2);   // 1 warm restart, 2 cold restart
                else h.plc.stop();
                h.sync();
                message(false, c == 2 ? "info.mcautomation.run_cold" : c != 0 ? "info.mcautomation.run" : "info.mcautomation.stop", plcName());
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
            case CC_SELECT -> ccSel = a;
            case DRIVE_TAGS -> {
                // the cyclic words of network card slot a as named tags (name = the text, or DRIVEn)
                if (a < 0 || a >= com.jambonbeurre78.automation.drive.DriveBus.MAX_SLOTS) return;
                String base = Plc.clean(text).replace(' ', '_');
                if (base.isEmpty()) base = "Drive" + (a + 1);
                int[] ops = {Operand.of(Operand.QW, com.jambonbeurre78.automation.drive.DriveBus.qwControl(a)),
                        Operand.of(Operand.QW, com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwStatus(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwCurrent(a))};
                String[] names = {"_Control", "_Setpoint", "_Status", "_Speed", "_Current"};
                for (int i = 0; i < ops.length; i++) {
                    String n = base + names[i];
                    Integer other = p.findTag(n);
                    if (other != null && other != ops[i]) continue;
                    if (!p.tags.containsKey(ops[i]) && p.tags.size() >= Plc.MAX_TAGS) break;
                    p.tags.put(ops[i], new String[]{n, p.tagComment(ops[i])});
                }
            }
            case ROBOT_TAGS -> {
                // the cyclic words of network card slot a as named tags (name = the text, or ROBOTn)
                if (a < 0 || a >= com.jambonbeurre78.automation.drive.DriveBus.MAX_SLOTS) return;
                String base = Plc.clean(text).replace(' ', '_');
                if (base.isEmpty()) base = "Robot" + (a + 1);
                int[] ops = {Operand.of(Operand.QW, com.jambonbeurre78.automation.drive.DriveBus.qwControl(a)),
                        Operand.of(Operand.QW, com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwStatus(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(a))};
                String[] names = {"_Control", "_Override", "_Status", "_Step"};
                for (int i = 0; i < ops.length; i++) {
                    String n = base + names[i];
                    Integer other = p.findTag(n);
                    if (other != null && other != ops[i]) continue;
                    if (!p.tags.containsKey(ops[i]) && p.tags.size() >= Plc.MAX_TAGS) break;
                    p.tags.put(ops[i], new String[]{n, p.tagComment(ops[i])});
                }
            }
            case HSC_TAGS, SERVO_TAGS -> {
                // the cyclic words of a counter / servo slot a as typed tags (position, count and set point are DINT)
                if (a < 0 || a >= com.jambonbeurre78.automation.drive.DriveBus.MAX_SLOTS) return;
                boolean servo = action == SERVO_TAGS;
                String base = Plc.clean(text).replace(' ', '_');
                if (base.isEmpty()) base = (servo ? "Servo" : "Counter") + (a + 1);
                int[] ops = {Operand.of(Operand.QW, com.jambonbeurre78.automation.drive.DriveBus.qwControl(a)),
                        Operand.of(Operand.QW, com.jambonbeurre78.automation.drive.DriveBus.qwSetpoint(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwStatus(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwSpeed(a)),
                        Operand.of(Operand.IW, com.jambonbeurre78.automation.drive.DriveBus.iwCurrent(a))};
                String[] names = servo ? new String[]{"_Control", "_Setpoint", "_Status", "_Speed", "_Position"} : new String[]{"_Control", "_Preset", "_Status", "_Rpm", "_Count"};
                TagType[] types = {TagType.INT, TagType.DINT, TagType.INT, TagType.INT, TagType.DINT};
                for (int i = 0; i < ops.length; i++) {
                    String n = base + names[i];
                    Integer other = p.findTag(n);
                    if (other != null && other != ops[i]) continue;
                    if (!p.tags.containsKey(ops[i]) && p.tags.size() >= Plc.MAX_TAGS) break;
                    p.tags.put(ops[i], new String[]{n, p.tagComment(ops[i])});
                    p.tagTypes.put(ops[i], types[i]);
                }
            }
            case DRIVE_PARAM -> {
                SectionBlockEntity h = head();
                if (h == null || b < 0 || b > 2) return;
                List<SectionBlockEntity> secs = h.sectionEntities();
                Hardware hw = new Hardware(h.rack());
                if (a < 0 || a >= hw.drives.size()) return;
                int slot = hw.drives.get(a), sec = slot / SectionBlockEntity.SLOTS, idx = slot % SectionBlockEntity.SLOTS;
                if (sec >= secs.size()) return;
                ItemStack st = secs.get(sec).slots.getStackInSlot(idx);
                Hardware.setDriveParam(st, b, c);
                secs.get(sec).slots.setStackInSlot(idx, st);
                secs.get(sec).setChanged();
                sync();
            }
            case CMP -> {
                if (a < 0 || a >= Plc.CMPS || b < 0 || b > Plc.NE || (c != 0 && !Operand.numeric(c))) return;
                float[] bv = new float[1];
                int bop = src(text, bv);
                if (bop == -2) return;
                p.cmpOp[a] = b;
                p.cmpA[a] = c;
                p.cmpB[a] = bop;
                p.cmpBVal[a] = bv[0];
                if (b != Plc.CMP_NONE) p.autoTag(Operand.of(Operand.X, a));
            }
            case BLOCK_SELECT -> p.select(a);
            case BLOCK_ADD -> {
                int i = p.addBlock();
                if (i < 0) message(true, "info.mcautomation.too_many_blocks", p.maxBlocks - 1);
                else {
                    if (a == 1) p.blocks.get(i).st = Plc.ST_TEMPLATE;
                    p.select(i);
                }
            }
            case NET_ADDR -> netAddr(player, a, text);
            case NET_OV_VIEW -> {
                netOvView = a != 0 && com.jambonbeurre78.automation.Config.netEnabled();
                netOvAt = Long.MIN_VALUE / 2;
            }
            case NET_OV_ACT -> netOvAct(player, a, text);
            case NET_VIEW -> {
                netView = a != 0 && com.jambonbeurre78.automation.Config.netEnabled();
                netPageAt = -100;
            }
            case PLC_RENAME -> {
                if (a < 0 || a >= stations.size() || level == null || !level.hasChunkAt(stations.get(a))) return;
                if (level.getBlockEntity(stations.get(a)) instanceof SectionBlockEntity h) {
                    h.setPlcName(text);
                    message(false, "info.mcautomation.plc_renamed", stationName(a));
                }
            }
            case ST_MODE -> {
                // c = 1: compatibility mode (first language version), 2: IEC types
                if (a > 0 && a < p.blocks.size() && p.blocks.get(a).st != null) p.blocks.get(a).stLegacy = c == 1;
            }
            case COND_SET -> {
                if (rungOk) p.conds[a] = Plc.cleanBox(text).replace('\n', ' ').strip();
            }
            case COMMENT_SET -> {
                if (rungOk) p.comments[a] = Plc.cleanNote(text);
            }
            case BOX_SET -> {
                if (rungOk && p.outType[a] == Plc.BOX) p.boxes[a] = Plc.cleanBox(text);
            }
            case ST_SET -> {
                if (a > 0 && a < p.blocks.size() && p.blocks.get(a).st != null && text.length() <= Plc.MAX_ST) p.blocks.get(a).st = Plc.cleanSt(text);
            }
            case BLOCK_DEL -> {
                if (a > 0 && a < p.blocks.size()) p.removeBlock(a);
            }
            case BLOCK_RENAME -> {
                String n = Plc.clean(text).replace(' ', '_');
                if (a > 0 && a < p.blocks.size() && n.matches("[A-Za-z_][A-Za-z0-9_]*") && p.blockIndex(n) < 0) p.blocks.get(a).name = n;
            }
            case BLOCK_CALL -> {
                if (rungOk && b > 0 && b < p.blocks.size() && b != p.active) {
                    p.outType[a] = Plc.CALL;
                    p.outOp[a] = b;
                }
            }
            case CALC -> calc(a, b, c, text);
            case BIND_ADD -> {
                int sep = text.indexOf('|');
                if (sep <= 0 || p.binds.size() >= Plc.MAX_BINDS) return;
                String per = Plc.clean(text.substring(0, sep)), met = Plc.clean(text.substring(sep + 1));
                if (per.isEmpty() || met.isEmpty()) return;
                boolean out = met.matches("(?i)(set|start|stop|toggle|enable|disable|activate|turn|push|write|apply|open|close|reset).*");
                int word = -1;
                for (int i = 0; i < Operand.SIZE[Operand.MW] && word < 0; i++) {
                    int op = Operand.of(Operand.MW, i);
                    boolean used = false;
                    for (String[] x : p.binds) used |= x[3].equals(Operand.address(op));
                    if (!used && !p.tags.containsKey(op)) word = op;
                }
                if (word < 0) {
                    message(true, "info.mcautomation.no_free_word");
                    break;
                }
                String base = (per.replaceAll("^[a-z_]+:", "").replaceAll("[^A-Za-z0-9]+", "_") + "_" + met.replaceAll("[^A-Za-z0-9]+", "_"));
                base = base.replaceAll("^_+", "");
                if (base.isEmpty() || !Character.isLetter(base.charAt(0))) base = "P_" + base;
                String name = Plc.clean(base.length() > Plc.MAX_TEXT ? base.substring(base.length() - Plc.MAX_TEXT) : base).replace(' ', '_');
                if (name.isEmpty() || !Character.isLetter(name.charAt(0))) name = "P_" + name;
                String uniq = name;
                for (int n = 2; p.findTag(uniq) != null; n++) uniq = Plc.clean(name.substring(0, Math.min(name.length(), Plc.MAX_TEXT - 3)) + "_" + n);
                p.tags.put(word, new String[]{uniq, per + " / " + met});
                p.binds.add(new String[]{per, met, out ? "out" : "in", Operand.address(word)});
            }
            case BIND_DEL -> {
                if (a < 0 || a >= p.binds.size()) return;
                p.binds.remove(a);
            }
            case BIND_DIR -> {
                if (a < 0 || a >= p.binds.size()) return;
                String[] bd = p.binds.get(a);
                bd[2] = bd[2].equals("in") ? "out" : "in";
            }
            case BIND_TAG -> {
                if (a < 0 || a >= p.binds.size() || !Operand.valid(c) || !(Operand.numeric(c) || Operand.area(c) == Operand.M)) return;
                p.binds.get(a)[3] = Operand.address(c);
                p.autoTag(c);
            }
            case VALUE_WRITE -> {
                SectionBlockEntity h = head();
                if (h == null || !Operand.valid(a)) return;
                try {
                    float v = Float.parseFloat(text.trim());
                    if (Operand.area(a) == Operand.MW) h.plc.mw[Operand.index(a)] = v;
                    else if (Operand.area(a) == Operand.M) h.plc.mem[Operand.index(a)] = v != 0;
                    else return;
                    h.sync();
                } catch (NumberFormatException e) {
                    return;
                }
            }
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

    /** "r<operand>" / "c<constant>" / "-" into (operand or -1, constant); -2 when it cannot be read. */
    private static int src(String t, float[] val) {
        if (t == null || t.isEmpty()) return -2;
        try {
            if (t.charAt(0) == 'r') {
                int op = Integer.parseInt(t.substring(1));
                return Operand.numeric(op) ? op : -2;
            }
            if (t.charAt(0) == 'c') {
                float v = Float.parseFloat(t.substring(1));
                if (!Float.isFinite(v)) return -2;
                val[0] = Math.max(-1e7f, Math.min(1e7f, v));
                return -1;
            }
        } catch (NumberFormatException e) {
            return -2;
        }
        return -2;
    }

    /** CALC k: op in b, destination in c, text = "A=<src>;B=<src>;E=<bit operand or ->;P=a,b,c,d". */
    private void calc(int k, int op, int dst, String text) {
        Plc p = project;
        if (k < 0 || k >= Plc.CALCS || op < 0 || op > Plc.SCALE) return;
        if (op == Plc.CALC_NONE) {
            p.calcOp[k] = 0;
            return;
        }
        if (!Operand.numeric(dst) || Operand.area(dst) == Operand.IW) return;
        float[] av = new float[1], bv = new float[1];
        int aop = -2, bop = -1, en = -1;
        float[] pv = new float[4];
        for (String part : text.split(";")) {
            if (part.length() < 3) continue;
            String key = part.substring(0, 2), val = part.substring(2);
            switch (key) {
                case "A=" -> aop = src(val, av);
                case "B=" -> bop = src(val, bv);
                case "E=" -> {
                    try {
                        en = val.equals("-") ? -1 : Integer.parseInt(val);
                    } catch (NumberFormatException e) {
                        return;
                    }
                    if (en >= 0 && !Operand.valid(en)) return;
                }
                case "P=" -> {
                    String[] q = val.split(",");
                    for (int i = 0; i < 4 && i < q.length; i++) {
                        try {
                            pv[i] = Float.parseFloat(q[i]);
                        } catch (NumberFormatException e) {
                            return;
                        }
                    }
                }
                default -> { }
            }
        }
        if (aop == -2) return;
        p.calcOp[k] = op;
        p.calcDst[k] = dst;
        p.calcA[k] = aop;
        p.calcAVal[k] = av[0];
        p.calcB[k] = bop == -2 ? -1 : bop;
        p.calcBVal[k] = bv[0];
        p.calcEn[k] = en;
        System.arraycopy(pv, 0, p.calcP[k], 0, 4);
        p.autoTag(dst);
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

    /** A project opened from the player's programs folder: replaces the laptop's project (not downloaded to the controller). */
    public void loadProjectText(String txt) {
        Plc np;
        try {
            np = ProjectFile.read(txt);
        } catch (ProjectFile.Problems e) {
            message(true, "info.mcautomation.open_failed", e.list.isEmpty() ? "?" : e.list.get(0));
            sync();
            return;
        }
        project.copyProgramFrom(np);
        fileDirty = true;
        Compiler.Result r = Compiler.check(project);
        message(r.errors > 0, "info.mcautomation.opened", r.errors, r.warnings);
        setChanged();
        sync();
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
            refuse(player, "info.mcautomation.no_device");
            return;
        }
        project.tidyTags();
        setChanged();
        Compiler.Result r = Compiler.check(project);
        if (r.errors > 0) {
            report(r);
            if (player != null) player.displayClientMessage(messageText(), false);
            return;
        }
        Hardware hw = h.hardware();
        if (hw.cpuSlot < 0) {
            refuse(player, "info.mcautomation.no_cpu");
            return;
        }
        if (hw.cpuTier > 0 && project.tags.size() > Hardware.tagCap(hw.cpuTier)) {
            refuse(player, "info.mcautomation.download_tags", project.tags.size(), Hardware.tagCap(hw.cpuTier));
            return;
        }
        boolean run = h.plc.running;
        h.plc.copyProgramFrom(project);
        h.plc.running = run;
        h.programChanged();
        message(false, "info.mcautomation.downloaded", plcName(), r.warnings);
        beep(1.2f);
    }

    /** A refused download: the reason in the engineering tool and in the player's chat. */
    private void refuse(@javax.annotation.Nullable ServerPlayer player, String key, Object... args) {
        message(true, key, args);
        if (player != null) player.displayClientMessage(messageText(), false);
    }

    private void beep(float pitch) {
        if (level != null) level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.3f, pitch);
    }

    private String plcName() {
        return stationName(Math.min(Math.max(target, 0), Math.max(0, stations.size() - 1)));
    }

    /** A reachable PLC's name: the one it was given, else PLC_n. */
    private String stationName(int i) {
        if (level != null && i >= 0 && i < stations.size() && level.hasChunkAt(stations.get(i))
                && level.getBlockEntity(stations.get(i)) instanceof SectionBlockEntity h && !h.customName().isEmpty()) return h.customName();
        return "PLC_" + (i + 1);
    }

    // ---- snapshot of the target, for the client
    private CompoundTag snapshot() {
        CompoundTag t = new CompoundTag();
        t.putLongArray("Stations", stations.stream().mapToLong(BlockPos::asLong).toArray());
        ListTag plcNames = new ListTag();
        for (int i = 0; i < stations.size(); i++) plcNames.add(StringTag.valueOf(stationName(i)));
        t.put("Names", plcNames);
        ListTag remote = new ListTag();
        if (com.jambonbeurre78.automation.Config.netEnabled() && level != null)
            for (String n : com.jambonbeurre78.automation.net.NetTopology.remoteNames(grid(), level.getGameTime())) remote.add(StringTag.valueOf(n));
        t.put("RemoteNames", remote);
        t.putInt("Id", id);
        t.putBoolean("AutoDl", autoDownload);
        t.putString("FileMsg", fileMsg);
        SectionBlockEntity hh = head();
        if (hh != null) {
            t.putLong("CcAge", hh.nativePeripherals().isEmpty() ? hh.ccAge() : 0);
            ListTag per = new ListTag();
            java.util.List<String[]> names = new java.util.ArrayList<>(hh.ccPeripherals());
            java.util.List<java.util.List<String>> meths = new java.util.ArrayList<>(hh.ccMethods());
            names.addAll(hh.nativePeripherals());
            meths.addAll(hh.nativeMethods());
            for (int i = 0; i < names.size(); i++) {
                CompoundTag c = new CompoundTag();
                c.putString("N", names.get(i)[0]);
                c.putString("T", names.get(i)[1]);
                if (i == ccSel) {
                    ListTag ms = new ListTag();
                    for (String m : meths.get(i)) ms.add(StringTag.valueOf(m));
                    c.put("M", ms);
                }
                per.add(c);
            }
            t.put("Cc", per);
        }
        t.putBoolean("FileErr", fileError);
        t.putBoolean("NetOn", com.jambonbeurre78.automation.Config.netEnabled());
        if (com.jambonbeurre78.automation.Config.netEnabled() && level instanceof net.minecraft.server.level.ServerLevel sl) {
            t.put("NetSelf", com.jambonbeurre78.automation.net.NetPage.self(hh, sl));
            if (netView && grid() != null) {
                // the page is rebuilt once a second at most (it makes the devices in reach get their address)
                if (level.getGameTime() - netPageAt >= 20 || level.getGameTime() < netPageAt) {
                    netPageAt = level.getGameTime();
                    netPage = com.jambonbeurre78.automation.net.NetPage.page(grid(), sl, level.getGameTime(), hh);
                }
                t.put("Net", netPage);
            }
        }
        if (netOvView && level != null && grid() != null && com.jambonbeurre78.automation.Config.netEnabled()) {
            // built on open, then every pageRefreshTicks: bounded in rows (NetOverview.MAX_ROWS) and in rate
            long gt = level.getGameTime();
            if (gt - netOvAt >= com.jambonbeurre78.automation.Config.netPageRefresh() || gt < netOvAt) {
                netOvAt = gt;
                var rows = ovRows(null);
                var ov = new CompoundTag();
                ov.put("Rows", com.jambonbeurre78.automation.net.NetOverview.encode(rows));
                ov.putLong("T", gt);
                ov.putInt("Every", com.jambonbeurre78.automation.Config.netPageRefresh());
                ov.putBoolean("Cut", rows.size() >= com.jambonbeurre78.automation.net.NetOverview.MAX_ROWS);
                netOv = ov;
            }
            t.put("NetOv", netOv);
        }
        if (grid() != null && level != null) t.put("Scada", com.jambonbeurre78.automation.scada.PlantData.build(grid(), level, scadaHistory));
        // the HMI screens of the network (masters only), for the HMI editor
        if (grid() != null && level != null) {
            ListTag hmis = new ListTag();
            List<com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity> panels = new java.util.ArrayList<>();
            for (var p : grid().getMachines(com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity.class))
                if (!p.isRemoved() && p.layout().isMaster(p.getBlockPos())) panels.add(p);
            panels.sort(java.util.Comparator.comparing(com.jambonbeurre78.automation.hmi.HmiPanelBlockEntity::getBlockPos));
            for (int i = 0; i < panels.size(); i++) {
                var p = panels.get(i);
                var lay = p.layout();
                CompoundTag c = new CompoundTag();
                c.putLong("Pos", p.getBlockPos().asLong());
                c.putString("N", p.name().isEmpty() ? "HMI_" + (i + 1) : p.name());
                c.putInt("Cols", lay.cols());
                c.putInt("Rows", lay.rows());
                c.put("Cfg", p.config());
                hmis.add(c);
            }
            t.put("Hmis", hmis);
        }
        // the drives on the bus (device tree of NX Studio), with the slot the network card of the target PLC gives them
        if (grid() != null && level != null) {
            ListTag drvs = new ListTag();
            List<com.jambonbeurre78.automation.drive.DriveBlockEntity> all = new java.util.ArrayList<>();
            for (var d : grid().getMachines(com.jambonbeurre78.automation.drive.DriveBlockEntity.class)) if (!d.isRemoved()) all.add(d);
            all.sort(java.util.Comparator.comparing(com.jambonbeurre78.automation.drive.DriveBlockEntity::getBlockPos));
            SectionBlockEntity dh = head();
            int slots = dh == null ? 0 : dh.hardware().netSlots;
            List<com.jambonbeurre78.automation.robot.RobotBlockEntity> bots = new java.util.ArrayList<>();
            for (var r : grid().getMachines(com.jambonbeurre78.automation.robot.RobotBlockEntity.class)) if (!r.isRemoved()) bots.add(r);
            bots.sort(java.util.Comparator.comparing(com.jambonbeurre78.automation.robot.RobotBlockEntity::getBlockPos));
            List<com.jambonbeurre78.automation.drive.BusDevice> bus = new java.util.ArrayList<>(all);
            bus.addAll(bots);
            List<com.jambonbeurre78.automation.sensor.SensorNode> sens = new java.util.ArrayList<>();
            for (var sn : grid().getMachines(com.jambonbeurre78.automation.sensor.SensorNode.class)) if (!sn.isRemoved()) sens.add(sn);
            sens.sort(java.util.Comparator.comparing(com.jambonbeurre78.automation.sensor.SensorNode::getBlockPos));
            for (var sn : sens) if (sn.counterOn()) bus.add(sn);
            var map = com.jambonbeurre78.automation.drive.DriveBus.assign(bus, Math.max(slots, 0));
            t.putInt("NetSlots", slots);
            t.putInt("NetCards", dh == null ? 0 : dh.hardware().netCards);
            t.putInt("HscCards", dh == null ? 0 : dh.hardware().hscCards);
            for (int i = 0; i < all.size(); i++) {
                var d = all.get(i);
                CompoundTag c = new CompoundTag();
                c.putLong("Pos", d.getBlockPos().asLong());
                c.putString("N", d.cfg.name.isEmpty() ? "DRIVE_" + (i + 1) : d.cfg.name);
                c.put("Cfg", d.cfg.save());
                c.putInt("Slot", map.indexOf(d));
                c.putInt("Status", d.statusWord());
                c.putInt("Speed", d.speedWord());
                c.putInt("Cur", d.currentWord());
                c.putInt("Target", Math.round(d.logic.target()));
                c.putInt("Heat", Math.round(d.logic.heat));
                c.putInt("Energy", d.energy());
                c.putBoolean("KRun", d.keyRun);
                c.putBoolean("KRev", d.keyReverse);
                c.putInt("KPre", d.keyPreset);
                c.putInt("KRpm", d.keyRpm);
                c.putBoolean("Net", d.networked());
                c.putBoolean("Motor", d.hasMotor());
                c.putBoolean("Res", d.hasResistor());
                c.putBoolean("Servo", d.servoMode());
                if (d.servoMode()) {
                    c.putDouble("Pos", d.servo.position);
                    c.putDouble("Goal", d.servo.goal);
                    c.putBoolean("Enc", d.encoder() != null);
                }
                drvs.add(c);
            }
            t.put("Drives", drvs);
            ListTag robs = new ListTag();
            for (int i = 0; i < bots.size(); i++) {
                var r = bots.get(i);
                CompoundTag c = new CompoundTag();
                c.putLong("Pos", r.getBlockPos().asLong());
                c.putString("N", r.cfg.name.isEmpty() ? "ROBOT_" + (i + 1) : r.cfg.name);
                c.put("Cfg", r.cfg.save());
                c.putInt("Slot", map.indexOf(r));
                c.putInt("Model", r.model().ordinal());
                c.putInt("Status", r.statusWord());
                c.putInt("Step", r.logic.stepWord());
                c.putInt("Prog", r.program());
                c.putInt("Energy", r.energy());
                c.putInt("Held", r.heldCount());
                c.putString("HeldName", r.heldName());
                c.putBoolean("KRun", r.keyRun);
                c.putBoolean("Net", r.networked());
                c.putInt("Pc", r.logic.pc);
                robs.add(c);
            }
            t.put("Robots", robs);
            ListTag sl = new ListTag();
            for (int i = 0; i < sens.size(); i++) {
                var sn = sens.get(i);
                CompoundTag c = new CompoundTag();
                c.putLong("Pos", sn.getBlockPos().asLong());
                c.putString("N", sn.displayName());
                c.putInt("Kind", sn.kind().ordinal());
                c.putInt("Ch", sn.channel());
                c.put("Cfg", sn.cfg.save());
                c.putInt("Slot", map.indexOf(sn));
                c.putBoolean("On", sn.digital());
                c.putFloat("Val", sn.analog());
                c.putBoolean("Src", sn.hasSource());
                c.putInt("Rpm", (int) Math.round(sn.rpm()));
                c.putLong("Count", sn.hsc.count);
                c.putInt("Status", sn.statusWord());
                c.putBoolean("Net", sn.networked());
                sl.add(c);
            }
            t.put("Sensors", sl);
        }
        // the named machines' signals (UNIT.KEY), for the live values of Structured Text
        if (grid() != null) {
            CompoundTag ext = new CompoundTag();
            for (var a : grid().getMachines(com.jambonbeurre78.automation.part.NetworkAdapterPart.class))
                for (var e : a.signals().entrySet()) ext.putFloat(a.unitName() + "." + e.getKey(), e.getValue().floatValue());
            t.put("Ext", ext);
        }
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
        tag.putInt("Active", project.active);
        tag.putInt("Id", id);
        tag.putBoolean("AutoDownload", autoDownload);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        if (tag.contains("Project")) {
            project.loadProgram(tag.getCompound("Project"));
            project.select(tag.getInt("Active"));
        }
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
