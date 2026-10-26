package com.jambonbeurre78.automation.electrotech;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.neoforged.neoforge.common.conditions.ICondition;

/** Recipe condition: {"type": "mcautomation:electrotech_cable", "cable": "power" | "control"} holds when the config allows that cable. */
public record CableCondition(String cable) implements ICondition {
    public static final MapCodec<CableCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(Codec.STRING.fieldOf("cable").forGetter(CableCondition::cable))
            .apply(i, CableCondition::new));

    @Override
    public boolean test(IContext context) {
        return ElectrotechConfig.enabled(cable);
    }

    @Override
    public MapCodec<? extends ICondition> codec() {
        return CODEC;
    }
}
