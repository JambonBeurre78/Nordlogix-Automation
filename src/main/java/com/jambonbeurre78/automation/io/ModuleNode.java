package com.jambonbeurre78.automation.io;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.EnumSet;
import java.util.Set;

/**
 * The grid node of a command module block (digital / analog I/O, motor terminal): it joins the ME network of the cabinet it
 * touches or is wired to by an ME cable, and the cabinet reads and drives it through this class.
 */
public class ModuleNode extends GridBlockEntity {
    public ModuleNode(BlockPos pos, BlockState state) {
        super(Automation.MODULE_BE.get(), pos, state, "module");
    }

    @Override
    protected Set<Direction> exposedSides() {
        return EnumSet.allOf(Direction.class);
    }

    public Block block() {
        return getBlockState().getBlock();
    }

    public boolean isDigital() { return block() instanceof IoBlock; }

    public boolean isAnalog() { return block() instanceof AnalogBlock; }

    public boolean isTerminal() { return block() instanceof MotorTerminalBlock; }

    public boolean isLightController() { return block() instanceof LightControllerBlock; }

    /** DI, DQ, AI, AQ, TERM or LIGHT: what Jade and the tooltips call this module. */
    public String kindName() {
        if (isLightController()) return "LIGHT";
        if (isTerminal()) return "TERM";
        return (isAnalog() ? "A" : "D") + (isOutput() ? "Q" : "I");
    }

    public boolean isOutput() {
        return block() instanceof IoBlock io ? io.output : block() instanceof AnalogBlock an && an.output;
    }

    public int channel() {
        var s = getBlockState();
        if (s.hasProperty(IoBlock.CHANNEL)) return s.getValue(IoBlock.CHANNEL);
        if (s.hasProperty(LightControllerBlock.GROUP)) return LightMap.output(s.getValue(LightControllerBlock.GROUP), 0);
        return s.hasProperty(AnalogBlock.CHANNEL) ? s.getValue(AnalogBlock.CHANNEL) : s.getValue(MotorTerminalBlock.CHANNEL);
    }

    /** Digital input: any redstone signal around the module. */
    public boolean signal() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    // ---- analog scaling: RAW = the redstone strength 0..15 as it is, PERCENT = 0..100, RANGE = lo..hi (engineering units)
    public static final int RAW = AnalogScale.RAW, PERCENT = AnalogScale.PERCENT, RANGE = AnalogScale.RANGE;
    private int mode = RAW;
    private float lo = 0f, hi = 100f;

    public int mode() { return mode; }

    public float lo() { return lo; }

    public float hi() { return hi; }

    public void setScale(int mode, float lo, float hi) {
        this.mode = Math.max(RAW, Math.min(RANGE, mode));
        if (Float.isFinite(lo) && Float.isFinite(hi) && lo != hi) {
            this.lo = lo;
            this.hi = hi;
        }
        setChanged();
    }

    /** Redstone strength 0..15 as the PLC value of an input module. */
    public float scaleIn(int power) {
        return AnalogScale.in(mode, lo, hi, power);
    }

    /** PLC value as the redstone strength 0..15 of an output module (clamped to the range, rounded). */
    public int scaleOut(float v) {
        return AnalogScale.out(mode, lo, hi, v);
    }

    /** Analog input: the PLC value (scaled) of the strongest redstone signal around. */
    public float reading() {
        return scaleIn(strength());
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider reg) {
        super.saveAdditional(tag, reg);
        if (mode != RAW) {
            tag.putInt("Mode", mode);
            tag.putFloat("Lo", lo);
            tag.putFloat("Hi", hi);
        }
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider reg) {
        super.loadAdditional(tag, reg);
        mode = tag.contains("Mode") ? Math.max(RAW, Math.min(RANGE, tag.getInt("Mode"))) : RAW;
        lo = tag.contains("Lo") ? tag.getFloat("Lo") : 0f;
        hi = tag.contains("Hi") ? tag.getFloat("Hi") : 100f;
        if (lo == hi) hi = lo + 1f;
    }

    /** Analog input: the strongest redstone signal around (0..15). */
    public int strength() {
        return level == null ? 0 : level.getBestNeighborSignal(worldPosition);
    }

    /** Fail-safe: the cabinet drives an output every scan; this long without a word from it and the output goes to 0 (cabinet broken, cable cut). */
    public static final int LINK_TIMEOUT = 20;
    private long drivenAt = -1;
    private int lastRpm;

    private void driven() {
        if (level != null) drivenAt = level.getGameTime();
    }

    /** Called every tick by the blocks: an output that nobody drives any more is switched off, and a motor terminal stops its machine. */
    public void serverTick() {
        if (level == null || drivenAt < 0 || level.getGameTime() - drivenAt <= LINK_TIMEOUT) return;
        if (lastRpm != 0 && MotorTerminalBlock.drivesCreate(level, worldPosition)) MotorTerminalBlock.driveNeighbours(level, worldPosition, 0);
        lastRpm = 0;
        var s = getBlockState();
        if (s.hasProperty(BlockStateProperties.POWER) && s.getValue(BlockStateProperties.POWER) != 0) level.setBlock(worldPosition, s.setValue(BlockStateProperties.POWER, 0), Block.UPDATE_ALL);
        s = getBlockState();
        if (s.hasProperty(IoBlock.LIT) && s.getValue(IoBlock.LIT) && isOutput()) level.setBlock(worldPosition, s.setValue(IoBlock.LIT, false), Block.UPDATE_ALL);
        if (s.getBlock() instanceof LightControllerBlock) driveLights(null, 0);
        drivenAt = -1;
    }

    /** The ticker the four module blocks share. */
    @javax.annotation.Nullable
    @SuppressWarnings("unchecked")
    public static <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> ticker(
            net.minecraft.world.level.Level level, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide || type != Automation.MODULE_BE.get()) return null;
        return (l, p, st, be) -> ((ModuleNode) be).serverTick();
    }

    public void setLit(boolean on) {
        driven();
        if (level == null || getBlockState().getValue(IoBlock.LIT) == on) return;
        level.setBlock(worldPosition, getBlockState().setValue(IoBlock.LIT, on), Block.UPDATE_ALL);
    }

    /**
     * Light controller: sends its 8 outputs (the PLC's Q bits of its group, null = all off on a fault) to the MDG light
     * channels of its bank. Bits beyond the DO cards of the rack stay off, like the output modules.
     */
    public void driveLights(@javax.annotation.Nullable boolean[] out, int outputs) {
        if (level == null) return;
        if (out != null) driven();
        var s = getBlockState();
        int group = s.getValue(LightControllerBlock.GROUP), bank = s.getValue(LightControllerBlock.BANK);
        boolean any = false;
        for (int k = 0; k < LightMap.OUTPUTS; k++) {
            int q = LightMap.output(group, k);
            boolean on = out != null && q < outputs && q < out.length && out[q];
            any |= on;
            com.jambonbeurre78.automation.compat.MdgLights.set(level, LightMap.channel(bank, k), on);
        }
        setLit(any);
    }

    public void setPower(int v) {
        v = Math.max(0, Math.min(15, v));
        driven();
        if (level == null || getBlockState().getValue(BlockStateProperties.POWER) == v) return;
        level.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.POWER, v), Block.UPDATE_ALL);
    }

    /** Terminal: gives the drive speed to the Create machine next to it (once a second), or a redstone strength without Create. */
    public void drive(int rpm, boolean send) {
        if (level == null) return;
        driven();
        if (send) lastRpm = rpm;
        if (MotorTerminalBlock.drivesCreate(level, worldPosition)) {
            if (send) MotorTerminalBlock.driveNeighbours(level, worldPosition, rpm);
            setPower(0);
        } else setPower(Math.min(15, Math.round(Math.abs(rpm) * 15f / 256f)));
    }
}
