package com.jambonbeurre78.automation.demo;

import com.jambonbeurre78.automation.hmi.HmiConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** The HMI screens of the refinery demo, as an operator would draw them in the HMI editor. */
final class DemoHmi {
    private DemoHmi() {}

    static final int GREEN = 0xFF3DBE5A, RED = 0xFFE04040, BLUE = 0xFF4AA3E0, ORANGE = 0xFFE0A030, INK = 0xFF1E2A35, GREY = 0xFF7D8892;

    static CompoundTag e(ListTag es, int type, int x, int y, int w, int h, String text, String tag) {
        CompoundTag c = HmiConfig.element(type, x, y);
        c.putInt("W", w);
        c.putInt("H", h);
        c.putString("S", text);
        c.putString("G", tag);
        es.add(c);
        return c;
    }

    static ListTag screen(ListTag screens, String name) {
        CompoundTag s = new CompoundTag();
        s.putString("N", name);
        ListTag es = new ListTag();
        s.put("E", es);
        screens.add(s);
        return es;
    }

    /** The control room wall, 4 x 3 panels (256 x 192 px): crude unit, conversion, alarms. */
    static CompoundTag controlRoom() {
        ListTag screens = new ListTag();
        // 1. crude unit
        ListTag a = screen(screens, "Crude unit");
        e(a, HmiConfig.LABEL, 6, 15, 100, 9, "CRUDE UNIT  (PLC CRUDE)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 27, 46, 16, "Start", "CRUDE.HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 56, 27, 46, 16, "Stop", "CRUDE.HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.LAMP, 6, 47, 96, 9, "Plant run", "CRUDE.Plant_Run").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 58, 96, 9, "Unit at full rate", "CRUDE.Unit_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 69, 96, 9, "Alarm", "CRUDE.Alarm").putInt("C", RED);
        e(a, HmiConfig.LABEL, 6, 82, 40, 8, "Step", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 50, 80, 52, 12, "", "CRUDE.Step");
        e(a, HmiConfig.LABEL, 6, 96, 40, 8, "Desalted", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 50, 94, 52, 12, "mB", "CRUDE.Crude_Total");
        // product tanks
        e(a, HmiConfig.LABEL, 6, 111, 100, 8, "Product tanks  %", "").putInt("C", GREY);
        String[] tanks = {"T_KERO", "T_HEAVY", "T_GASO", "T_SLUDGE", "T_DIESEL"};
        String[] short_ = {"KER", "HFO", "GAS", "SLG", "DSL"};
        for (int i = 0; i < 5; i++) {
            e(a, HmiConfig.BAR, 8 + i * 19, 121, 14, 44, "", tanks[i] + ".TANK_LVL").putInt("C", i == 4 ? ORANGE : BLUE);
            e(a, HmiConfig.LABEL, 7 + i * 19, 167, 18, 7, short_[i], "").putInt("C", INK);
        }
        // machines and the diesel trend
        String[] units = {"SEP", "FURNACE", "COLUMN", "GEN", "GEN_2"};
        for (int i = 0; i < units.length; i++) e(a, HmiConfig.UNIT, 112, 15 + i * 21, 138, 19, "", units[i]);
        e(a, HmiConfig.TREND, 112, 122, 138, 40, "Diesel day tank %", "T_DIESEL.TANK_LVL").putInt("C", ORANGE);
        e(a, HmiConfig.NAV, 112, 165, 66, 14, "Conversion", "").putInt("K", 1);
        e(a, HmiConfig.NAV, 184, 165, 66, 14, "Alarms", "").putInt("K", 2);
        // 2. conversion
        ListTag b = screen(screens, "Conversion");
        e(b, HmiConfig.LABEL, 6, 15, 120, 9, "CONVERSION  (PLC CONV)", "").putInt("C", INK);
        e(b, HmiConfig.LAMP, 6, 28, 100, 9, "Permit (crude)", "CONV.Permit").putInt("C", GREEN);
        e(b, HmiConfig.LAMP, 6, 39, 100, 9, "Running", "CONV.Running").putInt("C", GREEN);
        e(b, HmiConfig.LAMP, 6, 50, 100, 9, "Load shedding", "CONV.Load_Shed").putInt("C", ORANGE);
        e(b, HmiConfig.LABEL, 6, 64, 50, 8, "Diesel made", "").putInt("C", GREY);
        e(b, HmiConfig.VALUE, 58, 62, 48, 12, "mB", "CONV.Diesel_Made");
        e(b, HmiConfig.LABEL, 6, 78, 50, 8, "Gasoline", "").putInt("C", GREY);
        e(b, HmiConfig.VALUE, 58, 76, 48, 12, "mB", "CONV.Gasoline_Made");
        e(b, HmiConfig.LABEL, 6, 92, 50, 8, "Gen load", "").putInt("C", GREY);
        e(b, HmiConfig.VALUE, 58, 90, 48, 12, "%", "CONV.Gen_Load");
        e(b, HmiConfig.TREND, 6, 108, 100, 54, "Gen load %", "CONV.Gen_Load").putInt("C", GREEN);
        String[] conv = {"VAC", "COKER", "HDT", "REFORMER", "COMP", "CLAUS", "BLEND", "FCC"};
        for (int i = 0; i < conv.length; i++) e(b, HmiConfig.UNIT, 112 + (i % 2) * 70, 15 + (i / 2) * 26, 66, 23, "", conv[i]);
        e(b, HmiConfig.NAV, 112, 165, 66, 14, "Crude unit", "").putInt("K", 0);
        e(b, HmiConfig.NAV, 184, 165, 66, 14, "Alarms", "").putInt("K", 2);
        // 3. alarms
        ListTag c = screen(screens, "Alarms");
        e(c, HmiConfig.ALARMS, 6, 16, 244, 140, "Alarm log (both PLCs)", "");
        e(c, HmiConfig.NAV, 6, 165, 80, 14, "Crude unit", "").putInt("K", 0);
        e(c, HmiConfig.NAV, 92, 165, 80, 14, "Conversion", "").putInt("K", 1);
        CompoundTag t = new CompoundTag();
        t.put("Screens", screens);
        return HmiConfig.sanitize(t);
    }

    /** A local panel by the desalter, 2 x 2 panels (128 x 128 px). */
    static CompoundTag desalter() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Desalter SEP");
        e(a, HmiConfig.UNIT, 4, 15, 120, 20, "Desalter", "SEP");
        e(a, HmiConfig.BAR, 4, 40, 16, 60, "", "SEP.CRUDE_LVL").putInt("C", 0xFF8A6A3A);
        e(a, HmiConfig.LABEL, 2, 102, 22, 8, "Crude", "").putInt("C", INK);
        e(a, HmiConfig.LABEL, 26, 40, 40, 8, "Rate", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 64, 38, 60, 12, "mB/t", "SEP.RATE");
        e(a, HmiConfig.LAMP, 26, 54, 98, 9, "No crude", "CRUDE.AL_NoCrude").putInt("C", RED);
        e(a, HmiConfig.LAMP, 26, 65, 98, 9, "Motor trip", "CRUDE.AL_MotorTrip").putInt("C", RED);
        e(a, HmiConfig.TREND, 26, 78, 98, 36, "Crude %", "SEP.CRUDE_LVL").putInt("C", 0xFF8A6A3A);
        CompoundTag t = new CompoundTag();
        t.put("Screens", screens);
        return HmiConfig.sanitize(t);
    }

    private static CompoundTag finish(ListTag screens) {
        CompoundTag t = new CompoundTag();
        t.put("Screens", screens);
        return HmiConfig.sanitize(t);
    }

    /** Lesson 2 (counter), 3 x 2 panels: count, set point, lamps and the same three buttons as the real ones. */
    static CompoundTag counter() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Batch counter");
        e(a, HmiConfig.LABEL, 6, 15, 150, 9, "BATCH COUNTER  (block COUNT_BATCH)", "").putInt("C", INK);
        e(a, HmiConfig.LABEL, 6, 32, 40, 8, "Count", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 50, 30, 56, 12, "parts", "Count");
        CompoundTag t = e(a, HmiConfig.LABEL, 6, 48, 40, 8, "Target", "");
        t.putInt("C", GREY);
        CompoundTag sp = e(a, HmiConfig.SETPOINT, 50, 46, 56, 14, "parts", "Target");
        sp.putFloat("A", 1);
        sp.putFloat("B", 20);
        e(a, HmiConfig.LAMP, 6, 66, 100, 9, "Batch done", "Batch_Done").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 77, 100, 9, "Filling", "Filling").putInt("C", RED);
        CompoundTag bar = e(a, HmiConfig.BAR, 150, 28, 16, 58, "", "Count");
        bar.putInt("C", BLUE);
        bar.putFloat("A", 0);
        bar.putFloat("B", 20);
        e(a, HmiConfig.LABEL, 130, 88, 56, 7, "0 .. 20 parts", "").putInt("C", GREY);
        e(a, HmiConfig.BUTTON, 6, 100, 56, 16, "+1 part", "HMI_Part").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 68, 100, 56, 16, "-1 part", "HMI_Remove").putInt("C", ORANGE);
        e(a, HmiConfig.BUTTON, 130, 100, 56, 16, "Reset", "HMI_Reset").putInt("C", RED);
        return finish(screens);
    }

    /** Lesson 4 (analog), 3 x 2 panels: the scaled level as a bar, a number, a trend and the alarm. */
    static CompoundTag analog() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Level monitor");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "LEVEL MONITOR  (block SCALE)", "").putInt("C", INK);
        e(a, HmiConfig.BAR, 6, 28, 18, 92, "", "Level_Pct").putInt("C", BLUE);
        e(a, HmiConfig.LABEL, 32, 30, 30, 8, "Level", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 66, 28, 58, 12, "%", "Level_Pct");
        e(a, HmiConfig.LABEL, 32, 45, 30, 8, "Raw", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 66, 43, 58, 12, "of 15", "Hopper_Raw");
        e(a, HmiConfig.LAMP, 32, 60, 150, 9, "High alarm  (above 80 %)", "High_Alarm").putInt("C", RED);
        e(a, HmiConfig.LAMP, 32, 71, 150, 9, "Source: daylight sensor", "Use_Sun").putInt("C", ORANGE);
        e(a, HmiConfig.TREND, 32, 84, 154, 38, "Level %", "Level_Pct").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 12 (sensors), 3 x 2 panels: the six sensor lamps, the level, the beam counter. */
    static CompoundTag sensors() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Sensor bench");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "SENSOR BENCH  (block SENSORS)", "").putInt("C", INK);
        e(a, HmiConfig.LAMP, 6, 28, 84, 9, "Inductive (metal)", "Ind_Det").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 6, 39, 84, 9, "Capacitive (any)", "Cap_Det").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 6, 50, 84, 9, "Photo beam", "Photo_Det").putInt("C", RED);
        e(a, HmiConfig.LAMP, 6, 61, 84, 9, "Hall (magnet)", "Hall_Det").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 6, 72, 84, 9, "Limit switch", "Limit_Det").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 83, 84, 9, "Level high (60 %)", "Level_High").putInt("C", BLUE);
        e(a, HmiConfig.BAR, 100, 28, 16, 64, "", "Level_Pct").putInt("C", BLUE);
        e(a, HmiConfig.LABEL, 122, 30, 40, 8, "Level", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 122, 40, 56, 12, "%", "Level_Pct");
        e(a, HmiConfig.LABEL, 122, 58, 56, 8, "Beam crossings", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 122, 68, 56, 12, "", "Beam_Count");
        e(a, HmiConfig.BUTTON, 122, 86, 56, 14, "Reset", "HMI_Reset").putInt("C", RED);
        e(a, HmiConfig.TREND, 6, 98, 110, 24, "Level %", "Level_Pct").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 13 (encoder), 3 x 2 panels: drive keys, count, revolutions, rpm, angle, compare lamp. */
    static CompoundTag encoder() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Encoder");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "ENCODER  (HSC card, 100 counts per turn)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Stop", "HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.LABEL, 104, 32, 30, 8, "Speed", "").putInt("C", GREY);
        CompoundTag sp = e(a, HmiConfig.SETPOINT, 136, 30, 46, 14, "P", "HMI_Speed");
        sp.putFloat("A", 0);
        sp.putFloat("B", 15);
        e(a, HmiConfig.LABEL, 6, 52, 40, 8, "Count", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 50, 60, 12, "counts", "Count");
        e(a, HmiConfig.LABEL, 6, 66, 40, 8, "Turns", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 64, 60, 12, "rev", "Revs");
        e(a, HmiConfig.LABEL, 6, 80, 40, 8, "Speed", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 78, 60, 12, "rpm", "Rpm");
        e(a, HmiConfig.LABEL, 6, 94, 40, 8, "Angle", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 92, 60, 12, "deg", "Angle");
        e(a, HmiConfig.LAMP, 114, 52, 70, 9, "Running", "Drv_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 114, 63, 70, 9, "Counting up", "Counting_Up").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 114, 74, 70, 9, "Count >= 500", "Cmp_Hit").putInt("C", ORANGE);
        e(a, HmiConfig.BUTTON, 114, 88, 34, 16, "Zero", "HMI_CountReset").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 150, 88, 34, 16, "Load 1000", "HMI_Preset").putInt("C", ORANGE);
        e(a, HmiConfig.TREND, 6, 108, 110, 14, "rpm", "Rpm").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 14 (servo), 3 x 2 panels: power, reset, home, stop, four target buttons, the position and the lamps. */
    static CompoundTag servo() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Servo 1");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "SERVO 1  (VF-2 in position mode, degrees)", "").putInt("C", INK);
        CompoundTag pw = e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Power", "HMI_Power");
        pw.putInt("C", GREEN);
        pw.putInt("M", HmiConfig.TOGGLE);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Reset", "HMI_Reset").putInt("C", ORANGE);
        e(a, HmiConfig.BUTTON, 102, 28, 44, 16, "Home", "HMI_Home").putInt("C", BLUE);
        e(a, HmiConfig.BUTTON, 150, 28, 34, 16, "Stop", "HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 6, 50, 40, 16, "0", "HMI_Go0").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 50, 50, 40, 16, "90", "HMI_Go1").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 94, 50, 40, 16, "180", "HMI_Go2").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 138, 50, 40, 16, "270", "HMI_Go3").putInt("C", GREEN);
        e(a, HmiConfig.LABEL, 6, 74, 40, 8, "Position", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 72, 56, 12, "deg", "Pos_Deg");
        e(a, HmiConfig.LABEL, 6, 90, 40, 8, "Speed", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 88, 56, 12, "rpm", "Speed_Rpm");
        e(a, HmiConfig.LAMP, 110, 72, 74, 9, "Ready", "Svo_Ready").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 110, 83, 74, 9, "Moving", "Svo_Moving").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 110, 94, 74, 9, "In position", "Svo_InPos").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 110, 105, 74, 9, "Homed", "Svo_Homed").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 110, 116, 74, 9, "Fault", "Svo_Fault").putInt("C", RED);
        e(a, HmiConfig.TREND, 6, 104, 98, 20, "Position", "Pos_Deg").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 6 (drive on the NET card), 3 x 2 panels. */
    static CompoundTag drive() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Drive 1");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "DRIVE 1  (VF-2 on the NET card)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Stop", "HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 102, 28, 44, 16, "Reset", "HMI_Reset").putInt("C", ORANGE);
        CompoundTag rev = e(a, HmiConfig.BUTTON, 150, 28, 38, 16, "Rev", "HMI_Reverse");
        rev.putInt("C", BLUE);
        rev.putInt("M", HmiConfig.TOGGLE);
        e(a, HmiConfig.LABEL, 6, 52, 40, 8, "Preset", "").putInt("C", GREY);
        CompoundTag sp = e(a, HmiConfig.SETPOINT, 46, 50, 52, 14, "P", "HMI_Preset");
        sp.putFloat("A", 0);
        sp.putFloat("B", 15);
        e(a, HmiConfig.LABEL, 6, 70, 40, 8, "Speed", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 68, 52, 12, "rpm", "Speed_Rpm");
        e(a, HmiConfig.LAMP, 106, 50, 80, 9, "Running", "Drv_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 61, 80, 9, "At speed", "At_Speed").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 72, 80, 9, "Fault", "Drv_Fault").putInt("C", RED);
        e(a, HmiConfig.LAMP, 106, 83, 80, 9, "Braking", "Drv_Braking").putInt("C", ORANGE);
        e(a, HmiConfig.TREND, 6, 88, 94, 34, "Speed rpm", "Speed_Rpm").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 7 (robot on the NET card), 3 x 2 panels. */
    static CompoundTag robot() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Robot 1");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "ROBOT 1  (RA-6 on the NET card)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Stop", "HMI_Stop").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 102, 28, 44, 16, "Reset", "HMI_Reset").putInt("C", ORANGE);
        e(a, HmiConfig.LABEL, 6, 52, 40, 8, "Step", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 50, 52, 12, "of 5", "Step_No");
        e(a, HmiConfig.LABEL, 6, 70, 40, 8, "Ingots", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 68, 52, 12, "done", "Parts");
        e(a, HmiConfig.LAMP, 106, 50, 80, 9, "Running", "Rob_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 61, 80, 9, "Waiting", "Rob_Waiting").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 106, 72, 80, 9, "Holding", "Rob_Holding").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 106, 83, 80, 9, "Fault", "Rob_Fault").putInt("C", RED);
        e(a, HmiConfig.TREND, 6, 88, 94, 34, "Ingots", "Parts").putInt("C", GREEN);
        return finish(screens);
    }

    private static void robotButtons(ListTag a, boolean reset) {
        e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Stop", "HMI_Stop").putInt("C", RED);
        if (reset) e(a, HmiConfig.BUTTON, 102, 28, 44, 16, "Reset", "HMI_Reset").putInt("C", ORANGE);
    }

    private static void robotLamps(ListTag a, int x, int y, boolean holding) {
        e(a, HmiConfig.LAMP, x, y, 80, 9, "Running", "Rob_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, x, y + 11, 80, 9, "Waiting", "Rob_Waiting").putInt("C", ORANGE);
        if (holding) e(a, HmiConfig.LAMP, x, y + 22, 80, 9, "Holding", "Rob_Holding").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, x, y + (holding ? 33 : 22), 80, 9, "Fault", "Rob_Fault").putInt("C", RED);
    }

    /** Lesson 8 (sorting), 3 x 2 panels: counts per bin. */
    static CompoundTag sort() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Sorting cell");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "SORTING  (robot, block SORT1)", "").putInt("C", INK);
        robotButtons(a, true);
        e(a, HmiConfig.LABEL, 6, 52, 40, 8, "Bin A", "").putInt("C", ORANGE);
        e(a, HmiConfig.VALUE, 46, 50, 52, 12, "ores", "Bin_Ores");
        e(a, HmiConfig.LABEL, 6, 66, 40, 8, "Bin B", "").putInt("C", GREEN);
        e(a, HmiConfig.VALUE, 46, 64, 52, 12, "food", "Bin_Food");
        e(a, HmiConfig.LABEL, 6, 80, 40, 8, "Bin C", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 78, 52, 12, "rest", "Bin_Other");
        e(a, HmiConfig.LABEL, 6, 94, 40, 8, "Sorted", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 92, 52, 12, "items", "Sorted");
        CompoundTag b1 = e(a, HmiConfig.BAR, 110, 28, 14, 54, "", "Bin_Ores");
        b1.putInt("C", ORANGE);
        b1.putFloat("B", 20);
        CompoundTag b2 = e(a, HmiConfig.BAR, 130, 28, 14, 54, "", "Bin_Food");
        b2.putInt("C", GREEN);
        b2.putFloat("B", 20);
        CompoundTag b3 = e(a, HmiConfig.BAR, 150, 28, 14, 54, "", "Bin_Other");
        b3.putInt("C", GREY);
        b3.putFloat("B", 20);
        e(a, HmiConfig.LABEL, 112, 84, 10, 7, "A", "").putInt("C", INK);
        e(a, HmiConfig.LABEL, 132, 84, 10, 7, "B", "").putInt("C", INK);
        e(a, HmiConfig.LABEL, 152, 84, 10, 7, "C", "").putInt("C", INK);
        robotLamps(a, 106, 92, false);
        return finish(screens);
    }

    /** Lesson 9 (palletizing), 3 x 2 panels: the four pallets as bars, the pallet being filled, the full lamp. */
    static CompoundTag palletize() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Palletizing");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "PALLETIZING  (robot, block PALLET1)", "").putInt("C", INK);
        robotButtons(a, true);
        String[] tags = {"Pal1", "Pal2", "Pal3", "Pal4"};
        for (int i = 0; i < 4; i++) {
            CompoundTag bar = e(a, HmiConfig.BAR, 10 + i * 24, 50, 16, 52, "", tags[i]);
            bar.putInt("C", i % 2 == 0 ? BLUE : ORANGE);
            bar.putFloat("A", 0);
            bar.putFloat("B", 6);
            e(a, HmiConfig.LABEL, 14 + i * 24, 104, 12, 7, "P" + (i + 1), "").putInt("C", INK);
        }
        e(a, HmiConfig.LABEL, 112, 52, 40, 8, "Filling", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 150, 50, 36, 12, "", "Pallet_No");
        e(a, HmiConfig.LABEL, 112, 66, 40, 8, "Parts", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 150, 64, 36, 12, "", "Total");
        e(a, HmiConfig.LAMP, 106, 82, 80, 9, "Pallet full", "Pallet_Full").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 93, 80, 9, "Running", "Rob_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 104, 80, 9, "Fault", "Rob_Fault").putInt("C", RED);
        return finish(screens);
    }

    /** Lesson 10 (machine tending), 3 x 2 panels. */
    static CompoundTag tending() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Machine tending");
        e(a, HmiConfig.LABEL, 6, 15, 170, 9, "MACHINE TENDING  (block TEND1)", "").putInt("C", INK);
        robotButtons(a, true);
        e(a, HmiConfig.LABEL, 6, 52, 40, 8, "Step", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 50, 52, 12, "of 6", "Step_No");
        e(a, HmiConfig.LABEL, 6, 70, 40, 8, "Ingots", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 46, 68, 52, 12, "done", "Parts");
        e(a, HmiConfig.LAMP, 106, 50, 80, 9, "Machine busy", "Machine_Busy").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 106, 61, 80, 9, "Machine done", "Machine_Done").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 72, 80, 9, "Running", "Rob_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 106, 83, 80, 9, "Fault", "Rob_Fault").putInt("C", RED);
        e(a, HmiConfig.TREND, 6, 88, 94, 34, "Ingots", "Parts").putInt("C", GREEN);
        return finish(screens);
    }

    /** Lesson 11 (two robots in a cell), 4 x 2 panels. */
    static CompoundTag cell() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Robot cell");
        e(a, HmiConfig.LABEL, 6, 15, 200, 9, "ROBOT CELL  (A feeds the buffer, B empties it)", "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 28, 44, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 54, 28, 44, 16, "Stop", "HMI_Stop").putInt("C", ORANGE);
        e(a, HmiConfig.BUTTON, 102, 28, 56, 16, "E-STOP", "HMI_EStop").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 162, 28, 44, 16, "Reset", "HMI_Reset").putInt("C", BLUE);
        e(a, HmiConfig.LABEL, 6, 52, 60, 8, "ROBOT A", "").putInt("C", INK);
        e(a, HmiConfig.LAMP, 6, 62, 70, 9, "Running", "A_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 73, 70, 9, "Waiting", "A_Waiting").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 6, 84, 70, 9, "At buffer", "A_At_Buffer").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 6, 95, 70, 9, "Fault", "A_Fault").putInt("C", RED);
        e(a, HmiConfig.LABEL, 90, 52, 60, 8, "ROBOT B", "").putInt("C", INK);
        e(a, HmiConfig.LAMP, 90, 62, 70, 9, "Running", "B_Running").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 90, 73, 70, 9, "Waiting", "B_Waiting").putInt("C", ORANGE);
        e(a, HmiConfig.LAMP, 90, 84, 70, 9, "At buffer", "B_At_Buffer").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 90, 95, 70, 9, "Fault", "B_Fault").putInt("C", RED);
        e(a, HmiConfig.LAMP, 172, 52, 78, 9, "Cell running", "Cell_Run").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 172, 63, 78, 9, "E-stop", "Cell_EStop").putInt("C", RED);
        e(a, HmiConfig.LABEL, 172, 78, 40, 8, "Buffer", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 210, 76, 40, 12, "", "Buffer_Count");
        e(a, HmiConfig.LABEL, 172, 94, 40, 8, "Output", "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, 210, 92, 40, 12, "", "Moved");
        return finish(screens);
    }

    private static void factoryTop(ListTag a, String title) {
        e(a, HmiConfig.LABEL, 6, 15, 240, 9, title, "").putInt("C", INK);
        e(a, HmiConfig.BUTTON, 6, 27, 46, 16, "Start", "HMI_Start").putInt("C", GREEN);
        e(a, HmiConfig.BUTTON, 56, 27, 46, 16, "Stop", "HMI_Stop").putInt("C", ORANGE);
        e(a, HmiConfig.BUTTON, 106, 27, 60, 16, "E-STOP", "HMI_EStop").putInt("C", RED);
        e(a, HmiConfig.BUTTON, 170, 27, 46, 16, "Reset", "HMI_Reset").putInt("C", BLUE);
    }

    private static void robotRows(ListTag a, String[] names, int n) {
        for (int i = 0; i < n; i++) {
            int y = 50 + i * 22;
            e(a, HmiConfig.LABEL, 6, y, 80, 8, names[i], "").putInt("C", INK);
            e(a, HmiConfig.LAMP, 6, y + 9, 38, 9, "Run", "R" + (i + 1) + "_Run").putInt("C", GREEN);
            e(a, HmiConfig.LAMP, 48, y + 9, 40, 9, "Wait", "R" + (i + 1) + "_Wait").putInt("C", ORANGE);
        }
    }

    private static void value(ListTag a, int x, int y, String label, String tag) {
        e(a, HmiConfig.LABEL, x, y + 2, 56, 8, label, "").putInt("C", GREY);
        e(a, HmiConfig.VALUE, x + 58, y, 38, 12, "", tag);
    }

    private static CompoundTag alarmsPage(ListTag screens) {
        ListTag c = screen(screens, "Alarms");
        e(c, HmiConfig.ALARMS, 6, 16, 244, 140, "Alarm log", "");
        e(c, HmiConfig.NAV, 6, 165, 80, 14, "Overview", "").putInt("K", 0);
        return finish(screens);
    }

    /** Showcase robot_factory, 4 x 3 panels: overview page (control, four robots, counters, alarms, trend) and an alarm page. */
    static CompoundTag factory() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Overview");
        factoryTop(a, "ROBOT FACTORY  (PLC FACTORY1, four robots on the NET card)");
        robotRows(a, new String[]{"R1 loads furnaces", "R2 unloads", "R3 sorts", "R4 palletizes"}, 4);
        value(a, 100, 50, "Loaded", "Loaded");
        value(a, 100, 64, "On the line", "Unloaded");
        value(a, 100, 78, "Iron bin", "Iron_Bin");
        value(a, 100, 92, "Gold bin", "Gold_Bin");
        value(a, 100, 106, "Palletized", "Pallets_Done");
        value(a, 100, 120, "Per minute", "Per_Minute");
        e(a, HmiConfig.LAMP, 6, 142, 88, 9, "Line running", "Line_Run").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 6, 153, 88, 9, "Pallets full", "Pallet_Full").putInt("C", BLUE);
        e(a, HmiConfig.LAMP, 202, 50, 48, 9, "E-stop", "Al_EStop").putInt("C", RED);
        e(a, HmiConfig.LAMP, 202, 61, 48, 9, "Fault", "Al_Fault").putInt("C", RED);
        e(a, HmiConfig.LAMP, 202, 72, 48, 9, "Iron full", "Al_BinIron").putInt("C", RED);
        e(a, HmiConfig.LAMP, 202, 83, 48, 9, "Gold full", "Al_BinGold").putInt("C", RED);
        e(a, HmiConfig.TREND, 100, 138, 148, 24, "Parts per minute", "Per_Minute").putInt("C", GREEN);
        e(a, HmiConfig.NAV, 6, 165, 80, 14, "Alarms", "").putInt("K", 1);
        return alarmsPage(screens);
    }

    /** Showcase mega_factory, 4 x 3 panels. */
    static CompoundTag mega() {
        ListTag screens = new ListTag();
        ListTag a = screen(screens, "Overview");
        factoryTop(a, "MEGA FACTORY  (PLC MEGA1, three robots on the NET card)");
        robotRows(a, new String[]{"R1 feeds machines", "R2 unloads, press", "R3 palletizes"}, 3);
        value(a, 100, 50, "Palletized", "Palletized");
        value(a, 100, 64, "Per minute", "Per_Minute");
        e(a, HmiConfig.LAMP, 6, 120, 88, 9, "Line running", "Line_Run").putInt("C", GREEN);
        e(a, HmiConfig.LAMP, 202, 50, 48, 9, "E-stop", "Al_EStop").putInt("C", RED);
        e(a, HmiConfig.LAMP, 202, 61, 48, 9, "Fault", "Al_Fault").putInt("C", RED);
        e(a, HmiConfig.TREND, 100, 86, 148, 50, "Items per minute", "Per_Minute").putInt("C", GREEN);
        e(a, HmiConfig.NAV, 6, 165, 80, 14, "Alarms", "").putInt("K", 1);
        return alarmsPage(screens);
    }
}
