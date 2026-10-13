package com.jambonbeurre78.automation.net.bus;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.DyeColor;

import javax.annotation.Nullable;

/** Colour of a field cable: cables of two different colours never join; a neutral cable joins every colour (like AE2). */
public enum CableColor implements StringRepresentable {
    NONE(null), WHITE(DyeColor.WHITE), ORANGE(DyeColor.ORANGE), MAGENTA(DyeColor.MAGENTA), LIGHT_BLUE(DyeColor.LIGHT_BLUE),
    YELLOW(DyeColor.YELLOW), LIME(DyeColor.LIME), PINK(DyeColor.PINK), GRAY(DyeColor.GRAY), LIGHT_GRAY(DyeColor.LIGHT_GRAY),
    CYAN(DyeColor.CYAN), PURPLE(DyeColor.PURPLE), BLUE(DyeColor.BLUE), BROWN(DyeColor.BROWN), GREEN(DyeColor.GREEN),
    RED(DyeColor.RED), BLACK(DyeColor.BLACK);

    @Nullable
    public final DyeColor dye;

    CableColor(@Nullable DyeColor dye) {
        this.dye = dye;
    }

    @Override
    public String getSerializedName() {
        return dye == null ? "none" : dye.getSerializedName();
    }

    public static CableColor of(DyeColor d) {
        return values()[d.ordinal() + 1];
    }

    public boolean joins(CableColor o) {
        return this == NONE || o == NONE || this == o;
    }

    /** Jacket tint (the neutral cable is a dark steel grey). */
    public int tint() {
        if (dye == null) return 0x5C636B;
        int c = dye.getTextureDiffuseColor() & 0xFFFFFF;
        return c;
    }
}
