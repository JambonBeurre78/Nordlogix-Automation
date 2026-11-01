package com.jambonbeurre78.automation.robot;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.Config;
import com.jambonbeurre78.automation.drive.BusDevice;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.Set;

/**
 * An industrial robot arm: it runs the program of its config (see {@link RobotLogic}) and moves items between the inventories
 * (and the ground) at its taught points. FE from any cable, a node of the ME network like a drive, commanded by the pendant,
 * the base's right click, redstone or a PLC through the network card. The arm is drawn by the block entity renderer from the
 * synced move (start and end of the current one).
 */
public class RobotBlockEntity extends GridBlockEntity implements BusDevice {
    public static final int CAPACITY = 20_000;
    /** Shoulder height above the base block's bottom, in blocks (the renderer uses the same number). */
    public static final float SHOULDER = 26f / 16f;

    public final RobotConfig cfg = new RobotConfig();
    public final RobotLogic logic = new RobotLogic();
    /** Keypad / pendant state. */
    public boolean keyRun;
    public int keyProgram;
    private boolean keyReset;
    private int keyStep, keyHome;
    int energy;
    private ItemStack held = ItemStack.EMPTY;
    private int ctrl, ovr, inputsRs;
    private long busTick = -1000;
    private int lastSig, saveTimer;
    private BlockCapabilityCache<IItemHandler, Direction>[] caches;

    // client animation: the six joint angles (radians, see RobotKinematics) at the start and at the end of the current move
    public final float[] fromQ = new float[RobotKinematics.JOINTS], toQ = new float[RobotKinematics.JOINTS];
    /** Gripper opening (1/16 block, half gap between the fingers), eased by the renderer; negative = not set yet. */
    public float jaw = -1f;
    public float jawTime;
    public int animDur, animLeft;
    public long animStart = -1;
    private ItemStack clientHeld = ItemStack.EMPTY;

    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean simulate) {
            int n = Math.max(0, Math.min(max, CAPACITY - energy));
            if (!simulate) energy += n;
            return n;
        }

        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return CAPACITY; }
        @Override public boolean canExtract() { return false; }
        @Override public boolean canReceive() { return true; }
    };

    public RobotBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.ROBOT_BE.get(), pos, state, "robot");
    }

    @Override
    protected Set<Direction> exposedSides() {
        return EnumSet.allOf(Direction.class);
    }

    // ---- bus (the network card, each PLC scan)
    @Override
    public void busWrite(int control, int override) {
        ctrl = control;
        ovr = override;
        busTick = level == null ? 0 : level.getGameTime();
    }

    public boolean networked() {
        return level != null && level.getGameTime() - busTick <= 3 && cfg.control == RobotConfig.CTRL_AUTO;
    }

    @Override public int busAddress() { return cfg.address; }

    /** Status, current step, items in the gripper. */
    @Override
    public int busWord(int i) {
        return i == 0 ? statusWord() : i == 1 ? logic.stepWord() : held.getCount();
    }

    public int statusWord() { return logic.status(!held.isEmpty(), networked(), isRunning()); }

    public boolean isRunning() { return networked() ? (ctrl & RobotLogic.C_RUN) != 0 : keyRun; }

    public String displayName() {
        return cfg.name.isEmpty() ? "ROBOT_" + (worldPosition.getX() & 0xff) + "_" + (worldPosition.getZ() & 0xff) : cfg.name;
    }

    public int energy() { return energy; }

    public ItemStack held() { return level != null && level.isClientSide ? clientHeld : held; }

    /** The block is broken: what the gripper holds falls out. */
    public void dropHeld() {
        if (level != null && !held.isEmpty()) net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, held);
        held = ItemStack.EMPTY;
    }

    public int heldCount() { return held.getCount(); }

    public String heldName() { return held.isEmpty() ? "" : held.getHoverName().getString(); }

    public int program() { return networked() ? RobotLogic.program(ctrl) : keyProgram; }

    // ---- keypad / config
    public void setConfig(CompoundTag t) {
        cfg.load(t);
        caches = null;
        changed();
    }

    public void keyReset() { keyReset = true; }

    public void keyStep() { keyStep = 3; }

    /** The keypad / pendant HOME command: homing move, program back to step 1. */
    public void keyHome() { keyHome = 3; }

    public void keyProgram(int p) { keyProgram = Math.floorMod(p, RobotProgram.PROGRAMS); }

    /** Teaches the HOME position (the next start goes there first); null = the folded arm. */
    public void teachHome(@Nullable RobotConfig.Point p) {
        cfg.home = p;
        changed();
    }

    /** Teaches point n (1-8). */
    public void teach(int n, RobotConfig.Point p) {
        if (n < 1 || n > RobotConfig.POINTS) return;
        cfg.points[n - 1] = p;
        caches = null;
        changed();
    }

    private void changed() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    // ---- tick
    public void serverTick() {
        if (level == null || level.isClientSide) return;
        long now = level.getGameTime();
        boolean net = networked();
        boolean run, reset = keyReset, step = keyStep > 0, home = keyHome > 0;
        int prog, inputs, pct;
        if (keyStep > 0) keyStep--;
        if (keyHome > 0) keyHome--;
        if (now % 4 == (worldPosition.hashCode() & 3)) inputsRs = level.getBestNeighborSignal(worldPosition) > 0 ? 1 : 0;
        if (net) {
            run = (ctrl & RobotLogic.C_RUN) != 0;
            reset |= (ctrl & RobotLogic.C_RESET) != 0;
            step |= (ctrl & RobotLogic.C_STEP) != 0;
            home |= (ctrl & RobotLogic.C_HOME) != 0;
            prog = RobotLogic.program(ctrl);
            inputs = RobotLogic.inputs(ctrl) | inputsRs;
            pct = ovr > 0 ? RobotConfig.clampPct(ovr) : cfg.overridePct;
        } else {
            run = keyRun;
            prog = keyProgram;
            inputs = inputsRs;
            pct = cfg.overridePct;
        }
        keyReset = false;
        logic.tick(run, reset, step, home, prog, inputs, cfg.program.effective(prog), model().moveTicks(cfg.moveTicks), pct, env);
        int sig = logic.target * 31 + logic.from + logic.moveTotal * 7 + logic.faultCode() * 131 + (logic.atEnd ? 1 : 0) * 17
                + (held.isEmpty() ? 0 : held.getCount() * 3 + BuiltInRegistries.ITEM.getId(held.getItem()) * 1009) + (logic.waiting ? 5 : 0);
        if (sig != lastSig) {
            lastSig = sig;
            changed();
        }
        if (++saveTimer >= 100) {
            saveTimer = 0;
            setChanged();
        }
    }

    /** The model of the block this is (RA-6 or RA-12). */
    public RobotModel model() {
        return getBlockState().getBlock() instanceof RobotBlock b ? b.model : RobotModel.RA_6;
    }

    // ---- the world, as the interpreter sees it
    private final RobotLogic.Env env = new RobotLogic.Env() {
        @Override
        public int check(int n) {
            RobotConfig.Point p = cfg.point(n);
            if (p == null) return RobotLogic.F_NOT_TAUGHT;
            return model().inReach(worldPosition, p.pos()) ? 0 : RobotLogic.F_REACH;
        }

        @Override
        public boolean takeEnergy() {
            int fe = Config.robotFe() * model().feFactor;
            if (energy < fe) return false;
            energy -= fe;
            return true;
        }

        @Override
        public boolean holding() { return !held.isEmpty(); }

        @Override
        public void homeDone() {
            if (cfg.homeDrop) dropHeld();
        }

        @Override
        public RobotLogic.Result pick(int n, String filter, int count) {
            return RobotBlockEntity.this.pick(n, filter, count);
        }

        @Override
        public RobotLogic.Result place(int n) { return RobotBlockEntity.this.place(n); }
    };

    @Nullable
    @SuppressWarnings("unchecked")
    private IItemHandler handler(int n) {
        RobotConfig.Point p = cfg.point(n);
        if (p == null || p.side() == RobotConfig.GROUND || !(level instanceof ServerLevel sl)) return null;
        if (caches == null) caches = new BlockCapabilityCache[RobotConfig.POINTS];
        if (caches[n - 1] == null) caches[n - 1] = BlockCapabilityCache.create(Capabilities.ItemHandler.BLOCK, sl, p.pos(), Direction.from3DDataValue(p.side()));
        return caches[n - 1].getCapability();
    }

    private RobotLogic.Result pick(int n, String filter, int count) {
        if (!held.isEmpty()) return RobotLogic.Result.HOLDING;
        RobotConfig.Point p = cfg.point(n);
        if (p == null || level == null) return RobotLogic.Result.NO_INVENTORY;
        if (!level.hasChunkAt(p.pos())) return RobotLogic.Result.WAIT;
        int want = count <= 0 ? 64 : count;
        if (p.side() == RobotConfig.GROUND) {
            for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(p.pos()).inflate(0.1), ItemEntity::isAlive)) {
                ItemStack s = e.getItem();
                if (s.isEmpty() || !matches(filter, s)) continue;
                int take = Math.min(want, Math.min(s.getCount(), s.getMaxStackSize()));
                held = s.copyWithCount(take);
                s.shrink(take);
                if (s.isEmpty()) e.discard();
                else e.setItem(s);
                return RobotLogic.Result.OK;
            }
            return RobotLogic.Result.WAIT;
        }
        IItemHandler h = handler(n);
        if (h == null) return RobotLogic.Result.NO_INVENTORY;
        for (int i = 0; i < h.getSlots() && held.getCount() < want; i++) {
            ItemStack s = h.getStackInSlot(i);
            if (s.isEmpty() || !matches(filter, s)) continue;
            if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(held, s)) continue;
            int room = Math.min(want, s.getMaxStackSize()) - held.getCount();
            ItemStack got = h.extractItem(i, room, false);
            if (got.isEmpty()) continue;
            if (held.isEmpty()) held = got;
            else held.grow(got.getCount());
        }
        return held.isEmpty() ? RobotLogic.Result.WAIT : RobotLogic.Result.OK;
    }

    private RobotLogic.Result place(int n) {
        if (held.isEmpty()) return RobotLogic.Result.NOT_HOLDING;
        RobotConfig.Point p = cfg.point(n);
        if (p == null || level == null) return RobotLogic.Result.NO_INVENTORY;
        if (!level.hasChunkAt(p.pos())) return RobotLogic.Result.WAIT;
        if (p.side() == RobotConfig.GROUND) {
            ItemEntity e = new ItemEntity(level, p.pos().getX() + 0.5, p.pos().getY() + 0.1, p.pos().getZ() + 0.5, held.copy());
            e.setDeltaMovement(0, 0, 0);
            e.setDefaultPickUpDelay();
            level.addFreshEntity(e);
            held = ItemStack.EMPTY;
            return RobotLogic.Result.OK;
        }
        IItemHandler h = handler(n);
        if (h == null) return RobotLogic.Result.NO_INVENTORY;
        held = net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(h, held, false);
        return held.isEmpty() ? RobotLogic.Result.OK : RobotLogic.Result.WAIT;
    }

    private static boolean matches(String filter, ItemStack s) {
        if (filter.isEmpty()) return true;
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        return ItemFilter.matches(filter, id, tag -> {
            var rl = net.minecraft.resources.ResourceLocation.tryParse(tag);
            return rl != null && s.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, rl));
        });
    }

    // ---- animation: where the gripper is, as joint angles
    /** The joints of point n (1-8, 0 = home): the fingertip on the face of the point, the tool perpendicular to it, turned by the point's roll. */
    public float[] joints(int n) {
        float[] q = new float[RobotKinematics.JOINTS];
        RobotConfig.Point p = n == 0 ? null : cfg.point(n);
        if (n == 0) p = cfg.home != null && model().inReach(worldPosition, cfg.home.pos()) ? cfg.home : null;
        if (p == null) {
            RobotKinematics.folded(q);
            return q;
        }
        double x = p.pos().getX() - worldPosition.getX(), z = p.pos().getZ() - worldPosition.getZ();
        double y = p.pos().getY() - worldPosition.getY() + 0.5;
        if (p.side() == RobotConfig.GROUND) y = p.pos().getY() - worldPosition.getY() + 0.12;
        else if (p.side() == Direction.UP.get3DDataValue()) y += 0.5;
        else if (p.side() == Direction.DOWN.get3DDataValue()) y -= 0.5;
        else {
            Direction d = Direction.from3DDataValue(p.side());
            x += d.getStepX() * 0.5;
            z += d.getStepZ() * 0.5;
        }
        double[] a = new double[3];
        RobotKinematics.approach(p.side(), a);
        RobotKinematics.solve(q, x, y, z, a[0], a[1], a[2], p.roll(), model().scale);
        return q;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        float[] a = joints(logic.from), b = joints(logic.target);
        ListTag fq = new ListTag(), tq = new ListTag();
        for (int i = 0; i < RobotKinematics.JOINTS; i++) {
            fq.add(FloatTag.valueOf(a[i]));
            tq.add(FloatTag.valueOf(b[i]));
        }
        t.put("FQ", fq);
        t.put("TQ", tq);
        t.putInt("Dur", logic.moveTotal);
        t.putInt("Left", logic.moveLeft);
        if (!held.isEmpty()) t.put("Held", held.save(reg));
        return t;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider reg) {
        readAnim(tag, reg);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider reg) {
        readAnim(pkt.getTag(), reg);
    }

    private void readAnim(CompoundTag t, HolderLookup.Provider reg) {
        if (!t.contains("TQ")) return;
        ListTag fq = t.getList("FQ", Tag.TAG_FLOAT), tq = t.getList("TQ", Tag.TAG_FLOAT);
        for (int i = 0; i < RobotKinematics.JOINTS; i++) {
            fromQ[i] = fq.getFloat(i);
            toQ[i] = tq.getFloat(i);
        }
        animDur = t.getInt("Dur");
        animLeft = t.getInt("Left");
        animStart = level == null ? -1 : level.getGameTime() - (animDur - animLeft);
        clientHeld = t.contains("Held") ? ItemStack.parseOptional(reg, t.getCompound("Held")) : ItemStack.EMPTY;
    }

    // ---- NBT
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        tag.put("Cfg", cfg.save());
        tag.putInt("Energy", energy);
        tag.putInt("Pc", logic.pc);
        tag.putInt("Fault", logic.fault);
        tag.putInt("Target", logic.target);
        tag.putBoolean("End", logic.atEnd);
        tag.putBoolean("KRun", keyRun);
        tag.putInt("KProg", keyProgram);
        if (!held.isEmpty()) tag.put("Held", held.save(reg));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        cfg.load(tag.getCompound("Cfg"));
        energy = Math.max(0, Math.min(CAPACITY, tag.getInt("Energy")));
        logic.pc = Math.max(0, Math.min(RobotProgram.STEPS, tag.getInt("Pc")));
        logic.fault = tag.getInt("Fault");
        logic.target = Math.max(0, Math.min(RobotConfig.POINTS, tag.getInt("Target")));
        logic.atEnd = tag.getBoolean("End");
        keyRun = tag.getBoolean("KRun");
        keyProgram = tag.getInt("KProg") & 3;
        held = tag.contains("Held") ? ItemStack.parseOptional(reg, tag.getCompound("Held")) : ItemStack.EMPTY;
        caches = null;
    }
}
