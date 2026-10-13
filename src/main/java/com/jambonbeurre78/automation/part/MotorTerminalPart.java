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
import net.neoforged.fml.ModList;

/** The motor terminal on the ME cable: gives the speed of drive Dn to the Create machine faced (or a redstone strength without Create). */
public class MotorTerminalPart extends AutoPart {
    public static final ResourceLocation MODEL_ID = Automation.id("block/part/terminal_0_0");
    private static final IPartModel MODEL = new PartModel(MODEL_ID);
    private int channel, power;
    private int lastSent;

    public MotorTerminalPart(IPartItem<?> item) {
        super(item, "motor_terminal");
    }

    public void setChannel(int c) { channel = c; }

    public int channel() {
        return channel;
    }

    @Override
    public IPartModel getStaticModels() {
        return MODEL;
    }

    public static ResourceLocation[] models() {
        return new ResourceLocation[]{MODEL_ID};
    }

    /** Whether a Create machine with a speed setting is faced. */
    public boolean drivesCreate() {
        return ModList.get().isLoaded("create") && world() != null && world().hasChunkAt(target())
                && com.jambonbeurre78.automation.compat.CreateSpeed.hasScroll(world(), target());
    }

    /** Sets the speed of the Create machine faced (the caller limits it to once a second), or the redstone strength without Create. */
    public void drive(int rpm, boolean send) {
        if (drivesCreate()) {
            if (send) com.jambonbeurre78.automation.compat.CreateSpeed.setAt(world(), target(), rpm);
            setPower(0);
        } else setPower(Math.min(15, Math.round(Math.abs(rpm) * 15f / 256f)));
    }

    public int power() { return power; }

    private void setPower(int v) {
        if (power == v) return;
        power = v;
        var host = getHost();
        if (host != null) {
            host.markForUpdate();
            host.notifyNeighbors();
        }
    }

    @Override
    public int isProvidingWeakPower() {
        return power;
    }

    @Override
    public boolean canConnectRedstone() {
        return true;
    }

    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (!player.level().isClientSide) {
            channel = Math.floorMod(channel + (player.isShiftKeyDown() ? -1 : 1), 8);
            getHost().markForSave();
            player.displayClientMessage(Component.translatable("message.mcautomation.part.channel", "D" + channel), true);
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
        channel = Math.max(0, Math.min(7, data.getInt("Channel")));
    }
}
