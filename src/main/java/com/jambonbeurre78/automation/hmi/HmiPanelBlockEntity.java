package com.jambonbeurre78.automation.hmi;

import com.jambonbeurre78.automation.Automation;
import com.jambonbeurre78.automation.grid.GridBlockEntity;
import com.jambonbeurre78.automation.scada.PlantData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumSet;
import java.util.Set;

/** The HMI panel: a node of the ME network; while someone looks at it, it sends them the plant snapshot twice a second. */
public class HmiPanelBlockEntity extends GridBlockEntity {
    private final PlantData.History history = new PlantData.History();
    private int viewers;
    /** Client: the last snapshot received. */
    public CompoundTag data = new CompoundTag();

    public HmiPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Automation.HMI_BE.get(), pos, state, "hmi_panel");
    }

    @Override
    protected Set<Direction> exposedSides() {
        return EnumSet.allOf(Direction.class);
    }

    public void open(Player player) {
        if (player instanceof ServerPlayer sp)
            sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new HmiMenu(id, inv, worldPosition), Component.translatable("block.mcautomation.hmi_panel")),
                    buf -> buf.writeBlockPos(worldPosition));
        sync();
    }

    public void viewerAdded() { viewers++; }

    public void viewerRemoved() { viewers = Math.max(0, viewers - 1); }

    public void serverTick() {
        if (level == null) return;
        // the trend and the alarm log run all the time (once a second), the screen only gets them while watched
        if (level.getGameTime() % 20 == 0 && grid() != null) data = PlantData.build(grid(), level, history);
        if (viewers > 0 && level.getGameTime() % 10 == 0) sync();
    }

    public void press(int plc, int op, boolean on) {
        if (grid() != null) PlantData.press(grid(), plc, op, on);
    }

    private void sync() {
        if (level == null || level.isClientSide) return;
        if (grid() != null) data = PlantData.build(grid(), level, history);
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.put("Data", data);
        return t;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider reg) {
        data = tag.getCompound("Data");
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider reg) {
        data = pkt.getTag().getCompound("Data");
    }
}
