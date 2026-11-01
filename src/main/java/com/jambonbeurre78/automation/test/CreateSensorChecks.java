package com.jambonbeurre78.automation.test;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.compat.CreateSpeed;
import com.jambonbeurre78.automation.sensor.SensorBlock;
import com.jambonbeurre78.automation.sensor.SensorKind;
import com.jambonbeurre78.automation.sensor.SensorNode;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.logistics.depot.DepotBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** The Create-only part of the sensor tests (kept apart so that SensorTests loads without Create). */
final class CreateSensorChecks {
    private CreateSensorChecks() {}

    static void run(GameTestHelper h, BlockPos o) {
        ServerLevel level = h.getLevel();
        for (int x = -1; x <= 8; x++) for (int z = 0; z <= 6; z++) level.setBlock(o.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
        // a depot with an item, a photo sensor looking along it
        Block depot = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:depot"));
        BlockPos dp = o.south(2);
        level.setBlock(dp, depot.defaultBlockState(), Block.UPDATE_ALL);
        var photo = SensorTests.sensor(level, o, SensorKind.PHOTO, Direction.SOUTH, c -> c.range = 3);
        // a creative motor and a shaft, an encoder looking at the shaft from above
        Block motor = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:creative_motor")), sh = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:shaft"));
        BlockPos mp = o.offset(4, 0, 3), shp = mp.east();
        BlockState ms = motor.defaultBlockState();
        if (motor.getStateDefinition().getProperty("facing") instanceof DirectionProperty dprop) ms = ms.setValue(dprop, Direction.EAST);
        level.setBlock(mp, ms, Block.UPDATE_ALL);
        level.setBlock(shp, axisX(sh), Block.UPDATE_ALL);
        level.setBlock(shp.east(), axisX(sh), Block.UPDATE_ALL);
        var enc = SensorTests.sensor(level, shp.above(), SensorKind.ROTARY, Direction.DOWN, c -> c.ppr = 100);
        h.runAtTickTime(4, () -> {
            var be = level.getBlockEntity(dp);
            DepotBehaviour d = BlockEntityBehaviour.get(be, DepotBehaviour.TYPE);
            h.assertTrue(d != null, "depot behaviour");
            d.setHeldItem(new TransportedItemStack(new ItemStack(Items.IRON_INGOT)));
            CreateSpeed.setAt(level, mp, 64);
        });
        h.runAtTickTime(20, () -> h.assertTrue(level.getBlockState(photo.getBlockPos()).getValue(SensorBlock.LIT), "the photo beam sees the item on the depot"));
        h.runAtTickTime(50, () -> {
            h.assertTrue(Math.abs(enc.rpm()) > 10, "the encoder reads the Create shaft speed: " + enc.rpm());
            h.assertTrue(Math.abs(enc.hsc.count) > 20, "and counts: " + enc.hsc.count + " at " + enc.rpm() + " rpm");
            var be = level.getBlockEntity(dp);
            BlockEntityBehaviour.get(be, DepotBehaviour.TYPE).removeHeldItem();
        });
        h.runAtTickTime(66, () -> {
            h.assertFalse(level.getBlockState(photo.getBlockPos()).getValue(SensorBlock.LIT), "the beam is free again");
            h.succeed();
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState axisX(Block shaft) {
        BlockState s = shaft.defaultBlockState();
        if (shaft.getStateDefinition().getProperty("axis") instanceof EnumProperty p) s = s.setValue(p, Direction.Axis.X);
        return s;
    }
}
