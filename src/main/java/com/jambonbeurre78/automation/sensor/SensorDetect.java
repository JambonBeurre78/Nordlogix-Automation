package com.jambonbeurre78.automation.sensor;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.compat.MdgMachines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;

import java.util.Map;

/** What the sensors see in the world in front of them. Everything here reads, nothing changes the world. */
public final class SensorDetect {
    private SensorDetect() {}

    public static final TagKey<Block> METAL_BLOCKS = BlockTags.create(Automation.id("metal"));
    public static final TagKey<Item> METAL_ITEMS = ItemTags.create(Automation.id("metal"));
    public static final TagKey<Block> MAGNETIC_BLOCKS = BlockTags.create(Automation.id("magnetic"));
    public static final TagKey<Item> MAGNETIC_ITEMS = ItemTags.create(Automation.id("magnetic"));
    /** Blocks that press a limit switch (moving parts: pistons...). */
    public static final TagKey<Block> ACTUATORS = BlockTags.create(Automation.id("actuators"));

    private static AABB cell(BlockPos p) { return new AABB(p); }

    private static boolean anyEntity(Level level, AABB box, java.util.function.Predicate<Entity> test) {
        return !level.getEntitiesOfClass(Entity.class, box, e -> !e.isSpectator() && test.test(e)).isEmpty();
    }

    // ---- inductive: metal blocks, metal items on the ground or in a hand, minecarts, iron golems
    public static boolean inductive(Level level, BlockPos pos, Direction f, int range) {
        for (int i = 1; i <= range; i++) {
            BlockPos c = pos.relative(f, i);
            if (!level.hasChunkAt(c)) return false;
            if (level.getBlockState(c).is(METAL_BLOCKS)) return true;
            if (anyEntity(level, cell(c), SensorDetect::metalEntity)) return true;
        }
        return false;
    }

    static boolean metalEntity(Entity e) {
        if (e instanceof ItemEntity it) return it.getItem().is(METAL_ITEMS);
        if (e instanceof AbstractMinecart || e instanceof IronGolem) return true;
        if (e instanceof ItemFrame fr) return fr.getItem().is(METAL_ITEMS);
        return e instanceof LivingEntity l && holds(l, METAL_ITEMS);
    }

    private static boolean holds(LivingEntity l, TagKey<Item> tag) {
        for (EquipmentSlot s : EquipmentSlot.values()) {
            ItemStack st = l.getItemBySlot(s);
            if (!st.isEmpty() && st.is(tag)) return true;
        }
        return false;
    }

    // ---- capacitive: any block (fluids too) or any entity
    public static boolean capacitive(Level level, BlockPos pos, Direction f, int range) {
        for (int i = 1; i <= range; i++) {
            BlockPos c = pos.relative(f, i);
            if (!level.hasChunkAt(c)) return false;
            if (!level.getBlockState(c).isAir()) return true;
            if (anyEntity(level, cell(c), e -> true)) return true;
        }
        return false;
    }

    // ---- photoelectric: a beam along the front, stopped by a solid block; an entity, a dropped item or a Create belt item breaks it
    public static boolean photo(Level level, BlockPos pos, Direction f, int range) {
        for (int i = 1; i <= range; i++) {
            BlockPos c = pos.relative(f, i);
            if (!level.hasChunkAt(c)) return false;
            if (ShaftSource.itemOnBelt(level, c)) return true;
            BlockState st = level.getBlockState(c);
            // the thin beam through the middle of the cell
            // (narrow sideways, the full height of the cell: things lying on the ground cross it too)
            AABB beam = new AABB(c).deflate(0.3 * (1 - Math.abs(f.getStepX())), 0, 0.3 * (1 - Math.abs(f.getStepZ())));
            if (anyEntity(level, beam, e -> true)) return true;
            if (!st.getCollisionShape(level, c).isEmpty() && st.isSolidRender(level, c)) return false;   // the beam ends on a wall
        }
        return false;
    }

    // ---- limit switch: something touches the front, or a moving part of the actuator tag is there
    public static boolean limit(Level level, BlockPos pos, Direction f) {
        BlockPos c = pos.relative(f);
        if (!level.hasChunkAt(c)) return false;
        if (level.getBlockState(c).is(ACTUATORS)) return true;
        return anyEntity(level, cell(c).deflate(0.05), e -> true);
    }

    // ---- Hall: a magnet in the cells in front (block, dropped item, item in a hand or frame)
    public static boolean magnet(Level level, BlockPos pos, Direction f, int range) {
        for (int i = 1; i <= range; i++) {
            BlockPos c = pos.relative(f, i);
            if (!level.hasChunkAt(c)) return false;
            if (level.getBlockState(c).is(MAGNETIC_BLOCKS)) return true;
            if (anyEntity(level, cell(c), e -> e instanceof ItemEntity it && it.getItem().is(MAGNETIC_ITEMS)
                    || e instanceof ItemFrame fr && fr.getItem().is(MAGNETIC_ITEMS) || e instanceof LivingEntity l && holds(l, MAGNETIC_ITEMS))) return true;
        }
        return false;
    }

    // ---- level: percent 0..100 of the tank / cauldron / inventory in front, -1 when there is nothing to measure
    public static float level(Level level, BlockPos target, Direction from) {
        if (!level.hasChunkAt(target)) return -1;
        BlockState st = level.getBlockState(target);
        if (MdgMachines.kind(level, target) != null) {
            Map<String, Double> m = MdgMachines.read(level, target);
            Double v = m.get("TANK_LVL");
            if (v == null) for (var e : m.entrySet()) if (e.getKey().endsWith("_LVL")) { v = e.getValue(); break; }
            if (v != null) return (float) Math.max(0, Math.min(100, v));
        }
        if (st.getBlock() instanceof LayeredCauldronBlock) return st.getValue(LayeredCauldronBlock.LEVEL) * 100f / 3f;
        if (st.is(Blocks.LAVA_CAULDRON)) return 100f;
        if (st.is(Blocks.CAULDRON)) return 0f;
        var fl = level.getCapability(Capabilities.FluidHandler.BLOCK, target, from);
        if (fl != null && fl.getTanks() > 0) {
            long amount = 0, cap = 0;
            for (int i = 0; i < fl.getTanks(); i++) {
                amount += fl.getFluidInTank(i).getAmount();
                cap += fl.getTankCapacity(i);
            }
            if (cap > 0) return (float) (amount * 100.0 / cap);
        }
        var inv = level.getCapability(Capabilities.ItemHandler.BLOCK, target, from);
        if (inv != null && inv.getSlots() > 0) {
            double fill = 0;
            for (int i = 0; i < inv.getSlots(); i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (!s.isEmpty()) fill += (double) s.getCount() / Math.max(1, Math.min(inv.getSlotLimit(i), s.getMaxStackSize()));
            }
            return (float) (fill * 100.0 / inv.getSlots());
        }
        return -1;
    }

    // ---- temperature of an MDG machine (engine TEMP, motor winding), NaN when there is none
    /** Game tests stand in for the MDG machine (NaN = none). */
    public static final java.util.List<java.util.function.ToDoubleFunction<BlockPos>> TEST_TEMPERATURE = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static double temperature(Level level, BlockPos target) {
        for (var f : TEST_TEMPERATURE) {
            double v = f.applyAsDouble(target);
            if (!Double.isNaN(v)) return v;
        }
        if (!level.hasChunkAt(target) || MdgMachines.kind(level, target) == null) return Double.NaN;
        Map<String, Double> m = MdgMachines.read(level, target);
        Double t = m.get("TEMP");
        if (t == null) t = m.get("WINDING_C");
        return t == null ? Double.NaN : t;
    }
}
