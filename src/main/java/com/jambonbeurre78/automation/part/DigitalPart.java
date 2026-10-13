package com.jambonbeurre78.automation.part;

import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.parts.PartModel;
import com.jambonbeurre78.automation.Automation;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A digital I/O module on the ME cable: an input reads the redstone signal of the block faced, an output powers it (channel %In.x / %Qn.x). */
public class DigitalPart extends AutoPart {
    public static final ResourceLocation INPUT_MODEL = Automation.id("block/part/input_0_0"), OUTPUT_MODEL = Automation.id("block/part/output_0_0");
    private static final IPartModel IN = new PartModel(INPUT_MODEL), OUT = new PartModel(OUTPUT_MODEL);
    public final boolean output;
    private int channel;
    private boolean on;

    public DigitalPart(IPartItem<?> item, boolean output) {
        super(item, output ? "digital_output" : "digital_input");
        this.output = output;
    }

    public void setChannel(int c) { channel = c; }

    public int channel() {
        return channel;
    }

    /** Input: whether the faced block gives a redstone signal. */
    public boolean signal() {
        var level = world();
        return level != null && level.hasChunkAt(target()) && level.getSignal(target(), getSide()) > 0;
    }

    /** Output: drives the redstone signal given to the faced block. */
    public void setOutput(boolean v) {
        if (on == v) return;
        on = v;
        var host = getHost();
        if (host != null) {
            host.markForUpdate();
            host.notifyNeighbors();
        }
    }

    @Override
    public int isProvidingWeakPower() {
        return output && on ? 15 : 0;
    }

    @Override
    public int isProvidingStrongPower() {
        return output && on ? 15 : 0;
    }

    @Override
    public boolean canConnectRedstone() {
        return output;
    }

    @Override
    public IPartModel getStaticModels() {
        return output ? OUT : IN;
    }

    public static ResourceLocation[] models() {
        return new ResourceLocation[]{INPUT_MODEL, OUTPUT_MODEL};
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!player.level().isClientSide) {
            channel = Math.floorMod(channel + (player.isShiftKeyDown() ? -1 : 1), 32);
            getHost().markForSave();
            player.displayClientMessage(Component.translatable("message.mcautomation.part.channel", (output ? "Q" : "I") + channel), true);
        }
        return true;
    }

    @Override
    public void writeToNBT(CompoundTag data, HolderLookup.Provider reg) {
        super.writeToNBT(data, reg);
        data.putInt("Channel", channel);
    }

    @Override
    public void readFromNBT(CompoundTag data, HolderLookup.Provider reg) {
        super.readFromNBT(data, reg);
        channel = Math.max(0, Math.min(31, data.getInt("Channel")));
    }
}
