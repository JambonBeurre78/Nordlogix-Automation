package com.jambonbeurre78.automation.electrotech;

import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Common config (config/mcautomation-electrotech.toml), read before the recipes load so that a recipe condition can use it.
 * ownPowerCable / ownControlCable = auto | on | off. auto: the power cable is off when Mekanism Diesel Generators is loaded
 * (its own power cables feed the motor boxes then) and on without it; the control cable is on. Off hides the cable from the
 * creative tab (and so from EMI) and makes it uncraftable; cables already placed keep working.
 */
public final class ElectrotechConfig {
    private ElectrotechConfig() {}

    public enum Mode { AUTO, ON, OFF }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    private static final ModConfigSpec.BooleanValue MODULE = B.comment("The hand-wired control panels (wiring cabinets, DIN-rail devices, wires, tools, cables). Off (default, on hold",
                    "while it is redesigned): not craftable, not in the creative tab, no /electrotech command; blocks already placed keep working")
            .define("electrotech.enabled", false);
    private static final ModConfigSpec.EnumValue<Mode> POWER = B.comment("The Nordlogix thin power cable. auto = off when Mekanism Diesel Generators is loaded (use its power cables), on otherwise")
            .defineEnum("electrotech.ownPowerCable", Mode.AUTO);
    private static final ModConfigSpec.EnumValue<Mode> CONTROL = B.comment("The Nordlogix multicore control cable. auto = on")
            .defineEnum("electrotech.ownControlCable", Mode.AUTO);
    public static final ModConfigSpec SPEC = B.build();

    /** Whether the module ("module") or a cable ("power" or "control", needs the module) is available: craftable and in the creative tab. */
    public static boolean enabled(String cable) {
        boolean module = SPEC.isLoaded() && MODULE.get();
        if (cable.equals("module") || !module) return module;
        boolean power = cable.equals("power");
        Mode m = !SPEC.isLoaded() ? Mode.AUTO : (power ? POWER : CONTROL).get();
        return switch (m) {
            case ON -> true;
            case OFF -> false;
            case AUTO -> !power || ModList.get() == null || !ModList.get().isLoaded("mekanismdieselgenerators");
        };
    }
}
