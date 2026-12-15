package com.jambonbeurre78.automation.cabinet;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * Redwell RX cabinet: an enclosure with a viewing window over the chassis, same interaction as the Nordlogix cabinet (sections side
 * by side, right click opens the doors and the rack screen). Only RX cards fit; its PLC shares tags with the Nordlogix ones.
 */
public class RedwellCabinetBlock extends CabinetSectionBlock {
    public static final MapCodec<RedwellCabinetBlock> CODEC = simpleCodec(RedwellCabinetBlock::new);

    public RedwellCabinetBlock(Properties p) {
        super(p);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public Family family() {
        return Family.REDWELL;
    }
}
