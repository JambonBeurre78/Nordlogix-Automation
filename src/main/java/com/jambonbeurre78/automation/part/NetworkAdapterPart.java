package com.jambonbeurre78.automation.part;

import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.parts.PartModel;
import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.cabinet.SectionBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The network adapter: clipped on an ME cable against any machine, it works like a PoE port. DATA: the machine is a peripheral
 * (named like ComputerCraft names it, "basicEnergyCube_0"...) and its energy, fluid and item levels are read into the
 * cabinet's words. POWER: the cabinets are fed with strong current from outside and the adapter hands energy on to the machine
 * (FE), up to {@link #POE_FE_PER_TICK} per tick, so every machine and motor on the network is powered through the cable.
 */
public class NetworkAdapterPart extends AutoPart {
    /** Energy handed to the machine per tick at most. */
    public static final int POE_FE_PER_TICK = 4096;
    public static final ResourceLocation MODEL_ID = Automation.id("block/part/adapter_0_0");
    private static final IPartModel MODEL = new PartModel(MODEL_ID);

    public NetworkAdapterPart(IPartItem<?> item) {
        super(item, "network_adapter");
        // watchdog: a PLC that stopped scanning (cable cut, cabinet unloaded or gone) must not leave the machine running its last command
        getMainNode().addService(appeng.api.networking.ticking.IGridTickable.class, new appeng.api.networking.ticking.IGridTickable() {
            @Override
            public appeng.api.networking.ticking.TickingRequest getTickingRequest(appeng.api.networking.IGridNode node) {
                return new appeng.api.networking.ticking.TickingRequest(10, 10, false);
            }

            @Override
            public appeng.api.networking.ticking.TickRateModulation tickingRequest(appeng.api.networking.IGridNode node, int ticksSinceLastCall) {
                watchdog();
                return appeng.api.networking.ticking.TickRateModulation.SAME;
            }
        });
    }

    /** Where the commands go (tests replace it): the MDG machine's api/MachineInfo. */
    public interface CommandSink {
        boolean write(net.minecraft.world.level.Level level, BlockPos pos, String key, double value);
    }

    public static CommandSink sink = com.jambonbeurre78.automation.compat.MdgMachines::write;
    /** The commands that start or drive a machine: they go to 0 when the link to the PLC is lost (RESET is a pulse, left alone). */
    private static final java.util.Set<String> LIVE_COMMANDS = java.util.Set.of("RUN", "RATE_SP", "START", "THROTTLE", "SPEED", "ON");
    /** A scanning PLC flushes every tick; this long without a flush is a lost link. */
    public static final int LINK_TIMEOUT = 20;
    private long flushedAt = -1;
    /** Set when live commands were restored from the save and no scan has flushed since (the PLC has this long to take over again). */
    private long restoredAt = -1;
    /** After a load, how long the PLC has to send its commands again before the restored ones are taken back to 0. */
    public static final int RESTORE_GRACE = 100;

    /**
     * Fail-safe: the link to the PLC is lost (PLC stopped or faulted, cable cut, coupler broken, cabinet unloaded): the commands this
     * coupler sent are taken back to 0, so a motor driven through it stops (SPEED 0) and a machine started by the PLC is stopped.
     */
    public void failSafe() {
        var level = world();
        if (level != null && !sent.isEmpty() && level.hasChunkAt(target()))
            for (String k : sent.keySet()) if (LIVE_COMMANDS.contains(k)) sink.write(level, target(), k, 0);
        commands.clear();
        sent.clear();
        flushedAt = -1;
        restoredAt = -1;
    }

    private void watchdog() {
        var level = world();
        if (level == null) return;
        long now = level.getGameTime();
        if (flushedAt >= 0) {
            if (now - flushedAt > LINK_TIMEOUT) failSafe();
        } else if (!sent.isEmpty()) {
            // commands restored from the save (world reload, chunk reload) and no PLC has taken them over: the motor still holds
            // the speed it was given before the shutdown, so give the PLC a few seconds to scan, then take them back to 0
            if (restoredAt < 0) restoredAt = now;
            else if (now - restoredAt > RESTORE_GRACE) failSafe();
        }
    }

    /**
     * Every coupler in a loaded world. AE2 does not tick the grid of a cable cut off from the power (the watchdog above then never
     * runs), so the server tick checks them too: a coupler nobody flushes any more takes its commands back.
     */
    private static final java.util.Set<NetworkAdapterPart> LIVE = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Called every server tick: the link watchdog of every coupler (every 5th tick). */
    public static void watchAll(long gameTime) {
        if (gameTime % 5 != 0) return;
        for (NetworkAdapterPart a : LIVE) a.watchdog();
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        LIVE.add(this);
    }

    @Override
    public void removeFromWorld() {
        LIVE.remove(this);
        failSafe();
        super.removeFromWorld();
    }

    // ---- the machine as a named I/O list for the PLC (UNIT.KEY in Structured Text)
    /** Name of the machine in the programs ("SEP", "FURNACE"...): set with a renamed name tag; empty = from the machine. */
    private String name = "";
    private java.util.Map<String, Double> signals = java.util.Map.of();
    private final java.util.Map<String, Double> commands = new java.util.HashMap<>(), sent = new java.util.HashMap<>();
    private long readAt = -1, sentAt;

    /** The name the PLC uses: the one given, else the machine's kind ("SEPARATOR", "ENERGY_CUBE"). */
    public String unitName() {
        if (!name.isEmpty()) return name;
        var level = world();
        if (level == null) return "UNIT";
        String k = com.jambonbeurre78.automation.compat.MdgMachines.kind(level, target());
        if (k == null) k = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(target()).getBlock()).getPath();
        return clean(k);
    }

    public static String clean(String s) {
        String c = s.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9_]", "_");
        if (c.isEmpty() || Character.isDigit(c.charAt(0))) c = "U_" + c;
        return c.length() > 24 ? c.substring(0, 24) : c;
    }

    public void setName(String n) {
        name = n == null || n.isBlank() ? "" : clean(n.trim());
        getHost().markForSave();
    }

    /** Every signal of the machine, read at most every 5 ticks: MDG machines give their full I/O list, others their levels. */
    public java.util.Map<String, Double> signals() {
        var level = world();
        if (level == null) return java.util.Map.of();
        long now = level.getGameTime();
        if (readAt >= 0 && now - readAt < 5) return signals;
        readAt = now;
        java.util.Map<String, Double> m = new java.util.LinkedHashMap<>(com.jambonbeurre78.automation.compat.MdgMachines.read(level, target()));
        float[] w = words();
        m.putIfAbsent("ENERGY", (double) w[0]);
        m.put("FLUID_MB", (double) w[1]);
        m.put("FLUID_LVL", (double) w[2]);
        m.putIfAbsent("ITEMS", (double) w[3]);
        m.put("ONLINE", level.hasChunkAt(target()) ? 1.0 : 0.0);
        signals = m;
        return m;
    }

    public double signal(String key) {
        if (commands.containsKey(key)) return commands.get(key);   // a command reads back as written
        return signals().getOrDefault(key, 0.0);
    }

    /** A command from the PLC: sent to the machine when it changes, and again every second. */
    public void command(String key, double value) {
        commands.put(key, value);
    }

    /** Sends the commands (after each scan). */
    public void flushCommands() {
        var level = world();
        if (level == null || commands.isEmpty()) return;
        flushedAt = level.getGameTime();
        restoredAt = -1;
        boolean again = level.getGameTime() - sentAt >= 20;
        if (again) sentAt = level.getGameTime();
        for (var e : commands.entrySet()) {
            Double old = sent.get(e.getKey());
            if (again || old == null || Math.abs(old - e.getValue()) > 1e-6) {
                sink.write(level, target(), e.getKey(), e.getValue());
                sent.put(e.getKey(), e.getValue());
            }
        }
    }

    @Override
    public void writeToNBT(net.minecraft.nbt.CompoundTag data, net.minecraft.core.HolderLookup.Provider reg) {
        super.writeToNBT(data, reg);
        if (!name.isEmpty()) data.putString("UnitName", name);
        // the live commands the machine holds (a motor's speed...): after a reload they are taken back unless the PLC sends them again
        var live = new net.minecraft.nbt.CompoundTag();
        for (var e : sent.entrySet()) if (LIVE_COMMANDS.contains(e.getKey()) && e.getValue() != 0) live.putDouble(e.getKey(), e.getValue());
        if (!live.isEmpty()) data.put("Live", live);
    }

    @Override
    public void readFromNBT(net.minecraft.nbt.CompoundTag data, net.minecraft.core.HolderLookup.Provider reg) {
        super.readFromNBT(data, reg);
        name = data.getString("UnitName");
        sent.clear();
        var live = data.getCompound("Live");
        for (String k : live.getAllKeys()) if (LIVE_COMMANDS.contains(k)) sent.put(k, live.getDouble(k));
        restoredAt = -1;
    }

    /** A renamed name tag names the machine for the programs (the tag is kept). */
    @Override
    public boolean onUseItemOn(net.minecraft.world.item.ItemStack held, Player player, net.minecraft.world.InteractionHand hand, Vec3 pos) {
        if (held.is(net.minecraft.world.item.Items.NAME_TAG) && held.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            if (!player.level().isClientSide) {
                setName(held.getHoverName().getString());
                player.displayClientMessage(Component.translatable("message.mcautomation.adapter.named", unitName(), unitName()), true);
            }
            return true;
        }
        return super.onUseItemOn(held, player, hand, pos);
    }

    @Override
    public IPartModel getStaticModels() {
        return MODEL;
    }

    public static ResourceLocation[] models() {
        return new ResourceLocation[]{MODEL_ID};
    }

    /** energy %, fluid mB (all tanks), fluid % of the capacity, item count (all slots) of the machine faced. */
    public float[] words() {
        float[] w = new float[4];
        var level = world();
        BlockPos t = target();
        if (level == null || !level.hasChunkAt(t)) return w;
        Direction side = faceOfTarget();
        IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, side);
        if (e == null) e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, null);
        if (e != null && e.getMaxEnergyStored() > 0) w[0] = 100f * e.getEnergyStored() / e.getMaxEnergyStored();
        IFluidHandler f = level.getCapability(Capabilities.FluidHandler.BLOCK, t, side);
        if (f == null) f = level.getCapability(Capabilities.FluidHandler.BLOCK, t, null);
        if (f != null) {
            long amount = 0, cap = 0;
            for (int i = 0; i < f.getTanks(); i++) {
                amount += f.getFluidInTank(i).getAmount();
                cap += f.getTankCapacity(i);
            }
            w[1] = amount;
            w[2] = cap > 0 ? 100f * amount / cap : 0;
        }
        IItemHandler it = level.getCapability(Capabilities.ItemHandler.BLOCK, t, side);
        if (it == null) it = level.getCapability(Capabilities.ItemHandler.BLOCK, t, null);
        if (it != null) {
            long n = 0;
            for (int i = 0; i < it.getSlots(); i++) n += it.getStackInSlot(i).getCount();
            w[3] = n;
        }
        return w;
    }

    /** PoE: takes energy from the cabinet and gives it to the machine. Returns what was handed over. */
    public int powerTarget(SectionBlockEntity cabinet) {
        var level = world();
        BlockPos t = target();
        if (level == null || !level.hasChunkAt(t)) return 0;
        IEnergyStorage e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, faceOfTarget());
        if (e == null) e = level.getCapability(Capabilities.EnergyStorage.BLOCK, t, null);
        if (e == null || !e.canReceive()) return 0;
        int want = e.receiveEnergy(com.jambonbeurre78.automation.Config.poe(), true);
        if (want <= 0) return 0;
        int got = cabinet.drawPoe(want);
        return got <= 0 ? 0 : e.receiveEnergy(got, false);
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!player.level().isClientSide) {
            // the I/O list as the programs see it: UNIT.KEY = value
            readAt = -1;
            StringBuilder b = new StringBuilder();
            for (var e : signals().entrySet()) {
                if (b.length() > 0) b.append("  ");
                double v = e.getValue();
                b.append(e.getKey()).append('=').append(v == Math.rint(v) ? Long.toString((long) v) : String.format(java.util.Locale.ROOT, "%.1f", v));
            }
            player.displayClientMessage(Component.translatable("message.mcautomation.adapter.io", unitName(), b.toString()), false);
        }
        return true;
    }
}
