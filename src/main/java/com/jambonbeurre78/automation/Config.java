package com.jambonbeurre78.automation;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server configuration (serverconfig/mcautomation-server.toml). The defaults are the behaviour of the mod before the
 * file existed. Every getter falls back to its default while the file is not loaded (unit tests, early ticks).
 */
public final class Config {
    private Config() {}

    public static final int DEF_MAX_PLC = 4, DEF_FE_PER_AMP = 2, DEF_DRIVE_FE = 32, DEF_ROBOT_FE = 40, DEF_BUFFER = 2_000_000, DEF_POE = 4096,
            DEF_SYNC_WATCHED = 2, DEF_SYNC_IDLE = 20, DEF_LAPTOP_SYNC = 4, DEF_ST_STEPS = 50_000, DEF_ST_MS = 5,
            DEF_PAYLOAD = 400_000, DEF_COOLDOWN = 10, DEF_HMI_SYNC = 10, DEF_ACTIONS = 60, DEF_RUNGS = 60, DEF_COLS = 8, DEF_BLOCKS = 32;

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    private static final ModConfigSpec.IntValue MAX_PLC = B.comment("PLC cabinets one ME network can run (the others fault: too many PLCs)")
            .defineInRange("maxPlcPerNetwork", DEF_MAX_PLC, 1, 64);
    private static final ModConfigSpec.IntValue FE_PER_AMP = B.comment("FE per tick drawn per ampere on the backplane")
            .defineInRange("fePerAmpere", DEF_FE_PER_AMP, 0, 10_000);
    private static final ModConfigSpec.IntValue DRIVE_FE = B.comment("FE per tick a variable speed drive draws at full speed")
            .defineInRange("driveFe", DEF_DRIVE_FE, 0, 100_000);
    private static final ModConfigSpec.IntValue ROBOT_FE = B.comment("FE one move of an industrial robot costs (at 100 % speed)")
            .defineInRange("robotMoveFe", DEF_ROBOT_FE, 0, 100_000);
    private static final ModConfigSpec.IntValue BUFFER = B.comment("FE buffer of a cabinet")
            .defineInRange("cabinetBuffer", DEF_BUFFER, 1_000, 1_000_000_000);
    private static final ModConfigSpec.IntValue POE = B.comment("FE per tick a network adapter hands to the machine it faces (PoE)")
            .defineInRange("poeFePerTick", DEF_POE, 0, 10_000_000);
    private static final ModConfigSpec.IntValue SYNC_WATCHED = B.comment("Ticks between cabinet updates to the clients while someone watches it")
            .defineInRange("cabinetSyncWatchedTicks", DEF_SYNC_WATCHED, 1, 200);
    private static final ModConfigSpec.IntValue SYNC_IDLE = B.comment("Ticks between cabinet updates to the clients when nobody watches it (a change is sent at once)")
            .defineInRange("cabinetSyncIdleTicks", DEF_SYNC_IDLE, 1, 1200);
    private static final ModConfigSpec.IntValue LAPTOP_SYNC = B.comment("Ticks between engineering laptop updates while it is open")
            .defineInRange("laptopSyncTicks", DEF_LAPTOP_SYNC, 1, 200);
    private static final ModConfigSpec.IntValue HMI_SYNC = B.comment("Ticks between HMI panel updates to the players near it")
            .defineInRange("hmiSyncTicks", DEF_HMI_SYNC, 1, 200);
    private static final ModConfigSpec.IntValue ACTIONS = B.comment("Largest number of editing actions per second one player may send to the cabinet screen / engineering laptop (0 = no limit)")
            .defineInRange("maxActionsPerSecond", DEF_ACTIONS, 0, 10_000);
    private static final ModConfigSpec.IntValue ST_STEPS = B.comment("Scan time budget: statements / loop turns of Structured Text per scan before the program faults")
            .defineInRange("stStepLimit", DEF_ST_STEPS, 100, 10_000_000);
    private static final ModConfigSpec.IntValue ST_MS = B.comment("Scan time budget: milliseconds of wall time of Structured Text per scan before the program faults")
            .defineInRange("stTimeLimitMs", DEF_ST_MS, 1, 1000);
    private static final ModConfigSpec.IntValue PAYLOAD = B.comment("Largest project (characters) the server accepts from a client")
            .defineInRange("maxProjectChars", DEF_PAYLOAD, 1_000, 400_000);
    private static final ModConfigSpec.IntValue COOLDOWN = B.comment("Minimum ticks between two project uploads / program edits of one player (0 = no limit)")
            .defineInRange("actionCooldownTicks", DEF_COOLDOWN, 0, 1200);
    private static final ModConfigSpec.IntValue RUNGS = B.comment("Networks (rungs) of each ladder / FBD block of a PLC created from now on (programs already saved keep their size)")
            .defineInRange("ladderNetworks", DEF_RUNGS, 30, 255);
    private static final ModConfigSpec.IntValue COLS = B.comment("Contacts per row of a ladder network of a PLC created from now on (6 is the original size; more makes the editor wider)")
            .defineInRange("ladderColumns", DEF_COLS, 6, 10);
    private static final ModConfigSpec.IntValue BLOCKS = B.comment("Program blocks (OB1, the functions and the Structured Text blocks) of a PLC created from now on")
            .defineInRange("maxProgramBlocks", DEF_BLOCKS, 11, 64);
    private static final ModConfigSpec.BooleanValue LOCK_NEW = B.comment("New PLCs start locked (only their owner, owner's team and operators can run / stop / edit them)")
            .define("lockNewPlcs", false);
    private static final ModConfigSpec.BooleanValue PLAN_INV = B.comment("Machine plan: printing takes the blocks from the player's inventory (false = free, like creative)")
            .define("plan.buildsFromInventory", true);
    private static final ModConfigSpec.BooleanValue PLAN_SLOW = B.comment("Machine plan: print block by block, 4 cells a tick, with sound and sparks (false = everything at once)")
            .define("plan.buildsBlockByBlock", true);
    public static final ModConfigSpec SPEC = B.build();

    private static int get(ModConfigSpec.IntValue v, int def) {
        return SPEC.isLoaded() ? v.get() : def;
    }

    public static int maxPlc() { return get(MAX_PLC, DEF_MAX_PLC); }
    public static int fePerAmp() { return get(FE_PER_AMP, DEF_FE_PER_AMP); }
    public static int driveFe() { return get(DRIVE_FE, DEF_DRIVE_FE); }
    public static int robotFe() { return get(ROBOT_FE, DEF_ROBOT_FE); }
    public static int buffer() { return get(BUFFER, DEF_BUFFER); }
    public static int poe() { return get(POE, DEF_POE); }
    public static int syncWatched() { return get(SYNC_WATCHED, DEF_SYNC_WATCHED); }
    public static int syncIdle() { return get(SYNC_IDLE, DEF_SYNC_IDLE); }
    public static int laptopSync() { return get(LAPTOP_SYNC, DEF_LAPTOP_SYNC); }
    public static int hmiSync() { return get(HMI_SYNC, DEF_HMI_SYNC); }
    public static int maxActionsPerSecond() { return get(ACTIONS, DEF_ACTIONS); }
    public static int stSteps() { return get(ST_STEPS, DEF_ST_STEPS); }
    public static int stMs() { return get(ST_MS, DEF_ST_MS); }
    public static int maxProjectChars() { return get(PAYLOAD, DEF_PAYLOAD); }
    public static int cooldown() { return get(COOLDOWN, DEF_COOLDOWN); }
    public static int ladderNetworks() { return get(RUNGS, DEF_RUNGS); }
    public static int ladderColumns() { return get(COLS, DEF_COLS); }
    public static int maxProgramBlocks() { return get(BLOCKS, DEF_BLOCKS); }
    public static boolean planFromInventory() { return !SPEC.isLoaded() || PLAN_INV.get(); }
    public static boolean planBlockByBlock() { return !SPEC.isLoaded() || PLAN_SLOW.get(); }
    public static boolean lockNew() { return SPEC.isLoaded() && LOCK_NEW.get(); }

    /** Pushes the values that live in engine classes (no Minecraft there) into them. */
    public static void apply() {
        com.jambonbeurre78.automation.iec.StProgram.STEP_LIMIT = stSteps();
        com.jambonbeurre78.automation.iec.StProgram.TIME_LIMIT_NS = stMs() * 1_000_000L;
        com.jambonbeurre78.automation.plc.Plc.RUNGS = ladderNetworks();
        com.jambonbeurre78.automation.plc.Plc.COLS = ladderColumns();
        com.jambonbeurre78.automation.plc.Plc.MAX_BLOCKS = maxProgramBlocks();
    }
}
